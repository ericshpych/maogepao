package com.ericshpy.maogepao.content

import kotlin.random.Random
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PetPatrolTest {
    @Test fun legsAlternateWithinWindowAndHaveARealPause() {
        val random = Random(87)
        val legs = (0..100).map { PetPatrol.nextLeg(if (it % 2 == 0) 1 else -1, random) }
        assertTrue(legs.filterIndexed { i, _ -> i % 2 == 0 }.all { it.destinationDp in 38f..72f })
        assertTrue(legs.filterIndexed { i, _ -> i % 2 != 0 }.all { it.destinationDp in -72f..-38f })
        assertTrue(legs.all { it.pauseMs in 5_000L..11_000L && it.travelMs in 2_250..3_400 })
        assertTrue(legs.map { it.pauseMs }.distinct().size > 2)
    }

    @Test fun noPatrolWhileHiddenInSettingsOrShowingAPreview() {
        assertTrue(PetPatrol.canRoam(true, true, false, false))
        assertFalse(PetPatrol.canRoam(false, true, false, false))
        assertFalse(PetPatrol.canRoam(true, false, false, false))
        assertFalse(PetPatrol.canRoam(true, true, true, false))
        assertFalse(PetPatrol.canRoam(true, true, false, true))
        assertTrue(PetPatrol.RETURN_MS < PetPatrol.PREVIEW_LEAD_MS)
    }
}
