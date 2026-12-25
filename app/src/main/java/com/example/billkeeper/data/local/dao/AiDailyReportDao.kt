package com.example.billkeeper.data.local.dao

import androidx.room.*
import com.example.billkeeper.data.local.entity.AiDailyReport
import kotlinx.coroutines.flow.Flow

@Dao
interface AiDailyReportDao {
    @Query("SELECT * FROM ai_daily_reports WHERE date = :date")
    suspend fun get(date: String): AiDailyReport?

    @Query("SELECT * FROM ai_daily_reports WHERE date = :date")
    fun observe(date: String): Flow<AiDailyReport?>

    @Insert
    suspend fun insert(report: AiDailyReport)

    @Query("UPDATE ai_daily_reports SET attemptedAt = :at WHERE date = :date AND attemptedAt = 0 AND content IS NULL")
    suspend fun claimAttempt(date: String, at: Long): Int

    @Query("UPDATE ai_daily_reports SET content = :content, model = :model, promptVersion = :version, generatedAt = :at WHERE date = :date AND content IS NULL")
    suspend fun complete(date: String, content: String, model: String, version: String, at: Long)
}
