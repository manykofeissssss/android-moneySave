package com.example.billkeeper.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.example.billkeeper.data.local.entity.IncomeItem
import com.example.billkeeper.data.model.CategorySummary
import kotlinx.coroutines.flow.Flow

@Dao
interface IncomeDao {
    @Query("SELECT * FROM incomes WHERE date >= :startMs AND date < :endExclusiveMs ORDER BY date DESC, id DESC")
    suspend fun getIncomesSnapshot(startMs: Long, endExclusiveMs: Long): List<IncomeItem>

    @Insert
    suspend fun insert(income: IncomeItem)

    @Update
    suspend fun update(income: IncomeItem)

    @Delete
    suspend fun delete(income: IncomeItem)

    @Query("SELECT * FROM incomes WHERE id = :id")
    suspend fun getById(id: Int): IncomeItem?

    @Query("SELECT * FROM incomes ORDER BY date DESC")
    fun getAll(): Flow<List<IncomeItem>>

    @Query("SELECT * FROM incomes WHERE date >= :startMs AND date < :endMs ORDER BY date DESC")
    fun getByMonth(startMs: Long, endMs: Long): Flow<List<IncomeItem>>

    @Query("SELECT COUNT(*) FROM incomes WHERE date >= :startMs AND date < :endMs")
    fun countByMonth(startMs: Long, endMs: Long): Flow<Int>

    @Query("""
        SELECT * FROM incomes WHERE date >= :startMs AND date < :endMs
        ORDER BY date DESC, id DESC LIMIT :limit OFFSET :offset
    """)
    fun monthPage(startMs: Long, endMs: Long, limit: Int, offset: Int): Flow<List<IncomeItem>>

    @Query("SELECT source AS category, SUM(amountCents) AS totalCents FROM incomes WHERE date >= :startMs AND date < :endMs GROUP BY source ORDER BY totalCents DESC, source ASC")
    fun getSourceSummaryByMonth(startMs: Long, endMs: Long): Flow<List<CategorySummary>>

    @Query("SELECT COALESCE(SUM(amountCents), 0) FROM incomes")
    fun getTotalIncome(): Flow<Long>

    @Query("SELECT COALESCE(SUM(amountCents), 0) FROM incomes")
    suspend fun getTotalIncomeSnapshot(): Long

    @Query("SELECT COALESCE(SUM(amountCents), 0) FROM incomes WHERE date >= :startMs AND date < :endMs")
    fun getTotalIncomeByMonth(startMs: Long, endMs: Long): Flow<Long>
}
