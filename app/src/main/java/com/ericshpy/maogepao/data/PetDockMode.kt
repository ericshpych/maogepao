package com.ericshpy.maogepao.data

/**
 * A user-selected local perch, relative to the pet's own spatial window.
 * It does not identify, track or attach to any other application's window.
 */
enum class PetDockMode(val homeDp: Float, val radiusDp: Float) {
    Free(0f, 72f),
    Left(-44f, 20f),
    Right(44f, 20f);

    /** Map the existing four-skin gait destinations into this mode's safe band. */
    fun patrolDestination(freeDestinationDp: Float): Float =
        homeDp + (freeDestinationDp / Free.radiusDp).coerceIn(-1f, 1f) * radiusDp

    /** A short perch step should not stretch the wider free-roam animation. */
    fun travelDuration(originalMs: Int, hopCount: Int): Int =
        if (this == Free) originalMs else minOf(originalMs, hopCount.coerceAtLeast(1) * 650)

    companion object {
        fun fromStored(value: String?): PetDockMode =
            entries.firstOrNull { it.name == value } ?: Free
    }
}
