package com.example.billkeeper.viewmodel

import com.example.billkeeper.data.model.DatedAmount
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class LedgerInsightsTest {
    private val zone = ZoneId.of("Asia/Shanghai")

    @Test
    fun acceptsZeroExactAmountsAndOpenEndedRanges() {
        assertNull(LedgerSearchFilter().error)
        assertNull(LedgerSearchFilter(maxAmount = "0.00").error)
        val filter = LedgerSearchFilter(minAmount = ".01", maxAmount = "0.01")
        assertNull(filter.error)
        assertEquals(1L, filter.minCents)
        assertEquals(1L, filter.maxCents)
        assertNull(filter.copy(minAmount = "", endDate = LocalDate.of(2026, 1, 1)).error)
    }

    @Test
    fun invalidAmountsAreNeverTreatedAsUnbounded() {
        for (input in listOf(".", "0.001", "-5", "1e3", "92233720368547758.08")) {
            assertNotNull(input, LedgerSearchFilter(minAmount = input).error)
            assertNotNull(input, LedgerSearchFilter(maxAmount = input).error)
        }
        assertNotNull(LedgerSearchFilter(minAmount = "10.01", maxAmount = "10").error)
    }

    @Test
    fun rejectsInvertedDateRangeAndAcceptsSingleDay() {
        val date = LocalDate.of(2026, 12, 31)
        assertNotNull(LedgerSearchFilter(startDate = date.plusDays(1), endDate = date).error)
        assertNull(LedgerSearchFilter(startDate = date, endDate = date).error)
    }

    @Test
    fun trendsUseLocalMonthBoundariesAndIncludeGaps() {
        val start = YearMonth.of(2026, 12)
        val january = Instant.parse("2026-12-31T16:00:00Z").toEpochMilli()
        val entries = listOf(
            DatedAmount(january, 10_000, true),
            DatedAmount(january - 1, 1, false),
            DatedAmount(january + 1, 71, true),
            DatedAmount(january, 75, false)
        )

        val months = monthlyTrends(start, 6, entries, zone)

        assertEquals(6, months.size)
        assertEquals(MonthlyTrend(start, 0, 1), months.first())
        assertEquals(-1L, months.first().balanceCents)
        assertEquals(MonthlyTrend(YearMonth.of(2027, 1), 10_071, 75), months[1])
        assertEquals(9_996L, months[1].balanceCents)
        assertEquals(MonthlyTrend(YearMonth.of(2027, 5), 0, 0), months.last())
    }

    @Test
    fun emptyYearContainsTwelveZeroMonths() {
        val first = YearMonth.of(2026, 6)
        assertEquals(
            List(12) { MonthlyTrend(first.plusMonths(it.toLong()), 0, 0) },
            monthlyTrends(first, 12, emptyList(), zone)
        )
    }
}
