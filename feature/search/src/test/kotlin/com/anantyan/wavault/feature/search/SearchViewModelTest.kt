package com.anantyan.wavault.feature.search

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.anantyan.wavault.core.database.dao.ChatMessageDao
import com.anantyan.wavault.core.database.dao.ChatMessageSearchRow
import com.anantyan.wavault.core.database.dao.ChatRoomDao
import com.anantyan.wavault.core.database.entity.ChatRoomEntity
import com.anantyan.wavault.core.model.MediaType
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var chatMessageDao: ChatMessageDao
    private lateinit var chatRoomDao: ChatRoomDao

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        chatMessageDao = mockk(relaxed = true) {
            coEvery { getDistinctSenders(5L) } returns listOf("Alice", "Bob")
            coEvery { getDistinctSendersAll() } returns listOf("Alice", "Bob", "Charlie")
            every {
                searchFtsFiltered(any(), any(), any(), any(), any(), any(), any())
            } returns flowOf(emptyList())
            every {
                filterMessages(any(), any(), any(), any(), any(), any())
            } returns flowOf(emptyList())
        }
        chatRoomDao = mockk(relaxed = true) {
            every { observeById(5L) } returns MutableStateFlow(
                ChatRoomEntity(id = 5L, title = "Project Alpha"),
            )
        }
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun debouncedSearch_callsSearchFtsFilteredWithSanitizedQueryAndRoomScope() = runTest(testDispatcher) {
        val sampleRow = ChatMessageSearchRow(
            id = 77L,
            roomId = 5L,
            sequenceIndex = 10,
            timestampRaw = "25/12/2024, 14:30",
            timestampEpoch = 1_735_137_000_000L,
            sender = "Alice",
            content = "Meeting invoice attached",
            mediaRelativePath = null,
            mediaType = MediaType.NONE,
            roomTitle = "Project Alpha",
        )
        every {
            chatMessageDao.searchFtsFiltered("invoice*", 5L, null, null, null, null, 150)
        } returns flowOf(listOf(sampleRow))

        val viewModel = SearchViewModel(
            savedStateHandle = SavedStateHandle(mapOf("roomId" to 5L)),
            chatMessageDao = chatMessageDao,
            chatRoomDao = chatRoomDao,
        )

        viewModel.results.test {
            assertEquals(emptyList<SearchResultUiModel>(), awaitItem())

            viewModel.onQueryChange("invoice\"")
            advanceTimeBy(100L)
            verify(exactly = 0) {
                chatMessageDao.searchFtsFiltered(any(), any(), any(), any(), any(), any(), any())
            }

            advanceTimeBy(150L)
            val found = awaitItem()
            assertEquals(1, found.size)
            assertEquals(77L, found[0].id)
            assertEquals("Project Alpha", found[0].roomTitle)
            verify(exactly = 1) {
                chatMessageDao.searchFtsFiltered("invoice*", 5L, null, null, null, null, 150)
            }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun emptyQueryWithActiveFilter_callsFilterMessagesInsteadOfFts() = runTest(testDispatcher) {
        val mediaRow = ChatMessageSearchRow(
            id = 88L,
            roomId = 2L,
            sequenceIndex = 1,
            timestampRaw = "25/12/2024, 15:00",
            timestampEpoch = 1_735_138_800_000L,
            sender = "Charlie",
            content = "IMG-01.jpg (file attached)",
            mediaRelativePath = "IMG-01.jpg",
            mediaType = MediaType.IMAGE,
            roomTitle = "Family",
        )
        every {
            chatMessageDao.filterMessages(null, "Charlie", MediaType.IMAGE, null, null, 150)
        } returns flowOf(listOf(mediaRow))

        val viewModel = SearchViewModel(
            savedStateHandle = SavedStateHandle(),
            chatMessageDao = chatMessageDao,
            chatRoomDao = chatRoomDao,
        )

        viewModel.results.test {
            assertEquals(emptyList<SearchResultUiModel>(), awaitItem())

            viewModel.selectSender("Charlie")
            viewModel.selectMediaType(MediaType.IMAGE)
            advanceTimeBy(250L)
            advanceUntilIdle()

            val items = awaitItem()
            assertEquals(1, items.size)
            assertEquals(MediaType.IMAGE, items[0].mediaType)
            verify(exactly = 1) {
                chatMessageDao.filterMessages(null, "Charlie", MediaType.IMAGE, null, null, 150)
            }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun toggleScopeToRoom_switchesBetweenGlobalAndRoomSearch() = runTest(testDispatcher) {
        val viewModel = SearchViewModel(
            savedStateHandle = SavedStateHandle(mapOf("roomId" to 5L)),
            chatMessageDao = chatMessageDao,
            chatRoomDao = chatRoomDao,
        )

        assertTrue(viewModel.filterState.value.scopeToRoom)
        viewModel.toggleScopeToRoom()
        assertEquals(false, viewModel.filterState.value.scopeToRoom)
    }
}
