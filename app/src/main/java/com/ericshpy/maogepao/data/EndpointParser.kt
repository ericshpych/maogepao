package com.ericshpy.maogepao.data

import java.net.URI
import java.net.URLDecoder

/**
 * Parses whatever the user pastes into any endpoint field. The Mac app copies a
 * single-line `maopao://host:port?token=...` string, but users may also paste the
 * older multi-line "IP / 端口 / Token" block, a plain `host:port`, a full http
 * URL, a bare IP, or a bare token.
 */
data class ParsedEndpoint(
    val host: String? = null,
    val port: Int? = null,
    val token: String? = null,
    val error: String? = null,
    val recognized: Boolean = false,
)

object EndpointParser {

    private const val DEFAULT_PORT = 8787
    private val ipv4 = Regex("""^\d{1,3}(?:\.\d{1,3}){3}$""")
    private val hostName = Regex("""^[A-Za-z0-9](?:[A-Za-z0-9.-]*[A-Za-z0-9])?$""")
    private val tokenValue = Regex("""^[A-Za-z0-9._~+/=-]{12,}$""")
    private val scheme = Regex("""^[A-Za-z][A-Za-z0-9+.-]*://""")
    private val hostPort = Regex("""^([^:/\s]+):(\d{1,5})$""")
    private val labeledLine = Regex(
        """^(Mac\s*主机|主机|IP|Host|端口|Port|Token|令牌)\s*:\s*(.*)$""",
        RegexOption.IGNORE_CASE,
    )

    /** Validates a host that is about to be saved. Returns null when valid. */
    fun hostError(raw: String): String? {
        val host = raw.trim()
        if (host.isEmpty()) return "IP/主机不能为空"
        if (host.any { it == '\n' || it == '\r' || it.isWhitespace() }) {
            return "IP/主机不能包含空格或换行"
        }
        if (host.any { it.code > 127 }) {
            return "IP/主机不能包含中文或特殊字符"
        }
        if (!hostName.matches(host) || host.contains("..") ||
            host.startsWith(".") || host.endsWith(".") ||
            host.startsWith("-") || host.endsWith("-")
        ) {
            return "IP/主机格式无效"
        }
        if (host.all { it.isDigit() || it == '.' }) {
            val parts = host.split(".")
            if (parts.size != 4) return "IPv4 地址无效"
            for (part in parts) {
                val value = part.toIntOrNull()
                if (value == null || value !in 0..255) return "IPv4 地址无效"
            }
        }
        return null
    }

    fun portError(port: Int?): String? {
        if (port == null) return null
        return if (port in 1..65535) null else "端口需在 1-65535 之间"
    }

    /**
     * @param preferToken when the text is a bare token-like string, treat it as
     * a token even if shorter. Set for the token/port fields; the host field
     * keeps such text as a host while the user is still typing.
     */
    fun parse(rawInput: String, preferToken: Boolean = false): ParsedEndpoint {
        val raw = rawInput.replace('：', ':').trim()
        if (raw.isEmpty()) return ParsedEndpoint()

        if (scheme.containsMatchIn(raw)) return parseUri(raw)
        if (raw.contains('\n') || raw.contains('\r')) return parseLines(raw)

        val hostPortMatch = hostPort.matchEntire(raw)
        if (hostPortMatch != null) {
            val host = hostPortMatch.groupValues[1]
            val port = hostPortMatch.groupValues[2].toIntOrNull()
            val error = hostError(host) ?: portError(port)
            return ParsedEndpoint(
                host = host,
                port = if (error == null) port else null,
                error = error,
                recognized = true,
            )
        }

        if (ipv4.matches(raw)) {
            return ParsedEndpoint(host = raw, error = hostError(raw), recognized = true)
        }

        if (tokenValue.matches(raw) && !ipv4.matches(raw) && (preferToken || raw.length >= 24)) {
            return ParsedEndpoint(token = raw, recognized = true)
        }

        val loose = parseLoose(raw)
        if (loose != null) return loose

        if (raw.any { it.isWhitespace() } || raw.any { it.code > 127 }) {
            return ParsedEndpoint(
                error = "无法识别连接信息；IP 不能包含空格、换行或中文",
                recognized = true,
            )
        }
        return ParsedEndpoint()
    }

    private fun parseUri(raw: String): ParsedEndpoint {
        return try {
            val uri = URI(raw)
            val host = uri.host
            val port = if (uri.port in 1..65535) uri.port else DEFAULT_PORT
            val token = queryParam(uri.rawQuery, "token")
            if (host.isNullOrBlank()) {
                ParsedEndpoint(error = "连接串缺少主机地址", recognized = true)
            } else {
                val error = hostError(host) ?: portError(port)
                ParsedEndpoint(
                    host = host,
                    port = if (error == null) port else null,
                    token = token,
                    error = error,
                    recognized = true,
                )
            }
        } catch (_: Exception) {
            ParsedEndpoint(error = "连接串格式无效", recognized = true)
        }
    }

    private fun parseLines(raw: String): ParsedEndpoint {
        var host: String? = null
        var port: Int? = null
        var token: String? = null
        var sawLabel = false

        for (line in raw.split('\n', '\r').map { it.trim() }.filter { it.isNotEmpty() }) {
            val labeled = labeledLine.matchEntire(line)
            if (labeled != null) {
                sawLabel = true
                val label = labeled.groupValues[1].lowercase()
                val value = labeled.groupValues[2].trim()
                when {
                    label == "端口" || label == "port" ->
                        port = value.filter(Char::isDigit).take(5).toIntOrNull()
                    label == "token" || label == "令牌" ->
                        token = value.ifBlank { null }
                    else -> host = value.ifBlank { null }
                }
                continue
            }
            if (host == null && ipv4.matches(line)) {
                host = line
                continue
            }
            val hp = hostPort.matchEntire(line)
            if (hp != null && host == null) {
                host = hp.groupValues[1]
                port = hp.groupValues[2].toIntOrNull()
                continue
            }
            if (token == null && tokenValue.matches(line) && line.length >= 16) {
                token = line
            }
        }

        if (host == null) {
            return parseLoose(raw)
                ?: ParsedEndpoint(
                    error = "没有识别到 IP/主机，请检查粘贴内容",
                    recognized = sawLabel,
                )
        }
        val error = hostError(host) ?: portError(port)
        return ParsedEndpoint(
            host = host,
            port = if (error == null) port else null,
            token = token,
            error = error,
            recognized = true,
        )
    }

    /** Pulls host/port/token out of messy single-line text that still contains an IPv4. */
    private fun parseLoose(raw: String): ParsedEndpoint? {
        val ip = Regex("""\b(\d{1,3}(?:\.\d{1,3}){3})\b""")
            .find(raw)?.groupValues?.get(1) ?: return null
        val port = Regex("""(?:端口|port)\s*:?\s*(\d{1,5})""", RegexOption.IGNORE_CASE)
            .find(raw)?.groupValues?.get(1)?.toIntOrNull()
        val token = Regex("""(?:token|令牌)\s*:?\s*([^\s]+)""", RegexOption.IGNORE_CASE)
            .find(raw)?.groupValues?.get(1)
            ?: Regex("""\b([A-Za-z0-9_-]{24,})\b""").find(raw)?.groupValues?.get(1)
        val error = hostError(ip) ?: portError(port)
        return ParsedEndpoint(
            host = ip,
            port = if (error == null) port else null,
            token = token,
            error = error,
            recognized = true,
        )
    }

    private fun queryParam(query: String?, name: String): String? {
        if (query.isNullOrBlank()) return null
        val value = query.split('&')
            .firstOrNull { it.substringBefore('=') == name }
            ?.substringAfter('=', "")
        if (value.isNullOrBlank()) return null
        return try {
            URLDecoder.decode(value, "UTF-8")
        } catch (_: Exception) {
            value
        }
    }
}
