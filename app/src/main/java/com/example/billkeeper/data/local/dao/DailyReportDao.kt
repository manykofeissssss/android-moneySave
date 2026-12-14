package com.example.billkeeper.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.example.billkeeper.data.local.entity.DailyReport
import kotlinx.coroutines.flow.Flow

@Dao
interface DailyReportDao {
    @Query("SELECT * FROM daily_reports ORDER BY date DESC")
    fun observeAll(): Flow<List<DailyReport>>

    @Query("SELECT * FROM daily_reports WHERE date = :date")
    fun observeByDate(date: String): Flow<DailyReport?>

    @Query("SELECT * FROM daily_reports WHERE date = :date")
    suspend fun getByDate(date: String): DailyReport?

    @Insert
    suspend fun insert(report: DailyReport)
}
