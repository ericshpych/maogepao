package com.ericshpy.maogepao

import com.ericshpy.maogepao.content.PiaopiaoEyes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PiaopiaoEyesTest {
    @Test
    fun eyeShapeNarrowsAndUsesAVisibleClosedSpriteAtTheBlinkTarget() {
        assertEquals(PiaopiaoEyes.Frame(closed = false, scaleY = 1f), PiaopiaoEyes.frame(1f, 0f))
        assertEquals(PiaopiaoEyes.Frame(closed = false, scaleY = 0.5f), PiaopiaoEyes.frame(0.5f, 0f))
        assertEquals(PiaopiaoEyes.Frame(closed = true, scaleY = 1f), PiaopiaoEyes.frame(0.10f, 0f))
    }

    @Test
    fun greetingAndBlinkNeverCollapseTheEyeSprite() {
        val greeting = PiaopiaoEyes.frame(1f, 1f)
        assertFalse(greeting.closed)
        assertTrue(greeting.scaleY in 0.65f..0.70f)
        for (happy in listOf(0f, 0.5f, 1f)) {
            for (step in 0..100) {
                val frame = PiaopiaoEyes.frame(step / 100f, happy)
                assertTrue(frame.scaleY in 0.24f..1f)
            }
            assertTrue(PiaopiaoEyes.frame(0.10f, happy).closed)
        }
    }
}
