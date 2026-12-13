package com.example.billkeeper.ui.screen

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.billkeeper.notification.ReminderPreferences
import com.example.billkeeper.notification.ReminderNotifications
import com.example.billkeeper.notification.ReminderScheduler
import com.example.billkeeper.notification.ReminderTime
import com.example.billkeeper.notification.ReminderType
import com.example.billkeeper.notification.canPostNotifications
import com.example.billkeeper.notification.hasNotificationPermission
import com.example.billkeeper.ui.shared.LedgerTimePickerDialog
import com.example.billkeeper.ui.theme.LedgerPanel
import java.util.Locale

@Composable
fun ReminderSettingsScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val preferences = remember { ReminderPreferences(context) }
    val scheduler = remember { ReminderScheduler(context) }
    var middayEnabled by remember { mutableStateOf(preferences.middayEnabled) }
    var eveningEnabled by remember { mutableStateOf(preferences.eveningEnabled) }
    var middayTime by remember { mutableStateOf(preferences.getTime(ReminderType.MIDDAY)) }
    var eveningTime by remember { mutableStateOf(preferences.getTime(ReminderType.EVENING)) }
    var permissionGranted by remember { mutableStateOf(canPostNotifications(context)) }
    var exactAlarmGranted by remember { mutableStateOf(scheduler.canScheduleExactAlarms()) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionGranted = canPostNotifications(context)
        if (granted) {
            scheduler.syncSchedules()
            statusMessage = "通知权限已开启，可点击测试通知验证"
        } else {
            statusMessage = "未获得通知权限，提醒无法显示"
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permissionGranted = canPostNotifications(context)
                exactAlarmGranted = scheduler.canScheduleExactAlarms()
                scheduler.syncSchedules()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun requestPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !hasNotificationPermission(context)
        ) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun openNotificationSettings() {
        val settingsIntent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        context.startActivity(settingsIntent)
    }

    var editingTime by remember { mutableStateOf<ReminderType?>(null) }
    editingTime?.let { type ->
        val current = when (type) {
            ReminderType.MIDDAY -> middayTime
            ReminderType.EVENING -> eveningTime
        }
        LedgerTimePickerDialog(
            hour = current.hour,
            minute = current.minute,
            onDismiss = { editingTime = null },
            onConfirm = { hour, minute ->
                val updated = ReminderTime(hour, minute)
                preferences.setTime(type, hour, minute)
                when (type) {
                    ReminderType.MIDDAY -> middayTime = updated
                    ReminderType.EVENING -> eveningTime = updated
                }
                if (preferences.isEnabled(type)) scheduler.schedule(type)
                statusMessage = "${type.displayName}已改为 ${formatReminderTime(updated)}"
                editingTime = null
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        LedgerPanel {
            ReminderToggleRow(
                title = ReminderType.MIDDAY.displayName,
                time = middayTime,
                checked = middayEnabled,
                onTimeClick = { editingTime = ReminderType.MIDDAY },
                onCheckedChange = { enabled ->
                    middayEnabled = enabled
                    preferences.middayEnabled = enabled
                    if (enabled) {
                        scheduler.schedule(ReminderType.MIDDAY)
                        requestPermissionIfNeeded()
                    } else {
                        scheduler.cancel(ReminderType.MIDDAY)
                    }
                }
            )
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 18.dp),
                color = MaterialTheme.colorScheme.outlineVariant
            )
            ReminderToggleRow(
                title = ReminderType.EVENING.displayName,
                time = eveningTime,
                checked = eveningEnabled,
                onTimeClick = { editingTime = ReminderType.EVENING },
                onCheckedChange = { enabled ->
                    eveningEnabled = enabled
                    preferences.eveningEnabled = enabled
                    if (enabled) {
                        scheduler.schedule(ReminderType.EVENING)
                        requestPermissionIfNeeded()
                    } else {
                        scheduler.cancel(ReminderType.EVENING)
                    }
                }
            )
        }

        val showNotificationWarning = !permissionGranted && (middayEnabled || eveningEnabled)
        val showAlarmWarning = !exactAlarmGranted && (middayEnabled || eveningEnabled) &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        if (showNotificationWarning || showAlarmWarning) {
            LedgerPanel {
                if (showNotificationWarning) {
                    PermissionRow(
                        icon = Icons.Outlined.NotificationsOff,
                        label = "通知权限未开启",
                        action = "去设置",
                        onClick = ::openNotificationSettings
                    )
                }
                if (showAlarmWarning) {
                    PermissionRow(
                        icon = Icons.Outlined.Schedule,
                        label = "尚未允许准点提醒",
                        action = "去允许",
                        onClick = {
                            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                data = Uri.parse("package:${context.packageName}")
                            }
                            context.startActivity(intent)
                        }
                    )
                }
            }
        }

        Button(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            shape = RoundedCornerShape(14.dp),
            onClick = {
                when {
                    !hasNotificationPermission(context) -> {
                        requestPermissionIfNeeded()
                        statusMessage = "请先允许通知权限"
                    }
                    ReminderNotifications.postTestNotification(context) -> {
                        permissionGranted = true
                        statusMessage = "测试通知已发送"
                    }
                    else -> {
                        statusMessage = "通知或提醒渠道已关闭，请在系统设置中开启"
                        openNotificationSettings()
                    }
                }
            }
        ) {
            Icon(
                Icons.Outlined.NotificationsActive,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Text(
                "发送测试通知",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(start = 8.dp)
            )
        }

        statusMessage?.let { message ->
            LedgerPanel {
                Text(
                    message,
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    label: String,
    action: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = onClick) { Text(action) }
    }
}

@Composable
private fun ReminderToggleRow(
    title: String,
    time: ReminderTime,
    checked: Boolean,
    onTimeClick: () -> Unit,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(end = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .clickable(role = Role.Button, onClickLabel = "修改提醒时间", onClick = onTimeClick)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                "$title · 每天",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    formatReminderTime(time),
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Medium,
                    color = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                )
                Icon(
                    Icons.Outlined.Edit,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.semantics { contentDescription = title }
        )
    }
}

private val ReminderType.displayName: String
    get() = when (this) {
        ReminderType.MIDDAY -> "提醒一"
        ReminderType.EVENING -> "提醒二"
    }

private fun formatReminderTime(time: ReminderTime): String =
    String.format(Locale.getDefault(), "%02d:%02d", time.hour, time.minute)
