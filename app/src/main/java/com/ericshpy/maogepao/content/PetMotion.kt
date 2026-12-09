package com.ericshpy.maogepao.content

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import com.ericshpy.maogepao.data.skin.SkinPack
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * One shared motion language for all four pets.
 *
 * The pets breathe on the same period, blink on the same distribution and react
 * on the same ~0.7 s beat, under the same amplitude caps. Personality lives in
 * the shape of the motion: Qiqi leads with a decaying pendulum, Mianmian lets
 * squash travel through the body, Piaopiao drifts with a long follow-through,
 * and the onigiri anticipates, pops and rebounds. No skin gets bigger hops or a
 * faster loop; the difference is where the energy starts and how it settles.
 */
internal object PetMotionTiming {
    const val BREATH_PERIOD_MS = 4_200

    // Inhale is quick and softly cushioned, then the chest holds at the top for
    // a beat before a slower, longer exhale. The pause at the bottom keeps the
    // loop from reading as a metronome.
    const val BREATH_INHALE_MS = 1_680
    const val BREATH_HOLD_MS = 260
    const val BREATH_EXHALE_MS = 1_900
    const val BREATH_FOLLOW_LAG_MS = 220

    // Two incommensurate slow oscillators keep a constant, tiny drift alive
    // between the authored personality beats.
    const val MICRO_SWAY_PERIOD_MS = 6_700
    const val MICRO_TILT_PERIOD_MS = 9_400
    const val BREATH_GAIN_PERIOD_MS = 11_300

    const val BLINK_MIN_MS = 5_000L
    const val BLINK_MAX_MS = 9_000L

    // The lid eases shut, rests a beat at the bottom, then eases back open.
    // A full blink is ~0.48 s visible; a slow blink stretches the same shape.
    const val BLINK_CLOSE_MS = 140
    const val BLINK_CLOSED_HOLD_MS = 80L
    const val BLINK_OPEN_MS = 250
    const val BLINK_OPEN_HOLD_MS = 190L
    const val BLINK_ACCENT_GAP_MS = 110L

    const val IDLE_MIN_MS = 9_000L
    const val IDLE_MAX_MS = 16_000L

    // Shared notification beat. The body starts first, the head/eyes answer a
    // few frames later, and the lateral trail arrives last.
    const val NOTIFICATION_ANTICIPATION_MS = 70
    const val NOTIFICATION_POP_MS = 150

    /** Hard caps, also enforced in the renderer. */
    const val MAX_LIFT_DP = 4f
    const val MAX_ROTATION_DEG = 3f
    const val MAX_SQUASH = 0.10f
}

/**
 * Shared easing vocabulary. Using named curves instead of one global easing is
 * what makes the motion read as weight rather than interpolation.
 */
internal object PetEasing {
    /** Fast departure, cushioned arrival: pops, lid opens, settles. */
    val Arrive = CubicBezierEasing(0.16f, 0.84f, 0.26f, 1f)

    /** Long, even drift: floats, glances and slow leans. */
    val Glide = CubicBezierEasing(0.38f, 0f, 0.20f, 1f)

    /** Accelerating departure: crouches and anticipation. */
    val Depart = CubicBezierEasing(0.55f, 0f, 0.80f, 0.32f)

    /** Quarter sine, used with Reverse to build an organic oscillator. */
    val Sine: Easing = object : Easing {
        override fun transform(fraction: Float): Float {
            val t = fraction.coerceIn(0f, 1f)
            return sin(t * PI / 2.0).toFloat()
        }
    }
}

/**
 * A blink is a small plan, not a fixed loop: occasional partial lids, rare slow
 * blinks and rarer double blinks share the same base rhythm across all skins.
 */
internal data class BlinkPlan(
    val delayMs: Long,
    /** 1 = full authored close, lower values leave the lid partly open. */
    val closure: Float,
    val closeMs: Int,
    val holdMs: Long,
    val openMs: Int,
    val openHoldMs: Long,
    val doubleBlink: Boolean,
)

/**
 * One blink per cycle, never three in a row. The gap is deliberately
 * non-uniform: most blinks land in a relaxed middle band, with an occasional
 * clearly short or clearly long gap so the rhythm never reads as a metronome.
 * All four skins share this generator; only the rare accents differ.
 */
internal object PetBlinkRhythm {
    private const val SHORT_PERCENT = 15
    private const val MEDIUM_PERCENT = 70

    fun nextPlan(random: Random = Random.Default, profile: PetMotionProfile): BlinkPlan {
        val delay = nextDelayMs(random)
        val partial = random.nextInt(100) < 14
        val closure = if (partial) 0.62f + random.nextFloat() * 0.22f else 1f
        val slow = random.nextInt(100) < profile.slowBlinkChance
        val double = !slow && random.nextInt(100) < profile.doubleBlinkChance
        val stretch = if (slow) 1.9f else 1f
        return BlinkPlan(
            delayMs = delay,
            closure = closure,
            closeMs = (PetMotionTiming.BLINK_CLOSE_MS * stretch).toInt(),
            holdMs = (PetMotionTiming.BLINK_CLOSED_HOLD_MS * stretch).toLong(),
            openMs = (PetMotionTiming.BLINK_OPEN_MS * stretch).toInt(),
            openHoldMs = if (double) {
                PetMotionTiming.BLINK_ACCENT_GAP_MS
            } else {
                PetMotionTiming.BLINK_OPEN_HOLD_MS
            },
            doubleBlink = double,
        )
    }

    fun nextDelayMs(random: Random = Random.Default): Long {
        return when (random.nextInt(100)) {
            in 0 until SHORT_PERCENT -> random.nextLong(
                PetMotionTiming.BLINK_MIN_MS,
                5_600L,
            )
            in SHORT_PERCENT until SHORT_PERCENT + MEDIUM_PERCENT -> random.nextLong(
                6_000L,
                7_400L,
            )
            else -> random.nextLong(8_000L, PetMotionTiming.BLINK_MAX_MS + 1L)
        }
    }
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
    val breathPhaseMs: Int,
    val breathFollowLagMs: Int,
    /** ± fraction the breath depth wanders over the slow gain wave. */
    val breathGain: Float,
    val microTiltDeg: Float,
    val microSwayDp: Float,
    val microPhaseMs: Int,
    /** Lowest open-eye value; the rest of the close is the authored eyelid art. */
    val blinkClose: Float,
    val blinkDipDp: Float,
    val slowBlinkChance: Int,
    val doubleBlinkChance: Int,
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
    val floatTiltDeg: Float,
    /** How far the eyes trail a tilt, in dp per degree. */
    val followTiltDpPerDeg: Float,
    /** How far the eyes trail a vertical lift, as a fraction of the lift. */
    val followLiftFactor: Float,
    val followLagMs: Int,
    val settleDamping: Float,
    val settleStiffness: Float,
    val pivotY: Float,
)

internal fun SkinPack.motionProfile(): PetMotionProfile = when (id) {
    // 七七: head-led, light, quick decaying bell swings.
    "grok" -> PetMotionProfile(
        style = PetMotionStyle.Bell,
        breathScale = 0.014f,
        breathPhaseMs = 0,
        breathFollowLagMs = PetMotionTiming.BREATH_FOLLOW_LAG_MS,
        breathGain = 0.10f,
        microTiltDeg = 0.28f,
        microSwayDp = 0.45f,
        microPhaseMs = 0,
        blinkClose = 0.03f,
        blinkDipDp = 0.20f,
        slowBlinkChance = 4,
        doubleBlinkChance = 6,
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
        floatTiltDeg = 0f,
        followTiltDpPerDeg = 0.42f,
        followLiftFactor = 0.55f,
        followLagMs = 55,
        settleDamping = 0.50f,
        settleStiffness = 210f,
        pivotY = 0.62f,
    )

    // 绵绵: squash is the primary channel; everything else answers late.
    "mianmian" -> PetMotionProfile(
        style = PetMotionStyle.Squish,
        breathScale = 0.020f,
        breathPhaseMs = 900,
        breathFollowLagMs = PetMotionTiming.BREATH_FOLLOW_LAG_MS + 60,
        breathGain = 0.14f,
        microTiltDeg = 0.08f,
        microSwayDp = 0.16f,
        microPhaseMs = 1_600,
        blinkClose = 0.05f,
        blinkDipDp = 0.12f,
        slowBlinkChance = 16,
        doubleBlinkChance = 3,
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
        floatTiltDeg = 0f,
        followTiltDpPerDeg = 0.16f,
        followLiftFactor = 0.55f,
        followLagMs = 85,
        settleDamping = 0.42f,
        settleStiffness = 180f,
        pivotY = 0.92f,
    )

    // 飘飘: buoyant, long arcs; the eyes trail the body by a wide margin.
    "piaopiao" -> PetMotionProfile(
        style = PetMotionStyle.Float,
        breathScale = 0.012f,
        breathPhaseMs = 2_100,
        breathFollowLagMs = PetMotionTiming.BREATH_FOLLOW_LAG_MS + 120,
        breathGain = 0.16f,
        microTiltDeg = 0.34f,
        microSwayDp = 0.62f,
        microPhaseMs = 3_200,
        blinkClose = 0.06f,
        blinkDipDp = 0.10f,
        slowBlinkChance = 20,
        doubleBlinkChance = 2,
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
        floatPeriodMs = 5_200,
        floatTiltDeg = 0.55f,
        followTiltDpPerDeg = 0.32f,
        followLiftFactor = 0.40f,
        followLagMs = 140,
        settleDamping = 0.65f,
        settleStiffness = 120f,
        pivotY = 0.55f,
    )

    // 饭团: anticipation, pop, land, rebound; the tightest springs of the four.
    "onigiri" -> PetMotionProfile(
        style = PetMotionStyle.Bounce,
        breathScale = 0.016f,
        breathPhaseMs = 3_100,
        breathFollowLagMs = PetMotionTiming.BREATH_FOLLOW_LAG_MS - 40,
        breathGain = 0.12f,
        microTiltDeg = 0.26f,
        microSwayDp = 0.30f,
        microPhaseMs = 4_700,
        blinkClose = 0.10f,
        blinkDipDp = 0.30f,
        slowBlinkChance = 5,
        doubleBlinkChance = 9,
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
        floatTiltDeg = 0f,
        followTiltDpPerDeg = 0.30f,
        followLiftFactor = 0.55f,
        followLagMs = 45,
        settleDamping = 0.38f,
        settleStiffness = 280f,
        pivotY = 0.88f,
    )

    // A new or unknown skin still inherits the shared, restrained beat.
    else -> PetMotionProfile(
        style = PetMotionStyle.Bounce,
        breathScale = 0.016f,
        breathPhaseMs = 0,
        breathFollowLagMs = PetMotionTiming.BREATH_FOLLOW_LAG_MS,
        breathGain = 0.10f,
        microTiltDeg = 0.20f,
        microSwayDp = 0.26f,
        microPhaseMs = 0,
        blinkClose = 0.05f,
        blinkDipDp = 0.22f,
        slowBlinkChance = 8,
        doubleBlinkChance = 6,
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
        floatTiltDeg = 0f,
        followTiltDpPerDeg = 0.26f,
        followLiftFactor = 0.50f,
        followLagMs = 60,
        settleDamping = 0.45f,
        settleStiffness = 220f,
        pivotY = 0.88f,
    )
}
