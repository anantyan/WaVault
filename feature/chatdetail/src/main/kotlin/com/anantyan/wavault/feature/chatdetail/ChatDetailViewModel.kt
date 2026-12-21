package com.anantyan.wavault.feature.chatdetail

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.insertSeparators
import androidx.paging.map
import com.anantyan.wavault.core.database.dao.ChatMessageDao
import com.anantyan.wavault.core.database.dao.ChatRoomDao
import com.anantyan.wavault.core.database.entity.ChatScrollPositionEntity
import com.anantyan.wavault.core.database.mapper.toDomain
import com.anantyan.wavault.core.datastore.UserPreferencesDataSource
import com.anantyan.wavault.core.media.AudioPlaybackState
import com.anantyan.wavault.core.media.AudioPlayerController
import com.anantyan.wavault.core.model.ChatMessage
import com.anantyan.wavault.core.model.ChatRoom
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

sealed interface ChatTimelineItem {
    @Immutable
    data class MessageItem(
        val message: ChatMessage,
        val dayKey: Long,
        val formattedTime: String,
    ) : ChatTimelineItem

    @Immutable
    data class DateHeader(
        val anchorMessageId: Long,
        val dayKey: Long,
        val label: String,
    ) : ChatTimelineItem
}

@Immutable
data class ChatScrollAnchor(
    val roomId: Long,
    val messageId: Long,
    val scrollOffsetPx: Int,
    val isSearchTarget: Boolean,
)

sealed interface ScrollRestoreState {
    data object Pending : ScrollRestoreState
    data class Ready(
        val roomId: Long,
        val targetMessageId: Long?,
        val anchor: ChatScrollAnchor?,
        val forceLatestNonce: Int = 0,
    ) : ScrollRestoreState
}

sealed interface ScrollPositionSnapshot {
    data object AtLatest : ScrollPositionSnapshot
    data class AtMessage(
        val messageId: Long,
        val scrollOffsetPx: Int,
    ) : ScrollPositionSnapshot
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ChatDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val chatRoomDao: ChatRoomDao,
    private val chatMessageDao: ChatMessageDao,
    private val audioPlayerController: AudioPlayerController,
    private val userPreferencesDataSource: UserPreferencesDataSource,
) : ViewModel() {

    private data class RoomTarget(
        val roomId: Long,
        val targetMessageId: Long?,
        val forceLatestNonce: Int = 0,
    )

    private val initialRoomId = savedStateHandle.get<Long>("roomId")
    private val initialTargetMessageId = savedStateHandle.get<Long>("targetMessageId")

    private val roomTargetFlow = MutableStateFlow(
        initialRoomId?.let { RoomTarget(roomId = it, targetMessageId = initialTargetMessageId) },
    )

    private val _highlightedMessageId = MutableStateFlow(initialTargetMessageId)
    val highlightedMessageId: StateFlow<Long?> = _highlightedMessageId.asStateFlow()

    private val _scrollRestoreState = MutableStateFlow<ScrollRestoreState>(ScrollRestoreState.Pending)
    val scrollRestoreState: StateFlow<ScrollRestoreState> = _scrollRestoreState.asStateFlow()

    private var highlightClearJob: Job? = null
    // Outlives viewModelScope so a final scroll write launched on back navigation completes cleanly.
    private val persistenceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var latestObservedScroll: Pair<Long, ScrollPositionSnapshot>? = null

    @Volatile
    private var lastPersistedScroll: Pair<Long, ScrollPositionSnapshot>? = null

    val audioState: StateFlow<AudioPlaybackState> = audioPlayerController.state

    val ownerIdentity: StateFlow<Pair<String, String>> = userPreferencesDataSource.preferences
        .map { prefs -> prefs.ownerPhoneNumber to prefs.ownerDisplayName }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = "" to "",
        )

    val room: StateFlow<ChatRoom?> = roomTargetFlow
        .filterNotNull()
        .map { it.roomId }
        .distinctUntilChanged()
        .flatMapLatest { id ->
            chatRoomDao.observeById(id)
                .map { it?.toDomain() }
                .distinctUntilChanged()
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null,
        )

    val participants: StateFlow<List<String>> = roomTargetFlow
        .filterNotNull()
        .map { it.roomId }
        .distinctUntilChanged()
        .flatMapLatest { id ->
            flow {
                emit(withContext(Dispatchers.IO) { chatMessageDao.getDistinctSenders(id) })
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    val messages: Flow<PagingData<ChatTimelineItem>> = roomTargetFlow
        .filterNotNull()
        .distinctUntilChanged()
        .flatMapLatest { target ->
            val zoneId = ZoneId.systemDefault()
            flow {
                val (anchor, initialOffset) = resolveInitialAnchorAndOffset(
                    roomId = target.roomId,
                    targetMessageId = target.targetMessageId,
                    forceLatest = target.forceLatestNonce > 0,
                )
                _scrollRestoreState.value = ScrollRestoreState.Ready(
                    roomId = target.roomId,
                    targetMessageId = target.targetMessageId,
                    anchor = anchor,
                    forceLatestNonce = target.forceLatestNonce,
                )
                emit(initialOffset)
            }.flatMapLatest { initialOffset ->
                Pager(
                    config = PagingConfig(
                        pageSize = PAGE_SIZE,
                        prefetchDistance = PREFETCH_DISTANCE,
                        initialLoadSize = INITIAL_LOAD_SIZE,
                        maxSize = MAX_CACHED_ITEMS,
                        enablePlaceholders = false,
                    ),
                    initialKey = initialOffset,
                ) {
                    chatMessageDao.pagingSourceByRoom(target.roomId)
                }.flow.map { pagingData ->
                    pagingData
                        .map { entity ->
                            val domain = entity.toDomain()
                            val zoned = Instant.ofEpochMilli(domain.timestampEpoch).atZone(zoneId)
                            ChatTimelineItem.MessageItem(
                                message = domain,
                                dayKey = zoned.toLocalDate().toEpochDay(),
                                formattedTime = zoned.format(messageTimeFormatter),
                            )
                        }
                        .insertSeparators { before: ChatTimelineItem.MessageItem?, after: ChatTimelineItem.MessageItem? ->
                            buildDescendingDateHeader(before = before, after = after, zoneId = zoneId)
                        }
                }
            }
        }
        .cachedIn(viewModelScope)

    fun setRoomId(roomId: Long) {
        setRoomAndTarget(roomId = roomId, targetMessageId = null)
    }

    fun setRoomAndTarget(roomId: Long, targetMessageId: Long? = null) {
        val previous = roomTargetFlow.value
        if (previous == null || previous.roomId != roomId || previous.targetMessageId != targetMessageId) {
            if (previous != null) {
                flushPendingScrollPosition(previous.roomId)
            }
            roomTargetFlow.value = RoomTarget(
                roomId = roomId,
                targetMessageId = targetMessageId,
                forceLatestNonce = 0,
            )
            _scrollRestoreState.value = ScrollRestoreState.Pending
            highlightClearJob?.cancel()
            _highlightedMessageId.value = targetMessageId
        }
    }

    fun jumpToLatest() {
        val current = roomTargetFlow.value ?: return
        clearHighlight()
        persistScrollPosition(current.roomId, ScrollPositionSnapshot.AtLatest)
        _scrollRestoreState.value = ScrollRestoreState.Pending
        roomTargetFlow.value = current.copy(forceLatestNonce = current.forceLatestNonce + 1)
    }

    fun recordObservedScrollPosition(roomId: Long, snapshot: ScrollPositionSnapshot) {
        latestObservedScroll = roomId to snapshot
    }

    fun persistScrollPosition(roomId: Long, snapshot: ScrollPositionSnapshot) {
        val entry = roomId to snapshot
        latestObservedScroll = entry
        if (lastPersistedScroll == entry) return
        lastPersistedScroll = entry
        persistenceScope.launch {
            runCatching {
                when (snapshot) {
                    ScrollPositionSnapshot.AtLatest -> chatRoomDao.clearScrollPosition(roomId)
                    is ScrollPositionSnapshot.AtMessage -> chatRoomDao.upsertScrollPosition(
                        ChatScrollPositionEntity(
                            roomId = roomId,
                            anchorMessageId = snapshot.messageId,
                            scrollOffsetPx = snapshot.scrollOffsetPx.coerceAtLeast(0),
                        ),
                    )
                }
            }.onFailure {
                if (lastPersistedScroll == entry) {
                    lastPersistedScroll = null
                }
            }
        }
    }

    fun flushPendingScrollPosition(roomId: Long? = null) {
        val observed = latestObservedScroll ?: return
        if (roomId != null && observed.first != roomId) return
        if (observed != lastPersistedScroll) {
            persistScrollPosition(observed.first, observed.second)
        }
    }

    override fun onCleared() {
        flushPendingScrollPosition()
        super.onCleared()
    }

    fun scheduleHighlightClear() {
        val current = _highlightedMessageId.value ?: return
        highlightClearJob?.cancel()
        highlightClearJob = viewModelScope.launch {
            delay(HIGHLIGHT_DURATION_MS)
            if (_highlightedMessageId.value == current) {
                _highlightedMessageId.value = null
            }
        }
    }

    fun clearHighlight() {
        highlightClearJob?.cancel()
        _highlightedMessageId.value = null
    }

    fun selectMySenderName(senderName: String?) {
        val id = roomTargetFlow.value?.roomId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            chatRoomDao.updateMySenderName(roomId = id, mySenderName = senderName)
        }
    }

    fun toggleAudio(messageId: Long, file: File) {
        audioPlayerController.playOrToggle(messageId = messageId, file = file)
    }

    fun seekAudio(messageId: Long, positionMs: Long) {
        audioPlayerController.seekTo(messageId = messageId, positionMs = positionMs)
    }

    fun cycleAudioSpeed() {
        audioPlayerController.cycleSpeed()
    }

    fun stopAudio() {
        audioPlayerController.stop()
    }

    internal suspend fun resolveInitialAnchorAndOffset(
        roomId: Long,
        targetMessageId: Long?,
        forceLatest: Boolean = false,
    ): Pair<ChatScrollAnchor?, Int> = withContext(Dispatchers.IO) {
        if (forceLatest) {
            return@withContext null to 0
        }
        val candidate = if (targetMessageId != null) {
            ChatScrollAnchor(
                roomId = roomId,
                messageId = targetMessageId,
                scrollOffsetPx = 0,
                isSearchTarget = true,
            )
        } else {
            chatRoomDao.getScrollPosition(roomId)?.let { saved ->
                ChatScrollAnchor(
                    roomId = roomId,
                    messageId = saved.anchorMessageId,
                    scrollOffsetPx = saved.scrollOffsetPx.coerceAtLeast(0),
                    isSearchTarget = false,
                )
            }
        } ?: return@withContext null to 0

        val sequenceIndex = chatMessageDao.getSequenceIndexById(candidate.messageId)
        if (sequenceIndex == null) {
            if (!candidate.isSearchTarget) {
                chatRoomDao.clearScrollPosition(roomId)
            }
            return@withContext null to 0
        }

        val newerCount = chatMessageDao.countMessagesNewerThan(roomId, sequenceIndex)
        candidate to maxOf(0, newerCount - JUMP_CONTEXT_PADDING)
    }

    internal suspend fun computeInitialOffset(roomId: Long, targetMessageId: Long?): Int {
        if (targetMessageId == null) return 0
        return withContext(Dispatchers.IO) {
            val sequenceIndex = chatMessageDao.getSequenceIndexById(targetMessageId) ?: return@withContext 0
            val newerCount = chatMessageDao.countMessagesNewerThan(roomId, sequenceIndex)
            maxOf(0, newerCount - JUMP_CONTEXT_PADDING)
        }
    }

    companion object {
        const val PAGE_SIZE = 50
        const val PREFETCH_DISTANCE = 20
        const val INITIAL_LOAD_SIZE = 100
        const val MAX_CACHED_ITEMS = 300
        const val JUMP_CONTEXT_PADDING = 15
        const val HIGHLIGHT_DURATION_MS = 1_800L

        private val indonesianLocale = Locale.forLanguageTag("id-ID")
        private val messageTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)
        private val headerSameYearFormatter = DateTimeFormatter.ofPattern("d MMMM", indonesianLocale)
        private val headerFullDateFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", indonesianLocale)

        private val lightSenderPalette = listOf(
            Color(0xFF1F6A5F),
            Color(0xFF2F5E85),
            Color(0xFF6B538C),
            Color(0xFF8C4A32),
            Color(0xFF51643F),
            Color(0xFF7A5368),
        )

        private val darkSenderPalette = listOf(
            Color(0xFF8ED3C7),
            Color(0xFFA2C9EB),
            Color(0xFFCFB8EB),
            Color(0xFFE8B49E),
            Color(0xFFB8CE9F),
            Color(0xFFE0B4CB),
        )

        internal fun senderColorIndex(sender: String, paletteSize: Int): Int {
            if (paletteSize <= 0) return 0
            return (sender.hashCode() and Int.MAX_VALUE) % paletteSize
        }

        fun senderAccentColor(sender: String, isDarkTheme: Boolean): Color {
            val palette = if (isDarkTheme) darkSenderPalette else lightSenderPalette
            return palette[senderColorIndex(sender, palette.size)]
        }

        /**
         * For `reverseLayout = true` over a `sequence_index DESC` stream:
         * `before` is the newer message (rendered visually below `after`), and `after` is older.
         * Emitting when `before != null && (after == null || before.dayKey != after.dayKey)`
         * places the date divider directly ABOVE the first chronological message of `before`'s day.
         */
        internal fun buildDescendingDateHeader(
            before: ChatTimelineItem.MessageItem?,
            after: ChatTimelineItem.MessageItem?,
            zoneId: ZoneId = ZoneId.systemDefault(),
            today: LocalDate = LocalDate.now(zoneId),
        ): ChatTimelineItem.DateHeader? {
            if (before == null) return null
            if (after == null || before.dayKey != after.dayKey) {
                return ChatTimelineItem.DateHeader(
                    anchorMessageId = before.message.id,
                    dayKey = before.dayKey,
                    label = formatDateHeader(LocalDate.ofEpochDay(before.dayKey), today),
                )
            }
            return null
        }

        internal fun formatDateHeader(date: LocalDate, today: LocalDate): String = when (date) {
            today -> "Hari ini"
            today.minusDays(1) -> "Kemarin"
            else -> if (date.year == today.year) {
                date.format(headerSameYearFormatter)
            } else {
                date.format(headerFullDateFormatter)
            }
        }
    }
}
