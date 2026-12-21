package com.anantyan.wavault.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.anantyan.wavault.core.database.entity.ChatRoomEntity
import com.anantyan.wavault.core.database.entity.ChatScrollPositionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatRoomDao {

    @Query("SELECT * FROM chat_rooms ORDER BY last_message_epoch DESC, created_at_epoch DESC")
    fun observeAll(): Flow<List<ChatRoomEntity>>

    @Query("SELECT * FROM chat_rooms")
    suspend fun getAll(): List<ChatRoomEntity>

    @Query("SELECT * FROM chat_rooms WHERE id = :roomId")
    fun observeById(roomId: Long): Flow<ChatRoomEntity?>

    @Query("SELECT * FROM chat_rooms WHERE id = :roomId")
    suspend fun getById(roomId: Long): ChatRoomEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(room: ChatRoomEntity): Long

    @Query(
        """
        UPDATE chat_rooms
        SET message_count = :messageCount,
            last_message_preview = :lastMessagePreview,
            last_message_epoch = :lastMessageEpoch,
            media_dir_path = :mediaDirPath
        WHERE id = :roomId
        """,
    )
    suspend fun updateStats(
        roomId: Long,
        messageCount: Int,
        lastMessagePreview: String?,
        lastMessageEpoch: Long,
        mediaDirPath: String?,
    )

    @Query("UPDATE chat_rooms SET title = :title WHERE id = :roomId")
    suspend fun rename(roomId: Long, title: String)

    @Query("UPDATE chat_rooms SET my_sender_name = :mySenderName WHERE id = :roomId")
    suspend fun updateMySenderName(roomId: Long, mySenderName: String?)

    @Query("DELETE FROM chat_rooms WHERE id = :roomId")
    suspend fun deleteById(roomId: Long)

    @Transaction
    suspend fun finalizeImportAndReplace(
        newRoomId: Long,
        title: String,
        messageCount: Int,
        lastMessagePreview: String?,
        lastMessageEpoch: Long,
        mediaDirPath: String?,
        mySenderName: String?,
        replacedRoomIds: List<Long>,
    ) {
        rename(newRoomId, title)
        updateStats(
            roomId = newRoomId,
            messageCount = messageCount,
            lastMessagePreview = lastMessagePreview,
            lastMessageEpoch = lastMessageEpoch,
            mediaDirPath = mediaDirPath,
        )
        if (mySenderName != null) {
            updateMySenderName(newRoomId, mySenderName)
        }
        for (oldId in replacedRoomIds) {
            if (oldId != newRoomId) {
                deleteById(oldId)
            }
        }
    }

    @Query("SELECT * FROM chat_scroll_positions WHERE room_id = :roomId")
    suspend fun getScrollPosition(roomId: Long): ChatScrollPositionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertScrollPosition(position: ChatScrollPositionEntity)

    @Query("DELETE FROM chat_scroll_positions WHERE room_id = :roomId")
    suspend fun clearScrollPosition(roomId: Long)
}
