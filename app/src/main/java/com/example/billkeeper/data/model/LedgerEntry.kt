package com.example.billkeeper.data.model

/** 支出和收入各自分配主键，跨表展示时需要同时带上收支类型。 */
data class LedgerEntry(
    val id: Int,
    val isIncome: Boolean,
    val category: String,
    val amountCents: Long,
    val date: Long,
    val note: String
) {
    val key: String get() = if (isIncome) "income-$id" else "expense-$id"
}

data class DatedAmount(val date: Long, val amountCents: Long, val isIncome: Boolean)
