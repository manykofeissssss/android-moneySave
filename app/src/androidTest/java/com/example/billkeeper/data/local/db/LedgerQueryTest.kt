package com.example.billkeeper.data.local.db

import android.content.Context
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.room.withTransaction
import com.example.billkeeper.viewmodel.LedgerViewModel
import com.example.billkeeper.viewmodel.SHOW_ALL
import kotlinx.coroutines.cancel
import kotlinx.coroutines.withTimeout
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.billkeeper.data.local.entity.BillItem
import com.example.billkeeper.data.local.entity.IncomeItem
import com.example.billkeeper.data.repository.LedgerRepository
import com.example.billkeeper.viewmodel.LedgerInsightsViewModel
import com.example.billkeeper.viewmodel.LedgerSearchFilter
import com.example.billkeeper.viewmodel.MonthlyTrend
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LedgerQueryTest {
    private lateinit var database: AppDatabase
    private lateinit var repository: LedgerRepository
    private lateinit var insights: LedgerInsightsViewModel
    private val zone = ZoneId.of("Asia/Shanghai")
    private val january = LocalDate.of(2027, 1, 1)
    private val midnight = january.atStartOfDay(zone).toInstant().toEpochMilli()

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(), AppDatabase::class.java
        ).build()
        repository = LedgerRepository(database)
        val clock = Clock.fixed(Instant.parse("2027-01-10T10:00:00Z"), zone)
        insights = LedgerInsightsViewModel(repository, clock)
    }

    @After
    fun close() = database.close()

    @Test
    fun manualPagesKeepMonthlyTotalsIndependentPositionsAndSharedSize() = runBlocking {
        val month = YearMonth.now()
        val start = month.atDay(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val end = month.plusMonths(1).atDay(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        database.withTransaction {
            for (id in 1..118) database.billDao().insert(BillItem(id, "餐饮", 100, start))
            for (id in 1..21) database.incomeDao().insert(IncomeItem(id, "工资", 200, start))
            database.billDao().insert(BillItem(119, "交通", 1, end))
            database.incomeDao().insert(IncomeItem(22, "其他", 1, start - 1))
        }

        val prefs = ApplicationProvider.getApplicationContext<Context>()
            .getSharedPreferences("ledger_display_test", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val vm = LedgerViewModel(repository, prefs)
        try {
            withTimeout(10000) {
                val initial = vm.monthlyBills.first { it.total == 118 }
                assertEquals(20, initial.entries.size)
                assertEquals(6, initial.choice.pageCount(initial.total))
                assertEquals((118 downTo 99).toList(), initial.entries.map { it.id })
                vm.monthlyIncomes.first { it.total == 21 }
                vm.selectBillPage(6)
                vm.selectIncomePage(2)
                val last = vm.monthlyBills.first { it.choice.number == 6 }
                assertEquals((18 downTo 1).toList(), last.entries.map { it.id })
                val tail = vm.monthlyIncomes.first { it.choice.number == 2 }.entries.single()
                assertEquals(1, tail.id)
                val summary = vm.monthlyUiState.first { it.billCount == 118 && it.totalIncomeCents == 4200L }
                assertEquals(11800L, summary.totalExpenseCents)
                assertEquals(21, summary.incomeCount)

                repository.deleteIncome(tail)
                assertEquals(1, vm.monthlyIncomes.first { it.total == 20 }.choice.number)
                assertEquals(6, vm.monthlyBills.value.choice.number)
                repository.insertIncome(tail)
                assertEquals(1, vm.monthlyIncomes.first { it.total == 21 }.choice.number)

                vm.setEntryPageSize(10)
                assertEquals(1, vm.monthlyBills.first { it.entries.size == 10 }.choice.number)
                assertEquals(10, vm.monthlyIncomes.first { it.entries.size == 10 }.choice.size)
                val restored = LedgerViewModel(repository, prefs)
                try {
                    assertEquals(10, restored.monthlyBills.first { it.total == 118 }.entries.size)
                } finally {
                    restored.viewModelScope.cancel()
                }
                vm.setEntryPageSize(SHOW_ALL)
                vm.monthlyBills.first { it.entries.size == 118 }
                vm.monthlyIncomes.first { it.entries.size == 21 }
                vm.setEntryPageSize(20)
                vm.monthlyBills.first { it.entries.size == 20 }
                vm.selectBillPage(3)
                vm.monthlyBills.first { it.choice.number == 3 }
                vm.addBill("餐饮", 500, "", start)
                vm.monthlyBills.first { it.total == 119 && it.choice.number == 1 }
                vm.selectBillPage(2)
                vm.monthlyBills.first { it.choice.number == 2 }
                vm.goToNextMonth()
                val next = vm.monthlyBills.first { it.monthStart == end }
                assertEquals(1, next.choice.number)
                assertEquals(119, next.entries.single().id)
                vm.goToPreviousMonth()
                assertEquals(1, vm.monthlyBills.first { it.monthStart == start }.choice.number)
            }
        } finally {
            vm.viewModelScope.cancel()
            prefs.edit().clear().commit()
        }
    }

    @Test
    fun searchMergesBothTablesWithoutLosingDuplicateIdsAndOrdersAcrossYears() = runBlocking {
        repository.insertIncome(IncomeItem(1, "工资", 100_020, midnight, "New Year"))
        repository.insertBill(BillItem(1, "餐饮", 1_725, midnight - 1, "new year 晚餐"))
        repository.insertBill(BillItem(2, "交通", 200, midnight - 2))
        val results = insights.search(LedgerSearchFilter(keyword = "  NEW year ")).first()
        assertEquals(listOf("income-1", "expense-1"), results.entries.map { it.key })
        assertEquals(100_020L, results.totalIncomeCents)
        assertEquals(1_725L, results.totalExpenseCents)
        assertEquals(3, insights.search(LedgerSearchFilter()).first().entries.size)
        assertEquals("工资", insights.search(LedgerSearchFilter(keyword = "工")).first().entries.single().category)
        assertEquals("餐饮", insights.search(LedgerSearchFilter(keyword = "餐饮")).first().entries.single().category)
    }

    @Test
    fun literalKeywordAndCombinedFiltersUseInclusiveDateAndCentBoundaries() = runBlocking {
        val tomorrow = january.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val item = BillItem(1, "其他", 99, midnight, "10%_折扣")
        listOf(
            item, item.copy(id = 2, date = tomorrow - 1, amountCents = 101),
            item.copy(id = 3, date = midnight - 1), item.copy(id = 4, date = tomorrow),
            item.copy(id = 5, category = "餐饮"), item.copy(id = 6, note = "10折扣"),
            item.copy(id = 7, amountCents = 98), item.copy(id = 8, amountCents = 102)
        ).forEach { repository.insertBill(it) }
        repository.insertIncome(IncomeItem(1, "其他", 100, midnight, "10%_折扣"))
        val filter = LedgerSearchFilter(
            keyword = "%_", isIncome = false, category = "其他",
            startDate = january, endDate = january, minAmount = "0.99", maxAmount = "1.01"
        )
        val results = insights.search(filter).first()
        assertEquals(listOf(2, 1), results.entries.map { it.id })
        assertEquals(200L, results.totalExpenseCents)
        assertEquals(0L, results.totalIncomeCents)
        val income = insights.search(filter.copy(isIncome = true)).first()
        assertEquals("income-1", income.entries.single().key)
        assertTrue(insights.search(filter.copy(maxAmount = "0.99", keyword = "不存在")).first().entries.isEmpty())
    }

    @Test
    fun rollingWindowsStartAtLocalMidnightAndExcludeNextMonth() = runBlocking {
        fun start(month: String) = YearMonth.parse(month).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        repository.insertBill(BillItem(1, "住房", 300, start("2026-02") - 1))
        repository.insertBill(BillItem(2, "住房", 400, start("2026-02")))
        repository.insertIncome(IncomeItem(1, "投资", 500, start("2026-08")))
        repository.insertBill(BillItem(3, "交通", 100, midnight - 1))
        repository.insertIncome(IncomeItem(2, "工资", 7_000, midnight))
        repository.insertBill(BillItem(4, "交通", 200, start("2027-02")))
        val six = insights.trends(6).first()
        val year = insights.trends(12).first()
        assertEquals(12, year.size)
        assertEquals(MonthlyTrend(YearMonth.of(2026, 2), 0, 400), year.first())
        assertEquals(year.takeLast(6), six)
        assertEquals(MonthlyTrend(YearMonth.of(2026, 8), 500, 0), six.first())
        assertEquals(MonthlyTrend(YearMonth.of(2026, 12), 0, 100), six[4])
        assertEquals(MonthlyTrend(YearMonth.of(2027, 1), 7_000, 0), six.last())
        assertEquals(500L, year.sumOf { it.expenseCents })
    }
}
