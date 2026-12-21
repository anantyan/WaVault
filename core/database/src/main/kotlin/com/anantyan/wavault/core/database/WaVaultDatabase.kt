package com.anantyan.wavault.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.anantyan.wavault.core.database.dao.ChatMessageDao
import com.anantyan.wavault.core.database.dao.ChatRoomDao
import com.anantyan.wavault.core.database.entity.ChatMessageEntity
import com.anantyan.wavault.core.database.entity.ChatMessageFts
import com.anantyan.wavault.core.database.entity.ChatRoomEntity
import com.anantyan.wavault.core.database.entity.ChatScrollPositionEntity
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
        ChatScrollPositionEntity::class,
    ],
    version = 2,
    // shortcut: exportSchema=false until exported schema snapshots are introduced
    exportSchema = false,
)
@TypeConverters(MediaTypeConverters::class)
abstract class WaVaultDatabase : RoomDatabase() {
    abstract fun chatRoomDao(): ChatRoomDao
    abstract fun chatMessageDao(): ChatMessageDao

    companion object {
        const val DATABASE_NAME: String = "wavault.db"

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `chat_scroll_positions` (
                        `room_id` INTEGER NOT NULL,
                        `anchor_message_id` INTEGER NOT NULL,
                        `scroll_offset_px` INTEGER NOT NULL,
                        PRIMARY KEY(`room_id`),
                        FOREIGN KEY(`room_id`) REFERENCES `chat_rooms`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
            }
        }
    }
}
