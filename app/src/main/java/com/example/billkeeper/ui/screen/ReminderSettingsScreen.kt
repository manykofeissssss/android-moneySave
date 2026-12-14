package com.example.billkeeper.ui.screen

import android.Manifest
import android.content.ActivityNotFoundException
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
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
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

private enum class GuideView { PROMPT, DOCUMENT }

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

    var guide by rememberSaveable {
        mutableStateOf(if (preferences.guidePromptShown) null else GuideView.PROMPT)
    }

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

    fun openSettings(intent: Intent) {
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            val packageUri = Uri.parse("package:${context.packageName}")
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri))
        }
    }

    fun openNotificationSettings() {
        openSettings(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        )
    }

    fun openAlarmSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val packageUri = Uri.parse("package:${context.packageName}")
            openSettings(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, packageUri))
        }
    }

    when (guide) {
        GuideView.PROMPT -> {
            LaunchedEffect(Unit) { preferences.guidePromptShown = true }
            AlertDialog(
                onDismissRequest = { guide = null },
                containerColor = MaterialTheme.colorScheme.surface,
                title = { Text("怎样准时收到提醒？") },
                text = {
                    Text(
                        "有些手机需要额外设置，才能在清后台后收到提醒、在桌面看到横幅。" +
                            "现在查看指南，或稍后从本页底部打开「提醒设置指南」。"
                    )
                },
                confirmButton = {
                    TextButton(onClick = { guide = GuideView.DOCUMENT }) { Text("查看指南") }
                },
                dismissButton = {
                    TextButton(onClick = { guide = null }) { Text("暂时跳过") }
                }
            )
        }
        GuideView.DOCUMENT -> ReminderGuideSheet(
            onOpenNotifications = ::openNotificationSettings,
            onOpenAlarms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) ::openAlarmSettings else null,
            onOpenChannel = {
                openSettings(
                    Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        .putExtra(Settings.EXTRA_CHANNEL_ID, ReminderNotifications.CHANNEL_ID)
                )
            },
            onDismiss = { guide = null }
        )
        null -> Unit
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
                        onClick = ::openAlarmSettings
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

        LedgerPanel {
            FeatureRow(
                title = "提醒设置指南",
                description = "设置准点提醒和桌面横幅，排查清后台后漏发",
                icon = Icons.Outlined.Info,
                onClick = { guide = GuideView.DOCUMENT }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderGuideSheet(
    onOpenNotifications: () -> Unit,
    onOpenAlarms: (() -> Unit)?,
    onOpenChannel: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "提醒设置指南",
                modifier = Modifier.weight(1f).semantics { heading() },
                style = MaterialTheme.typography.titleLarge
            )
            TextButton(onClick = onDismiss) { Text("完成") }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            GuideStep(
                title = "1  设置时间并允许通知",
                body = "点「提醒一」或「提醒二」下方的时间，选好时间后打开右侧开关。" +
                    "系统询问时选择「允许」。也可以在通知设置中为小小账本开启「每日记账提醒」。",
                action = "通知设置",
                onClick = onOpenNotifications
            )
            GuideStep(
                title = "2  设置准点提醒",
                body = "在 Android 12 及以上版本中，打开系统的「闹钟和提醒」，为小小账本开启对应权限，" +
                    "减少提醒延迟。Android 11 及以下版本可跳过这一步。",
                action = "闹钟设置",
                onClick = onOpenAlarms
            )
            GuideStep(
                title = "3  在桌面显示横幅",
                body = "在「每日记账提醒」中开启「悬浮通知」或「在屏幕上弹出」。" +
                    "如果提醒只出现在通知栏，请检查应用的悬浮通知总开关和系统勿扰模式。",
                action = "提醒设置",
                onClick = onOpenChannel
            )
            GuideStep(
                title = "4  排查清后台后漏发",
                body = "如果划掉应用后收不到提醒，可在系统设置中搜索「自启动」。有此选项时，" +
                    "允许小小账本后台自启动，并检查省电策略是否限制了后台运行。" +
                    "如果应用被强行停止，请重新打开小小账本，恢复定时提醒。"
            )
            GuideStep(
                title = "5  验证提醒",
                body = "点「发送测试通知」检查通知能否显示。要验证定时提醒，可将一条提醒设为两分钟后，" +
                    "打开开关，从最近任务中划掉小小账本，在解锁的桌面等待。测试后记得恢复原来的时间和开关。"
            )
        }
    }
}

@Composable
private fun GuideStep(
    title: String,
    body: String,
    action: String = "",
    onClick: (() -> Unit)? = null
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                title,
                modifier = Modifier.weight(1f).semantics { heading() },
                style = MaterialTheme.typography.titleMedium
            )
            if (onClick != null) {
                TextButton(onClick = onClick) { Text(action) }
            }
        }
        Text(
            body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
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
