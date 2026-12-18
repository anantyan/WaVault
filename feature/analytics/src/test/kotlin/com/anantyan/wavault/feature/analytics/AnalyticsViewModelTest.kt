package com.anantyan.wavault.feature.analytics

import app.cash.turbine.test
import com.anantyan.wavault.core.database.dao.ChatMessageDao
import com.anantyan.wavault.core.database.dao.ChatRoomDao
import com.anantyan.wavault.core.database.dao.MediaTypeCount
import com.anantyan.wavault.core.database.dao.SenderMessageCount
import com.anantyan.wavault.core.database.dao.TimeBucketCount
import com.anantyan.wavault.core.database.entity.ChatMessageEntity
import com.anantyan.wavault.core.database.entity.ChatRoomEntity
import com.anantyan.wavault.core.model.MediaType
import io.mockk.coEvery
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestWatcher
import org.junit.runner.Description

@OptIn(ExperimentalCoroutinesApi::class)
class AnalyticsViewModelTest {

    @get:Rule
    val mainDispatcherRule = AnalyticsMainDispatcherRule()

    private val roomsFlow = MutableStateFlow(
        listOf(
            ChatRoomEntity(id = 1L, title = "Family Group", messageCount = 12),
            ChatRoomEntity(id = 2L, title = "Work Sync", messageCount = 8),
        ),
    )

    private fun createMockRoomDao(): ChatRoomDao = mockk {
        every { observeAll() } returns roomsFlow
    }

    private fun createMockMessageDao(): ChatMessageDao = mockk {
        coEvery { getTotalMessageCount(any()) } answers { if (firstArg<Long?>() == 1L) 12 else 20 }
        coEvery { getTopSenders(any(), any()) } returns listOf(
            SenderMessageCount("Alice", 12),
            SenderMessageCount("Bob", 8),
        )
        coEvery { getMediaTypeBreakdown(any()) } answers {
            if (firstArg<Long?>() == 1L) {
                listOf(
                    MediaTypeCount(MediaType.NONE, 10),
                    MediaTypeCount(MediaType.IMAGE, 2),
                )
            } else {
                listOf(
                    MediaTypeCount(MediaType.NONE, 16),
                    MediaTypeCount(MediaType.IMAGE, 3),
                    MediaTypeCount(MediaType.AUDIO, 1),
                )
            }
        }
        coEvery { getHourlyActivity(any()) } returns listOf(
            TimeBucketCount("09", 4),
            TimeBucketCount("20", 11),
        )
        coEvery { getDayOfWeekActivity(any()) } returns listOf(
            TimeBucketCount("0", 5),
            TimeBucketCount("1", 9),
        )
        coEvery { getMonthlyTrend(any(), any()) } returns listOf(
            TimeBucketCount("2026-03", 14),
            TimeBucketCount("2026-02", 6),
        )
        coEvery { getRecentMessagesForExtraction(any(), any()) } returns listOf(
            ChatMessageEntity(
                id = 101L,
                roomId = 1L,
                sequenceIndex = 0,
                timestampRaw = "10/03/2026, 09:00",
                timestampEpoch = 1_773_133_200_000L,
                sender = "Alice",
                content = "Call +628123456789 tomorrow or check https://wavault.local",
                mediaRelativePath = null,
                mediaType = MediaType.NONE,
            ),
        )
    }

    @Test
    fun `stats normalize 24 hours 7 days chronological months and switch rooms`() = runTest {
        val extractor = mockk<EntityExtractorEngine> {
            every { close() } just runs
        }
        val viewModel = AnalyticsViewModel(
            chatRoomDao = createMockRoomDao(),
            chatMessageDao = createMockMessageDao(),
            entityExtractorEngine = extractor,
        )

        viewModel.stats.test {
            var current = awaitItem()
            if (current.isLoading) current = awaitItem()
            assertEquals(20, current.totalMessages)
            assertEquals(16, current.textMessageCount)
            assertEquals(4, current.mediaMessageCount)
            assertEquals(24, current.hourlyActivity.size)
            assertEquals("20:00 (11)", current.peakHourLabel)
            assertEquals(7, current.dayOfWeekActivity.size)
            assertEquals("Sen", current.dayOfWeekActivity.first().label)
            assertEquals("Min", current.dayOfWeekActivity.last().label)
            assertEquals(listOf("26-02", "26-03"), current.monthlyTrend.map { it.label })

            viewModel.selectRoom(1L)
            val roomOne = awaitItem()
            assertEquals(12, roomOne.totalMessages)
            assertEquals(10, roomOne.textMessageCount)
            assertEquals(2, roomOne.mediaMessageCount)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `extractImportantInfo maps entities filters category and resets on error`() = runTest {
        val sampleItems = listOf(
            ExtractedEntityRecord(
                id = "101:PHONE:+628123456789",
                roomId = 1L,
                roomTitle = "Family Group",
                messageId = 101L,
                sender = "Alice",
                timestampEpoch = 1_773_133_200_000L,
                category = ExtractedCategory.PHONE,
                extractedText = "+628123456789",
                snippet = "Call +628123456789 tomorrow",
            ),
            ExtractedEntityRecord(
                id = "101:URL:https://wavault.local",
                roomId = 1L,
                roomTitle = "Family Group",
                messageId = 101L,
                sender = "Alice",
                timestampEpoch = 1_773_133_200_000L,
                category = ExtractedCategory.URL,
                extractedText = "https://wavault.local",
                snippet = "Call +628123456789 tomorrow",
            ),
        )
        val extractor = mockk<EntityExtractorEngine> {
            coEvery { extract(any()) } returns sampleItems andThenThrows IllegalStateException("Model offline")
            every { close() } just runs
        }
        val viewModel = AnalyticsViewModel(
            chatRoomDao = createMockRoomDao(),
            chatMessageDao = createMockMessageDao(),
            entityExtractorEngine = extractor,
        )

        viewModel.extractionState.test {
            assertEquals(ExtractionPhase.IDLE, awaitItem().phase)
            viewModel.extractImportantInfo()
            var ready = awaitItem()
            if (ready.phase == ExtractionPhase.LOADING) {
                ready = awaitItem()
            }
            assertEquals(ExtractionPhase.READY, ready.phase)
            assertEquals(2, ready.items.size)
            cancelAndIgnoreRemainingEvents()
        }

        viewModel.filteredInfoItems.test {
            var all = awaitItem()
            if (all.isEmpty()) all = awaitItem()
            assertEquals(2, all.size)

            viewModel.selectCategory(ExtractedCategory.URL)
            val urlsOnly = awaitItem()
            assertEquals(1, urlsOnly.size)
            assertEquals(ExtractedCategory.URL, urlsOnly.first().category)
            cancelAndIgnoreRemainingEvents()
        }

        viewModel.extractionState.test {
            assertEquals(ExtractionPhase.READY, awaitItem().phase)
            viewModel.extractImportantInfo(force = true)
            var errored = awaitItem()
            if (errored.phase == ExtractionPhase.LOADING) {
                errored = awaitItem()
            }
            assertEquals(ExtractionPhase.ERROR, errored.phase)
            assertTrue(errored.errorMessage?.contains("Model offline") == true)
            cancelAndIgnoreRemainingEvents()
        }

        // Ensure ViewModel clears ML Kit client cleanly
        val onCleared = AnalyticsViewModel::class.java.getDeclaredMethod("onCleared")
        onCleared.isAccessible = true
        onCleared.invoke(viewModel)
        verify(exactly = 1) { extractor.close() }
    }

    @Test
    fun formatSharePercentAndIndonesianCount_neverTruncateSmallNonZeroCountsToZero() {
        assertEquals("25.773", formatIndonesianCount(25773))
        assertEquals("0,2%", formatSharePercent(55, 25773))
        assertEquals("99,8%", formatSharePercent(25718, 25773))
        assertEquals("0,1%", formatSharePercent(1, 50000))
        assertEquals("99,9%", formatSharePercent(49999, 50000))
        assertEquals("0%", formatSharePercent(0, 100))
        assertEquals("100%", formatSharePercent(100, 100))
        assertEquals("75%", formatSharePercent(3, 4))
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class AnalyticsMainDispatcherRule(
    private val dispatcher: TestDispatcher = StandardTestDispatcher(),
) : TestWatcher() {
    override fun starting(description: Description) {
        Dispatchers.setMain(dispatcher)
    }

    override fun finished(description: Description) {
        Dispatchers.resetMain()
    }
}
