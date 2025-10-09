package com.musk.dex2c.ui.viewmodels

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.musk.dex2c.data.local.ProcessingHistory
import com.musk.dex2c.data.local.ProcessingHistoryDao
import com.musk.dex2c.data.local.ProcessingStatus
import com.musk.dex2c.data.models.ProcessingOptions
import com.musk.dex2c.data.repository.DccRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

/**
 * Main ViewModel for Dex2C app functionality
 */
@HiltViewModel
class Dex2CViewModel @Inject constructor(
    private val repository: DccRepository,
    private val historyDao: ProcessingHistoryDao
) : ViewModel() {

    // UI State
    private val _uiState = MutableStateFlow<Dex2CUiState>(Dex2CUiState.Idle)
    val uiState: StateFlow<Dex2CUiState> = _uiState.asStateFlow()

    // Processing Options
    private val _processingOptions = MutableStateFlow(ProcessingOptions())
    val processingOptions: StateFlow<ProcessingOptions> = _processingOptions.asStateFlow()

    // Selected file
    private val _selectedFile = MutableStateFlow<File?>(null)
    val selectedFile: StateFlow<File?> = _selectedFile.asStateFlow()

    // Current job ID for status checking
    private val _currentJobId = MutableStateFlow<String?>(null)
    val currentJobId: StateFlow<String?> = _currentJobId.asStateFlow()

    /**
     * Update processing options
     */
    fun updateProcessingOptions(options: ProcessingOptions) {
        _processingOptions.value = options
    }

    /**
     * Set selected APK file
     */
    fun setSelectedFile(file: File?) {
        _selectedFile.value = file
        if (file == null) {
            _uiState.value = Dex2CUiState.Idle
        }
    }

    /**
     * Start APK processing
     */
    fun processApk() {
        val file = _selectedFile.value
        if (file == null) {
            _uiState.value = Dex2CUiState.Error("No file selected")
            return
        }

        _uiState.value = Dex2CUiState.Processing

        viewModelScope.launch {
            repository.processApk(file, _processingOptions.value).collectLatest { result ->
                when (result) {
                    is DccRepository.ProcessResult.Success -> {
                        _currentJobId.value = result.response.jobId

                        // Save processing history with complete information
                        val history = ProcessingHistory(
                            jobId = result.response.jobId,
                            fileName = file.name,
                            inputSize = result.response.inputSize ?: file.length(),
                            outputSize = result.response.outputSize,
                            obfuscate = _processingOptions.value.obfuscate,
                            dynamicRegister = _processingOptions.value.dynamicRegister,
                            skipSynthetic = _processingOptions.value.skipSynthetic,
                            noBuild = _processingOptions.value.noBuild,
                            forceKeepLibs = _processingOptions.value.forceKeepLibs,
                            disableSigning = _processingOptions.value.disableSigning,
                            filter = _processingOptions.value.filter,
                            customLoader = _processingOptions.value.customLoader,
                            sourceDir = _processingOptions.value.sourceDir,
                            projectArchive = _processingOptions.value.projectArchive
                        )
                        viewModelScope.launch {
                            historyDao.insert(history)
                        }

                        _uiState.value = Dex2CUiState.ProcessingComplete(
                            jobId = result.response.jobId,
                            downloadUrl = result.response.downloadUrl,
                            inputSize = result.response.inputSize,
                            outputSize = result.response.outputSize
                        )
                    }
                    is DccRepository.ProcessResult.Error -> {
                        // Save failed processing history (without job ID for failed requests)
                        val failedHistory = ProcessingHistory(
                            jobId = "failed-${System.currentTimeMillis()}",
                            fileName = file.name,
                            inputSize = file.length(),
                            status = ProcessingStatus.FAILED,
                            errorMessage = result.details ?: result.message,
                            obfuscate = _processingOptions.value.obfuscate,
                            dynamicRegister = _processingOptions.value.dynamicRegister,
                            skipSynthetic = _processingOptions.value.skipSynthetic,
                            noBuild = _processingOptions.value.noBuild,
                            forceKeepLibs = _processingOptions.value.forceKeepLibs,
                            disableSigning = _processingOptions.value.disableSigning,
                            filter = _processingOptions.value.filter,
                            customLoader = _processingOptions.value.customLoader,
                            sourceDir = _processingOptions.value.sourceDir,
                            projectArchive = _processingOptions.value.projectArchive
                        )
                        viewModelScope.launch {
                            historyDao.insert(failedHistory)
                        }

                        _uiState.value = Dex2CUiState.Error(
                            message = result.message,
                            details = result.details
                        )
                    }
                }
            }
        }
    }

    /**
     * Check processing status
     */
    fun checkStatus(jobId: String? = null) {
        val targetJobId = jobId ?: _currentJobId.value
        if (targetJobId == null) {
            _uiState.value = Dex2CUiState.Error("No job ID available")
            return
        }

        _uiState.value = Dex2CUiState.CheckingStatus
        viewModelScope.launch {
            repository.checkStatus(targetJobId).collectLatest { result ->
                when (result) {
                    is DccRepository.StatusResult.Success -> {
                        if (result.response.status == "completed") {
                            _uiState.value = Dex2CUiState.ProcessingComplete(
                                jobId = result.response.jobId,
                                downloadUrl = result.response.downloadUrl,
                                outputSize = result.response.outputSize
                            )
                        } else {
                            _uiState.value = Dex2CUiState.ProcessingInProgress(result.response.status)
                        }
                    }
                    is DccRepository.StatusResult.NotFound -> {
                        _uiState.value = Dex2CUiState.Error("Job not found: ${result.jobId}")
                    }
                    is DccRepository.StatusResult.Error -> {
                        _uiState.value = Dex2CUiState.Error(result.message)
                    }
                }
            }
        }
    }

    /**
     * Download processed APK
     */
    fun downloadApk(jobId: String? = null) {
        val targetJobId = jobId ?: _currentJobId.value
        if (targetJobId == null) {
            _uiState.value = Dex2CUiState.Error("No job ID available")
            return
        }

        _uiState.value = Dex2CUiState.Downloading
        viewModelScope.launch {
            repository.downloadApk(targetJobId).collectLatest { result ->
                when (result) {
                    is DccRepository.DownloadResult.Success -> {
                        // Mark as downloaded in history
                        _currentJobId.value?.let { jobId ->
                            viewModelScope.launch {
                                historyDao.updateDownloadPath(jobId, "Downloaded to Downloads/Dex2C/", ProcessingStatus.DOWNLOADED)
                            }
                        }
                        _uiState.value = Dex2CUiState.DownloadComplete(result.responseBody)
                    }
                    is DccRepository.DownloadResult.NotFound -> {
                        _uiState.value = Dex2CUiState.Error(result.message)
                    }
                    is DccRepository.DownloadResult.Error -> {
                        _uiState.value = Dex2CUiState.Error(result.message)
                    }
                }
            }
        }
    }

    /**
     * Update filter string
     */
    fun updateFilter(filterString: String) {
        _processingOptions.value = _processingOptions.value.copy(
            filter = filterString.ifBlank { null }
        )
    }

    /**
     * Reset to idle state
     */
    fun reset() {
        _uiState.value = Dex2CUiState.Idle
        _currentJobId.value = null
        _selectedFile.value = null
        _processingOptions.value = ProcessingOptions()
    }

    /**
     * Check API health
     */
    fun checkHealth() {
        viewModelScope.launch {
            repository.checkHealth().collectLatest { result ->
                when (result) {
                    is DccRepository.HealthResult.Success -> {
                        // Health check successful, can show in UI if needed
                    }
                    is DccRepository.HealthResult.Error -> {
                        _uiState.value = Dex2CUiState.Error("API Health Check Failed: ${result.message}")
                    }
                }
            }
        }
    }
}

/**
 * UI State for Dex2C operations
 */
sealed class Dex2CUiState {
    data object Idle : Dex2CUiState()
    data object Processing : Dex2CUiState()
    data object CheckingStatus : Dex2CUiState()
    data object Downloading : Dex2CUiState()

    data class ProcessingInProgress(val status: String) : Dex2CUiState()
    data class ProcessingComplete(
        val jobId: String,
        val downloadUrl: String? = null,
        val inputSize: Long? = null,
        val outputSize: Long? = null
    ) : Dex2CUiState()

    data class DownloadComplete(val responseBody: okhttp3.ResponseBody) : Dex2CUiState()
    data class Error(val message: String, val details: String? = null) : Dex2CUiState()
}
