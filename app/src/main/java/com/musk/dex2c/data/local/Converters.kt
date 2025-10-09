package com.musk.dex2c.data.local

import androidx.room.TypeConverter
import java.util.Date

/**
 * Type converters for Room database
 */
class Converters {

    @TypeConverter
    fun fromTimestamp(value: Long?): Date? {
        return value?.let { Date(it) }
    }

    @TypeConverter
    fun dateToTimestamp(date: Date?): Long? {
        return date?.time
    }

    @TypeConverter
    fun fromProcessingStatus(status: ProcessingStatus?): String? {
        return status?.name
    }

    @TypeConverter
    fun toProcessingStatus(status: String?): ProcessingStatus? {
        return status?.let { ProcessingStatus.valueOf(it) }
    }
}
