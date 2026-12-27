package com.example.billkeeper.domain.report

import com.example.billkeeper.data.local.entity.BillItem
import com.example.billkeeper.data.local.entity.DailyReport
import com.example.billkeeper.data.local.entity.IncomeItem
import com.example.billkeeper.data.local.entity.MonthlyBudget
import com.example.billkeeper.data.model.CategorySummary
import com.example.billkeeper.data.model.formatCurrency
import java.time.LocalDate
import java.time.ZoneId

data class ReportOptions(
    val showTotal: Boolean = true,
    val showTop: Boolean = true,
    val showBudget: Boolean = true,
    val showIncome: Boolean = true,
    val allExpensesForAi: Boolean = false
) {
    val anyEnabled: Boolean get() = showTotal || showTop || showBudget || showIncome
}

internal class ReportWindow(date: LocalDate, zoneId: ZoneId) {
    val monthStart = date.withDayOfMonth(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
    val dayStart = date.atStartOfDay(zoneId).toInstant().toEpochMilli()
    val endExclusive = date.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
}

private val lineBreaks = Regex("""[\p{Cc}\p{Zl}\p{Zp}]+""")
internal fun String.singleLine(): String = replace(lineBreaks, " ").trim()

internal val expenseOrder = compareByDescending<BillItem> { it.amountCents }
    .thenByDescending { it.date }
    .thenByDescending { it.id }

internal fun buildDailyReport(
    date: LocalDate,
    options: ReportOptions,
    bills: List<BillItem>,
    budgets: List<MonthlyBudget>,
    monthToDate: List<CategorySummary>,
    createdAt: Long = System.currentTimeMillis(),
    incomes: List<IncomeItem> = emptyList()
): DailyReport? {
    if (!options.anyEnabled) return null
    val expenses = bills.filter { it.amountCents > 0 }
    val positiveIncomes = incomes.filter { it.amountCents > 0 }
    if (expenses.isEmpty() && (!options.showIncome || positiveIncomes.isEmpty())) return null

    val total = if (options.showTotal) expenses.sumOf { it.amountCents } else null
    val top = if (options.showTop) {
        expenses.sortedWith(expenseOrder).take(3).joinToString("\n") {
            val description = it.note.singleLine().ifEmpty { it.category.singleLine() }
            "$description ${formatCurrency(it.amountCents)}"
        }
    } else ""

    val alerts = if (options.showBudget) {
        val active = expenses.mapTo(mutableSetOf()) { it.category }
        val spent = monthToDate.associate { it.category to it.totalCents }
        budgets.mapNotNull { budget ->
            val amount = spent[budget.category] ?: return@mapNotNull null
            if (budget.category !in active || amount <= budget.limitCents) return@mapNotNull null
            budget.category to (amount - budget.limitCents)
        }.sortedWith(compareByDescending<Pair<String, Long>> { it.second }.thenBy { it.first })
            .joinToString("\n") { (category, excess) ->
                "${category.singleLine()}超出 ${formatCurrency(excess)}"
            }
    } else ""

    val income = if (options.showIncome) positiveIncomes.sumOf { it.amountCents } else null
    if (total == null && top.isEmpty() && alerts.isEmpty() && (income == null || income == 0L)) return null
    return DailyReport(date.toString(), createdAt, total, top, alerts, income)
}
