package com.ninja.scan.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewPromptTest {
    private val day = 24L * 60 * 60 * 1000
    private val now = 1_000 * day

    @Test fun promptsOnceEnoughSavesAndDaysHavePassed() {
        assertTrue(ReviewPrompt.shouldPrompt(3, now - 3 * day, 0L, now))
    }

    @Test fun waitsForEnoughSaves() {
        assertFalse(ReviewPrompt.shouldPrompt(2, now - 30 * day, 0L, now))
    }

    @Test fun waitsForFirstUseToAgeEnough() {
        assertFalse(ReviewPrompt.shouldPrompt(10, now - 2 * day, 0L, now))
    }

    @Test fun neverPromptsWithoutAFirstSeenTimestamp() {
        assertFalse(ReviewPrompt.shouldPrompt(10, 0L, 0L, now))
    }

    @Test fun doesNotAskAgainWithinTheCooldown() {
        assertFalse(ReviewPrompt.shouldPrompt(10, now - 200 * day, now - 89 * day, now))
    }

    @Test fun asksAgainAfterTheCooldown() {
        assertTrue(ReviewPrompt.shouldPrompt(10, now - 200 * day, now - 90 * day, now))
    }
}
