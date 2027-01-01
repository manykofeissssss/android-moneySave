package com.example.billkeeper.ui.shared

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

class LedgerEntryFormTest {
    private val zoneId = ZoneId.of("Asia/Shanghai")

    @Test
    fun pageBarAlwaysShowsBothEndsAndCurrentPage() {
        assertEquals(listOf(1, 2, 3, null, 6), visiblePageNumbers(1, 6))
        assertEquals(listOf(1, null, 5, null, 10), visiblePageNumbers(5, 10))
        for (count in 1..100) for (current in 1..count) {
            val numbers = visiblePageNumbers(current, count).filterNotNull()
            assertEquals(1, numbers.first())
            assertEquals(count, numbers.last())
            assertEquals(true, current in numbers)
            assertEquals(numbers.distinct().sorted(), numbers)
        }
    }

    @Test
    fun datePickerConversion_preservesLocalCalendarDate() {
        val localStart = LocalDate.of(2026, 7, 24)
            .atStartOfDay(zoneId)
            .toInstant()
            .toEpochMilli()

        val datePickerValue = localStart.toDatePickerUtcMillis(zoneId)
        val convertedBack = datePickerValue.toLocalStartOfDayMillis(zoneId)

        assertEquals("2026-07-24T00:00:00Z", Instant.ofEpochMilli(datePickerValue).toString())
        assertEquals(localStart, convertedBack)
    }

    @Test
    fun withTimeFrom_combinesSelectedDateAndSourceTime() {
        val selectedDate = LocalDate.of(2026, 8, 10)
            .atStartOfDay(zoneId)
            .toInstant()
            .toEpochMilli()
        val timeSource = LocalDateTime.of(2026, 8, 12, 14, 35, 27)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()

        val result = selectedDate.withTimeFrom(timeSource, zoneId)

        assertEquals(
            LocalDateTime.of(2026, 8, 10, 14, 35, 27),
            Instant.ofEpochMilli(result).atZone(zoneId).toLocalDateTime()
        )
    }

    @Test
    fun withLocalTime_preservesSelectedDate() {
        val selectedDate = LocalDate.of(2026, 10, 5)
            .atStartOfDay(zoneId)
            .toInstant()
            .toEpochMilli()

        val result = selectedDate.withLocalTime(LocalTime.of(18, 30), zoneId)

        assertEquals(
            LocalDateTime.of(2026, 10, 5, 18, 30),
            Instant.ofEpochMilli(result).atZone(zoneId).toLocalDateTime()
        )
    }
}
