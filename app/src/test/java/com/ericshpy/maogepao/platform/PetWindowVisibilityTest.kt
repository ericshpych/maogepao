package com.ericshpy.maogepao.platform

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PetWindowVisibilityTest {
    @Test fun fullyVisiblePetWithoutFocusStillUsesBubble() {
        val state = PetWindowVisibility(sighted = true, onstage = true, focused = false)
        assertTrue(state.canShowBubble)
        assertFalse(state.needsSystemPreview(isDemo = false))
    }

    @Test fun occludedPetFallsBackEvenWhenPartOfItIsInView() {
        val state = PetWindowVisibility(sighted = true, onstage = false)
        assertFalse(state.canShowBubble)
        assertTrue(state.needsSystemPreview(isDemo = false))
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

    @Test fun focusDoesNotMakeAnObscuredPetEligibleForBubble() {
        val obscured = PetWindowVisibility(sighted = true, onstage = false, focused = true)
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
}
