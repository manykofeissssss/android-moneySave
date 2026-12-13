package com.example.billkeeper.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.billkeeper.data.model.DatedAmount
import com.example.billkeeper.data.model.LedgerEntry
import com.example.billkeeper.data.model.parseYuanToCents
import com.example.billkeeper.data.repository.LedgerRepository
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

data class LedgerSearchFilter(
    val keyword: String = "",
    val isIncome: Boolean? = null,
    val category: String? = null,
    val startDate: LocalDate? = null,
    val endDate: LocalDate? = null,
    val minAmount: String = "",
    val maxAmount: String = ""
) {
    internal val minCents = parseYuanToCents(minAmount, allowZero = true)
    internal val maxCents = parseYuanToCents(maxAmount, allowZero = true)
    val error: String? = when {
        startDate != null && endDate != null && startDate > endDate -> "开始日期不能晚于结束日期"
        minAmount.isNotBlank() && minCents == null -> "请输入有效的最低金额"
        maxAmount.isNotBlank() && maxCents == null -> "请输入有效的最高金额"
        minCents != null && maxCents != null && minCents > maxCents -> "最低金额不能高于最高金额"
        else -> null
    }
}

data class LedgerSearchResult(val entries: List<LedgerEntry>) {
    val totalIncomeCents = entries.sumOf { if (it.isIncome) it.amountCents else 0L }
    val totalExpenseCents = entries.sumOf { if (it.isIncome) 0L else it.amountCents }
    val balanceCents: Long get() = totalIncomeCents - totalExpenseCents
}

data class MonthlyTrend(val month: YearMonth, val incomeCents: Long, val expenseCents: Long) {
    val balanceCents: Long get() = incomeCents - expenseCents
}

class LedgerInsightsViewModel(
    private val repository: LedgerRepository,
    private val clock: Clock = Clock.systemDefaultZone()
) : ViewModel() {
    fun search(filter: LedgerSearchFilter): Flow<LedgerSearchResult> {
        if (filter.error != null) return flowOf(LedgerSearchResult(emptyList()))
        return repository.searchEntries(
            startMs = filter.startDate?.let { dayRangeMillis(it, clock.zone).first } ?: Long.MIN_VALUE,
            endExclusiveMs = filter.endDate?.let { dayRangeMillis(it, clock.zone).second } ?: Long.MAX_VALUE,
            minCents = filter.minCents ?: Long.MIN_VALUE,
            maxCents = filter.maxCents ?: Long.MAX_VALUE,
            isIncome = filter.isIncome,
            category = filter.category,
            keyword = filter.keyword.trim()
        ).map(::LedgerSearchResult).flowOn(Dispatchers.Default)
    }

    fun trends(monthCount: Int): Flow<List<MonthlyTrend>> = flow {
        require(monthCount == 6 || monthCount == 12)
        // 在页面恢复收集时重新计算当前月，避免跨月后继续显示旧区间。
        val last = YearMonth.now(clock)
        val first = last.minusMonths(monthCount - 1L)
        val start = monthRangeMillis(first.year, first.monthValue - 1, clock.zone).first
        val endExclusive = monthRangeMillis(last.year, last.monthValue - 1, clock.zone).second
        emitAll(repository.amountsBetween(start, endExclusive).map { amounts ->
            monthlyTrends(first, monthCount, amounts, clock.zone)
        })
    }.flowOn(Dispatchers.Default)

    companion object {
        fun factory(repository: LedgerRepository) = viewModelFactory {
            initializer { LedgerInsightsViewModel(repository) }
        }
    }
}

internal fun monthlyTrends(
    first: YearMonth,
    count: Int,
    amounts: List<DatedAmount>,
    zone: ZoneId
): List<MonthlyTrend> {
    val income = LongArray(count)
    val expense = LongArray(count)
    for (entry in amounts) {
        val month = YearMonth.from(Instant.ofEpochMilli(entry.date).atZone(zone))
        val index = ChronoUnit.MONTHS.between(first, month).toInt()
        if (index !in income.indices) continue
        if (entry.isIncome) income[index] += entry.amountCents else expense[index] += entry.amountCents
    }
    return List(count) { MonthlyTrend(first.plusMonths(it.toLong()), income[it], expense[it]) }
}
