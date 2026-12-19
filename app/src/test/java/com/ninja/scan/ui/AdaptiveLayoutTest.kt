package com.ninja.scan.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveLayoutTest {
    @Test fun phonesUseTheCompactLayout() {
        assertFalse(isWideWidth(360))
        assertFalse(isWideWidth(411))
        assertFalse(isWideWidth(599))
    }

    @Test fun tabletsAndUnfoldedFoldablesUseTheWideLayout() {
        assertTrue(isWideWidth(600))
        assertTrue(isWideWidth(841)) // unfolded foldable
        assertTrue(isWideWidth(1280)) // 10" tablet, landscape
    }
}
