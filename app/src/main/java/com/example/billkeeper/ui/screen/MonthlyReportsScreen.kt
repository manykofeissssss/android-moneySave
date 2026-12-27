package com.example.billkeeper.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.billkeeper.data.model.formatCurrency
import com.example.billkeeper.data.repository.MonthChoice
import com.example.billkeeper.domain.report.chinese
import com.example.billkeeper.ui.theme.LedgerIcon
import com.example.billkeeper.ui.theme.LedgerPanel
import com.example.billkeeper.viewmodel.MonthlyReportViewModel
import java.time.YearMonth

@Composable
internal fun ReportHint(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private fun MonthChoice.preview(ai: Boolean, notes: Boolean): String = buildList {
    add("共 $count 笔收支")
    if (ai) {
        add("$matches 笔达标")
        if (notes) add("$withNotes 笔含备注")
    }
}.joinToString("  ·  ")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MonthlyPrompt(vm: MonthlyReportViewModel, canShow: Boolean, onOpen: (YearMonth?) -> Unit) {
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.checkOnHome() }
    val choice = vm.offer ?: return
    if (!canShow || choice.month != YearMonth.now().minusMonths(1)) return
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    LaunchedEffect(state.isVisible, choice.month) {
        if (state.isVisible) vm.markShown(choice.month)
    }
    ModalBottomSheet(onDismissRequest = vm::dismissOffer, sheetState = state) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            LedgerIcon(Icons.Outlined.CalendarMonth)
            Text("你的 ${choice.month.monthValue} 月账单已就绪", style = MaterialTheme.typography.headlineSmall)
            Text(choice.preview(vm.aiEnabled, vm.notes), style = MaterialTheme.typography.bodyLarge)
            if (vm.aiEnabled) {
                val note = if (vm.notes) "，含备注" else "，不含备注"
                ReportHint("获取时会向已配置的 AI 服务商发送整月汇总和单笔达到 ${vm.amount} 元的收支明细$note。可能产生费用。")
            }
            ReportHint("获取后将固定这份月报，补记或改账不会更新报告。")
            Button(
                onClick = { vm.dismissOffer(); onOpen(choice.month) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
            ) { Text("获取月度报告") }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                TextButton(onClick = { vm.dismissOffer(); onOpen(null) }) { Text("调整设置") }
                TextButton(onClick = vm::dismissOffer) { Text("稍后查看") }
            }
        }
    }
}

@Composable
internal fun MonthlyReportsScreen(vm: MonthlyReportViewModel, onOpen: (YearMonth) -> Unit) {
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshSettings() }
    val source = remember(vm) { vm.choices() }
    val choices by source.collectAsStateWithLifecycle(initialValue = null)
    val sections = remember(choices) { choices.orEmpty().groupBy { it.month.year } }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item("settings") { MonthlySettings(vm) }
        item("tip") {
            ReportHint("可获取已结束且有收支的月份。每月只生成一次，获取后不随账单变化。", Modifier.padding(horizontal = 4.dp))
        }
        if (choices == null) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        else if (sections.isEmpty()) item {
            LedgerPanel {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("暂无可获取的月报", style = MaterialTheme.typography.titleMedium)
                    ReportHint("当月结束后，有收入或支出的月份会出现在这里。")
                }
            }
        }
        sections.forEach { (year, list) ->
            item("year-$year") {
                Text("${year}年", style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 4.dp, top = 8.dp))
            }
            items(list, key = { it.month.toString() }) { item ->
                val saved = item.saved
                LedgerPanel {
                    if (saved != null) {
                        val net = saved.incomeCents - saved.expenseCents
                        FeatureRow(
                            title = "${item.month.monthValue} 月报告  ·  已生成",
                            description = "收入 ${formatCurrency(saved.incomeCents)}  ·  支出 ${formatCurrency(saved.expenseCents)}\n结余 ${formatCurrency(net)}",
                            icon = Icons.Outlined.Description,
                            onClick = { onOpen(item.month) }
                        )
                    } else {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${item.month.monthValue} 月报告", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                Text("待获取", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                            }
                            ReportHint(item.preview(vm.validAmount, vm.notes))
                            Button(
                                onClick = { vm.obtain(item.month); onOpen(item.month) },
                                enabled = !vm.isBusy(item.month) && (!vm.aiEnabled || vm.validAmount),
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(if (vm.isBusy(item.month)) "正在生成…" else "获取月度报告") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthlySettings(vm: MonthlyReportViewModel) {
    val focus = LocalFocusManager.current
    LedgerPanel {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("AI 月报设置", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                ReportHint(if (vm.aiEnabled) "AI 已开启" else "仅本地统计")
            }
            OutlinedTextField(
                value = vm.amount, onValueChange = vm::editAmount,
                label = { Text("最低分析金额") }, prefix = { Text("¥ ") },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
                isError = !vm.validAmount,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                supportingText = {
                    Text(if (vm.validAmount) "达到金额的收支才发送逐笔明细，填 0 表示全部。" else "请填写有效的非负金额，最多两位小数。")
                }
            )
            Row(
                Modifier.fillMaxWidth().toggleable(vm.notes, role = Role.Switch, onValueChange = vm::allowNotes),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("允许发送账单备注", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Switch(vm.notes, onCheckedChange = null)
            }
            ReportHint(if (vm.aiEnabled)
                "获取时发送整月汇总及达标的日期、收支类型、分类和金额。备注开关同时适用于收入和支出。调用 AI 可能产生费用。"
                else "当前只会生成本地月报。需要 AI 解读时，请先在「简报推送」中开启并保存 AI 设置。")
        }
    }
}
