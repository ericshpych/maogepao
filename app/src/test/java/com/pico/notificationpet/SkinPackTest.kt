package com.pico.notificationpet

import com.pico.notificationpet.data.skin.SkinManifestParser
import com.pico.notificationpet.data.skin.SkinRenderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SkinPackTest {

    private val skinsDir: File = listOf(
        File("src/main/assets/skins"),
        File("app/src/main/assets/skins"),
    ).firstOrNull { it.isDirectory } ?: error("assets/skins not found")

    @Test
    fun allFourSkinsHaveValidManifestsAndLayers() {
        val ids = listOf("grok", "mianmian", "piaopiao", "onigiri")
        for (id in ids) {
            val dir = File(skinsDir, id)
            assertTrue("missing skin folder $id", dir.isDirectory)
            val manifest = File(dir, "manifest.json").readText()
            val pack = SkinManifestParser.parse(id, manifest)
            assertNotNull("manifest parse failed for $id", pack)
            pack!!
            assertEquals(id, pack.id)
            assertTrue("$id name is blank", pack.name.isNotBlank())
            assertTrue("$id canvas invalid", pack.canvas.widthDp > 0f && pack.canvas.heightDp > 0f)

            if (pack.renderer == SkinRenderer.Layered) {
                assertTrue("$id layerOrder empty", pack.layerOrder.isNotEmpty())
                for ((key, path) in pack.layers) {
                    val file = File(dir, path)
                    assertTrue("$id layer '$key' missing at $path", file.isFile)
                    if (path.endsWith(".png", ignoreCase = true)) {
                        val size = pngSize(file)
                        assertNotNull("$id layer '$key' is not a valid PNG", size)
                        assertEquals("$id layer '$key' width", 240, size!!.first)
                        assertEquals("$id layer '$key' height", 240, size.second)
                    }
                }
            }
        }
    }

    @Test
    fun qiqiIsTheDefaultSkinAndHasStatusAndBadgeLayers() {
        val dir = File(skinsDir, "grok")
        val pack = SkinManifestParser.parse("grok", File(dir, "manifest.json").readText())
        assertNotNull(pack)
        pack!!
        assertEquals("七七", pack.name)
        assertTrue(pack.layers.containsKey("eyesOpen"))
        assertTrue(pack.layers.containsKey("statusLightConnected"))
        assertTrue(pack.layers.containsKey("badge"))
    }

    private fun pngSize(file: File): Pair<Int, Int>? {
        val bytes = file.readBytes()
        if (bytes.size < 24) return null
        val signature = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
        )
        if (!bytes.copyOfRange(0, 8).contentEquals(signature)) return null
        fun intAt(offset: Int): Int =
            ((bytes[offset].toInt() and 0xFF) shl 24) or
                ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
                ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
                (bytes[offset + 3].toInt() and 0xFF)
        return intAt(16) to intAt(20)
    }
}
