package com.ericshpy.maogepao.platform

/** Tracks Activity starts for service startup and debug checks, not pet visibility. */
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
