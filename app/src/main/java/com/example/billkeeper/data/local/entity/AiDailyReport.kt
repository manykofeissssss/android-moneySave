package com.example.billkeeper.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Input is archived in the same transaction as its local daily report. */
@Entity(tableName = "ai_daily_reports")
data class AiDailyReport(
    @PrimaryKey val date: String,
    val input: String,
    val optionsMask: Int,
    val includesNotes: Boolean,
    val content: String? = null,
    val model: String = "",
    val promptVersion: String = "",
    val generatedAt: Long = 0,
    val attemptedAt: Long = 0
)
