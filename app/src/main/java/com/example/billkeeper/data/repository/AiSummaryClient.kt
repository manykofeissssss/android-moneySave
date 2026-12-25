package com.example.billkeeper.data.repository

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import com.example.billkeeper.domain.report.aiSystemPrompt
import java.io.File
import java.net.URI
import java.net.HttpURLConnection
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.json.*

internal val aiStyles = listOf("温柔陪伴", "简洁直接", "专业客观", "轻松幽默")

internal data class AiConfig(
    val enabled: Boolean,
    val endpoint: String,
    val model: String,
    val style: String,
    val includeNotes: Boolean
)

internal fun chatEndpoint(value: String): String {
    val uri = try { URI(value.trim()) } catch (_: Exception) { throw IllegalArgumentException("API 地址格式不正确") }
    require(uri.scheme == "https" && !uri.host.isNullOrBlank() && uri.rawUserInfo == null &&
        uri.rawQuery == null && uri.rawFragment == null) { "请输入 HTTPS API 地址，不含账号、查询参数或片段" }
    val path = uri.path.orEmpty().trimEnd('/')
    return value.trim().trimEnd('/') + when {
        path.endsWith("/chat/completions") -> ""
        path.isEmpty() -> "/v1/chat/completions"
        else -> "/chat/completions"
    }
}

internal class AiPreferences(context: Context) {
    private val preferences = context.getSharedPreferences("ai_summary", Context.MODE_PRIVATE)
    private val keyFile = AtomicFile(File(context.noBackupFilesDir, "ai_api_key"))
    val hasKey: Boolean get() = keyFile.baseFile.exists()

    fun config() = AiConfig(
        preferences.getBoolean("enabled", false),
        preferences.getString("endpoint", "https://api.openai.com/v1").orEmpty(),
        preferences.getString("model", "").orEmpty(),
        preferences.getString("style", aiStyles.first()).orEmpty().takeIf { it in aiStyles } ?: aiStyles.first(),
        preferences.getBoolean("includeNotes", false)
    )

    fun save(config: AiConfig, replacementKey: String) = synchronized(lock) {
        if (config.enabled) {
            chatEndpoint(config.endpoint)
            require(config.model.isNotBlank()) { "请输入模型名称" }
            require(replacementKey.isNotBlank() || readKey() != null) { "请填写 API Key" }
        }
        if (replacementKey.isNotBlank()) {
            require(replacementKey.none { it.isISOControl() }) { "API Key 不能包含换行或控制字符" }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, encryptionKey())
            val bytes = cipher.iv + cipher.doFinal(replacementKey.trim().toByteArray(Charsets.UTF_8))
            val output = keyFile.startWrite()
            try {
                output.write(bytes)
                keyFile.finishWrite(output)
            } catch (e: Exception) {
                keyFile.failWrite(output)
                throw IllegalStateException("保存 API Key 失败，请重试")
            }
        }
        check(preferences.edit().putBoolean("enabled", config.enabled)
            .putString("endpoint", config.endpoint.trim()).putString("model", config.model.trim())
            .putString("style", config.style).putBoolean("includeNotes", config.includeNotes).commit()) {
            "保存 AI 设置失败"
        }
    }

    fun clearKey() = synchronized(lock) {
        keyFile.delete()
        check(preferences.edit().putBoolean("enabled", false).commit()) { "关闭 AI 设置失败，请重试" }
    }

    fun readKey(): String? = synchronized(lock) {
        try {
            val bytes = keyFile.readFully()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, encryptionKey(), GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
            cipher.doFinal(bytes.copyOfRange(12, bytes.size)).toString(Charsets.UTF_8).takeIf { it.isNotBlank() }
        } catch (_: Exception) { null }
    }

    private fun encryptionKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build())
        }.generateKey()
    }

    private companion object {
        const val alias = "billkeeper-ai-api-key"
        val lock = Any()
    }
}

internal fun chatRequest(config: AiConfig, input: String): String = buildJsonObject {
    put("model", config.model)
    put("stream", false)
    putJsonArray("messages") {
        add(buildJsonObject { put("role", "system"); put("content", aiSystemPrompt(config.style)) })
        add(buildJsonObject { put("role", "user"); put("content", input) })
    }
}.toString()

internal fun parseAiText(response: String): String {
    val root = Json.parseToJsonElement(response).jsonObject
    val choice = root["choices"]?.jsonArray?.firstOrNull()?.jsonObject
    val text = choice?.get("message")?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull?.trim()
    require(choice?.get("finish_reason")?.jsonPrimitive?.contentOrNull == "stop" && !text.isNullOrBlank()) {
        "AI 未返回完整文本，请检查模型是否支持 Chat Completions"
    }
    require(text.length <= 2000 && text.none { it.isISOControl() && it != '\n' && it != '\t' && it != '\r' }) {
        "AI 返回内容过长或格式不正确"
    }
    return text
}

internal class AiSummaryClient(private val preferences: AiPreferences) {
    suspend fun generate(config: AiConfig, input: String): String = runInterruptible(Dispatchers.IO) {
        val endpoint = chatEndpoint(config.endpoint)
        require(config.model.isNotBlank()) { "请输入模型名称" }
        require(input.length <= 32000) { "本次数据过多，请减少播报栏目" }
        val key = preferences.readKey() ?: throw IllegalStateException("API Key 不可用，请重新填写并保存")
        val connection = URI(endpoint).toURL().openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 10000
            connection.readTimeout = 30000
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Authorization", "Bearer $key")
            connection.outputStream.use { it.write(chatRequest(config, input).toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            check(code in 200..299) {
                when (code) {
                    401, 403 -> "认证失败，请检查 API Key 和模型权限"
                    429 -> "请求限流或额度不足，请检查服务商账户"
                    in 300..399 -> "接口发生重定向，请直接填写最终 HTTPS 地址"
                    else -> "AI 请求失败（HTTP $code），请检查接口和模型名称"
                }
            }
            val bytes = connection.inputStream.use { stream ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(4096)
                while (true) {
                    val count = stream.read(buffer)
                    if (count < 0) break
                    check(output.size() + count <= 65536) { "AI 响应过大" }
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
            try { parseAiText(bytes.toString(Charsets.UTF_8)) }
            catch (_: Exception) { throw IllegalStateException("AI 未返回可用的完整文本，请检查模型和接口格式") }
        } finally { connection.disconnect() }
    }
}
