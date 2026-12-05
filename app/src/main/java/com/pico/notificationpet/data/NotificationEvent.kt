package com.pico.notificationpet.data

import org.json.JSONObject

/**
 * One notification pushed by the macOS notification bridge over SSE.
 */
data class NotificationEvent(
    val key: String,
    val source: String,
    val appName: String,
    val title: String,
    val subtitle: String?,
    val body: String,
    val timeMillis: Long,
)

internal fun parseNotification(raw: String): NotificationEvent? {
    val json = runCatching { JSONObject(raw) }.getOrNull() ?: return null
    val title = json.stringOrNull("title")
    val body = json.stringOrNull("body")
    if (title.isNullOrBlank() && body.isNullOrBlank()) return null

    val subtitle = json.stringOrNull("subtitle")
    val identifier = json.stringOrNull("identifier").orEmpty()
    val source = json.stringOrNull("source")?.lowercase().orEmpty()
        .ifBlank { sourceFromIdentifier(identifier) }

    val key = json.stringOrNull("uuid")
        ?: json.stringOrNull("rec_id")
        ?: "${identifier}_${json.optLong("timestamp", 0L)}_${title.orEmpty()}_${body.orEmpty()}".hashCode().toString()

    val rawTimestamp = json.optLong("timestamp", 0L)
    val timeMillis = when {
        rawTimestamp > 10_000_000_000L -> rawTimestamp
        rawTimestamp > 0L -> rawTimestamp * 1000L
        else -> System.currentTimeMillis()
    }

    return NotificationEvent(
        key = key,
        source = source,
        appName = appDisplayName(source, identifier),
        title = title.orEmpty(),
        subtitle = subtitle,
        body = body.orEmpty(),
        timeMillis = timeMillis,
    )
}

private fun JSONObject.stringOrNull(key: String): String? {
    if (!has(key) || isNull(key)) return null
    return optString(key).trim().ifBlank { null }
}

private fun sourceFromIdentifier(identifier: String): String {
    val id = identifier.lowercase()
    return when {
        id.contains("feishu") || id.contains("lark") -> "feishu"
        id.contains("wechat") || id.contains("xinwechat") -> "wechat"
        id.contains("trae") -> "trae"
        else -> ""
    }
}

private fun appDisplayName(source: String, identifier: String): String {
    return when (source) {
        "feishu" -> "飞书"
        "wechat" -> "微信"
        "trae" -> "Trae"
        else -> identifier.substringAfterLast('.')
            .replaceFirstChar { it.uppercase() }
            .ifBlank { "通知" }
    }
}
