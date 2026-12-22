package com.ericshpy.maogepao.content

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

/** Grounded, low hops. The feet are still during anticipation and after contact. */
internal object PetGait {
    enum class Profile(
        val strideDp: Float, val heightScale: Float, val maxLiftDp: Float,
        val takeoff: Float, val land: Float, val landingSquash: Float,
    ) {
        Qiqi(34f, 0.25f, 9f, 0.20f, 0.79f, 0.064f),
        Mianmian(25f, 0.22f, 6f, 0.24f, 0.79f, 0.100f),
        Onigiri(30f, 0.34f, 11f, 0.15f, 0.72f, 0.075f),
        Piaopiao(31f, 0.16f, 4.8f, 0.22f, 0.83f, 0.044f),
    }

    fun profileFor(skinId: String): Profile = when (skinId) {
        "mianmian" -> Profile.Mianmian
        "onigiri" -> Profile.Onigiri
        "piaopiao" -> Profile.Piaopiao
        else -> Profile.Qiqi
    }

    data class Frame(
        val xDp: Float,
        val liftDp: Float = 0f,
        val squash: Float = 0f,
        val tiltDeg: Float = 0f,
    )

    data class Path(
        val fromDp: Float,
        val toDp: Float,
        val urgent: Boolean = false,
        val profile: Profile = Profile.Qiqi,
    ) {
        private val span = toDp - fromDp
        private val gait = if (urgent) Profile.Qiqi else profile
        val hops: Int = if (urgent) 1 else ceil(abs(span) / gait.strideDp).toInt().coerceIn(1, 6)

        fun frame(progress: Float): Frame {
            val p = progress.coerceIn(0f, 1f)
            if (p <= 0f || abs(span) < 0.01f) return Frame(fromDp)
            if (p >= 1f) return Frame(toDp)
            val scaled = p * hops
            val completed = floor(scaled).toInt()
            val phase = scaled - completed
            val air = ((phase - gait.takeoff) / (gait.land - gait.takeoff)).coerceIn(0f, 1f)
            val arc = 4f * air * (1f - air)
            val x = fromDp + span * ((completed + air) / hops)
            val peakDp = if (urgent) 4.2f else (abs(span) / hops * gait.heightScale).coerceIn(2.5f, gait.maxLiftDp)
            val squat = when {
                phase < gait.takeoff -> triangle(phase / gait.takeoff) * 0.083f
                phase >= gait.land -> triangle((phase - gait.land) / (1f - gait.land)) * gait.landingSquash
                else -> -arc * 0.033f
            }
            return Frame(x, peakDp * arc, squat, (if (span < 0f) -1 else 1) * arc * 3f)
        }
    }

    private fun triangle(unit: Float): Float = 1f - abs(2f * unit - 1f)
}
