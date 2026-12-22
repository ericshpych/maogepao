package com.ericshpy.maogepao.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.MalformedURLException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException

enum class ConnectionState {
    Connecting,
    Connected,
    Disconnected,
}

/**
 * Owns the SSE subscription to the macOS notification bridge.
 *
 * The endpoint is persisted in SharedPreferences and can be changed at runtime
 * from the pet's long-press settings panel. The loop reconnects every three
 * seconds after any failure.
 */
class NotificationRepository(
    context: Context,
    private val onAllRead: () -> Unit = {},
) {

    private val appContext = context.applicationContext
    private val prefs = appContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var loopJob: Job? = null

    private val historyFile = File(appContext.filesDir, "notification_history.json")
    private val historyLock = Any()
    private val historyWriteMutex = Mutex()

    private class StreamSession(val host: String, val port: Int, val token: String) {
        // One IO loop owns the cursor. It never crosses endpoint changes or app restarts.
        var cursor: String? = null
        var connection: HttpURLConnection? = null
    }

    private var streamSession: StreamSession? = null

    var host: String = prefs.getString(KEY_HOST, DEFAULT_HOST) ?: DEFAULT_HOST
        private set

    var port: Int = prefs.getInt(KEY_PORT, DEFAULT_PORT)
        private set

    var token: String = prefs.getString(KEY_TOKEN, "") ?: ""
        private set

    private val _connectionState = MutableStateFlow(ConnectionState.Connecting)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _events = MutableSharedFlow<NotificationEvent>(
        extraBufferCapacity = 16,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val events: SharedFlow<NotificationEvent> = _events.asSharedFlow()

    private val _history = MutableStateFlow(loadHistory())
    val history: StateFlow<List<NotificationEvent>> = _history.asStateFlow()

    private val _unreadCount = MutableStateFlow(0)
    val unreadCount: StateFlow<Int> = _unreadCount.asStateFlow()

    private val _soundEnabled = MutableStateFlow(prefs.getBoolean(KEY_SOUND_ENABLED, true))
    val soundEnabled: StateFlow<Boolean> = _soundEnabled.asStateFlow()

    private val _bubbleDurationSeconds = MutableStateFlow(
        resolveBubbleDuration(prefs.getInt(KEY_BUBBLE_DURATION_SECONDS, DEFAULT_BUBBLE_DURATION_SECONDS)),
    )
    val bubbleDurationSeconds: StateFlow<Int> = _bubbleDurationSeconds.asStateFlow()

    private val _patrolEnabled = MutableStateFlow(prefs.getBoolean("pet_patrol_enabled", true))
    val patrolEnabled: StateFlow<Boolean> = _patrolEnabled.asStateFlow()

    fun setPatrolEnabled(enabled: Boolean) {
        _patrolEnabled.value = enabled
        prefs.edit().putBoolean("pet_patrol_enabled", enabled).apply()
    }

    // The mode is a local preference, never a claimed external window anchor.
    private val _dockMode = MutableStateFlow(PetDockMode.fromStored(prefs.getString("pet_dock_mode", null)))
    val dockMode: StateFlow<PetDockMode> = _dockMode.asStateFlow()

    fun setDockMode(mode: PetDockMode) {
        _dockMode.value = mode
        prefs.edit().putString("pet_dock_mode", mode.name).apply()
    }

    private val _demoMode = MutableStateFlow(false)
    val demoMode: StateFlow<Boolean> = _demoMode.asStateFlow()

    private var demoWatcher: Job? = null
    private var demoJob: Job? = null
    private var demoShown = false
    private var realEventReceived = false

    init {
        // Repair endpoints saved by older builds that allowed a whole pasted
        // connection block to be stored as the host.
        val normalizedHost = host.lineSequence().firstOrNull()?.trim().orEmpty()
            .ifBlank { DEFAULT_HOST }
        if (normalizedHost != host) {
            host = normalizedHost
            prefs.edit().putString(KEY_HOST, normalizedHost).apply()
        }
        refreshUnreadCount()
    }

    private val seenKeys = LinkedHashSet<String>()

    @Synchronized
    fun start() {
        if (loopJob?.isActive == true) return
        restart()
        startDemoWatcher()
    }

    /**
     * New users with no bridge configured should still see what the pet does.
     * Demo events are emitted directly to [events] and never touch history, so
     * they cannot pollute real notification data. The demo is one-shot per
     * process and stops immediately when a real event or connection arrives.
     */
    private fun startDemoWatcher() {
        if (demoWatcher?.isActive == true) return
        demoWatcher = scope.launch {
            _connectionState.collect { state ->
                if (state == ConnectionState.Connected) {
                    _demoMode.value = false
                    demoJob?.cancel()
                    return@collect
                }
                if (demoShown || realEventReceived || _history.value.isNotEmpty()) return@collect
                if (state == ConnectionState.Disconnected ||
                    (token.isBlank() && state == ConnectionState.Connecting)
                ) {
                    delay(DEMO_START_DELAY_MS)
                    if (_connectionState.value != ConnectionState.Connected &&
                        !demoShown && !realEventReceived
                    ) {
                        demoJob = scope.launch { showDemoMessages() }
                    }
                }
            }
        }
    }

    private suspend fun showDemoMessages() {
        if (demoShown) return
        demoShown = true
        _demoMode.value = true
        val messages = demoMessages()
        messages.forEachIndexed { index, event ->
            if (_connectionState.value == ConnectionState.Connected) {
                _demoMode.value = false
                return
            }
            _events.tryEmit(event)
            if (index < messages.lastIndex) delay(DEMO_MESSAGE_GAP_MS)
        }
    }

    private fun demoMessages(): List<NotificationEvent> {
        val now = System.currentTimeMillis()
        return listOf(
            NotificationEvent(
                key = "demo-$now-1",
                source = "demo",
                appName = "演示数据",
                title = "演示消息 1/3",
                subtitle = "本地示例",
                body = "这是本地演示消息，不会写入真实通知历史。",
                timeMillis = now,
            ),
            NotificationEvent(
                key = "demo-$now-2",
                source = "demo",
                appName = "演示数据",
                title = "演示消息 2/3",
                subtitle = "本地示例",
                body = "配置 SSE 地址和 token 后，真实飞书/微信消息会替换演示。",
                timeMillis = now + 1,
            ),
            NotificationEvent(
                key = "demo-$now-3",
                source = "demo",
                appName = "演示数据",
                title = "演示消息 3/3",
                subtitle = "本地示例",
                body = "长按宠物或点击顶部提示，可以接入真实通知。",
                timeMillis = now + 2,
            ),
        )
    }

    @Synchronized
    fun updateEndpoint(newHost: String, newPort: Int, newToken: String = token) {
        val cleanHost = newHost.trim().lineSequence().firstOrNull()?.trim().orEmpty()
            .ifBlank { DEFAULT_HOST }
        val cleanPort = newPort.coerceIn(1, 65535)
        val cleanToken = newToken.trim()
        prefs.edit()
            .putString(KEY_HOST, cleanHost)
            .putInt(KEY_PORT, cleanPort)
            .putString(KEY_TOKEN, cleanToken)
            .apply()
        host = cleanHost
        port = cleanPort
        token = cleanToken
        _lastError.value = null
        restart()
    }

    fun deleteHistory(keys: Set<String>) {
        if (keys.isEmpty()) return
        synchronized(historyLock) {
            val current = _history.value
            val remaining = current.filterNot { it.key in keys }
            if (remaining.size != current.size) {
                _history.value = remaining
                persistHistory(remaining)
                refreshUnreadCount()
            }
        }
    }

    fun markAllRead() {
        prefs.edit().putLong(KEY_LAST_READ_AT, System.currentTimeMillis()).apply()
        _unreadCount.value = 0
        // Opening the pet alone is not an acknowledgement; actual history/read actions are.
        onAllRead()
    }

    /** Latest history entry newer than the last-read cursor, for the unread catch-up bubble. */
    fun latestUnreadEvent(): NotificationEvent? {
        val lastReadAt = prefs.getLong(KEY_LAST_READ_AT, 0L)
        return _history.value.firstOrNull { it.timeMillis > lastReadAt }
    }

    fun setSoundEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SOUND_ENABLED, enabled).apply()
        _soundEnabled.value = enabled
    }

    fun setBubbleDurationSeconds(seconds: Int) {
        val clean = resolveBubbleDuration(seconds)
        prefs.edit().putInt(KEY_BUBBLE_DURATION_SECONDS, clean).apply()
        _bubbleDurationSeconds.value = clean
    }

    private fun resolveBubbleDuration(seconds: Int): Int =
        if (seconds in BUBBLE_DURATION_OPTIONS) seconds else DEFAULT_BUBBLE_DURATION_SECONDS

    private fun refreshUnreadCount() {
        val lastReadAt = prefs.getLong(KEY_LAST_READ_AT, 0L)
        _unreadCount.value = _history.value.count { it.timeMillis > lastReadAt }.coerceAtMost(99)
    }

    // Called under the repository monitor by start/updateEndpoint.
    private fun restart() {
        val previousConnection = streamSession?.connection
        loopJob?.cancel()
        val session = StreamSession(host, port, token)
        streamSession = session
        _connectionState.value = ConnectionState.Connecting
        loopJob = scope.launch { runLoop(session) }
        if (previousConnection != null) scope.launch { previousConnection.disconnect() }
    }

    private inline fun ifCurrent(session: StreamSession, action: () -> Unit) {
        synchronized(this) {
            if (streamSession === session) action()
        }
    }

    private suspend fun runLoop(session: StreamSession) {
        while (currentCoroutineContext().isActive) {
            ifCurrent(session) { _connectionState.value = ConnectionState.Connecting }
            try {
                connectAndRead(session)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ifCurrent(session) {
                    _lastError.value = describeFailure(e)
                    // Do not log exception messages that may include a URL with a token.
                    Log.w(TAG, "SSE ${session.host}:${session.port} failed: ${e.javaClass.simpleName}")
                }
            }
            if (!currentCoroutineContext().isActive) break
            ifCurrent(session) { _connectionState.value = ConnectionState.Disconnected }
            delay(RECONNECT_DELAY_MS)
        }
    }

    private fun connectAndRead(session: StreamSession) {
        val query = if (session.token.isNotBlank()) {
            "?token=" + URLEncoder.encode(session.token, "UTF-8")
        } else {
            ""
        }
        val url = URL("http://${session.host}:${session.port}/events$query")
        val conn = openSseConnection(url, session.cursor)
        try {
            synchronized(this) {
                if (streamSession !== session) return
                session.connection = conn
            }
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                throw IllegalStateException("Unexpected HTTP ${conn.responseCode}")
            }
            ifCurrent(session) {
                _lastError.value = null
                _connectionState.value = ConnectionState.Connected
            }
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                readSseFrames(reader) { id, payload ->
                    ifCurrent(session) {
                        if (payload != null) emitNotification(payload)
                        // Advance only after a complete frame has been handled.
                        if (id != null) session.cursor = id
                    }
                }
            }
        } finally {
            synchronized(this) { session.connection = null }
            conn.disconnect()
        }
    }

    private fun emitNotification(raw: String) {
        val event = parseNotification(raw) ?: return
        realEventReceived = true
        _demoMode.value = false
        demoJob?.cancel()
        synchronized(seenKeys) {
            if (!seenKeys.add(event.key)) return
            if (seenKeys.size > MAX_SEEN_KEYS) {
                val eldest = seenKeys.first()
                seenKeys.remove(eldest)
            }
        }
        // History survives process restarts, so a replayed SSE event with the same
        // key must not trigger a second chime or bubble.
        if (recordHistory(event)) {
            _events.tryEmit(event)
        }
    }

    private fun recordHistory(event: NotificationEvent): Boolean {
        synchronized(historyLock) {
            val current = _history.value
            if (current.any { it.key == event.key }) return false
            val updated = (listOf(event) + current).take(MAX_HISTORY)
            _history.value = updated
            persistHistory(updated)
            val lastReadAt = prefs.getLong(KEY_LAST_READ_AT, 0L)
            if (event.timeMillis > lastReadAt) {
                _unreadCount.value = (_unreadCount.value + 1).coerceAtMost(99)
            }
            return true
        }
    }

    private fun persistHistory(items: List<NotificationEvent>) {
        val payload = serializeHistory(items)
        scope.launch {
            historyWriteMutex.withLock {
                runCatching { historyFile.writeText(payload) }
            }
        }
    }

    private fun loadHistory(): List<NotificationEvent> {
        val text = runCatching { historyFile.readText() }.getOrNull() ?: return emptyList()
        return runCatching {
            val array = JSONArray(text)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val key = item.optString("key")
                    if (key.isBlank()) continue
                    add(
                        NotificationEvent(
                            key = key,
                            source = item.optString("source"),
                            appName = item.optString("appName"),
                            title = item.optString("title"),
                            subtitle = if (item.isNull("subtitle")) {
                                null
                            } else {
                                item.optString("subtitle").ifBlank { null }
                            },
                            body = item.optString("body"),
                            timeMillis = item.optLong("timeMillis", System.currentTimeMillis()),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun serializeHistory(items: List<NotificationEvent>): String {
        val array = JSONArray()
        items.forEach { event ->
            array.put(
                JSONObject().apply {
                    put("key", event.key)
                    put("source", event.source)
                    put("appName", event.appName)
                    put("title", event.title)
                    put("subtitle", event.subtitle ?: JSONObject.NULL)
                    put("body", event.body)
                    put("timeMillis", event.timeMillis)
                },
            )
        }
        return array.toString()
    }

    private fun describeFailure(e: Exception): String = when (e) {
        is MalformedURLException -> "IP/主机格式无效，请检查是否含换行、空格或中文"
        is UnknownHostException -> "找不到主机 $host"
        is ConnectException -> "无法连接 $host:$port，请确认服务已启动且端口正确"
        is SocketTimeoutException -> "连接 $host:$port 超时，请检查 Wi-Fi"
        is IllegalStateException -> {
            val code = e.message?.substringAfter("HTTP ", "")?.trim().orEmpty()
            if (code.isNotEmpty()) {
                "服务返回 HTTP $code，请检查 Token"
            } else {
                "连接失败：${e.message ?: e.javaClass.simpleName}"
            }
        }
        else -> "连接失败：${e.javaClass.simpleName}"
    }

    companion object {
        const val DEFAULT_HOST = "127.0.0.1"
        const val DEFAULT_PORT = 8787
        private const val TAG = "NotificationPet"

        private const val PREFS_NAME = "notification_pet"
        private const val KEY_HOST = "sse_host"
        private const val KEY_PORT = "sse_port"
        private const val KEY_TOKEN = "sse_token"
        private const val KEY_LAST_READ_AT = "last_read_at"
        private const val KEY_SOUND_ENABLED = "notification_sound_enabled"
        private const val KEY_BUBBLE_DURATION_SECONDS = "notification_bubble_seconds"

        val BUBBLE_DURATION_OPTIONS = listOf(10, 20, 30)
        const val DEFAULT_BUBBLE_DURATION_SECONDS = 10
        private const val RECONNECT_DELAY_MS = 3_000L
        private const val MAX_SEEN_KEYS = 256
        private const val MAX_HISTORY = 200
        private const val DEMO_START_DELAY_MS = 1_500L
        private const val DEMO_MESSAGE_GAP_MS = 2_500L
    }
}
