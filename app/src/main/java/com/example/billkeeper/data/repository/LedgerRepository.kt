package com.example.billkeeper.data.repository

import androidx.room.withTransaction
import com.example.billkeeper.data.local.entity.AiDailyReport
import com.example.billkeeper.domain.report.aiReportInput
import com.example.billkeeper.domain.report.reportOptionsMask
import com.example.billkeeper.data.local.db.AppDatabase
import com.example.billkeeper.data.local.entity.BillItem
import com.example.billkeeper.data.local.entity.CurrentFunds
import com.example.billkeeper.data.local.entity.DailyReport
import com.example.billkeeper.data.local.entity.IncomeItem
import com.example.billkeeper.data.local.entity.MonthlyBudget
import com.example.billkeeper.data.local.entity.RecurringEntry
import com.example.billkeeper.data.model.CategorySummary
import com.example.billkeeper.data.model.DatedAmount
import com.example.billkeeper.data.model.LedgerEntry
import com.example.billkeeper.domain.recurring.RecurringEntryType
import com.example.billkeeper.domain.report.ReportOptions
import com.example.billkeeper.domain.report.ReportWindow
import com.example.billkeeper.domain.report.buildDailyReport
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class LedgerRepository(private val db: AppDatabase) {
    val allBills: Flow<List<BillItem>> = db.billDao().getAll()
    val categorySummary: Flow<List<CategorySummary>> = db.billDao().getCategorySummary()
    val totalExpense: Flow<Long> = db.billDao().getTotalExpense()

    val currentFunds: Flow<CurrentFunds?> = db.currentFundsDao().observe()

    fun searchEntries(
        startMs: Long,
        endExclusiveMs: Long,
        minCents: Long = Long.MIN_VALUE,
        maxCents: Long = Long.MAX_VALUE,
        isIncome: Boolean? = null,
        category: String? = null,
        keyword: String = ""
    ): Flow<List<LedgerEntry>> = db.ledgerQueryDao().search(
        startMs, endExclusiveMs, minCents, maxCents, isIncome, category, keyword
    )

    fun amountsBetween(startMs: Long, endExclusiveMs: Long): Flow<List<DatedAmount>> =
        db.ledgerQueryDao().amountsBetween(startMs, endExclusiveMs)

    fun observeDailyReports(): Flow<List<DailyReport>> = db.dailyReportDao().observeAll()

    fun observeDailyReport(date: String): Flow<DailyReport?> = db.dailyReportDao().observeByDate(date)

    fun observeAiReport(date: String): Flow<AiDailyReport?> = db.aiDailyReportDao().observe(date)

    suspend fun aiReport(date: String): AiDailyReport? = db.aiDailyReportDao().get(date)

    suspend fun claimAiAttempt(date: String): Boolean =
        db.aiDailyReportDao().claimAttempt(date, System.currentTimeMillis()) == 1

    suspend fun completeAiReport(date: String, text: String, model: String, version: String) =
        db.aiDailyReportDao().complete(date, text, model, version, System.currentTimeMillis())

    // Preview reads current data without creating or changing an archived report.
    internal suspend fun previewAiInput(date: LocalDate, options: ReportOptions, includeNotes: Boolean): String? =
        db.withTransaction {
            val window = ReportWindow(date, ZoneId.systemDefault())
            aiReportInput(date, options, includeNotes,
                db.billDao().getBillsSnapshot(window.dayStart, window.endExclusive),
                if (options.showBudget) db.monthlyBudgetDao().getByMonth(date.year, date.monthValue) else emptyList(),
                if (options.showBudget) db.billDao().getCategoryTotalsSnapshot(window.monthStart, window.endExclusive) else emptyList())
        }

    suspend fun getOrCreateDailyReport(
        date: LocalDate,
        options: ReportOptions,
        zoneId: ZoneId = ZoneId.systemDefault(),
        aiIncludeNotes: Boolean? = null
    ): DailyReport? = db.withTransaction {
        val reports = db.dailyReportDao()
        // Retries must use the original document, even after bills or preferences change.
        reports.getByDate(date.toString())?.let { return@withTransaction it }
        if (!options.anyEnabled) return@withTransaction null

        val window = ReportWindow(date, zoneId)
        val bills = db.billDao().getBillsSnapshot(window.dayStart, window.endExclusive)
        if (bills.isEmpty()) return@withTransaction null
        val budgets = if (options.showBudget) {
            db.monthlyBudgetDao().getByMonth(date.year, date.monthValue)
        } else emptyList()
        val monthToDate = if (budgets.isNotEmpty()) {
            db.billDao().getCategoryTotalsSnapshot(window.monthStart, window.endExclusive)
        } else emptyList()

        val report = buildDailyReport(date, options, bills, budgets, monthToDate) ?: return@withTransaction null
        reports.insert(report)
        if (aiIncludeNotes != null) {
            aiReportInput(date, options, aiIncludeNotes, bills, budgets, monthToDate)?.let { input ->
                db.aiDailyReportDao().insert(AiDailyReport(date.toString(), input, reportOptionsMask(options), aiIncludeNotes))
            }
        }
        report
    }

    suspend fun saveCurrentFunds(amountCents: Long) = db.withTransaction {
        db.currentFundsDao().save(
            CurrentFunds(
                amountCents = amountCents,
                incomeSnapshotCents = db.incomeDao().getTotalIncomeSnapshot(),
                expenseSnapshotCents = db.billDao().getTotalExpenseSnapshot()
            )
        )
    }

    suspend fun insertBill(bill: BillItem) = db.billDao().insert(bill)
    suspend fun updateBill(bill: BillItem) = db.billDao().update(bill)
    suspend fun deleteBill(bill: BillItem) = db.billDao().delete(bill)
    suspend fun getBillById(id: Int) = db.billDao().getById(id)

    fun getBillsByMonth(startMs: Long, endMs: Long): Flow<List<BillItem>> =
        db.billDao().getByMonth(startMs, endMs)

    fun getBillsByCategoryAndMonth(category: String, startMs: Long, endMs: Long): Flow<List<BillItem>> =
        db.billDao().getByCategoryAndMonth(category, startMs, endMs)

    fun getBillsBetween(startMs: Long, endExclusiveMs: Long): Flow<List<BillItem>> =
        db.billDao().getByMonth(startMs, endExclusiveMs)

    fun getTotalExpenseByMonth(startMs: Long, endMs: Long): Flow<Long> =
        db.billDao().getTotalExpenseByMonth(startMs, endMs)

    fun getCategorySummaryByMonth(startMs: Long, endMs: Long): Flow<List<CategorySummary>> =
        db.billDao().getCategorySummaryByMonth(startMs, endMs)

    val allIncomes: Flow<List<IncomeItem>> = db.incomeDao().getAll()
    val totalIncome: Flow<Long> = db.incomeDao().getTotalIncome()

    fun observeBudgetsByMonth(
        year: Int,
        month: Int
    ): Flow<List<MonthlyBudget>> =
        db.monthlyBudgetDao().observeByMonth(year, month)

    suspend fun upsertBudget(budget: MonthlyBudget) =
        db.monthlyBudgetDao().upsert(budget)

    /** 返回新增的分类数。若上月没有预算，返回 null。 */
    suspend fun carryOverBudgets(target: YearMonth): Int? = db.withTransaction {
        val dao = db.monthlyBudgetDao()
        val previous = target.minusMonths(1)
        val source = dao.getByMonth(previous.year, previous.monthValue)
        if (source.isEmpty()) return@withTransaction null

        val budgets = source.map { it.copy(year = target.year, month = target.monthValue) }
        dao.insertMissing(budgets).count { rowId -> rowId != -1L }
    }

    suspend fun deleteBudget(
        year: Int,
        month: Int,
        category: String
    ) = db.monthlyBudgetDao().delete(year, month, category)

    suspend fun insertIncome(income: IncomeItem) = db.incomeDao().insert(income)
    suspend fun updateIncome(income: IncomeItem) = db.incomeDao().update(income)
    suspend fun deleteIncome(income: IncomeItem) = db.incomeDao().delete(income)
    suspend fun getIncomeById(id: Int) = db.incomeDao().getById(id)

    fun getIncomesByMonth(startMs: Long, endMs: Long): Flow<List<IncomeItem>> =
        db.incomeDao().getByMonth(startMs, endMs)

    fun getIncomeSummaryByMonth(startMs: Long, endMs: Long): Flow<List<CategorySummary>> =
        db.incomeDao().getSourceSummaryByMonth(startMs, endMs)

    fun getIncomesBetween(startMs: Long, endExclusiveMs: Long): Flow<List<IncomeItem>> =
        db.incomeDao().getByMonth(startMs, endExclusiveMs)

    fun getTotalIncomeByMonth(startMs: Long, endMs: Long): Flow<Long> =
        db.incomeDao().getTotalIncomeByMonth(startMs, endMs)

    val recurringEntries: Flow<List<RecurringEntry>> = db.recurringEntryDao().observeAll()

    suspend fun getRecurringEntryById(id: Int): RecurringEntry? =
        db.recurringEntryDao().getById(id)

    suspend fun getDueRecurringEntries(nowMillis: Long): List<RecurringEntry> =
        db.recurringEntryDao().getDueEntries(nowMillis)

    suspend fun upsertRecurringEntry(entry: RecurringEntry) =
        db.recurringEntryDao().upsert(entry)

    suspend fun saveRecurringEntry(
        id: Int,
        update: (RecurringEntry?) -> RecurringEntry
    ): Boolean = db.withTransaction {
        val existing = if (id == 0) null else {
            requireNotNull(db.recurringEntryDao().getById(id)) { "周期记账已不存在，请刷新后重试" }
        }
        db.recurringEntryDao().upsert(update(existing))
        existing == null
    }

    suspend fun setRecurringEntryEnabled(id: Int, enabled: Boolean) {
        check(db.recurringEntryDao().setEnabled(id, enabled) == 1) {
            "周期记账已不存在，请刷新后重试"
        }
    }

    suspend fun deleteRecurringEntry(id: Int) =
        db.recurringEntryDao().deleteById(id)

    suspend fun executeRecurringOccurrences(
        entryId: Int,
        expectedNextRunAt: Long,
        occurrenceTimes: List<Long>,
        nextRunAt: Long
    ): Boolean = db.withTransaction {
        val entry = db.recurringEntryDao().getById(entryId)
            ?: return@withTransaction false
        if (!entry.enabled || entry.nextRunAt != expectedNextRunAt || occurrenceTimes.isEmpty()) {
            return@withTransaction false
        }

        occurrenceTimes.forEach { occurrenceTime ->
            when (entry.entryType) {
                RecurringEntryType.EXPENSE -> db.billDao().insert(
                    BillItem(
                        category = entry.categoryOrSource,
                        amountCents = entry.amountCents,
                        date = occurrenceTime,
                        note = entry.note
                    )
                )

                RecurringEntryType.INCOME -> db.incomeDao().insert(
                    IncomeItem(
                        source = entry.categoryOrSource,
                        amountCents = entry.amountCents,
                        date = occurrenceTime,
                        note = entry.note
                    )
                )
            }
        }

        db.recurringEntryDao().upsert(
            entry.copy(
                nextRunAt = nextRunAt,
                lastExecutedAt = occurrenceTimes.last()
            )
        )
        true
    }
}
