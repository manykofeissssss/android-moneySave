package com.example.billkeeper.ui.screen

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.runtime.snapshotFlow
import com.example.billkeeper.diagnostics.measureTabChange
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.billkeeper.data.local.entity.BillItem
import com.example.billkeeper.data.local.entity.IncomeItem
import com.example.billkeeper.ui.shared.BottomSummaryItem
import com.example.billkeeper.ui.shared.EditBillDialog
import com.example.billkeeper.ui.shared.EditIncomeDialog
import com.example.billkeeper.ui.theme.ledgerAmountColor
import com.example.billkeeper.viewmodel.AppUpdateViewModel
import com.example.billkeeper.viewmodel.LedgerViewModel
import com.example.billkeeper.viewmodel.MonthlyReportViewModel
import java.time.YearMonth
import kotlinx.coroutines.launch

@Composable
internal fun HomeScreen(
    vm: LedgerViewModel,
    updateViewModel: AppUpdateViewModel,
    monthlyViewModel: MonthlyReportViewModel,
    allowMonthPrompt: Boolean,
    onOpenMonth: (YearMonth?) -> Unit,
    snackbarHostState: SnackbarHostState,
    onOpenMoreFeatures: () -> Unit,
    onOpenCategoryExpenses: (String) -> Unit
) {
    val tabs = remember { listOf("支出总览", "记录支出", "录入收入") }
    val pagerState = rememberPagerState { tabs.size }
    val coroutineScope = rememberCoroutineScope()
    val monthly by vm.monthlyUiState.collectAsStateWithLifecycle()
    val window = LocalActivity.current?.window
    LaunchedEffect(window, pagerState) {
        if (window == null) return@LaunchedEffect
        val scrolling = snapshotFlow { pagerState.isScrollInProgress }
        scrolling.collect { moving ->
            if (moving) {
                window.measureTabChange(tabs[pagerState.settledPage]) {
                    scrolling.first { !it }
                    tabs[pagerState.settledPage]
                }
            }
        }
    }
    var billToEdit by remember { mutableStateOf<BillItem?>(null) }
    var incomeToEdit by remember { mutableStateOf<IncomeItem?>(null) }
    var quickEntry by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme

    val focus = LocalFocusManager.current
    LaunchedEffect(pagerState.currentPage) { focus.clearFocus() }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            Surface(color = colors.surface) {
                Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
                    LedgerHeader(
                        monthly.monthLabel, vm::goToPreviousMonth, vm::goToNextMonth,
                        vm::jumpToCurrentMonth, onOpenMoreFeatures
                    )
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth().selectableGroup()) {
                            tabs.forEachIndexed { index, title ->
                                val selected = pagerState.currentPage == index
                                Tab(
                                    selected = selected,
                                    onClick = { coroutineScope.launch { pagerState.animateScrollToPage(index) } },
                                    selectedContentColor = colors.primary,
                                    unselectedContentColor = colors.onSurfaceVariant,
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Text(
                                        title,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        fontSize = 15.sp,
                                        modifier = Modifier.padding(vertical = 10.dp)
                                    )
                                }
                            }
                        }
                        val tabWidth = maxWidth / tabs.size
                        Box(
                            Modifier.align(Alignment.BottomStart)
                                .offset {
                                    val center = pagerState.currentPage + pagerState.currentPageOffsetFraction + 0.5f
                                    androidx.compose.ui.unit.IntOffset((tabWidth * center - 15.dp).roundToPx(), 0)
                                }
                                .size(30.dp, 3.dp)
                                .background(colors.primary, RoundedCornerShape(2.dp))
                        )
                    }
                }
            }
        },
        bottomBar = {
            if (pagerState.currentPage == 0) {
                Box(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Button(
                        onClick = { quickEntry = true },
                        modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth().heightIn(min = 52.dp),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Icon(Icons.Outlined.EditNote, contentDescription = null, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("快速记一笔", fontSize = 16.sp)
                    }
                }
            } else if (WindowInsets.ime.getBottom(LocalDensity.current) == 0) {
                Surface(color = colors.surface) {
                    Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 12.dp)) {
                        val balance = monthly.totalIncomeCents - monthly.totalExpenseCents
                        BottomSummaryItem("本月收入", monthly.totalIncomeCents, colors.primary)
                        BottomSummaryItem("本月支出", monthly.totalExpenseCents, colors.onSurface)
                        BottomSummaryItem("本月结余", balance, ledgerAmountColor(balance >= 0))
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        HorizontalPager(
            beyondViewportPageCount = 1,
            state = pagerState,
            key = { it },
            modifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()
        ) { page ->
            when (page) {
                0 -> ExpenseSummaryTab(vm, onOpenCategoryExpenses)
                1 -> ImportBillTab(vm, onEditBill = { billToEdit = it }, onDeleteBill = vm::deleteBill)
                2 -> AddIncomeTab(vm, onEditIncome = { incomeToEdit = it }, onDeleteIncome = vm::deleteIncome)
            }
        }
    }

    val free = !quickEntry && billToEdit == null && incomeToEdit == null
    if (allowMonthPrompt) {
        MonthlyPrompt(monthlyViewModel, free, onOpenMonth)
    }
    AppUpdatePrompt(
        vm = updateViewModel,
        canShowDialog = allowMonthPrompt && pagerState.currentPage == 0 && free &&
            !monthlyViewModel.checking && monthlyViewModel.offer == null
    )

    if (quickEntry) QuickEntrySheet(vm) { quickEntry = false }

    billToEdit?.let { bill ->
        EditBillDialog(
            bill = bill,
            onSave = {
                vm.updateBill(it)
                billToEdit = null
            },
            onDismiss = { billToEdit = null }
        )
    }
    incomeToEdit?.let { income ->
        EditIncomeDialog(
            income = income,
            onSave = {
                vm.updateIncome(it)
                incomeToEdit = null
            },
            onDismiss = { incomeToEdit = null }
        )
    }
}

@Composable
private fun LedgerHeader(
    monthLabel: String,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onCurrentMonth: () -> Unit,
    onOpenMoreFeatures: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val scale = LocalDensity.current.fontScale
        val compact = maxWidth < 365.dp || scale > 1.15f
        val iconOnly = maxWidth < (132 + 144 * scale).dp
        val now = YearMonth.now()
        val currentMonth = monthLabel == "${now.year}年${now.monthValue}月"
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(start = if (compact) 12.dp else 18.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                if (!compact || iconOnly) {
                    Icon(
                        Icons.Outlined.AutoStories, contentDescription = if (iconOnly) "小小账本" else null,
                        tint = colors.primary, modifier = Modifier.size(25.dp)
                    )
                    Spacer(Modifier.width(7.dp))
                }
                if (!iconOnly) {
                    Text("小小账本", fontWeight = FontWeight.Bold, fontSize = if (compact) 16.sp else 20.sp)
                }
            }
            IconButton(onClick = onPreviousMonth, modifier = Modifier.width(if (compact) 34.dp else 40.dp)) {
                Icon(Icons.Default.ChevronLeft, contentDescription = "上月", tint = colors.onSurfaceVariant)
            }
            Column(
                Modifier.heightIn(min = 48.dp)
                    .semantics { contentDescription = "$monthLabel，回到本月" }
                    .clickable(onClickLabel = "回到本月", onClick = onCurrentMonth),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(monthLabel, fontSize = if (compact) 13.sp else 15.sp, fontWeight = FontWeight.Medium, color = colors.primary)
                if (!currentMonth) {
                    Text("回到本月", fontSize = 11.sp, lineHeight = 14.sp, color = colors.onSurfaceVariant)
                }
            }
            IconButton(onClick = onNextMonth, modifier = Modifier.width(if (compact) 34.dp else 40.dp)) {
                Icon(Icons.Default.ChevronRight, contentDescription = "下月", tint = colors.onSurfaceVariant)
            }
            IconButton(onClick = onOpenMoreFeatures) {
                Icon(Icons.Outlined.GridView, contentDescription = "更多功能", modifier = Modifier.size(23.dp))
            }
        }
    }
}
