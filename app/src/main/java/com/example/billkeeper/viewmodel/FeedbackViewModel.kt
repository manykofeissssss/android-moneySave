package com.example.billkeeper.viewmodel

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.billkeeper.data.repository.FeedbackDraft
import com.example.billkeeper.data.repository.FeedbackRepository
import com.example.billkeeper.data.repository.FeedbackResult
import java.time.Instant
import java.time.ZonedDateTime
import kotlinx.coroutines.launch

internal const val DAILY_FEEDBACK_LIMIT = 2

internal fun cooldownSeconds(lastSent: Long, now: Long): Int {
    val elapsed = now - lastSent
    return if (lastSent > 0 && elapsed in 0L until 60_000L) 60 - (elapsed / 1000).toInt() else 0
}

internal data class FeedbackUsage(val lastSent: Long, val countOnLastDay: Int) {
    fun sentToday(now: ZonedDateTime): Int {
        if (lastSent == 0L) return 0
        val day = Instant.ofEpochMilli(lastSent).atZone(now.zone).toLocalDate()
        return if (day == now.toLocalDate()) countOnLastDay else 0
    }

    fun waitSeconds(now: ZonedDateTime) = cooldownSeconds(lastSent, now.toInstant().toEpochMilli())

    fun recordSuccess(now: ZonedDateTime) =
        FeedbackUsage(now.toInstant().toEpochMilli(), sentToday(now) + 1)
}

internal class FeedbackViewModel @JvmOverloads constructor(
    application: Application,
    private val now: () -> ZonedDateTime = { ZonedDateTime.now() },
    private val send: suspend (FeedbackDraft) -> FeedbackResult = FeedbackRepository::submit
) : AndroidViewModel(application) {
    private val prefs = application.getSharedPreferences("feedback", Context.MODE_PRIVATE)
    var draft by mutableStateOf(FeedbackDraft(
        prefs.getString("type", null),
        prefs.getString("importance", null),
        prefs.getString("content", "").orEmpty()
    ))
        private set
    // Earlier builds persisted only the most recent successful submission.
    var usage by mutableStateOf(FeedbackUsage(
        prefs.getLong("last_sent", 0L),
        prefs.getInt("daily_count", 1)
    ))
        private set
    var submitting by mutableStateOf(false)
        private set
    var result by mutableStateOf<FeedbackResult?>(null)
        private set

    fun edit(value: FeedbackDraft) {
        if (submitting || value.length > FeedbackDraft.LIMIT || '\u0000' in value.content) return
        draft = value
        prefs.edit()
            .putString("type", value.type)
            .putString("importance", value.importance)
            .putString("content", value.content)
            .apply()
    }

    fun submit() {
        val snapshot = draft
        val time = now()
        if (submitting || !snapshot.valid || usage.sentToday(time) >= DAILY_FEEDBACK_LIMIT ||
            usage.waitSeconds(time) > 0
        ) return
        submitting = true
        result = null
        viewModelScope.launch {
            try {
                val response = send(snapshot)
                if (response == FeedbackResult.SENT) {
                    usage = usage.recordSuccess(now())
                    prefs.edit().clear()
                        .putLong("last_sent", usage.lastSent)
                        .putInt("daily_count", usage.countOnLastDay)
                        .apply()
                    draft = FeedbackDraft()
                }
                result = response
            } finally {
                submitting = false
            }
        }
    }

    fun clearResult() {
        result = null
    }
}
