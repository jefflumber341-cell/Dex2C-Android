package com.musk.dex2c.data.repository

import android.util.Log
import com.musk.dex2c.data.models.*
import com.musk.dex2c.data.remote.DccApiService
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repository for handling DCC API operations
 */
@Singleton
class DccRepository @Inject constructor(
    private val apiService: DccApiService
) {

    companion object {
        private const val TAG = "DccRepository"
    }

    /**
     * Health check result
     */
    sealed class HealthResult {
        data class Success(val response: HealthResponse) : HealthResult()
        data class Error(val message: String) : HealthResult()
    }

    /**
     * Process result
     */
    sealed class ProcessResult {
        data class Success(val response: ProcessResponse) : ProcessResult()
        data class Error(val message: String, val details: String? = null) : ProcessResult()
    }

    /**
     * Status check result
     */
    sealed class StatusResult {
        data class Success(val response: StatusResponse) : StatusResult()
        data class NotFound(val jobId: String) : StatusResult()
        data class Error(val message: String) : StatusResult()
    }

    /**
     * Download result
     */
    sealed class DownloadResult {
        data class Success(val responseBody: ResponseBody) : DownloadResult()
        data class NotFound(val message: String) : DownloadResult()
        data class Error(val message: String) : DownloadResult()
    }

    /**
     * Check API health
     */
    fun checkHealth(): Flow<HealthResult> = flow {
        try {
            val response = apiService.healthCheck()
            if (response.isSuccessful) {
                response.body()?.let { healthResponse ->
                    emit(HealthResult.Success(healthResponse))
                } ?: emit(HealthResult.Error("Empty response body"))
            } else {
                emit(HealthResult.Error("HTTP ${response.code()}: ${response.message()}"))
            }
        } catch (e: IOException) {
            Log.e(TAG, "Network error during health check", e)
            emit(HealthResult.Error("Network error: ${e.message}"))
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected error during health check", e)
            emit(HealthResult.Error("Unexpected error: ${e.message}"))
        }
    }

    /**
     * Process APK file
     */
    fun processApk(
        apkFile: File,
        options: ProcessingOptions
    ): Flow<ProcessResult> = flow {
        try {
            // Create multipart file part
            val filePart = createFilePart(apkFile)

            // Create individual option request bodies
            val obfuscateBody = options.obfuscate?.toString()?.toRequestBody("text/plain".toMediaTypeOrNull())
            val dynamicRegisterBody = options.dynamicRegister?.toString()?.toRequestBody("text/plain".toMediaTypeOrNull())
            val skipSyntheticBody = options.skipSynthetic?.toString()?.toRequestBody("text/plain".toMediaTypeOrNull())
            val noBuildBody = options.noBuild?.toString()?.toRequestBody("text/plain".toMediaTypeOrNull())
            val forceKeepLibsBody = options.forceKeepLibs?.toString()?.toRequestBody("text/plain".toMediaTypeOrNull())
            val disableSigningBody = options.disableSigning?.toString()?.toRequestBody("text/plain".toMediaTypeOrNull())
            val filterBody = options.filter?.toRequestBody("text/plain".toMediaTypeOrNull())
            val customLoaderBody = options.customLoader?.toRequestBody("text/plain".toMediaTypeOrNull())
            val sourceDirBody = options.sourceDir?.toRequestBody("text/plain".toMediaTypeOrNull())
            val projectArchiveBody = options.projectArchive?.toRequestBody("text/plain".toMediaTypeOrNull())

            val response = apiService.processApk(
                file = filePart,
                obfuscate = obfuscateBody,
                dynamicRegister = dynamicRegisterBody,
                skipSynthetic = skipSyntheticBody,
                noBuild = noBuildBody,
                forceKeepLibs = forceKeepLibsBody,
                disableSigning = disableSigningBody,
                filter = filterBody,
                customLoader = customLoaderBody,
                sourceDir = sourceDirBody,
                projectArchive = projectArchiveBody
            )

            if (response.isSuccessful) {
                response.body()?.let { processResponse ->
                    emit(ProcessResult.Success(processResponse))
                } ?: emit(ProcessResult.Error("Empty response body"))
            } else {
                val errorBody = response.errorBody()?.string()
                val errorResponse = parseErrorResponse(errorBody)
                emit(ProcessResult.Error(
                    message = errorResponse?.error ?: "HTTP ${response.code()}: ${response.message()}",
                    details = errorResponse?.details
                ))
            }
        } catch (e: IOException) {
            Log.e(TAG, "Network error during APK processing", e)
            emit(ProcessResult.Error("Network error: ${e.message}"))
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected error during APK processing", e)
            emit(ProcessResult.Error("Unexpected error: ${e.message}"))
        }
    }

    /**
     * Check processing status
     */
    fun checkStatus(jobId: String): Flow<StatusResult> = flow {
        try {
            val response = apiService.checkStatus(jobId)
            if (response.isSuccessful) {
                response.body()?.let { statusResponse ->
                    emit(StatusResult.Success(statusResponse))
                } ?: emit(StatusResult.Error("Empty response body"))
            } else if (response.code() == 404) {
                emit(StatusResult.NotFound(jobId))
            } else {
                val errorBody = response.errorBody()?.string()
                val errorResponse = parseErrorResponse(errorBody)
                emit(StatusResult.Error(errorResponse?.error ?: "HTTP ${response.code()}: ${response.message()}"))
            }
        } catch (e: IOException) {
            Log.e(TAG, "Network error during status check", e)
            emit(StatusResult.Error("Network error: ${e.message}"))
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected error during status check", e)
            emit(StatusResult.Error("Unexpected error: ${e.message}"))
        }
    }

    /**
     * Download processed APK
     */
    fun downloadApk(jobId: String): Flow<DownloadResult> = flow {
        try {
            val response = apiService.downloadApk(jobId)
            if (response.isSuccessful) {
                response.body()?.let { responseBody ->
                    emit(DownloadResult.Success(responseBody))
                } ?: emit(DownloadResult.Error("Empty response body"))
            } else if (response.code() == 404) {
                emit(DownloadResult.NotFound("File not found or expired"))
            } else {
                val errorBody = response.errorBody()?.string()
                val errorResponse = parseErrorResponse(errorBody)
                emit(DownloadResult.Error(errorResponse?.error ?: "HTTP ${response.code()}: ${response.message()}"))
            }
        } catch (e: IOException) {
            Log.e(TAG, "Network error during download", e)
            emit(DownloadResult.Error("Network error: ${e.message}"))
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected error during download", e)
            emit(DownloadResult.Error("Unexpected error: ${e.message}"))
        }
    }

    /**
     * Manual cleanup
     */
    suspend fun cleanup(): Result<Map<String, String>> {
        return try {
            val response = apiService.cleanup()
            if (response.isSuccessful) {
                response.body()?.let { Result.success(it) } ?: Result.failure(Exception("Empty response"))
            } else {
                Result.failure(Exception("HTTP ${response.code()}: ${response.message()}"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error during cleanup", e)
            Result.failure(e)
        }
    }

    private fun createFilePart(file: File): MultipartBody.Part {
        val requestFile = file.asRequestBody("application/vnd.android.package-archive".toMediaTypeOrNull())
        return MultipartBody.Part.createFormData("file", file.name, requestFile)
    }

    private fun createTextPart(name: String, value: String): MultipartBody.Part {
        val requestBody = value.toRequestBody("text/plain".toMediaTypeOrNull())
        return MultipartBody.Part.createFormData(name, null, requestBody)
    }

    private fun parseErrorResponse(errorBody: String?): ErrorResponse? {
        return try {
            // Simple JSON parsing - in production, use proper JSON parser
            if (errorBody?.contains("\"error\"") == true) {
                val error = errorBody.substringAfter("\"error\":\"").substringBefore("\"")
                val details = if (errorBody.contains("\"details\"")) {
                    errorBody.substringAfter("\"details\":\"").substringBefore("\"")
                } else null
                ErrorResponse(error, details)
            } else null
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing error response", e)
            null
        }
    }
}
