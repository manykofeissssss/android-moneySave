package com.example.billkeeper.data.local.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.billkeeper.data.local.entity.BillItem
import com.example.billkeeper.data.local.entity.IncomeItem
import com.example.billkeeper.data.repository.*
import com.example.billkeeper.domain.report.*
import java.time.Clock
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MonthlyReportRepositoryTest {
    private val app = ApplicationProvider.getApplicationContext<Context>()
    private val clock = Clock.fixed(Instant.parse("2027-01-01T04:00:00Z"), ZoneId.of("Asia/Shanghai"))
    private val current = YearMonth.now(clock)
    private val previous = current.minusMonths(1)
    private val start = previous.startMillis(clock.zone)
    private fun memory() = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).build()

    @Test fun selectionThresholdAndImmutableArchivesSurviveRemovedBills() = runBlocking {
        val db = memory()
        try {
            val repo = MonthlyReportRepository(db)
            assertNull(repo.prompt(current, 0, clock))
            val old = previous.minusMonths(20)
            val bill = BillItem(1, "购物", 5000, start, "相机配件")
            val income = IncomeItem(1, "工资", 4999, start + 10, "个人信息")
            db.billDao().insert(bill)
            db.incomeDao().insert(income)
            db.incomeDao().insert(IncomeItem(2, "兼职", 6500, old.startMillis(clock.zone)))
            db.billDao().insert(bill.copy(id = 2, date = current.startMillis(clock.zone)))
            val preview = repo.prompt(current, 5000, clock)!!
            assertEquals(previous, preview.month)
            assertEquals(1, preview.matches)
            assertEquals(1, preview.withNotes)
            assertEquals(2, repo.prompt(current, 0, clock)!!.matches)
            assertEquals(listOf(previous, old), repo.choices(flowOf(0L), clock).first().map { it.month })
            val local = suspend { repo.obtain(previous, MonthlyOptions(), null, clock) { _, _ -> error("Unexpected AI") } }
            local()
            val frozen = db.monthlyReportDao().find(previous.toString())!!
            assertNull(frozen.aiText)
            assertNull(repo.prompt(current, 0, clock))
            db.billDao().delete(bill)
            db.incomeDao().delete(income)
            local()
            assertEquals(frozen, db.monthlyReportDao().find(previous.toString()))
            val list = repo.choices(flowOf(5000L), clock).first()
            assertEquals(5000L, list.first().saved!!.expenseCents)
            assertEquals(2, list.size)
            repo.obtain(old, MonthlyOptions(), null, clock) { _, _ -> error("Unexpected AI") }
            for (month in listOf(current, current.plusMonths(1), previous.minusMonths(1))) {
                val error = runCatching { repo.obtain(month, MonthlyOptions(), null, clock) { _, _ -> "" } }.exceptionOrNull()
                assertTrue(error is MonthUnavailable)
            }
        } finally { db.close() }
    }

    @Test fun failedAnalysisRetriesFrozenInputAndRemovesNotesAfterSuccess() = runBlocking {
        val db = memory()
        try {
            val repo = MonthlyReportRepository(db)
            val bill = BillItem(1, "娱乐", 5000, start, "桌球")
            db.billDao().insert(bill)
            db.incomeDao().insert(IncomeItem(1, "其他", 1000, start - 1))
            var first = ""
            val failure = runCatching {
                repo.obtain(previous, MonthlyOptions(5000, true), "幽默", clock) { input, _ ->
                    first = input
                    error("offline")
                }
            }
            assertTrue(failure.isFailure)
            val frozen = db.monthlyReportDao().find(previous.toString())!!
            assertEquals(1000L, frozen.facts().previousIncome)
            assertEquals(first, frozen.pendingInput)
            assertTrue(first.contains("桌球"))
            db.billDao().update(bill.copy(amountCents = 100, note = "修改后"))
            assertTrue(runCatching { repo.retry(previous, false) { _, _ -> "不应发出" } }.isFailure)
            repo.obtain(previous, MonthlyOptions(), "幽默", clock) { _, _ -> error("禁止自动重试") }
            repo.retry(previous, true) { input, style ->
                assertEquals(first, input)
                assertEquals("幽默", style)
                "原始解读"
            }
            repo.retry(previous, true) { _, _ -> error("不能重复生成") }
            assertEquals(frozen.copy(aiText = "原始解读", pendingInput = null), db.monthlyReportDao().find(previous.toString()))
        } finally { db.close() }
    }

    @Test fun tooLargeDoesNotFreezeOrSendAndDoubleTapOnlyRequestsOnce() = runBlocking {
        val db = memory()
        try {
            val repo = MonthlyReportRepository(db)
            db.billDao().insert(BillItem(1, "娱乐", 5000, start, "字".repeat(32001)))
            val error = runCatching {
                repo.obtain(previous, MonthlyOptions(0, true), "专业客观", clock) { _, _ -> error("未拦截") }
            }.exceptionOrNull()
            assertTrue(error is MonthlyInputTooLong)
            assertNull(db.monthlyReportDao().find(previous.toString()))
            var calls = 0
            List(3) {
                async {
                    repo.obtain(previous, MonthlyOptions(0, false), "专业客观", clock) { _, _ ->
                        calls++
                        delay(30)
                        "成功"
                    }
                }
            }.awaitAll()
            assertEquals(1, calls)
            assertEquals("成功", db.monthlyReportDao().find(previous.toString())!!.aiText)
        } finally { db.close() }
    }

    @Test fun upgradesVersionNineWithoutLosingLedgerOrReports() {
        val name = "month-migration-9-10.db"
        val file = app.getDatabasePath(name)
        app.deleteDatabase(name)
        file.parentFile?.mkdirs()
        try {
            val schema = InstrumentationRegistry.getInstrumentation().context.assets
                .open("com.example.billkeeper.data.local.db.AppDatabase/9.json")
                .bufferedReader().use { JSONObject(it.readText()).getJSONObject("database") }
            SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
                val entities = schema.getJSONArray("entities")
                for (i in 0 until entities.length()) {
                    val entity = entities.getJSONObject(i)
                    val table = entity.getString("tableName")
                    fun statement(sql: String) = db.execSQL(sql.replace("${'$'}{TABLE_NAME}", table))
                    statement(entity.getString("createSql"))
                    val indices = entity.getJSONArray("indices")
                    for (j in 0 until indices.length()) statement(indices.getJSONObject(j).getString("createSql"))
                }
                db.execSQL("INSERT INTO bills (id, category, amountCents, date, note) VALUES (1, '测试', 3000, $start, '')")
                db.execSQL("INSERT INTO daily_reports (date, createdAt, totalCents, topExpenses, budgetAlerts, incomeCents) VALUES ('2026-12-01', 0, 3000, '', '', 1000)")
                db.version = 9
            }
            val upgraded = Room.databaseBuilder(app, AppDatabase::class.java, name)
                .addMigrations(AppDatabase.MIGRATION_9_10).build()
            try {
                runBlocking {
                    assertEquals(3000L, upgraded.billDao().getById(1)!!.amountCents)
                    assertEquals(1000L, upgraded.dailyReportDao().getByDate("2026-12-01")!!.incomeCents)
                    assertTrue(upgraded.monthlyReportDao().index().first().isEmpty())
                }
            } finally { upgraded.close() }
        } finally { app.deleteDatabase(name) }
    }
}
