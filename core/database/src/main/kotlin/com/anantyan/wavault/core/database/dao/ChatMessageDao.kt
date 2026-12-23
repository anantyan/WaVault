package com.anantyan.wavault.core.database.dao

import androidx.paging.PagingSource
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.anantyan.wavault.core.database.entity.ChatMessageEntity
import com.anantyan.wavault.core.model.MediaType
import kotlinx.coroutines.flow.Flow

data class SenderMessageCount(
    val sender: String,
    val messageCount: Int,
)

data class MediaTypeCount(
    val mediaType: MediaType,
    val count: Int,
)

data class TimeBucketCount(
    val bucket: String,
    val count: Int,
)

data class ChatDateSpan(
    val firstEpoch: Long?,
    val lastEpoch: Long?,
)

data class MessageScanRow(
    val id: Long,
    @ColumnInfo(name = "room_id")
    val roomId: Long,
    @ColumnInfo(name = "sequence_index")
    val sequenceIndex: Int,
    @ColumnInfo(name = "timestamp_epoch")
    val timestampEpoch: Long,
    val sender: String?,
    val content: String,
)

data class ChatMessageSearchRow(
    val id: Long,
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
    @ColumnInfo(name = "room_title")
    val roomTitle: String,
)

@Dao
interface ChatMessageDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBatch(messages: List<ChatMessageEntity>)

    @Query("SELECT * FROM chat_messages WHERE room_id = :roomId ORDER BY sequence_index DESC")
    fun pagingSourceByRoom(roomId: Long): PagingSource<Int, ChatMessageEntity>

    @Query(
        """
        SELECT chat_messages.*
        FROM chat_messages
        JOIN chat_messages_fts ON chat_messages.id = chat_messages_fts.docid
        WHERE chat_messages_fts MATCH :query
        ORDER BY chat_messages.timestamp_epoch DESC
        LIMIT :limit
        """,
    )
    fun searchFts(query: String, limit: Int = 100): Flow<List<ChatMessageEntity>>

    @Query(
        """
        SELECT chat_messages.id,
               chat_messages.room_id,
               chat_messages.sequence_index,
               chat_messages.timestamp_raw,
               chat_messages.timestamp_epoch,
               chat_messages.sender,
               chat_messages.content,
               chat_messages.media_relative_path,
               chat_messages.media_type,
               chat_rooms.title AS room_title
        FROM chat_messages
        JOIN chat_messages_fts ON chat_messages.id = chat_messages_fts.docid
        JOIN chat_rooms ON chat_messages.room_id = chat_rooms.id
        WHERE chat_messages_fts MATCH :query
          AND (:roomId IS NULL OR chat_messages.room_id = :roomId)
          AND (:sender IS NULL OR chat_messages.sender = :sender)
          AND (:mediaType IS NULL OR chat_messages.media_type = :mediaType)
          AND (:startEpoch IS NULL OR chat_messages.timestamp_epoch >= :startEpoch)
          AND (:endEpoch IS NULL OR chat_messages.timestamp_epoch <= :endEpoch)
        ORDER BY chat_messages.timestamp_epoch DESC, chat_messages.sequence_index DESC
        LIMIT :limit
        """,
    )
    fun searchFtsFiltered(
        query: String,
        roomId: Long?,
        sender: String?,
        mediaType: MediaType?,
        startEpoch: Long?,
        endEpoch: Long?,
        limit: Int = 150,
    ): Flow<List<ChatMessageSearchRow>>

    @Query(
        """
        SELECT chat_messages.id,
               chat_messages.room_id,
               chat_messages.sequence_index,
               chat_messages.timestamp_raw,
               chat_messages.timestamp_epoch,
               chat_messages.sender,
               chat_messages.content,
               chat_messages.media_relative_path,
               chat_messages.media_type,
               chat_rooms.title AS room_title
        FROM chat_messages
        JOIN chat_rooms ON chat_messages.room_id = chat_rooms.id
        WHERE (:roomId IS NULL OR chat_messages.room_id = :roomId)
          AND (:sender IS NULL OR chat_messages.sender = :sender)
          AND (:mediaType IS NULL OR chat_messages.media_type = :mediaType)
          AND (:startEpoch IS NULL OR chat_messages.timestamp_epoch >= :startEpoch)
          AND (:endEpoch IS NULL OR chat_messages.timestamp_epoch <= :endEpoch)
        ORDER BY chat_messages.timestamp_epoch DESC, chat_messages.sequence_index DESC
        LIMIT :limit
        """,
    )
    fun filterMessages(
        roomId: Long?,
        sender: String?,
        mediaType: MediaType?,
        startEpoch: Long?,
        endEpoch: Long?,
        limit: Int = 150,
    ): Flow<List<ChatMessageSearchRow>>

    @Query("SELECT DISTINCT sender FROM chat_messages WHERE room_id = :roomId AND sender IS NOT NULL ORDER BY sender ASC")
    suspend fun getDistinctSenders(roomId: Long): List<String>

    @Query("SELECT DISTINCT sender FROM chat_messages WHERE sender IS NOT NULL ORDER BY sender ASC")
    suspend fun getDistinctSendersAll(): List<String>

    @Query("SELECT sequence_index FROM chat_messages WHERE id = :messageId")
    suspend fun getSequenceIndexById(messageId: Long): Int?

    @Query("SELECT COUNT(*) FROM chat_messages WHERE room_id = :roomId AND sequence_index > :sequenceIndex")
    suspend fun countMessagesNewerThan(roomId: Long, sequenceIndex: Int): Int

    @Query("SELECT * FROM chat_messages WHERE room_id = :roomId ORDER BY sequence_index ASC LIMIT 1")
    suspend fun getFirstMessage(roomId: Long): ChatMessageEntity?

    @Query("SELECT * FROM chat_messages WHERE room_id = :roomId ORDER BY sequence_index DESC LIMIT :limit")
    suspend fun getLastMessages(roomId: Long, limit: Int = 5): List<ChatMessageEntity>

    @Query("SELECT COUNT(*) FROM chat_messages WHERE room_id = :roomId AND media_type != 'NONE'")
    suspend fun countMediaMessages(roomId: Long): Int

    @Query(
        """
        SELECT sender AS sender, COUNT(*) AS messageCount
        FROM chat_messages
        WHERE room_id = :roomId AND sender IS NOT NULL
        GROUP BY sender
        ORDER BY messageCount DESC
        """,
    )
    suspend fun getSenderMessageCounts(roomId: Long): List<SenderMessageCount>

    @Query(
        """
        SELECT media_type AS mediaType, COUNT(*) AS count
        FROM chat_messages
        WHERE room_id = :roomId
        GROUP BY media_type
        """,
    )
    suspend fun getMediaTypeCounts(roomId: Long): List<MediaTypeCount>

    @Query("SELECT COUNT(*) FROM chat_messages WHERE (:roomId IS NULL OR room_id = :roomId)")
    suspend fun getTotalMessageCount(roomId: Long?): Int

    @Query(
        """
        SELECT sender AS sender, COUNT(*) AS messageCount
        FROM chat_messages
        WHERE (:roomId IS NULL OR room_id = :roomId) AND sender IS NOT NULL
        GROUP BY sender
        ORDER BY messageCount DESC
        LIMIT :limit
        """,
    )
    suspend fun getTopSenders(roomId: Long?, limit: Int = 10): List<SenderMessageCount>

    @Query(
        """
        SELECT media_type AS mediaType, COUNT(*) AS count
        FROM chat_messages
        WHERE (:roomId IS NULL OR room_id = :roomId)
        GROUP BY media_type
        """,
    )
    suspend fun getMediaTypeBreakdown(roomId: Long?): List<MediaTypeCount>

    @Query(
        """
        SELECT strftime('%H', timestamp_epoch / 1000, 'unixepoch', 'localtime') AS bucket, COUNT(*) AS count
        FROM chat_messages
        WHERE (:roomId IS NULL OR room_id = :roomId) AND timestamp_epoch > 0
        GROUP BY bucket
        ORDER BY bucket ASC
        """,
    )
    suspend fun getHourlyActivity(roomId: Long?): List<TimeBucketCount>

    @Query(
        """
        SELECT strftime('%w', timestamp_epoch / 1000, 'unixepoch', 'localtime') AS bucket, COUNT(*) AS count
        FROM chat_messages
        WHERE (:roomId IS NULL OR room_id = :roomId) AND timestamp_epoch > 0
        GROUP BY bucket
        ORDER BY bucket ASC
        """,
    )
    suspend fun getDayOfWeekActivity(roomId: Long?): List<TimeBucketCount>

    @Query(
        """
        SELECT strftime('%Y-%m', timestamp_epoch / 1000, 'unixepoch', 'localtime') AS bucket, COUNT(*) AS count
        FROM chat_messages
        WHERE (:roomId IS NULL OR room_id = :roomId) AND timestamp_epoch > 0
        GROUP BY bucket
        ORDER BY bucket DESC
        LIMIT :limit
        """,
    )
    suspend fun getMonthlyTrend(roomId: Long?, limit: Int = 12): List<TimeBucketCount>

    @Query(
        """
        SELECT * FROM chat_messages
        WHERE (:roomId IS NULL OR room_id = :roomId) AND LENGTH(TRIM(content)) > 0
        ORDER BY timestamp_epoch DESC, sequence_index DESC
        LIMIT :limit
        """,
    )
    suspend fun getRecentMessagesForExtraction(roomId: Long?, limit: Int = 400): List<ChatMessageEntity>

    @Query(
        """
        SELECT MIN(timestamp_epoch) AS firstEpoch, MAX(timestamp_epoch) AS lastEpoch
        FROM chat_messages
        WHERE (:roomId IS NULL OR room_id = :roomId) AND timestamp_epoch > 0
        """,
    )
    suspend fun getDateSpan(roomId: Long?): ChatDateSpan?

    @Query(
        """
        SELECT * FROM chat_messages
        WHERE (:roomId IS NULL OR room_id = :roomId) AND LENGTH(TRIM(content)) > 0
        ORDER BY timestamp_epoch ASC, sequence_index ASC
        LIMIT :limit
        """,
    )
    suspend fun getEarliestMessagesForSummary(roomId: Long?, limit: Int = 80): List<ChatMessageEntity>

    @Query(
        """
        SELECT id, room_id, sequence_index, timestamp_epoch, sender, content
        FROM chat_messages
        WHERE room_id = :roomId AND sequence_index > :afterSequenceIndex
        ORDER BY sequence_index ASC
        LIMIT :limit
        """,
    )
    suspend fun getMessagesBatchAfterSequence(
        roomId: Long,
        afterSequenceIndex: Int,
        limit: Int = 2000,
    ): List<MessageScanRow>

    @Query(
        """
        SELECT id, room_id, sequence_index, timestamp_epoch, sender, content
        FROM chat_messages
        WHERE (:roomId IS NULL OR room_id = :roomId) AND id < :beforeId
        ORDER BY id DESC
        LIMIT :limit
        """,
    )
    suspend fun getMessagesBatchBeforeId(
        roomId: Long?,
        beforeId: Long,
        limit: Int = 2000,
    ): List<MessageScanRow>
}
