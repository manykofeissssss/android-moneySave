package com.example.billkeeper.data.repository

import com.example.billkeeper.viewmodel.UpdateFrequency
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateTest {
    private val now = 1_800_000_000_000L
    private val week = TimeUnit.DAYS.toMillis(7)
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
    fun disabledSkipsChecksAndRejectsLateResponses() {
        val off = UpdateFrequency.OFF
        assertFalse(off.shouldCheck(0L, now))
        assertFalse(off.shouldPrompt("v3.0", "v2.10", now - week, now))
        assertFalse(off.shouldPrompt("v3.0", null, 0L, now))
    }

    @Test
    fun weeklyPerVersionAllowsOnlyAnActualUpgradeToRestartTheWeek() {
        val mode = UpdateFrequency.WEEKLY_PER_VERSION
        assertTrue(mode.shouldCheck(now, now + 1))
        assertTrue(mode.shouldPrompt("v2.10", "v2.9", now, now + 1))
        val secondShownAt = now + 1
        for (tag in listOf("2.10", "v2.10.0", "v2.9")) {
            assertFalse(mode.shouldPrompt(tag, "v2.10", secondShownAt, now + week))
        }
        assertTrue(mode.shouldPrompt("v2.10", "v2.10", secondShownAt, secondShownAt + week))
        assertTrue(mode.shouldPrompt("v2.10.1", "v2.10", secondShownAt, now + 2))
    }

    @Test
    fun strictWeekStartsAtActualPromptAndNeverResetsForNewVersion() {
        val mode = UpdateFrequency.STRICT_WEEKLY
        assertTrue(mode.shouldCheck(0L, now))
        assertTrue(mode.shouldPrompt("v2.10", null, 0L, now))
        assertFalse(mode.shouldCheck(now, now + week - 1))
        assertFalse(mode.shouldPrompt("v3.0", "v2.10", now, now + week - 1))
        assertTrue(mode.shouldCheck(now, now + week))
        assertTrue(mode.shouldPrompt("v3.0", "v2.10", now, now + week))
    }

    @Test
    fun priorInstallAndUnknownPreferencesRetainTheOldWeeklyLimit() {
        assertEquals(UpdateFrequency.STRICT_WEEKLY, UpdateFrequency.fromPreference(null))
        assertEquals(UpdateFrequency.STRICT_WEEKLY, UpdateFrequency.fromPreference("obsolete"))
        for (mode in UpdateFrequency.entries) {
            assertEquals(mode, UpdateFrequency.fromPreference(mode.name))
            assertFalse(mode.shouldPrompt("v3.0", null, now, now + 1))
        }
    }

    @Test
    fun changingModeUsesTheSameLastPrompt() {
        val tag = "v2.10"
        val next = "v2.11"
        assertFalse(UpdateFrequency.OFF.shouldPrompt(next, tag, now, now + 1))
        assertFalse(UpdateFrequency.STRICT_WEEKLY.shouldPrompt(next, tag, now, now + 2))
        assertFalse(UpdateFrequency.WEEKLY_PER_VERSION.shouldPrompt(tag, tag, now, now + 3))
        assertTrue(UpdateFrequency.WEEKLY_PER_VERSION.shouldPrompt(next, tag, now, now + 4))
    }

    @Test
    fun newerRelease_selectsOfficialApkAndReturnsDisplayDetails() {
        val assets = listOf("checksums.txt", "other.apk", "app-release.apk")
            .joinToString(",") { asset("v2.00", it) }
        val update = parseAppUpdate(release(assets = assets), "1.4.0") as AppUpdate

        assertEquals("v2.00", update.tag)
        assertEquals("更新提醒", update.notes)
        assertEquals(14565326L, update.sizeBytes)
        assertEquals("$downloads/v2.00/app-release.apk", update.downloadUrl)
    }

    @Test
    fun numericSegments_handleLeadingZerosTrailingZerosAndDoubleDigits() {
        for (installed in listOf("2.0", "2.00", "2.0.0", "2.1")) {
            assertEquals(installed, UpdateCheck.Current, parseAppUpdate(release(), installed))
        }
        assertEquals("v2.10", (parseAppUpdate(release("v2.10"), "2.9") as AppUpdate).tag)
        assertEquals("2.0.1", (parseAppUpdate(release("2.0.1"), "2.00") as AppUpdate).tag)
    }

    @Test
    fun singleRenamedApk_isUsableEvenWithoutReleaseNotes() {
        val json = release(assets = asset("v2.00", "BillKeeper.apk"))
            .replace("\"  更新提醒  \"", "null")
        val update = parseAppUpdate(json, "1.4.0") as AppUpdate
        assertEquals("", update.notes)
        assertEquals("$downloads/v2.00/BillKeeper.apk", update.downloadUrl)
    }

    @Test
    fun draftsPreviewsAndMalformedResponses_doNotReportCurrent() {
        for (json in listOf(release(draft = true), release(prerelease = true), release("v3.0-beta"), "{}", "{")) {
            assertEquals(UpdateCheck.Failed, parseAppUpdate(json, "1.4.0"))
        }
        assertEquals(UpdateCheck.Failed, parseAppUpdate(release(), "unknown"))
    }

    @Test
    fun missingIncompleteOrAmbiguousApks_areIgnored() {
        val tag = "v2.00"
        for (assets in listOf(
            "", asset(tag, "notes.txt"), asset(tag, state = "starter"), asset(tag, size = 0),
            asset(tag, "arm.apk") + "," + asset(tag, "x86.apk")
        )) {
            assertEquals(assets, UpdateCheck.Failed, parseAppUpdate(release(assets = assets), "1.4.0"))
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
            assertEquals(url, UpdateCheck.Failed, parseAppUpdate(json, "1.4.0"))
        }
    }
}
