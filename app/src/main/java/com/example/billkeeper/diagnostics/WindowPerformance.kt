package com.example.billkeeper.diagnostics

import android.os.Debug
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.FrameMetrics
import android.view.View
import android.view.ViewTreeObserver
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun View.afterNextDraw(action: () -> Unit) {
    viewTreeObserver.addOnDrawListener(object : ViewTreeObserver.OnDrawListener {
        var drawn = false
        override fun onDraw() {
            if (drawn) return
            drawn = true
            post {
                if (viewTreeObserver.isAlive) viewTreeObserver.removeOnDrawListener(this)
                action()
            }
        }
    })
}

internal data class LivePerformance(
    val pss: Long, val heap: Long, val limit: Long,
    val frames: Long, val slow: Long, val longest: Long, val lag: Long
)

internal val livePerformance = MutableStateFlow<LivePerformance?>(null)

internal class PageTimer {
    private var pending: DebugLog.TraceToken? = null
    private var started = 0L

    fun begin() {
        pending = DebugLog.startTrace()
        started = System.nanoTime()
    }

    fun onDestination(view: View, label: String) {
        val token = pending ?: return
        pending = null
        val from = started
        view.afterNextDraw {
            if (from == started) DebugLog.metric(Metric(Kind.PAGE, elapsedMs(from), label,
                "从导航操作到切换后的首帧绘制，不含等待异步数据的时间"), token)
        }
    }
}

// Observe only this transition. Waiting for settle includes the gesture and animation.
internal suspend fun Window.measureTabChange(from: String, awaitTarget: suspend () -> String) {
    val token = DebugLog.startTrace() ?: return
    val started = System.nanoTime()
    var frames = 0L
    var slow = 0L
    var longest = 0L
    var dropped = 0
    val listener = Window.OnFrameMetricsAvailableListener { _, metrics, lost ->
        dropped += lost
        val nanos = metrics.getMetric(FrameMetrics.TOTAL_DURATION)
        if (nanos > 0) {
            val ms = (nanos + 999_999) / 1_000_000
            frames++
            if (ms > Kind.FRAME.limit) slow++
            longest = maxOf(longest, ms)
        }
    }
    val attached = runCatching {
        addOnFrameMetricsAvailableListener(listener, Handler(Looper.getMainLooper()))
    }.isSuccess
    val target = try {
        awaitTarget()
    } finally {
        if (attached) runCatching { removeOnFrameMetricsAvailableListener(listener) }
    }
    if (from == target) return
    val details = if (frames > 0) "慢帧 $slow / $frames 帧，最慢 $longest 毫秒，未采集 $dropped 帧"
        else "未采集到帧数据"
    DebugLog.metric(Metric(Kind.TAB, elapsedMs(started), "$from → $target",
        "从开始滚动到页面停稳，包含手势和动画\n$details", total = frames, slow = slow), token)
}

// Only an active foreground window collects samples. Do not emit a log per frame.
internal fun ComponentActivity.monitorPerformance() {
    lifecycleScope.launch {
        repeatOnLifecycle(Lifecycle.State.RESUMED) {
            DebugLog.mode.combine(DebugLog.revision) { _, _ -> DebugLog.startTrace() }
                .distinctUntilChanged()
                .collectLatest { token -> if (token != null) window.observeWindow(token) }
        }
    }
}

private suspend fun Window.observeWindow(token: DebugLog.TraceToken) = coroutineScope {
    val main = Handler(Looper.getMainLooper())
    val runtime = Runtime.getRuntime()
    val limit = runtime.maxMemory()
    var heapPeak = 0L
    var processPeak = 0L
    var pss = 0L
    var frames = 0L
    var slow = 0L
    var dropped = 0L
    var longest = 0L
    var lag = 0L
    var interval = SystemClock.uptimeMillis()

    fun snapshot() {
        val heap = runtime.totalMemory() - runtime.freeMemory()
        heapPeak = maxOf(heapPeak, heap)
        processPeak = maxOf(processPeak, pss)
        livePerformance.value = LivePerformance(pss, heap, limit, frames, slow, longest, lag)
    }

    fun flush() {
        val now = SystemClock.uptimeMillis()
        val span = "前台采样 ${(now - interval) / 1000} 秒"
        if (frames > 0) DebugLog.metric(Metric(Kind.FRAME, longest,
            detail = "$span\n慢帧 $slow / $frames 帧 · 未采集 $dropped 帧\n排除窗口首次绘制",
            total = frames, slow = slow), token)
        if (heapPeak > 0) DebugLog.metric(Metric(Kind.MEMORY, heapPeak,
            detail = "$span\n堆上限 ${Kind.MEMORY.format(limit)}", total = limit), token)
        if (processPeak > 0) DebugLog.metric(Metric(Kind.PSS, processPeak,
            detail = "$span\n进程实际占用估算，共享内存按比例分摊"), token)
        if (now - interval >= 1000) DebugLog.metric(Metric(Kind.BLOCK, lag,
            detail = "$span\n每秒检查一次主线程，记录最长调度延迟"), token)
        interval = now
        frames = 0
        slow = 0
        dropped = 0
        longest = 0
        processPeak = 0
        heapPeak = 0
        lag = 0
    }

    val listener = Window.OnFrameMetricsAvailableListener { _, metrics, lost ->
        dropped += lost
        val nanos = metrics.getMetric(FrameMetrics.TOTAL_DURATION)
        if (nanos > 0 && metrics.getMetric(FrameMetrics.FIRST_DRAW_FRAME) != 1L) {
            frames++
            val ms = (nanos + 999_999L) / 1_000_000L
            if (ms > Kind.FRAME.limit) slow++
            longest = maxOf(longest, ms)
        }
    }
    val attached = runCatching { addOnFrameMetricsAvailableListener(listener, main) }.isSuccess
    launch {
        while (true) {
            pss = withContext(Dispatchers.IO) { runCatching { Debug.getPss() * 1024L }.getOrDefault(0L) }
            delay(5000)
        }
    }
    try {
        snapshot()
        while (true) {
            val due = SystemClock.uptimeMillis() + 1000L
            delay(1000)
            lag = maxOf(lag, SystemClock.uptimeMillis() - due)
            snapshot()
            if (SystemClock.uptimeMillis() - interval >= 30_000) flush()
        }
    } finally {
        if (attached) runCatching { removeOnFrameMetricsAvailableListener(listener) }
        flush()
        livePerformance.value = null
    }
}
