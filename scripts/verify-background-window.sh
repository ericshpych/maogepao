#!/usr/bin/env bash
# 明天真机验证：应用在后台收到通知时，能否把宠物 WindowContainer 拉到前台。
#
# 观察关键字（logcat）：
#   NotificationPet: auto-open:                      应用侧尝试与结果
#   NotificationPet: auto-open: startActivity brought app to foreground
#   NotificationPet: auto-open: still background after startActivity, try openWindowContainer
#   NotificationPet: auto-open: after openWindowContainer foreground=...
#   ActivityTaskManager.*Background activity launch   系统 BAL 拦截
#   ActivityTaskManager.*com.ericshpy.maogepao         任务启动/拒绝记录
#   BAL / abort / blocked                             兜底关键字
#   WorldSpace.*pkg=com.ericshpy.maogepao              容器 visible/focus/life
#   LifeCycle.*pkg=com.ericshpy.maogepao               容器生命周期 v=/f=/life=
#
# 用法：
#   ./scripts/verify-background-window.sh
#   PICO_BRIDGE_TOKEN=<token> ./scripts/verify-background-window.sh
#   FORCE_DEBUG_OPEN=1 ./scripts/verify-background-window.sh   # 窗口最小化后仍判定前台时，强制走一次 auto-open
#   SKIP_PROMPT=1 AUTO_MINIMIZE=1 ./scripts/verify-background-window.sh  # 无人值守：跳过回车，尝试调试最小化
#
# 说明：
# - 需要设备在线、已安装 debug APK；脚本会切到本地 SSE 测试桩（端口 8790），
#   结束后恢复真实 bridge（adb reverse 8787 -> 8787）。
# - 通知事件由测试桩的 /trigger 触发，避免依赖真实微信/飞书消息。
# - 如果手动最小化后 Android 任务仍 visible=true，脚本会提示；这不等于系统未拦截，
#   必须以 logcat 里的 BAL 行和 auto-open 结果为准。

set -euo pipefail

PKG="${MAOPAO_APP_ID:-io.github.ericshpych.maogepao}"
ACTIVITY="$PKG/com.ericshpy.maogepao.platform.LaunchActivity"
APK="app/build/outputs/apk/debug/app-debug.apk"
PORT=8790
# PICO_BRIDGE_TOKEN must match the bridge/app token. Never commit a real token.
TOKEN="${PICO_BRIDGE_TOKEN:-}"
export PICO_BRIDGE_TOKEN="$TOKEN"
UUID="verify-bg-$(date +%s)"
TMP="$(mktemp -d)"
STUB_PID=""

cleanup() {
    set +e
    [ -n "$STUB_PID" ] && kill "$STUB_PID" 2>/dev/null
    adb reverse --remove tcp:8787 >/dev/null 2>&1
    adb reverse tcp:8787 tcp:8787 >/dev/null 2>&1
    adb shell am start -n "$ACTIVITY" >/dev/null 2>&1
    echo "清理：测试桩已停止，adb reverse 已恢复 8787 -> 8787"
}
trap cleanup EXIT

echo "== 0. 检查设备 =="
adb get-state >/dev/null 2>&1 || { echo "设备不在线，退出"; exit 1; }
adb devices | awk 'NR>1 && $2=="device" {print "device:", $1}'

echo "== 1. 安装 debug APK =="
[ -f "$APK" ] || { echo "找不到 $APK，请先 ./gradlew assembleDebug"; exit 1; }
adb install -r "$APK"

echo "== 2. 启动本地 SSE 测试桩 =="
cat > "$TMP/stub.py" <<'PY'
import json, os, threading, time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlsplit, parse_qs

PORT = 8790
TOKEN = os.environ.get("PICO_BRIDGE_TOKEN", "")
UUID = "verify-bg-placeholder"
CLIENTS = []
LOCK = threading.Lock()

class Handler(BaseHTTPRequestHandler):
    def do_GET(self):
        parts = urlsplit(self.path)
        query = parse_qs(parts.query)
        if query.get("token", [""])[0] != TOKEN:
            self.send_response(401); self.end_headers(); return
        if parts.path == "/health":
            body = json.dumps({"subscribers": len(CLIENTS)}).encode()
            self.send_response(200)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(body)))
            self.end_headers(); self.wfile.write(body); return
        if parts.path == "/trigger":
            event = {
                "uuid": UUID, "source": "feishu", "title": "后台拉窗验证",
                "subtitle": "BAL", "body": "应用后台时尝试回到前台",
                "timestamp": time.time(),
            }
            payload = ("data: " + json.dumps(event, ensure_ascii=False) + "\n\n").encode()
            with LOCK:
                clients = list(CLIENTS)
            for wfile in clients:
                try:
                    wfile.write(payload); wfile.flush()
                except Exception:
                    pass
            body = json.dumps({"sent": len(clients), "uuid": UUID}).encode()
            self.send_response(200)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(body)))
            self.end_headers(); self.wfile.write(body); return
        if parts.path != "/events":
            self.send_response(404); self.end_headers(); return

        self.send_response(200)
        self.send_header("Content-Type", "text/event-stream")
        self.send_header("Cache-Control", "no-cache")
        self.send_header("Connection", "keep-alive")
        self.end_headers()
        with LOCK:
            CLIENTS.append(self.wfile)
        try:
            while True:
                time.sleep(1)
                self.wfile.write(b": ping\n\n"); self.wfile.flush()
        except Exception:
            pass
        finally:
            with LOCK:
                if self.wfile in CLIENTS:
                    CLIENTS.remove(self.wfile)

    def log_message(self, *args):
        pass

print("stub listening on", PORT, flush=True)
ThreadingHTTPServer(("127.0.0.1", PORT), Handler).serve_forever()
PY
sed -i.bak "s/verify-bg-placeholder/$UUID/" "$TMP/stub.py"
python3 "$TMP/stub.py" > "$TMP/stub.log" 2>&1 &
STUB_PID=$!
sleep 1

adb reverse --remove tcp:8787 >/dev/null 2>&1 || true
adb reverse tcp:8787 tcp:8790
adb reverse --list

echo "== 3. 启动应用并等待 SSE 连接 =="
adb logcat -c
adb shell am force-stop "$PKG"
adb shell am start -W -n "$ACTIVITY" >/dev/null
for _ in $(seq 1 20); do
    SUBS=$(curl -s "http://127.0.0.1:$PORT/health?token=$TOKEN" || true)
    if echo "$SUBS" | grep -q '"subscribers": 1'; then
        break
    fi
    sleep 1
done
echo "stub: $SUBS"
if ! echo "$SUBS" | grep -q '"subscribers": 1'; then
    echo "警告：20 秒内没有等到 SSE 订阅；继续尝试触发，但结果可能无效。"
fi

echo "== 4. 把宠物窗口切到后台 =="
if [ "${SKIP_PROMPT:-0}" = "1" ]; then
    echo "SKIP_PROMPT=1，跳过手动确认。"
else
    echo "请在头显中最小化/关闭宠物窗口，确认它不可见后按回车继续。"
    read -r _ || true
fi
if [ "${AUTO_MINIMIZE:-0}" = "1" ]; then
    echo "AUTO_MINIMIZE=1，尝试通过调试入口最小化窗口。"
    adb shell am start -n "$ACTIVITY" --ez debug_minimize_window true >/dev/null 2>&1 || true
    sleep 2
fi
echo "-- 当前任务状态 --"
adb shell dumpsys activity activities | grep -B2 -A5 "Task.*$PKG" | head -20 || true
echo "-- 当前容器状态 --"
adb logcat -d -s WorldSpace | grep "pkg=$PKG" | tail -2 || true

if [ "${FORCE_DEBUG_OPEN:-0}" = "1" ]; then
    echo "== 4b. 强制触发一次 auto-open（调试入口） =="
    adb shell am start -n "$ACTIVITY" --ez debug_auto_open true >/dev/null
fi

echo "== 5. 触发一条新通知 =="
adb logcat -c
curl -s "http://127.0.0.1:$PORT/trigger?token=$TOKEN"; echo
sleep 6

echo "== 6. 结果 =="
adb logcat -d -v time | grep -E \
    "NotificationPet: auto-open|Background activity launch|BAL|abort|blocked|ActivityTaskManager.*$PKG|WorldSpace.*pkg=$PKG|LifeCycle.*pkg=$PKG" \
    | tail -200 | tee "$TMP/logcat.txt" || true

echo "-- 当前焦点 --"
adb shell dumpsys window | grep -E "mCurrentFocus|mFocusedApp" | head -4 || true
echo "-- 当前任务 --"
adb shell dumpsys activity activities | grep -B2 -A5 "Task.*$PKG" | head -20 || true

if grep -q "auto-open: startActivity brought app to foreground" "$TMP/logcat.txt" 2>/dev/null; then
    echo "结论：ALLOWED（startActivity 成功把窗口拉到前台）"
elif grep -q "auto-open: after openWindowContainer foreground=true" "$TMP/logcat.txt" 2>/dev/null; then
    echo "结论：ALLOWED（openWindowContainer 成功把窗口拉到前台）"
elif grep -q "auto-open:" "$TMP/logcat.txt" 2>/dev/null; then
    echo "结论：BLOCKED / UNKNOWN（有 auto-open 尝试，但未观察到前台成功；请看 BAL 行）"
else
    echo "结论：未进入 auto-open 分支（窗口可能仍在前台，或事件未到达；检查 subscribers 与前台状态）"
fi
echo "完整日志：$TMP/logcat.txt"
