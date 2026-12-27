package com.example.billkeeper.data.repository

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import com.example.billkeeper.diagnostics.*
import com.example.billkeeper.domain.report.aiSystemPrompt
import com.example.billkeeper.domain.report.monthlySystemPrompt
import com.example.billkeeper.domain.report.AI_DEFAULT_STYLE
import com.example.billkeeper.domain.report.normalizeAiStyle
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

internal val aiStyles = listOf("幽默", "专业客观")
internal const val MAX_AI_INPUT_CHARS = 32_000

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
        normalizeAiStyle(preferences.getString("style", AI_DEFAULT_STYLE)),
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
            .putString("style", normalizeAiStyle(config.style)).putBoolean("includeNotes", config.includeNotes).commit()) {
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

private fun AiConfig.prompt(monthly: Boolean) = if (monthly) monthlySystemPrompt(style) else aiSystemPrompt(style)

internal fun chatRequest(config: AiConfig, input: String, monthly: Boolean = false): String = buildJsonObject {
    put("model", config.model)
    put("stream", false)
    putJsonArray("messages") {
        add(buildJsonObject { put("role", "system"); put("content", config.prompt(monthly)) })
        add(buildJsonObject { put("role", "user"); put("content", input) })
    }
}.toString()

internal fun parseAiText(response: String, monthly: Boolean = false, onContent: (String) -> Unit = {}): String {
    val root = Json.parseToJsonElement(response).jsonObject
    val choice = root["choices"]?.jsonArray?.firstOrNull()?.jsonObject
    val text = choice?.get("message")?.jsonObject?.get("content")?.jsonPrimitive
        ?.takeIf { it.isString }?.contentOrNull?.also(onContent)?.trim()
    require(choice?.get("finish_reason")?.jsonPrimitive?.contentOrNull == "stop" && !text.isNullOrBlank()) {
        "未收到完整简报，请检查所选模型"
    }
    require(text.length <= 2000 && text.none { it.isISOControl() && it != '\n' && it != '\t' && it != '\r' }) {
        "AI 返回内容过长或格式不正确"
    }
    // Prefer the model's paragraph break. Missing a blank line is not a failed request.
    val clean = text.replace("\r\n", "\n").replace('\r', '\n')
    val paragraphs = clean.split(Regex("""\n[ \t]*\n+""")).filter { it.isNotBlank() }
    val parts = if (paragraphs.size > 1) paragraphs else clean.lines()
    fun String.compact() = lineSequence().map { it.trim() }.joinToString("")
    if (monthly) {
        val blocks = if (parts.size >= 3) parts else clean.split(Regex("""(?<=[。！？])\s*""")).filter { it.isNotBlank() }
        if (blocks.size >= 3) {
            val third = (blocks.size + 1) / 3
            return listOf(blocks.take(third), blocks.drop(third).dropLast(third), blocks.takeLast(third))
                .joinToString("\n\n") { section -> section.joinToString("") { it.compact() } }
        }
    }
    if (parts.size > 1) {
        return parts.first().compact() + "\n\n" + parts.drop(1).joinToString("") { it.compact() }
    }
    val boundary = Regex("""[。！？]+[」”】）]*""").find(clean) ?: return clean
    val start = boundary.range.last + 1
    if (start == clean.length) return clean
    return clean.take(start) + "\n\n" + clean.drop(start).trimStart()
}

internal fun aiTrace(
    trigger: String, config: AiConfig, duration: Long, detailed: Boolean, key: String?,
    input: String, original: String?, displayed: String?, monthly: Boolean = false
): AiTrace {
    // Never serialize configuration, headers, endpoint URLs or the raw server envelope.
    fun safe(value: String?) = if (key.isNullOrBlank()) null else value?.replace(key, "●")
    val include = detailed && !key.isNullOrBlank()
    return AiTrace(
        trigger, normalizeAiStyle(config.style), safe(config.model)?.take(120) ?: "未读取", duration,
        if (include) config.prompt(monthly) else null,
        if (include) safe(input) else null, if (include) safe(original) else null,
        if (include) safe(displayed) else null
    )
}

internal class AiSummaryClient(private val preferences: AiPreferences) {
    suspend fun generate(config: AiConfig, input: String, trigger: String, monthly: Boolean = false): String = runInterruptible(Dispatchers.IO) {
        val token = DebugLog.startTrace()
        val start = System.nanoTime()
        var code: Int? = null
        var secret: String? = null
        var original: String? = null
        fun finish(level: Severity, status: String, text: String? = null) {
            val ms = (System.nanoTime() - start) / 1_000_000
            DebugLog.finishTrace(token, level, "$trigger · $status · $ms 毫秒") { detailed ->
                aiTrace(trigger, config, ms, detailed, secret, input, original, text, monthly)
            }
        }
        DebugLog.debug(Area.AI, "$trigger · 开始生成${normalizeAiStyle(config.style)}简报")
        try {
            request(config, input, monthly, { secret = it }, { code = it }, { original = it }).also {
                finish(Severity.INFO, "生成成功", it)
            }
        } catch (e: Exception) {
            val reason = when {
                e is InterruptedException -> "请求已取消"
                e is java.net.SocketTimeoutException -> "网络超时"
                e is java.net.UnknownHostException -> "无法解析服务地址"
                e is java.io.IOException -> "网络连接异常"
                code == 401 || code == 403 -> "认证或权限失败（$code）"
                code == 429 -> "限流或额度不足（429）"
                code != null && (code ?: 0) !in 200..299 -> "请求失败（$code）"
                code != null -> "回复不完整或格式异常"
                input.length > MAX_AI_INPUT_CHARS -> "账单内容过长"
                else -> "配置或密钥不可用"
            }
            finish(Severity.ERROR, reason)
            throw e
        }
    }

    private fun request(
        config: AiConfig, input: String, monthly: Boolean, onKey: (String) -> Unit,
        onStatus: (Int) -> Unit, onContent: (String) -> Unit
    ): String {
        val endpoint = chatEndpoint(config.endpoint)
        require(config.model.isNotBlank()) { "请输入模型名称" }
        require(input.length <= MAX_AI_INPUT_CHARS) { "账单内容过长，请关闭全部明细或备注后重试" }
        val key = preferences.readKey() ?: throw IllegalStateException("API Key 不可用，请重新填写并保存")
        onKey(key)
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
            connection.outputStream.use { it.write(chatRequest(config, input, monthly).toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            onStatus(code)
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
            return try { parseAiText(bytes.toString(Charsets.UTF_8), monthly, onContent) }
            catch (_: Exception) { throw IllegalStateException("未收到完整简报，请检查所选模型后重试") }
        } finally { connection.disconnect() }
    }
}
