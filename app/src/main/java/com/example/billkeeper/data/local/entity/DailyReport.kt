package com.example.billkeeper.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Generated once per local ledger date. No references to mutable bills or budgets. */
@Entity(tableName = "daily_reports")
data class DailyReport(
    @PrimaryKey val date: String,
    val createdAt: Long,
    val totalCents: Long?,
    val topExpenses: String,
    val budgetAlerts: String,
    val incomeCents: Long? = null
)
