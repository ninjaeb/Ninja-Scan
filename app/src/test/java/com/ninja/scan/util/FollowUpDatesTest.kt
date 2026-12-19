package com.ninja.scan.util

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class FollowUpDatesTest {

    private val kl = ZoneId.of("Asia/Kuala_Lumpur")

    private fun millis(y: Int, m: Int, d: Int, h: Int = 0, min: Int = 0) =
        ZonedDateTime.of(y, m, d, h, min, 0, 0, kl).toInstant().toEpochMilli()

    @Test fun presetsLandAtNineInTheMorning() {
        val now = millis(2026, 12, 19, 17, 20)
        assertEquals(millis(2026, 12, 20, 9), FollowUpDates.inDays(1, now, kl))
        assertEquals(millis(2026, 12, 26, 9), FollowUpDates.inDays(7, now, kl))
    }

    @Test fun lateEveningStillCountsFromTheLocalDate() {
        // 23:50 in Kuala Lumpur is still the 19th there, even though it's the 19th 15:50 UTC.
        assertEquals(millis(2026, 12, 20, 9), FollowUpDates.inDays(1, millis(2026, 12, 19, 23, 50), kl))
    }

    @Test fun pickerUtcMidnightKeepsTheCalendarDay() {
        val picked = LocalDate.of(2027, 1, 5).atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli()
        assertEquals(millis(2027, 1, 5, 9), FollowUpDates.fromPickerUtcMillis(picked, kl))
        assertEquals(picked, FollowUpDates.toPickerUtcMillis(millis(2027, 1, 5, 9), kl))
    }

    @Test fun delayNeverGoesNegative() {
        assertEquals(0L, FollowUpDates.delayMillis(100, 500))
        assertEquals(400L, FollowUpDates.delayMillis(900, 500))
    }
}
