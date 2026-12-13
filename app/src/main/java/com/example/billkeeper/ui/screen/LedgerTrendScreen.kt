package com.example.billkeeper.ui.screen

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.billkeeper.data.model.centsToYuanText
import com.example.billkeeper.data.model.formatCurrency
import com.example.billkeeper.ui.theme.LedgerIcon
import com.example.billkeeper.ui.theme.LedgerPanel
import com.example.billkeeper.ui.theme.ledgerAmountColor
import com.example.billkeeper.viewmodel.LedgerInsightsViewModel
import com.example.billkeeper.viewmodel.MonthlyTrend
import java.time.format.DateTimeFormatter
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

private val monthLabel = DateTimeFormatter.ofPattern("yyyy年M月")

@Composable
fun LedgerTrendScreen(viewModel: LedgerInsightsViewModel) {
    var monthCount by rememberSaveable { mutableIntStateOf(6) }
    var monthsAgo by rememberSaveable { mutableIntStateOf(0) }
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        val flow = remember(viewModel, monthCount) { viewModel.trends(monthCount) }
        val data = key(flow) { flow.collectAsStateWithLifecycle(initialValue = emptyList()).value }
        val hasRecords = data.any { it.incomeCents != 0L || it.expenseCents != 0L }
        val selected = (data.lastIndex - monthsAgo).coerceAtLeast(0)
        val select: (Int) -> Unit = { monthsAgo = data.lastIndex - it }
        LedgerPanel {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf(6, 12).forEachIndexed { index, count ->
                        SegmentedButton(
                            selected = count == monthCount,
                            onClick = {
                                if (monthsAgo >= count) monthsAgo = 0
                                monthCount = count
                            },
                            shape = SegmentedButtonDefaults.itemShape(index, 2)
                        ) { Text(if (count == 6) "近半年" else "近一年") }
                    }
                }
                if (data.isEmpty()) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                } else if (!hasRecords) {
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        LedgerIcon(Icons.AutoMirrored.Outlined.ShowChart)
                        Text("这段时间暂无收支记录", color = colors.onSurfaceVariant)
                    }
                } else {
                    val current = data[selected]
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(current.month.format(monthLabel), style = MaterialTheme.typography.titleMedium)
                        Text(
                            "结余 ${formatCurrency(current.balanceCents)}",
                            modifier = Modifier.weight(1f).padding(start = 8.dp),
                            textAlign = TextAlign.End, style = MaterialTheme.typography.bodyMedium,
                            color = if (current.balanceCents < 0) colors.error else colors.onSurfaceVariant
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TrendLegend(true, current.incomeCents)
                        TrendLegend(false, current.expenseCents)
                    }
                    TrendChart(data, selected, select)
                }
            }
        }
        if (hasRecords) TrendDetails(data, selected, select)
    }
}

@Composable
private fun RowScope.TrendLegend(income: Boolean, cents: Long) {
    val color = ledgerAmountColor(income)
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Canvas(Modifier.size(28.dp, 10.dp)) {
                drawLine(color, Offset(0f, center.y), Offset(size.width, center.y), 2.dp.toPx(), pathEffect = dash(income))
                drawMarker(center, color, income, 4.dp.toPx())
            }
            Text(
                if (income) "收入" else "支出", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(formatCurrency(cents), color = color, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun TrendChart(data: List<MonthlyTrend>, selected: Int, onSelect: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val labelStyle = MaterialTheme.typography.bodySmall.copy(color = colors.onSurfaceVariant)
    val measurer = rememberTextMeasurer()
    val peak = data.maxOf { maxOf(it.incomeCents, it.expenseCents) }.coerceAtLeast(1L)
    // Four equal intervals, rounded up to a whole number of cents even for tiny totals.
    val unit = 10.0.pow(floor(log10(peak / 4.0))).coerceAtLeast(1.0)
    val step = ceil(peak / 4.0 / unit) * unit
    val labels = (0..4).map { index ->
        val amount = index * step / 100.0
        val (value, suffix) = when {
            amount >= 100_000_000.0 -> amount / 100_000_000.0 to "亿"
            amount >= 10_000.0 -> amount / 10_000.0 to "万"
            else -> amount to ""
        }
        measurer.measure(value.toBigDecimal().stripTrailingZeros().toPlainString() + suffix, labelStyle)
    }
    val months = data.map {
        val label = if (data.size == 12) it.month.monthValue.toString() else "${it.month.monthValue}月"
        measurer.measure(label, labelStyle)
    }
    val gutter = labels.maxOf { it.size.width } + with(LocalDensity.current) { 10.dp.toPx() }
    val monthWidth = months.maxOf { it.size.width }
    val inset = monthWidth / 2f
    val current = data[selected]
    Canvas(
        Modifier.fillMaxWidth().height(206.dp)
            .pointerInput(gutter, inset, data.size) {
                detectTapGestures { tap ->
                    val ratio = (tap.x - gutter - inset) / (size.width - gutter - 2 * inset).coerceAtLeast(1f)
                    onSelect((ratio.coerceIn(0f, 1f) * data.lastIndex).roundToInt())
                }
            }
            .semantics {
                contentDescription = "月度收支折线图"
                stateDescription = current.summary()
                progressBarRangeInfo = ProgressBarRangeInfo(selected.toFloat(), 0f..data.lastIndex.toFloat(), data.size - 2)
                setProgress {
                    onSelect(it.roundToInt().coerceIn(data.indices))
                    true
                }
            }
    ) {
        val top = labels.first().size.height / 2f + 4.dp.toPx()
        val base = size.height - months.first().size.height - 12.dp.toPx()
        val gap = (size.width - gutter - 2 * inset) / data.lastIndex
        fun x(index: Int) = gutter + inset + index * gap
        fun y(cents: Double) = base - (base - top) * (cents / (4 * step)).toFloat()
        labels.forEachIndexed { index, text ->
            val yy = y(index * step)
            drawText(text, topLeft = Offset(gutter - 10.dp.toPx() - text.size.width, yy - text.size.height / 2f))
            drawLine(colors.outlineVariant, Offset(gutter, yy), Offset(size.width, yy), 1.dp.toPx())
        }
        val requiredWidth = monthWidth + 5.dp.toPx()
        var previous = Float.NEGATIVE_INFINITY
        months.forEachIndexed { index, text ->
            val xx = x(index)
            if (index == data.lastIndex || (xx - previous >= requiredWidth && x(data.lastIndex) - xx >= requiredWidth)) {
                drawText(text, topLeft = Offset(xx - text.size.width / 2f, size.height - text.size.height))
                previous = xx
            }
        }
        drawLine(colors.primary.copy(alpha = 0.32f), Offset(x(selected), top), Offset(x(selected), base), 1.5.dp.toPx())
        drawSeries(data.mapIndexed { i, m -> Offset(x(i), y(m.incomeCents.toDouble())) }, true, colors.primary, selected)
        drawSeries(data.mapIndexed { i, m -> Offset(x(i), y(m.expenseCents.toDouble())) }, false, colors.onSurface, selected)
    }
}

private fun DrawScope.dash(income: Boolean) =
    if (income) null else PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))

private fun DrawScope.drawMarker(point: Offset, color: Color, income: Boolean, radius: Float) {
    if (income) {
        drawCircle(color, radius, point)
    } else {
        val half = radius * 0.69f
        drawRect(color, point - Offset(half, half), Size(half * 2, half * 2))
    }
}

private fun DrawScope.drawSeries(points: List<Offset>, income: Boolean, color: Color, selected: Int) {
    val dash = dash(income)
    for (index in 1..points.lastIndex) {
        drawLine(color, points[index - 1], points[index], 2.dp.toPx(), pathEffect = dash)
    }
    points.forEachIndexed { index, point ->
        drawMarker(point, color, income, if (index == selected) 5.dp.toPx() else 3.dp.toPx())
    }
}

private fun MonthlyTrend.summary() =
    "${month.format(monthLabel)}，收入${formatCurrency(incomeCents)}，支出${formatCurrency(expenseCents)}，结余${formatCurrency(balanceCents)}"

@Composable
private fun TrendDetails(data: List<MonthlyTrend>, selected: Int, onSelect: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val rowStyle = MaterialTheme.typography.bodyMedium
    val date = remember { DateTimeFormatter.ofPattern("yyyy.MM") }
    LedgerPanel {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("月度明细（元）", style = MaterialTheme.typography.titleMedium)
            Text(
                "点选月份查看趋势", modifier = Modifier.weight(1f), textAlign = TextAlign.End,
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant
            )
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val rows = remember(data) {
                data.map {
                    listOf(
                        it.month.format(date), centsToYuanText(it.incomeCents),
                        centsToYuanText(it.expenseCents), centsToYuanText(it.balanceCents)
                    )
                }
            }
            val measurer = rememberTextMeasurer()
            val widthNeeded = remember(rows, rowStyle, measurer) {
                val style = rowStyle.copy(fontWeight = FontWeight.SemiBold)
                rows.flatten().distinct().maxOf { measurer.measure(it, style).size.width }
            }
            val stacked = maxWidth < 32.dp + (with(LocalDensity.current) { widthNeeded.toDp() } + 6.dp) * 4
            val titles = listOf("月份", "收入", "支出", "结余")
            Column(Modifier.selectableGroup()) {
                if (!stacked) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                        titles.forEachIndexed { i, title ->
                            Text(title, modifier = Modifier.weight(1f), color = colors.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall, textAlign = if (i == 0) TextAlign.Start else TextAlign.End)
                        }
                    }
                }
                for (index in data.indices.reversed()) {
                    val active = index == selected
                    val month = data[index]
                    val modifier = Modifier.fillMaxWidth()
                        .background(if (active) colors.primaryContainer else colors.surface)
                        .selectable(selected = active, role = Role.RadioButton, onClick = { onSelect(index) })
                        .semantics { contentDescription = month.summary() }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                    if (stacked) {
                        Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(month.month.format(monthLabel), fontWeight = FontWeight.SemiBold)
                            for (i in 1..3) {
                                Row {
                                    Text(titles[i], style = rowStyle, color = colors.onSurfaceVariant)
                                    Text(rows[index][i], modifier = Modifier.weight(1f), style = rowStyle,
                                        textAlign = TextAlign.End, color = ledgerAmountColor(i == 1))
                                }
                            }
                        }
                    } else {
                        Row(modifier, verticalAlignment = Alignment.CenterVertically) {
                            rows[index].forEachIndexed { i, value ->
                                Text(value, modifier = Modifier.weight(1f), style = rowStyle,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    color = ledgerAmountColor(i == 1), textAlign = if (i == 0) TextAlign.Start else TextAlign.End)
                            }
                        }
                    }
                    if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                }
            }
        }
    }
}
