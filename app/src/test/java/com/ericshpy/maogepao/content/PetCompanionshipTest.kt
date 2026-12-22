package com.ericshpy.maogepao.content

import com.ericshpy.maogepao.content.PetCompanionship.Pose
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PetCompanionshipTest {
    @Test fun normalLifeHasRestCuriosityStretchAndMovementButNoAutonomousGreeting() {
        val rng = Random(941)
        var previous = Pose.Neutral
        val seen = mutableSetOf<Pose>()
        repeat(160) {
            val step = PetCompanionship.nextBeat(previous, 1, rng)
            assertTrue(step.pose != previous)
            assertTrue(step.holdMs in 1_150L..8_000L)
            if (step.pose == Pose.Rest) assertTrue(step.holdMs >= 4_200L)
            if (step.pose != Pose.Stroll) assertTrue(step.leg == null)
            seen += step.pose
            previous = step.pose
        }
        assertEquals(setOf(Pose.Stroll, Pose.Notice, Pose.Stretch, Pose.Rest), seen)
    }

    @Test fun onlyStrollMovesAndStaysInsideTheExistingWindow() {
        for (direction in listOf(-1, 1)) {
            val rng = Random(53)
            val legs = (1..100).mapNotNull { PetCompanionship.nextBeat(Pose.Neutral, direction, rng).leg }
            assertTrue(legs.isNotEmpty())
            assertTrue(legs.all { it.destinationDp * direction in 38f..PetPatrol.MAX_OFFSET_DP.toFloat() })
        }
    }

    @Test fun aNotificationSettingsOrLeavingViewBlocksCompanionInteraction() {
        assertTrue(PetCompanionship.canInteract(sighted = true, panelOpen = false, hasPreview = false))
        assertFalse(PetCompanionship.canInteract(sighted = true, panelOpen = false, hasPreview = true))
        assertFalse(PetCompanionship.canInteract(sighted = true, panelOpen = true, hasPreview = false))
        assertFalse(PetCompanionship.canInteract(sighted = false, panelOpen = false, hasPreview = false))
    }
}
