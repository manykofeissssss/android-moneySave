package com.example.billkeeper.ui.screen

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.billkeeper.data.local.entity.MonthlyReport
import com.example.billkeeper.data.model.formatCurrency
import com.example.billkeeper.domain.report.*
import com.example.billkeeper.ui.theme.*
import com.example.billkeeper.viewmodel.MonthlyReportViewModel
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlinx.coroutines.flow.map

private data class MonthlyDocument(val report: MonthlyReport?)

@Composable
internal fun MonthlyDocumentScreen(vm: MonthlyReportViewModel, month: YearMonth) {
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshSettings() }
    // Distinguish an initial query in flight from a missing row after an interrupted acquisition.
    val source = remember(month) { vm.document(month).map(::MonthlyDocument) }
    val document by source.collectAsStateWithLifecycle(initialValue = null)
    val saved = document?.report
    val busy = vm.isBusy(month)
    val error = vm.message(month)
    if (saved == null) {
        if (document == null || busy) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else {
            ReportPlaceholder("尚未生成${month.chinese}报告", error ?: "请返回月度报告页面重新获取。")
        }
        return
    }
    val facts = remember(saved.snapshot) { runCatching { saved.facts() }.getOrNull() }
    if (facts == null) {
        ReportPlaceholder("暂时无法读取月报", "原始账单和已保存的报告均未改动。")
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { MonthOverview(month, saved, facts) }
        if (saved.aiStyle != null) item {
            ReportBlock("AI 月度解读") {
                ReportHint("${saved.aiStyle}  ·  最低金额 ${formatCurrency(saved.minimumCents)}  ·  ${if (saved.includesNotes) "允许备注" else "不含备注"}")
                when {
                    saved.aiText != null -> Text(saved.aiText, style = MaterialTheme.typography.bodyLarge)
                    busy -> {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        ReportHint("月报已保存在本机，正在生成解读…")
                    }
                    else -> {
                        ReportHint(error ?: "本地月报已保存，暂未获得 AI 解读。")
                        ReportHint("重试只会发送首次获取时固定的汇总和明细，可能产生费用。")
                        when {
                            !vm.aiEnabled -> ReportHint("请先在简报推送中开启 AI 总结。")
                            saved.includesNotes && !vm.notes -> ReportHint("原快照含备注，请先在月报设置中允许发送备注。")
                            else -> OutlinedButton(onClick = { vm.obtain(month, retry = true) }) { Text("重试 AI 解读") }
                        }
                    }
                }
            }
        }
        item { PreviousMonth(month, saved, facts) }
        item {
            ReportBlock("收支结构") {
                Parts("支出分类", facts.expenses, saved.expenseCents, false)
                HorizontalDivider()
                Parts("收入来源", facts.sources, saved.incomeCents, true)
            }
        }
        item { Highlights(facts) }
        if (facts.budgets.isNotEmpty()) item {
            ReportBlock("预算执行") {
                for (b in facts.budgets) {
                    val rest = b.limit - b.spent
                    val color = if (rest < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(b.label, Modifier.weight(1f), fontWeight = FontWeight.Medium)
                        Text(when {
                            rest < 0 -> "超出 ${formatCurrency(-rest)}"
                            rest == 0L -> "刚好用完"
                            else -> "剩余 ${formatCurrency(rest)}"
                        }, color = color)
                    }
                    AmountBar(b.spent, b.limit, color)
                    ReportHint("已用 ${formatCurrency(b.spent)}  /  预算 ${formatCurrency(b.limit)}")
                }
            }
        }
        item {
            val date = Instant.ofEpochMilli(saved.createdAt).atZone(ZoneId.systemDefault())
            ReportHint("生成于 ${date.format(DateTimeFormatter.ofPattern("yyyy年M月d日 HH:mm"))}，此后账单变化不影响这份月报。")
        }
    }
}

@Composable
private fun ReportBlock(title: String, content: @Composable ColumnScope.() -> Unit) {
    LedgerPanel {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun MonthOverview(month: YearMonth, saved: MonthlyReport, facts: MonthFacts) {
    val net = saved.incomeCents - saved.expenseCents
    Surface(
        modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("${month.chinese}  ·  1 日至 ${month.lengthOfMonth()} 日", style = MaterialTheme.typography.titleMedium)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("本月结余", style = MaterialTheme.typography.labelLarge)
                Text(formatCurrency(net), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
            }
            Row {
                SummaryValue("总收入", formatCurrency(saved.incomeCents))
                SummaryValue("总支出", formatCurrency(saved.expenseCents))
            }
            HorizontalDivider(color = LocalContentColor.current.copy(alpha = .2f))
            Row {
                SummaryValue("记账天数", "${facts.daysRecorded} 天")
                SummaryValue("收支笔数", "${facts.incomeCount + facts.expenseCount} 笔")
            }
            Row {
                SummaryValue("日均支出", formatCurrency(facts.average))
                SummaryValue("结余率", percentage(net, saved.incomeCents))
            }
        }
    }
}

@Composable
private fun RowScope.SummaryValue(label: String, value: String) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Text(value, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun PreviousMonth(month: YearMonth, saved: MonthlyReport, facts: MonthFacts) {
    val previous = month.minusMonths(1)
    ReportBlock("与${previous.chinese}对比") {
        if (!facts.hasPrevious) {
            ReportHint("前一个月没有收支记录，暂无可比数据。")
        } else {
            ComparisonRow("总收入", saved.incomeCents, facts.previousIncome)
            ComparisonRow("总支出", saved.expenseCents, facts.previousExpense)
            ComparisonRow("月结余", saved.incomeCents - saved.expenseCents, facts.previousIncome - facts.previousExpense)
            ComparisonRow("日均支出", facts.average, (facts.previousExpense.toDouble() / previous.lengthOfMonth()).roundToLong())
        }
    }
}

@Composable
private fun ComparisonRow(label: String, now: Long, old: Long) {
    val change = now - old
    val direction = if (change > 0) "增加" else "减少"
    val percent = if (old > 0 && now >= 0) " · ${percentage(abs(change), old)}" else ""
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        Column(horizontalAlignment = Alignment.End) {
            Text(formatCurrency(now), fontWeight = FontWeight.Medium)
            ReportHint(if (change == 0L) "与上月持平" else "$direction ${formatCurrency(abs(change))}$percent")
        }
    }
}

@Composable
private fun Parts(title: String, parts: List<MonthPart>, total: Long, income: Boolean) {
    Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    if (parts.isEmpty()) ReportHint(if (income) "当月没有收入记录" else "当月没有支出记录")
    for (part in parts) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LedgerCategoryIcon(part.label, income)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row {
                    Text(part.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Text(formatCurrency(part.cents), fontWeight = FontWeight.Medium)
                }
                AmountBar(part.cents, total, ledgerCategoryColor(part.label, income))
                ReportHint("${part.count} 笔  ·  ${percentage(part.cents, total)}")
            }
        }
    }
}

@Composable
private fun AmountBar(value: Long, max: Long, color: androidx.compose.ui.graphics.Color) {
    val fraction = (value.toFloat() / max.coerceAtLeast(1)).coerceIn(0f, 1f)
    Surface(Modifier.fillMaxWidth().height(6.dp), shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Box { Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(color)) }
    }
}

@Composable
private fun Highlights(facts: MonthFacts) {
    ReportBlock("消费趋势与亮点") {
        val days = facts.dailySpending
        if (facts.expenseCount > 0) {
            ReportHint("每日支出  ·  最高 ${formatCurrency(days.max())}")
            DailyBars(days)
            Peak("支出最高日", days)
        } else ReportHint("当月没有支出记录。")
        if (facts.incomeCount > 0) Peak("收入最高日", facts.dailyIncome)
        facts.expenses.maxByOrNull { it.count }?.let { FactLine("最常消费", "${it.label}  ·  ${it.count} 笔") }
        FactLine("无支出记录", "${days.count { it == 0L }} 天")
        facts.topIncome?.let { FactLine("单笔最大收入", "${it.day} 日  ${it.label}  ${formatCurrency(it.cents)}") }
        if (facts.topExpenses.isNotEmpty()) {
            HorizontalDivider()
            Text("大额支出前三", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            for (item in facts.topExpenses) FactLine("${item.day} 日  ${item.label}", formatCurrency(item.cents))
        }
    }
}

@Composable
private fun Peak(title: String, days: List<Long>) {
    val value = days.max()
    FactLine(title, "${days.indexOf(value) + 1} 日  ·  ${formatCurrency(value)}")
}

@Composable
private fun FactLine(label: String, value: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value, Modifier.weight(1.6f), textAlign = TextAlign.End, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun DailyBars(values: List<Long>) {
    val max = values.max().coerceAtLeast(1)
    val primary = MaterialTheme.colorScheme.primary
    val guide = MaterialTheme.colorScheme.outlineVariant
    val description = remember(values) {
        values.mapIndexedNotNull { index, value -> if (value > 0) "${index + 1} 日 ${formatCurrency(value)}" else null }.joinToString("，")
    }
    Canvas(Modifier.fillMaxWidth().height(112.dp).semantics { contentDescription = description }) {
        val unit = size.width / values.size
        for (fraction in listOf(0f, .5f, 1f)) {
            val y = size.height * fraction
            drawLine(guide, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
        }
        values.forEachIndexed { index, amount ->
            if (amount > 0) {
                val h = (size.height * amount.toFloat() / max).coerceAtLeast(2.dp.toPx())
                drawRoundRect(
                    if (amount == max) primary else primary.copy(alpha = .64f),
                    Offset((index + .15f) * unit, size.height - h), Size(unit * .70f, h),
                    CornerRadius(2.dp.toPx())
                )
            }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        for (day in listOf(1, 8, 15, 22, values.size)) ReportHint("$day 日")
    }
}
