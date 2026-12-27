package com.example.billkeeper.viewmodel

import android.app.Application
import android.content.Context
import androidx.compose.runtime.toMutableStateMap
import androidx.lifecycle.AndroidViewModel

internal class DefaultNotesViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = application.getSharedPreferences("default_notes", Context.MODE_PRIVATE)
    private val notes = prefs.all.mapNotNull { (key, value) ->
        (value as? String)?.let { key to it }
    }.toMutableStateMap()

    // 支出和收入都有「其他」，需要各自保存。
    private fun key(isIncome: Boolean, category: String) =
        if (isIncome) "income:$category" else "expense:$category"

    fun note(isIncome: Boolean, category: String): String = notes[key(isIncome, category)].orEmpty()

    fun save(isIncome: Boolean, category: String, text: String) {
        val key = key(isIncome, category)
        val note = text.trim()
        if (note.isEmpty()) {
            notes.remove(key)
            prefs.edit().remove(key).apply()
        } else {
            notes[key] = note
            prefs.edit().putString(key, note).apply()
        }
    }
}
