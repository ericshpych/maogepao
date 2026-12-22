package com.ericshpy.maogepao.content

import kotlin.random.Random

/** A bounded, local behavior vocabulary. No camera, focus tracking or timers in the service. */
internal object PetCompanionship {
    const val GREET_MS = 1_550L

    enum class Pose { Neutral, Stroll, Notice, Stretch, Rest, Greet }

    data class Beat(
        val pose: Pose,
        val holdMs: Long,
        val leg: PetPatrol.Leg? = null,
    )

    fun canInteract(sighted: Boolean, panelOpen: Boolean, hasPreview: Boolean): Boolean =
        sighted && !panelOpen && !hasPreview

    fun nextBeat(
        previous: Pose,
        nextDirection: Int,
        random: Random = Random.Default,
    ): Beat {
        // Vary the order, but never repeat a conspicuous action back-to-back.
        val poses = listOf(Pose.Stroll, Pose.Stroll, Pose.Notice, Pose.Stretch, Pose.Rest, Pose.Rest)
            .filter { it != previous }
        return when (val pose = poses[random.nextInt(poses.size)]) {
            Pose.Stroll -> Beat(pose, random.nextLong(1_800L, 3_601L), PetPatrol.nextLeg(nextDirection, random))
            Pose.Notice -> Beat(pose, random.nextLong(2_100L, 3_801L))
            Pose.Stretch -> Beat(pose, random.nextLong(1_150L, 1_951L))
            Pose.Rest -> Beat(pose, random.nextLong(4_200L, 8_001L))
            else -> error("Only autonomous poses are scheduled")
        }
    }
}
