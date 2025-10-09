package com.musk.dex2c.data.remote

import com.musk.dex2c.data.models.*
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.*

/**
 * API service interface for DCC (Dalvik Code Compiler) backend
 */
interface DccApiService {

    /**
     * Health check endpoint
     */
    @GET("/health")
    suspend fun healthCheck(): Response<HealthResponse>

    /**
     * Process APK file with multipart upload
     */
    @Multipart
    @POST("/process")
    suspend fun processApk(
        @Part file: MultipartBody.Part,
        @Part("obfuscate") obfuscate: RequestBody? = null,
        @Part("dynamic_register") dynamicRegister: RequestBody? = null,
        @Part("skip_synthetic") skipSynthetic: RequestBody? = null,
        @Part("no_build") noBuild: RequestBody? = null,
        @Part("force_keep_libs") forceKeepLibs: RequestBody? = null,
        @Part("disable_signing") disableSigning: RequestBody? = null,
        @Part("filter") filter: RequestBody? = null,
        @Part("custom_loader") customLoader: RequestBody? = null,
        @Part("source_dir") sourceDir: RequestBody? = null,
        @Part("project_archive") projectArchive: RequestBody? = null
    ): Response<ProcessResponse>

    /**
     * Check processing status
     */
    @GET("/status/{jobId}")
    suspend fun checkStatus(@Path("jobId") jobId: String): Response<StatusResponse>

    /**
     * Download processed APK file
     */
    @GET("/download/{jobId}")
    @Streaming
    suspend fun downloadApk(@Path("jobId") jobId: String): Response<ResponseBody>

    /**
     * Manual cleanup of old files
     */
    @POST("/cleanup")
    suspend fun cleanup(): Response<Map<String, String>>
}
