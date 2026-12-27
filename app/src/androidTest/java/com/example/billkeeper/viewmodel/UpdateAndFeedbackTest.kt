package com.example.billkeeper.viewmodel

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.billkeeper.data.repository.AppUpdate
import com.example.billkeeper.data.repository.FeedbackDraft
import com.example.billkeeper.data.repository.FeedbackResult
import com.example.billkeeper.data.repository.UpdateCheck
import java.time.ZonedDateTime
import kotlinx.coroutines.CompletableDeferred
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UpdateAndFeedbackTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val prefs = context.getSharedPreferences("test_update_and_feedback", Context.MODE_PRIVATE)
    private val app = object : Application() {
        override fun getSharedPreferences(name: String, mode: Int) = prefs
    }
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @After fun clean() {
        prefs.edit().clear().commit()
    }

    @Test fun manualChecksBypassAllModesAndLeaveWeeklyPromptUntouched() {
        instrumentation.runOnMainSync {
            val available = AppUpdate("v9.99", "", "", 100L)
            for (frequency in UpdateFrequency.entries) {
                var calls = 0
                val vm = AppUpdateViewModel(app) { calls++; available }
                vm.selectFrequency(frequency)
                val before = prefs.all.toMap()
                vm.checkManually()
                assertEquals(available, vm.manualResult)
                assertNull(vm.update)
                vm.onPromptShown(available)
                vm.dismiss()
                assertEquals(before, prefs.all)
                vm.checkOnStart()
                if (frequency == UpdateFrequency.OFF) {
                    assertEquals(1, calls)
                    assertNull(vm.update)
                } else {
                    assertEquals(2, calls)
                    assertEquals(available, vm.update)
                    vm.onPromptShown(available)
                    val after = prefs.all.toMap()
                    assertNotEquals(before, after)
                    vm.dismiss()
                    vm.checkManually()
                    assertEquals(available, vm.manualResult)
                    assertEquals(after, prefs.all)
                }
                prefs.edit().clear().apply()
            }
        }
    }

    @Test fun doubleTapAndLeavingSettingsDoNotLeakAResultToHome() {
        instrumentation.runOnMainSync {
            val reply = CompletableDeferred<UpdateCheck>()
            var requests = 0
            val vm = AppUpdateViewModel(app) { requests++; reply.await() }
            vm.checkManually()
            vm.checkManually()
            assertEquals(1, requests)
            vm.leaveSettings()
            reply.complete(UpdateCheck.Current)
            assertNull(vm.manualResult)
            assertNull(vm.update)
            assertFalse(vm.checkingManually)
        }
    }

    @Test fun draftSurvivesFailureAndClearsOnlyOnceAfterSuccess() {
        instrumentation.runOnMainSync {
            val data = FeedbackDraft("性能体验", "重要", "测试草稿")
            val vm = FeedbackViewModel(app) { FeedbackResult.FAILED }
            vm.edit(data)
            vm.submit()
            assertEquals(FeedbackResult.FAILED, vm.result)
            val reply = CompletableDeferred<FeedbackResult>()
            var requests = 0
            val retry = FeedbackViewModel(app) { requests++; reply.await() }
            assertEquals(data, retry.draft)
            retry.submit()
            retry.submit()
            assertTrue(retry.submitting)
            assertEquals(1, requests)
            reply.complete(FeedbackResult.SENT)
            assertEquals(FeedbackResult.SENT, retry.result)
            val reopened = FeedbackViewModel(app) { requests++; FeedbackResult.SENT }
            assertEquals(FeedbackDraft(), reopened.draft)
            reopened.edit(data)
            reopened.submit()
            assertEquals(1, requests)
        }
    }

    @Test fun onlyTwoSuccessfulRequestsPerLocalDayAcrossReopening() {
        instrumentation.runOnMainSync {
            var time = ZonedDateTime.parse("2026-12-31T23:55:00+08:00")
            var calls = 0
            val draft = FeedbackDraft("功能优化", "一般", "测试每日限额")
            fun open() = FeedbackViewModel(app, { time }) {
                calls++
                if (calls == 2) FeedbackResult.FAILED else FeedbackResult.SENT
            }

            val vm = open()
            vm.edit(draft)
            vm.submit()
            time = time.plusMinutes(1)
            vm.edit(draft)
            vm.submit()
            assertEquals(FeedbackResult.FAILED, vm.result)
            assertEquals(1, vm.usage.sentToday(time))
            vm.submit()
            assertEquals(2, vm.usage.sentToday(time))
            assertEquals(3, calls)

            time = time.plusMinutes(3)
            vm.edit(draft)
            val reopened = open()
            reopened.submit()
            assertEquals(3, calls)
            assertEquals(draft, reopened.draft)
            time = time.plusMinutes(1)
            reopened.submit()
            assertEquals(4, calls)
            assertEquals(1, reopened.usage.sentToday(time))
            assertEquals(FeedbackDraft(), reopened.draft)
        }
    }

    @Test fun previousBuildsLastSuccessCountsAndCooldownCrossesMidnight() {
        instrumentation.runOnMainSync {
            var time = ZonedDateTime.parse("2026-12-27T23:59:30+08:00")
            prefs.edit().putLong("last_sent", time.minusMinutes(1).toInstant().toEpochMilli()).apply()
            var calls = 0
            val vm = FeedbackViewModel(app, { time }) { calls++; FeedbackResult.SENT }
            val draft = FeedbackDraft("功能优化", "重要", "测试跨日冷却")
            assertEquals(1, vm.usage.sentToday(time))
            vm.edit(draft)
            vm.submit()
            assertEquals(2, vm.usage.sentToday(time))
            time = time.plusSeconds(30)
            assertEquals(0, vm.usage.sentToday(time))
            vm.edit(draft)
            vm.submit()
            assertEquals(1, calls)
            time = time.plusSeconds(30)
            vm.submit()
            assertEquals(2, calls)
            assertEquals(1, vm.usage.sentToday(time))
        }
    }
}
