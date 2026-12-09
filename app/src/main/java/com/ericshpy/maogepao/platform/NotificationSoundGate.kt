package com.ericshpy.maogepao.platform

/**
 * Decides whether a new notification should produce a chime.
 *
 * Consecutive notifications are merged into one sound by enforcing a minimum
 * interval between two chimes. Suppressed attempts (switch off, silent mode,
 * Do Not Disturb) do not consume the interval, so the next audible notification
 * still rings.
 */
class NotificationSoundGate(
    private val minIntervalMs: Long = DEFAULT_MIN_INTERVAL_MS,
) {

    private var lastPlayedAtMs: Long? = null

    fun tryAcquire(nowMs: Long, enabled: Boolean, audible: Boolean): Boolean {
        if (!enabled || !audible) return false
        val last = lastPlayedAtMs
        if (last != null && nowMs - last < minIntervalMs) return false
        lastPlayedAtMs = nowMs
        return true
    }

    companion object {
        const val DEFAULT_MIN_INTERVAL_MS = 4_000L
    }
}
