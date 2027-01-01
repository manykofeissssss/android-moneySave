package com.example.billkeeper.diagnostics

import com.example.billkeeper.notification.ReminderTime
import com.example.billkeeper.notification.atMillis
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PerformanceTest {
    @get:Rule val temp = TemporaryFolder()
    private val today = LocalDate.of(2026, 12, 26)
    private val zone = ZoneId.of("Asia/Shanghai")

    @Test fun reminderUsesTodayAndSubmissionTimeIncludingStartupCatchup() {
        val deadline = ReminderTime(9, 53).atMillis(today, zone)
        val timing = reminderMetric("记账提醒一", deadline, deadline + 554, deadline + 583,
            "进程启动补发", true, true, zone)
        assertEquals(583L, timing.value)
        assertFalse(timing.abnormal)
        assertTrue(timing.detail.contains("09:53:00.583"))
        assertTrue(timing.detail.contains("进程启动补发"))
        assertTrue(timing.detail.contains("09:53:00.000"))
        val failed = reminderMetric("每日简报", deadline, deadline, deadline + 9, "备用任务", false, false, zone)
        assertEquals("未提交", failed.status)
        assertTrue(failed.abnormal)
    }

    @Test fun thresholdBoundariesAndFailures() {
        val delays = listOf(3000L, 3001L, 30000L, 30001L, 300000L, 300001L)
        assertEquals(listOf("正常", "轻微延迟", "轻微延迟", "明显延迟", "明显延迟", "严重延迟"),
            delays.map { Metric(Kind.REMINDER, it).status })
        for (kind in Kind.entries - Kind.MEMORY - Kind.PSS) {
            assertFalse(Metric(kind, kind.limit).abnormal)
            assertTrue(Metric(kind, kind.limit + 1).abnormal)
            assertTrue(Metric(kind, 1, failed = true).abnormal)
        }
        assertTrue(Metric(Kind.MEMORY, 80, total = 100).abnormal)
        assertFalse(Metric(Kind.MEMORY, 79, total = 100).abnormal)
    }

    @Test fun slowTabsSurviveAnomalyFilteringWithoutDoubleCountingWindowFrames() {
        val tab = Metric(Kind.TAB, 330, "支出总览 → 记录支出", total = 34, slow = 1)
        assertTrue(tab.abnormal)
        assertEquals("存在慢帧", tab.status)
        assertFalse(tab.copy(slow = 0).abnormal)
        val metrics = listOf(tab, Metric(Kind.FRAME, 45, total = 90, slow = 2))
        val rows = metrics.map { LogEvent("$today 10:00:00.000", Area.PERF, Severity.INFO, it.name, metric = it) }
        val ui = dashboard(rows, false, today).getValue(Section.UI)
        assertEquals(90L, ui.frames)
        assertEquals(2L, ui.slowFrames)
    }

    @Test fun refusedNotificationCountsAsAttemptWithoutSkewingDelay() {
        val records = listOf(
            Metric(Kind.REMINDER, 1000),
            Metric(Kind.REMINDER, 120000, failed = true)
        ).map { LogEvent("$today 10:00:00.000", Area.PERF, Severity.INFO, "提醒", metric = it) }
        val summary = dashboard(records, false, today).getValue(Section.REMINDERS)
        assertEquals(2, summary.attempts)
        assertEquals(1, summary.successful)
        assertEquals(1000L, summary.measures.single().average)
        assertEquals("6分49秒", Kind.REMINDER.format(409092))
    }

    @Test fun dashboardFiltersByCalendarDayAndSeparatesRequestsTasksAndFrames() {
        val store = LogStore(temp.root)
        fun save(metric: Metric, daysAgo: Long = 0L) {
            store.append(Area.PERF, Severity.INFO, metric.name, null,
                today.minusDays(daysAgo).atStartOfDay(), metric)
        }
        save(Metric(Kind.AI, 400, failed = true), 6)
        save(Metric(Kind.AI, 200))
        save(Metric(Kind.REPORT, 900))
        save(Metric(Kind.FRAME, 55, total = 300, slow = 9))
        save(Metric(Kind.FRAME, 26, total = 20, slow = 0))
        store.append(Area.APP, Severity.INFO, "旧版无性能字段", null, today.atStartOfDay())
        val rows = store.read(today)
        val day = dashboard(rows, false, today)
        val week = dashboard(rows, true, today)
        assertEquals(1, day.getValue(Section.REPORTS).attempts)
        val reports = week.getValue(Section.REPORTS)
        assertEquals(2, reports.attempts)
        assertEquals(1, reports.successful)
        val requests = reports.measures.single { it.kind == Kind.AI }
        assertEquals(200, requests.latest)
        assertEquals(300, requests.average)
        assertEquals(400, requests.maximum)
        assertEquals(320, week.getValue(Section.UI).frames)
        assertEquals(9, week.getValue(Section.UI).slowFrames)
    }

    @Test fun anomalySwitchPersistsAndKeepsHistoryButFiltersOnlyFutureMetrics() = runBlocking {
        DebugLog.initialize(temp.root)
        try {
            DebugLog.configure(LogMode.BASIC)
            DebugLog.metric(Metric(Kind.DB, 42))
            DebugLog.setAnomaliesOnly(true)
            DebugLog.initialize(temp.root)
            assertTrue(DebugLog.anomaliesOnly.value)
            DebugLog.metric(Metric(Kind.DB, 99))
            DebugLog.metric(Metric(Kind.DB, 101))
            DebugLog.metric(Metric(Kind.REMINDER, 10, failed = true))
            DebugLog.info(Area.APP, "普通日志")
            val rows = DebugLog.read()
            assertTrue(rows.any { it.message == "普通日志" })
            assertEquals(listOf(10L, 101L, 42L), rows.mapNotNull { it.metric?.value })
            DebugLog.setAnomaliesOnly(false)
            DebugLog.metric(Metric(Kind.DB, 3))
            assertEquals(3L, DebugLog.read().first().metric?.value)
            DebugLog.configure(LogMode.PAUSED)
            DebugLog.metric(Metric(Kind.DB, 1000))
            assertEquals(3L, DebugLog.read().first().metric?.value)
        } finally {
            DebugLog.configure(LogMode.OFF)
        }
        assertEquals(0L, DebugLog.size())
    }

    @Test fun emptyRoomResultsCountAsReadyAndContinuousQueriesTimeOnlyFirstBatch() = runBlocking {
        DebugLog.initialize(temp.root)
        try {
            DebugLog.configure(LogMode.BASIC)
            val home = HomeReadiness()
            for (i in 1..5) {
                home.observe("月度 $i", flowOf(emptyList<Int>(), listOf(i)).timedQuery("查询")).toList()
            }
            val metrics = DebugLog.read().mapNotNull { it.metric }
            assertEquals(5, metrics.count { it.kind == Kind.DB })
            assertTrue(metrics.filter { it.kind == Kind.DB }.all { it.detail.endsWith("返回 0 条") })
            assertEquals(1, metrics.count { it.kind == Kind.HOME })
            assertEquals(1, metrics.count { it.kind == Kind.FIRST_READ })
        } finally {
            DebugLog.configure(LogMode.OFF)
        }
    }
}
