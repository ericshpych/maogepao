package com.ericshpy.maogepao.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PairingClipboardTest {
    @Test
    fun acceptsCompleteBridgeUriAndDecodesToken() {
        assertEquals(
            PairingClipboard.Result.Valid("bridge.local", 8787, "abc+/def_123="),
            PairingClipboard.parse("  maopao://bridge.local:8787?token=abc+%2Fdef_123%3D\n"),
        )
    }

    @Test
    fun acceptsCompleteLegacyChineseOrEnglishBlock() {
        val result = PairingClipboard.Result.Valid("192.168.1.20", 8787, "fixture_token")
        assertEquals(result, PairingClipboard.parse("Mac 主机：192.168.1.20\r\n端口：8787\r\nToken：fixture_token"))
        assertEquals(result, PairingClipboard.parse("HOST: 192.168.1.20\nPort: 8787\nTOKEN: fixture_token"))
    }

    @Test
    fun rejectsBlankDownloadAndUnrelatedClipboardText() {
        val examples = listOf(
            null, "", "   ", "https://github.com/ericshpych/maogepao/releases",
            "http://bridge.local:8787/events?token=fixture", "192.168.1.20:8787", "fixture_token",
        )
        examples.forEach { assertTrue(PairingClipboard.parse(it) is PairingClipboard.Result.Invalid) }
    }

    @Test
    fun rejectsAmbiguousIncompleteAndInvalidUriRatherThanReplacingAnyFields() {
        val examples = listOf(
            "maopao://bridge.local?token=test", "maopao://bridge.local:0?token=test",
            "maopao://bridge.local:65536?token=test", "maopao://bridge.local:8a?token=test",
            "maopao://999.1.2.3:8787?token=test", "maopao://bridge.local:8787?token=",
            "maopao://bridge.local:8787?token=foo%20bar", "maopao://bridge.local:8787?token=test&token=other",
            "maopao://bridge.local:8787/events?token=test", "maopao://user@bridge.local:8787?token=test",
            "maopao://bridge.local:8787?token=test#fragment",
            "Host: bridge.local\nPort: 8787", "Host: bridge.local\nPort: 8787\nIP: other\nToken: test",
            "Host: bridge.local\nPort: 87a87\nToken: test",
        )
        examples.forEach { assertTrue("Expected invalid fixture: $it", PairingClipboard.parse(it) is PairingClipboard.Result.Invalid) }
    }

    @Test
    fun neverIncludesClipboardTokenInResultDebugText() {
        val valid = PairingClipboard.parse("maopao://bridge.local:8787?token=secret_fixture")
        val invalid = PairingClipboard.parse("maopao://bridge.local:8787?token=secret_fixture%20")
        assertFalse(valid.toString().contains("secret_fixture"))
        assertFalse(invalid.toString().contains("secret_fixture"))
    }
}
