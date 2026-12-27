package com.example.billkeeper.viewmodel

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DefaultNotesTest {
    private val prefs = ApplicationProvider.getApplicationContext<Context>()
        .getSharedPreferences("test_default_notes", Context.MODE_PRIVATE)
    private val app = object : Application() {
        override fun getSharedPreferences(name: String, mode: Int) = prefs
    }

    @After fun clean() {
        prefs.edit().clear().commit()
    }

    @Test fun identicalNamesHaveIndependentDefaultsAfterReopening() {
        val vm = DefaultNotesViewModel(app)
        vm.save(false, "其他", " 临时支出 ")
        vm.save(true, "其他", "闲置转卖")
        val reopened = DefaultNotesViewModel(app)
        assertEquals("临时支出", reopened.note(false, "其他"))
        assertEquals("闲置转卖", reopened.note(true, "其他"))
        assertEquals("", reopened.note(false, "餐饮"))
    }

    @Test fun replacingAndRemovingOneDefaultLeavesTheRestAlone() {
        val vm = DefaultNotesViewModel(app)
        vm.save(false, "餐饮", "早餐")
        vm.save(false, "交通", "公交")
        vm.save(false, "餐饮", "午餐")
        assertEquals("午餐", vm.note(false, "餐饮"))
        vm.save(false, "餐饮", "  \n")
        assertEquals("", vm.note(false, "餐饮"))
        val reopened = DefaultNotesViewModel(app)
        assertEquals("", reopened.note(false, "餐饮"))
        assertEquals("公交", reopened.note(false, "交通"))
    }
}
