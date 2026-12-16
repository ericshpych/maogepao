#!/usr/bin/env bash
# 30 分钟后台唤醒压测（只监控，不改业务代码）。
# 每 120 秒：
#   1) debug_minimize_window 最小化宠物窗口
#   2) 通过本地 SSE 测试桩推一条唯一 uuid 通知
#   3) 等 10 秒检查宠物窗口是否 focus/foreground
#   4) 记录前后窗口状态、auto-open 日志、BAL/abort/blocked 日志
# 输出：backups/stress-background-<timestamp>.tsv
#
# 用法：SERIAL=<设备序列号> ./scripts/stress-background-notify.sh
# 设备未连接时脚本直接退出，不重连。

set -uo pipefail

PKG="${MAOPAO_APP_ID:-io.github.ericshpych.maogepao}"
ACTIVITY="$PKG/com.ericshpy.maogepao.platform.LaunchActivity"
PORT=8790
# PICO_BRIDGE_TOKEN must match the bridge/app token. Never commit a real token.
TOKEN="${PICO_BRIDGE_TOKEN:-}"
export PICO_BRIDGE_TOKEN="$TOKEN"
ITERATIONS=15
CYCLE_SECONDS=120
CHECK_SECONDS=10
SERIAL="${SERIAL:-}"

ADB=(adb)
if [ -n "$SERIAL" ]; then
    ADB=(adb -s "$SERIAL")
fi

mkdir -p backups
STAMP="$(date +%Y%m%d-%H%M%S)"
OUT="backups/stress-background-$STAMP.tsv"
TMP="$(mktemp -d)"
STUB_PID=""

cleanup() {
    set +e
    [ -n "$STUB_PID" ] && kill "$STUB_PID" 2>/dev/null
    "${ADB[@]}" reverse --remove tcp:8787 >/dev/null 2>&1
    "${ADB[@]}" reverse tcp:8787 tcp:8787 >/dev/null 2>&1
    "${ADB[@]}" shell am start -n "$ACTIVITY" >/dev/null 2>&1
    echo "cleanup: stub stopped, reverse restored 8787 -> 8787"
}
trap cleanup EXIT

echo "== device =="
"${ADB[@]}" get-state >/dev/null 2>&1 || { echo "device offline; abort"; exit 1; }
"${ADB[@]}" devices | awk 'NR>1 && $2=="device" {print "device:", $1}'

echo "== start SSE stub =="
cat > "$TMP/stub.py" <<'PY'
import json, os, threading, time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlsplit, parse_qs

PORT = 8790
TOKEN = os.environ.get("PICO_BRIDGE_TOKEN", "")
CLIENTS = []
LOCK = threading.Lock()

class Handler(BaseHTTPRequestHandler):
    def do_GET(self):
        parts = urlsplit(self.path)
        q = parse_qs(parts.query)
        if q.get("token", [""])[0] != TOKEN:
            self.send_response(401); self.end_headers(); return
        if parts.path == "/health":
            body = json.dumps({"subscribers": len(CLIENTS)}).encode()
            self.send_response(200); self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(body))); self.end_headers(); self.wfile.write(body); return
        if parts.path == "/trigger":
            uuid = q.get("uuid", ["stress-default"])[0]
            event = {"uuid": uuid, "source": "feishu", "title": "压测通知",
                     "subtitle": "30min", "body": "后台唤醒压测", "timestamp": time.time()}
            payload = ("data: " + json.dumps(event, ensure_ascii=False) + "\n\n").encode()
            with LOCK:
                clients = list(CLIENTS)
            for w in clients:
                try: w.write(payload); w.flush()
                except Exception: pass
            body = json.dumps({"sent": len(clients), "uuid": uuid}).encode()
            self.send_response(200); self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(body))); self.end_headers(); self.wfile.write(body); return
        if parts.path != "/events":
            self.send_response(404); self.end_headers(); return
        self.send_response(200); self.send_header("Content-Type", "text/event-stream")
        self.send_header("Cache-Control", "no-cache"); self.send_header("Connection", "keep-alive"); self.end_headers()
        with LOCK:
            CLIENTS.append(self.wfile)
        try:
            while True:
                time.sleep(1); self.wfile.write(b": ping\n\n"); self.wfile.flush()
        except Exception:
            pass
        finally:
            with LOCK:
                if self.wfile in CLIENTS: CLIENTS.remove(self.wfile)

    def log_message(self, *args):
        pass

print("stress stub listening", flush=True)
ThreadingHTTPServer(("127.0.0.1", PORT), Handler).serve_forever()
PY

python3 "$TMP/stub.py" > "$TMP/stub.log" 2>&1 &
STUB_PID=$!
sleep 1
"${ADB[@]}" reverse --remove tcp:8787 >/dev/null 2>&1 || true
"${ADB[@]}" reverse tcp:8787 tcp:8790
"${ADB[@]}" shell am force-stop "$PKG"
"${ADB[@]}" shell am start -W -n "$ACTIVITY" >/dev/null

for _ in $(seq 1 20); do
    H="$(curl -s "http://127.0.0.1:$PORT/health?token=$TOKEN" || true)"
    if echo "$H" | grep -q '"subscribers": 1'; then break; fi
    sleep 1
done
echo "stub health: $H"
if ! echo "$H" | grep -q '"subscribers": 1'; then
    echo "SSE subscriber not connected; abort"
    exit 1
fi

pet_state() {
    local line vis focus sighted life current
    line="$("${ADB[@]}" logcat -d -s WorldSpace | grep "name=NotificationPetWindow" | tail -1)"
    vis="$(echo "$line" | grep -o 'name=NotificationPetWindow, visible=[a-z]*' | head -1 | sed 's/.*visible=//')"
    focus="$(echo "$line" | grep -o 'name=NotificationPetWindow, visible=[a-z]*, focus=[a-z]*' | head -1 | sed 's/.*focus=//')"
    sighted="$(echo "$line" | grep -o 'isSighted=[a-z]*' | head -1 | sed 's/isSighted=//')"
    life="$(echo "$line" | grep -o 'life=[a-z]*' | head -1 | sed 's/life=//')"
    current="$("${ADB[@]}" shell dumpsys window | grep -m1 'mCurrentFocus' | sed 's/.*mCurrentFocus=//' | cut -c1-120)"
    echo "visible=${vis:-?} focus=${focus:-?} sighted=${sighted:-?} life=${life:-?} current=${current:-?}"
}

printf "time\titer\tuuid\tbefore\tafter\tauto_open\tbal\tsuccess\n" > "$OUT"
SUCCESS=0
FAIL=0
NOT_REACHED=0

START_EPOCH=$(date +%s)
for i in $(seq 1 "$ITERATIONS"); do
    UUID="stress-$STAMP-$i"
    echo "== [$i/$ITERATIONS] $UUID =="

    "${ADB[@]}" shell am start -n "$ACTIVITY" --ez debug_minimize_window true >/dev/null 2>&1 || true
    sleep 3
    BEFORE="$(pet_state)"
    "${ADB[@]}" logcat -c
    echo "before: $BEFORE"

    curl -s "http://127.0.0.1:$PORT/trigger?uuid=$UUID" >/dev/null || true
    sleep "$CHECK_SECONDS"

    AFTER="$(pet_state)"
    AUTO="$("${ADB[@]}" logcat -d -s NotificationPet | grep 'auto-open' | tr '\n' ';' | cut -c1-400)"
    [ -z "$AUTO" ] && AUTO="not-reached"
    BAL="$("${ADB[@]}" logcat -d | grep -iE 'Background activity launch|BAL_|abortTransactionIfNeeded|launch.*blocked' | grep -i "$PKG" | tr '\n' ';' | cut -c1-400)"
    [ -z "$BAL" ] && BAL="-"

    if echo "$AFTER" | grep -q 'focus=true'; then
        OK=1; SUCCESS=$((SUCCESS + 1))
    else
        OK=0; FAIL=$((FAIL + 1))
    fi
    if [ "$AUTO" = "not-reached" ]; then NOT_REACHED=$((NOT_REACHED + 1)); fi

    printf "%s\t%s\t%s\t%s\t%s\t%s\t%s\t%s\n" "$(date +%H:%M:%S)" "$i" "$UUID" "$BEFORE" "$AFTER" "$AUTO" "$BAL" "$OK" >> "$OUT"
    echo "after:  $AFTER"
    echo "auto:   $AUTO"
    echo "bal:    $BAL"
    echo "result: success=$OK"

    ELAPSED=$(( $(date +%s) - START_EPOCH ))
    REMAIN=$(( i * CYCLE_SECONDS - ELAPSED ))
    if [ "$i" -lt "$ITERATIONS" ] && [ "$REMAIN" -gt 0 ]; then
        sleep "$REMAIN"
    fi
done

echo "== summary =="
echo "total=$ITERATIONS success=$SUCCESS fail=$FAIL auto_not_reached=$NOT_REACHED"
echo "log=$OUT"
awk -F'\t' 'NR>1 { if ($8==0) print $4 }' "$OUT" | sort | uniq -c | head -10 || true
