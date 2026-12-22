package com.ericshpy.maogepao.platform

internal enum class PreviewRoute { Bubble, System, None }

/** State of the pet window, not the activity or the currently focused app. */
data class PetWindowVisibility(
    val sighted: Boolean,
    val onstage: Boolean,
    val focused: Boolean = false,
    val previewAvailable: Boolean = true,
) {
    // A placed pet can remain in view when it loses onstage/focus. Do not
    // switch routes solely because it is partly visible; Full Space is checked
    // separately. The SDK does not tell us whether the card pixels are occluded.
    val canShowBubble: Boolean get() = sighted && previewAvailable

    internal fun previewRoute(
        isDemo: Boolean,
        isFullSpace: Boolean,
    ): PreviewRoute = when {
        !isFullSpace && canShowBubble -> PreviewRoute.Bubble
        isDemo -> PreviewRoute.None
        else -> PreviewRoute.System
    }

    fun needsSystemPreview(isDemo: Boolean, isFullSpace: Boolean = false): Boolean =
        previewRoute(isDemo, isFullSpace) == PreviewRoute.System

    companion object {
        val Hidden = PetWindowVisibility(sighted = false, onstage = false)
    }
}
