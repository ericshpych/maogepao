package com.ericshpy.maogepao.platform

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationSoundGateTest {

    @Test
    fun `first chime plays immediately`() {
        val gate = NotificationSoundGate()
        assertTrue(gate.tryAcquire(nowMs = 0L, enabled = true, audible = true))
    }

    @Test
    fun `burst inside the interval is merged into one chime`() {
        val gate = NotificationSoundGate(minIntervalMs = 4_000L)
        assertTrue(gate.tryAcquire(nowMs = 0L, enabled = true, audible = true))
        assertFalse(gate.tryAcquire(nowMs = 1L, enabled = true, audible = true))
        assertFalse(gate.tryAcquire(nowMs = 3_999L, enabled = true, audible = true))
    }

    @Test
    fun `chime plays again after the interval`() {
        val gate = NotificationSoundGate(minIntervalMs = 4_000L)
        assertTrue(gate.tryAcquire(nowMs = 0L, enabled = true, audible = true))
        assertTrue(gate.tryAcquire(nowMs = 4_000L, enabled = true, audible = true))
    }

    @Test
    fun `disabled switch suppresses the chime`() {
        val gate = NotificationSoundGate()
        assertFalse(gate.tryAcquire(nowMs = 0L, enabled = false, audible = true))
    }

    @Test
    fun `silent or dnd does not consume the interval`() {
        val gate = NotificationSoundGate(minIntervalMs = 4_000L)
        assertFalse(gate.tryAcquire(nowMs = 0L, enabled = true, audible = false))
        assertTrue(gate.tryAcquire(nowMs = 10L, enabled = true, audible = true))
    }
}
