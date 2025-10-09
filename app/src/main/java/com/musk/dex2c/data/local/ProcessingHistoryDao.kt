package com.musk.dex2c.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

/**
 * DAO for ProcessingHistory operations
 */
@Dao
interface ProcessingHistoryDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(history: ProcessingHistory): Long

    @Update
    suspend fun update(history: ProcessingHistory)

    @Delete
    suspend fun delete(history: ProcessingHistory)

    @Query("SELECT * FROM processing_history ORDER BY processingDate DESC")
    fun getAllHistory(): Flow<List<ProcessingHistory>>

    @Query("SELECT * FROM processing_history WHERE id = :id")
    suspend fun getHistoryById(id: Long): ProcessingHistory?

    @Query("SELECT * FROM processing_history WHERE jobId = :jobId")
    suspend fun getHistoryByJobId(jobId: String): ProcessingHistory?

    @Query("SELECT * FROM processing_history WHERE status = :status ORDER BY processingDate DESC")
    fun getHistoryByStatus(status: ProcessingStatus): Flow<List<ProcessingHistory>>

    @Query("DELETE FROM processing_history WHERE processingDate < :beforeDate")
    suspend fun deleteOldHistory(beforeDate: Long)

    @Query("SELECT COUNT(*) FROM processing_history")
    suspend fun getHistoryCount(): Int

    @Query("UPDATE processing_history SET status = :status WHERE jobId = :jobId")
    suspend fun updateStatus(jobId: String, status: ProcessingStatus)

    @Query("UPDATE processing_history SET downloadPath = :downloadPath, status = :status WHERE jobId = :jobId")
    suspend fun updateDownloadPath(jobId: String, downloadPath: String, status: ProcessingStatus)
}
