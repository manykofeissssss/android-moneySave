package com.example.billkeeper.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.billkeeper.data.local.entity.RecurringEntry
import com.example.billkeeper.data.model.centsToYuanText
import com.example.billkeeper.data.model.formatCurrency
import com.example.billkeeper.data.model.isValidYuanInput
import com.example.billkeeper.data.model.parseYuanToCents
import com.example.billkeeper.domain.recurring.RecurringEntryType
import com.example.billkeeper.domain.recurring.RecurringFrequency
import com.example.billkeeper.domain.recurring.RecurringSchedule
import com.example.billkeeper.domain.recurring.nextOccurrenceAfter
import com.example.billkeeper.domain.recurring.occurrenceOnOrAfter
import com.example.billkeeper.ui.shared.LedgerTimePickerDialog
import com.example.billkeeper.ui.theme.EXPENSE_CATEGORIES
import com.example.billkeeper.ui.theme.INCOME_SOURCES
import com.example.billkeeper.ui.theme.LedgerCategoryIcon
import com.example.billkeeper.ui.theme.LedgerIcon
import com.example.billkeeper.ui.theme.LedgerPanel
import com.example.billkeeper.ui.theme.ledgerAmountColor
import com.example.billkeeper.viewmodel.RecurringEntryDraft
import com.example.billkeeper.viewmodel.RecurringEntryViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun RecurringEntryScreen(vm: RecurringEntryViewModel) {
    val entries by vm.entries.collectAsStateWithLifecycle()
    var editingEntry by remember { mutableStateOf<RecurringEntry?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var deletingEntry by remember { mutableStateOf<RecurringEntry?>(null) }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "周期计划",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground
            )
            IconButton(onClick = vm::runDueEntriesNow) {
                Icon(
                    Icons.Outlined.Refresh,
                    contentDescription = "立即检查到期账目",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Spacer(Modifier.width(4.dp))
            Button(
                onClick = { showCreateDialog = true },
                modifier = Modifier.heightIn(min = 48.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                shape = MaterialTheme.shapes.medium
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text("新增")
            }
        }

        if (entries.isEmpty()) {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                LedgerPanel {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 40.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        LedgerIcon(Icons.Outlined.Repeat)
                        Spacer(Modifier.height(14.dp))
                        Text(
                            "暂无周期记账",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "房租、工资等收支可按周或按月自动记账。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(entries, key = { it.id }) { entry ->
                    RecurringEntryCard(
                        entry = entry,
                        onEnabledChange = { vm.setEnabled(entry, it) },
                        onEdit = { editingEntry = entry },
                        onDelete = { deletingEntry = entry }
                    )
                }
            }
        }
    }

    if (showCreateDialog) {
        RecurringEntryDialog(
            entry = null,
            onSave = vm::save,
            onDismiss = { showCreateDialog = false }
        )
    }
    editingEntry?.let { entry ->
        RecurringEntryDialog(
            entry = entry,
            onSave = vm::save,
            onDismiss = { editingEntry = null }
        )
    }
    deletingEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = { deletingEntry = null },
            title = { Text("删除周期记账") },
            text = { Text("确定删除“${entry.categoryOrSource}”的周期计划吗？") },
            confirmButton = {
                TextButton(onClick = {
                    vm.delete(entry)
                    deletingEntry = null
                }) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingEntry = null }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun RecurringEntryCard(
    entry: RecurringEntry,
    onEnabledChange: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val isIncome = entry.entryType == RecurringEntryType.INCOME
    LedgerPanel {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LedgerCategoryIcon(entry.categoryOrSource, isIncome)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = entry.categoryOrSource,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = (if (isIncome) "+ " else "− ") + formatCurrency(entry.amountCents),
                        modifier = Modifier.weight(1f),
                        color = ledgerAmountColor(isIncome),
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.End
                    )
                }
                Text(
                    text = entry.scheduleLabel(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "下次执行  ${entry.nextRunLabel()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (entry.note.isNotBlank()) {
                    Text(
                        text = entry.note,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Switch(
                checked = entry.enabled,
                onCheckedChange = onEnabledChange,
                modifier = Modifier.semantics {
                    contentDescription = "${entry.categoryOrSource}周期记账"
                }
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = if (entry.enabled) "已启用" else "已暂停",
                style = MaterialTheme.typography.bodySmall,
                color = if (entry.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onEdit) {
                Icon(
                    Icons.Outlined.Edit,
                    contentDescription = "编辑周期记账",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Outlined.Delete,
                    contentDescription = "删除周期记账",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecurringEntryDialog(
    entry: RecurringEntry?,
    onSave: (RecurringEntryDraft) -> Unit,
    onDismiss: () -> Unit
) {
    var showTimePicker by remember(entry?.id) { mutableStateOf(false) }
    var entryType by remember(entry?.id) {
        mutableStateOf(entry?.entryType ?: RecurringEntryType.EXPENSE)
    }
    var frequency by remember(entry?.id) {
        mutableStateOf(entry?.frequency ?: RecurringFrequency.MONTHLY)
    }
    var categoryOrSource by remember(entry?.id, entryType) {
        mutableStateOf(
            entry?.categoryOrSource?.takeIf { entry.entryType == entryType }
                ?: optionsFor(entryType).first()
        )
    }
    var amountText by remember(entry?.id) {
        mutableStateOf(entry?.let { centsToYuanText(it.amountCents) }.orEmpty())
    }
    var amountError by remember(entry?.id) { mutableStateOf<String?>(null) }
    var note by remember(entry?.id) { mutableStateOf(entry?.note.orEmpty()) }
    var selectedDay by remember(entry?.id, frequency) {
        mutableIntStateOf(
            when (frequency) {
                RecurringFrequency.WEEKLY -> entry?.dayOfWeek ?: LocalDate.now().dayOfWeek.value
                RecurringFrequency.MONTHLY -> entry?.dayOfMonth ?: LocalDate.now().dayOfMonth
            }
        )
    }
    var executionHour by remember(entry?.id) {
        mutableIntStateOf(entry?.executionHour ?: 8)
    }
    var executionMinute by remember(entry?.id) {
        mutableIntStateOf(entry?.executionMinute ?: 0)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                if (entry == null) "新增周期记账" else "编辑周期记账",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ScheduleChoiceRow(
                    options = listOf(RecurringEntryType.EXPENSE to "支出", RecurringEntryType.INCOME to "收入"),
                    selected = entryType,
                    onSelected = {
                        entryType = it
                        categoryOrSource = optionsFor(it).first()
                    }
                )
                SelectionDropdown(
                    label = if (entryType == RecurringEntryType.EXPENSE) "支出分类" else "收入来源",
                    value = categoryOrSource,
                    options = optionsFor(entryType),
                    onSelected = { categoryOrSource = it }
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        if (isValidYuanInput(it)) {
                            amountText = it
                            amountError = null
                        }
                    },
                    label = { Text("金额") },
                    prefix = { Text("¥ ") },
                    textStyle = MaterialTheme.typography.titleLarge,
                    shape = MaterialTheme.shapes.small,
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    ),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = amountError != null,
                    supportingText = amountError?.let { error -> { Text(error) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                ScheduleChoiceRow(
                    options = listOf(RecurringFrequency.WEEKLY to "每周", RecurringFrequency.MONTHLY to "每月"),
                    selected = frequency,
                    onSelected = { frequency = it }
                )
                SelectionDropdown(
                    label = if (frequency == RecurringFrequency.WEEKLY) "每周执行日" else "每月执行日",
                    value = selectedDayLabel(frequency, selectedDay),
                    options = dayOptions(frequency).map { it.second },
                    onSelected = { label ->
                        selectedDay = dayOptions(frequency).first { it.second == label }.first
                    }
                )
                TextButton(
                    onClick = { showTimePicker = true },
                    shape = MaterialTheme.shapes.small,
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("执行时间", color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = formatExecutionTime(executionHour, executionMinute),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    text = "首次执行  ${firstRunLabel(frequency, selectedDay, executionHour, executionMinute)}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("备注（可选）") },
                    shape = MaterialTheme.shapes.small,
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                modifier = Modifier.heightIn(min = 48.dp),
                shape = MaterialTheme.shapes.medium,
                onClick = {
                    val amountCents = parseYuanToCents(amountText)
                    if (amountCents == null) {
                        amountError = "请输入大于 0 的有效金额"
                    } else {
                        onSave(
                            RecurringEntryDraft(
                                id = entry?.id ?: 0,
                                entryType = entryType,
                                categoryOrSource = categoryOrSource,
                                amountCents = amountCents,
                                note = note,
                                frequency = frequency,
                                selectedDay = selectedDay,
                                executionHour = executionHour,
                                executionMinute = executionMinute
                            )
                        )
                        onDismiss()
                    }
                }
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )

    if (showTimePicker) {
        LedgerTimePickerDialog(
            hour = executionHour,
            minute = executionMinute,
            onDismiss = { showTimePicker = false },
            onConfirm = { hour, minute ->
                executionHour = hour
                executionMinute = minute
                showTimePicker = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> ScheduleChoiceRow(
    options: List<Pair<T, String>>,
    selected: T,
    onSelected: (T) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        options.forEachIndexed { index, (value, label) ->
            SegmentedButton(
                selected = selected == value,
                onClick = { onSelected(value) },
                shape = SegmentedButtonDefaults.itemShape(index, options.size, MaterialTheme.shapes.small),
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = scheme.primaryContainer,
                    activeContentColor = scheme.onPrimaryContainer,
                    activeBorderColor = scheme.outlineVariant,
                    inactiveContainerColor = scheme.surface,
                    inactiveContentColor = scheme.onSurfaceVariant,
                    inactiveBorderColor = scheme.outlineVariant
                )
            ) {
                Text(label)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SelectionDropdown(
    label: String,
    value: String,
    options: List<String>,
    onSelected: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it }
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            shape = MaterialTheme.shapes.small,
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
            ),
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    onClick = {
                        onSelected(option)
                        expanded = false
                    }
                )
            }
        }
    }
}

private fun optionsFor(type: RecurringEntryType): List<String> = when (type) {
    RecurringEntryType.EXPENSE -> EXPENSE_CATEGORIES
    RecurringEntryType.INCOME -> INCOME_SOURCES
}

private fun dayOptions(frequency: RecurringFrequency): List<Pair<Int, String>> = when (frequency) {
    RecurringFrequency.WEEKLY -> listOf(
        1 to "星期一",
        2 to "星期二",
        3 to "星期三",
        4 to "星期四",
        5 to "星期五",
        6 to "星期六",
        7 to "星期日"
    )

    RecurringFrequency.MONTHLY -> (1..31).map { it to "每月${it}日" }
}

private fun selectedDayLabel(frequency: RecurringFrequency, selectedDay: Int): String =
    dayOptions(frequency).first { it.first == selectedDay }.second

private fun firstRunLabel(
    frequency: RecurringFrequency,
    selectedDay: Int,
    executionHour: Int,
    executionMinute: Int
): String {
    val schedule = when (frequency) {
        RecurringFrequency.WEEKLY -> RecurringSchedule.Weekly(java.time.DayOfWeek.of(selectedDay))
        RecurringFrequency.MONTHLY -> RecurringSchedule.Monthly(selectedDay)
    }
    val now = LocalDateTime.now()
    val executionTime = LocalTime.of(executionHour, executionMinute)
    var firstDate = occurrenceOnOrAfter(schedule, now.toLocalDate())
    if (firstDate == now.toLocalDate() && !now.toLocalTime().isBefore(executionTime)) {
        firstDate = nextOccurrenceAfter(schedule, firstDate)
    }
    return firstDate.atTime(executionTime).format(DATE_TIME_FORMATTER)
}

private fun RecurringEntry.scheduleLabel(): String {
    val dayLabel = when (frequency) {
        RecurringFrequency.WEEKLY -> selectedDayLabel(frequency, requireNotNull(dayOfWeek))
        RecurringFrequency.MONTHLY -> selectedDayLabel(frequency, requireNotNull(dayOfMonth))
    }
    return "$dayLabel ${formatExecutionTime(executionHour, executionMinute)}"
}

private fun RecurringEntry.nextRunLabel(): String =
    Instant.ofEpochMilli(nextRunAt)
        .atZone(ZoneId.systemDefault())
        .toLocalDateTime()
        .format(DATE_TIME_FORMATTER)

private fun formatExecutionTime(hour: Int, minute: Int): String =
    String.format(Locale.getDefault(), "%02d:%02d", hour, minute)

private val DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
