package com.anantyan.wavault.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.anantyan.wavault.core.model.MediaType

@Entity(
    tableName = "chat_messages",
    foreignKeys = [
        ForeignKey(
            entity = ChatRoomEntity::class,
            parentColumns = ["id"],
            childColumns = ["room_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["room_id", "sequence_index"]),
        Index(value = ["room_id", "timestamp_epoch"]),
    ],
)
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "room_id")
    val roomId: Long,
    @ColumnInfo(name = "sequence_index")
    val sequenceIndex: Int,
    @ColumnInfo(name = "timestamp_raw")
    val timestampRaw: String,
    @ColumnInfo(name = "timestamp_epoch")
    val timestampEpoch: Long,
    val sender: String?,
    val content: String,
    @ColumnInfo(name = "media_relative_path")
    val mediaRelativePath: String?,
    @ColumnInfo(name = "media_type")
    val mediaType: MediaType,
)
