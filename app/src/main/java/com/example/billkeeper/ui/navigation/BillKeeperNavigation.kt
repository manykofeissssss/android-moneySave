package com.example.billkeeper.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.example.billkeeper.background.AppearancePreferences
import com.example.billkeeper.background.AppearanceSettings
import com.example.billkeeper.background.BackgroundPreferences
import com.example.billkeeper.ui.background.BackgroundSettingsScreen
import com.example.billkeeper.ui.screen.AppUpdateSettingsScreen
import com.example.billkeeper.ui.screen.DailyLedgerScreen
import com.example.billkeeper.ui.screen.DailyReportSettingsScreen
import com.example.billkeeper.ui.screen.DailyReportHistoryScreen
import com.example.billkeeper.ui.screen.DailyReportDocumentScreen
import com.example.billkeeper.ui.screen.HomeScreen
import com.example.billkeeper.ui.screen.LedgerSearchScreen
import com.example.billkeeper.ui.screen.LedgerTrendScreen
import com.example.billkeeper.ui.screen.CurrentFundsScreen
import com.example.billkeeper.ui.screen.CategoryExpensesScreen
import com.example.billkeeper.ui.screen.MoreFeaturesScreen
import com.example.billkeeper.ui.screen.RecurringEntryScreen
import com.example.billkeeper.ui.screen.ReminderSettingsScreen
import com.example.billkeeper.ui.screen.label
import com.example.billkeeper.viewmodel.AppUpdateViewModel
import com.example.billkeeper.viewmodel.DailyLedgerViewModel
import com.example.billkeeper.viewmodel.DailyReportViewModel
import com.example.billkeeper.viewmodel.LedgerInsightsViewModel
import com.example.billkeeper.viewmodel.LedgerViewModel
import com.example.billkeeper.viewmodel.RecurringEntryViewModel
import kotlinx.coroutines.launch

@Composable
fun BillKeeperNavigation(
    ledgerViewModel: LedgerViewModel,
    recurringEntryViewModel: RecurringEntryViewModel,
    dailyLedgerViewModel: DailyLedgerViewModel,
    reportViewModel: DailyReportViewModel,
    insightsViewModel: LedgerInsightsViewModel,
    appearanceSettings: AppearanceSettings,
    appearancePreferences: AppearancePreferences,
    backgroundPreferences: BackgroundPreferences,
    darkTheme: Boolean,
    snackbarHostState: SnackbarHostState,
    onBackgroundChanged: () -> Unit
) {
    val backStack = rememberNavBackStack(HomeDestination)
    val updateViewModel: AppUpdateViewModel = viewModel()
    val scope = rememberCoroutineScope()
    val navigateBack = { if (backStack.size > 1) backStack.removeLastOrNull() }

    reportViewModel.requestedDate?.let { date ->
        LaunchedEffect(date) {
            val document = DailyReportDocumentDestination(date)
            if (backStack.lastOrNull() != document) backStack.add(document)
            reportViewModel.requestedDate = null
        }
    }

    NavDisplay(
        backStack = backStack,
        modifier = Modifier.fillMaxSize(),
        onBack = navigateBack,
        entryProvider = entryProvider {
            entry<HomeDestination> {
                HomeScreen(
                    vm = ledgerViewModel,
                    updateViewModel = updateViewModel,
                    snackbarHostState = snackbarHostState,
                    onOpenMoreFeatures = { backStack.add(MoreFeaturesDestination) },
                    onOpenCategoryExpenses = { category ->
                        backStack.add(
                            CategoryExpensesDestination(
                                category = category,
                                year = ledgerViewModel.selectedYear.value,
                                month = ledgerViewModel.selectedMonth.value + 1
                            )
                        )
                    }
                )
            }
            entry<MoreFeaturesDestination> {
                FeaturePageScaffold(
                    title = "更多功能",
                    onBack = navigateBack,
                    snackbarHostState = snackbarHostState
                ) {
                    MoreFeaturesScreen(
                        onOpenLedgerSearch = { backStack.add(LedgerSearchDestination) },
                        onOpenLedgerTrend = { backStack.add(LedgerTrendDestination) },
                        onOpenDailyLedger = { backStack.add(DailyLedgerDestination) },
                        onOpenRecurringEntries = { backStack.add(RecurringEntriesDestination) },
                        onOpenReminderSettings = { backStack.add(ReminderSettingsDestination) },
                        onOpenDailyReport = { backStack.add(DailyReportSettingsDestination) },
                        onOpenAppearanceSettings = { backStack.add(AppearanceSettingsDestination) },
                        updateFrequencyLabel = updateViewModel.frequency.label,
                        onOpenUpdateSettings = { backStack.add(AppUpdateSettingsDestination) },
                        onOpenCurrentFunds = { backStack.add(CurrentFundsDestination) }
                    )
                }
            }
            entry<LedgerSearchDestination> {
                FeaturePageScaffold(
                    title = "账单搜索",
                    onBack = navigateBack,
                    snackbarHostState = snackbarHostState
                ) {
                    LedgerSearchScreen(insightsViewModel)
                }
            }
            entry<LedgerTrendDestination> {
                FeaturePageScaffold(
                    title = "收支趋势",
                    onBack = navigateBack,
                    snackbarHostState = snackbarHostState
                ) {
                    LedgerTrendScreen(insightsViewModel)
                }
            }
            entry<DailyLedgerDestination> {
                FeaturePageScaffold(
                    title = "单日账单查询",
                    onBack = navigateBack,
                    snackbarHostState = snackbarHostState
                ) {
                    DailyLedgerScreen(dailyLedgerViewModel)
                }
            }
            entry<RecurringEntriesDestination> {
                FeaturePageScaffold(
                    title = "周期记账",
                    onBack = navigateBack,
                    snackbarHostState = snackbarHostState
                ) {
                    RecurringEntryScreen(recurringEntryViewModel)
                }
            }
            entry<ReminderSettingsDestination> {
                FeaturePageScaffold(
                    title = "记账提醒",
                    onBack = navigateBack,
                    snackbarHostState = snackbarHostState
                ) {
                    ReminderSettingsScreen()
                }
            }
            entry<DailyReportSettingsDestination> {
                FeaturePageScaffold("每日简报", navigateBack, snackbarHostState) {
                    DailyReportSettingsScreen(
                        onOpenHistory = { backStack.add(DailyReportHistoryDestination) }
                    )
                }
            }
            entry<DailyReportHistoryDestination> {
                FeaturePageScaffold("往日报告", navigateBack, snackbarHostState, "返回每日简报") {
                    val reports by reportViewModel.reports.collectAsStateWithLifecycle(initialValue = null)
                    reports?.let { loaded ->
                        DailyReportHistoryScreen(loaded) { date ->
                            backStack.add(DailyReportDocumentDestination(date))
                        }
                    }
                }
            }
            entry<DailyReportDocumentDestination> { destination ->
                FeaturePageScaffold("简报详情", navigateBack, snackbarHostState, "返回上一页") {
                    val document = remember(destination.date) { reportViewModel.document(destination.date) }
                    val result by document.collectAsStateWithLifecycle(initialValue = null)
                    result?.let { DailyReportDocumentScreen(it.report, it.aiReport) }
                }
            }
            entry<AppUpdateSettingsDestination> {
                FeaturePageScaffold("版本更新", navigateBack, snackbarHostState) {
                    AppUpdateSettingsScreen(
                        frequency = updateViewModel.frequency,
                        onSelect = updateViewModel::selectFrequency
                    )
                }
            }
            entry<AppearanceSettingsDestination> {
                FeaturePageScaffold(
                    title = "外观设置",
                    onBack = navigateBack,
                    snackbarHostState = snackbarHostState
                ) {
                    BackgroundSettingsScreen(
                        preferences = backgroundPreferences,
                        appearancePreferences = appearancePreferences,
                        settings = appearanceSettings,
                        darkTheme = darkTheme,
                        onBackgroundChanged = {
                            onBackgroundChanged()
                            scope.launch { snackbarHostState.showSnackbar("外观设置已应用") }
                        }
                    )
                }
            }
            entry<CurrentFundsDestination> {
                FeaturePageScaffold(
                    title = "现有资金",
                    onBack = navigateBack,
                    snackbarHostState = snackbarHostState
                ) {
                    CurrentFundsScreen(ledgerViewModel)
                }
            }
            entry<CategoryExpensesDestination> { destination ->
                FeaturePageScaffold(
                    title = "${destination.category}支出",
                    onBack = navigateBack,
                    snackbarHostState = snackbarHostState,
                    backContentDescription = "返回支出总览"
                ) {
                    CategoryExpensesScreen(
                        vm = ledgerViewModel,
                        category = destination.category,
                        year = destination.year,
                        month = destination.month
                    )
                }
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FeaturePageScaffold(
    title: String,
    onBack: () -> Unit,
    snackbarHostState: SnackbarHostState,
    backContentDescription: String = "返回更多功能",
    content: @Composable () -> Unit
) {
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text(title, style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = backContentDescription)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                    navigationIconContentColor = MaterialTheme.colorScheme.primary
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
            content()
        }
    }
}
