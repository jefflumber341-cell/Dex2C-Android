package com.musk.dex2c.data.models

import com.google.gson.annotations.SerializedName

/**
 * Base response wrapper for API responses
 */
data class ApiResponse<T>(
    val data: T? = null,
    val error: String? = null
)

/**
 * Health check response
 */
data class HealthResponse(
    val status: String,
    val service: String
)

/**
 * Processing options for APK file
 */
data class ProcessingOptions(
    @SerializedName("obfuscate") val obfuscate: Boolean? = null,
    @SerializedName("dynamic_register") val dynamicRegister: Boolean? = null,
    @SerializedName("skip_synthetic") val skipSynthetic: Boolean? = null,
    @SerializedName("no_build") val noBuild: Boolean? = null,
    @SerializedName("force_keep_libs") val forceKeepLibs: Boolean? = null,
    @SerializedName("disable_signing") val disableSigning: Boolean? = null,
    val filter: String? = null,
    @SerializedName("custom_loader") val customLoader: String? = null,
    @SerializedName("source_dir") val sourceDir: String? = null,
    @SerializedName("project_archive") val projectArchive: String? = null
)

/**
 * APK processing response
 */
data class ProcessResponse(
    val status: String, // "completed", "not_found", etc.
    @SerializedName("jobId") val jobId: String,
    @SerializedName("inputSize") val inputSize: Long? = null,
    @SerializedName("outputSize") val outputSize: Long? = null,
    @SerializedName("downloadUrl") val downloadUrl: String? = null
)

/**
 * Processing status response
 */
data class StatusResponse(
    val status: String, // "completed", "not_found", etc.
    @SerializedName("jobId") val jobId: String,
    @SerializedName("inputSize") val inputSize: Long? = null,
    @SerializedName("outputSize") val outputSize: Long? = null,
    @SerializedName("downloadUrl") val downloadUrl: String? = null
)

/**
 * Error response
 */
data class ErrorResponse(
    val error: String,
    val details: String? = null,
    val stdout: String? = null
)
