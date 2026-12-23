package com.anantyan.wavault.feature.analytics

import app.cash.turbine.test
import com.anantyan.wavault.core.database.dao.ChatDateSpan
import com.anantyan.wavault.core.database.dao.ChatMessageDao
import com.anantyan.wavault.core.database.dao.ChatRoomDao
import com.anantyan.wavault.core.database.dao.MediaTypeCount
import com.anantyan.wavault.core.database.dao.MessageScanRow
import com.anantyan.wavault.core.database.dao.SenderMessageCount
import com.anantyan.wavault.core.database.dao.TimeBucketCount
import com.anantyan.wavault.core.database.entity.ChatMessageEntity
import com.anantyan.wavault.core.database.entity.ChatRoomEntity
import com.anantyan.wavault.core.model.MediaType
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.advanceUntilIdle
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
        coEvery { getDateSpan(any()) } returns ChatDateSpan(1_770_000_000_000L, 1_773_133_200_000L)
        coEvery { getEarliestMessagesForSummary(any(), any()) } returns listOf(
            ChatMessageEntity(
                id = 100L,
                roomId = 1L,
                sequenceIndex = 0,
                timestampRaw = "01/02/2026, 09:00",
                timestampEpoch = 1_770_000_000_000L,
                sender = "Bob",
                content = "Let us plan the family reunion itinerary carefully",
                mediaRelativePath = null,
                mediaType = MediaType.NONE,
            ),
        )
        coEvery { getMessagesBatchAfterSequence(any(), any(), any()) } answers {
            val roomId = firstArg<Long>()
            val afterSeq = secondArg<Int>()
            if (afterSeq >= 0) {
                emptyList()
            } else {
                listOf(
                    MessageScanRow(
                        id = 100L,
                        roomId = roomId,
                        sequenceIndex = 0,
                        timestampEpoch = 1_770_000_000_000L,
                        sender = "Bob",
                        content = "Let us plan the family reunion itinerary carefully",
                    ),
                )
            }
        }
        coEvery { getMessagesBatchBeforeId(any(), any(), any()) } answers {
            val roomId = firstArg<Long?>() ?: 1L
            val beforeId = secondArg<Long>()
            if (beforeId <= 101L) {
                emptyList()
            } else {
                listOf(
                    MessageScanRow(
                        id = 101L,
                        roomId = roomId,
                        sequenceIndex = 0,
                        timestampEpoch = 1_773_133_200_000L,
                        sender = "Alice",
                        content = "Call +628123456789 tomorrow or check https://wavault.local",
                    ),
                )
            }
        }
    }

    private fun createMockSummarizer(): ChatSummarizerEngine = mockk {
        coEvery { summarize(any()) } answers {
            val input = firstArg<ChatSummaryInput>()
            ChatSummaryResult(
                scopeTitle = input.scopeTitle,
                longText = "Ringkasan deskriptif untuk ${input.scopeTitle} dengan total ${input.totalMessages} pesan.",
                keyTopics = listOf("reunion", "itinerary"),
                source = SummaryEngineSource.LOCAL_ON_DEVICE,
                analyzedMessageCount = input.sampledMessages.size,
                totalMessageCount = input.totalMessages,
                genAiAvailability = GenAiAvailability.UNAVAILABLE,
            )
        }
        every { downloadGenAiModel() } returns flowOf(GenAiDownloadProgress.Completed)
        every { close() } just runs
    }

    private fun createMockNotifier(): ModelDownloadNotifier = mockk(relaxed = true)

    @Test
    fun `stats normalize 24 hours 7 days chronological months and switch rooms`() = runTest {
        val extractor = mockk<EntityExtractorEngine> {
            every { close() } just runs
        }
        val summarizer = createMockSummarizer()
        val viewModel = AnalyticsViewModel(
            chatRoomDao = createMockRoomDao(),
            chatMessageDao = createMockMessageDao(),
            entityExtractorEngine = extractor,
            chatSummarizerEngine = summarizer,
            modelDownloadNotifier = createMockNotifier(),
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
        val summarizer = createMockSummarizer()
        val viewModel = AnalyticsViewModel(
            chatRoomDao = createMockRoomDao(),
            chatMessageDao = createMockMessageDao(),
            entityExtractorEngine = extractor,
            chatSummarizerEngine = summarizer,
            modelDownloadNotifier = createMockNotifier(),
        )

        viewModel.extractionState.test {
            assertEquals(ExtractionPhase.IDLE, awaitItem().phase)
            viewModel.extractImportantInfo()
            var ready = awaitItem()
            while (ready.phase == ExtractionPhase.LOADING) {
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
            while (errored.phase == ExtractionPhase.LOADING) {
                errored = awaitItem()
            }
            assertEquals(ExtractionPhase.ERROR, errored.phase)
            assertTrue(errored.errorMessage?.contains("Model offline") == true)
            cancelAndIgnoreRemainingEvents()
        }

        // Ensure ViewModel clears both ML Kit clients cleanly
        val onCleared = AnalyticsViewModel::class.java.getDeclaredMethod("onCleared")
        onCleared.isAccessible = true
        onCleared.invoke(viewModel)
        verify(exactly = 1) { extractor.close() }
        verify(exactly = 1) { summarizer.close() }
    }

    @Test
    fun `summarizeChat caches per room force refreshes downloads model and handles errors`() = runTest {
        val extractor = mockk<EntityExtractorEngine> { every { close() } just runs }
        val summarizer = createMockSummarizer()
        val notifier = createMockNotifier()
        val viewModel = AnalyticsViewModel(
            chatRoomDao = createMockRoomDao(),
            chatMessageDao = createMockMessageDao(),
            entityExtractorEngine = extractor,
            chatSummarizerEngine = summarizer,
            modelDownloadNotifier = notifier,
        )

        viewModel.summaryState.test {
            assertEquals(SummaryPhase.IDLE, awaitItem().phase)

            // Semua Arsip (null) stays disabled and does not invoke summarizer
            viewModel.summarizeChat()
            expectNoEvents()
            coVerify(exactly = 0) { summarizer.summarize(any()) }

            // Switch to room 1 (streams full history and summarizes automatically)
            viewModel.selectRoom(1L)
            var readyRoom1 = awaitItem()
            while (readyRoom1.phase == SummaryPhase.IDLE || readyRoom1.phase == SummaryPhase.LOADING) {
                readyRoom1 = awaitItem()
            }
            assertEquals(SummaryPhase.READY, readyRoom1.phase)
            assertEquals("Family Group", readyRoom1.summary?.scopeTitle)

            // Switch to room 2 (different scope triggers new summarization)
            viewModel.selectRoom(2L)
            var readyRoom2 = awaitItem()
            while (readyRoom2.phase == SummaryPhase.IDLE || readyRoom2.phase == SummaryPhase.LOADING) {
                readyRoom2 = awaitItem()
            }
            assertEquals(SummaryPhase.READY, readyRoom2.phase)
            assertEquals("Work Sync", readyRoom2.summary?.scopeTitle)
            coVerify(exactly = 2) { summarizer.summarize(any()) }

            // Switch back to room 1: served from cache without calling engine again
            viewModel.selectRoom(1L)
            var cachedRoom1 = awaitItem()
            while (cachedRoom1.phase == SummaryPhase.IDLE || cachedRoom1.phase == SummaryPhase.LOADING) {
                cachedRoom1 = awaitItem()
            }
            assertEquals(SummaryPhase.READY, cachedRoom1.phase)
            assertEquals("Family Group", cachedRoom1.summary?.scopeTitle)
            coVerify(exactly = 2) { summarizer.summarize(any()) }

            // Switch back to Semua Arsip: resets to IDLE cleanly
            viewModel.selectRoom(null)
            val allReset = awaitItem()
            assertEquals(SummaryPhase.IDLE, allReset.phase)
            assertEquals(null, allReset.summary)
            coVerify(exactly = 2) { summarizer.summarize(any()) }

            // Re-select room 1 and force refresh
            viewModel.selectRoom(1L)
            var backRoom1 = awaitItem()
            while (backRoom1.phase == SummaryPhase.IDLE || backRoom1.phase == SummaryPhase.LOADING) {
                backRoom1 = awaitItem()
            }
            assertEquals(SummaryPhase.READY, backRoom1.phase)
            coVerify(exactly = 2) { summarizer.summarize(any()) }

            viewModel.summarizeChat(force = true)
            var refreshed = awaitItem()
            while (refreshed.phase == SummaryPhase.LOADING) refreshed = awaitItem()
            assertEquals(SummaryPhase.READY, refreshed.phase)
            coVerify(exactly = 3) { summarizer.summarize(any()) }

            // Model download flow triggers force resummarize on completion
            every { summarizer.downloadGenAiModel() } returns flowOf(
                GenAiDownloadProgress.Started(100L),
                GenAiDownloadProgress.InProgress(50L),
                GenAiDownloadProgress.Completed,
            )
            viewModel.downloadGenAiAndResummarize()
            var afterDownload = awaitItem()
            while (afterDownload.phase == SummaryPhase.DOWNLOADING_MODEL || afterDownload.phase == SummaryPhase.LOADING) {
                afterDownload = awaitItem()
            }
            assertEquals(SummaryPhase.READY, afterDownload.phase)
            coVerify(exactly = 4) { summarizer.summarize(any()) }
            verify(atLeast = 1) { notifier.showGeminiNanoDownloading(any(), any()) }
            verify(exactly = 1) { notifier.showGeminiNanoCompleted() }

            // Error handling
            coEvery { summarizer.summarize(any()) } throws IllegalStateException("Engine crashed")
            viewModel.summarizeChat(force = true)
            var errored = awaitItem()
            while (errored.phase == SummaryPhase.LOADING) errored = awaitItem()
            assertEquals(SummaryPhase.ERROR, errored.phase)
            assertTrue(errored.errorMessage?.contains("Engine crashed") == true)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `cancelGenAiDownload and cancel bus stop active download and restore previous summary`() = runTest {
        val extractor = mockk<EntityExtractorEngine> { every { close() } just runs }
        val progressStream = MutableSharedFlow<GenAiDownloadProgress>(extraBufferCapacity = 4)
        val summarizer = createMockSummarizer().also {
            every { it.downloadGenAiModel() } returns progressStream
        }
        val notifier = createMockNotifier()
        val viewModel = AnalyticsViewModel(
            chatRoomDao = createMockRoomDao(),
            chatMessageDao = createMockMessageDao(),
            entityExtractorEngine = extractor,
            chatSummarizerEngine = summarizer,
            modelDownloadNotifier = notifier,
        )

        viewModel.summaryState.test {
            assertEquals(SummaryPhase.IDLE, awaitItem().phase)

            viewModel.selectRoom(1L)
            var ready = awaitItem()
            while (ready.phase == SummaryPhase.IDLE || ready.phase == SummaryPhase.LOADING) ready = awaitItem()
            assertEquals(SummaryPhase.READY, ready.phase)
            val baselineSummary = ready.summary

            // Cancel via direct ViewModel method
            viewModel.downloadGenAiAndResummarize()
            var downloading = awaitItem()
            while (downloading.phase != SummaryPhase.DOWNLOADING_MODEL) downloading = awaitItem()
            progressStream.emit(GenAiDownloadProgress.Started(1_000_000L))

            viewModel.cancelGenAiDownload()
            var cancelled = awaitItem()
            while (cancelled.phase == SummaryPhase.DOWNLOADING_MODEL) cancelled = awaitItem()
            assertEquals(SummaryPhase.READY, cancelled.phase)
            assertEquals(baselineSummary, cancelled.summary)
            verify(exactly = 1) { notifier.showGeminiNanoCancelled() }

            // Cancel via notification BroadcastReceiver bus
            viewModel.downloadGenAiAndResummarize()
            var downloadingAgain = awaitItem()
            while (downloadingAgain.phase != SummaryPhase.DOWNLOADING_MODEL) downloadingAgain = awaitItem()

            GeminiNanoDownloadCancellationBus.requestCancel()
            var cancelledViaBus = awaitItem()
            while (cancelledViaBus.phase == SummaryPhase.DOWNLOADING_MODEL) cancelledViaBus = awaitItem()
            assertEquals(SummaryPhase.READY, cancelledViaBus.phase)
            assertEquals(baselineSummary, cancelledViaBus.summary)
            verify(exactly = 2) { notifier.showGeminiNanoCancelled() }
            cancelAndIgnoreRemainingEvents()
        }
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
