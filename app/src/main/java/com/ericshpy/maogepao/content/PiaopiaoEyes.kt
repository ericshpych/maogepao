package com.ericshpy.maogepao.content

/** Piaopiao has no happy sprite. Keep one eye sprite opaque at all times. */
internal object PiaopiaoEyes {
    data class Frame(val closed: Boolean, val scaleY: Float)

    fun frame(blink: Float, happy: Float): Frame {
        // A greeting slightly squints the open sprite instead of fading it away.
        val aperture = minOf(blink.coerceIn(0f, 1f), 1f - 0.32f * happy.coerceIn(0f, 1f))
        return if (aperture <= 0.18f) {
            Frame(closed = true, scaleY = 1f)
        } else {
            Frame(closed = false, scaleY = aperture.coerceAtLeast(0.24f))
        }
    }
}
