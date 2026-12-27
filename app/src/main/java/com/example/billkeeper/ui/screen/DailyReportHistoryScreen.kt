package com.example.billkeeper.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.billkeeper.data.local.entity.DailyReport
import com.example.billkeeper.data.local.entity.AiDailyReport
import com.example.billkeeper.data.model.formatCurrency
import com.example.billkeeper.ui.theme.LedgerIcon
import com.example.billkeeper.ui.theme.LedgerPanel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val reportDateFormat = DateTimeFormatter.ofPattern("yyyy年M月d日  E", Locale.CHINA)
private val createdAtFormat = DateTimeFormatter.ofPattern("yyyy年M月d日 HH:mm", Locale.CHINA)

@Composable
internal fun DailyReportHistoryScreen(reports: List<DailyReport>, onOpenReport: (String) -> Unit) {
    if (reports.isEmpty()) {
        ReportPlaceholder("暂无往日报告", "开启每日简报后，有内容的报告会按日期保存在这里。")
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(reports, key = { it.date }) { report ->
            val summary = buildList {
                report.totalCents?.let { add("当日总支出 ${formatCurrency(it)}") }
                report.incomeCents?.let { add("当日总收入 ${formatCurrency(it)}") }
                if (report.topExpenses.isNotBlank()) add("最大三笔支出")
                if (report.budgetAlerts.isNotBlank()) add("分类预算超支")
            }
            LedgerPanel {
                FeatureRow(
                    title = LocalDate.parse(report.date).format(reportDateFormat),
                    description = summary.joinToString(" · "),
                    icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                    onClick = { onOpenReport(report.date) }
                )
            }
        }
    }
}

@Composable
internal fun DailyReportDocumentScreen(report: DailyReport?, aiReport: AiDailyReport? = null) {
    if (report == null) {
        ReportPlaceholder("未找到这份简报", "请返回往日报告查看已保存的简报。")
        return
    }
    val generatedAt = Instant.ofEpochMilli(report.createdAt).atZone(ZoneId.systemDefault())
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        LedgerPanel {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        LocalDate.parse(report.date).format(reportDateFormat),
                        modifier = Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        "生成于 ${generatedAt.format(createdAtFormat)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                aiReport?.content?.let { text ->
                    DocumentHeading("AI 每日简报")
                    Text(text, style = MaterialTheme.typography.bodyLarge)
                    val aiTime = Instant.ofEpochMilli(aiReport.generatedAt).atZone(ZoneId.systemDefault()).format(createdAtFormat)
                    Text("生成于 $aiTime · 请结合账单核对",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (aiReport != null && aiReport.content == null) {
                    DocumentHeading("AI 每日简报")
                    Text("AI 正文尚未生成，当前显示本地简报。可在设置页手动预览。",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                report.totalCents?.let { total ->
                    DocumentHeading("当日总支出")
                    Text(
                        formatCurrency(total),
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                report.incomeCents?.let { income ->
                    DocumentHeading("当日总收入")
                    Text(formatCurrency(income), style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.primary)
                    report.totalCents?.let { expenses ->
                        DocumentHeading("当日结余")
                        Text(formatCurrency(income - expenses), style = MaterialTheme.typography.headlineLarge)
                    }
                }
                if (report.topExpenses.isNotBlank()) {
                    DocumentHeading("最大三笔支出")
                    report.topExpenses.lines().forEachIndexed { index, expense ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                (index + 1).toString(),
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.labelLarge
                            )
                            Text(expense, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
                if (report.budgetAlerts.isNotBlank()) {
                    DocumentHeading("分类预算超支")
                    report.budgetAlerts.lines().forEach { alert ->
                        Text(alert, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@Composable
private fun DocumentHeading(label: String) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Text(label, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
}

@Composable
internal fun ReportPlaceholder(title: String, description: String) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        LedgerPanel {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 36.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LedgerIcon(Icons.AutoMirrored.Outlined.ReceiptLong)
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    description,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
