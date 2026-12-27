package com.example.billkeeper.diagnostics

import com.example.billkeeper.BuildConfig
import java.io.File
import java.time.LocalDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class LogMode {
    OFF, PAUSED, BASIC, DETAIL;
    val recording get() = this == BASIC || this == DETAIL
}

internal object DebugLog {
    private val dispatcher = Dispatchers.IO.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val current = MutableStateFlow(LogMode.OFF)
    val mode = current.asStateFlow()
    private val changes = MutableStateFlow(0L)
    val revision = changes.asStateFlow()
    private lateinit var store: LogStore
    private lateinit var flag: File
    private lateinit var anomalyFlag: File
    private val onlyAbnormal = MutableStateFlow(false)
    val anomaliesOnly = onlyAbnormal.asStateFlow()
    @Volatile private var generation = 0L

    fun initialize(root: File) {
        store = LogStore(File(root, "developer-logs"))
        flag = File(root, "developer-mode")
        anomalyFlag = File(root, "performance-anomalies-only")
        onlyAbnormal.value = anomalyFlag.exists()
        current.value = if (!flag.isFile) LogMode.OFF
            else runCatching { LogMode.valueOf(flag.readText()) }.getOrDefault(LogMode.OFF)
        if (current.value == LogMode.PAUSED) scope.launch { runCatching { store.size() } }
        info(Area.APP, "启动小小账本 v${BuildConfig.VERSION_NAME}")
    }

    suspend fun configure(value: LogMode) = withContext(dispatcher) {
        // A partial settings write must never opt a user into detailed recording.
        if (value == LogMode.OFF) {
            store.clear()
            anomalyFlag.delete()
            onlyAbnormal.value = false
        }
        flag.writeText(value.name)
        generation++
        current.value = value
        changes.value++
        if (value.recording) info(Area.APP, if (value == LogMode.DETAIL) "开启详细日志" else "开启普通日志")
    }

    suspend fun clear() = withContext(dispatcher) {
        generation++
        store.clear()
        changes.value++
    }

    suspend fun size() = withContext(dispatcher) { store.size() }

    suspend fun setAnomaliesOnly(enabled: Boolean) = withContext(dispatcher) {
        if (current.value == LogMode.OFF) return@withContext
        if (enabled) anomalyFlag.writeText("1")
        else if (anomalyFlag.exists()) check(anomalyFlag.delete())
        onlyAbnormal.value = enabled
    }

    fun metric(sample: Metric, token: TraceToken? = startTrace()) {
        if (token == null || token.generation != generation || onlyAbnormal.value && !sample.abnormal) return
        val level = when {
            sample.failed -> Severity.ERROR
            sample.abnormal -> Severity.WARN
            else -> Severity.INFO
        }
        val text = "${sample.name} · ${sample.kind.format(sample.value)} · ${sample.status}"
        record(Area.PERF, level, text, token = token.generation, metric = sample)
    }

    suspend fun read() = withContext(dispatcher) {
        if (current.value == LogMode.OFF) emptyList() else store.read()
    }

    fun info(area: Area, message: String) = record(area, Severity.INFO, message)
    fun warn(area: Area, message: String) = record(area, Severity.WARN, message)
    fun error(area: Area, message: String) = record(area, Severity.ERROR, message)
    fun debug(area: Area, message: String) = record(area, Severity.DEBUG, message)

    // Switching mode or clearing logs invalidates any AI request still in flight.
    data class TraceToken(val generation: Long, val detailed: Boolean)
    fun startTrace(): TraceToken? {
        val id = generation
        val mode = current.value
        return if (mode.recording) TraceToken(id, mode == LogMode.DETAIL) else null
    }

    fun finishTrace(token: TraceToken?, level: Severity, message: String, trace: (Boolean) -> AiTrace) {
        if (token == null || token.generation != generation || !current.value.recording) return
        val details = token.detailed && current.value == LogMode.DETAIL
        val result = trace(details)
        record(Area.AI, level, message, result, token.generation)
        metric(Metric(Kind.AI, result.durationMs, detail = message, failed = level == Severity.ERROR), token)
    }

    private fun record(
        area: Area, level: Severity, message: String, ai: AiTrace? = null, token: Long = generation,
        metric: Metric? = null
    ) {
        if (!current.value.recording || level == Severity.DEBUG && current.value != LogMode.DETAIL) return
        val time = LocalDateTime.now()
        scope.launch {
            if (token != generation || !current.value.recording) return@launch
            if (metric != null && onlyAbnormal.value && !metric.abnormal) return@launch
            runCatching { store.append(area, level, message, ai, time, metric) }
                .onSuccess { changes.value++ }
        }
    }
}
