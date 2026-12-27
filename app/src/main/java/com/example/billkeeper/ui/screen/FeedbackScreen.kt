package com.example.billkeeper.ui.screen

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.billkeeper.data.repository.FeedbackDraft
import com.example.billkeeper.data.repository.FeedbackResult
import com.example.billkeeper.ui.shared.EntryOptionDropdown
import com.example.billkeeper.ui.theme.LedgerPanel
import com.example.billkeeper.viewmodel.DAILY_FEEDBACK_LIMIT
import com.example.billkeeper.viewmodel.FeedbackViewModel
import java.time.Duration
import java.time.ZonedDateTime
import kotlinx.coroutines.delay

@Composable
internal fun FeedbackScreen(snackbar: SnackbarHostState, vm: FeedbackViewModel = viewModel()) {
    val draft = vm.draft
    val colors = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    val usage = vm.usage
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val now by produceState(ZonedDateTime.now(), usage, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val current = ZonedDateTime.now()
                value = current
                val sent = usage.sentToday(current)
                val cooling = usage.waitSeconds(current) > 0
                if (sent == 0 && !cooling) break
                val midnight = current.toLocalDate().plusDays(1).atStartOfDay(current.zone)
                val interval = if (cooling && sent < DAILY_FEEDBACK_LIMIT) 1000L else 60_000L
                delay(Duration.between(current, midnight).toMillis().coerceIn(1L, interval))
            }
        }
    }
    val sent = usage.sentToday(now)
    val atLimit = sent >= DAILY_FEEDBACK_LIMIT
    val wait = usage.waitSeconds(now)
    val result = vm.result
    LaunchedEffect(result) {
        val message = when (result) {
            FeedbackResult.SENT -> "感谢你的建议，我们已收到反馈。"
            FeedbackResult.UNAVAILABLE -> "建议服务暂时不可用，草稿已保存在本机。"
            FeedbackResult.FAILED -> "未能确认提交结果，草稿已保存在本机，请稍后重试。"
            null -> return@LaunchedEffect
        }
        snackbar.showSnackbar(message)
        vm.clearResult()
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        LedgerPanel {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                EntryOptionDropdown("改进类型", FeedbackDraft.types, draft.type,
                    divider = false, enabled = !vm.submitting) {
                    vm.edit(draft.copy(type = it))
                }
            }
        }
        LedgerPanel {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("期望程度", style = MaterialTheme.typography.titleMedium)
                Text("这项改进对你有多重要？你的选择将帮助我们安排后续的改进计划。",
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FeedbackDraft.levels.forEach { level ->
                        val selected = draft.importance == level
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = MaterialTheme.shapes.medium,
                            color = if (selected) colors.primary else colors.surfaceContainerHighest,
                            contentColor = if (selected) colors.onPrimary else colors.onSurfaceVariant
                        ) {
                            Row(
                                Modifier.selectable(selected, enabled = !vm.submitting, role = Role.RadioButton) {
                                    vm.edit(draft.copy(importance = level))
                                }.heightIn(min = 48.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                            ) {
                                if (selected) Icon(Icons.Outlined.Check, contentDescription = null)
                                Text(level, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        }
        LedgerPanel {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("建议内容", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = draft.content,
                    onValueChange = { vm.edit(draft.copy(content = it)) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !vm.submitting,
                    shape = MaterialTheme.shapes.medium,
                    placeholder = { Text("说说你的想法，或描述你在使用过程中遇到的问题……") },
                    minLines = 5,
                    maxLines = 8,
                    supportingText = {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("今日已提交 $sent / $DAILY_FEEDBACK_LIMIT 次")
                            Text("${draft.length} / ${FeedbackDraft.LIMIT}")
                        }
                    }
                )
                Text("提交时会附带应用版本和手机型号，方便我们了解你的使用环境。",
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
        Button(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            enabled = draft.valid && !vm.submitting && !atLimit && wait == 0,
            onClick = {
                focus.clearFocus()
                vm.submit()
            }
        ) {
            Text(when {
                vm.submitting -> "提交中…"
                atLimit -> "今日已达上限，明天再提交"
                wait > 0 -> "${wait} 秒后可再次提交"
                else -> "提交建议"
            })
        }
    }
}
