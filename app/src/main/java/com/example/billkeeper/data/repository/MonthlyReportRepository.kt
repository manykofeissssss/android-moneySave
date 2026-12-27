package com.example.billkeeper.data.repository

import androidx.room.withTransaction
import com.example.billkeeper.data.local.dao.MonthlyIndex
import com.example.billkeeper.data.local.dao.ReportCandidate
import com.example.billkeeper.data.local.db.AppDatabase
import com.example.billkeeper.data.local.entity.MonthlyReport
import com.example.billkeeper.diagnostics.*
import com.example.billkeeper.domain.report.*
import java.time.Clock
import java.time.Instant
import java.time.YearMonth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal data class MonthChoice(
    val month: YearMonth, val count: Int, val matches: Int, val withNotes: Int,
    val saved: MonthlyIndex? = null
)

internal fun monthChoice(
    month: YearMonth, entries: List<ReportCandidate>, minimum: Long, saved: MonthlyIndex? = null
): MonthChoice = MonthChoice(month, entries.size, entries.count { it.amountCents >= minimum },
    entries.count { it.amountCents >= minimum && it.hasNote }, saved)

internal class MonthlyInputTooLong : Exception()
internal class MonthUnavailable : Exception()

internal class MonthlyReportRepository(private val db: AppDatabase) {
    private val dao = db.monthlyReportDao()
    private val retryLock = Mutex()

    fun observe(month: YearMonth) = dao.observe(month.toString())

    suspend fun prompt(current: YearMonth, minimum: Long, clock: Clock = Clock.systemDefaultZone()): MonthChoice? {
        val target = current.minusMonths(1)
        if (dao.find(target.toString()) != null) return null
        val rows = dao.candidates(target.startMillis(clock.zone), current.startMillis(clock.zone)).first()
        return if (rows.isEmpty()) null else monthChoice(target, rows, minimum)
    }

    fun choices(minimum: Flow<Long>, clock: Clock = Clock.systemDefaultZone()): Flow<List<MonthChoice>> = flow {
        val current = YearMonth.now(clock)
        val candidates = dao.candidates(Long.MIN_VALUE, current.startMillis(clock.zone)).map { rows ->
            rows.groupBy { YearMonth.from(Instant.ofEpochMilli(it.date).atZone(clock.zone)) }
        }
        emitAll(combine(candidates, dao.index(), minimum) { byMonth, index, threshold ->
            val saved = index.associateBy { YearMonth.parse(it.month) }
            (byMonth.keys + saved.keys).sortedDescending().map { month ->
                monthChoice(month, byMonth[month].orEmpty(), threshold, saved[month])
            }
        })
    }.flowOn(Dispatchers.Default)

    // The transaction reserves the month and freezes the exact AI input before any network I/O.
    // A second tap or another caller that finds the row must not send another request.
    suspend fun obtain(
        month: YearMonth, options: MonthlyOptions, style: String?, clock: Clock = Clock.systemDefaultZone(),
        generate: suspend (String, String) -> String
    ) {
        if (month >= YearMonth.now(clock)) throw MonthUnavailable()
        val startTime = System.nanoTime()
        val token = DebugLog.startTrace()
        val stages = token?.let { StageTimer() }
        var failed = true
        try {
            val created = db.withTransaction {
                if (dao.find(month.toString()) != null) return@withTransaction null
                val start = month.startMillis(clock.zone)
                val end = month.plusMonths(1).startMillis(clock.zone)
                val bills = db.billDao().getBillsSnapshot(start, end)
                val incomes = db.incomeDao().getIncomesSnapshot(start, end)
                val budgets = db.monthlyBudgetDao().getByMonth(month.year, month.monthValue)
                val previous = dao.totals(month.minusMonths(1).startMillis(clock.zone), start)
                stages?.mark("读取账单和预算")
                val report = buildMonthlyReport(month, clock.zone, bills, incomes, budgets, previous,
                    options, style, clock.millis()) ?: throw MonthUnavailable()
                if ((report.pendingInput?.length ?: 0) > MAX_AI_INPUT_CHARS) throw MonthlyInputTooLong()
                stages?.mark("统计整月收支并整理输入")
                dao.insert(report)
                stages?.mark("保存月报快照")
                report
            }
            if (created != null) {
                DebugLog.info(Area.REPORT, "$month 月度报告已保存")
                if (created.pendingInput != null) {
                    retry(month, options.notes, generate)
                    stages?.mark("生成并保存 AI 解读")
                }
            }
            failed = false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            DebugLog.warn(Area.REPORT, "月报处理未完成（${e.javaClass.simpleName}）")
            throw e
        } finally {
            if (stages != null) DebugLog.metric(Metric(Kind.MONTH, elapsedMs(startTime),
                detail = "$month\n$stages", failed = failed), token)
        }
    }

    suspend fun retry(month: YearMonth, allowNotes: Boolean, generate: suspend (String, String) -> String) =
        retryLock.withLock {
            val saved = dao.find(month.toString()) ?: throw MonthUnavailable()
            if (saved.pendingInput == null) return@withLock
            check(!saved.includesNotes || allowNotes) { "原快照包含备注，请先在月度报告设置中允许发送备注。" }
            complete(saved, generate)
        }

    private suspend fun complete(report: MonthlyReport, generate: suspend (String, String) -> String) {
        val text = generate(requireNotNull(report.pendingInput), requireNotNull(report.aiStyle))
        require(text.isNotBlank())
        dao.complete(report.month, text)
        DebugLog.info(Area.REPORT, "${report.month} 月度解读已保存")
    }
}
