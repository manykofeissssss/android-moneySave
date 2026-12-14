package com.example.billkeeper.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppUpdateTest {
    private val downloads = "https://github.com/manykofeissssss/android-moneySave/releases/download"

    private fun asset(
        tag: String,
        name: String = "app-release.apk",
        state: String = "uploaded",
        size: Long = 14565326,
        url: String = "$downloads/$tag/$name"
    ) = """
        {"name":"$name","state":"$state","size":$size,"browser_download_url":"$url"}
    """.trimIndent()

    private fun release(
        tag: String = "v2.00",
        assets: String = asset(tag),
        draft: Boolean = false,
        prerelease: Boolean = false
    ) = """
        {"tag_name":"$tag","draft":$draft,"prerelease":$prerelease,
         "body":"  更新提醒  ","assets":[$assets],"id":123}
    """.trimIndent()

    @Test
    fun newerRelease_selectsOfficialApkAndReturnsDisplayDetails() {
        val assets = listOf("checksums.txt", "other.apk", "app-release.apk")
            .joinToString(",") { asset("v2.00", it) }
        val update = requireNotNull(parseAppUpdate(release(assets = assets), "1.4.0"))

        assertEquals("v2.00", update.tag)
        assertEquals("更新提醒", update.notes)
        assertEquals(14565326L, update.sizeBytes)
        assertEquals("$downloads/v2.00/app-release.apk", update.downloadUrl)
    }

    @Test
    fun numericSegments_handleLeadingZerosTrailingZerosAndDoubleDigits() {
        for (installed in listOf("2.0", "2.00", "2.0.0", "2.1")) {
            assertNull(installed, parseAppUpdate(release(), installed))
        }
        assertEquals("v2.10", parseAppUpdate(release("v2.10"), "2.9")?.tag)
        assertEquals("2.0.1", parseAppUpdate(release("2.0.1"), "2.00")?.tag)
    }

    @Test
    fun singleRenamedApk_isUsableEvenWithoutReleaseNotes() {
        val json = release(assets = asset("v2.00", "BillKeeper.apk"))
            .replace("\"  更新提醒  \"", "null")
        val update = requireNotNull(parseAppUpdate(json, "1.4.0"))
        assertEquals("", update.notes)
        assertEquals("$downloads/v2.00/BillKeeper.apk", update.downloadUrl)
    }

    @Test
    fun draftsPreviewsAndMalformedResponses_areIgnored() {
        assertNull(parseAppUpdate(release(draft = true), "1.4.0"))
        assertNull(parseAppUpdate(release(prerelease = true), "1.4.0"))
        assertNull(parseAppUpdate(release("v3.0-beta"), "1.4.0"))
        assertNull(parseAppUpdate("{}", "1.4.0"))
        assertNull(parseAppUpdate("{", "1.4.0"))
    }

    @Test
    fun missingIncompleteOrAmbiguousApks_areIgnored() {
        val tag = "v2.00"
        for (assets in listOf(
            "", asset(tag, "notes.txt"), asset(tag, state = "starter"), asset(tag, size = 0),
            asset(tag, "arm.apk") + "," + asset(tag, "x86.apk")
        )) {
            assertNull(assets, parseAppUpdate(release(assets = assets), "1.4.0"))
        }
    }

    @Test
    fun apkUrl_mustMatchRepositoryAndReleaseTag() {
        val expected = "$downloads/v2.00/app-release.apk"
        for (url in listOf(
            expected.replace("github.com", "github.com.example.org"),
            expected.replace("android-moneySave", "other"),
            expected.replace("v2.00", "v1.4.0")
        )) {
            val json = release(assets = asset("v2.00", url = url))
            assertNull(url, parseAppUpdate(json, "1.4.0"))
        }
    }
}
