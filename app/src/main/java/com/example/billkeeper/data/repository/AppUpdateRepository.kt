package com.example.billkeeper.data.repository

import com.example.billkeeper.diagnostics.Area
import com.example.billkeeper.diagnostics.DebugLog

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private const val REPOSITORY = "manykofeissssss/android-moneySave"
private const val LATEST_RELEASE = "https://api.github.com/repos/$REPOSITORY/releases/latest"
private val releaseJson = Json { ignoreUnknownKeys = true }

internal data class AppUpdate(
    val tag: String,
    val notes: String,
    val downloadUrl: String,
    val sizeBytes: Long
)

@Serializable
private data class Release(
    @SerialName("tag_name") val tag: String,
    val draft: Boolean,
    val prerelease: Boolean,
    val body: String? = null,
    val assets: List<ReleaseAsset>
)

@Serializable
private data class ReleaseAsset(
    val name: String,
    val state: String,
    val size: Long,
    @SerialName("browser_download_url") val url: String
)

private val versionPattern = Regex("""[vV]?[0-9]+(?:\.[0-9]+)*""")
private val apkPattern = Regex("""[a-zA-Z0-9][a-zA-Z0-9._-]*\.apk""", RegexOption.IGNORE_CASE)

private fun versionParts(value: String): List<Int>? {
    if (value.length > 64 || !versionPattern.matches(value)) return null
    return value.trimStart('v', 'V').split('.').map { it.toIntOrNull() ?: return null }
}

internal fun isNewerVersion(tag: String, installedVersion: String): Boolean {
    val latest = versionParts(tag) ?: return false
    val current = versionParts(installedVersion) ?: return false
    for (index in 0 until maxOf(latest.size, current.size)) {
        val left = latest.getOrElse(index) { 0 }
        val right = current.getOrElse(index) { 0 }
        if (left != right) return left > right
    }
    return false
}

internal fun parseAppUpdate(json: String, installedVersion: String): AppUpdate? {
    val release = try {
        releaseJson.decodeFromString<Release>(json)
    } catch (_: IllegalArgumentException) {
        return null
    }
    if (release.draft || release.prerelease || !isNewerVersion(release.tag, installedVersion)) return null

    // Only accept direct APK links belonging to this repository and this exact tag.
    val base = "https://github.com/$REPOSITORY/releases/download/${release.tag}/"
    val apks = release.assets.filter {
        it.state == "uploaded" && it.size > 0 && apkPattern.matches(it.name) && it.url == base + it.name
    }
    val asset = apks.firstOrNull { it.name == "app-release.apk" } ?: apks.singleOrNull() ?: return null
    return AppUpdate(release.tag, release.body.orEmpty().trim(), asset.url, asset.size)
}

internal object AppUpdateRepository {
    suspend fun check(installedVersion: String): AppUpdate? = withContext(Dispatchers.IO) {
        try {
            val connection = URL(LATEST_RELEASE).openConnection() as HttpURLConnection
            try {
                connection.instanceFollowRedirects = false
                connection.connectTimeout = 5_000
                connection.readTimeout = 5_000
                connection.setRequestProperty("Accept", "application/vnd.github+json")
                connection.setRequestProperty("User-Agent", "BillKeeper-Android")
                if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                    DebugLog.warn(Area.UPDATE, "检查更新失败（${connection.responseCode}）")
                    return@withContext null
                }
                val json = connection.inputStream.bufferedReader().use { it.readText() }
                parseAppUpdate(json, installedVersion).also {
                    DebugLog.info(Area.UPDATE, if (it == null) "未发现可用更新" else "发现新版本")
                }
            } finally {
                connection.disconnect()
            }
        } catch (_: IOException) {
            DebugLog.warn(Area.UPDATE, "检查更新时网络异常")
            null
        } catch (_: SecurityException) {
            DebugLog.warn(Area.UPDATE, "系统拒绝检查更新")
            null
        }
    }
}
