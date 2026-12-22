package com.ericshpy.maogepao.platform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PetWindowVisibilityTest {
    @Test fun fullyVisiblePetWithoutFocusStillUsesBubble() {
        val state = PetWindowVisibility(sighted = true, onstage = true, focused = false)
        assertTrue(state.canShowBubble)
        assertFalse(state.needsSystemPreview(isDemo = false))
    }

    @Test fun sightedNonOnstagePetKeepsItsBubbleRoute() {
        val state = PetWindowVisibility(sighted = true, onstage = false)
        assertTrue(state.canShowBubble)
        assertFalse(state.needsSystemPreview(isDemo = false))
    }

    @Test fun hiddenOrUnmountedPetFallsBackWithoutRelyingOnActivity() {
        assertTrue(PetWindowVisibility.Hidden.needsSystemPreview(isDemo = false))
    }

    @Test fun fullyVisiblePetUsesSameRouteBeforeAndAfterFocusTransfer() {
        val focused = PetWindowVisibility(sighted = true, onstage = true, focused = true)
        val unfocused = focused.copy(focused = false)
        assertTrue(focused.canShowBubble)
        assertTrue(unfocused.canShowBubble)
        assertFalse(focused.needsSystemPreview(isDemo = false))
        assertFalse(unfocused.needsSystemPreview(isDemo = false))
    }

    @Test fun focusDoesNotMakeAnUnsightedPetEligibleForBubble() {
        val obscured = PetWindowVisibility(sighted = false, onstage = false, focused = true)
        assertFalse(obscured.canShowBubble)
        assertTrue(obscured.needsSystemPreview(isDemo = false))
    }

    @Test fun fullSpaceOverridesStaleVisibleWindowSnapshot() {
        val stale = PetWindowVisibility(sighted = true, onstage = true, focused = false)
        assertTrue(stale.needsSystemPreview(isDemo = false, isFullSpace = true))
    }

    @Test fun fullSpaceStillDoesNotPublishSyntheticDemoEvents() {
        assertFalse(PetWindowVisibility.Hidden.needsSystemPreview(isDemo = true, isFullSpace = true))
    }

    @Test fun demoNeverLeaksIntoSystemNotifications() {
        assertFalse(PetWindowVisibility.Hidden.needsSystemPreview(isDemo = true))
    }
    @Test fun aDeliveryChoosesExactlyOneVisualRoute() {
        val visible = PetWindowVisibility(sighted = true, onstage = true)
        assertEquals(PreviewRoute.Bubble, visible.previewRoute(false, false))
        assertEquals(PreviewRoute.System, visible.previewRoute(false, true))
        assertEquals(PreviewRoute.System, visible.copy(previewAvailable = false).previewRoute(false, false))
        assertEquals(PreviewRoute.Bubble, visible.copy(onstage = false).previewRoute(false, false))
        assertEquals(PreviewRoute.None, visible.previewRoute(true, true))
        assertEquals(PreviewRoute.Bubble, visible.previewRoute(true, false))
    }
}
