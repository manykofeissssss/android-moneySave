package com.example.billkeeper.ui.shared

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Surface
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.billkeeper.data.local.entity.BillItem
import com.example.billkeeper.data.local.entity.IncomeItem
import com.example.billkeeper.data.model.CategorySummary
import com.example.billkeeper.data.model.centsToYuanText
import com.example.billkeeper.data.model.formatCurrency
import com.example.billkeeper.data.model.isValidYuanInput
import com.example.billkeeper.data.model.parseYuanToCents
import com.example.billkeeper.ui.theme.LedgerCategoryIcon
import com.example.billkeeper.ui.theme.ledgerAmountColor
import com.example.billkeeper.ui.theme.EXPENSE_CATEGORIES
import com.example.billkeeper.ui.theme.INCOME_SOURCES
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// A small bound ledger, drawn in the active theme's inks.
@Composable
internal fun PocketBook(modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val ink = colors.primary
    val paper = colors.surface
    val cover = lerp(colors.primaryContainer, ink, 0.18f)
    Canvas(modifier.clearAndSetSemantics { }) {
        val u = size.width / 104f
        fun p(x: Float, y: Float) = Offset(x * u, y * u)
        fun rect(color: Color, x: Float, y: Float, w: Float, h: Float, r: Float) {
            drawRoundRect(color, p(x, y), Size(w * u, h * u), CornerRadius(r * u))
        }
        drawOval(ink.copy(alpha = 0.085f), p(12f, 73f), Size(u * 84, u * 8))
        rotate(11f, pivot = p(53f, 44f)) {
            rect(ink, 26f, 10f, 53f, 66f, 6f)
            rect(paper, 26f, 12f, 51f, 61f, 5f)
            rect(cover, 25f, 7f, 53f, 61f, 5f)
            rect(ink, 25f, 7f, 9f, 61f, 4f)
            rect(ink, 29f, 7f, 6f, 61f, 0f)
            rect(paper, 42f, 19f, 26f, 17f, 2f)
            rect(ink.copy(alpha = 0.7f), 46f, 24f, 18f, 1.6f, 0.8f)
            rect(cover, 46f, 29f, 12f, 1.6f, 0.8f)
            rect(ink, 61f, 70f, 6f, 10f, 0.7f)
            for (y in listOf(19f, 32f, 45f, 58f)) rect(paper, 21f, y, 9f, 2.4f, 1.2f)
        }
        rotate(29f, pivot = p(84f, 59f)) {
            rect(ink, 81f, 39f, 6f, 42f, 3f)
            rect(paper, 81f, 45f, 6f, 2f, 0f)
            rect(cover, 83f, 49f, 1.5f, 26f, 0.6f)
            drawLine(ink, p(84f, 79f), p(84f, 84f), strokeWidth = 2f * u)
        }
    }
}

@Composable
fun RowScope.BottomSummaryItem(label: String, amountCents: Long, color: Color) {
    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val amount = formatCurrency(amountCents)
        Text(
            amount, fontSize = if (amount.length > 10) 13.sp else 16.sp,
            fontWeight = FontWeight.SemiBold, color = color, textAlign = TextAlign.Center
        )
    }
}

@Composable
fun CategoryRow(cat: CategorySummary, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LedgerCategoryIcon(cat.category, isIncome = false)
        Spacer(Modifier.width(12.dp))
        Text(cat.category, modifier = Modifier.weight(1f), fontSize = 15.sp)
        Text(formatCurrency(cat.totalCents), fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(6.dp))
        Icon(
            Icons.Default.ChevronRight, contentDescription = "查看${cat.category}支出明细",
            modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.outline
        )
    }
}

@Composable
fun BillRow(
    bill: BillItem,
    onEdit: ((BillItem) -> Unit)? = null,
    onDelete: ((BillItem) -> Unit)? = null,
    first: Boolean = true,
    last: Boolean = true
) {
    TransactionRow(
        bill.category, bill.note, bill.date, bill.amountCents, isIncome = false, first, last,
        onEdit = onEdit?.let { { it(bill) } }, onDelete = onDelete?.let { { it(bill) } }
    )
}

@Composable
fun IncomeRow(
    income: IncomeItem,
    onEdit: (IncomeItem) -> Unit,
    onDelete: (IncomeItem) -> Unit,
    first: Boolean = true,
    last: Boolean = true
) {
    TransactionRow(
        income.source, income.note, income.date, income.amountCents, isIncome = true, first, last,
        onEdit = { onEdit(income) }, onDelete = { onDelete(income) }
    )
}

@Composable
private fun TransactionRow(
    category: String, note: String, date: Long, amount: Long, isIncome: Boolean,
    first: Boolean, last: Boolean, onEdit: (() -> Unit)?, onDelete: (() -> Unit)?
) {
    val formatter = remember { SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()) }
    val time = (if (isRetroactiveEntry(date)) "补记 · " else "") + formatter.format(Date(date))
    val colors = MaterialTheme.colorScheme
    val top = if (first) 18.dp else 0.dp
    val bottom = if (last) 18.dp else 0.dp
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(top, top, bottom, bottom), color = colors.surface
    ) {
        Column {
            Row(
                modifier = Modifier.padding(start = 16.dp, end = if (onEdit == null) 16.dp else 6.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LedgerCategoryIcon(category, isIncome)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(category, modifier = Modifier.weight(1f), fontWeight = FontWeight.Medium, fontSize = 15.sp)
                        val amountText = (if (isIncome) "+ " else "− ") + formatCurrency(amount)
                        Text(
                            amountText, modifier = Modifier.widthIn(max = 152.dp),
                            fontSize = if (amountText.length > 12) 13.sp else 16.sp,
                            color = ledgerAmountColor(isIncome), fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.End
                        )
                    }
                    Text(
                        if (note.isBlank()) time else "$time · $note",
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant
                    )
                }
                if (onEdit != null) {
                    IconButton(onClick = onEdit, modifier = Modifier.width(40.dp)) {
                        Icon(Icons.Outlined.Edit, "编辑", tint = colors.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    }
                }
                if (onDelete != null) {
                    IconButton(onClick = onDelete, modifier = Modifier.width(40.dp)) {
                        Icon(Icons.Outlined.DeleteOutline, "删除", tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    }
                }
            }
            if (!last) HorizontalDivider(Modifier.padding(start = 64.dp, end = 16.dp), color = colors.outlineVariant)
        }
    }
}

private fun isRetroactiveEntry(timestamp: Long): Boolean {
    val time = java.time.Instant.ofEpochMilli(timestamp)
        .atZone(java.time.ZoneId.systemDefault())
        .toLocalTime()
    // 判断时间是否恰好是 12:00:00
    return time.hour == 12 && time.minute == 0 && time.second == 0
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditBillDialog(
    bill: BillItem,
    onSave: (BillItem) -> Unit,
    onDismiss: () -> Unit
) {
    var category by remember { mutableStateOf(bill.category) }
    var amountText by remember { mutableStateOf(centsToYuanText(bill.amountCents)) }
    var amountError by remember { mutableStateOf<String?>(null) }
    var noteText by remember { mutableStateOf(bill.note) }
    var selectedDate by remember { mutableLongStateOf(bill.date) }
    var expanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("编辑支出") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
                    OutlinedTextField(
                        shape = MaterialTheme.shapes.small,
                        value = category,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("类别") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        EXPENSE_CATEGORIES.forEach { cat ->
                            DropdownMenuItem(text = { Text(cat) }, onClick = { category = cat; expanded = false })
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
                    label = { Text("金额") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    leadingIcon = { Text("¥") },
                    isError = amountError != null,
                    supportingText = amountError?.let { message -> { Text(message) } },
                    modifier = Modifier.fillMaxWidth()
                )
                EditDateField(
                    selectedDate = selectedDate,
                    onDateSelected = { selectedDate = it }
                )
                OutlinedTextField(
                    shape = MaterialTheme.shapes.small,
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("备注（可选）") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val amountCents = parseYuanToCents(amountText)
                if (amountCents == null) {
                    amountError = "请输入大于 0 的有效金额"
                } else {
                    onSave(
                        bill.copy(
                            category = category,
                            amountCents = amountCents,
                            date = selectedDate,
                            note = noteText
                        )
                    )
                }
            }) { Text("保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditIncomeDialog(
    income: IncomeItem,
    onSave: (IncomeItem) -> Unit,
    onDismiss: () -> Unit
) {
    var source by remember { mutableStateOf(income.source) }
    var amountText by remember { mutableStateOf(centsToYuanText(income.amountCents)) }
    var amountError by remember { mutableStateOf<String?>(null) }
    var noteText by remember { mutableStateOf(income.note) }
    var selectedDate by remember { mutableLongStateOf(income.date) }
    var expanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("编辑收入") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
                    OutlinedTextField(
                        shape = MaterialTheme.shapes.small,
                        value = source,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("来源") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        INCOME_SOURCES.forEach { src ->
                            DropdownMenuItem(text = { Text(src) }, onClick = { source = src; expanded = false })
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
                    label = { Text("金额") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    leadingIcon = { Text("¥") },
                    isError = amountError != null,
                    supportingText = amountError?.let { message -> { Text(message) } },
                    modifier = Modifier.fillMaxWidth()
                )
                EditDateField(
                    selectedDate = selectedDate,
                    onDateSelected = { selectedDate = it }
                )
                OutlinedTextField(
                    shape = MaterialTheme.shapes.small,
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("备注（可选）") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val amountCents = parseYuanToCents(amountText)
                if (amountCents == null) {
                    amountError = "请输入大于 0 的有效金额"
                } else {
                    onSave(
                        income.copy(
                            source = source,
                            amountCents = amountCents,
                            date = selectedDate,
                            note = noteText
                        )
                    )
                }
            }) { Text("保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditDateField(
    selectedDate: Long,
    onDateSelected: (Long) -> Unit
) {
    var showDatePicker by remember { mutableStateOf(false) }
    val dateFormatter = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()) }

    Column {
        Text(
            text = "日期",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.small)
                .clickable { showDatePicker = true }
                .padding(horizontal = 12.dp, vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(dateFormatter.format(Date(selectedDate)), fontSize = 16.sp)
                Icon(
                    Icons.Default.DateRange,
                    contentDescription = "选择日期",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = selectedDate.toDatePickerUtcMillis()
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let {
                        val selectedDay = it.toLocalStartOfDayMillis()
                        onDateSelected(selectedDay.withTimeFrom(selectedDate))
                    }
                    showDatePicker = false
                }) {
                    Text("确定")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("取消")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

data class PieSlice(val label: String, val valueCents: Long, val color: Color)

@Composable
fun PieChart(
    slices: List<PieSlice>,
    modifier: Modifier = Modifier,
    title: String = ""
) {
    val totalCents = slices.sumOf { it.valueCents }
    val colors = MaterialTheme.colorScheme
    if (totalCents <= 0) {
        Text("暂无数据", modifier = modifier, color = colors.onSurfaceVariant)
        return
    }

    val ordered = remember(slices) { slices.sortedByDescending { it.valueCents } }
    Column(modifier = modifier) {
        if (title.isNotEmpty()) Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(18.dp))
        Box(modifier = Modifier.size(158.dp).align(Alignment.CenterHorizontally), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val band = 16.dp.toPx()
                var startAngle = -90f
                ordered.forEach { slice ->
                    val sweep = (slice.valueCents.toDouble() / totalCents * 360).toFloat()
                    val gap = if (ordered.size == 1) 0f else minOf(2.2f, sweep * 0.15f)
                    drawArc(
                        color = slice.color, startAngle = startAngle + gap / 2,
                        sweepAngle = sweep - gap, useCenter = false,
                        topLeft = Offset(band / 2, band / 2),
                        size = Size(size.width - band, size.height - band), style = Stroke(band)
                    )
                    startAngle += sweep
                }
            }
            Column(Modifier.width(112.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("合计", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                val total = formatCurrency(totalCents)
                Text(total, fontSize = if (total.length > 9) 14.sp else 18.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            }
        }
        Spacer(Modifier.height(16.dp))
        ordered.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                row.forEach { slice ->
                    Row(Modifier.weight(1f).padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(9.dp).background(slice.color, RoundedCornerShape(3.dp)))
                        Spacer(Modifier.width(7.dp))
                        Text(slice.label, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        Text("%.1f%%".format(slice.valueCents.toDouble() / totalCents * 100),
                            fontSize = 13.sp, color = colors.onSurfaceVariant)
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}
