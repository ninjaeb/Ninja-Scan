package com.ninja.scan.util

import java.util.concurrent.TimeUnit

/** How long a deleted scan stays in the recycle bin before it is purged. */
const val TRASH_RETENTION_DAYS = 30

/** Pure helpers for the recycle bin's retention window (unit-tested). */
object TrashPolicy {

    private val retentionMillis = TimeUnit.DAYS.toMillis(TRASH_RETENTION_DAYS.toLong())

    /** Scans deleted before this instant are due to be purged. */
    fun purgeCutoff(now: Long): Long = now - retentionMillis

    fun isExpired(deletedAt: Long, now: Long): Boolean = deletedAt < purgeCutoff(now)

    /** Whole days left before purge, never negative; a partly used day counts as a day left. */
    fun daysLeft(deletedAt: Long, now: Long): Int {
        val remaining = deletedAt + retentionMillis - now
        if (remaining <= 0) return 0
        return TimeUnit.MILLISECONDS.toDays(remaining + TimeUnit.DAYS.toMillis(1) - 1).toInt()
    }
}
