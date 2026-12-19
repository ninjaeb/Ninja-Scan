package com.ninja.scan.util

import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrashPolicyTest {

    private val day = TimeUnit.DAYS.toMillis(1)
    private val now = 1_800_000_000_000L

    @Test fun justDeletedHasFullRetentionLeft() {
        assertEquals(TRASH_RETENTION_DAYS, TrashPolicy.daysLeft(now, now))
        assertFalse(TrashPolicy.isExpired(now, now))
    }

    @Test fun partlyUsedDayCountsAsADayLeft() {
        // 29 days and 1 hour in: just under 1 day remains.
        val deletedAt = now - (TRASH_RETENTION_DAYS - 1) * day - TimeUnit.HOURS.toMillis(1)
        assertEquals(1, TrashPolicy.daysLeft(deletedAt, now))
    }

    @Test fun expiresAfterRetentionWindow() {
        val deletedAt = now - TRASH_RETENTION_DAYS * day - 1
        assertTrue(TrashPolicy.isExpired(deletedAt, now))
        assertEquals(0, TrashPolicy.daysLeft(deletedAt, now))
    }

    @Test fun exactlyAtBoundaryIsNotYetExpired() {
        val deletedAt = now - TRASH_RETENTION_DAYS * day
        assertFalse(TrashPolicy.isExpired(deletedAt, now))
        assertEquals(0, TrashPolicy.daysLeft(deletedAt, now))
    }

    @Test fun cutoffMatchesIsExpired() {
        val cutoff = TrashPolicy.purgeCutoff(now)
        assertTrue(TrashPolicy.isExpired(cutoff - 1, now))
        assertFalse(TrashPolicy.isExpired(cutoff, now))
    }
}
