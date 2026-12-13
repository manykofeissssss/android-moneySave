package com.example.billkeeper.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.mapSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.billkeeper.data.model.formatCurrency
import com.example.billkeeper.data.model.isValidYuanInput
import com.example.billkeeper.ui.shared.BottomSummaryItem
import com.example.billkeeper.ui.theme.EXPENSE_CATEGORIES
import com.example.billkeeper.ui.theme.INCOME_SOURCES
import com.example.billkeeper.ui.theme.LedgerIcon
import com.example.billkeeper.ui.theme.LedgerPanel
import com.example.billkeeper.viewmodel.LedgerInsightsViewModel
import com.example.billkeeper.viewmodel.LedgerSearchFilter
import com.example.billkeeper.viewmodel.LedgerSearchResult
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

private val SearchFilterSaver = mapSaver<LedgerSearchFilter>(
    save = {
        mapOf(
            "keyword" to it.keyword, "isIncome" to it.isIncome, "category" to it.category,
            "start" to it.startDate?.toEpochDay(), "end" to it.endDate?.toEpochDay(),
            "min" to it.minAmount, "max" to it.maxAmount
        )
    },
    restore = {
        LedgerSearchFilter(
            keyword = it["keyword"] as String,
            isIncome = it["isIncome"] as Boolean?,
            category = it["category"] as String?,
            startDate = (it["start"] as Long?)?.let(LocalDate::ofEpochDay),
            endDate = (it["end"] as Long?)?.let(LocalDate::ofEpochDay),
            minAmount = it["min"] as String,
            maxAmount = it["max"] as String
        )
    }
)

@Composable
fun LedgerSearchScreen(viewModel: LedgerInsightsViewModel) {
    var filter by rememberSaveable(stateSaver = SearchFilterSaver) { mutableStateOf(LedgerSearchFilter()) }
    var showFilters by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        LedgerPanel(Modifier.padding(vertical = 16.dp)) {
            Row(Modifier.fillMaxWidth().padding(end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                TextField(
                    value = filter.keyword,
                    onValueChange = { filter = filter.copy(keyword = it) },
                    singleLine = true,
                    placeholder = { Text("备注、分类或来源") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    trailingIcon = if (filter.keyword.isEmpty()) null else {
                        {
                            IconButton(onClick = { filter = filter.copy(keyword = "") }) {
                                Icon(Icons.Outlined.Close, contentDescription = "清空关键词")
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = colors.surface,
                        unfocusedContainerColor = colors.surface,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    ),
                    modifier = Modifier.weight(1f)
                )
                VerticalDivider(Modifier.height(22.dp))
                TextButton(onClick = {
                    focus.clearFocus()
                    showFilters = true
                }) {
                    Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("筛选")
                }
            }
            val summary = filter.summary()
            if (summary.isNotEmpty()) {
                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        summary,
                        modifier = Modifier.weight(1f).padding(vertical = 8.dp),
                        color = colors.primary,
                        style = MaterialTheme.typography.bodySmall
                    )
                    TextButton(onClick = { filter = LedgerSearchFilter(keyword = filter.keyword) }) { Text("清除筛选") }
                }
            }
        }

        // 只重置查询结果和滚动位置，输入框保留焦点。
        key(filter) {
            val results = remember(viewModel, filter) { viewModel.search(filter) }
            val result by results.collectAsStateWithLifecycle(initialValue = null)
            SearchResults(
                result = result,
                searching = filter != LedgerSearchFilter(),
                onReset = { filter = LedgerSearchFilter() }
            )
        }
    }

    if (showFilters) {
        SearchFiltersSheet(
            initial = filter,
            onDismiss = { showFilters = false },
            onApply = {
                filter = it
                showFilters = false
            }
        )
    }
}

private fun LedgerSearchFilter.summary(): String = buildList {
    isIncome?.let { add(if (it) "收入" else "支出") }
    category?.let { add(it) }
    when {
        startDate != null && endDate != null -> add("$startDate 至 $endDate")
        startDate != null -> add("$startDate 起")
        endDate != null -> add("截至 $endDate")
    }
    when {
        minCents != null && maxCents != null -> add("${formatCurrency(minCents)} 至 ${formatCurrency(maxCents)}")
        minCents != null -> add("≥ ${formatCurrency(minCents)}")
        maxCents != null -> add("≤ ${formatCurrency(maxCents)}")
    }
}.joinToString(" · ")

@Composable
private fun SearchResults(result: LedgerSearchResult?, searching: Boolean, onReset: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    if (result == null) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
    } else if (result.entries.isEmpty()) {
        LedgerPanel {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LedgerIcon(Icons.Outlined.SearchOff)
                Text(
                    if (searching) "没有符合条件的账单" else "还没有收支记录",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )
                if (searching) TextButton(onClick = onReset) { Text("清空全部条件") }
            }
        }
    } else {
        LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
            item {
                Column(
                    Modifier.fillMaxWidth()
                        .background(colors.surface, RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                        .padding(horizontal = 16.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "共 ${result.entries.size} 笔",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onSurface
                        )
                        BottomSummaryItem("收入", result.totalIncomeCents, colors.primary)
                        BottomSummaryItem("支出", result.totalExpenseCents, colors.onSurface)
                    }
                    HorizontalDivider()
                }
            }
            itemsIndexed(result.entries, key = { _, entry -> entry.key }) { index, entry ->
                LedgerEntryRow(entry, isLast = index == result.entries.lastIndex, showDate = true)
            }
        }
    }
}

private fun categories(isIncome: Boolean?): List<String> = when (isIncome) {
    true -> INCOME_SOURCES
    false -> EXPENSE_CATEGORIES
    null -> (EXPENSE_CATEGORIES + INCOME_SOURCES).distinct()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchFiltersSheet(
    initial: LedgerSearchFilter,
    onDismiss: () -> Unit,
    onApply: (LedgerSearchFilter) -> Unit
) {
    var draft by rememberSaveable(stateSaver = SearchFilterSaver) { mutableStateOf(initial) }
    val error = draft.error
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("筛选条件", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = { draft = LedgerSearchFilter(keyword = initial.keyword) }) { Text("重置") }
            }
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf(null to "全部", false to "支出", true to "收入").forEachIndexed { index, (type, label) ->
                    SegmentedButton(
                        selected = draft.isIncome == type,
                        onClick = {
                            draft = draft.copy(
                                isIncome = type,
                                category = draft.category?.takeIf { it in categories(type) }
                            )
                        },
                        shape = SegmentedButtonDefaults.itemShape(index, 3, MaterialTheme.shapes.small)
                    ) { Text(label) }
                }
            }
            SelectionDropdown(
                label = when (draft.isIncome) {
                    true -> "收入来源"
                    false -> "支出分类"
                    null -> "分类或来源"
                },
                value = draft.category ?: "不限",
                options = listOf("不限") + categories(draft.isIncome),
                onSelected = { choice -> draft = draft.copy(category = choice.takeUnless { it == "不限" }) }
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DateFilter("开始日期", draft.startDate) { draft = draft.copy(startDate = it) }
                DateFilter("结束日期", draft.endDate) { draft = draft.copy(endDate = it) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AmountFilter("最低金额", draft.minAmount) { draft = draft.copy(minAmount = it) }
                AmountFilter("最高金额", draft.maxAmount) { draft = draft.copy(maxAmount = it) }
            }
            if (error != null) {
                Text(error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            Button(
                onClick = { onApply(draft) },
                enabled = error == null,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
            ) { Text("应用筛选") }
        }
    }
}

@Composable
private fun RowScope.AmountFilter(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { if (isValidYuanInput(it)) onChange(it) },
        label = { Text(label) },
        prefix = { Text("¥ ") },
        placeholder = { Text("不限") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.weight(1f)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RowScope.DateFilter(label: String, date: LocalDate?, onChange: (LocalDate?) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    Surface(
        onClick = {
            focus.clearFocus()
            picking = true
        },
        modifier = Modifier.weight(1f),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                date?.toString() ?: "不限",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
    if (picking) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = date?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(
                    enabled = state.selectedDateMillis != null,
                    onClick = {
                        state.selectedDateMillis?.let {
                            onChange(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                        }
                        picking = false
                    }
                ) { Text("确定") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        onChange(null)
                        picking = false
                    }) { Text("不限") }
                    TextButton(onClick = { picking = false }) { Text("取消") }
                }
            }
        ) {
            DatePicker(state = state, title = { Text(label, Modifier.padding(start = 24.dp, top = 16.dp)) })
        }
    }
}
