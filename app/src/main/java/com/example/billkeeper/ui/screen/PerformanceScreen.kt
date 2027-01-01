package com.example.billkeeper.ui.screen

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.billkeeper.diagnostics.*
import com.example.billkeeper.notification.ReminderScheduler
import com.example.billkeeper.ui.theme.LedgerIcon
import com.example.billkeeper.ui.theme.LedgerPanel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun PerformanceScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mode by DebugLog.mode.collectAsStateWithLifecycle()
    if (mode == LogMode.OFF) return
    val only by DebugLog.anomaliesOnly.collectAsStateWithLifecycle()
    val revision by DebugLog.revision.collectAsStateWithLifecycle()
    var week by rememberSaveable { mutableStateOf(false) }
    var viewing by rememberSaveable { mutableStateOf<Section?>(null) }
    var error by remember { mutableStateOf(false) }
    val summary by produceState<Map<Section, SectionSummary>?>(null, revision, week) {
        // Batch events emitted together, e.g. during the initial monthly queries.
        if (value != null) delay(250)
        try {
            val all = DebugLog.read()
            value = withContext(Dispatchers.Default) { dashboard(all, week) }
            error = false
        } catch (_: java.io.IOException) {
            error = true
        }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilterChip(!week, { week = false }, label = { Text("今日") })
                FilterChip(week, { week = true }, label = { Text("近 7 天") })
                Spacer(Modifier.weight(1f))
                Caption(if (!mode.recording) "已暂停" else if (only) "仅记录异常" else "记录中")
            }
        }
        item {
            LedgerPanel {
                LogSwitch("仅记录性能异常", "只影响新增性能记录，保留已有数据", only, mode.recording) { checked ->
                    scope.launch {
                        try { DebugLog.setAnomaliesOnly(checked) }
                        catch (e: CancellationException) { throw e }
                        catch (_: Exception) { Toast.makeText(context, "无法保存设置", Toast.LENGTH_SHORT).show() }
                    }
                }
            }
        }
        item {
            Caption(when {
                error -> "读取记录失败，请稍后重试。"
                summary == null -> "正在读取性能记录…"
                else -> "统计仅含保留的样本。仅记录异常时，均值和成功比例不能代表全部执行情况。"
            })
        }
        items(Section.entries) { section ->
            PerformanceCard(section, summary?.get(section)) { viewing = section }
        }
    }
    viewing?.let { section ->
        PerformanceHistory(section, summary?.get(section)?.rows.orEmpty()) { viewing = null }
    }
}

@Composable
private fun Caption(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private val Section.icon get() = when (this) {
    Section.START -> Icons.Outlined.Timer
    Section.REMINDERS -> Icons.Outlined.Notifications
    Section.REPORTS -> Icons.Outlined.AutoAwesome
    Section.DATABASE -> Icons.Outlined.Storage
    Section.UI -> Icons.Outlined.Memory
}

private val Section.explanation get() = when (this) {
    Section.START -> "初始化超过 300 毫秒、冷启动超过 1.5 秒、进程内重建超过 800 毫秒、返回前台超过 500 毫秒会标记异常。首页首批查询和全部月度查询分别为 200、600 毫秒，启动页单独计时，阈值 3.5 秒。"
    Section.REMINDERS -> "从计划时刻算到通知提交给系统。超过 3 秒、30 秒和 5 分钟分别记为轻微、明显和严重延迟。未提交会单独标记。"
    Section.REPORTS -> "日报从后台任务开始计时，月报从主动获取开始计时。点开可看各阶段耗时。报告生成或 AI 请求超过 10 秒、失败或异常回退会标记。"
    Section.DATABASE -> "读写超过 100 毫秒或执行失败会标记。持续查询计时到首次返回，包含排队时间。点开月度收支查询可查看返回的明细条数。"
    Section.UI -> "仅在前台采样，每 30 秒或离开前台时汇总。慢帧超过 32 毫秒，主线程调度延迟超过 200 毫秒，页面切换超过 300 毫秒，首页切页（含手势和动画）超过 600 毫秒或出现慢帧，托管堆达到上限的 80% 会标记。进程内存为定期采样估算。"
}

@Composable
private fun PerformanceCard(section: Section, data: SectionSummary?, onOpen: () -> Unit) {
    val context = LocalContext.current
    LedgerPanel {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LedgerIcon(section.icon)
                Text(section.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                if (data != null) {
                    Text("${data.abnormal} 条异常", style = MaterialTheme.typography.labelMedium,
                        color = if (data.abnormal > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                }
            }
            if (section == Section.UI) LiveReadings()
            if (section == Section.REMINDERS) {
                val allowed = ReminderScheduler(context).canScheduleExactAlarms()
                Caption("精确闹钟权限${if (allowed) "已开启" else "未开启"} · 统计到提交系统为止")
            }
            if (data == null) {
                Caption(when (section) {
                    Section.START -> "下次启动或切回前台时开始记录。"
                    Section.REMINDERS -> "等待下一次定时提醒或每日简报。"
                    Section.REPORTS -> "预览 AI 简报或运行定时任务后可查看。"
                    Section.DATABASE -> "记一笔账或查询账单后可查看。"
                    Section.UI -> "暂无已保存的区间记录。"
                })
            } else {
                if (data.attempts > 0) {
                    val label = if (section == Section.REMINDERS) "提交成功" else "AI 请求成功"
                    Caption("$label  ${data.successful} / ${data.attempts} 次  ·  ${data.successful * 100 / data.attempts}%")
                }
                if (data.frames > 0) Caption("已记录慢帧  ${data.slowFrames} / ${data.frames} 帧")
                if (data.measures.isNotEmpty()) {
                    HorizontalDivider()
                    MeasureLine("指标", "最近", "平均", "最大", header = true)
                } else Caption("未成功提交的提醒不计入延迟统计。")
                for (row in data.measures) {
                    val title = if (row.kind == Kind.PAGE) "切换至${row.name}" else row.name
                    MeasureLine(title, row.kind.format(row.latest), row.kind.format(row.average),
                        row.kind.format(row.maximum), warning = row.anomalies > 0)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Caption("${data?.rows?.size ?: 0} 条记录")
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onOpen) { Text("明细与阈值") }
            }
        }
    }
}

@Composable
private fun LiveReadings() {
    val live by livePerformance.collectAsStateWithLifecycle()
    live?.let { sample ->
        val process = if (sample.pss > 0L) Kind.PSS.format(sample.pss) else "采集中"
        Text("当前进程内存  $process", style = MaterialTheme.typography.bodyMedium)
        Caption("托管堆  ${Kind.MEMORY.format(sample.heap)} / ${Kind.MEMORY.format(sample.limit)}")
        Caption("本段慢帧  ${sample.slow} / ${sample.frames} 帧 · 最长主线程延迟 ${sample.lag} 毫秒")
    }
}

@Composable
private fun MeasureLine(
    title: String, latest: String, mean: String, max: String, header: Boolean = false, warning: Boolean = false
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        val style = MaterialTheme.typography.bodySmall
        val color = if (header) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
        Text(title, Modifier.weight(1.45f), style = style,
            color = if (warning) MaterialTheme.colorScheme.error else color)
        for (item in listOf(latest, mean, max)) {
            Text(item, Modifier.weight(1f), style = style, color = color, textAlign = androidx.compose.ui.text.style.TextAlign.End)
        }
    }
}

@Composable
private fun PerformanceHistory(section: Section, records: List<LogEvent>, onClose: () -> Unit) {
    val context = LocalContext.current
    var abnormal by remember { mutableStateOf(false) }
    val visible = remember(records, abnormal) { if (abnormal) records.filter { it.metric?.abnormal == true } else records }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(section.title) },
        text = {
            LazyColumn(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item { Caption(section.explanation) }
                item {
                    FilterChip(abnormal, { abnormal = !abnormal }, label = {
                        Text(if (abnormal) "仅看异常 · ${visible.size} 条" else "仅看异常")
                    })
                }
                if (visible.isEmpty()) item { Caption("暂无符合条件的记录") }
                items(visible) { record ->
                    val sample = record.metric!!
                    HorizontalDivider()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(sample.name, modifier = Modifier.weight(1f), fontWeight = FontWeight.Medium)
                        Text(sample.kind.format(sample.value), fontWeight = FontWeight.Medium,
                            color = if (sample.abnormal) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                    }
                    Caption("${record.time} · ${sample.status}")
                    if (sample.detail.isNotBlank()) Text(sample.detail, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { context.copyLog(record) }) { Text("复制本条") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("关闭") } }
    )
}
