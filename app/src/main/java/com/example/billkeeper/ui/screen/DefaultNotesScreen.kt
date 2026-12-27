package com.example.billkeeper.ui.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.billkeeper.ui.theme.EXPENSE_CATEGORIES
import com.example.billkeeper.ui.theme.INCOME_SOURCES
import com.example.billkeeper.ui.theme.LedgerCategoryIcon
import com.example.billkeeper.ui.theme.LedgerPanel
import com.example.billkeeper.viewmodel.DefaultNotesViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DefaultNotesScreen(vm: DefaultNotesViewModel = viewModel()) {
    var isIncome by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    val options = if (isIncome) INCOME_SOURCES else EXPENSE_CATEGORIES
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        LedgerPanel {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(16.dp, 12.dp)) {
                listOf("支出", "收入").forEachIndexed { index, label ->
                    SegmentedButton(
                        selected = isIncome == (index == 1),
                        onClick = { isIncome = index == 1 },
                        shape = SegmentedButtonDefaults.itemShape(index, 2)
                    ) { Text(label) }
                }
            }
            Text(
                "记账时，浅色备注会随账单保存。输入文字可替换，输入后删空可留空。切换分类会清除本次输入。",
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
        }
        LedgerPanel {
            options.forEachIndexed { index, category ->
                if (index > 0) HorizontalDivider(Modifier.padding(start = 64.dp, end = 16.dp))
                val note = vm.note(isIncome, category)
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .clickable(role = Role.Button) { editing = category }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    LedgerCategoryIcon(category, isIncome)
                    Text(category, style = MaterialTheme.typography.titleMedium)
                    Text(
                        note.ifEmpty { "未设置" },
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (note.isEmpty()) colors.onSurfaceVariant else colors.onSurface,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(Icons.Outlined.ChevronRight, null, Modifier.size(20.dp), tint = colors.onSurfaceVariant)
                }
            }
        }
    }

    editing?.let { category ->
        var draft by rememberSaveable(isIncome, category) { mutableStateOf(vm.note(isIncome, category)) }
        val focus = remember { FocusRequester() }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("$category · 默认备注") },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    label = { Text("默认备注") },
                    supportingText = { Text("清空后保存即可取消这条默认备注") },
                    trailingIcon = {
                        if (draft.isNotEmpty()) {
                            IconButton(onClick = { draft = "" }) {
                                Icon(Icons.Outlined.Clear, contentDescription = "清空备注")
                            }
                        }
                    },
                    maxLines = 4
                )
                LaunchedEffect(Unit) { focus.requestFocus() }
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.save(isIncome, category, draft)
                    editing = null
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("取消") } }
        )
    }
}
