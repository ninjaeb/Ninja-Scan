package com.ninja.scan.util

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Picks the moment a follow-up reminder fires. Reminders go off at 9:00 in the
 * morning, local time: a reminder at the exact minute you scanned the card is
 * no use. Pure JVM (the zone is a parameter), unit-testable.
 */
object FollowUpDates {

    val REMINDER_TIME: LocalTime = LocalTime.of(9, 0)

    /** The preset choices, as days from today. */
    val PRESET_DAYS = listOf(1, 3, 7)

    /** 9:00 local time on [date]. */
    fun at(date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Long =
        date.atTime(REMINDER_TIME).atZone(zone).toInstant().toEpochMilli()

    /** 9:00 local time [days] days after [now]. */
    fun inDays(days: Int, now: Long, zone: ZoneId = ZoneId.systemDefault()): Long =
        at(Instant.ofEpochMilli(now).atZone(zone).toLocalDate().plusDays(days.toLong()), zone)

    /**
     * Converts the Material date picker's result (midnight UTC of the chosen
     * calendar day) into that same calendar day at 9:00 local time.
     */
    fun fromPickerUtcMillis(utcMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Long =
        at(Instant.ofEpochMilli(utcMillis).atZone(ZoneId.of("UTC")).toLocalDate(), zone)

    /** Local calendar date of a stored reminder, for display and for seeding the picker. */
    fun toLocalDate(millis: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDate =
        Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

    /** The picker's UTC-midnight value for a stored reminder. */
    fun toPickerUtcMillis(millis: Long, zone: ZoneId = ZoneId.systemDefault()): Long =
        toLocalDate(millis, zone).atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli()

    /** Milliseconds from [now] until [followUpAt], never negative. */
    fun delayMillis(followUpAt: Long, now: Long): Long = (followUpAt - now).coerceAtLeast(0)
}
