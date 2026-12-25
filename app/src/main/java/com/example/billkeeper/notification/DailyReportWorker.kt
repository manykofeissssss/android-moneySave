package com.example.billkeeper.notification

import android.content.Context
import android.database.sqlite.SQLiteException
import com.example.billkeeper.data.repository.AiPreferences
import com.example.billkeeper.data.repository.AiSummaryClient
import com.example.billkeeper.domain.report.AI_PROMPT_VERSION
import com.example.billkeeper.domain.report.reportOptionsMask
import kotlinx.coroutines.CancellationException
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.billkeeper.BillKeeperApplication
import com.example.billkeeper.data.local.entity.DailyReport
import com.example.billkeeper.data.model.formatCurrency
import com.example.billkeeper.domain.report.ReportOptions
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal const val REPORT_DATE = "com.example.billkeeper.extra.REPORT_DATE"

internal fun dueReportDate(
    plan: ReminderPlan,
    lastCompleted: String?,
    now: Long,
    zone: ZoneId
): LocalDate? {
    if (!plan.deliverNow) return null
    val yesterday = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().minusDays(1)
    // ISO dates sort chronologically. Moving the clock back must not resend older reports.
    return yesterday.takeIf { lastCompleted == null || it.toString() > lastCompleted }
}

internal fun reportNotificationText(report: DailyReport, options: ReportOptions): String =
    buildList {
        if (options.showTotal && report.totalCents != null) {
            add("昨日总支出 ${formatCurrency(report.totalCents)}")
        }
        if (options.showTop && report.topExpenses.isNotBlank()) {
            add("支出排行\n${report.topExpenses}")
        }
        if (options.showBudget && report.budgetAlerts.isNotBlank()) {
            add("分类预算超支\n${report.budgetAlerts}")
        }
    }.joinToString("\n")

class DailyReportWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    private val type = ReminderType.DAILY_REPORT
    private val preferences = ReminderPreferences(context)

    private fun dueDate(zone: ZoneId): LocalDate? {
        if (!preferences.isEnabled(type)) return null
        val now = System.currentTimeMillis()
        val plan = reminderPlan(preferences.getTime(type), preferences.scheduledAt(type), now, zone)
        return dueReportDate(plan, preferences.lastCompletedReport, now, zone)
    }

    override suspend fun doWork(): Result {
        val expectedDate = inputData.getString(REPORT_DATE) ?: return Result.failure()
        val zone = ZoneId.systemDefault()
        val date = dueDate(zone)?.takeIf { it.toString() == expectedDate } ?: return Result.success()
        val repository = (applicationContext as BillKeeperApplication).repository
        val aiPreferences = AiPreferences(applicationContext)
        val aiConfig = aiPreferences.config()
        val options = preferences.reportOptions
        val report = try {
            repository.getOrCreateDailyReport(date, options, zone,
                aiIncludeNotes = if (aiConfig.enabled) aiConfig.includeNotes else null)
        } catch (_: SQLiteException) {
            return if (runAttemptCount < 3) Result.retry() else Result.failure()
        }

        // Network work runs outside the DB transaction. Any failure keeps local delivery available.
        val aiText = if (aiConfig.enabled && report != null) try {
            val snapshot = repository.aiReport(expectedDate)
            if (snapshot != null && snapshot.optionsMask == reportOptionsMask(options) &&
                snapshot.includesNotes == aiConfig.includeNotes) {
                snapshot.content ?: if (repository.claimAiAttempt(expectedDate)) AiSummaryClient(aiPreferences).generate(aiConfig, snapshot.input).also { text ->
                    if (aiPreferences.config() == aiConfig && preferences.reportOptions == options && dueDate(zone) == date) {
                        repository.completeAiReport(expectedDate, text, aiConfig.model, AI_PROMPT_VERSION)
                    }
                } else null
            } else null
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { null }
        else null

        return withContext(Dispatchers.Main.immediate) {
            // The user can change the time, disable a section or cross midnight during the query.
            if (dueDate(ZoneId.systemDefault()) != date) return@withContext Result.success()
            val text = aiText?.takeIf { aiPreferences.config() == aiConfig && preferences.reportOptions == options }
                ?: report?.let { reportNotificationText(it, preferences.reportOptions) }.orEmpty()
            if (text.isNotEmpty() && !ReminderNotifications.postReport(applicationContext, date, text)) {
                // Keep the pending occurrence for the backup and permission-restored broadcast.
                return@withContext Result.success()
            }
            preferences.lastCompletedReport = expectedDate
            ReminderScheduler(applicationContext).schedule(type)
            Result.success()
        }
    }
}
