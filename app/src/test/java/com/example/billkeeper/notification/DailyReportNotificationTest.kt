package com.example.billkeeper.notification

import com.example.billkeeper.data.local.entity.DailyReport
import com.example.billkeeper.domain.report.ReportOptions
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyReportNotificationTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val type = ReminderType.DAILY_REPORT
    private val time = ReminderTime(type.defaultHour, type.defaultMinute)
    private val atEight = Instant.parse("2027-01-01T00:00:00Z").toEpochMilli()
    private val report = DailyReport(
        date = "2026-12-31",
        createdAt = atEight,
        totalCents = 3500,
        topExpenses = "晚餐 ¥28.00\n交通 ¥7.00",
        budgetAlerts = "餐饮超出 ¥3.00"
    )

    private fun due(now: Long, last: String? = null, pending: Long? = atEight): LocalDate? =
        dueReportDate(reminderPlan(time, pending, now, zone), last, now, zone)

    @Test
    fun reportHasItsOwnAlarmAndDefaultsToEight() {
        assertEquals(ReminderTime(8, 0), time)
        assertEquals(type, ReminderType.fromAction(type.action))
        assertEquals(ReminderType.entries.size, ReminderType.entries.distinctBy { it.requestCode }.size)
        assertEquals(ReminderType.entries.size, ReminderType.entries.distinctBy { it.notificationId }.size)
    }

    @Test
    fun onlyYesterdayIsEligibleAndOnlyAfterTheScheduledTime() {
        assertNull(due(atEight - 1))
        assertNull(due(atEight, pending = null))
        assertEquals(LocalDate.of(2026, 12, 31), due(atEight))
        val midnight = Instant.parse("2027-01-01T16:00:00Z").toEpochMilli()
        assertEquals(LocalDate.of(2026, 12, 31), due(midnight - 1))
        assertNull(due(midnight))
        assertEquals(LocalDate.of(2027, 1, 1), due(atEight + 86_400_000L))
    }

    @Test
    fun lateBackupCannotRepeatACompletedOrSkippedDay() {
        assertNull(due(backupTimeMillis(atEight, zone), last = "2026-12-31"))
        assertNull(due(atEight, last = "2027-01-01"))
        assertEquals(LocalDate.of(2026, 12, 31), due(atEight, last = "2026-12-30"))
    }

    @Test
    fun notificationKeepsOrderAndOmitsDisabledAndEmptySections() {
        assertEquals(
            "昨日总支出 ¥35.00\n支出排行\n晚餐 ¥28.00\n交通 ¥7.00\n分类预算超支\n餐饮超出 ¥3.00",
            reportNotificationText(report, ReportOptions())
        )
        val alertsOnly = ReportOptions(showTotal = false, showTop = false)
        assertEquals("分类预算超支\n餐饮超出 ¥3.00", reportNotificationText(report, alertsOnly))
        assertEquals("", reportNotificationText(report.copy(budgetAlerts = ""), alertsOnly))
        assertEquals("", reportNotificationText(report, ReportOptions(false, false, false, false)))
    }

    @Test fun incomeIsIncludedOnlyWhenSelectedAndRecorded() {
        val withIncome = report.copy(incomeCents = 2000L)
        val incomeOnly = ReportOptions(false, false, false, true)
        assertEquals("昨日总收入 ¥20.00", reportNotificationText(withIncome, incomeOnly))
        assertEquals("昨日总支出 ¥35.00\n昨日总收入 ¥20.00\n昨日结余 ¥-15.00",
            reportNotificationText(withIncome, incomeOnly.copy(showTotal = true)))
        assertEquals("昨日总支出 ¥35.00",
            reportNotificationText(withIncome, incomeOnly.copy(showTotal = true, showIncome = false)))
        assertEquals("", reportNotificationText(report, incomeOnly))
        assertFalse(ReportOptions(false, false, false, false).anyEnabled)
        assertTrue(incomeOnly.anyEnabled)
    }
}
