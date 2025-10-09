package com.musk.dex2c.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.Date

/**
 * Room entity for storing APK processing history
 */
@Entity(tableName = "processing_history")
data class ProcessingHistory(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val jobId: String,
    val fileName: String,
    val inputSize: Long? = null,
    val outputSize: Long? = null,
    val processingDate: Date = Date(),
    val status: ProcessingStatus = ProcessingStatus.PENDING,
    val downloadPath: String? = null,
    val errorMessage: String? = null,

    // Processing options
    val obfuscate: Boolean? = null,
    val dynamicRegister: Boolean? = null,
    val skipSynthetic: Boolean? = null,
    val noBuild: Boolean? = null,
    val forceKeepLibs: Boolean? = null,
    val disableSigning: Boolean? = null,
    val filter: String? = null,
    val customLoader: String? = null,
    val sourceDir: String? = null,
    val projectArchive: String? = null
)

/**
 * Processing status enum
 */
enum class ProcessingStatus {
    PENDING,
    PROCESSING,
    COMPLETED,
    FAILED,
    DOWNLOADED
}
