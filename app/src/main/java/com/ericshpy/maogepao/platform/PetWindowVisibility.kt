package com.ericshpy.maogepao.platform

/** State of the pet window, not the activity or the currently focused app. */
data class PetWindowVisibility(
    val sighted: Boolean,
    val onstage: Boolean,
    val focused: Boolean = false,
) {
    // A partially visible window does not guarantee space for a readable bubble.
    val canShowBubble: Boolean get() = sighted && onstage

    fun needsSystemPreview(isDemo: Boolean, isFullSpace: Boolean = false): Boolean =
        !isDemo && (isFullSpace || !canShowBubble)

    companion object {
        val Hidden = PetWindowVisibility(sighted = false, onstage = false)
    }
}
