package com.ericshpy.maogepao.content

import kotlin.random.Random

/** Offsets the pet art within its existing window. Never moves a Spatial container. */
internal object PetPatrol {
    const val MAX_OFFSET_DP = 72
    const val RETURN_MS = 150
    const val PREVIEW_LEAD_MS = 220L

    fun canRoam(enabled: Boolean, sighted: Boolean, panelOpen: Boolean, hasPreview: Boolean): Boolean =
        enabled && sighted && !panelOpen && !hasPreview

    data class Leg(val destinationDp: Float, val pauseMs: Long, val travelMs: Int)

    fun nextLeg(direction: Int, random: Random = Random.Default): Leg {
        val side = if (direction < 0) -1 else 1
        return Leg(
            destinationDp = side * random.nextInt(38, MAX_OFFSET_DP + 1).toFloat(),
            pauseMs = random.nextLong(5_000L, 11_001L),
            travelMs = random.nextInt(2_250, 3_401),
        )
    }
}
