package com.ericshpy.maogepao.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PetDockModeTest {
    @Test fun freeRetainsExistingPatrolCoordinates() {
        for (x in -72..72) assertEquals(x.toFloat(), PetDockMode.Free.patrolDestination(x.toFloat()), 0.0001f)
    }

    @Test fun dockStaysOnSelectedSideAndWithinExistingSafeBounds() {
        for (mode in listOf(PetDockMode.Left, PetDockMode.Right)) {
            for (x in -100..100) {
                val position = mode.patrolDestination(x.toFloat())
                assertTrue(position in -72f..72f)
                assertTrue(kotlin.math.abs(position - mode.homeDp) <= mode.radiusDp)
                assertTrue(if (mode == PetDockMode.Left) position < 0f else position > 0f)
            }
        }
    }

    @Test fun eachModeRestoresWithoutInventingAnExternalAnchor() {
        for (mode in PetDockMode.entries) assertEquals(mode, PetDockMode.fromStored(mode.name))
        assertEquals(PetDockMode.Free, PetDockMode.fromStored(null))
        assertEquals(PetDockMode.Free, PetDockMode.fromStored("external"))
    }

    @Test fun perchHopsDoNotSlowDownToFreeRoamTiming() {
        assertEquals(3000, PetDockMode.Free.travelDuration(3000, 1))
        assertEquals(650, PetDockMode.Left.travelDuration(3000, 1))
        assertEquals(1300, PetDockMode.Right.travelDuration(3000, 2))
        assertEquals(520, PetDockMode.Right.travelDuration(520, 2))
    }

    @Test fun notificationHomeAndDockedPatrolAreDistinct() {
        assertEquals(-44f, PetDockMode.Left.homeDp, 0f)
        assertEquals(44f, PetDockMode.Right.homeDp, 0f)
        assertEquals(-64f, PetDockMode.Left.patrolDestination(-72f), 0f)
        assertEquals(64f, PetDockMode.Right.patrolDestination(72f), 0f)
    }
}
