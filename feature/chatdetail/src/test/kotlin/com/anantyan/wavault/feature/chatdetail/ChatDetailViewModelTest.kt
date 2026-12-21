package com.anantyan.wavault.feature.chatdetail

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.anantyan.wavault.core.database.dao.ChatMessageDao
import com.anantyan.wavault.core.database.dao.ChatRoomDao
import com.anantyan.wavault.core.database.entity.ChatRoomEntity
import com.anantyan.wavault.core.database.entity.ChatScrollPositionEntity
import com.anantyan.wavault.core.datastore.UserPreferencesDataSource
import com.anantyan.wavault.core.media.AudioPlaybackState
import com.anantyan.wavault.core.media.AudioPlayerController
import com.anantyan.wavault.core.model.ChatMessage
import com.anantyan.wavault.core.model.MediaType
import com.anantyan.wavault.core.model.SenderIdentityMatcher
import com.anantyan.wavault.core.model.UserPreferences
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class ChatDetailViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var chatRoomDao: ChatRoomDao
    private lateinit var chatMessageDao: ChatMessageDao
    private lateinit var audioPlayerController: AudioPlayerController
    private lateinit var userPreferencesDataSource: UserPreferencesDataSource
    private lateinit var preferencesFlow: MutableStateFlow<UserPreferences>
    private lateinit var roomFlow: MutableStateFlow<ChatRoomEntity?>

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        roomFlow = MutableStateFlow(
            ChatRoomEntity(
                id = 5L,
                title = "Design Review",
                mySenderName = null,
                messageCount = 12,
            ),
        )
        chatRoomDao = mockk(relaxed = true) {
            every { observeById(5L) } returns roomFlow
            coEvery { getById(5L) } returns roomFlow.value
            coEvery { getScrollPosition(any()) } returns null
        }
        chatMessageDao = mockk(relaxed = true) {
            coEvery { getDistinctSenders(5L) } returns listOf("Alice", "Bob")
        }
        audioPlayerController = mockk(relaxed = true) {
            every { state } returns MutableStateFlow(AudioPlaybackState())
        }
        preferencesFlow = MutableStateFlow(UserPreferences())
        userPreferencesDataSource = mockk {
            every { preferences } returns preferencesFlow
        }
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(
        savedStateHandle: SavedStateHandle = SavedStateHandle(mapOf("roomId" to 5L)),
    ): ChatDetailViewModel = ChatDetailViewModel(
        savedStateHandle = savedStateHandle,
        chatRoomDao = chatRoomDao,
        chatMessageDao = chatMessageDao,
        audioPlayerController = audioPlayerController,
        userPreferencesDataSource = userPreferencesDataSource,
    )

    @Test
    fun loadsRoomAndParticipantsAndPersistsMySenderName() = runTest {
        val viewModel = createViewModel()

        viewModel.room.test {
            val loaded = checkNotNull(awaitItem() ?: awaitItem())
            assertEquals("Design Review", loaded.title)
            assertEquals(12, loaded.messageCount)
            cancelAndIgnoreRemainingEvents()
        }

        viewModel.participants.test {
            val senders = awaitItem().ifEmpty { awaitItem() }
            assertEquals(listOf("Alice", "Bob"), senders)
            cancelAndIgnoreRemainingEvents()
        }

        viewModel.selectMySenderName("Alice")
        advanceUntilIdle()
        coVerify(timeout = 2_000L, exactly = 1) { chatRoomDao.updateMySenderName(5L, "Alice") }
    }

    @Test
    fun setRoomId_switchesRoomWithoutRecreatingViewModel() = runTest {
        val room10Flow = MutableStateFlow<ChatRoomEntity?>(
            ChatRoomEntity(id = 10L, title = "Room Ten", messageCount = 3),
        )
        every { chatRoomDao.observeById(10L) } returns room10Flow
        coEvery { chatMessageDao.getDistinctSenders(10L) } returns listOf("Charlie")

        val viewModel = createViewModel(SavedStateHandle())

        viewModel.setRoomId(10L)

        viewModel.room.test {
            val loaded = checkNotNull(awaitItem() ?: awaitItem())
            assertEquals(10L, loaded.id)
            assertEquals("Room Ten", loaded.title)
            cancelAndIgnoreRemainingEvents()
        }

        viewModel.participants.test {
            val senders = awaitItem().ifEmpty { awaitItem() }
            assertEquals(listOf("Charlie"), senders)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun computeInitialOffset_seedsDescendingPagerWithContextPadding() = runTest {
        coEvery { chatMessageDao.getSequenceIndexById(99L) } returns 40
        coEvery { chatMessageDao.countMessagesNewerThan(5L, 40) } returns 60

        val viewModel = createViewModel(SavedStateHandle(mapOf("roomId" to 5L, "targetMessageId" to 99L)))

        assertEquals(99L, viewModel.highlightedMessageId.value)
        assertEquals(45, viewModel.computeInitialOffset(5L, 99L))

        coEvery { chatMessageDao.countMessagesNewerThan(5L, 40) } returns 5
        assertEquals(0, viewModel.computeInitialOffset(5L, 99L))
        assertEquals(0, viewModel.computeInitialOffset(5L, null))
    }

    @Test
    fun resolveInitialAnchorAndOffset_restoresSavedPositionAndPrioritizesSearchTarget() = runTest {
        coEvery { chatRoomDao.getScrollPosition(5L) } returns ChatScrollPositionEntity(
            roomId = 5L,
            anchorMessageId = 77L,
            scrollOffsetPx = 148,
        )
        coEvery { chatMessageDao.getSequenceIndexById(77L) } returns 80
        coEvery { chatMessageDao.countMessagesNewerThan(5L, 80) } returns 120

        val viewModel = createViewModel()
        val (savedAnchor, savedOffset) = viewModel.resolveInitialAnchorAndOffset(5L, null)
        assertEquals(ChatScrollAnchor(5L, 77L, 148, isSearchTarget = false), savedAnchor)
        assertEquals(105, savedOffset)

        // Search target overrides saved room scroll position.
        coEvery { chatMessageDao.getSequenceIndexById(99L) } returns 40
        coEvery { chatMessageDao.countMessagesNewerThan(5L, 40) } returns 60
        val (targetAnchor, targetOffset) = viewModel.resolveInitialAnchorAndOffset(5L, 99L)
        assertEquals(ChatScrollAnchor(5L, 99L, 0, isSearchTarget = true), targetAnchor)
        assertEquals(45, targetOffset)

        // Deleted/stale saved anchor clears DB row and resets to offset 0.
        coEvery { chatMessageDao.getSequenceIndexById(77L) } returns null
        val (clearedAnchor, clearedOffset) = viewModel.resolveInitialAnchorAndOffset(5L, null)
        assertNull(clearedAnchor)
        assertEquals(0, clearedOffset)
        coVerify(exactly = 1) { chatRoomDao.clearScrollPosition(5L) }
    }

    @Test
    fun persistScrollPosition_upsertsMessageDeduplicatesAndClearsAtLatest() = runTest {
        val viewModel = createViewModel()
        val snapshot = ScrollPositionSnapshot.AtMessage(messageId = 42L, scrollOffsetPx = 96)

        viewModel.persistScrollPosition(5L, snapshot)
        viewModel.persistScrollPosition(5L, snapshot)
        coVerify(timeout = 2_000L, exactly = 1) {
            chatRoomDao.upsertScrollPosition(
                ChatScrollPositionEntity(roomId = 5L, anchorMessageId = 42L, scrollOffsetPx = 96),
            )
        }

        viewModel.persistScrollPosition(5L, ScrollPositionSnapshot.AtLatest)
        coVerify(timeout = 2_000L, exactly = 1) {
            chatRoomDao.clearScrollPosition(5L)
        }
    }

    @Test
    fun pagingConfigConstants_areBoundedAndValidForLargeChats() {
        assertTrue(
            ChatDetailViewModel.MAX_CACHED_ITEMS >=
                ChatDetailViewModel.PAGE_SIZE + 2 * ChatDetailViewModel.PREFETCH_DISTANCE,
        )
        assertTrue(ChatDetailViewModel.INITIAL_LOAD_SIZE <= ChatDetailViewModel.MAX_CACHED_ITEMS)
    }

    @Test
    fun jumpToLatest_clearsSavedPositionAndHighlightAndForcesOffsetZero() = runTest {
        coEvery { chatRoomDao.getScrollPosition(5L) } returns ChatScrollPositionEntity(
            roomId = 5L,
            anchorMessageId = 77L,
            scrollOffsetPx = 120,
        )
        val viewModel = createViewModel(SavedStateHandle(mapOf("roomId" to 5L, "targetMessageId" to 99L)))
        assertEquals(99L, viewModel.highlightedMessageId.value)

        viewModel.jumpToLatest()

        assertNull(viewModel.highlightedMessageId.value)
        assertEquals(ScrollRestoreState.Pending, viewModel.scrollRestoreState.value)
        coVerify(timeout = 2_000L, exactly = 1) { chatRoomDao.clearScrollPosition(5L) }

        val (anchor, offset) = viewModel.resolveInitialAnchorAndOffset(5L, 99L, forceLatest = true)
        assertNull(anchor)
        assertEquals(0, offset)
    }

    @Test
    fun audioActions_delegateToAudioPlayerController() = runTest {
        val viewModel = createViewModel()
        val audioFile = File("voice.opus")

        viewModel.toggleAudio(7L, audioFile)
        viewModel.seekAudio(7L, 1_200L)
        viewModel.cycleAudioSpeed()
        viewModel.stopAudio()

        verify(exactly = 1) { audioPlayerController.playOrToggle(7L, audioFile) }
        verify(exactly = 1) { audioPlayerController.seekTo(7L, 1_200L) }
        verify(exactly = 1) { audioPlayerController.cycleSpeed() }
        verify(exactly = 1) { audioPlayerController.stop() }
    }

    @Test
    fun buildDescendingDateHeader_placesHeaderAboveFirstMessageOfEachDay() {
        val dec25 = LocalDate.of(2024, 12, 25)
        val dec24 = LocalDate.of(2024, 12, 24)
        val msgDec25Newest = sampleTimelineItem(id = 3L, seq = 2, day = dec25)
        val msgDec25First = sampleTimelineItem(id = 2L, seq = 1, day = dec25)
        val msgDec24Oldest = sampleTimelineItem(id = 1L, seq = 0, day = dec24)

        assertNull(
            ChatDetailViewModel.buildDescendingDateHeader(
                before = null,
                after = msgDec25Newest,
                zoneId = ZoneOffset.UTC,
                today = dec25,
            ),
        )

        assertNull(
            ChatDetailViewModel.buildDescendingDateHeader(
                before = msgDec25Newest,
                after = msgDec25First,
                zoneId = ZoneOffset.UTC,
                today = dec25,
            ),
        )

        val dec25Header = ChatDetailViewModel.buildDescendingDateHeader(
            before = msgDec25First,
            after = msgDec24Oldest,
            zoneId = ZoneOffset.UTC,
            today = dec25,
        )
        assertNotNull(dec25Header)
        assertEquals("Hari ini", dec25Header?.label)

        val dec24Header = ChatDetailViewModel.buildDescendingDateHeader(
            before = msgDec24Oldest,
            after = null,
            zoneId = ZoneOffset.UTC,
            today = dec25,
        )
        assertNotNull(dec24Header)
        assertEquals("Kemarin", dec24Header?.label)

        assertEquals(
            "17 Agustus",
            ChatDetailViewModel.formatDateHeader(
                date = LocalDate.of(2024, 8, 17),
                today = dec25,
            ),
        )
        assertEquals(
            "17 Agu 2023",
            ChatDetailViewModel.formatDateHeader(
                date = LocalDate.of(2023, 8, 17),
                today = dec25,
            ),
        )
    }

    @Test
    fun senderAccentColor_isDeterministicAcrossCalls() {
        val lightFirst = ChatDetailViewModel.senderAccentColor("Alice", isDarkTheme = false)
        val lightSecond = ChatDetailViewModel.senderAccentColor("Alice", isDarkTheme = false)
        val darkFirst = ChatDetailViewModel.senderAccentColor("Alice", isDarkTheme = true)
        val darkSecond = ChatDetailViewModel.senderAccentColor("Alice", isDarkTheme = true)

        assertEquals(lightFirst, lightSecond)
        assertEquals(darkFirst, darkSecond)
    }

    @Test
    fun ownerIdentity_exposesGlobalPreferencesAndMatchesOutgoingMessagesAutomatically() = runTest {
        preferencesFlow.value = UserPreferences(
            ownerPhoneNumber = "081234567890",
            ownerDisplayName = "Arya",
        )
        val viewModel = createViewModel()

        viewModel.ownerIdentity.test {
            var identity = awaitItem()
            if (identity.first.isEmpty()) identity = awaitItem()
            assertEquals("081234567890", identity.first)
            assertEquals("Arya", identity.second)
            assertTrue(
                SenderIdentityMatcher.isOutgoing(
                    sender = "+62 812-3456-7890",
                    roomOverride = null,
                    ownerPhoneNumber = identity.first,
                    ownerDisplayName = identity.second,
                ),
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    private fun sampleTimelineItem(id: Long, seq: Int, day: LocalDate): ChatTimelineItem.MessageItem =
        ChatTimelineItem.MessageItem(
            message = ChatMessage(
                id = id,
                roomId = 5L,
                sequenceIndex = seq,
                timestampRaw = "25/12/2024, 10:00",
                timestampEpoch = day.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
                sender = "Alice",
                content = "Hello",
                mediaRelativePath = null,
                mediaType = MediaType.NONE,
            ),
            dayKey = day.toEpochDay(),
            formattedTime = "10:00",
        )
}
