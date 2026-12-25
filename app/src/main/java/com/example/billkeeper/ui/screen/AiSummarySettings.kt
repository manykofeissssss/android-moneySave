package com.example.billkeeper.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.billkeeper.BillKeeperApplication
import com.example.billkeeper.data.repository.*
import com.example.billkeeper.domain.report.AI_PROMPT_VERSION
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
                        """{"date":"${LocalDate.now()}","currency":"CNY","total":"¥10.00"}"""
                    } else {
                        val date = if (action == "today") LocalDate.now() else LocalDate.now().minusDays(1)
                        repository.previewAiInput(date, selectedOptions, selected.includeNotes)
                    }
                    if (input == null) {
                        status = "所选日期和栏目没有可播报的数据，未调用 AI。"
                    } else {
                        val text = AiSummaryClient(preferences).generate(selected, input)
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
            Text("填写支持 Chat Completions 的服务商地址、模型和 API Key。生成时会向该服务商发送勾选栏目的账单数据，可能产生 API 费用。AI 不可用时推送本地简报。",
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
                Text("允许发送账单描述", modifier = Modifier.weight(1f))
                Switch(config.includeNotes, { config = config.copy(includeNotes = it) }, enabled = !busy)
            }
            Text("默认只发送统计、金额和分类。开启后也会发送最大三笔支出的备注，每条最多 300 字。",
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
            Text("使用内置提示词 $AI_PROMPT_VERSION。建议仅依据已提供的数据生成，不推断长期习惯。",
                style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { act("save") }, enabled = !busy) { Text("保存设置") }
                OutlinedButton(onClick = { act("test") }, enabled = !busy) { Text("测试连接") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { act("yesterday") }, enabled = !busy && options.anyEnabled) { Text("预览昨日") }
                OutlinedButton(onClick = { act("today") }, enabled = !busy && options.anyEnabled) { Text("预览今日") }
            }
            Text("测试和预览会先保存当前设置；预览只显示结果，不归档。",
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
