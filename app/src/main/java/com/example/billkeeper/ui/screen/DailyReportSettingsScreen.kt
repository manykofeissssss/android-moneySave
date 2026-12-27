package com.example.billkeeper.ui.screen

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.billkeeper.domain.report.ReportOptions
import com.example.billkeeper.notification.ReminderPreferences
import com.example.billkeeper.notification.ReminderScheduler
import com.example.billkeeper.notification.ReminderType
import com.example.billkeeper.notification.canPostNotifications
import com.example.billkeeper.notification.hasNotificationPermission
import com.example.billkeeper.ui.shared.LedgerTimePickerDialog
import com.example.billkeeper.ui.theme.LedgerPanel

@Composable
internal fun DailyReportSettingsScreen(onOpenHistory: () -> Unit, onOpenMonthly: () -> Unit) {
    val context = LocalContext.current
    val type = ReminderType.DAILY_REPORT
    val preferences = remember { ReminderPreferences(context) }
    val scheduler = remember { ReminderScheduler(context) }
    var enabled by remember { mutableStateOf(preferences.reportEnabled) }
    var time by remember { mutableStateOf(preferences.getTime(type)) }
    var options by remember { mutableStateOf(preferences.reportOptions) }
    var editingTime by rememberSaveable { mutableStateOf(false) }
    var canNotify by remember { mutableStateOf(canPostNotifications(context)) }
    var canScheduleExact by remember { mutableStateOf(scheduler.canScheduleExactAlarms()) }
    val hasContent = options.anyEnabled

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        canNotify = canPostNotifications(context)
        if (canNotify && enabled) scheduler.schedule(type)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        canNotify = canPostNotifications(context)
        canScheduleExact = scheduler.canScheduleExactAlarms()
        if (enabled) scheduler.schedule(type)
    }

    fun openSettings(intent: Intent) {
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            val packageUri = Uri.parse("package:${context.packageName}")
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri))
        }
    }

    fun requestNotificationsIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission(context)) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun selectContent(updated: ReportOptions) {
        preferences.reportOptions = updated
        options = updated
        scheduler.schedule(type)
        if (enabled && !hasContent && updated.anyEnabled) requestNotificationsIfNeeded()
    }

    if (editingTime) {
        LedgerTimePickerDialog(
            hour = time.hour,
            minute = time.minute,
            onDismiss = { editingTime = false },
            onConfirm = { hour, minute ->
                preferences.setTime(type, hour, minute)
                time = preferences.getTime(type)
                scheduler.schedule(type)
                editingTime = false
            }
        )
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        LedgerPanel {
            ReminderToggleRow(
                title = "推送设置",
                time = time,
                checked = enabled,
                onTimeClick = { editingTime = true },
                onCheckedChange = { checked ->
                    enabled = checked
                    preferences.reportEnabled = checked
                    scheduler.schedule(type)
                    if (checked && hasContent) requestNotificationsIfNeeded()
                }
            )
            if (enabled && hasContent && !canNotify) {
                PermissionRow(Icons.Outlined.NotificationsOff, "通知权限未开启", "去设置") {
                    openSettings(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    )
                }
            }
            if (enabled && hasContent && !canScheduleExact && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PermissionRow(Icons.Outlined.Schedule, "尚未允许准点提醒", "去允许") {
                    val packageUri = Uri.parse("package:${context.packageName}")
                    openSettings(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, packageUri))
                }
            }
        }

        LedgerPanel {
            Text(
                "简报内容",
                modifier = Modifier.padding(start = 18.dp, top = 16.dp).semantics { heading() },
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelLarge
            )
            ReportOptionRow("昨日总支出", "同时开启总收入时显示当日结余", options.showTotal) {
                selectContent(options.copy(showTotal = it))
            }
            ReportOptionRow("昨日总收入", "汇总收入，AI 简报也会使用收入来源", options.showIncome) {
                selectContent(options.copy(showIncome = it))
            }
            ReportOptionRow(
                "支出明细",
                "本地简报列出最大三笔支出",
                options.showTop
            ) {
                selectContent(options.copy(showTop = it, allExpensesForAi = false))
            }
            if (options.showTop) {
                ReportOptionRow(
                    "向 AI 发送全部支出明细",
                    "关闭时只发最大三笔。开启后逐笔发送当日支出，备注由下方开关控制。",
                    options.allExpensesForAi
                ) {
                    selectContent(options.copy(allExpensesForAi = it))
                }
            }
            ReportOptionRow(
                "分类预算超支",
                "只提醒昨天有支出、且截至昨天累计超过月预算的分类",
                options.showBudget
            ) {
                selectContent(options.copy(showBudget = it))
            }
            HorizontalDivider(Modifier.padding(horizontal = 18.dp), color = MaterialTheme.colorScheme.outlineVariant)
            Text(
                if (hasContent) "只显示有内容的项目，全部为空时不推送。" else "暂不推送，请至少选择一项内容。",
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }

        AiSummarySettings(options)

        LedgerPanel {
            FeatureRow(
                title = "往日报告",
                description = "查看已保存的简报，补记或改账不影响原文",
                icon = Icons.Outlined.History,
                onClick = onOpenHistory
            )
            HorizontalDivider(Modifier.padding(horizontal = 18.dp))
            FeatureRow(
                title = "月度报告",
                description = "获取已结束月份的报告，回看每月收支",
                icon = Icons.Outlined.CalendarMonth,
                onClick = onOpenMonthly
            )
        }
    }
}

@Composable
private fun ReportOptionRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.clearAndSetSemantics { }
        )
    }
}
