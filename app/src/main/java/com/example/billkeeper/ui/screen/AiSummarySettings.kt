package com.example.billkeeper.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.billkeeper.BillKeeperApplication
import com.example.billkeeper.diagnostics.Area
import com.example.billkeeper.diagnostics.DebugLog
import com.example.billkeeper.data.repository.*
import com.example.billkeeper.data.local.entity.BillItem
import com.example.billkeeper.data.local.entity.IncomeItem
import com.example.billkeeper.domain.report.aiReportInput
import com.example.billkeeper.domain.report.ReportOptions
import com.example.billkeeper.ui.theme.LedgerPanel
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun AiSummarySettings(options: ReportOptions) {
    val context = LocalContext.current
    val preferences = remember { AiPreferences(context.applicationContext) }
    val repository = (context.applicationContext as BillKeeperApplication).repository
    val scope = rememberCoroutineScope()
    var config by remember { mutableStateOf(preferences.config()) }
    // Credentials must never be saved to the activity state or displayed after saving.
    var key by remember { mutableStateOf("") }
    var hasKey by remember { mutableStateOf(preferences.hasKey) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var preview by remember { mutableStateOf("") }

    fun act(action: String) {
        val selected = config
        val replacement = key
        val selectedOptions = options
        busy = true
        preview = ""
        status = ""
        scope.launch {
            try {
                withContext(Dispatchers.IO) { preferences.save(selected, replacement) }
                key = ""
                hasKey = preferences.hasKey
                if (action == "save") {
                    status = "设置已保存，定时简报将在下次生成时使用。"
                } else {
                    val input = if (action == "test") {
                        aiReportInput(
                            LocalDate.now(), ReportOptions(), includeNotes = true,
                            bills = listOf(
                                BillItem(category = "餐饮", amountCents = 3500, date = 0, note = "和朋友吃火锅"),
                                BillItem(category = "娱乐", amountCents = 3000, date = 0, note = "打台球")
                            ),
                            budgets = emptyList(), monthToDate = emptyList(),
                            incomes = listOf(IncomeItem(source = "兼职", amountCents = 20000, date = 0))
                        )
                    } else {
                        val date = if (action == "today") LocalDate.now() else LocalDate.now().minusDays(1)
                        repository.previewAiInput(date, selectedOptions, selected.includeNotes)
                    }
                    if (input == null) {
                        DebugLog.info(Area.AI, "预览跳过，所选日期和栏目没有数据")
                        status = "所选日期和栏目没有可播报的数据，未调用 AI。"
                    } else {
                        val trigger = when (action) {
                            "test" -> "测试连接"
                            "today" -> "今日预览"
                            else -> "昨日预览"
                        }
                        val text = AiSummaryClient(preferences).generate(selected, input, trigger)
                        preview = text
                        status = if (action == "test") "连接成功。以上使用测试数据，不含真实账单。"
                            else "预览成功，未修改历史报告。"
                    }
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                status = when (e) {
                    is IllegalArgumentException, is IllegalStateException -> e.message ?: "AI 配置或响应异常"
                    else -> "请求或保存失败，请检查网络、API 地址和密钥后重试。"
                }
            } finally { busy = false }
        }
    }

    LedgerPanel {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("AI 每日简报", style = MaterialTheme.typography.titleMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("启用 AI 总结", modifier = Modifier.weight(1f))
                Switch(config.enabled, { config = config.copy(enabled = it) }, enabled = !busy)
            }
            Text("每日简报和月报共用 AI 服务与风格，可能产生费用。月报仅在主动获取或重试时发送数据，金额门槛和备注权限在月度报告中单独设置。",
                style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(config.endpoint, { config = config.copy(endpoint = it) },
                label = { Text("API 地址（HTTPS）") }, placeholder = { Text("https://api.example.com/v1") },
                modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !busy)
            OutlinedTextField(config.model, { config = config.copy(model = it) }, label = { Text("模型名称") },
                modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !busy)
            OutlinedTextField(key, { key = it }, label = { Text(if (hasKey) "API Key 已保存，留空保留" else "API Key") },
                modifier = Modifier.fillMaxWidth(), visualTransformation = PasswordVisualTransformation(),
                singleLine = true, enabled = !busy)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("允许发送支出备注", modifier = Modifier.weight(1f))
                Switch(options.showTop && config.includeNotes, { config = config.copy(includeNotes = it) },
                    enabled = !busy && options.showTop)
            }
            Text(when {
                !options.showTop -> "支出明细已关闭，不发送备注。"
                options.allExpensesForAi -> "开启后发送当天全部支出的备注，每条最多 300 字。收入备注不发送。"
                else -> "开启后只发送最大三笔支出的备注，每条最多 300 字。收入备注不发送。"
            },
                style = MaterialTheme.typography.bodySmall)
            Text("播报风格", style = MaterialTheme.typography.labelLarge)
            aiStyles.chunked(2).forEach { styles ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    styles.forEach { style ->
                        FilterChip(selected = config.style == style, onClick = { config = config.copy(style = style) },
                            label = { Text(style) }, enabled = !busy)
                    }
                }
            }
            Text(if (config.style == "幽默") "用账单里的小细节，轻松聊聊这一天。"
                else "先看收支，再结合具体开销给一条建议。",
                style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { act("save") }, enabled = !busy) { Text("保存设置") }
                OutlinedButton(onClick = { act("test") }, enabled = !busy) { Text("测试连接") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { act("yesterday") }, enabled = !busy && options.anyEnabled) { Text("预览昨日") }
                OutlinedButton(onClick = { act("today") }, enabled = !busy && options.anyEnabled) { Text("预览今日") }
            }
            Text("测试用模拟账单，预览用真实账单。两者都会保存设置，结果不归档。",
                style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = {
                busy = true
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) { preferences.clearKey() }
                        key = ""
                        hasKey = false
                        config = preferences.config()
                        preview = ""
                        status = "API Key 已清除，AI 总结已关闭。"
                    } catch (_: Exception) { status = "清除失败，请重试。" }
                    finally { busy = false }
                }
            }, enabled = !busy && hasKey) { Text("清除 API Key 并关闭 AI") }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (preview.isNotEmpty()) Text(preview, style = MaterialTheme.typography.bodyLarge)
            if (status.isNotEmpty()) Text(status, style = MaterialTheme.typography.bodySmall)
        }
    }
}
