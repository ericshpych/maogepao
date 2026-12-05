package com.pico.notificationpet.platform

/** Tracks whether any app Activity is started (i.e. the app is visible somewhere). */
object AppVisibility {
    private var startedCount = 0

    @Volatile
    var isForeground: Boolean = false
        private set

    @Synchronized
    fun onActivityStarted() {
        startedCount += 1
        isForeground = true
    }

    @Synchronized
    fun onActivityStopped() {
        startedCount = (startedCount - 1).coerceAtLeast(0)
        isForeground = startedCount > 0
    }
}
