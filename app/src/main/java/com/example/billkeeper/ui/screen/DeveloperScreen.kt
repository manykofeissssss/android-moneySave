package com.example.billkeeper.ui.screen

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.PersistableBundle
import android.os.SystemClock
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ListAlt
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.billkeeper.diagnostics.*
import com.example.billkeeper.ui.theme.LedgerPanel
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun Context.notice(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

@Composable
internal fun rememberDeveloperTap(): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return remember {
        var previous = 0L
        var taps = 0
        val tap: () -> Unit = {
            val now = SystemClock.elapsedRealtime()
            taps = if (now - previous > 1500) 1 else taps + 1
            previous = now
            if (taps == 7) {
                taps = 0
                if (DebugLog.mode.value != LogMode.OFF) context.notice("开发者模式已开启")
                else scope.launch {
                    try {
                        DebugLog.configure(LogMode.BASIC)
                        context.notice("开发者模式已开启，请返回更多功能")
                    } catch (e: java.io.IOException) {
                        context.notice("无法保存设置，请检查可用空间")
                    }
                }
            }
        }
        tap
    }
}

private enum class Action(val title: String, val description: String) {
    DETAIL("开启详细日志？", "将额外在本机记录 AI 提示词、实际输入的收支数据和模型回复。输入可能包含备注。关闭后停止新增，已有记录请用「清空日志」删除。"),
    EXPORT("导出全部日志？", "导出的纯文本可能含有收支、备注和模型回复。请保存在可信位置，分享前仔细检查。"),
    CLEAR("清空日志？", "将永久删除本机的运行日志和 AI 调试记录。账单和简报不受影响。"),
    CLOSE("关闭开发者模式？", "将停止记录、清空本机调试日志并隐藏入口。已导出的文件不受影响。")
}

@Composable
internal fun DeveloperScreen(onClosed: () -> Unit, onPerformance: () -> Unit, onOpen: (Boolean) -> Unit) {
    val context = LocalContext.current
    val mode by DebugLog.mode.collectAsStateWithLifecycle()
    if (mode == LogMode.OFF) {
        LaunchedEffect(Unit) { onClosed() }
        return
    }
    val revision by DebugLog.revision.collectAsStateWithLifecycle()
    val size by produceState(0L, revision) { value = DebugLog.size() }
    var confirm by remember { mutableStateOf<Action?>(null) }
    val scope = rememberCoroutineScope()
    fun perform(block: suspend () -> Unit) {
        scope.launch {
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { context.notice("操作失败，请检查存储空间或文件权限") }
        }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) perform {
            val records = DebugLog.read()
            withContext(Dispatchers.IO) {
                checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).bufferedWriter().use { writer ->
                    for (record in records.asReversed()) {
                        writer.appendLine(record.asText())
                        writer.appendLine()
                    }
                }
            }
            context.notice("已导出 ${records.size} 条日志")
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        LedgerPanel {
            LogSwitch("日志记录", "暂停后仍可查看已有日志", mode.recording) {
                perform { DebugLog.configure(if (it) LogMode.BASIC else LogMode.PAUSED) }
            }
            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
            LogSwitch("详细日志", "包含账单输入及 AI 原文", mode == LogMode.DETAIL, mode.recording) {
                if (it) confirm = Action.DETAIL else perform { DebugLog.configure(LogMode.BASIC) }
            }
        }
        LedgerPanel {
            FeatureRow("运行日志", "按时间、模块和等级筛选", Icons.AutoMirrored.Outlined.ListAlt) { onOpen(false) }
            FeatureRow("AI 调试", "查看请求耗时、原文与排版结果", Icons.Outlined.AutoAwesome) { onOpen(true) }
            FeatureRow("性能监测", "启动、提醒、简报、数据库与界面", Icons.Outlined.Speed, onPerformance)
        }
        LedgerPanel {
            FeatureRow("导出日志", "保存为 TXT 文件", Icons.Outlined.FileDownload) { confirm = Action.EXPORT }
            FeatureRow("清空日志", "已占用 ${Formatter.formatFileSize(context, size)}", Icons.Outlined.DeleteOutline) { confirm = Action.CLEAR }
        }
        Text("日志仅保存在本机，最多保留近 7 天，共 5 MB。", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onClick = { confirm = Action.CLOSE }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text("关闭开发者模式", color = MaterialTheme.colorScheme.error)
        }
    }

    confirm?.let { action ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(action.title) }, text = { Text(action.description) },
            confirmButton = {
                TextButton(onClick = {
                    confirm = null
                    when (action) {
                        Action.DETAIL -> perform { DebugLog.configure(LogMode.DETAIL) }
                        Action.EXPORT -> export.launch("小小账本日志-${LocalDate.now()}.txt")
                        Action.CLEAR -> perform { DebugLog.clear(); context.notice("日志已清空") }
                        Action.CLOSE -> perform { DebugLog.configure(LogMode.OFF) }
                    }
                }) { Text(action.title.removeSuffix("？")) }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("取消") } }
        )
    }
}

@Composable
internal fun LogSwitch(title: String, hint: String, checked: Boolean, enabled: Boolean = true, change: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, enabled, Role.Switch, onValueChange = change).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
internal fun LogScreen(aiOnly: Boolean) {
    val context = LocalContext.current
    val mode by DebugLog.mode.collectAsStateWithLifecycle()
    if (mode == LogMode.OFF) return
    val revision by DebugLog.revision.collectAsStateWithLifecycle()
    val rows by produceState<List<LogEvent>?>(null, revision) {
        try {
            value = DebugLog.read()
        } catch (_: java.io.IOException) {
            value = emptyList()
            context.notice("无法读取日志文件")
        }
    }
    var level by remember { mutableStateOf("全部等级") }
    var area by remember { mutableStateOf("全部模块") }
    var date by remember { mutableStateOf("全部日期") }
    var selected by remember { mutableStateOf<LogEvent?>(null) }
    val filtered = remember(rows, level, area, date, aiOnly) {
        rows.orEmpty().filter {
            (!aiOnly || it.ai != null) && (level == "全部等级" || it.level.label == level) &&
                (area == "全部模块" || it.area.label == area) && (date == "全部日期" || it.time.startsWith(date))
        }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            LogFilter(level, listOf("全部等级") + Severity.entries.map { it.label }) { level = it }
            if (!aiOnly) LogFilter(area, listOf("全部模块") + Area.entries.map { it.label }) { area = it }
            LogFilter(date, listOf("全部日期") + (0L..6L).map { LocalDate.now().minusDays(it).toString() }) { date = it }
        }
        if (aiOnly && mode != LogMode.DETAIL) {
            Text("开启详细日志后，后续请求才会保存输入和回复。", style = MaterialTheme.typography.bodySmall)
        }
        Text(
            if (rows == null) "正在读取…" else if (filtered.isEmpty()) "暂无符合条件的记录"
            else "${filtered.size} 条记录 · 点击查看详情，长按复制",
            Modifier.padding(vertical = 12.dp), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
            items(filtered) { record ->
                LedgerPanel {
                    Column(Modifier.fillMaxWidth().combinedClickable(
                        onClick = { selected = record },
                        onLongClick = { context.copyLog(record) }
                    ).padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val color = when (record.level) {
                                Severity.ERROR -> MaterialTheme.colorScheme.error
                                Severity.WARN -> MaterialTheme.colorScheme.tertiary
                                Severity.INFO -> MaterialTheme.colorScheme.primary
                                Severity.DEBUG -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            Text("${record.level.label} · ${record.area.label}", color = color,
                                style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                            Text(record.time.drop(5).take(14), style = MaterialTheme.typography.labelMedium)
                        }
                        Text(record.message, style = MaterialTheme.typography.bodyMedium)
                        if (aiOnly) record.ai?.let {
                            Text("${it.style} · ${it.model}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
    selected?.let { record ->
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text("${record.area.label} · ${record.level.label}") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(record.time, style = MaterialTheme.typography.labelMedium)
                    Text(record.message)
                    record.metric?.detail?.takeIf { it.isNotBlank() }?.let { Text(it) }
                    record.ai?.sections()?.forEach { (label, body) ->
                        HorizontalDivider()
                        Text(label, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Text(body)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { context.copyLog(record) }) { Text("复制本条") } },
            dismissButton = { TextButton(onClick = { selected = null }) { Text("关闭") } }
        )
    }
}

@Composable
private fun LogFilter(current: String, choices: List<String>, change: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }, contentPadding = PaddingValues(horizontal = 3.dp)) {
            Text(current)
            Icon(Icons.Outlined.ArrowDropDown, null, Modifier.size(16.dp))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            choices.forEach { label ->
                DropdownMenuItem(text = { Text(label) }, onClick = { open = false; change(label) })
            }
        }
    }
}

internal fun Context.copyLog(record: LogEvent) {
    val clip = ClipData.newPlainText("小小账本日志", record.asText())
    clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
    runCatching { getSystemService(ClipboardManager::class.java).setPrimaryClip(clip) }
        .onSuccess { notice("已复制本条日志") }.onFailure { notice("复制失败，请尝试导出") }
}
