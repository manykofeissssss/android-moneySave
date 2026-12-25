package com.example.billkeeper.data.repository

import android.content.Context
import android.content.ContextWrapper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class AiPreferencesTest {
    @Test fun secretIsEncryptedSurvivesReopeningAndCanBeCleared() {
        val app = ApplicationProvider.getApplicationContext<Context>()
        val testContext = object : ContextWrapper(app) {
            override fun getSharedPreferences(name: String, mode: Int) = super.getSharedPreferences("ai_test_$name", mode)
            override fun getNoBackupFilesDir(): File = File(app.noBackupFilesDir, "ai-test").apply { mkdirs() }
        }
        val preferences = AiPreferences(testContext)
        preferences.clearKey()
        val secret = "test-only-secret-not-a-real-key"
        try {
            val config = AiConfig(true, "https://example.com/v1", "model", "温柔陪伴", false)
            preferences.save(config, secret)
            assertEquals(secret, AiPreferences(testContext).readKey())
            assertEquals(config, AiPreferences(testContext).config())
            val bytes = File(testContext.noBackupFilesDir, "ai_api_key").readBytes()
            assertFalse(bytes.toString(Charsets.UTF_8).contains(secret))
            preferences.save(config.copy(style = "简洁直接"), "")
            assertEquals(secret, preferences.readKey())
            preferences.clearKey()
            assertNull(preferences.readKey())
            assertFalse(preferences.config().enabled)
            assertFalse(preferences.hasKey)
        } finally { preferences.clearKey() }
    }
}
