package com.example.billkeeper.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.billkeeper.data.local.entity.DailyReport
import com.example.billkeeper.data.local.entity.AiDailyReport
import com.example.billkeeper.data.repository.LedgerRepository
import kotlinx.coroutines.flow.combine

class DailyReportViewModel(private val repository: LedgerRepository) : ViewModel() {
    val reports = repository.observeDailyReports()
    // A completed query can legitimately return null for a missing document.
    internal data class DocumentResult(val report: DailyReport?, val aiReport: AiDailyReport?)

    internal fun document(date: String) = combine(repository.observeDailyReport(date), repository.observeAiReport(date), ::DocumentResult)

    internal var requestedDate by mutableStateOf<String?>(null)

    companion object {
        fun factory(repository: LedgerRepository) = viewModelFactory {
            initializer { DailyReportViewModel(repository) }
        }
    }
}
