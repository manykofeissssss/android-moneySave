package com.example.billkeeper.ui.screen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.billkeeper.data.local.entity.BillItem
import com.example.billkeeper.ui.shared.BillRow
import com.example.billkeeper.ui.shared.LedgerEntryPage
import com.example.billkeeper.viewmodel.LedgerViewModel

@Composable
fun ImportBillTab(
    vm: LedgerViewModel,
    onEditBill: (BillItem) -> Unit,
    onDeleteBill: (BillItem) -> Unit
) {
    val bills by vm.monthlyBills.collectAsStateWithLifecycle()
    val categorySummary by vm.monthlyCategorySummary.collectAsStateWithLifecycle()

    LedgerEntryPage(
        page = bills,
        onPage = vm::selectBillPage,
        onPageSize = vm::setEntryPageSize,
        entryId = BillItem::id,
        summary = categorySummary,
        isIncome = false,
        onSubmit = { category, amountCents, note, date ->
            vm.addBill(category, amountCents, note, date)
        }
    ) { bill, first, last ->
        BillRow(
            bill = bill,
            onEdit = onEditBill,
            onDelete = onDeleteBill,
            first = first,
            last = last
        )
    }
}
