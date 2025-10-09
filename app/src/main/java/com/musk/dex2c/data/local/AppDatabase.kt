package com.musk.dex2c.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

/**
 * Room database for the Dex2C app
 */
@Database(
    entities = [ProcessingHistory::class],
    version = 1,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {

    abstract fun processingHistoryDao(): ProcessingHistoryDao

    companion object {
        const val DATABASE_NAME = "dex2c_database"
    }
}
