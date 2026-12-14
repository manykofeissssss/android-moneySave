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
data object ReminderSettingsDestination : AppDestination

@Serializable
data object DailyReportSettingsDestination : AppDestination

@Serializable
data object DailyReportHistoryDestination : AppDestination

@Serializable
data class DailyReportDocumentDestination(val date: String) : AppDestination

@Serializable
data object AppearanceSettingsDestination : AppDestination

@Serializable
data object AppUpdateSettingsDestination : AppDestination

@Serializable
data object CurrentFundsDestination : AppDestination

@Serializable
data class CategoryExpensesDestination(
    val category: String,
    val year: Int,
    val month: Int
) : AppDestination
