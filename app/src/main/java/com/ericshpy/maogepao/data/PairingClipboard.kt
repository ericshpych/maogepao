package com.ericshpy.maogepao.data

import java.net.URI
import java.util.Locale

/**
 * Parses only a complete Bridge connection payload. This is the explicit clipboard
 * action's stricter contract; manual fields still use [EndpointParser].
 */
internal object PairingClipboard {
    sealed interface Result {
        data class Valid(val host: String, val port: Int, val token: String) : Result {
            override fun toString() = "Valid(host=<redacted>, port=$port, token=<redacted>)"
        }
        data class Invalid(val message: String) : Result
    }

    private val digits = Regex("[0-9]{1,5}")
    private val tokenCharacters = Regex("[A-Za-z0-9._~+/=-]{1,512}")
    private val uriAuthority = Regex("([A-Za-z0-9.-]+):([0-9]{1,5})")
    private val labels = mapOf(
        "mac 主机" to "host", "主机" to "host", "ip" to "host", "host" to "host",
        "端口" to "port", "port" to "port",
        "令牌" to "token", "token" to "token",
    )

    fun parse(raw: CharSequence?): Result {
        if (raw == null || raw.isBlank()) return Result.Invalid("剪贴板没有连接串。")
        if (raw.length > 4096) return invalidFormat()
        val value = raw.toString().trim()
        return if (value.startsWith("maopao://", ignoreCase = true)) parseUri(value)
        else parseLegacyBlock(value)
    }

    private fun parseUri(value: String): Result {
        val uri = runCatching { URI(value) }.getOrNull() ?: return invalidFormat()
        if (uri.rawPath.orEmpty().isNotEmpty() || uri.rawFragment != null) return invalidFormat()
        val authority = uriAuthority.matchEntire(uri.rawAuthority.orEmpty()) ?: return invalidFormat()
        val rawQuery = uri.rawQuery.orEmpty()
        if (!rawQuery.startsWith("token=") || rawQuery.contains('&')) return invalidFormat()
        // URI decodes percent escapes but keeps literal '+' intact (not form encoding).
        val token = uri.query.substringAfter("token=")
        return validate(authority.groupValues[1], authority.groupValues[2], token)
    }

    private fun parseLegacyBlock(value: String): Result {
        val found = mutableMapOf<String, String>()
        for (line in value.lineSequence().map(String::trim).filter(String::isNotEmpty)) {
            val delimiter = line.indexOfFirst { it == ':' || it == '：' }
            if (delimiter < 0) return invalidFormat()
            val label = line.substring(0, delimiter).trim().lowercase(Locale.ROOT)
            val key = labels[label] ?: return invalidFormat()
            if (found.put(key, line.substring(delimiter + 1).trim()) != null) return invalidFormat()
        }
        return validate(
            found["host"] ?: return invalidFormat(),
            found["port"] ?: return invalidFormat(),
            found["token"] ?: return invalidFormat(),
        )
    }

    private fun validate(host: String, portText: String, token: String): Result {
        EndpointParser.hostError(host)?.let { return Result.Invalid(it) }
        val port = portText.takeIf(digits::matches)?.toIntOrNull()
        if (port == null || port !in 1..65535) return Result.Invalid("端口需在 1–65535 之间。")
        if (!tokenCharacters.matches(token)) return Result.Invalid("Token 缺失或格式无效，请重新复制完整连接串。")
        return Result.Valid(host, port, token)
    }

    private fun invalidFormat() = Result.Invalid(
        "未识别到完整连接串。请在 Mac Bridge 点「复制连接串」，或手动填写 IP、端口和 Token。",
    )
}
