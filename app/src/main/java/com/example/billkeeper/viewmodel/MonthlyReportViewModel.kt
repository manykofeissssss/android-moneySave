package com.example.billkeeper.viewmodel

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.billkeeper.BillKeeperApplication
import com.example.billkeeper.data.model.centsToYuanText
import com.example.billkeeper.data.model.isValidYuanInput
import com.example.billkeeper.data.model.parseYuanToCents
import com.example.billkeeper.data.repository.*
import com.example.billkeeper.diagnostics.Area
import com.example.billkeeper.diagnostics.DebugLog
import com.example.billkeeper.domain.report.MonthlyOptions
import java.time.YearMonth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

internal fun shouldOfferMonth(current: YearMonth, lastPrompt: String?): Boolean {
    val last = lastPrompt?.let { runCatching { YearMonth.parse(it) }.getOrNull() }
    return last == null || current.minusMonths(1) > last
}

internal class MonthlyReportViewModel(app: Application) : AndroidViewModel(app) {
    private val reports = (app as BillKeeperApplication).monthlyReports
    private val prefs = app.getSharedPreferences("monthly_reports", Context.MODE_PRIVATE)
    private val ai = AiPreferences(app)
    private val minimum = MutableStateFlow(prefs.getLong("minimum", 5000L))
    var amount by mutableStateOf(centsToYuanText(minimum.value).removeSuffix(".00"))
        private set
    val validAmount get() = parseYuanToCents(amount, allowZero = true) != null
    var notes by mutableStateOf(prefs.getBoolean("notes", false))
        private set
    var aiEnabled by mutableStateOf(ai.config().enabled)
        private set
    var offer by mutableStateOf<MonthChoice?>(null)
        private set
    var checking by mutableStateOf(false)
        private set
    private var checked: YearMonth? = null
    private val busy = mutableStateMapOf<YearMonth, Boolean>()
    private val errors = mutableStateMapOf<YearMonth, String>()

    fun choices() = reports.choices(minimum)
    fun document(month: YearMonth) = reports.observe(month)
    fun isBusy(month: YearMonth) = busy[month] == true
    fun message(month: YearMonth) = errors[month]
    fun refreshSettings() {
        aiEnabled = ai.config().enabled
        if (!validAmount) amount = centsToYuanText(minimum.value).removeSuffix(".00")
    }

    fun editAmount(text: String) {
        if (!isValidYuanInput(text) || text.length > 20) return
        amount = text
        parseYuanToCents(text, allowZero = true)?.let {
            prefs.edit().putLong("minimum", it).apply()
            minimum.value = it
        }
    }

    fun allowNotes(enabled: Boolean) {
        prefs.edit().putBoolean("notes", enabled).apply()
        notes = enabled
    }

    fun checkOnHome() {
        refreshSettings()
        val current = YearMonth.now()
        if (checked == current || checking) return
        checked = current
        offer = null
        if (!shouldOfferMonth(current, prefs.getString("last_prompt", null))) return
        checking = true
        viewModelScope.launch {
            try {
                val choice = reports.prompt(current, minimum.value)
                if (YearMonth.now() == current) {
                    if (choice == null) markShown(current.minusMonths(1))
                    offer = choice
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                checked = null
                DebugLog.warn(Area.REPORT, "读取上月账单失败，稍后再试")
            } finally { checking = false }
        }
    }

    fun markShown(month: YearMonth) {
        prefs.edit().putString("last_prompt", month.toString()).apply()
    }

    fun dismissOffer() {
        offer?.let { markShown(it.month) }
        offer = null
    }

    // Only UI actions enter this method. Merely opening a document never starts a request.
    fun obtain(month: YearMonth, retry: Boolean = false) {
        if (isBusy(month)) return
        val config = ai.config()
        val options = MonthlyOptions(minimum.value, notes)
        busy[month] = true
        errors.remove(month)
        viewModelScope.launch {
            try {
                val generate: suspend (String, String) -> String = { input, style ->
                    check(config.enabled && ai.config() == config && (!options.notes || notes)) {
                        "AI 设置已变化，请确认设置后重试。"
                    }
                    AiSummaryClient(ai).generate(config.copy(style = style), input, "月度报告", monthly = true)
                }
                if (retry) {
                    reports.retry(month, options.notes, generate)
                } else {
                    reports.obtain(month, options, config.style.takeIf { config.enabled }, generate = generate)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errors[month] = when (e) {
                    is MonthlyInputTooLong -> "月报输入超过 32000 字符。请提高最低金额或关闭备注后重新获取，尚未保存或发送。"
                    is MonthUnavailable -> "只能获取已结束且存在收支的月份。"
                    is IllegalStateException -> when {
                        e.message?.startsWith("原快照包含备注") == true -> "原快照包含备注，请先在月度报告设置中允许发送备注。"
                        !config.enabled -> "请先在简报推送中启用 AI 总结。"
                        else -> "未能完成解读，请检查网络、密钥和模型设置。"
                    }
                    else -> "处理失败，请检查网络和存储空间后重试。"
                }
            } finally {
                busy.remove(month)
            }
        }
    }
}
