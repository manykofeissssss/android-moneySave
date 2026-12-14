package com.example.billkeeper.domain.report

import com.example.billkeeper.data.local.entity.BillItem
import com.example.billkeeper.data.local.entity.MonthlyBudget
import com.example.billkeeper.data.model.CategorySummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit

class DailyReportBuilderTest {
    private val date = LocalDate.of(2026, 12, 31)
    private val food = BillItem(1, "餐饮", 1_230L, 1L, "午饭")
    private val foodBudget = MonthlyBudget(2026, 12, "餐饮", 10_000L)
    private val budgetOnly = ReportOptions(showTotal = false, showTop = false)

    @Test
    fun totalIncludesAllExpenses_topThreeAreSingleBillsOrderedByAmountTimeAndId() {
        val bills = listOf(
            food,
            food.copy(id = 4, date = 2, note = "夜宵"),
            food.copy(id = 3, date = 2, note = " \t\n"),
            food.copy(id = 2, amountCents = 1_501, note = " 咖啡\r\n蛋糕 ")
        )
        val report = requireNotNull(buildDailyReport(date, ReportOptions(), bills, emptyList(), emptyList()))
        assertEquals("2026-12-31", report.date)
        assertEquals(5_191L, report.totalCents)
        assertEquals("咖啡 蛋糕 ¥15.01\n夜宵 ¥12.30\n餐饮 ¥12.30", report.topExpenses)
        assertEquals("", report.budgetAlerts)
    }

    @Test
    fun totalAndRankingAreIndependent_andASingleEntryDoesNotNeedPadding() {
        val totalOnly = ReportOptions(showTop = false, showBudget = false)
        val topOnly = ReportOptions(showTotal = false, showBudget = false)
        val bills = listOf(food)
        val budgets = listOf(foodBudget)
        val totals = listOf(CategorySummary("餐饮", 20_000L))
        val total = requireNotNull(buildDailyReport(date, totalOnly, bills, budgets, totals))
        assertEquals(1_230L, total.totalCents)
        assertEquals("", total.topExpenses)
        assertEquals("", total.budgetAlerts)
        val top = requireNotNull(buildDailyReport(date, topOnly, bills, budgets, totals))
        assertNull(top.totalCents)
        assertEquals("午饭 ¥12.30", top.topExpenses)
        assertEquals("", top.budgetAlerts)
    }

    @Test
    fun alertsRequireActivityAndStrictOverrun_evenIfAlreadyOverBudgetBeforeYesterday() {
        val bills = listOf(food, food.copy(category = "交通"), food.copy(category = "娱乐"))
        val budgets = listOf(foodBudget, foodBudget.copy(category = "交通"), foodBudget.copy(category = "日用"))
        val totals = listOf(
            CategorySummary("餐饮", 10_001),
            CategorySummary("交通", 18_000),
            CategorySummary("日用", 20_000),
            CategorySummary("娱乐", 20_000)
        )
        val report = requireNotNull(buildDailyReport(date, budgetOnly, bills, budgets, totals))
        assertNull(report.totalCents)
        assertEquals("", report.topExpenses)
        assertEquals("交通超出 ¥80.00\n餐饮超出 ¥0.01", report.budgetAlerts)
    }

    @Test
    fun emptyResultsDoNotProduceReports() {
        val budgets = listOf(foodBudget)
        val totals = listOf(CategorySummary("餐饮", 10_000L))
        val bills = listOf(food)
        assertNull(buildDailyReport(date, budgetOnly, bills, budgets, totals))
        assertNull(buildDailyReport(date, budgetOnly, bills, emptyList(), totals))
        assertNull(buildDailyReport(date, ReportOptions(), emptyList(), budgets, totals))
        assertNull(buildDailyReport(date, ReportOptions(), listOf(food.copy(amountCents = 0)), budgets, totals))
        assertNull(buildDailyReport(date, budgetOnly.copy(showBudget = false), bills, budgets, totals))
    }

    @Test
    fun monthAndDayAreBasedOnReportDateIncludingYearEnd() {
        val window = ReportWindow(date, ZoneId.of("Asia/Shanghai"))
        assertEquals(Instant.parse("2026-11-30T16:00:00Z").toEpochMilli(), window.monthStart)
        assertEquals(Instant.parse("2026-12-30T16:00:00Z").toEpochMilli(), window.dayStart)
        assertEquals(Instant.parse("2026-12-31T16:00:00Z").toEpochMilli(), window.endExclusive)
    }

    @Test
    fun dayBoundariesHonorLocalClockChanges() {
        val zone = ZoneId.of("America/New_York")
        val spring = ReportWindow(LocalDate.of(2026, 3, 8), zone)
        val autumn = ReportWindow(LocalDate.of(2026, 11, 1), zone)
        assertEquals(TimeUnit.HOURS.toMillis(23), spring.endExclusive - spring.dayStart)
        assertEquals(TimeUnit.HOURS.toMillis(25), autumn.endExclusive - autumn.dayStart)
    }
}
