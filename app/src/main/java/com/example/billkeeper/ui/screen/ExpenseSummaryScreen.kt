package com.example.billkeeper.ui.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PieChartOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.billkeeper.data.model.centsToYuanText
import com.example.billkeeper.data.model.formatCurrency
import com.example.billkeeper.data.model.isValidYuanInput
import com.example.billkeeper.data.model.parseYuanToCents
import com.example.billkeeper.ui.shared.BillRow
import com.example.billkeeper.ui.shared.CategoryRow
import com.example.billkeeper.ui.shared.LedgerEntryForm
import com.example.billkeeper.ui.shared.PocketBook
import com.example.billkeeper.ui.theme.EXPENSE_CATEGORIES
import com.example.billkeeper.ui.theme.INCOME_SOURCES
import com.example.billkeeper.ui.theme.LedgerIcon
import com.example.billkeeper.ui.theme.LedgerPanel
import com.example.billkeeper.viewmodel.BudgetProgressUi
import com.example.billkeeper.viewmodel.CategoryExpensesUiState
import com.example.billkeeper.viewmodel.LedgerViewModel
import com.example.billkeeper.viewmodel.MonthlyUiState
import kotlin.math.abs

@Composable
fun ExpenseSummaryTab(vm: LedgerViewModel, onOpenCategoryExpenses: (String) -> Unit) {
    val uiState by vm.monthlyUiState.collectAsStateWithLifecycle()
    val budgetProgress by vm.monthlyBudgetProgress.collectAsStateWithLifecycle()
    var showBudgetEditor by rememberSaveable { mutableStateOf(false) }
    var budgetToDelete by rememberSaveable { mutableStateOf<String?>(null) }
    var categorySummaryExpanded by rememberSaveable { mutableStateOf(true) }
    val remainingFundsCents by vm.remainingFundsCents.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { MonthOverview(uiState, remainingFundsCents) }
        item {
            BudgetOverviewSection(
                items = budgetProgress,
                onAddBudget = { showBudgetEditor = true },
                onCarryOverBudgets = vm::carryOverBudgets,
                onDeleteBudget = { budgetToDelete = it }
            )
        }
        item {
            LedgerPanel {
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { categorySummaryExpanded = !categorySummaryExpanded }
                        .padding(horizontal = 16.dp).heightIn(min = 58.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("分类汇总", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    if (uiState.categorySummary.isNotEmpty()) {
                        Text("${uiState.categorySummary.size} 类", color = colors.onSurfaceVariant, fontSize = 13.sp)
                        Spacer(Modifier.width(4.dp))
                    }
                    Icon(
                        if (categorySummaryExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (categorySummaryExpanded) "收起分类汇总" else "展开分类汇总",
                        tint = colors.onSurfaceVariant
                    )
                }
                if (categorySummaryExpanded) {
                    if (uiState.categorySummary.isEmpty()) {
                        Row(
                            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 20.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LedgerIcon(Icons.Outlined.PieChartOutline)
                            Spacer(Modifier.width(12.dp))
                            Text("本月暂无支出记录", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                        }
                    } else {
                        uiState.categorySummary.forEachIndexed { index, cat ->
                            if (index > 0) HorizontalDivider(Modifier.padding(start = 64.dp, end = 16.dp))
                            CategoryRow(cat, onClick = { onOpenCategoryExpenses(cat.category) })
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                }
            }
        }
    }

    if (showBudgetEditor) {
        BudgetEditorDialog(
            onSave = vm::setBudget,
            onDismiss = { showBudgetEditor = false }
        )
    }
    budgetToDelete?.let { category ->
        DeleteBudgetConfirmationDialog(
            category = category,
            onConfirm = {
                vm.deleteBudget(category)
                budgetToDelete = null
            },
            onDismiss = { budgetToDelete = null }
        )
    }
}

@Composable
private fun MonthOverview(state: MonthlyUiState, funds: Long) {
    val colors = MaterialTheme.colorScheme
    val balance = state.totalIncomeCents - state.totalExpenseCents
    val amount = centsToYuanText(state.totalExpenseCents)
    LedgerPanel {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 18.dp)) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val drawBook = maxWidth >= 286.dp && amount.length <= 8 && LocalDensity.current.fontScale <= 1.15f
                if (drawBook) {
                    PocketBook(Modifier.align(Alignment.CenterEnd).size(104.dp, 88.dp))
                }
                Column(Modifier.padding(end = if (drawBook) 106.dp else 0.dp)) {
                    Text(
                        "本月支出  ·  ${state.bills.size} 笔",
                        style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    val font = when {
                        amount.length > 15 -> 22
                        amount.length > 9 -> 30
                        else -> 39
                    }
                    Text(
                        buildAnnotatedString {
                            withStyle(SpanStyle(fontSize = (font * 0.61).sp)) { append("¥ ") }
                            append(amount.substringBefore('.'))
                            withStyle(SpanStyle(fontSize = (font * 0.71).sp)) { append("." + amount.substringAfter('.')) }
                        },
                        color = colors.onSurface, fontSize = font.sp, fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.7).sp, lineHeight = (font + 8).sp
                    )
                    if (state.prevMonthExpenseCents > 0) {
                        val diff = state.totalExpenseCents - state.prevMonthExpenseCents
                        val percent = "%.1f%%".format(abs(diff.toDouble()) / state.prevMonthExpenseCents * 100)
                        val direction = if (diff > 0) "多" else "少"
                        Text(
                            if (diff == 0L) "与上月持平" else "较上月$direction ${formatCurrency(abs(diff))}  ·  $percent",
                            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 16.dp))
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val longest = maxOf(
                    formatCurrency(state.totalIncomeCents).length,
                    formatCurrency(balance).length,
                    formatCurrency(funds).length
                )
                val stack = maxWidth < (16 + maxOf(230, longest * 27) * LocalDensity.current.fontScale).dp
                val balanceColor = if (balance < 0) colors.error else colors.onSurface
                val fundsColor = if (funds < 0) colors.error else colors.onSurface
                if (stack) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        MonthLine("本月收入", state.totalIncomeCents, colors.primary)
                        MonthLine("本月结余", balance, balanceColor)
                        MonthLine("资金剩余", funds, fundsColor)
                    }
                } else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MonthValue("本月收入", state.totalIncomeCents, colors.primary)
                        MonthValue("本月结余", balance, balanceColor)
                        MonthValue("资金剩余", funds, fundsColor)
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthLine(label: String, cents: Long, color: Color) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(8.dp))
        Text(
            formatCurrency(cents), modifier = Modifier.weight(1f), color = color,
            fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.End
        )
    }
}

@Composable
private fun RowScope.MonthValue(label: String, cents: Long, color: Color) {
    Column(Modifier.weight(1f)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val value = formatCurrency(cents)
        Text(
            value, color = color, fontWeight = FontWeight.SemiBold,
            fontSize = when {
                value.length > 10 -> 12.sp
                value.length > 8 -> 14.sp
                else -> 16.sp
            },
            modifier = Modifier.padding(top = 3.dp)
        )
    }
}

@Composable
fun CategoryExpensesScreen(vm: LedgerViewModel, category: String, year: Int, month: Int) {
    val expensesFlow = remember(vm, category, year, month) {
        vm.observeCategoryExpenses(category, year, month)
    }
    val uiState by expensesFlow.collectAsStateWithLifecycle<CategoryExpensesUiState?>(initialValue = null)
    val state = uiState
    val colors = MaterialTheme.colorScheme
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp)
    ) {
        if (state == null) {
            item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        } else {
            item {
                LedgerPanel(Modifier.padding(bottom = 14.dp)) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("${year}年${month}月  ·  ${category}支出合计", color = colors.onSurfaceVariant)
                        Text(
                            formatCurrency(state.totalExpenseCents), style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.SemiBold, color = colors.onSurface
                        )
                        Text(
                            if (state.bills.isEmpty()) "该月暂无此类支出" else "共 ${state.entryCount} 笔",
                            style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant
                        )
                    }
                }
            }
            itemsIndexed(state.bills, key = { _, bill -> bill.id }) { index, bill ->
                BillRow(bill, first = index == 0, last = index == state.bills.lastIndex)
            }
        }
    }
}

@Composable
private fun BudgetOverviewSection(
    items: List<BudgetProgressUi>,
    onAddBudget: () -> Unit,
    onCarryOverBudgets: () -> Unit,
    onDeleteBudget: (String) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    LedgerPanel {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp).heightIn(min = 58.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("分类预算", style = MaterialTheme.typography.titleMedium)
            if (items.isNotEmpty()) {
                Text(
                    "${items.size} 项", modifier = Modifier.padding(start = 8.dp),
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant
                )
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onAddBudget) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(3.dp))
                Text("设置预算", fontSize = 14.sp)
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (items.isEmpty()) {
                LedgerIcon(Icons.Outlined.AccountBalanceWallet)
                Spacer(Modifier.width(12.dp))
            }
            Text(
                if (items.isEmpty()) "本月暂无预算" else "仅补齐未设置的分类",
                modifier = Modifier.weight(1f),
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium
            )
            TextButton(onClick = onCarryOverBudgets) {
                Text("沿用上月预算", fontSize = 14.sp)
            }
        }
        items.forEach { item ->
            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
            BudgetProgressRow(item, onDelete = { onDeleteBudget(item.category) })
        }
    }
}

@Composable
private fun BudgetProgressRow(item: BudgetProgressUi, onDelete: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val status = if (item.isOverBudget) colors.error else colors.primary
    Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(item.category, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Text(
                "${formatCurrency(item.spentCents)} / ${formatCurrency(item.limitCents)}",
                color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.widthIn(max = 184.dp)
            )
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Outlined.DeleteOutline, contentDescription = "删除${item.category}预算",
                    tint = colors.onSurfaceVariant, modifier = Modifier.size(19.dp)
                )
            }
        }
        LinearProgressIndicator(
            progress = { item.progress.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(5.dp),
            color = status, trackColor = colors.surfaceVariant, drawStopIndicator = {}
        )
        Text(
            text = if (item.isOverBudget) "已超支 ${formatCurrency(-item.remainingCents)}"
                else "剩余 ${formatCurrency(item.remainingCents)}",
            color = status, style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 7.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BudgetEditorDialog(
    onSave: (category: String, limitCents: Long) -> Unit,
    onDismiss: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var selectedCategory by rememberSaveable {
        mutableStateOf(EXPENSE_CATEGORIES.first())
    }
    var amountText by rememberSaveable { mutableStateOf("") }
    var amountError by rememberSaveable { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("设置分类预算") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ExposedDropdownMenuBox(
                    expanded = expanded,
                    onExpandedChange = { expanded = !expanded }
                ) {
                    OutlinedTextField(
                        shape = MaterialTheme.shapes.small,
                        value = selectedCategory,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("支出分类") },
                        trailingIcon = {
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded)
                        },
                        modifier = Modifier
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )

                    ExposedDropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false }
                    ) {
                        EXPENSE_CATEGORIES.forEach { category ->
                            DropdownMenuItem(
                                text = { Text(category) },
                                onClick = {
                                    selectedCategory = category
                                    expanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    shape = MaterialTheme.shapes.small,
                    value = amountText,
                    onValueChange = {
                        if (isValidYuanInput(it)) {
                            amountText = it
                            amountError = null
                        }
                    },
                    label = { Text("每月预算") },
                    leadingIcon = { Text("¥") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    isError = amountError != null,
                    supportingText = amountError?.let { message -> { Text(message) } },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val cents = parseYuanToCents(amountText)
                    if (cents == null) {
                        amountError = "请输入大于 0 的有效金额"
                    } else {
                        onSave(selectedCategory, cents)
                        onDismiss()
                    }
                }
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}

@Composable
private fun DeleteBudgetConfirmationDialog(
    category: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("删除预算") },
        text = { Text("确定删除本月“$category”分类的预算吗？") },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("删除", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QuickEntrySheet(
    vm: LedgerViewModel,
    onDismiss: () -> Unit
) {
    var selectedType by remember { mutableIntStateOf(0) }
    val entryTypes = listOf("支出", "收入")
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("快速记一笔", fontWeight = FontWeight.Bold, fontSize = 20.sp)

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                entryTypes.forEachIndexed { index, label ->
                    SegmentedButton(
                        selected = selectedType == index,
                        onClick = { selectedType = index },
                        shape = SegmentedButtonDefaults.itemShape(index, entryTypes.size),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(label)
                    }
                }
            }

            if (selectedType == 0) {
                LedgerEntryForm(
                    title = "今日支出",
                    optionLabel = "类别",
                    options = EXPENSE_CATEGORIES,
                    actionColor = MaterialTheme.colorScheme.primary,
                    allowDateSelection = false,
                    showTitle = false,
                    onSubmit = { category, amountCents, note, date ->
                        vm.addBill(category, amountCents, note, date)
                        onDismiss()
                    }
                )
            } else {
                LedgerEntryForm(
                    title = "今日收入",
                    optionLabel = "来源",
                    options = INCOME_SOURCES,
                    actionColor = MaterialTheme.colorScheme.primary,
                    allowDateSelection = false,
                    showTitle = false,
                    onSubmit = { source, amountCents, note, date ->
                        vm.addIncome(source, amountCents, note, date)
                        onDismiss()
                    }
                )
            }
        }
    }
}
