package com.anantyan.wavault.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import com.anantyan.wavault.core.database.dao.ChatMessageDao
import com.anantyan.wavault.core.database.dao.ChatRoomDao
import com.anantyan.wavault.core.database.entity.ChatMessageEntity
import com.anantyan.wavault.core.database.entity.ChatMessageFts
import com.anantyan.wavault.core.database.entity.ChatRoomEntity
import com.anantyan.wavault.core.model.MediaType

internal class MediaTypeConverters {
    @TypeConverter
    fun fromMediaType(value: MediaType): String = value.name

    @TypeConverter
    fun toMediaType(raw: String): MediaType =
        runCatching { MediaType.valueOf(raw) }.getOrDefault(MediaType.NONE)
}

@Database(
    entities = [
        ChatRoomEntity::class,
        ChatMessageEntity::class,
        ChatMessageFts::class,
    ],
    version = 1,
    // shortcut: exportSchema=false until DB migration v2 is added
    exportSchema = false,
)
@TypeConverters(MediaTypeConverters::class)
abstract class WaVaultDatabase : RoomDatabase() {
    abstract fun chatRoomDao(): ChatRoomDao
    abstract fun chatMessageDao(): ChatMessageDao

    companion object {
        const val DATABASE_NAME: String = "wavault.db"
    }
}
