package com.ericshpy.maogepao.data

import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketTimeoutException
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SseConnectionTest {
    @Test fun silentOpenSocketTimesOutAndResumeHeaderReachesBridge() {
        val cursor = "a".repeat(32) + ":7"
        val stop = CountDownLatch(1)
        ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { server ->
            server.soTimeout = 5_000
            val mockBridge = FutureTask {
                server.accept().use { socket ->
                    socket.soTimeout = 5_000
                    val headers = socket.getInputStream().bufferedReader(Charsets.US_ASCII)
                    val incoming = generateSequence { headers.readLine() }
                        .takeWhile { it.isNotEmpty() }
                        .toList()
                        .firstOrNull { it.startsWith("Last-Event-ID:", ignoreCase = true) }
                    socket.getOutputStream().apply {
                        write(("HTTP/1.1 200 OK\r\nContent-Type: text/event-stream\r\n" +
                            "Connection: keep-alive\r\n\r\n: ping\n\n").toByteArray(Charsets.US_ASCII))
                        flush()
                    }
                    stop.await(5, TimeUnit.SECONDS)
                    incoming?.substringAfter(':')?.trim()
                }
            }
            Thread(mockBridge, "synthetic-bridge").apply { isDaemon = true; start() }
            val conn = openSseConnection(URL("http://127.0.0.1:${server.localPort}/events"), cursor, 750)
            try {
                assertEquals(200, conn.responseCode)
                conn.inputStream.bufferedReader().use { input ->
                    assertEquals(": ping", input.readLine())
                    assertEquals("", input.readLine())
                    assertThrows(SocketTimeoutException::class.java) {
                        readSseFrames(input) { _, _ -> error("unexpected data") }
                    }
                }
            } finally {
                stop.countDown()
                conn.disconnect()
            }
            assertEquals(cursor, mockBridge.get(5, TimeUnit.SECONDS))
        }
    }
}
