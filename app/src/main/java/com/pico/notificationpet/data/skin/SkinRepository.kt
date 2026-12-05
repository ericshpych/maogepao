package com.pico.notificationpet.data.skin

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SkinRepository(context: Context) {

    private val assets = context.applicationContext.assets
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    val skins: List<SkinPack> = loadSkins().ifEmpty { listOf(fallbackSkin) }

    private val _selectedId = MutableStateFlow(resolveInitialId())
    val selectedId: StateFlow<String> = _selectedId.asStateFlow()

    val selectedSkin: SkinPack
        get() = skins.firstOrNull { it.id == _selectedId.value } ?: skins.first()

    private val bitmapCache = mutableMapOf<String, ImageBitmap>()

    fun selectSkin(id: String) {
        if (id == _selectedId.value) return
        if (skins.none { it.id == id }) return
        prefs.edit().putString(KEY_SELECTED_SKIN, id).apply()
        _selectedId.value = id
    }

    fun image(skin: SkinPack, key: String): ImageBitmap? {
        val path = skin.layers[key] ?: return null
        val cacheKey = "${skin.id}|$path"
        bitmapCache[cacheKey]?.let { return it }
        return runCatching {
            assets.open("skins/${skin.id}/$path").use { stream ->
                BitmapFactory.decodeStream(
                    stream,
                    null,
                    BitmapFactory.Options().apply { inScaled = false },
                )
            }?.asImageBitmap()
        }.getOrNull()?.also { bitmapCache[cacheKey] = it }
    }

    private fun resolveInitialId(): String {
        val persisted = prefs.getString(KEY_SELECTED_SKIN, DEFAULT_SKIN_ID)
        if (persisted != null && skins.any { it.id == persisted }) return persisted
        return skins.firstOrNull { it.id == DEFAULT_SKIN_ID }?.id
            ?: skins.first().id
    }

    private fun loadSkins(): List<SkinPack> {
        val folders = runCatching { assets.list("skins")?.toList().orEmpty() }
            .getOrDefault(emptyList())
        val parsed = folders.mapNotNull { folder ->
            val manifest = runCatching {
                assets.open("skins/$folder/manifest.json").bufferedReader().use { it.readText() }
            }.getOrNull() ?: return@mapNotNull null
            SkinManifestParser.parse(folder, manifest)
        }
        return parsed.sortedBy { pack ->
            SKIN_ORDER.indexOf(pack.id).let { if (it < 0) SKIN_ORDER.size else it }
        }
    }

    companion object {
        const val DEFAULT_SKIN_ID = "grok"
        private const val PREFS_NAME = "notification_pet"
        private const val KEY_SELECTED_SKIN = "selected_skin"
        private val SKIN_ORDER = listOf("grok", "mianmian", "piaopiao", "onigiri")

        private val fallbackSkin = SkinPack(
            id = "onigiri",
            name = "饭团",
            subtitle = "奶白海苔饭团",
            renderer = SkinRenderer.Onigiri,
            canvas = SkinCanvas(80f, 80f),
            scale = 1f,
            halo = false,
            layers = emptyMap(),
            layerOrder = emptyList(),
            status = SkinStatusStyle.Dot(
                SkinAnchor(0.80f, 0.84f),
                7f,
                0xFF8FC9A2.toInt(),
                0xFFE8C98A.toInt(),
                0xFFD9A79B.toInt(),
            ),
            badge = SkinBadgeStyle.Dot(
                SkinAnchor(0.83f, 0.16f),
                14f,
                18f,
                9f,
                8f,
                0xFFFF5A5F.toInt(),
                0xFFFFFFFF.toInt(),
                0xFFFFFFFF.toInt(),
            ),
            animation = SkinAnimation(),
        )
    }
}
