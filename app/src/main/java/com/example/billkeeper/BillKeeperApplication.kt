package com.example.billkeeper

import android.app.Application
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.billkeeper.diagnostics.Area
import com.example.billkeeper.diagnostics.DebugLog
import com.example.billkeeper.diagnostics.Kind
import com.example.billkeeper.diagnostics.Metric
import com.example.billkeeper.diagnostics.StageTimer
import com.example.billkeeper.diagnostics.elapsedMs
import com.example.billkeeper.diagnostics.timeDatabase
import com.example.billkeeper.background.RecurringWorkScheduler
import com.example.billkeeper.data.local.db.AppDatabase
import com.example.billkeeper.data.repository.LedgerRepository
import com.example.billkeeper.data.repository.MonthlyReportRepository
import com.example.billkeeper.notification.ReminderNotifications
import com.example.billkeeper.notification.ReminderScheduler

class BillKeeperApplication : Application() {
    internal var firstActivity = true
    internal var initializedAt = 0L
        private set

    override fun onCreate() {
        val begin = System.nanoTime()
        super.onCreate()
        DebugLog.initialize(noBackupFilesDir)
        val beforeChannels = elapsedMs(begin)
        val stages = if (DebugLog.mode.value.recording) StageTimer() else null
        ReminderNotifications.createChannel(this)
        stages?.mark("通知渠道")
        ReminderScheduler(this).syncSchedules(source = "进程启动补发")
        stages?.mark("提醒调度")
        recurringScheduler.startPeriodicChecks()
        recurringScheduler.enqueueImmediateCheck()
        stages?.mark("周期任务注册")
        initializedAt = android.os.SystemClock.elapsedRealtime()
        if (stages != null) {
            val duration = elapsedMs(begin)
            val token = DebugLog.startTrace()
            val detail = "基础初始化  $beforeChannels 毫秒\n$stages\n异步任务只计注册耗时"
            android.os.Handler(mainLooper).postDelayed({
                val kind = if (firstActivity) Kind.BACKGROUND else Kind.INIT
                DebugLog.metric(Metric(kind, duration, detail = detail), token)
            }, 1500L)
        }
    }

    val database: AppDatabase by lazy {
        Room.databaseBuilder(this, AppDatabase::class.java, "billkeeper.db")
            .addMigrations(
                AppDatabase.MIGRATION_1_2.logged(),
                AppDatabase.MIGRATION_2_3.logged(),
                AppDatabase.MIGRATION_3_4.logged(),
                AppDatabase.MIGRATION_4_5.logged(),
                AppDatabase.MIGRATION_5_6.logged(),
                AppDatabase.MIGRATION_6_7.logged(),
                AppDatabase.MIGRATION_7_8.logged(),
                AppDatabase.MIGRATION_8_9.logged(),
                AppDatabase.MIGRATION_9_10.logged()
            )
            .build()
    }

    val repository: LedgerRepository by lazy {
        LedgerRepository(database)
    }

    internal val monthlyReports by lazy { MonthlyReportRepository(database) }

    val recurringScheduler: RecurringWorkScheduler by lazy {
        RecurringWorkScheduler(this)
    }
}

private fun Migration.logged() = object : Migration(startVersion, endVersion) {
    override fun migrate(db: SupportSQLiteDatabase) {
        try {
            timeDatabase("数据库迁移 $startVersion → $endVersion") { this@logged.migrate(db) }
            DebugLog.info(Area.DATABASE, "已执行迁移脚本 $startVersion → $endVersion")
        } catch (e: Exception) {
            DebugLog.error(Area.DATABASE, "迁移 $startVersion → $endVersion 失败（${e.javaClass.simpleName}）")
            throw e
        }
    }
}
