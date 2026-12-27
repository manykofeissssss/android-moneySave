package com.example.billkeeper.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** One frozen local document per calendar month. Only the optional AI result can be filled in. */
@Entity(tableName = "monthly_reports")
data class MonthlyReport(
    @PrimaryKey val month: String,
    val createdAt: Long,
    val incomeCents: Long,
    val expenseCents: Long,
    val snapshot: String,
    val minimumCents: Long,
    val includesNotes: Boolean,
    val aiStyle: String?,
    val pendingInput: String?,
    val aiText: String? = null
)
