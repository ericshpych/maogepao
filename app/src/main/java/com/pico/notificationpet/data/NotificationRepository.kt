package com.pico.notificationpet.data

import android.content.Context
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
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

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
class NotificationRepository(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var loopJob: Job? = null

    private val historyFile = File(appContext.filesDir, "notification_history.json")
    private val historyLock = Any()
    private val historyWriteMutex = Mutex()

    @Volatile
    private var connection: HttpURLConnection? = null

    var host: String = prefs.getString(KEY_HOST, DEFAULT_HOST) ?: DEFAULT_HOST
        private set

    var port: Int = prefs.getInt(KEY_PORT, DEFAULT_PORT)
        private set

    var token: String = prefs.getString(KEY_TOKEN, "") ?: ""
        private set

    private val _connectionState = MutableStateFlow(ConnectionState.Connecting)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _events = MutableSharedFlow<NotificationEvent>(
        extraBufferCapacity = 16,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val events: SharedFlow<NotificationEvent> = _events.asSharedFlow()

    private val _history = MutableStateFlow(loadHistory())
    val history: StateFlow<List<NotificationEvent>> = _history.asStateFlow()

    private val _unreadCount = MutableStateFlow(0)
    val unreadCount: StateFlow<Int> = _unreadCount.asStateFlow()

    init {
        refreshUnreadCount()
    }

    private val seenKeys = LinkedHashSet<String>()

    fun start() {
        if (loopJob?.isActive == true) return
        loopJob = scope.launch { runLoop() }
    }

    fun updateEndpoint(newHost: String, newPort: Int, newToken: String = token) {
        val cleanHost = newHost.trim().ifBlank { DEFAULT_HOST }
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
    }

    private fun refreshUnreadCount() {
        val lastReadAt = prefs.getLong(KEY_LAST_READ_AT, 0L)
        _unreadCount.value = _history.value.count { it.timeMillis > lastReadAt }.coerceAtMost(99)
    }

    private fun restart() {
        loopJob?.cancel()
        connection?.disconnect()
        connection = null
        _connectionState.value = ConnectionState.Connecting
        loopJob = scope.launch { runLoop() }
    }

    private suspend fun runLoop() {
        while (currentCoroutineContext().isActive) {
            _connectionState.value = ConnectionState.Connecting
            try {
                connectAndRead()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Connection refused, timeout, malformed response: retry below.
            }
            if (!currentCoroutineContext().isActive) break
            _connectionState.value = ConnectionState.Disconnected
            delay(RECONNECT_DELAY_MS)
        }
    }

    private fun connectAndRead() {
        val query = if (token.isNotBlank()) {
            "?token=" + URLEncoder.encode(token, "UTF-8")
        } else {
            ""
        }
        val url = URL("http://$host:$port/events$query")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = 0
            requestMethod = "GET"
            setRequestProperty("Accept", "text/event-stream")
            setRequestProperty("Cache-Control", "no-cache")
        }
        connection = conn
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                throw IllegalStateException("Unexpected HTTP ${conn.responseCode}")
            }
            _connectionState.value = ConnectionState.Connected
            conn.inputStream.bufferedReader().use { reader ->
                val data = StringBuilder()
                while (true) {
                    val line = reader.readLine() ?: break
                    when {
                        line.startsWith("data:") -> {
                            if (data.isNotEmpty()) data.append('\n')
                            data.append(line.removePrefix("data:").trim())
                        }
                        line.isBlank() -> {
                            if (data.isNotEmpty()) {
                                emitNotification(data.toString())
                                data.clear()
                            }
                        }
                        // ": ping" heartbeat and other SSE fields are ignored.
                    }
                }
            }
        } finally {
            connection = null
            conn.disconnect()
        }
    }

    private fun emitNotification(raw: String) {
        val event = parseNotification(raw) ?: return
        synchronized(seenKeys) {
            if (!seenKeys.add(event.key)) return
            if (seenKeys.size > MAX_SEEN_KEYS) {
                val eldest = seenKeys.first()
                seenKeys.remove(eldest)
            }
        }
        recordHistory(event)
        _events.tryEmit(event)
    }

    private fun recordHistory(event: NotificationEvent) {
        synchronized(historyLock) {
            val current = _history.value
            if (current.any { it.key == event.key }) return
            val updated = (listOf(event) + current).take(MAX_HISTORY)
            _history.value = updated
            persistHistory(updated)
            val lastReadAt = prefs.getLong(KEY_LAST_READ_AT, 0L)
            if (event.timeMillis > lastReadAt) {
                _unreadCount.value = (_unreadCount.value + 1).coerceAtMost(99)
            }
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

    companion object {
        const val DEFAULT_HOST = "127.0.0.1"
        const val DEFAULT_PORT = 8787

        private const val PREFS_NAME = "notification_pet"
        private const val KEY_HOST = "sse_host"
        private const val KEY_PORT = "sse_port"
        private const val KEY_TOKEN = "sse_token"
        private const val KEY_LAST_READ_AT = "last_read_at"
        private const val RECONNECT_DELAY_MS = 3_000L
        private const val CONNECT_TIMEOUT_MS = 4_000
        private const val MAX_SEEN_KEYS = 256
        private const val MAX_HISTORY = 200
    }
}
