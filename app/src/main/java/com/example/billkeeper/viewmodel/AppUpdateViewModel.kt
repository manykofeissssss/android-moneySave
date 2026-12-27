package com.example.billkeeper.viewmodel

import android.app.Application
import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.billkeeper.BuildConfig
import com.example.billkeeper.data.repository.AppUpdate
import com.example.billkeeper.data.repository.AppUpdateRepository
import com.example.billkeeper.data.repository.UpdateCheck
import com.example.billkeeper.data.repository.DownloadResult
import com.example.billkeeper.diagnostics.Area
import com.example.billkeeper.diagnostics.DebugLog
import com.example.billkeeper.data.repository.downloadUpdate
import com.example.billkeeper.data.repository.isNewerVersion
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal enum class UpdateFrequency {
    OFF, WEEKLY_PER_VERSION, STRICT_WEEKLY;

    private fun withinWeek(lastShownAt: Long, now: Long): Boolean =
        lastShownAt > 0L && now - lastShownAt in 0L until TimeUnit.DAYS.toMillis(7)

    fun shouldCheck(lastShownAt: Long, now: Long): Boolean = when (this) {
        OFF -> false
        WEEKLY_PER_VERSION -> true
        STRICT_WEEKLY -> !withinWeek(lastShownAt, now)
    }

    fun shouldPrompt(tag: String, lastTag: String?, lastShownAt: Long, now: Long): Boolean {
        if (this == OFF) return false
        if (!withinWeek(lastShownAt, now)) return true
        // Older installs stored only the timestamp. Preserve that interval if the tag is unknown.
        return this == WEEKLY_PER_VERSION && lastTag != null && isNewerVersion(tag, lastTag)
    }

    companion object {
        fun fromPreference(value: String?): UpdateFrequency =
            entries.firstOrNull { it.name == value } ?: STRICT_WEEKLY
    }
}

internal class AppUpdateViewModel @JvmOverloads constructor(
    application: Application,
    private val check: suspend (String) -> UpdateCheck = AppUpdateRepository::check
) : AndroidViewModel(application) {
    var update by mutableStateOf<AppUpdate?>(null)
        private set
    var submitting by mutableStateOf(false)
        private set
    var downloadResult by mutableStateOf<DownloadResult?>(null)
        private set
    var manualResult by mutableStateOf<UpdateCheck?>(null)
        private set
    var checkingManually by mutableStateOf(false)
        private set
    private var manualJob: Job? = null

    private val preferences = application.getSharedPreferences("app_updates", Context.MODE_PRIVATE)
    private val lastShownAt get() = preferences.getLong(LAST_PROMPT_AT, 0L)
    private var lastCheckAt: Long? = null
    private var checkJob: Job? = null

    var frequency by mutableStateOf(
        UpdateFrequency.fromPreference(preferences.getString(PROMPT_FREQUENCY, null))
    )
        private set

    fun selectFrequency(value: UpdateFrequency) {
        if (frequency == value) return
        checkJob?.cancel()
        lastCheckAt = null
        update = null
        frequency = value
        preferences.edit().putString(PROMPT_FREQUENCY, value.name).apply()
    }

    private fun canPrompt(release: AppUpdate, now: Long = System.currentTimeMillis()) =
        frequency.shouldPrompt(release.tag, preferences.getString(LAST_PROMPT_TAG, null), lastShownAt, now)

    fun onPromptShown(release: AppUpdate) {
        val now = System.currentTimeMillis()
        if (update !== release || !canPrompt(release, now)) return
        preferences.edit()
            .putLong(LAST_PROMPT_AT, now)
            .putString(LAST_PROMPT_TAG, release.tag)
            .apply()
    }

    fun checkOnStart() {
        if (submitting || checkingManually || manualResult != null) return
        update = update?.takeIf { canPrompt(it) }
        if (!frequency.shouldCheck(lastShownAt, System.currentTimeMillis())) return

        // A new version may be eligible even when the last prompt was less than a week ago.
        val now = SystemClock.elapsedRealtime()
        if (lastCheckAt?.let { now - it < TimeUnit.MINUTES.toMillis(15) } == true) return
        lastCheckAt = now
        update = null
        checkJob = viewModelScope.launch {
            val release = check(BuildConfig.VERSION_NAME) as? AppUpdate
            update = release?.takeIf { canPrompt(it) }
        }
    }

    // A manual check never reads or writes the automatic reminder timers.
    fun checkManually() {
        if (submitting || checkingManually) return
        checkJob?.cancel()
        update = null
        manualResult = null
        checkingManually = true
        manualJob = viewModelScope.launch {
            try {
                manualResult = check(BuildConfig.VERSION_NAME)
            } finally {
                checkingManually = false
            }
        }
    }

    fun leaveSettings() {
        manualJob?.cancel()
        manualResult = null
    }

    fun dismiss() {
        if (submitting) return
        manualResult = null
        update = null
        downloadResult = null
    }

    fun download() {
        val release = (manualResult as? AppUpdate) ?: update ?: return
        if (submitting) return
        downloadResult = null
        submitting = true
        viewModelScope.launch {
            val result = downloadUpdate(getApplication(), release)
            when (result) {
                DownloadResult.STARTED -> DebugLog.info(Area.UPDATE, "已提交系统下载任务")
                DownloadResult.IN_PROGRESS -> DebugLog.info(Area.UPDATE, "安装包下载中")
                DownloadResult.ALREADY_DOWNLOADED -> DebugLog.info(Area.UPDATE, "安装包已下载")
                DownloadResult.FAILED -> DebugLog.error(Area.UPDATE, "提交下载失败")
            }
            submitting = false
            if (result != DownloadResult.FAILED) {
                update = null
                manualResult = null
            }
            downloadResult = result
        }
    }

    fun clearResult() {
        downloadResult = null
    }

    private companion object {
        const val PROMPT_FREQUENCY = "prompt_frequency"
        const val LAST_PROMPT_AT = "last_prompt_at"
        const val LAST_PROMPT_TAG = "last_prompt_tag"
    }
}
