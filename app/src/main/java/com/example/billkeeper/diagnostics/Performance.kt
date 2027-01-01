package com.example.billkeeper.diagnostics

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal enum class Section(val title: String) {
    START("启动性能"), REMINDERS("定时提醒"), REPORTS("简报、月报与 AI"),
    DATABASE("数据库"), UI("内存与界面流畅度")
}

internal data class MetricSummary(
    val kind: Kind, val name: String, val latest: Long, val average: Long, val maximum: Long,
    val count: Int, val anomalies: Int
)

internal data class SectionSummary(
    val rows: List<LogEvent>, val measures: List<MetricSummary>,
    val abnormal: Int, val successful: Int, val attempts: Int,
    val frames: Long, val slowFrames: Long
)

// LogStore returns newest first. Compute from the retained samples, never from log text.
internal fun dashboard(
    events: List<LogEvent>, week: Boolean, today: LocalDate = LocalDate.now()
): Map<Section, SectionSummary> {
    val start = today.minusDays(if (week) 6 else 0).toString()
    val end = today.toString()
    return events.filter { it.metric != null && it.time.take(10) in start..end }
        .groupBy { it.metric!!.kind.section }.mapValues { (_, rows) ->
            val samples = rows.mapNotNull { it.metric }
            // A failed notification has no successful submission time. Count the attempt
            // but don't mix the failure timestamp into the delivery latency distribution.
            val timed = samples.filterNot { it.kind == Kind.REMINDER && it.failed }
            val groups = timed.groupBy { it.kind to it.name }.map { (key, batch) ->
                MetricSummary(key.first, key.second, batch.first().value,
                    batch.sumOf { it.value } / batch.size, batch.maxOf { it.value },
                    batch.size, batch.count { it.abnormal })
            }.sortedBy { it.kind.ordinal }
            val attempts = samples.filter { it.kind == Kind.AI || it.kind == Kind.REMINDER }
            val frames = samples.filter { it.kind == Kind.FRAME }
            SectionSummary(rows, groups, samples.count { it.abnormal },
                attempts.count { !it.failed }, attempts.size, frames.sumOf { it.total }, frames.sumOf { it.slow })
        }
}

// Durations are monotonic milliseconds. Only notification deadlines use local wall time.
internal enum class Kind(val section: Section, val label: String, val limit: Long) {
    INIT(Section.START, "进程初始化", 300),
    BACKGROUND(Section.START, "后台进程初始化", 300),
    COLD(Section.START, "冷启动至首帧", 1500),
    WARM(Section.START, "进程内重建至首帧", 800),
    HOT(Section.START, "返回前台至首帧", 500),
    SPLASH(Section.START, "启动页停留", 3500),
    HOME(Section.START, "首页月度数据就绪", 600),
    FIRST_READ(Section.START, "首页首批查询返回", 200),
    REMINDER(Section.REMINDERS, "提醒提交延迟", 3000),
    REPORT(Section.REPORTS, "简报执行", 10000),
    MONTH(Section.REPORTS, "月报生成", 10000),
    AI(Section.REPORTS, "AI 请求", 10000),
    DB(Section.DATABASE, "数据读写", 100),
    PAGING(Section.DATABASE, "明细分页", 100), // 保留旧分页日志的反序列化兼容性。
    TAB(Section.UI, "首页切页", 600),
    MEMORY(Section.UI, "托管堆峰值", 80),
    PSS(Section.UI, "进程内存峰值", Long.MAX_VALUE),
    FRAME(Section.UI, "区间最慢帧", 32),
    BLOCK(Section.UI, "主线程调度延迟", 200),
    PAGE(Section.UI, "页面切换", 300)
}

@Serializable
internal data class Metric(
    val kind: Kind, val value: Long, val name: String = kind.label,
    val detail: String = "", val failed: Boolean = false,
    val total: Long = 0, val slow: Long = 0
) {
    val abnormal: Boolean get() = failed || when (kind) {
        Kind.TAB -> value > kind.limit || slow > 0
        Kind.MEMORY -> total > 0 && value * 100 >= total * kind.limit
        else -> value > kind.limit
    }

    val status: String get() = when {
        failed -> if (kind == Kind.REMINDER) "未提交" else "异常"
        !abnormal -> "正常"
        kind == Kind.TAB && slow > 0 -> "存在慢帧"
        kind != Kind.REMINDER -> "超出阈值"
        value <= 30_000 -> "轻微延迟"
        value <= 300_000 -> "明显延迟"
        else -> "严重延迟"
    }
}

internal fun Kind.format(value: Long): String = when {
    this == Kind.MEMORY || this == Kind.PSS -> String.format(Locale.ROOT, "%.1f MB", value / 1048576.0)
    value < 1000 -> "$value 毫秒"
    value >= 60_000 -> "${value / 60000}分${value / 1000 % 60}秒"
    else -> String.format(Locale.ROOT, "%.2f 秒", value / 1000.0)
}

internal fun elapsedMs(start: Long) = ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(0L)

internal class StageTimer {
    private var last = System.nanoTime()
    private val parts = mutableListOf<String>()

    fun mark(label: String) {
        val now = System.nanoTime()
        parts += "$label  ${(now - last) / 1_000_000} 毫秒"
        last = now
    }

    override fun toString() = parts.joinToString("\n")
}

// The home screen starts with empty StateFlow defaults. Wait for real Room emissions
// (including empty results) from all five monthly queries, without querying twice.
internal class HomeReadiness {
    private var started = 0L
    private var token: DebugLog.TraceToken? = null
    private val results = linkedMapOf<String, Long>()

    fun <T> observe(label: String, source: Flow<T>): Flow<T> = flow {
        if (started == 0L) {
            token = DebugLog.startTrace()
            started = System.nanoTime()
        }
        var first = true
        source.collect {
            if (first && token != null && label !in results) {
                val duration = elapsedMs(started)
                if (results.isEmpty()) DebugLog.metric(Metric(Kind.FIRST_READ, duration, detail = label), token)
                results[label] = duration
                if (results.size == 5) {
                    val times = results.entries.joinToString("\n") { (name, ms) -> "$name  $ms 毫秒" }
                    DebugLog.metric(Metric(Kind.HOME, duration, detail = "从首次订阅计时，查询并行执行\n$times"), token)
                    token = null
                }
            }
            first = false
            emit(it)
        }
    }
}

internal fun reminderMetric(
    name: String, scheduled: Long, started: Long, finished: Long, source: String,
    exactAccess: Boolean, submitted: Boolean, zone: ZoneId = ZoneId.systemDefault()
): Metric {
    val fmt = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss.SSS").withZone(zone)
    fun stamp(ms: Long) = fmt.format(Instant.ofEpochMilli(ms))
    val result = if (submitted) "提交系统" else "提交失败"
    val access = if (exactAccess) "允许" else "未允许"
    return Metric(
        Kind.REMINDER, (finished - scheduled).coerceAtLeast(0), name,
        "$source · 精确闹钟权限$access\n计划时间  ${stamp(scheduled)}\n开始处理  ${stamp(started)}\n$result  ${stamp(finished)}" +
            if (submitted) "\n提交延迟  ${(finished - scheduled).coerceAtLeast(0)} 毫秒" else "\n请检查通知权限和通知渠道",
        failed = !submitted
    )
}

internal inline fun <T> timeDatabase(label: String, block: () -> T): T {
    val token = DebugLog.startTrace() ?: return block()
    val start = System.nanoTime()
    try {
        return block().also { DebugLog.metric(Metric(Kind.DB, elapsedMs(start), label), token) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        DebugLog.metric(Metric(Kind.DB, elapsedMs(start), label, e.javaClass.simpleName, true), token)
        throw e
    }
}

// Measure subscription to first result. Time between subsequent invalidations is not query latency.
internal fun <T> Flow<T>.timedQuery(label: String): Flow<T> = flow {
    val token = DebugLog.startTrace()
    val start = System.nanoTime()
    var waiting = true
    try {
        this@timedQuery.collect { result ->
            if (waiting && token != null) {
                val count = if (result is List<*>) "，返回 ${result.size} 条" else ""
                DebugLog.metric(Metric(Kind.DB, elapsedMs(start), label, "订阅至首批结果，含排队时间$count"), token)
            }
            waiting = false
            emit(result)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        if (waiting) DebugLog.metric(Metric(Kind.DB, elapsedMs(start), label, e.javaClass.simpleName, true), token)
        throw e
    }
}
