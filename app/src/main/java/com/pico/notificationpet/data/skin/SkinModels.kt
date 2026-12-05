package com.pico.notificationpet.data.skin

import org.json.JSONArray
import org.json.JSONObject

enum class SkinRenderer {
    Layered,
    Onigiri,
}

data class SkinCanvas(val widthDp: Float, val heightDp: Float)

data class SkinAnchor(val x: Float, val y: Float)

sealed interface SkinStatusStyle {
    data class Layered(
        val glowConnected: String?,
        val glowConnecting: String?,
        val connected: String,
        val connecting: String,
        val disconnected: String,
        val pulse: Boolean,
    ) : SkinStatusStyle

    data class Dot(
        val anchor: SkinAnchor,
        val sizeDp: Float,
        val connected: Int,
        val connecting: Int,
        val disconnected: Int,
    ) : SkinStatusStyle
}

sealed interface SkinBadgeStyle {
    data class Layered(
        val regular: String,
        val wide: String,
        val anchor: SkinAnchor,
        val textSizeSp: Float,
        val wideTextSizeSp: Float,
        val textColor: Int,
    ) : SkinBadgeStyle

    data class Dot(
        val anchor: SkinAnchor,
        val sizeDp: Float,
        val wideSizeDp: Float,
        val textSizeSp: Float,
        val wideTextSizeSp: Float,
        val background: Int,
        val textColor: Int,
        val border: Int,
    ) : SkinBadgeStyle
}

data class SkinAnimation(
    val breathScale: Float = 0.018f,
    val breathPeriodMs: Int = 3200,
    val blinkMinMs: Long = 3_000L,
    val blinkMaxMs: Long = 6_000L,
    val floatDp: Float = 1.4f,
    val hopHeightDp: Float = 12f,
    val hopDurationMs: Int = 520,
    val notifyHopHeightDp: Float = 20f,
    val notifyHopDurationMs: Int = 560,
    val squash: Float = 0.10f,
    val roamRadiusDp: Float = 10f,
    val roamPauseMinMs: Long = 1_800L,
    val roamPauseMaxMs: Long = 3_600L,
)

data class SkinPack(
    val id: String,
    val name: String,
    val subtitle: String,
    val renderer: SkinRenderer,
    val canvas: SkinCanvas,
    val scale: Float,
    val halo: Boolean,
    val layers: Map<String, String>,
    val layerOrder: List<String>,
    val status: SkinStatusStyle,
    val badge: SkinBadgeStyle,
    val animation: SkinAnimation,
)

object SkinManifestParser {

    fun parse(folderId: String, raw: String): SkinPack? = runCatching {
        val json = JSONObject(raw)
        val canvas = json.optJSONObject("canvas")
        val layersJson = json.optJSONObject("layers")
        val layers = buildMap {
            if (layersJson != null) {
                val keys = layersJson.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val value = layersJson.optString(key)
                    if (value.isNotBlank()) put(key, value)
                }
            }
        }
        val layerOrder = json.optJSONArray("layerOrder").toStringList()
            .ifEmpty { layers.keys.toList() }
        SkinPack(
            id = json.optString("id", folderId),
            name = json.optString("name", folderId),
            subtitle = json.optString("subtitle", ""),
            renderer = when (json.optString("renderer", "layered")) {
                "onigiri" -> SkinRenderer.Onigiri
                else -> SkinRenderer.Layered
            },
            canvas = SkinCanvas(
                widthDp = canvas?.optDouble("widthDp", 80.0)?.toFloat() ?: 80f,
                heightDp = canvas?.optDouble("heightDp", 80.0)?.toFloat() ?: 80f,
            ),
            scale = json.optDouble("scale", 1.0).toFloat().coerceIn(0.5f, 2f),
            halo = json.optBoolean("halo", false),
            layers = layers,
            layerOrder = layerOrder,
            status = parseStatus(json.optJSONObject("status")),
            badge = parseBadge(json.optJSONObject("badge")),
            animation = parseAnimation(json.optJSONObject("animation")),
        )
    }.getOrNull()

    private fun parseStatus(json: JSONObject?): SkinStatusStyle {
        if (json == null) {
            return defaultDotStatus()
        }
        return when (json.optString("style", "dot")) {
            "layered" -> SkinStatusStyle.Layered(
                glowConnected = json.optString("glowConnected").ifBlank { null },
                glowConnecting = json.optString("glowConnecting").ifBlank { null },
                connected = json.optString("connected", "statusLightConnected"),
                connecting = json.optString("connecting", "statusLightConnecting"),
                disconnected = json.optString("disconnected", "statusLightDisconnected"),
                pulse = json.optBoolean("pulse", true),
            )
            else -> {
                val colors = json.optJSONObject("colors")
                SkinStatusStyle.Dot(
                    anchor = parseAnchor(json.optJSONObject("anchor"), 0.80f, 0.84f),
                    sizeDp = json.optDouble("sizeDp", 7.0).toFloat(),
                    connected = parseColor(colors?.optString("connected"), 0xFF8FC9A2),
                    connecting = parseColor(colors?.optString("connecting"), 0xFFE8C98A),
                    disconnected = parseColor(colors?.optString("disconnected"), 0xFFD9A79B),
                )
            }
        }
    }

    private fun parseBadge(json: JSONObject?): SkinBadgeStyle {
        if (json == null) {
            return defaultDotBadge()
        }
        return when (json.optString("style", "dot")) {
            "layered" -> SkinBadgeStyle.Layered(
                regular = json.optString("regular", "badge"),
                wide = json.optString("wide", "badgeWide"),
                anchor = parseAnchor(json.optJSONObject("anchor"), 0.775f, 0.283f),
                textSizeSp = json.optDouble("textSizeSp", 9.0).toFloat(),
                wideTextSizeSp = json.optDouble("wideTextSizeSp", 8.0).toFloat(),
                textColor = parseColor(json.optString("textColor"), 0xFFFFFFFF),
            )
            else -> SkinBadgeStyle.Dot(
                anchor = parseAnchor(json.optJSONObject("anchor"), 0.86f, 0.16f),
                sizeDp = json.optDouble("sizeDp", 14.0).toFloat(),
                wideSizeDp = json.optDouble("wideSizeDp", 18.0).toFloat(),
                textSizeSp = json.optDouble("textSizeSp", 9.0).toFloat(),
                wideTextSizeSp = json.optDouble("wideTextSizeSp", 8.0).toFloat(),
                background = parseColor(json.optString("background"), 0xFFFF5A5F),
                textColor = parseColor(json.optString("textColor"), 0xFFFFFFFF),
                border = parseColor(json.optString("border"), 0xFFFFFFFF),
            )
        }
    }

    private fun parseAnimation(json: JSONObject?): SkinAnimation {
        if (json == null) return SkinAnimation()
        return SkinAnimation(
            breathScale = json.optDouble("breathScale", 0.018).toFloat(),
            breathPeriodMs = json.optInt("breathPeriodMs", 3200),
            blinkMinMs = json.optLong("blinkMinMs", 3_000L),
            blinkMaxMs = json.optLong("blinkMaxMs", 6_000L),
            floatDp = json.optDouble("floatDp", 1.4).toFloat(),
            hopHeightDp = json.optDouble("hopHeightDp", 12.0).toFloat(),
            hopDurationMs = json.optInt("hopDurationMs", 520),
            notifyHopHeightDp = json.optDouble("notifyHopHeightDp", 20.0).toFloat(),
            notifyHopDurationMs = json.optInt("notifyHopDurationMs", 560),
            squash = json.optDouble("squash", 0.10).toFloat(),
            roamRadiusDp = json.optDouble("roamRadiusDp", 10.0).toFloat(),
            roamPauseMinMs = json.optLong("roamPauseMinMs", 1_800L),
            roamPauseMaxMs = json.optLong("roamPauseMaxMs", 3_600L),
        )
    }

    private fun parseAnchor(json: JSONObject?, fallbackX: Float, fallbackY: Float): SkinAnchor {
        return SkinAnchor(
            x = json?.optDouble("x", fallbackX.toDouble())?.toFloat() ?: fallbackX,
            y = json?.optDouble("y", fallbackY.toDouble())?.toFloat() ?: fallbackY,
        )
    }

    private fun parseColor(value: String?, fallback: Long): Int {
        val clean = value?.removePrefix("#")?.trim().orEmpty()
        val parsed = clean.toLongOrNull(16) ?: return fallback.toInt()
        return (if (clean.length == 6) 0xFF000000L or parsed else parsed).toInt()
    }

    private fun JSONArray.toStringList(): List<String> {
        val result = mutableListOf<String>()
        for (index in 0 until length()) {
            val item = optString(index)
            if (item.isNotBlank()) result += item
        }
        return result
    }

    private fun defaultDotStatus(): SkinStatusStyle.Dot = SkinStatusStyle.Dot(
        anchor = SkinAnchor(0.80f, 0.84f),
        sizeDp = 7f,
        connected = 0xFF8FC9A2.toInt(),
        connecting = 0xFFE8C98A.toInt(),
        disconnected = 0xFFD9A79B.toInt(),
    )

    private fun defaultDotBadge(): SkinBadgeStyle.Dot = SkinBadgeStyle.Dot(
        anchor = SkinAnchor(0.86f, 0.16f),
        sizeDp = 14f,
        wideSizeDp = 18f,
        textSizeSp = 9f,
        wideTextSizeSp = 8f,
        background = 0xFFFF5A5F.toInt(),
        textColor = 0xFFFFFFFF.toInt(),
        border = 0xFFFFFFFF.toInt(),
    )
}
