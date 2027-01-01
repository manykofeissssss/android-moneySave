package com.example.billkeeper.ui.screen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.billkeeper.data.local.entity.IncomeItem
import com.example.billkeeper.ui.shared.IncomeRow
import com.example.billkeeper.ui.shared.LedgerEntryPage
import com.example.billkeeper.viewmodel.LedgerViewModel

@Composable
fun AddIncomeTab(
    vm: LedgerViewModel,
    onEditIncome: (IncomeItem) -> Unit,
    onDeleteIncome: (IncomeItem) -> Unit
) {
    val incomes by vm.monthlyIncomes.collectAsStateWithLifecycle()
    val sourceSummary by vm.monthlyIncomeSummary.collectAsStateWithLifecycle()

    LedgerEntryPage(
        page = incomes,
        onPage = vm::selectIncomePage,
        onPageSize = vm::setEntryPageSize,
        entryId = IncomeItem::id,
        summary = sourceSummary,
        isIncome = true,
        onSubmit = { source, amountCents, note, date ->
            vm.addIncome(source, amountCents, note, date)
        }
    ) { income, first, last ->
        IncomeRow(
            income = income,
            onEdit = onEditIncome,
            onDelete = onDeleteIncome,
            first = first,
            last = last
        )
    }
}
