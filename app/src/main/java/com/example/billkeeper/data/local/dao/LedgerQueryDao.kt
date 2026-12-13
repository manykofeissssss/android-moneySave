package com.example.billkeeper.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import com.example.billkeeper.data.model.DatedAmount
import com.example.billkeeper.data.model.LedgerEntry
import kotlinx.coroutines.flow.Flow

@Dao
interface LedgerQueryDao {
    // instr 将 % 和 _ 等符号作为普通文本，便于按原始备注搜索。
    @Query(
        """
        SELECT id, isIncome, category, amountCents, date, note FROM (
            SELECT id, 0 AS isIncome, category, amountCents, date, note FROM bills
            UNION ALL
            SELECT id, 1 AS isIncome, source AS category, amountCents, date, note FROM incomes
        ) AS entries
        WHERE date >= :startMs AND date < :endExclusiveMs
          AND amountCents BETWEEN :minCents AND :maxCents
          AND (:isIncome IS NULL OR isIncome = :isIncome)
          AND (:category IS NULL OR category = :category)
          AND (:keyword = '' OR instr(lower(note), lower(:keyword)) > 0
                             OR instr(lower(category), lower(:keyword)) > 0)
        ORDER BY date DESC, id DESC, isIncome ASC
        """
    )
    fun search(
        startMs: Long,
        endExclusiveMs: Long,
        minCents: Long,
        maxCents: Long,
        isIncome: Boolean?,
        category: String?,
        keyword: String
    ): Flow<List<LedgerEntry>>

    @Query(
        """
        SELECT date, amountCents, 0 AS isIncome FROM bills
        WHERE date >= :startMs AND date < :endExclusiveMs
        UNION ALL
        SELECT date, amountCents, 1 AS isIncome FROM incomes
        WHERE date >= :startMs AND date < :endExclusiveMs
        """
    )
    fun amountsBetween(startMs: Long, endExclusiveMs: Long): Flow<List<DatedAmount>>
}
