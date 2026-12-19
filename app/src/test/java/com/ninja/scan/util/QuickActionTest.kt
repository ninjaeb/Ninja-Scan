package com.ninja.scan.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuickActionTest {

    @Test fun everyActionRoundTrips() {
        for (quick in QuickAction.entries) assertEquals(quick, QuickAction.fromAction(quick.action))
    }

    @Test fun ordinaryLaunchesAreNotQuickActions() {
        assertNull(QuickAction.fromAction(null))
        assertNull(QuickAction.fromAction("android.intent.action.MAIN"))
    }

    @Test fun actionStringsAreDistinct() {
        assertEquals(QuickAction.entries.size, QuickAction.entries.map { it.action }.toSet().size)
    }
}
