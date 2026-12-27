package com.example.billkeeper.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.example.billkeeper.data.local.entity.MonthlyReport
import kotlinx.coroutines.flow.Flow

data class MonthlyIndex(val month: String, val incomeCents: Long, val expenseCents: Long)
data class ReportCandidate(val date: Long, val amountCents: Long, val hasNote: Boolean)
data class PreviousTotals(val incomeCents: Long, val expenseCents: Long)

@Dao
interface MonthlyReportDao {
    @Insert
    suspend fun insert(report: MonthlyReport)

    @Query("SELECT * FROM monthly_reports WHERE month = :month")
    suspend fun find(month: String): MonthlyReport?

    @Query("SELECT * FROM monthly_reports WHERE month = :month")
    fun observe(month: String): Flow<MonthlyReport?>

    @Query("SELECT month, incomeCents, expenseCents FROM monthly_reports")
    fun index(): Flow<List<MonthlyIndex>>

    // Avoid loading notes, categories or the archived JSON when browsing all available months.
    @Query("""
        SELECT date, amountCents, length(trim(note)) > 0 AS hasNote FROM bills
        WHERE amountCents > 0 AND date >= :start AND date < :end
        UNION ALL
        SELECT date, amountCents, length(trim(note)) > 0 AS hasNote FROM incomes
        WHERE amountCents > 0 AND date >= :start AND date < :end
    """)
    fun candidates(start: Long, end: Long): Flow<List<ReportCandidate>>

    @Query("""
        SELECT
        (SELECT COALESCE(SUM(amountCents), 0) FROM incomes
         WHERE amountCents > 0 AND date >= :start AND date < :end) AS incomeCents,
        (SELECT COALESCE(SUM(amountCents), 0) FROM bills
         WHERE amountCents > 0 AND date >= :start AND date < :end) AS expenseCents
    """)
    suspend fun totals(start: Long, end: Long): PreviousTotals

    @Query("""
        UPDATE monthly_reports SET aiText = :text, pendingInput = NULL
        WHERE month = :month AND aiText IS NULL AND pendingInput IS NOT NULL
    """)
    suspend fun complete(month: String, text: String): Int
}
