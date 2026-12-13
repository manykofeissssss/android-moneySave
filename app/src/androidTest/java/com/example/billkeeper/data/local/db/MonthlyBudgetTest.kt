package com.example.billkeeper.data.local.db

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.billkeeper.data.local.entity.MonthlyBudget
import com.example.billkeeper.data.repository.LedgerRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.YearMonth

@RunWith(AndroidJUnit4::class)
class MonthlyBudgetTest {
    private lateinit var database: AppDatabase
    private lateinit var repository: LedgerRepository

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(), AppDatabase::class.java
        ).build()
        repository = LedgerRepository(database)
    }

    @After
    fun close() = database.close()

    @Test
    fun carryOverJanuary_copiesDecemberAndPreservesExistingAmounts() = runBlocking {
        val food = MonthlyBudget(2026, 12, "餐饮", 80_015L)
        val travel = MonthlyBudget(2026, 12, "交通", 12_345L)
        val customFood = MonthlyBudget(2027, 1, "餐饮", 62_000L)
        val rent = MonthlyBudget(2027, 1, "住房", 100_000L)
        listOf(food, travel, customFood, rent).forEach { repository.upsertBudget(it) }

        val january = YearMonth.of(2027, 1)
        assertEquals(1, repository.carryOverBudgets(january))
        assertEquals(0, repository.carryOverBudgets(january))
        assertEquals(
            setOf(customFood, rent, travel.copy(year = 2027, month = 1)),
            repository.observeBudgetsByMonth(2027, 1).first().toSet()
        )
        assertEquals(setOf(food, travel), repository.observeBudgetsByMonth(2026, 12).first().toSet())
    }

    @Test
    fun carryOverWithoutPreviousMonth_doesNotFallBackToOlderBudgets() = runBlocking {
        val existing = MonthlyBudget(2026, 9, "购物", 5_000L)
        repository.upsertBudget(existing)
        repository.upsertBudget(MonthlyBudget(2026, 7, "交通", 20_000L))

        assertNull(repository.carryOverBudgets(YearMonth.of(2026, 9)))
        assertEquals(listOf(existing), repository.observeBudgetsByMonth(2026, 9).first())
    }

    @Test
    fun concurrentCarryOver_copiesAllMissingCategoriesOnlyOnce() = runBlocking {
        val source = listOf(
            MonthlyBudget(2026, 11, "餐饮", 15_000L),
            MonthlyBudget(2026, 11, "交通", 8_900L)
        )
        source.forEach { repository.upsertBudget(it) }

        val december = YearMonth.of(2026, 12)
        val attempts = List(2) { async { repository.carryOverBudgets(december) } }
        assertEquals(listOf(0, 2), attempts.map { requireNotNull(it.await()) }.sorted())
        assertEquals(
            source.map { it.copy(month = 12) }.toSet(),
            repository.observeBudgetsByMonth(2026, 12).first().toSet()
        )
    }
}
