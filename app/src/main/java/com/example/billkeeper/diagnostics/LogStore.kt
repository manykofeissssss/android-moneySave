package com.example.billkeeper.diagnostics

import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

internal enum class Severity(val label: String) {
    DEBUG("调试"), INFO("信息"), WARN("警告"), ERROR("错误")
}

internal enum class Area(val label: String) {
    APP("应用运行"), LEDGER("账单操作"), DATABASE("数据库"), REPORT("每日简报"),
    AI("AI 总结"), REMINDER("定时提醒"), RECURRING("周期记账"), UPDATE("版本更新"), PERF("性能监测")
}

@Serializable
internal data class AiTrace(
    val trigger: String, val style: String, val model: String, val durationMs: Long,
    val prompt: String? = null, val input: String? = null,
    val original: String? = null, val displayed: String? = null
) {
    fun sections() = listOfNotNull(
        "本次请求" to "$trigger · $style · $model · $durationMs 毫秒",
        prompt?.let { "系统提示词" to it }, input?.let { "账单输入" to it },
        original?.let { "模型原文" to it }, displayed?.let { "整理后的正文" to it }
    )
}

@Serializable
internal data class LogEvent(
    val time: String, val area: Area, val level: Severity, val message: String,
    val ai: AiTrace? = null, val metric: Metric? = null
) {
    fun asText() = buildString {
        append("$time  [${level.label}] [${area.label}] $message")
        ai?.sections()?.forEach { (title, content) -> append("\n【$title】\n$content") }
        metric?.let { if (it.detail.isNotBlank()) append("\n${it.detail}") }
    }
}

// Accessed serially on the log dispatcher. Each line is one complete event, including multi-line replies.
internal class LogStore(private val folder: File, private val limit: Long = 5L * 1024 * 1024) {
    private val json = Json { ignoreUnknownKeys = true }
    private val format = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS")

    private fun files(today: LocalDate): List<File> {
        val earliest = today.minusDays(6)
        return folder.listFiles().orEmpty().filter { file ->
            if (!file.isFile || file.extension != "jsonl") return@filter false
            val date = runCatching { LocalDate.parse(file.nameWithoutExtension) }.getOrNull()
            val keep = date != null && date in earliest..today
            if (!keep) file.delete()
            keep
        }.sortedBy { it.name }
    }

    fun size(today: LocalDate = LocalDate.now()) = files(today).sumOf { it.length() }

    fun append(area: Area, level: Severity, message: String, ai: AiTrace?, now: LocalDateTime, metric: Metric? = null) {
        val event = LogEvent(now.format(format), area, level, message, ai, metric)
        val line = (json.encodeToString(event) + "\n").toByteArray()
        if (line.size > limit) return
        folder.mkdirs()
        val today = now.toLocalDate()
        val target = File(folder, "$today.jsonl")
        val logs = files(today)
        var bytes = logs.sumOf { it.length() }
        for (file in logs) {
            if (bytes + line.size <= limit) break
            if (file == target) {
                // Leave headroom so a busy day doesn't rewrite the file on every append.
                val data = file.readBytes()
                val keep = minOf(limit - line.size, limit * 3 / 4).toInt()
                var offset = (data.size - keep).coerceAtLeast(0)
                while (offset < data.size && offset > 0 && data[offset - 1] != '\n'.code.toByte()) offset++
                file.outputStream().use { it.write(data, offset, data.size - offset) }
            } else {
                val length = file.length()
                check(file.delete())
                bytes -= length
            }
        }
        target.appendBytes(line)
    }

    fun read(today: LocalDate = LocalDate.now()): List<LogEvent> = buildList {
        files(today).forEach { file ->
            file.forEachLine { line ->
                runCatching { json.decodeFromString<LogEvent>(line) }.getOrNull()?.let { add(it) }
            }
        }
    }.asReversed()

    fun clear() {
        folder.listFiles().orEmpty().filter { it.extension == "jsonl" }.forEach { check(it.delete()) }
    }
}
