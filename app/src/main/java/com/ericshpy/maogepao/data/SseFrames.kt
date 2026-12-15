package com.ericshpy.maogepao.data

import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL

internal fun openSseConnection(
    url: URL,
    cursor: String?,
    readTimeoutMs: Int = 35_000, // Bridge pings every 15s; tolerate one missed interval.
): HttpURLConnection = (url.openConnection() as HttpURLConnection).apply {
    connectTimeout = 4_000
    readTimeout = readTimeoutMs
    requestMethod = "GET"
    setRequestProperty("Accept", "text/event-stream")
    setRequestProperty("Cache-Control", "no-cache")
    cursor?.let { setRequestProperty("Last-Event-ID", it) }
}

private val bridgeCursor = Regex("[a-f0-9]{32}:[0-9]{1,20}")

/** Accepts bridge checkpoints, live/replay frames, and older bridges' data-only frames. */
internal fun readSseFrames(reader: BufferedReader, onFrame: (id: String?, payload: String?) -> Unit) {
    var id: String? = null
    val data = StringBuilder()
    while (true) {
        val line = reader.readLine() ?: return
        if (line.isEmpty()) {
            if (id != null || data.isNotEmpty()) {
                onFrame(id, data.takeIf { it.isNotEmpty() }?.toString())
            }
            id = null
            data.clear()
        } else if (line.startsWith("id:")) {
            id = line.substring(3).trim().takeIf { bridgeCursor.matches(it) }
        } else if (line.startsWith("data:")) {
            if (data.isNotEmpty()) data.append('\n')
            data.append(line.substring(5).removePrefix(" "))
        }
        // Comments (including pings) and retry hints don't advance the cursor.
    }
}
