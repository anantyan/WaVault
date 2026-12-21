package com.anantyan.wavault.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

@Entity(
    tableName = "chat_scroll_positions",
    foreignKeys = [
        ForeignKey(
            entity = ChatRoomEntity::class,
            parentColumns = ["id"],
            childColumns = ["room_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class ChatScrollPositionEntity(
    @PrimaryKey
    @ColumnInfo(name = "room_id")
    val roomId: Long,
    @ColumnInfo(name = "anchor_message_id")
    val anchorMessageId: Long,
    @ColumnInfo(name = "scroll_offset_px")
    val scrollOffsetPx: Int = 0,
)
