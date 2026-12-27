package com.example.billkeeper.data.repository

import android.os.Build
import com.example.billkeeper.BuildConfig
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal data class FeedbackDraft(
    val type: String? = null,
    val importance: String? = null,
    val content: String = ""
) {
    val length get() = content.codePointCount(0, content.length)
    val valid get() = type in types && importance in levels &&
        content.isNotBlank() && length <= LIMIT && '\u0000' !in content

    // Only these five fields leave the device. Supabase supplies the id and timestamp.
    fun payload(version: String, deviceModel: String): String {
        require(valid)
        return buildJsonObject {
            put("type", type)
            put("importance", importance)
            put("content", content.trim())
            put("app_version", version)
            put("device_model", deviceModel)
        }.toString()
    }

    companion object {
        const val LIMIT = 500
        val types = listOf("新增功能", "功能优化", "界面外观", "性能体验", "问题反馈")
        val levels = listOf("重要", "一般")
    }
}

internal enum class FeedbackResult { SENT, UNAVAILABLE, FAILED }

internal object FeedbackRepository {
    suspend fun submit(draft: FeedbackDraft): FeedbackResult = withContext(Dispatchers.IO) {
        if (BuildConfig.FEEDBACK_URL.isBlank() || BuildConfig.FEEDBACK_KEY.isBlank()) {
            return@withContext FeedbackResult.UNAVAILABLE
        }
        val manufacturer = Build.MANUFACTURER.trim()
        val model = Build.MODEL.trim()
        val device = if (model.startsWith(manufacturer, ignoreCase = true)) model else "$manufacturer $model".trim()
        val bytes = draft.payload(BuildConfig.VERSION_NAME, device.ifBlank { "Android" }.take(160))
            .toByteArray(Charsets.UTF_8)
        try {
            val connection = URL("${BuildConfig.FEEDBACK_URL}/rest/v1/feedback").openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.instanceFollowRedirects = false
                connection.connectTimeout = 8_000
                connection.readTimeout = 12_000
                connection.doOutput = true
                connection.setFixedLengthStreamingMode(bytes.size)
                connection.setRequestProperty("apikey", BuildConfig.FEEDBACK_KEY)
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.setRequestProperty("Prefer", "return=minimal")
                connection.outputStream.use { it.write(bytes) }
                when (connection.responseCode) {
                    HttpURLConnection.HTTP_CREATED -> FeedbackResult.SENT
                    401, 403, 404 -> FeedbackResult.UNAVAILABLE
                    else -> FeedbackResult.FAILED
                }
            } finally {
                connection.disconnect()
            }
        } catch (_: IOException) {
            FeedbackResult.FAILED
        } catch (_: SecurityException) {
            FeedbackResult.UNAVAILABLE
        }
    }
}
