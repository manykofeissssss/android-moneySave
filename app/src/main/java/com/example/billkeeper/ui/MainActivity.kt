package com.example.billkeeper.ui

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.os.Process
import androidx.compose.runtime.remember
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableLongStateOf
import com.example.billkeeper.diagnostics.DebugLog
import com.example.billkeeper.diagnostics.Kind
import com.example.billkeeper.diagnostics.Metric
import com.example.billkeeper.diagnostics.monitorPerformance
import com.example.billkeeper.diagnostics.afterNextDraw
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.example.billkeeper.BillKeeperApplication
import com.example.billkeeper.notification.ReminderNotifications
import com.example.billkeeper.background.AppearancePreferences
import com.example.billkeeper.background.BackgroundStyle
import com.example.billkeeper.ui.theme.BillKeeperTheme
import com.example.billkeeper.viewmodel.LedgerViewModel
import com.example.billkeeper.viewmodel.LedgerInsightsViewModel
import com.example.billkeeper.viewmodel.LedgerViewModelFactory
import com.example.billkeeper.viewmodel.DailyLedgerViewModel
import com.example.billkeeper.viewmodel.DailyReportViewModel
import com.example.billkeeper.viewmodel.DailyLedgerViewModelFactory
import com.example.billkeeper.viewmodel.RecurringEntryViewModel
import com.example.billkeeper.viewmodel.RecurringEntryViewModelFactory
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable

class MainActivity : ComponentActivity() {
    private val appearancePreferences by lazy { AppearancePreferences(applicationContext) }
    private val vm: LedgerViewModel by viewModels {
        LedgerViewModelFactory(
            (application as BillKeeperApplication).repository,
            getSharedPreferences("ledger_display", MODE_PRIVATE)
        )
    }
    private val recurringVm: RecurringEntryViewModel by viewModels {
        val app = application as BillKeeperApplication
        RecurringEntryViewModelFactory(app.repository, app.recurringScheduler)
    }
    private val dailyLedgerVm: DailyLedgerViewModel by viewModels {
        DailyLedgerViewModelFactory((application as BillKeeperApplication).repository)
    }
    private val reportVm: DailyReportViewModel by viewModels {
        DailyReportViewModel.factory((application as BillKeeperApplication).repository)
    }
    private val insightsVm: LedgerInsightsViewModel by viewModels {
        LedgerInsightsViewModel.factory((application as BillKeeperApplication).repository)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        ReminderNotifications.reportDateFrom(intent)?.let { reportVm.requestedDate = it }
    }

    private fun trackDraw(kind: Kind, start: Long) {
        val token = DebugLog.startTrace() ?: return
        window.decorView.afterNextDraw {
            val description = when (kind) {
                Kind.COLD -> "从进程启动到应用首帧绘制，包含初始化"
                Kind.HOT -> "从重新进入前台到首次绘制"
                else -> "进程已存在，从页面创建到首次绘制"
            }
            DebugLog.metric(Metric(kind, SystemClock.elapsedRealtime() - start, detail = description), token)
        }
    }

    override fun onRestart() {
        super.onRestart()
        trackDraw(Kind.HOT, SystemClock.elapsedRealtime())
        if (DebugLog.mode.value.recording) window.decorView.invalidate()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val createdAt = SystemClock.elapsedRealtime()
        installSplashScreen()
        super.onCreate(savedInstanceState)
        val app = application as BillKeeperApplication
        val cold = app.firstActivity && createdAt - app.initializedAt <= 1500L
        app.firstActivity = false
        if (cold) trackDraw(Kind.COLD, Process.getStartElapsedRealtime()) else trackDraw(Kind.WARM, createdAt)
        monitorPerformance()
        enableEdgeToEdge()
        if (savedInstanceState == null && (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0) {
            reportVm.requestedDate = ReminderNotifications.reportDateFrom(intent)
        }

        setContent {
            var showSplash by rememberSaveable { mutableStateOf(reportVm.requestedDate == null) }
            val appearanceSettings by appearancePreferences.settings.collectAsStateWithLifecycle(
                initialValue = appearancePreferences.initialSettings
            )
            val darkTheme = isSystemInDarkTheme()

            BillKeeperTheme(
                darkTheme = darkTheme,
                themeSeedArgb = appearanceSettings.themeSeedArgb.takeUnless { darkTheme },
                backgroundColorArgb = appearanceSettings.backgroundColorArgb.takeIf {
                    !darkTheme && appearanceSettings.backgroundStyle == BackgroundStyle.SOLID_COLOR
                }
            ) {
                if (showSplash && reportVm.requestedDate == null) {
                    var splashStart by remember { mutableLongStateOf(0L) }
                    val splashToken = remember { DebugLog.startTrace() }
                    DisposableEffect(Unit) {
                        if (splashToken != null) window.decorView.afterNextDraw {
                            splashStart = SystemClock.elapsedRealtime()
                        }
                        onDispose { }
                    }
                    SplashScreen(onFinish = {
                        if (showSplash) {
                            if (splashStart != 0L) DebugLog.metric(
                                Metric(Kind.SPLASH, SystemClock.elapsedRealtime() - splashStart,
                                    detail = "从启动页首次绘制到跳过或倒计时结束"), splashToken)
                            showSplash = false
                        }
                    })
                } else {
                    LaunchedEffect(Unit) { showSplash = false }
                    BillKeeperApp(
                        vm = vm,
                        recurringVm = recurringVm,
                        dailyLedgerVm = dailyLedgerVm,
                        reportVm = reportVm,
                        insightsVm = insightsVm,
                        appearanceSettings = appearanceSettings,
                        appearancePreferences = appearancePreferences,
                        darkTheme = darkTheme
                    )
                }
            }
        }
    }
}
