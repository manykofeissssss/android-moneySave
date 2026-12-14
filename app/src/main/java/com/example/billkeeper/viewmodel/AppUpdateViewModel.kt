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
import com.example.billkeeper.data.repository.DownloadResult
import com.example.billkeeper.data.repository.downloadUpdate
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.launch

internal class AppUpdateViewModel(application: Application) : AndroidViewModel(application) {
    var update by mutableStateOf<AppUpdate?>(null)
        private set
    var submitting by mutableStateOf(false)
        private set
    var downloadResult by mutableStateOf<DownloadResult?>(null)
        private set

    private val preferences = application.getSharedPreferences("app_updates", Context.MODE_PRIVATE)
    private var lastCheckAt: Long? = null

    private fun promptedThisWeek(now: Long = System.currentTimeMillis()): Boolean {
        val lastShown = preferences.getLong(LAST_PROMPT_AT, 0L)
        return lastShown > 0 && now - lastShown in 0L until TimeUnit.DAYS.toMillis(7)
    }

    fun onPromptShown(release: AppUpdate) {
        val now = System.currentTimeMillis()
        if (update !== release || promptedThisWeek(now)) return
        preferences.edit().putLong(LAST_PROMPT_AT, now).apply()
    }

    fun checkOnStart() {
        if (submitting) return
        if (promptedThisWeek()) {
            update = null
            return
        }

        // Throttle requests separately from the seven-day interval between visible prompts.
        val now = SystemClock.elapsedRealtime()
        if (lastCheckAt?.let { now - it < TimeUnit.MINUTES.toMillis(15) } == true) return
        lastCheckAt = now
        update = null
        viewModelScope.launch {
            val release = AppUpdateRepository.check(BuildConfig.VERSION_NAME)
            if (!promptedThisWeek()) update = release
        }
    }

    fun dismiss() {
        if (submitting) return
        update = null
        downloadResult = null
    }

    fun download() {
        val release = update ?: return
        if (submitting) return
        downloadResult = null
        submitting = true
        viewModelScope.launch {
            val result = downloadUpdate(getApplication(), release)
            submitting = false
            if (result != DownloadResult.FAILED) update = null
            downloadResult = result
        }
    }

    fun clearResult() {
        downloadResult = null
    }

    private companion object {
        const val LAST_PROMPT_AT = "last_prompt_at"
    }
}
