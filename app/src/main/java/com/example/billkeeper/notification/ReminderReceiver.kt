package com.example.billkeeper.notification

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import com.example.billkeeper.diagnostics.Area
import com.example.billkeeper.diagnostics.DebugLog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.billkeeper.R
import com.example.billkeeper.ui.MainActivity
import java.time.LocalDate
import java.time.format.DateTimeParseException

object ReminderNotifications {
    const val CHANNEL_ID = "daily_ledger_reminders"
    private const val TEST_NOTIFICATION_ID = 3200

    fun createChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "每日记账提醒",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "每日记账提醒和收支简报，允许横幅通知时可在屏幕顶部显示"
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    fun postTestNotification(context: Context): Boolean =
        post(context, TEST_NOTIFICATION_ID, "测试提醒", "通知可以正常显示，定时提醒还需系统按时唤醒。")

    fun postReminder(context: Context, type: ReminderType): Boolean =
        post(context, type.notificationId, type.title, type.message)

    internal fun postReport(context: Context, date: LocalDate, text: String): Boolean {
        val type = ReminderType.DAILY_REPORT
        return post(context, type.notificationId, "${type.title} · ${date.monthValue}月${date.dayOfMonth}日", text, date)
    }

    internal fun reportDateFrom(intent: Intent): String? {
        val uri = intent.data ?: return null
        if (intent.action != Intent.ACTION_VIEW || uri.scheme != "billkeeper" || uri.host != "daily-report") {
            return null
        }
        return try {
            LocalDate.parse(uri.lastPathSegment ?: return null).toString()
        } catch (_: DateTimeParseException) {
            null
        }
    }

    @SuppressLint("MissingPermission")
    private fun post(
        context: Context,
        id: Int,
        title: String,
        message: String,
        reportDate: LocalDate? = null
    ): Boolean {
        val label = if (reportDate != null) "每日简报" else "记账提醒"
        if (!canPostNotifications(context)) {
            DebugLog.warn(Area.REMINDER, "$label 未发送，请检查通知权限和通知渠道")
            return false
        }

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (reportDate != null) {
                action = Intent.ACTION_VIEW
                data = Uri.parse("billkeeper://daily-report/$reportDate")
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            id,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(message.replace('\n', ' '))
            .apply {
                if (reportDate != null) {
                    setStyle(NotificationCompat.BigTextStyle().bigText(message))
                    setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                    setOnlyAlertOnce(true)
                }
            }
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .build()
        return try {
            NotificationManagerCompat.from(context).notify(reportDate?.toString(), id, notification)
            DebugLog.info(Area.REMINDER, "$label 通知已提交给系统")
            true
        } catch (_: SecurityException) {
            DebugLog.error(Area.REMINDER, "系统拒绝发送$label")
            // Notification permission can change between checking it and posting.
            false
        }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val type = ReminderType.fromAction(intent.action) ?: return
        ReminderScheduler(context).onAlarm(type)
    }
}

class ReminderRestoreReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        ReminderScheduler(context).syncSchedules(refreshBackup = intent.action == Intent.ACTION_TIME_CHANGED, source = "系统广播恢复")
    }
}

internal fun hasNotificationPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED

internal fun canPostNotifications(context: Context): Boolean {
    if (!hasNotificationPermission(context) ||
        !NotificationManagerCompat.from(context).areNotificationsEnabled()
    ) return false

    val channel = context.getSystemService(NotificationManager::class.java)
        .getNotificationChannel(ReminderNotifications.CHANNEL_ID)
    if (channel != null && channel.importance == NotificationManager.IMPORTANCE_NONE) return false
    return true
}
