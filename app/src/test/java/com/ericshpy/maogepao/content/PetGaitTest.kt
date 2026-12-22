package com.ericshpy.maogepao.content

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PetGaitTest {
    @Test fun hopAnticipatesWithoutSlidingAndLandsBeforeMovingAgain() {
        val path = PetGait.Path(0f, 30f)
        assertEquals(1, path.hops)
        assertEquals(0f, path.frame(0.10f).xDp, 0.0001f)
        assertEquals(0f, path.frame(0.10f).liftDp, 0.0001f)
        assertTrue(path.frame(0.10f).squash > 0f)
        assertTrue(path.frame(0.50f).liftDp > 5f)
        assertTrue(path.frame(0.50f).squash < 0f)
        assertEquals(30f, path.frame(0.90f).xDp, 0.0001f)
        assertEquals(0f, path.frame(0.90f).liftDp, 0.0001f)
        assertTrue(path.frame(0.90f).squash > 0f)
    }

    @Test fun longLegHasDiscreteGroundContactsAndNoOvershootInEitherDirection() {
        val forward = PetGait.Path(-72f, 72f)
        val backward = PetGait.Path(72f, -72f)
        assertEquals(5, forward.hops)
        val values = (0..500).map { forward.frame(it / 500f) }
        assertTrue(values.all { it.xDp in -72f..72f && it.liftDp in 0f..9f })
        assertTrue(values.zipWithNext().all { (a, b) -> b.xDp >= a.xDp })
        for (i in 0..5) {
            val p = i / 5f
            assertEquals(0f, forward.frame(p).liftDp, 0.0001f)
            assertEquals(-forward.frame(p).xDp, backward.frame(p).xDp, 0.0001f)
        }
        assertTrue(backward.frame(0.1f).tiltDeg < 0f)
    }

    @Test fun urgentReturnFinishesPlantedAtDock() {
        val path = PetGait.Path(72f, 0f, urgent = true)
        assertEquals(1, path.hops)
        assertEquals(PetGait.Frame(0f), path.frame(1f))
        assertTrue(PetPatrol.RETURN_MS < PetPatrol.PREVIEW_LEAD_MS)
    }
    @Test fun everySkinUsesGroundContactsAndSharesUrgentReturn() {
        val ids = listOf("grok", "mianmian", "onigiri", "piaopiao")
        val profiles = ids.map(PetGait::profileFor)
        assertEquals(4, profiles.distinct().size)
        for (profile in profiles) {
            val path = PetGait.Path(-72f, 72f, profile = profile)
            val returnToDock = PetGait.Path(72f, 0f, urgent = true, profile = profile)
            val baseline = PetGait.Path(72f, 0f, urgent = true)
            for (j in 0..400) {
                val p = j / 400f
                val frame = path.frame(p)
                assertTrue(frame.xDp in -72f..72f && frame.liftDp in 0f..profile.maxLiftDp)
                assertEquals(baseline.frame(p), returnToDock.frame(p))
            }
            for (i in 0 until path.hops) {
                val plant = path.frame(i.toFloat() / path.hops)
                val prep = path.frame((i + profile.takeoff / 2) / path.hops)
                val land = path.frame((i + (1 + profile.land) / 2) / path.hops)
                val nextPlant = path.frame((i + 1f) / path.hops)
                assertEquals(plant.xDp, prep.xDp, 0.001f)
                assertEquals(0f, prep.liftDp, 0.001f)
                assertEquals(nextPlant.xDp, land.xDp, 0.001f)
                assertEquals(0f, land.liftDp, 0.001f)
            }
        }
        assertTrue(PetGait.Profile.Mianmian.landingSquash > PetGait.Profile.Qiqi.landingSquash)
        assertTrue(PetGait.Profile.Onigiri.maxLiftDp > PetGait.Profile.Qiqi.maxLiftDp)
        assertTrue(PetGait.Profile.Piaopiao.maxLiftDp < PetGait.Profile.Qiqi.maxLiftDp)
    }
}
