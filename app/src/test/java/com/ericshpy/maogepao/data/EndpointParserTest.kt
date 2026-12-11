package com.ericshpy.maogepao.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EndpointParserTest {

    @Test
    fun parsesMultilineLabelBlock() {
        val parsed = EndpointParser.parse(
            "Mac 主机：10.254.46.86\n端口：8787\nToken：0dgWFoPCyDIyFvJqt0NqgVF1naCJQnhk",
        )
        assertEquals("10.254.46.86", parsed.host)
        assertEquals(8787, parsed.port)
        assertEquals("0dgWFoPCyDIyFvJqt0NqgVF1naCJQnhk", parsed.token)
        assertNull(parsed.error)
        assertTrue(parsed.recognized)
    }

    @Test
    fun parsesMaopaoUri() {
        val parsed = EndpointParser.parse(
            "maopao://10.254.46.86:8787?token=0dgWFoPCyDIyFvJqt0NqgVF1naCJQnhk",
        )
        assertEquals("10.254.46.86", parsed.host)
        assertEquals(8787, parsed.port)
        assertEquals("0dgWFoPCyDIyFvJqt0NqgVF1naCJQnhk", parsed.token)
        assertNull(parsed.error)
    }

    @Test
    fun parsesHttpUrlWithPathAndEncodedToken() {
        val parsed = EndpointParser.parse(
            "http://10.254.46.86:8787/events?token=abc%2Fdef_123",
        )
        assertEquals("10.254.46.86", parsed.host)
        assertEquals(8787, parsed.port)
        assertEquals("abc/def_123", parsed.token)
        assertNull(parsed.error)
    }

    @Test
    fun parsesHostPort() {
        val parsed = EndpointParser.parse("10.254.46.86:8787")
        assertEquals("10.254.46.86", parsed.host)
        assertEquals(8787, parsed.port)
        assertNull(parsed.error)
        assertTrue(parsed.recognized)
    }

    @Test
    fun parsesBareHostAndBareToken() {
        val host = EndpointParser.parse("10.254.46.86")
        assertEquals("10.254.46.86", host.host)
        assertNull(host.error)

        val token = EndpointParser.parse("0dgWFoPCyDIyFvJqt0NqgVF1naCJQnhk", preferToken = true)
        assertEquals("0dgWFoPCyDIyFvJqt0NqgVF1naCJQnhk", token.token)
        assertNull(token.error)
    }

    @Test
    fun extractsFromDirtyPastedBlock() {
        // This is the exact shape that used to be stored as a multi-line host.
        val parsed = EndpointParser.parse(
            "10.254.46.86\n端口：8787\nToken：0dgWFoPCyDIyFvJqt0NqgVF1naCJQnhk",
        )
        assertEquals("10.254.46.86", parsed.host)
        assertEquals(8787, parsed.port)
        assertEquals("0dgWFoPCyDIyFvJqt0NqgVF1naCJQnhk", parsed.token)
        assertNull(parsed.error)
    }

    @Test
    fun rejectsIllegalHostCharacters() {
        assertNotNull(EndpointParser.hostError("10.254.46.86\n端口：8787"))
        assertNotNull(EndpointParser.hostError("10.254.46.86 端口：8787"))
        assertNotNull(EndpointParser.hostError("我的 Mac"))
        assertNull(EndpointParser.hostError("10.254.46.86"))
    }

    @Test
    fun rejectsInvalidPortAndIpv4() {
        val badPort = EndpointParser.parse("10.254.46.86:70000")
        assertNotNull(badPort.error)

        val badIp = EndpointParser.parse("999.1.1.1")
        assertNotNull(badIp.error)
        assertFalse(badIp.error.isNullOrBlank())
    }

    @Test
    fun leavesPartialTypingAlone() {
        val partial = EndpointParser.parse("10.254")
        assertFalse(partial.recognized)
        assertNull(partial.error)
    }
}
