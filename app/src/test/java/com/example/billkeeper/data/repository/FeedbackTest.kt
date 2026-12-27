package com.example.billkeeper.data.repository

import com.example.billkeeper.viewmodel.cooldownSeconds
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.*
import org.junit.Test

class FeedbackTest {
    private val example = FeedbackDraft("功能优化", "一般", "  记一笔\n添加 \"备注\" 💡  ")

    @Test fun incompleteFormsAndObsoleteOptionsAreRejected() {
        assertFalse(example.copy(type = null).valid)
        assertFalse(example.copy(type = "其他").valid)
        assertFalse(example.copy(importance = null).valid)
        assertFalse(example.copy(importance = "默认").valid)
        assertFalse(example.copy(content = " \n\t　").valid)
        assertFalse(example.copy(content = "\u0000").valid)
        val limit = "💡".repeat(500)
        assertTrue(example.copy(content = limit).valid)
        assertFalse(example.copy(content = limit + "字").valid)
    }

    @Test fun onlySendAgreedFieldsAndPreserveUserText() {
        val json = Json.parseToJsonElement(example.payload("2.50", "Test Device")).jsonObject
        assertEquals(setOf("type", "importance", "content", "app_version", "device_model"), json.keys)
        assertEquals(example.content.trim(), json.getValue("content").jsonPrimitive.content)
        assertEquals("Test Device", json.getValue("device_model").jsonPrimitive.content)
        assertEquals("2.50", json.getValue("app_version").jsonPrimitive.content)
    }

    @Test fun cooldownExpiresAtOneMinuteAndRecoversFromClockRollback() {
        assertEquals(60, cooldownSeconds(1000L, 1000L))
        assertEquals(1, cooldownSeconds(1000L, 60999L))
        assertEquals(0, cooldownSeconds(1000L, 61000L))
        assertEquals(0, cooldownSeconds(1000L, 999L))
    }
}
