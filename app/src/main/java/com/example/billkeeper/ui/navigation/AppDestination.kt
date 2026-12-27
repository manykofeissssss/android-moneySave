package com.example.billkeeper.ui.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

sealed interface AppDestination : NavKey

@Serializable
data object HomeDestination : AppDestination

@Serializable
data object MoreFeaturesDestination : AppDestination

@Serializable
data object DailyLedgerDestination : AppDestination

@Serializable
data object LedgerSearchDestination : AppDestination

@Serializable
data object LedgerTrendDestination : AppDestination

@Serializable
data object RecurringEntriesDestination : AppDestination

@Serializable
data object DefaultNotesDestination : AppDestination

@Serializable
data object ReminderSettingsDestination : AppDestination

@Serializable
data object DailyReportSettingsDestination : AppDestination

@Serializable
data object DailyReportHistoryDestination : AppDestination

@Serializable
data class DailyReportDocumentDestination(val date: String) : AppDestination

@Serializable
data object MonthlyReportsDestination : AppDestination

@Serializable
data class MonthlyDocumentDestination(val month: String) : AppDestination

@Serializable
data object AppearanceSettingsDestination : AppDestination

@Serializable
data object AppUpdateSettingsDestination : AppDestination

@Serializable
data object FeedbackDestination : AppDestination

@Serializable
data object DeveloperDestination : AppDestination

@Serializable
data object PerformanceDestination : AppDestination

@Serializable
data class LogDestination(val aiOnly: Boolean) : AppDestination

@Serializable
data object CurrentFundsDestination : AppDestination

@Serializable
data class CategoryExpensesDestination(
    val category: String,
    val year: Int,
    val month: Int
) : AppDestination

// Exclude route arguments such as a user's category or report date from diagnostics.
internal val AppDestination.performanceName: String get() = when (this) {
    HomeDestination -> "首页"
    MoreFeaturesDestination -> "更多功能"
    DailyLedgerDestination -> "单日账单"
    LedgerSearchDestination -> "账单搜索"
    LedgerTrendDestination -> "收支趋势"
    RecurringEntriesDestination -> "周期记账"
    DefaultNotesDestination -> "默认备注"
    ReminderSettingsDestination -> "记账提醒"
    DailyReportSettingsDestination -> "简报推送"
    MonthlyReportsDestination -> "月度报告"
    is MonthlyDocumentDestination -> "月报详情"
    DailyReportHistoryDestination -> "往日报告"
    is DailyReportDocumentDestination -> "简报详情"
    AppearanceSettingsDestination -> "外观设置"
    AppUpdateSettingsDestination -> "版本更新"
    FeedbackDestination -> "改进建议"
    DeveloperDestination -> "开发者工具"
    PerformanceDestination -> "性能监测"
    is LogDestination -> if (aiOnly) "AI 调试" else "运行日志"
    CurrentFundsDestination -> "现有资金"
    is CategoryExpensesDestination -> "分类支出"
}
