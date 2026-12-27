package com.example.billkeeper.data.local.db

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.billkeeper.data.local.entity.BillItem
import com.example.billkeeper.data.local.entity.IncomeItem
import com.example.billkeeper.data.repository.LedgerRepository
import com.example.billkeeper.domain.report.ReportOptions
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import android.database.sqlite.SQLiteDatabase
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class AiDailyReportTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test fun migrationFromEightPreservesAiTextAndLeavesOldIncomeUnknown() = runBlocking {
        val name = "ai-migration-8-9.db"
        context.deleteDatabase(name)
        val file = context.getDatabasePath(name)
        file.parentFile?.mkdirs()
        val schema = InstrumentationRegistry.getInstrumentation().context.assets
            .open("com.example.billkeeper.data.local.db.AppDatabase/8.json")
            .bufferedReader().use { JSONObject(it.readText()).getJSONObject("database") }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { database ->
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val table = entity.getString("tableName")
                database.execSQL(entity.getString("createSql").replace("${'$'}{TABLE_NAME}", table))
                val indices = entity.getJSONArray("indices")
                for (j in 0 until indices.length()) {
                    database.execSQL(indices.getJSONObject(j).getString("createSql").replace("${'$'}{TABLE_NAME}", table))
                }
            }
            database.execSQL("INSERT INTO daily_reports VALUES ('2026-12-24', 123, 456, '旧明细', '')")
            database.execSQL("INSERT INTO ai_daily_reports VALUES ('2026-12-24', '{}', 7, 0, '旧版 AI 原文', 'model', 'daily-v1', 123, 123)")
            database.version = 8
        }
        val db = Room.databaseBuilder(context, AppDatabase::class.java, name).addMigrations(AppDatabase.MIGRATION_8_9, AppDatabase.MIGRATION_9_10).build()
        try {
            assertNull(db.dailyReportDao().getByDate("2026-12-24")?.incomeCents)
            assertEquals("旧版 AI 原文", db.aiDailyReportDao().get("2026-12-24")?.content)
        } finally { db.close(); context.deleteDatabase(name) }
    }

    @Test fun incomeOnlyDayHonorsDateBoundariesAndKeepsArchivedIncome() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val repo = LedgerRepository(db)
            val date = LocalDate.of(2026, 12, 25)
            val start = date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val end = date.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val income = IncomeItem(1, "报销", 2000, start, "收入备注不上传")
            repo.insertIncome(income)
            repo.insertIncome(income.copy(id = 2, amountCents = 9999, date = start - 1))
            repo.insertIncome(income.copy(id = 3, amountCents = 9999, date = end))
            val saved = requireNotNull(repo.getOrCreateDailyReport(date, ReportOptions(), aiIncludeNotes = true))
            assertEquals(2000L, saved.incomeCents)
            assertEquals(0L, saved.totalCents)
            val input = requireNotNull(repo.aiReport(date.toString())).input
            assertTrue(input.contains("报销"))
            assertFalse(input.contains("收入备注不上传"))
            assertFalse(input.contains("99.99"))
            repo.updateIncome(income.copy(amountCents = 3000))
            assertEquals(saved, repo.getOrCreateDailyReport(date, ReportOptions(), aiIncludeNotes = true))
            assertEquals(input, repo.aiReport(date.toString())?.input)
            val preview = requireNotNull(repo.previewAiInput(date, ReportOptions(), true))
            assertTrue(preview.contains("当日收入：30元"))
        } finally { db.close() }
    }

    @Test fun reportsMeasureRealWorkWithoutRepeatedQueriesOnCacheHit() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val repo = LedgerRepository(db)
            val date = LocalDate.of(2026, 12, 25)
            val epoch = date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            repo.insertIncome(IncomeItem(1, "测试", 100, epoch, "私人备注"))
            val steps = mutableListOf<String>()
            val report = repo.getOrCreateDailyReport(date, ReportOptions(), aiIncludeNotes = false,
                onStage = { steps.add(it) })
            assertNotNull(report)
            assertEquals(listOf("查询收支和预算", "统计收入和支出", "保存本地简报", "整理 AI 输入"), steps)
            val cached = repo.getOrCreateDailyReport(date, ReportOptions(), aiIncludeNotes = false,
                onStage = { error("已归档的简报不应重新计时生成步骤") })
            assertEquals(report, cached)
        } finally { db.close() }
    }

    @Test fun migrationFromSevenKeepsArchivedReports() = runBlocking {
        val name = "ai-migration-7-8.db"
        context.deleteDatabase(name)
        val file = context.getDatabasePath(name)
        file.parentFile?.mkdirs()
        val schema = InstrumentationRegistry.getInstrumentation().context.assets.open("com.example.billkeeper.data.local.db.AppDatabase/7.json")
            .bufferedReader().use { JSONObject(it.readText()).getJSONObject("database") }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { database ->
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val table = entity.getString("tableName")
                database.execSQL(entity.getString("createSql").replace("${'$'}{TABLE_NAME}", table))
                val indices = entity.getJSONArray("indices")
                for (j in 0 until indices.length()) {
                    database.execSQL(indices.getJSONObject(j).getString("createSql").replace("${'$'}{TABLE_NAME}", table))
                }
            }
            database.execSQL("INSERT INTO daily_reports VALUES ('2026-12-24', 123, 456, '旧明细', '旧预算')")
            database.version = 7
        }
        val db = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addMigrations(AppDatabase.MIGRATION_7_8, AppDatabase.MIGRATION_8_9, AppDatabase.MIGRATION_9_10).build()
        try {
            val old = requireNotNull(db.dailyReportDao().getByDate("2026-12-24"))
            assertEquals(456L, old.totalCents)
            assertEquals("旧明细", old.topExpenses)
            assertEquals("旧预算", old.budgetAlerts)
            assertNull(db.aiDailyReportDao().get(old.date))
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
    }

    @Test fun inputAndOutputAreImmutableAcrossBillEditsAndRetries() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val repo = LedgerRepository(db)
            val date = LocalDate.of(2026, 12, 25)
            val bill = BillItem(1, "餐饮", 1234, date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(), "私人描述")
            repo.insertBill(bill)
            val report = repo.getOrCreateDailyReport(date, ReportOptions(), aiIncludeNotes = false)
            val snapshot = requireNotNull(repo.aiReport(date.toString()))
            assertFalse(snapshot.input.contains("私人描述"))
            repo.updateBill(bill.copy(amountCents = 9999, note = "修改过的描述"))
            assertEquals(report, repo.getOrCreateDailyReport(date, ReportOptions(), aiIncludeNotes = true))
            assertEquals(snapshot, repo.aiReport(date.toString()))
            assertTrue(repo.claimAiAttempt(date.toString()))
            assertFalse(repo.claimAiAttempt(date.toString()))
            repo.completeAiReport(date.toString(), "第一次", "model", "v1")
            repo.completeAiReport(date.toString(), "重复结果", "model2", "v2")
            assertEquals("第一次", repo.aiReport(date.toString())?.content)
            assertEquals("model", repo.aiReport(date.toString())?.model)
        } finally { db.close() }
    }

    @Test fun scheduledAndPreviewInputsAgreeWithoutExpandingTheLocalRanking() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val repo = LedgerRepository(db)
            val date = LocalDate.of(2026, 12, 26)
            val time = date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            for (id in 1..5) repo.insertBill(BillItem(id, "饮品", 100L * id, time, "饮品备注$id"))
            repo.insertIncome(IncomeItem(1, "兼职", 2000L, time, "收入备注"))
            val options = ReportOptions(allExpensesForAi = true)
            val preview = requireNotNull(repo.previewAiInput(date, options, false))
            val local = requireNotNull(repo.getOrCreateDailyReport(date, options, aiIncludeNotes = false))
            val snapshot = requireNotNull(repo.aiReport(date.toString()))
            assertEquals(preview, snapshot.input)
            assertEquals(5, preview.lines().count { "「饮品」" in it })
            assertTrue("当日结余：5元" in preview)
            assertFalse("备注" in preview)
            assertEquals(3, local.topExpenses.lines().size)
            assertFalse("饮品备注1" in local.topExpenses)
            assertTrue("饮品备注5" in local.topExpenses)
        } finally { db.close() }
    }

    @Test fun previewsDoNotArchiveAndDisabledAiDoesNotStoreInputs() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val repo = LedgerRepository(db)
            val date = LocalDate.of(2026, 12, 25)
            repo.insertBill(BillItem(1, "交通", 100, date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(), "地铁"))
            assertNotNull(repo.previewAiInput(date, ReportOptions(), false))
            assertNull(db.dailyReportDao().getByDate(date.toString()))
            repo.getOrCreateDailyReport(date, ReportOptions())
            assertNull(repo.aiReport(date.toString()))
        } finally { db.close() }
    }
}
