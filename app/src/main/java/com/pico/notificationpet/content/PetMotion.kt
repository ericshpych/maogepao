package com.pico.notificationpet.content

import com.pico.notificationpet.data.skin.SkinPack

/**
 * One shared motion language for all four pets.
 *
 * The pets may move on different axes, but they breathe at the same period,
 * blink on the same distribution, react on the same ~0.65 s beat and stay under
 * the same amplitude caps. Personality lives in the shape of the motion, not in
 * bigger hops or faster loops.
 */
internal object PetMotionTiming {
    const val BREATH_PERIOD_MS = 4_200
    const val BLINK_MIN_MS = 4_200L
    const val BLINK_MAX_MS = 7_600L
    const val BLINK_CLOSE_MS = 90
    const val BLINK_OPEN_MS = 150
    const val IDLE_MIN_MS = 9_000L
    const val IDLE_MAX_MS = 16_000L

    /** Hard caps, also enforced in the renderer. */
    const val MAX_LIFT_DP = 4f
    const val MAX_ROTATION_DEG = 3f
    const val MAX_SQUASH = 0.10f
}

internal enum class PetMotionStyle {
    /** 七七: a light bell/head sway that decays like a small pendulum. */
    Bell,

    /** 绵绵: soft squash-and-settle, like a dough blob. */
    Squish,

    /** 飘飘: a slow, continuous float with a gentle drift. */
    Float,

    /** 饭团: a round little roll and bounce. */
    Bounce,
}

internal data class PetMotionProfile(
    val style: PetMotionStyle,
    val breathScale: Float,
    val idleTiltDeg: Float,
    val idleLiftDp: Float,
    val idleSquash: Float,
    val idleSwayDp: Float,
    val reactionTiltDeg: Float,
    val reactionLiftDp: Float,
    val reactionSquash: Float,
    val reactionSwayDp: Float,
    val statusTiltDeg: Float,
    val statusLiftDp: Float,
    val unreadTiltDeg: Float,
    val floatPeriodMs: Int,
    val pivotY: Float,
)

internal fun SkinPack.motionProfile(): PetMotionProfile = when (id) {
    "grok" -> PetMotionProfile(
        style = PetMotionStyle.Bell,
        breathScale = 0.014f,
        idleTiltDeg = 1.2f,
        idleLiftDp = 0.6f,
        idleSquash = 0.012f,
        idleSwayDp = 0.8f,
        reactionTiltDeg = 2.4f,
        reactionLiftDp = 2.0f,
        reactionSquash = 0.025f,
        reactionSwayDp = 1.0f,
        statusTiltDeg = 1.0f,
        statusLiftDp = -0.4f,
        unreadTiltDeg = 1.2f,
        floatPeriodMs = 0,
        pivotY = 0.62f,
    )

    "mianmian" -> PetMotionProfile(
        style = PetMotionStyle.Squish,
        breathScale = 0.018f,
        idleTiltDeg = 0.4f,
        idleLiftDp = 0.3f,
        idleSquash = 0.055f,
        idleSwayDp = 0.2f,
        reactionTiltDeg = 0.5f,
        reactionLiftDp = 2.0f,
        reactionSquash = 0.09f,
        reactionSwayDp = 0.2f,
        statusTiltDeg = 0.5f,
        statusLiftDp = -0.2f,
        unreadTiltDeg = 0.6f,
        floatPeriodMs = 0,
        pivotY = 0.92f,
    )

    "piaopiao" -> PetMotionProfile(
        style = PetMotionStyle.Float,
        breathScale = 0.012f,
        idleTiltDeg = 0.8f,
        idleLiftDp = 1.2f,
        idleSquash = 0f,
        idleSwayDp = 1.2f,
        reactionTiltDeg = 1.5f,
        reactionLiftDp = 3.5f,
        reactionSquash = 0f,
        reactionSwayDp = 1.4f,
        statusTiltDeg = 0.8f,
        statusLiftDp = -0.5f,
        unreadTiltDeg = 0.5f,
        floatPeriodMs = 4_200,
        pivotY = 0.55f,
    )

    "onigiri" -> PetMotionProfile(
        style = PetMotionStyle.Bounce,
        breathScale = 0.016f,
        idleTiltDeg = 1.0f,
        idleLiftDp = 0.8f,
        idleSquash = 0.035f,
        idleSwayDp = 0.5f,
        reactionTiltDeg = 1.8f,
        reactionLiftDp = 3.5f,
        reactionSquash = 0.08f,
        reactionSwayDp = 0.6f,
        statusTiltDeg = 0.8f,
        statusLiftDp = -0.3f,
        unreadTiltDeg = 0.8f,
        floatPeriodMs = 0,
        pivotY = 0.88f,
    )

    // A new or unknown skin still inherits the shared, restrained beat.
    else -> PetMotionProfile(
        style = PetMotionStyle.Bounce,
        breathScale = 0.016f,
        idleTiltDeg = 0.8f,
        idleLiftDp = 0.6f,
        idleSquash = 0.03f,
        idleSwayDp = 0.4f,
        reactionTiltDeg = 1.5f,
        reactionLiftDp = 3.0f,
        reactionSquash = 0.07f,
        reactionSwayDp = 0.5f,
        statusTiltDeg = 0.7f,
        statusLiftDp = -0.3f,
        unreadTiltDeg = 0.7f,
        floatPeriodMs = 0,
        pivotY = 0.88f,
    )
}
