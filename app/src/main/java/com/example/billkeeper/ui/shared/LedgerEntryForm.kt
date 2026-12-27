package com.example.billkeeper.ui.shared

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerLayoutType
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error as semanticsError
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.billkeeper.data.model.CategorySummary
import com.example.billkeeper.data.model.isValidYuanInput
import com.example.billkeeper.data.model.parseYuanToCents
import com.example.billkeeper.ui.theme.EXPENSE_CATEGORIES
import com.example.billkeeper.ui.theme.INCOME_SOURCES
import com.example.billkeeper.ui.theme.LedgerPanel
import com.example.billkeeper.ui.theme.ledgerCategoryColor
import com.example.billkeeper.viewmodel.DefaultNotesViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun <T> LedgerEntryPage(
    entries: List<T>,
    entryId: (T) -> Int,
    summary: List<CategorySummary>,
    isIncome: Boolean,
    onSubmit: (String, Long, String, Long) -> Unit,
    entryRow: @Composable (entry: T, first: Boolean, last: Boolean) -> Unit
) {
    val slices = summary.filter { it.totalCents > 0 }.map {
        PieSlice(it.category, it.totalCents, ledgerCategoryColor(it.category, isIncome))
    }
    val colors = MaterialTheme.colorScheme
    LazyColumn(
        modifier = Modifier.fillMaxSize().imePadding(),
        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 24.dp)
    ) {
        item(key = "form") {
            LedgerEntryForm(
                title = if (isIncome) "收入金额" else "支出金额",
                isIncome = isIncome,
                actionColor = colors.primary,
                enableTimeSelection = true,
                onSubmit = onSubmit
            )
        }
        if (slices.isNotEmpty()) {
            item(key = "distribution") {
                LedgerPanel(Modifier.padding(top = 16.dp)) {
                    PieChart(
                        slices = slices,
                        title = if (isIncome) "本月收入来源" else "本月支出分布",
                        modifier = Modifier.fillMaxWidth().padding(16.dp)
                    )
                }
            }
        }
        item(key = "history") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    if (isIncome) "本月收入" else "本月支出",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onBackground
                )
                Text(
                    "${entries.size} 笔",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onBackground.copy(alpha = 0.72f)
                )
            }
        }
        if (entries.isEmpty()) {
            item(key = "empty") {
                LedgerPanel {
                    Text(
                        if (isIncome) "本月还没有收入记录" else "本月还没有支出记录",
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant
                    )
                }
            }
        } else {
            itemsIndexed(entries, key = { _, entry -> entryId(entry) }) { index, entry ->
                entryRow(entry, index == 0, index == entries.lastIndex)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LedgerEntryForm(
    title: String,
    isIncome: Boolean,
    actionColor: Color,
    allowDateSelection: Boolean = true,
    enableTimeSelection: Boolean = false,
    showTitle: Boolean = true,
    onInputFocus: () -> Unit = {},
    onSubmit: (option: String, amountCents: Long, note: String, date: Long) -> Unit
) {
    val optionLabel = if (isIncome) "来源" else "类别"
    val options = if (isIncome) INCOME_SOURCES else EXPENSE_CATEGORIES
    val defaults: DefaultNotesViewModel = viewModel()
    var selectedOption by rememberSaveable(isIncome) { mutableStateOf(options.first()) }
    var amountText by remember { mutableStateOf("") }
    var amountError by remember { mutableStateOf<String?>(null) }
    // null 表示未输入，空字符串表示手动删空。只有真正换分类才重置。
    var noteInput by rememberSaveable(isIncome, selectedOption) { mutableStateOf<String?>(null) }
    val preset = defaults.note(isIncome, selectedOption)
    var selectedDate by remember { mutableLongStateOf(todayStartOfDayMillis()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var selectedTime by remember { mutableStateOf(LocalTime.now()) }
    val dateFormatter = remember { DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.getDefault()) }
    val timeFormatter = remember { DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault()) }
    val selectedLocalDate = remember(selectedDate) {
        Instant.ofEpochMilli(selectedDate).atZone(ZoneId.systemDefault()).toLocalDate()
    }
    val isToday = selectedLocalDate == LocalDate.now()
    val selectedDateText = selectedLocalDate.format(dateFormatter)
    val selectedTimeText = selectedTime.format(timeFormatter)
    var showTimePicker by remember { mutableStateOf(false) }
    var amountFocused by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme

    LaunchedEffect(isToday, enableTimeSelection) {
        if (enableTimeSelection) {
            selectedTime = if (isToday) LocalTime.now() else LocalTime.NOON
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = if (showTitle) MaterialTheme.shapes.large else RectangleShape,
        color = if (showTitle) colors.surface else Color.Transparent,
        contentColor = colors.onSurface
    ) {
        Column(modifier = Modifier.padding(if (showTitle) 16.dp else 0.dp)) {
            if (showTitle) {
                Text(title, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }

            val amountStyle = MaterialTheme.typography.headlineLarge.copy(
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurface,
                fontFeatureSettings = "tnum"
            )
            BasicTextField(
                value = amountText,
                onValueChange = {
                    if (isValidYuanInput(it)) {
                        amountText = it
                        amountError = null
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics {
                        contentDescription = "金额"
                        amountError?.let { semanticsError(it) }
                    }
                    .onFocusChanged {
                        amountFocused = it.isFocused
                        if (it.isFocused) onInputFocus()
                    },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                textStyle = amountStyle,
                cursorBrush = SolidColor(colors.primary),
                singleLine = true,
                decorationBox = { field ->
                    Row(
                        modifier = Modifier.heightIn(min = 64.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("¥", fontSize = 24.sp, fontWeight = FontWeight.Medium, color = actionColor)
                        Spacer(Modifier.width(10.dp))
                        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (amountText.isEmpty()) {
                                Text("0.00", style = amountStyle, color = colors.onSurfaceVariant.copy(alpha = 0.62f))
                            }
                            field()
                        }
                    }
                }
            )
            HorizontalDivider(
                color = when {
                    amountError != null -> colors.error
                    amountFocused -> colors.primary
                    else -> colors.outlineVariant
                }
            )
            amountError?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.error,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            EntryOptionDropdown(optionLabel, options, selectedOption) { selectedOption = it }

            if (allowDateSelection) {
                EntryFieldRow(
                    icon = Icons.Outlined.DateRange,
                    label = "日期",
                    modifier = Modifier.clickable(onClickLabel = "选择日期") { showDatePicker = true }
                ) {
                    Spacer(Modifier.weight(1f))
                    Text(selectedDateText, style = MaterialTheme.typography.bodyLarge)
                    EntryChevron()
                }

                if (enableTimeSelection) {
                    EntryFieldRow(icon = Icons.Outlined.Schedule, label = "时间") {
                        Spacer(Modifier.weight(1f))
                        if (isToday) {
                            TextButton(onClick = { selectedTime = LocalTime.now() }) {
                                Text("当前时间", style = MaterialTheme.typography.labelLarge)
                            }
                            Row(
                                modifier = Modifier
                                    .clickable(onClickLabel = "选择时间") { showTimePicker = true }
                                    .heightIn(min = 48.dp)
                                    .padding(start = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(selectedTimeText, style = MaterialTheme.typography.bodyLarge)
                                EntryChevron()
                            }
                        } else {
                            Text(
                                "$selectedTimeText（补记）",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            EntryFieldRow(icon = Icons.Outlined.EditNote, label = "备注", divider = false) {
                BasicTextField(
                    value = noteInput.orEmpty(),
                    onValueChange = { if (it != noteInput.orEmpty()) noteInput = it },
                    modifier = Modifier.weight(1f)
                        .semantics {
                            contentDescription = if (noteInput == null && preset.isNotEmpty()) {
                                "备注，默认使用$preset"
                            } else "备注（可选）"
                        }
                        .onFocusChanged { if (it.isFocused) onInputFocus() },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        textAlign = TextAlign.End,
                        color = colors.onSurface
                    ),
                    cursorBrush = SolidColor(colors.primary),
                    maxLines = 4,
                    decorationBox = { field ->
                        Box(
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 8.dp),
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            if (noteInput == null && preset.isNotEmpty()) {
                                Text(
                                    preset,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = colors.onSurface.copy(alpha = 0.55f),
                                    textAlign = TextAlign.End,
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else if (noteInput == null) {
                                Text("选填", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                            }
                            field()
                        }
                    }
                )
            }

            Spacer(Modifier.height(12.dp))
            Button(
                onClick = {
                    val amountCents = parseYuanToCents(amountText)
                    if (amountCents == null) {
                        amountError = "请输入大于 0 的有效金额"
                    } else {
                        val entryDate = if (allowDateSelection) {
                            val entryTime = when {
                                enableTimeSelection && isToday -> selectedTime
                                !isToday -> LocalTime.NOON
                                else -> LocalTime.now()
                            }
                            selectedDate.withLocalTime(entryTime)
                        } else {
                            System.currentTimeMillis()
                        }
                        onSubmit(selectedOption, amountCents, (noteInput ?: preset).trim(), entryDate)
                        amountText = ""
                        noteInput = null
                        selectedDate = todayStartOfDayMillis()
                        selectedTime = LocalTime.now()
                    }
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = actionColor),
                shape = MaterialTheme.shapes.small
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text("记一笔", style = MaterialTheme.typography.titleMedium)
            }
        }
    }

    if (showTimePicker) {
        LedgerTimePickerDialog(
            hour = selectedTime.hour,
            minute = selectedTime.minute,
            onDismiss = { showTimePicker = false },
            onConfirm = { hour, minute ->
                selectedTime = LocalTime.of(hour, minute)
                showTimePicker = false
            }
        )
    }

    if (allowDateSelection && showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = selectedDate.toDatePickerUtcMillis(),
            selectableDates = object : androidx.compose.material3.SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    val date = Instant.ofEpochMilli(utcTimeMillis)
                        .atZone(ZoneOffset.UTC).toLocalDate()
                    return !date.isAfter(LocalDate.now())
                }
            }
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { selectedDate = it.toLocalStartOfDayMillis() }
                    showDatePicker = false
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("取消") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EntryOptionDropdown(
    label: String,
    options: List<String>,
    selected: String?,
    divider: Boolean = true,
    enabled: Boolean = true,
    onSelected: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        EntryFieldRow(
            icon = Icons.Outlined.Category,
            label = label,
            divider = divider,
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled)
        ) {
            Spacer(Modifier.weight(1f))
            Text(selected ?: "请选择", style = MaterialTheme.typography.bodyLarge,
                color = if (selected == null) colors.onSurfaceVariant else colors.onSurface)
            Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = null, tint = colors.onSurfaceVariant,
                modifier = Modifier.padding(start = 6.dp).size(18.dp))
        }
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    trailingIcon = {
                        if (option == selected) {
                            Icon(Icons.Outlined.Check, contentDescription = "已选中", tint = colors.primary)
                        }
                    },
                    onClick = {
                        onSelected(option)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun EntryFieldRow(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    divider: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column {
        Row(
            modifier = modifier.fillMaxWidth().heightIn(min = 52.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = colors.primary)
            Spacer(Modifier.width(10.dp))
            Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            Spacer(Modifier.width(8.dp))
            content()
        }
        if (divider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 30.dp),
                color = colors.outlineVariant.copy(alpha = 0.6f)
            )
        }
    }
}

@Composable
private fun EntryChevron() {
    Icon(
        Icons.Outlined.ChevronRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 6.dp).size(18.dp)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LedgerTimePickerDialog(
    hour: Int,
    minute: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int) -> Unit
) {
    val state = rememberTimePickerState(initialHour = hour, initialMinute = minute, is24Hour = true)
    val compact = LocalConfiguration.current.screenHeightDp < 540
    var keyboardMode by rememberSaveable { mutableStateOf(compact) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.padding(12.dp).imePadding().widthIn(max = 360.dp).fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 22.dp, end = 10.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("选择时间", style = MaterialTheme.typography.titleMedium)
                    IconButton(onClick = { keyboardMode = !keyboardMode }) {
                        Icon(
                            if (keyboardMode) Icons.Outlined.Schedule else Icons.Outlined.Keyboard,
                            contentDescription = if (keyboardMode) "切换到表盘" else "键盘输入",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                if (keyboardMode) {
                    TimeInput(state = state)
                } else {
                    TimePicker(state = state, layoutType = TimePickerLayoutType.Vertical)
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp, end = 12.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text("取消") }
                    TextButton(onClick = { onConfirm(state.hour, state.minute) }) { Text("确定") }
                }
            }
        }
    }
}

internal fun Long.withTimeFrom(
    timeSourceMillis: Long,
    zoneId: ZoneId = ZoneId.systemDefault()
): Long {
    val date = Instant.ofEpochMilli(this)
        .atZone(zoneId)
        .toLocalDate()

    val time = Instant.ofEpochMilli(timeSourceMillis)
        .atZone(zoneId)
        .toLocalTime()

    return date.atTime(time)
        .atZone(zoneId)
        .toInstant()
        .toEpochMilli()
}

internal fun Long.withLocalTime(
    time: LocalTime,
    zoneId: ZoneId = ZoneId.systemDefault()
): Long {
    val date = Instant.ofEpochMilli(this)
        .atZone(zoneId)
        .toLocalDate()

    return date.atTime(time)
        .atZone(zoneId)
        .toInstant()
        .toEpochMilli()
}

internal fun Long.toLocalStartOfDayMillis(zoneId: ZoneId = ZoneId.systemDefault()): Long {
    val localDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()
    return localDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
}

internal fun Long.toDatePickerUtcMillis(zoneId: ZoneId = ZoneId.systemDefault()): Long {
    val localDate = Instant.ofEpochMilli(this).atZone(zoneId).toLocalDate()
    return localDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
}

private fun todayStartOfDayMillis(): Long =
    LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
