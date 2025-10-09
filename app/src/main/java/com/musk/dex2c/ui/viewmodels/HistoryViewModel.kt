package com.musk.dex2c.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.musk.dex2c.data.local.ProcessingHistory
import com.musk.dex2c.data.local.ProcessingHistoryDao
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * ViewModel for managing processing history
 */
@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val historyDao: ProcessingHistoryDao
) : ViewModel() {

    private val _historyItems = MutableStateFlow<List<ProcessingHistory>>(emptyList())
    val historyItems: StateFlow<List<ProcessingHistory>> = _historyItems.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    init {
        loadHistory()
    }

    /**
     * Load processing history from database
     */
    private fun loadHistory() {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                historyDao.getAllHistory().collectLatest { history ->
                    _historyItems.value = history
                    _isLoading.value = false
                }
            } catch (e: Exception) {
                _isLoading.value = false
                // Handle error - could emit error state
            }
        }
    }

    /**
     * Refresh history data
     */
    fun refreshHistory() {
        loadHistory()
    }

    /**
     * Add new processing history item
     */
    fun addProcessingHistory(
        jobId: String,
        fileName: String,
        inputSize: Long? = null,
        outputSize: Long? = null,
        options: com.musk.dex2c.data.models.ProcessingOptions
    ) {
        viewModelScope.launch {
            val history = ProcessingHistory(
                jobId = jobId,
                fileName = fileName,
                inputSize = inputSize,
                outputSize = outputSize,
                obfuscate = options.obfuscate,
                dynamicRegister = options.dynamicRegister,
                skipSynthetic = options.skipSynthetic,
                noBuild = options.noBuild,
                forceKeepLibs = options.forceKeepLibs,
                disableSigning = options.disableSigning,
                filter = options.filter,
                customLoader = options.customLoader,
                sourceDir = options.sourceDir,
                projectArchive = options.projectArchive
            )
            historyDao.insert(history)
        }
    }

    /**
     * Update processing status
     */
    fun updateProcessingStatus(jobId: String, status: com.musk.dex2c.data.local.ProcessingStatus) {
        viewModelScope.launch {
            historyDao.updateStatus(jobId, status)
        }
    }

    /**
     * Update download path for a completed job
     */
    fun updateDownloadPath(jobId: String, downloadPath: String) {
        viewModelScope.launch {
            historyDao.updateDownloadPath(jobId, downloadPath, com.musk.dex2c.data.local.ProcessingStatus.DOWNLOADED)
        }
    }

    /**
     * Delete old history items (older than specified days)
     */
    fun cleanupOldHistory(daysOld: Int = 30) {
        viewModelScope.launch {
            val cutoffTime = System.currentTimeMillis() - (daysOld * 24 * 60 * 60 * 1000L)
            historyDao.deleteOldHistory(cutoffTime)
        }
    }
}
