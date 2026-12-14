package com.example.billkeeper.ui.screen

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.billkeeper.BuildConfig
import com.example.billkeeper.data.repository.DownloadResult
import com.example.billkeeper.viewmodel.AppUpdateViewModel

@Composable
internal fun AppUpdatePrompt(
    canShowDialog: Boolean,
    snackbarHostState: SnackbarHostState,
    vm: AppUpdateViewModel = viewModel()
) {
    LifecycleEventEffect(Lifecycle.Event.ON_START) { vm.checkOnStart() }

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

    val update = vm.update ?: return
    if (!canShowDialog) return
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.onPromptShown(update) }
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
                if (result == DownloadResult.FAILED) {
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
