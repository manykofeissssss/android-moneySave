package com.example.billkeeper.notification

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class ReminderSchedulerTest {
    private val zoneId = ZoneId.of("Asia/Shanghai")
    private val noon = ReminderTime(12, 0)
    private val todayNoon = Instant.parse("2026-07-23T04:00:00Z").toEpochMilli()
    private val tomorrowNoon = Instant.parse("2026-07-24T04:00:00Z").toEpochMilli()

    @Test
    fun coldStartBeforeDelayedAlarm_deliversTodayOnceAndKeepsTomorrow() {
        val now = todayNoon + 2_000
        val start = reminderPlan(noon, todayNoon, now, zoneId)
        assertEquals(ReminderPlan(tomorrowNoon, deliverNow = true), start)

        // A queued broadcast or backup worker can still arrive after startup.
        val duplicate = reminderPlan(noon, start.nextAtMillis, now + 1_000, zoneId)
        assertEquals(ReminderPlan(tomorrowNoon, deliverNow = false), duplicate)
    }

    @Test
    fun alarmAtScheduledInstant_isDueButNeverEarly() {
        assertEquals(ReminderPlan(todayNoon, false), reminderPlan(noon, todayNoon, todayNoon - 1, zoneId))
        assertEquals(ReminderPlan(tomorrowNoon, true), reminderPlan(noon, todayNoon, todayNoon, zoneId))
    }

    @Test
    fun catchUpStopsExactlyAtLocalMidnight() {
        val midnight = Instant.parse("2026-07-23T16:00:00Z").toEpochMilli()
        assertTrue(reminderPlan(noon, todayNoon, midnight - 1, zoneId).deliverNow)
        assertEquals(ReminderPlan(tomorrowNoon, false), reminderPlan(noon, todayNoon, midnight, zoneId))
    }

    @Test
    fun afterSeveralDaysOffline_onlyTodaysReminderIsEligible() {
        val older = Instant.parse("2026-07-21T04:00:00Z").toEpochMilli()
        assertEquals(ReminderPlan(todayNoon, false), reminderPlan(noon, older, todayNoon - 1, zoneId))
        assertEquals(ReminderPlan(tomorrowNoon, true), reminderPlan(noon, older, todayNoon + 1, zoneId))
    }

    @Test
    fun settingClockBackAfterDelivery_doesNotRearmToday() {
        val plan = reminderPlan(noon, tomorrowNoon, todayNoon - 3_600_000, zoneId)
        assertEquals(ReminderPlan(tomorrowNoon, false), plan)
    }

    @Test
    fun backupRunsAfterTenMinutesButNeverTargetsTheNextDay() {
        val at2355 = Instant.parse("2026-07-23T15:55:00Z").toEpochMilli()
        val at2359 = Instant.parse("2026-07-23T15:59:00Z").toEpochMilli()
        assertEquals(todayNoon + 600_000, backupTimeMillis(todayNoon, zoneId))
        assertEquals(at2359, backupTimeMillis(at2355, zoneId))
        assertEquals(at2359, backupTimeMillis(at2359, zoneId))
    }

    @Test
    fun firstEnableOrReenableAfterNoon_doesNotInventAnOverdueReminder() {
        val plan = reminderPlan(noon, null, todayNoon + 1, zoneId)
        assertEquals(ReminderPlan(tomorrowNoon, false), plan)
    }

    @Test
    fun changedTime_invalidatesOldAlarmEvenIfBothTimesHavePassed() {
        val time = ReminderTime(12, 5)
        val plan = reminderPlan(time, todayNoon, todayNoon + 600_000, zoneId)
        assertEquals(ReminderPlan(tomorrowNoon + 300_000, false), plan)
    }

    @Test
    fun timezoneChange_usesNewLocalTimeWithoutPostingOldAlarm() {
        val now = Instant.parse("2026-07-23T05:00:00Z").toEpochMilli()
        val plan = reminderPlan(noon, todayNoon, now, ZoneId.of("Asia/Tokyo"))
        assertFalse(plan.deliverNow)
        assertEquals(Instant.parse("2026-07-24T03:00:00Z").toEpochMilli(), plan.nextAtMillis)
    }

    @Test
    fun dstGap_doesNotShiftTheFollowingDaysTime() {
        val zone = ZoneId.of("America/New_York")
        val adjusted = Instant.parse("2026-03-08T07:30:00Z").toEpochMilli()
        val plan = reminderPlan(ReminderTime(2, 30), adjusted, adjusted, zone)
        assertTrue(plan.deliverNow)
        assertEquals(Instant.parse("2026-03-09T06:30:00Z").toEpochMilli(), plan.nextAtMillis)
    }

    @Test
    fun nextReminderTimeMillis_usesTodayWhenTimeHasNotPassed() {
        val now = Instant.parse("2026-07-23T03:00:00Z").toEpochMilli()

        val result = nextReminderTimeMillis(12, 0, now, zoneId)

        assertEquals("2026-07-23T04:00:00Z", Instant.ofEpochMilli(result).toString())
    }

    @Test
    fun nextReminderTimeMillis_usesTomorrowWhenTimeHasPassed() {
        val now = Instant.parse("2026-07-23T15:00:00Z").toEpochMilli()

        val result = nextReminderTimeMillis(22, 0, now, zoneId)

        assertEquals("2026-07-24T14:00:00Z", Instant.ofEpochMilli(result).toString())
    }

    @Test
    fun nextReminderTimeMillis_usesCustomHourAndMinute() {
        val now = Instant.parse("2026-07-23T03:00:00Z").toEpochMilli()

        val result = nextReminderTimeMillis(18, 35, now, zoneId)

        assertEquals("2026-07-23T10:35:00Z", Instant.ofEpochMilli(result).toString())
    }

    @Test
    fun nextReminderTimeMillis_movesExactCurrentTimeToTomorrow() {
        val now = Instant.parse("2026-07-23T10:35:00Z").toEpochMilli()

        val result = nextReminderTimeMillis(18, 35, now, zoneId)

        assertEquals("2026-07-24T10:35:00Z", Instant.ofEpochMilli(result).toString())
    }
}
