package com.example.billkeeper.diagnostics

import com.example.billkeeper.data.repository.AiConfig
import com.example.billkeeper.data.repository.aiTrace
import com.example.billkeeper.data.repository.parseAiText
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LogStoreTest {
    @get:Rule val temp = TemporaryFolder()
    private val today = LocalDate.of(2026, 12, 26)
    private val key = "test-secret"
    private val config = AiConfig(true, "https://example.com/secret", "model-$key", "幽默", true)

    @Test fun optInPauseAndClearInvalidateInFlightTraces() = runBlocking {
        DebugLog.initialize(temp.root)
        assertEquals(LogMode.OFF, DebugLog.mode.value)
        assertNull(DebugLog.startTrace())
        DebugLog.error(Area.APP, "默认不写入")
        assertEquals(0L, DebugLog.size())
        try {
            DebugLog.configure(LogMode.BASIC)
            DebugLog.debug(Area.APP, "普通模式不写调试信息")
            DebugLog.info(Area.APP, "可见")
            val basic = DebugLog.startTrace()
            assertFalse(basic!!.detailed)
            assertEquals(listOf("可见", "开启普通日志"), DebugLog.read().map { it.message })
            DebugLog.configure(LogMode.DETAIL)
            DebugLog.finishTrace(basic, Severity.INFO, "旧请求") { error("禁止补记切换前的请求") }
            val detailed = DebugLog.startTrace()
            assertTrue(detailed!!.detailed)
            DebugLog.clear()
            DebugLog.finishTrace(detailed, Severity.INFO, "过期") { error("禁止恢复已清空的记录") }
            assertTrue(DebugLog.read().isEmpty())
            DebugLog.warn(Area.AI, "保留")
            DebugLog.configure(LogMode.PAUSED)
            DebugLog.info(Area.APP, "暂停后不写入")
            assertEquals("保留", DebugLog.read().single().message)
        } finally {
            DebugLog.configure(LogMode.OFF)
        }
        assertNull(DebugLog.startTrace())
        assertEquals(0L, DebugLog.size())
    }

    @Test fun keepsSevenCalendarDaysAcrossRestartIgnoresMalformedLinesAndClears() {
        val store = LogStore(temp.root)
        for (days in 8L downTo 0L) {
            store.append(Area.APP, Severity.INFO, "启动 $days", null, today.minusDays(days).atStartOfDay())
        }
        File(temp.root, "$today.jsonl").appendText("malformed\n")
        val reopened = LogStore(temp.root)
        assertEquals((0..6).map { "启动 $it" }, reopened.read(today).map { it.message })
        reopened.clear()
        assertEquals(0L, reopened.size(today))
    }

    @Test fun capsBytesWithinOneDayAndAcrossFilesWithoutSplittingRecords() {
        val store = LogStore(temp.root, limit = 700)
        repeat(50) {
            val time = if (it < 10) today.minusDays(1) else today
            store.append(Area.APP, Severity.WARN, "记录 $it 账单\n详情", null, time.atStartOfDay())
            assertTrue(store.size(time) in 1L..700L)
        }
        val rows = store.read(today)
        assertEquals("记录 49 账单\n详情", rows.first().message)
        assertTrue(rows.all { it.message.endsWith("账单\n详情") })
        assertEquals(rows.size, temp.root.listFiles()!!.sumOf { it.readLines().size })
    }

    @Test fun basicTraceExcludesSensitiveDataAndEndpointEvenIfModelContainsKey() {
        val trace = aiTrace("昨日预览", config, 103, false, key, "敏感输入", "敏感原文", "敏感排版")
        val store = LogStore(temp.root)
        store.append(Area.AI, Severity.INFO, "完成", trace, today.atStartOfDay())
        val text = temp.root.listFiles()!!.single().readText()
        assertFalse(text.contains(key))
        assertFalse(text.contains("敏感"))
        assertFalse(text.contains("example.com"))
        assertNull(store.read(today).single().ai!!.prompt)
    }

    @Test fun detailedTraceKeepsOriginalAndDisplayedTextSeparateAndRedactsEchoedKey() {
        var original = ""
        val response = """{"choices":[{"message":{"content":"原文 $key。建议。"},"finish_reason":"stop"}]}"""
        val displayed = parseAiText(response) { original = it }
        val trace = aiTrace("今日预览", config, 123, true, key, "收入\n50元 $key", original, displayed)
        val store = LogStore(temp.root)
        store.append(Area.AI, Severity.INFO, "成功", trace, today.atStartOfDay())
        val row = store.read(today).single()
        assertFalse(row.asText().contains(key))
        assertFalse(temp.root.listFiles()!!.single().readText().contains(key))
        assertEquals("原文 ●。建议。", row.ai?.original)
        assertEquals("原文 ●。\n\n建议。", row.ai?.displayed)
        assertTrue(row.asText().contains("收入\n50元"))
        assertTrue(row.asText().contains("系统提示词"))
    }
}
