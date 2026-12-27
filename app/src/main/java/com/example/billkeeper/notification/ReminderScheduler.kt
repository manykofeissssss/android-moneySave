package com.example.billkeeper.notification

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import com.example.billkeeper.diagnostics.Area
import com.example.billkeeper.diagnostics.DebugLog
import com.example.billkeeper.diagnostics.reminderMetric
import android.content.Intent
import android.os.Build
import androidx.annotation.MainThread
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class ReminderType(
    val action: String,
    val requestCode: Int,
    val notificationId: Int,
    val defaultHour: Int,
    val defaultMinute: Int,
    val title: String,
    val message: String
) {
    MIDDAY(
        action = "com.example.billkeeper.action.MIDDAY_REMINDER",
        requestCode = 1200,
        notificationId = 1200,
        defaultHour = 12,
        defaultMinute = 0,
        title = "记账提醒一",
        message = "花一分钟补上今天的收支吧。"
    ),
    EVENING(
        action = "com.example.billkeeper.action.EVENING_REMINDER",
        requestCode = 2200,
        notificationId = 2200,
        defaultHour = 22,
        defaultMinute = 0,
        title = "记账提醒二",
        message = "回顾一下今天，别忘了补全账目。"
    ),
    DAILY_REPORT(
        action = "com.example.billkeeper.action.DAILY_REPORT",
        requestCode = 800,
        notificationId = 800,
        defaultHour = 8,
        defaultMinute = 0,
        title = "每日简报",
        message = ""
    );

    companion object {
        fun fromAction(action: String?): ReminderType? = entries.firstOrNull { it.action == action }
    }
}

data class ReminderTime(val hour: Int, val minute: Int)

internal fun ReminderTime.atMillis(date: LocalDate, zone: ZoneId): Long =
    date.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

@MainThread
class ReminderScheduler(context: Context) {
    private val appContext = context.applicationContext
    private val alarmManager = appContext.getSystemService(AlarmManager::class.java)
    private val preferences = ReminderPreferences(appContext)

    private val workManager by lazy { WorkManager.getInstance(appContext) }

    fun syncSchedules(refreshBackup: Boolean = false, source: String = "同步提醒") {
        ReminderType.entries.forEach { schedule(it, refreshBackup, source) }
    }

    internal fun onAlarm(type: ReminderType, source: String = "系统闹钟") {
        DebugLog.info(Area.REMINDER, "收到${type.title}触发信号")
        // A cold start may already have handled this alarm in Application.onCreate.
        val scheduledAt = preferences.scheduledAt(type) ?: return
        if (scheduledAt <= System.currentTimeMillis()) schedule(type, source = source)
    }

    fun schedule(type: ReminderType, refreshBackup: Boolean = false, source: String = "设置更新") {
        if (!preferences.isEnabled(type)) {
            cancel(type)
            return
        }
        val pending = preferences.scheduledAt(type)
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val time = preferences.getTime(type)
        val plan = reminderPlan(time, pending, now, zone)
        registerAlarm(type, plan.nextAtMillis)
        if (pending == plan.nextAtMillis && !refreshBackup) return
        val next = java.time.Instant.ofEpochMilli(plan.nextAtMillis).atZone(zone).toLocalDateTime()
        DebugLog.info(Area.REMINDER, "${type.title}下次计划时间 $next")

        // Receivers, startup and the worker perform this check serially on the main thread.
        val keepPending = when {
            !plan.deliverNow -> false
            type == ReminderType.DAILY_REPORT -> {
                val date = dueReportDate(plan, preferences.lastCompletedReport, now, zone)
                if (date != null) enqueueReport(date, source)
                date != null
            }
            else -> {
                val submitted = ReminderNotifications.postReminder(appContext, type)
                if (DebugLog.mode.value.recording) {
                    val finished = System.currentTimeMillis()
                    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
                    DebugLog.metric(reminderMetric(type.title, time.atMillis(today, zone), now, finished,
                        source, canScheduleExactAlarms(), submitted, zone))
                }
                !submitted
            }
        }
        if (!keepPending) preferences.setScheduledAt(type, plan.nextAtMillis)

        // Keep today's fallback while a report is being built or notifications are blocked.
        val retryAt = if (keepPending && pending != null) backupTimeMillis(pending, zone) else null
        val backupAt = retryAt?.takeIf { it > System.currentTimeMillis() }
            ?: backupTimeMillis(plan.nextAtMillis)
        scheduleBackup(type, backupAt)
    }

    private fun enqueueReport(date: LocalDate, source: String) {
        DebugLog.info(Area.REPORT, "提交 $date 简报任务")
        val request = OneTimeWorkRequestBuilder<DailyReportWorker>()
            .setInputData(workDataOf(REPORT_DATE to date.toString(), REPORT_SOURCE to source))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            request.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
        }
        workManager.enqueueUniqueWork("daily-report-$date", ExistingWorkPolicy.KEEP, request.build())
    }

    private fun registerAlarm(type: ReminderType, triggerAtMillis: Long) {
        val operation = checkNotNull(pendingIntent(type, PendingIntent.FLAG_UPDATE_CURRENT))
        if (canScheduleExactAlarms()) {
            try {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, operation)
                return
            } catch (_: SecurityException) {
                DebugLog.warn(Area.REMINDER, "精确闹钟权限不足，改用普通闹钟")
                // Some devices deny exact scheduling even after the permission check.
            }
        }
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, operation)
    }

    private fun scheduleBackup(type: ReminderType, backupAtMillis: Long) {
        // Revoking exact-alarm access removes exact alarms without a revocation broadcast.
        val delay = (backupAtMillis - System.currentTimeMillis()).coerceAtLeast(0L)
        val request = OneTimeWorkRequestBuilder<ReminderBackupWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(workDataOf(REMINDER_ACTION to type.action))
            .build()
        workManager.enqueueUniqueWork(type.action, ExistingWorkPolicy.REPLACE, request)
    }

    fun canScheduleExactAlarms(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

    fun cancel(type: ReminderType) {
        if (preferences.scheduledAt(type) != null) {
            preferences.setScheduledAt(type, null)
            workManager.cancelUniqueWork(type.action)
        }
        pendingIntent(type, PendingIntent.FLAG_NO_CREATE)?.let { alarmManager.cancel(it) }
    }

    private fun pendingIntent(type: ReminderType, flags: Int): PendingIntent? {
        val intent = Intent(appContext, ReminderReceiver::class.java).setAction(type.action)
        return PendingIntent.getBroadcast(
            appContext,
            type.requestCode,
            intent,
            flags or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

private const val REMINDER_ACTION = "reminder_action"

class ReminderBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val type = ReminderType.fromAction(inputData.getString(REMINDER_ACTION)) ?: return Result.failure()
        withContext(Dispatchers.Main.immediate) {
            ReminderScheduler(applicationContext).onAlarm(type, "备用任务")
        }
        return Result.success()
    }
}

internal data class ReminderPlan(val nextAtMillis: Long, val deliverNow: Boolean)

internal fun backupTimeMillis(triggerAtMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): Long {
    val date = Instant.ofEpochMilli(triggerAtMillis).atZone(zoneId).toLocalDate()
    val midnight = date.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
    val latest = midnight - TimeUnit.MINUTES.toMillis(1)
    return minOf(triggerAtMillis + TimeUnit.MINUTES.toMillis(10), latest).coerceAtLeast(triggerAtMillis)
}

internal fun reminderPlan(
    time: ReminderTime,
    pendingAtMillis: Long?,
    nowMillis: Long = System.currentTimeMillis(),
    zoneId: ZoneId = ZoneId.systemDefault()
): ReminderPlan {
    fun localDate(millis: Long) = Instant.ofEpochMilli(millis).atZone(zoneId).toLocalDate()
    fun atTime(date: LocalDate) = time.atMillis(date, zoneId)

    val today = localDate(nowMillis)
    val todayAt = atTime(today)
    val tomorrowAt = atTime(today.plusDays(1))
    // A clock rollback must not re-arm a reminder already advanced to tomorrow.
    val nextAt = if (nowMillis >= todayAt || pendingAtMillis == tomorrowAt) tomorrowAt else todayAt
    // After several days offline, only today's occurrence can be delivered.
    val deliverNow = nowMillis >= todayAt && pendingAtMillis != null &&
        pendingAtMillis <= todayAt && pendingAtMillis == atTime(localDate(pendingAtMillis))
    return ReminderPlan(nextAt, deliverNow)
}

internal fun nextReminderTimeMillis(
    hour: Int,
    minute: Int,
    nowMillis: Long = System.currentTimeMillis(),
    zoneId: ZoneId = ZoneId.systemDefault()
): Long = reminderPlan(ReminderTime(hour, minute), null, nowMillis, zoneId).nextAtMillis
