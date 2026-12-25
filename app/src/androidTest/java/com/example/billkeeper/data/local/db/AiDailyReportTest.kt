package com.example.billkeeper.data.local.db

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.billkeeper.data.local.entity.BillItem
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
            .addMigrations(AppDatabase.MIGRATION_7_8).build()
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
