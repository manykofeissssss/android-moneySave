package com.example.billkeeper.ui.screen

import android.text.format.Formatter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.billkeeper.BuildConfig
import com.example.billkeeper.data.repository.AppUpdate
import com.example.billkeeper.data.repository.DownloadResult
import com.example.billkeeper.data.repository.UpdateCheck
import com.example.billkeeper.ui.theme.LedgerPanel
import com.example.billkeeper.viewmodel.AppUpdateViewModel
import com.example.billkeeper.viewmodel.UpdateFrequency

@Composable
internal fun AppUpdateSettingsScreen(
    vm: AppUpdateViewModel,
    onFeedback: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                "更新提示频率",
                modifier = Modifier.weight(1f).semantics { heading() },
                style = MaterialTheme.typography.titleMedium
            )
            val versionTap = rememberDeveloperTap()
            Text(
                "当前版本 v${BuildConfig.VERSION_NAME}",
                modifier = Modifier.clickable(onClick = versionTap).padding(vertical = 10.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        LedgerPanel(Modifier.selectableGroup()) {
            UpdateFrequency.entries.forEachIndexed { index, option ->
                if (index > 0) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 18.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                }
                val selected = option == vm.frequency
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .selectable(selected = selected, role = Role.RadioButton, onClick = { vm.selectFrequency(option) })
                        .padding(horizontal = 18.dp, vertical = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            option.label,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            when (option) {
                                UpdateFrequency.OFF -> "打开应用时不再自动检查更新，也不会弹出提示。"
                                UpdateFrequency.WEEKLY_PER_VERSION -> "同一版本 7 天内最多提示一次。发现更高版本可以提前提示，并重新计算 7 天。"
                                UpdateFrequency.STRICT_WEEKLY -> "两次提示至少间隔 7 天，期间发布新版本也不会提前提醒。"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    RadioButton(selected = selected, onClick = null)
                }
            }
        }
        Button(
            onClick = vm::checkManually,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            enabled = !vm.checkingManually && !vm.submitting
        ) {
            Text(if (vm.checkingManually) "正在检查…" else "检查更新")
        }
    }

    when (val result = vm.manualResult) {
        null -> Unit
        is AppUpdate -> AvailableUpdateDialog(result, vm)
        UpdateCheck.Current -> AlertDialog(
            containerColor = MaterialTheme.colorScheme.surface,
            onDismissRequest = vm::dismiss,
            title = { Text("暂无新版本") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("当前版本 v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary)
                    Text("你正在使用最新版本。有什么希望我们改进的地方吗？")
                }
            },
            confirmButton = {
                Button(onClick = {
                    vm.dismiss()
                    onFeedback()
                }) { Text("提出改进建议") }
            },
            dismissButton = { TextButton(onClick = vm::dismiss) { Text("关闭") } }
        )
        UpdateCheck.Failed -> AlertDialog(
            containerColor = MaterialTheme.colorScheme.surface,
            onDismissRequest = vm::dismiss,
            title = { Text("检查更新失败") },
            text = { Text("暂时无法获取最新版本信息，请检查网络连接或稍后重试。") },
            confirmButton = { Button(onClick = vm::checkManually) { Text("重新检查") } },
            dismissButton = { TextButton(onClick = vm::dismiss) { Text("取消") } }
        )
    }
}

internal val UpdateFrequency.label: String
    get() = when (this) {
        UpdateFrequency.OFF -> "不接收更新提示"
        UpdateFrequency.WEEKLY_PER_VERSION -> "同一版本每周一次"
        UpdateFrequency.STRICT_WEEKLY -> "严格每周一次"
    }

@Composable
internal fun AppUpdatePrompt(
    canShowDialog: Boolean,
    vm: AppUpdateViewModel
) {
    LifecycleEventEffect(Lifecycle.Event.ON_START) { vm.checkOnStart() }
    val update = vm.update ?: return
    if (!canShowDialog) return
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.onPromptShown(update) }
    AvailableUpdateDialog(update, vm)
}

@Composable
internal fun UpdateDownloadNotice(vm: AppUpdateViewModel, snackbarHostState: SnackbarHostState) {
    val result = vm.downloadResult
    LaunchedEffect(result) {
        val message = when (result) {
            DownloadResult.STARTED -> "已交给系统下载，完成后请从下载列表打开安装包"
            DownloadResult.IN_PROGRESS -> "安装包正在下载，请在系统下载列表查看进度"
            DownloadResult.ALREADY_DOWNLOADED -> "安装包已下载，请在下载列表中打开"
            DownloadResult.FAILED, null -> return@LaunchedEffect
        }
        snackbarHostState.showSnackbar(message)
        vm.clearResult()
    }

}

@Composable
private fun AvailableUpdateDialog(update: AppUpdate, vm: AppUpdateViewModel) {
    val size = Formatter.formatShortFileSize(LocalContext.current, update.sizeBytes)
    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = vm::dismiss,
        title = { Text("发现新版本 ${update.tag}") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "当前版本 ${BuildConfig.VERSION_NAME}  ·  安装包 $size",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                if (update.notes.isNotBlank()) {
                    Text(update.notes, style = MaterialTheme.typography.bodyMedium)
                }
                Text(
                    "从 GitHub 下载安装包，完成后请在系统下载列表中打开并确认安装。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (vm.downloadResult == DownloadResult.FAILED) {
                    Text("无法启动下载，请检查系统下载管理器后重试。", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(onClick = vm::download, enabled = !vm.submitting) {
                Text(if (vm.submitting) "准备下载…" else "下载新版")
            }
        },
        dismissButton = {
            TextButton(onClick = vm::dismiss, enabled = !vm.submitting) { Text("稍后再说") }
        }
    )
}
