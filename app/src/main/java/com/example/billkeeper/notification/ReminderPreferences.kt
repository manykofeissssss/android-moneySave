package com.example.billkeeper.notification

import android.content.Context

class ReminderPreferences(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE
    )

    var guidePromptShown: Boolean
        get() = preferences.getBoolean(KEY_GUIDE_PROMPT_SHOWN, false)
        set(value) = preferences.edit().putBoolean(KEY_GUIDE_PROMPT_SHOWN, value).apply()

    var middayEnabled: Boolean
        get() = preferences.getBoolean(KEY_MIDDAY_ENABLED, false)
        set(value) = preferences.edit().putBoolean(KEY_MIDDAY_ENABLED, value).apply()

    var eveningEnabled: Boolean
        get() = preferences.getBoolean(KEY_EVENING_ENABLED, false)
        set(value) = preferences.edit().putBoolean(KEY_EVENING_ENABLED, value).apply()

    private val middayHour: Int
        get() = preferences.getInt(KEY_MIDDAY_HOUR, ReminderType.MIDDAY.defaultHour)

    private val middayMinute: Int
        get() = preferences.getInt(KEY_MIDDAY_MINUTE, ReminderType.MIDDAY.defaultMinute)

    private val eveningHour: Int
        get() = preferences.getInt(KEY_EVENING_HOUR, ReminderType.EVENING.defaultHour)

    private val eveningMinute: Int
        get() = preferences.getInt(KEY_EVENING_MINUTE, ReminderType.EVENING.defaultMinute)

    fun isEnabled(type: ReminderType): Boolean = when (type) {
        ReminderType.MIDDAY -> middayEnabled
        ReminderType.EVENING -> eveningEnabled
    }

    fun getTime(type: ReminderType): ReminderTime = when (type) {
        ReminderType.MIDDAY -> ReminderTime(middayHour, middayMinute)
        ReminderType.EVENING -> ReminderTime(eveningHour, eveningMinute)
    }

    fun setTime(type: ReminderType, hour: Int, minute: Int) {
        require(hour in 0..23 && minute in 0..59) { "Invalid reminder time" }
        val editor = preferences.edit()
        when (type) {
            ReminderType.MIDDAY -> editor.putInt(KEY_MIDDAY_HOUR, hour).putInt(KEY_MIDDAY_MINUTE, minute)
            ReminderType.EVENING -> editor.putInt(KEY_EVENING_HOUR, hour).putInt(KEY_EVENING_MINUTE, minute)
        }
        editor.apply()
    }

    internal fun scheduledAt(type: ReminderType): Long? =
        preferences.getLong(type.scheduleKey, 0L).takeIf { it > 0 }

    internal fun setScheduledAt(type: ReminderType, millis: Long?) {
        val editor = preferences.edit()
        if (millis == null) editor.remove(type.scheduleKey) else editor.putLong(type.scheduleKey, millis)
        editor.apply()
    }

    private val ReminderType.scheduleKey get() = "scheduled_at_${name}"

    companion object {
        private const val PREFERENCES_NAME = "reminder_preferences"
        private const val KEY_GUIDE_PROMPT_SHOWN = "guide_prompt_shown"
        private const val KEY_MIDDAY_ENABLED = "midday_enabled"
        private const val KEY_EVENING_ENABLED = "evening_enabled"
        private const val KEY_MIDDAY_HOUR = "midday_hour"
        private const val KEY_MIDDAY_MINUTE = "midday_minute"
        private const val KEY_EVENING_HOUR = "evening_hour"
        private const val KEY_EVENING_MINUTE = "evening_minute"
    }
}
