package com.ericshpy.maogepao.data

import org.junit.Assert.assertEquals
import org.junit.Test

class SseFramesTest {
    private val stream = "a".repeat(32)

    @Test fun checkpointAndMissedThenLiveFramesStayInOrder() {
        val input = """
            retry: 3000
            id: $stream:0

            : ping

            id: $stream:1
            data: missed

            id: $stream:2
            data: live

        """.trimIndent() + "\n"
        assertEquals(
            listOf("$stream:0" to null, "$stream:1" to "missed", "$stream:2" to "live"),
            frames(input),
        )
    }

    @Test fun partialFrameDoesNotAdvanceTheCursor() {
        assertEquals(
            listOf("$stream:4" to "complete"),
            frames("id: $stream:4\ndata: complete\n\nid: $stream:5\ndata: partial"),
        )
    }

    @Test fun legacyFramesWorkAndInvalidIdsAreIgnored() {
        assertEquals(
            listOf(null to "legacy\nsecond line", null to "new"),
            frames("data: legacy\ndata: second line\n\nid: invalid\ndata: new\n\n"),
        )
    }

    private fun frames(input: String): List<Pair<String?, String?>> = buildList {
        readSseFrames(input.reader().buffered()) { id, text -> add(id to text) }
    }
}
