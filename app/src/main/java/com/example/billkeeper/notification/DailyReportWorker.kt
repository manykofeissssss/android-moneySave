package com.example.billkeeper.notification

import android.content.Context
import com.example.billkeeper.diagnostics.Area
import com.example.billkeeper.diagnostics.DebugLog
import com.example.billkeeper.diagnostics.Kind
import com.example.billkeeper.diagnostics.Metric
import com.example.billkeeper.diagnostics.StageTimer
import com.example.billkeeper.diagnostics.elapsedMs
import com.example.billkeeper.diagnostics.reminderMetric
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
internal const val REPORT_SOURCE = "com.example.billkeeper.extra.REPORT_SOURCE"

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
        if (options.showIncome && report.incomeCents != null) {
            add("昨日总收入 ${formatCurrency(report.incomeCents)}")
        }
        if (options.showIncome && options.showTotal && report.incomeCents != null && report.totalCents != null) {
            add("昨日结余 ${formatCurrency(report.incomeCents - report.totalCents)}")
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
        val started = System.currentTimeMillis()
        val startNs = System.nanoTime()
        val token = DebugLog.startTrace()
        val stages = token?.let { StageTimer() }
        val expectedDate = inputData.getString(REPORT_DATE) ?: run {
            DebugLog.error(Area.REPORT, "缺少简报日期")
            return Result.failure()
        }
        val zone = ZoneId.systemDefault()
        val date = dueDate(zone)?.takeIf { it.toString() == expectedDate } ?: run {
            DebugLog.info(Area.REPORT, "跳过任务，未到时间、已完成或设置已变更")
            return Result.success()
        }
        DebugLog.info(Area.REPORT, "开始生成 $date 简报，第 ${runAttemptCount + 1} 次执行")
        val scheduled = preferences.getTime(type).atMillis(date.plusDays(1), zone)
        val source = inputData.getString(REPORT_SOURCE) ?: "后台任务"
        fun finish(status: String, failed: Boolean, submittedAt: Long? = null) {
            if (stages == null) return
            val delay = (started - scheduled).coerceAtLeast(0)
            val finalDelay = submittedAt?.let { "\n提交延迟  ${(it - scheduled).coerceAtLeast(0)} 毫秒" }.orEmpty()
            DebugLog.metric(Metric(Kind.REPORT, elapsedMs(startNs),
                detail = "$date · $source · $status\n启动延迟  $delay 毫秒\n$stages$finalDelay", failed = failed), token)
        }
        val repository = (applicationContext as BillKeeperApplication).repository
        val aiPreferences = AiPreferences(applicationContext)
        val aiConfig = aiPreferences.config()
        val options = preferences.reportOptions
        stages?.mark("准备任务")
        val report = try {
            repository.getOrCreateDailyReport(date, options, zone,
                aiIncludeNotes = if (aiConfig.enabled) aiConfig.includeNotes else null,
                onStage = stages?.let { it::mark })
        } catch (_: SQLiteException) {
            finish("读取失败", true)
            DebugLog.error(Area.DATABASE, if (runAttemptCount < 3) "读取简报失败，等待重试" else "读取简报失败，重试已用尽")
            return if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
        stages?.mark("读取或完成本地归档")
        if (report == null) DebugLog.info(Area.REPORT, "没有可播报的收支数据")

        // Network work runs outside the DB transaction. Any failure keeps local delivery available.
        val aiText = if (aiConfig.enabled && report != null) try {
            val snapshot = repository.aiReport(expectedDate)
            if (snapshot != null && snapshot.optionsMask == reportOptionsMask(options) &&
                snapshot.includesNotes == aiConfig.includeNotes && aiPreferences.config() == aiConfig &&
                preferences.reportOptions == options && dueDate(zone) == date) {
                if (snapshot.content != null) {
                    DebugLog.info(Area.REPORT, "复用已生成的 AI 简报")
                    snapshot.content
                } else if (repository.claimAiAttempt(expectedDate)) {
                    stages?.mark("准备请求")
                    AiSummaryClient(aiPreferences).generate(aiConfig, snapshot.input, "定时简报").also { text ->
                        stages?.mark("AI 请求")
                        if (aiPreferences.config() == aiConfig && preferences.reportOptions == options && dueDate(zone) == date) {
                            repository.completeAiReport(expectedDate, text, aiConfig.model, AI_PROMPT_VERSION)
                            stages?.mark("保存 AI 简报")
                        }
                    }
                } else {
                    DebugLog.warn(Area.REPORT, "已有 AI 请求记录，跳过重复请求")
                    null
                }
            } else {
                DebugLog.warn(Area.REPORT, if (snapshot == null) "没有 AI 输入记录" else "设置或时间已变化，跳过 AI 请求")
                null
            }
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            stages?.mark("AI 处理失败")
            DebugLog.warn(Area.REPORT, "AI 简报生成或保存失败（${e.javaClass.simpleName}）")
            null
        }
        else null

        stages?.mark("确认简报内容")
        return withContext(Dispatchers.Main.immediate) {
            // The user can change the time, disable a section or cross midnight during the query.
            if (dueDate(ZoneId.systemDefault()) != date) {
                DebugLog.info(Area.REPORT, "播报时间或设置已变化，停止发送")
                return@withContext Result.success()
            }
            val validAi = aiText?.takeIf { aiPreferences.config() == aiConfig && preferences.reportOptions == options }
            val text = validAi ?: report?.let {
                    if (aiConfig.enabled) DebugLog.warn(Area.REPORT, "改用本地简报")
                    reportNotificationText(it, preferences.reportOptions)
                }.orEmpty()
            stages?.mark("切换主线程及核对设置")
            val posted = text.isNotEmpty() && ReminderNotifications.postReport(applicationContext, date, text)
            if (text.isEmpty()) finish("无可推送内容", false)
            if (text.isNotEmpty() && token != null) {
                val finished = System.currentTimeMillis()
                stages?.mark("提交通知")
                DebugLog.metric(reminderMetric(type.title, scheduled, started, finished, source,
                    ReminderScheduler(applicationContext).canScheduleExactAlarms(), posted, zone), token)
                finish(if (!posted) "提交失败" else if (validAi != null) "AI 简报" else "本地简报",
                    !posted || aiConfig.enabled && validAi == null, finished.takeIf { posted })
            }
            if (text.isNotEmpty() && !posted) {
                // Keep the pending occurrence for the backup and permission-restored broadcast.
                return@withContext Result.success()
            }
            preferences.lastCompletedReport = expectedDate
            ReminderScheduler(applicationContext).schedule(type)
            Result.success()
        }
    }
}
