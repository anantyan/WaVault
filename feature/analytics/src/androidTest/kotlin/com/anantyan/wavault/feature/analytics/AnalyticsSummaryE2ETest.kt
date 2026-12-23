package com.anantyan.wavault.feature.analytics

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.anantyan.wavault.core.database.WaVaultDatabase
import com.anantyan.wavault.core.database.entity.ChatMessageEntity
import com.anantyan.wavault.core.database.entity.ChatRoomEntity
import com.anantyan.wavault.core.model.MediaType
import com.anantyan.wavault.core.ui.theme.WaVaultTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AnalyticsSummaryE2ETest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var db: WaVaultDatabase
    private lateinit var viewModel: AnalyticsViewModel
    private var weddingRoomId: Long = 0L
    private var devRoomId: Long = 0L

    @Before
    fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            WaVaultDatabase::class.java,
        ).allowMainThreadQueries().build()

        val roomDao = db.chatRoomDao()
        val msgDao = db.chatMessageDao()

        weddingRoomId = roomDao.insert(
            ChatRoomEntity(
                title = "Tim Wedding Organizer",
                messageCount = 12,
                lastMessagePreview = "Gladi bersih hari Jumat",
                lastMessageEpoch = 1_772_900_000_000L,
            ),
        )
        devRoomId = roomDao.insert(
            ChatRoomEntity(
                title = "Budi Santoso",
                messageCount = 10,
                lastMessagePreview = "Indexing SQLite selesai",
                lastMessageEpoch = 1_773_100_000_000L,
            ),
        )

        val weddingTexts = listOf(
            "Rina" to "Koordinasi dekorasi pelaminan untuk acara pernikahan di gedung utama",
            "Siti" to "Vendor dekorasi pelaminan sudah siap pasang bunga putih segar",
            "Andi" to "Catering untuk tamu undangan sudah dikonfirmasi 500 porsi",
            "Rina" to "Konfirmasi catering dan dekorasi pelaminan sebelum Jumat",
            "Siti" to "Jadwal gladi bersih acara resepsi pukul 19:00 di lokasi",
            "Andi" to "Tim dokumentasi siap meliput sejak akad sampai resepsi",
            "Rina" to "Kue pengantin dan souvenir sudah diterima panitia inti",
            "Siti" to "Undangan digital sudah dibagikan ke seluruh keluarga",
            "Andi" to "Sound system gedung sudah dites ulang oleh teknisi",
            "Rina" to "Cek ulang rundown acara agar transisi musik berjalan rapi",
            "Siti" to "Dekorasi pelaminan lorong tamu memakai lampu gantung hangat",
            "Andi" to "Gladi bersih hari Jumat pukul 19:00 bersama seluruh vendor",
        )
        msgDao.insertBatch(
            weddingTexts.mapIndexed { idx, (sender, content) ->
                ChatMessageEntity(
                    roomId = weddingRoomId,
                    sequenceIndex = idx,
                    timestampRaw = "01/03/2026, 10:${idx.toString().padStart(2, '0')}",
                    timestampEpoch = 1_772_300_000_000L + (idx * 3600_000L),
                    sender = sender,
                    content = content,
                    mediaRelativePath = null,
                    mediaType = MediaType.NONE,
                )
            },
        )

        val devTexts = listOf(
            "Arya" to "Migrasi parser arsip WhatsApp ke Rust dengan UniFFI sudah berjalan",
            "Budi" to "Pastikan kompilasi Rust memakai page alignment 16KB di Android",
            "Arya" to "Pengujian delta replace database Room menjaga pesan lama tetap utuh",
            "Budi" to "Integrasi ML Kit GenAI Prompt API untuk ringkasan obrolan siap diuji",
            "Arya" to "Fallback ringkasan lokal memastikan semua perangkat tetap bisa merangkum",
            "Budi" to "Performa query database Room untuk analitik chat sangat responsif",
            "Arya" to "Unit test parser Rust dan ViewModel Kotlin seluruhnya lulus",
            "Budi" to "Besok sore kita jadwalkan rilis internal setelah uji perangkat fisik",
            "Arya" to "Navigasi Compose antar layar analitik dan detail chat berjalan mulus",
            "Budi" to "Indexing SQLite selesai dan siap diuji end-to-end",
        )
        msgDao.insertBatch(
            devTexts.mapIndexed { idx, (sender, content) ->
                ChatMessageEntity(
                    roomId = devRoomId,
                    sequenceIndex = idx,
                    timestampRaw = "10/03/2026, 14:${idx.toString().padStart(2, '0')}",
                    timestampEpoch = 1_773_000_000_000L + (idx * 3600_000L),
                    sender = sender,
                    content = content,
                    mediaRelativePath = null,
                    mediaType = MediaType.NONE,
                )
            },
        )

        val notifier = AndroidModelDownloadNotifier(ApplicationProvider.getApplicationContext())
        viewModel = AnalyticsViewModel(
            chatRoomDao = roomDao,
            chatMessageDao = msgDao,
            entityExtractorEngine = MlKitEntityExtractorEngine(notifier),
            chatSummarizerEngine = HybridMlKitChatSummarizerEngine(),
            modelDownloadNotifier = notifier,
        )
    }

    @After
    fun tearDown() {
        val onCleared = AnalyticsViewModel::class.java.getDeclaredMethod("onCleared")
        onCleared.isAccessible = true
        onCleared.invoke(viewModel)
        db.close()
    }

    @Test
    fun summaryCard_appearsAboveTotalCard_updatesOnRoomTap_refreshes_andSurvivesTabSwitch() {
        composeRule.setContent {
            WaVaultTheme {
                AnalyticsScreen(
                    onNavigateBack = {},
                    viewModel = viewModel,
                )
            }
        }

        // On "Semua Arsip", summary_card MUST NOT be displayed
        composeRule.waitUntil(timeoutMillis = 15_000L) {
            composeRule.onAllNodesWithTag("room_chip_$weddingRoomId").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Total Pesan Terindeks").assertIsDisplayed()
        assertTrue(
            "Expected summary_card hidden on Semua Arsip",
            composeRule.onAllNodesWithTag("summary_card").fetchSemanticsNodes().isEmpty(),
        )

        // Tap Room 1 ("Tim Wedding Organizer") -> summary_card appears above Total Pesan Terindeks
        composeRule.onNodeWithTag("room_chip_$weddingRoomId").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 35_000L) {
            viewModel.summaryState.value.phase == SummaryPhase.READY &&
                viewModel.summaryState.value.roomScopeId == weddingRoomId
        }
        val summaryTop = composeRule.onNodeWithTag("summary_card").getUnclippedBoundsInRoot().top
        val heroTotalTop = composeRule.onNodeWithText("Total Pesan Terindeks").getUnclippedBoundsInRoot().top
        assertTrue(
            "Expected summary_card ($summaryTop) above Total Pesan Terindeks ($heroTotalTop)",
            summaryTop < heroTotalTop,
        )
        val weddingText = viewModel.summaryState.value.summary?.longText.orEmpty()
        assertTrue("Expected wedding summary text, got: $weddingText", weddingText.isNotBlank())
        composeRule.onNodeWithTag("summary_long_text").assertIsDisplayed()
        composeRule.onNodeWithText("Ringkasan • Tim Wedding Organizer").assertIsDisplayed()
        composeRule.onNodeWithText("Menganalisis seluruh 12 pesan • 100% di perangkat").assertIsDisplayed()

        // Tap Room 2 ("Budi Santoso")
        composeRule.onNodeWithTag("room_chip_$devRoomId").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 35_000L) {
            viewModel.summaryState.value.phase == SummaryPhase.READY &&
                viewModel.summaryState.value.roomScopeId == devRoomId
        }
        val devText = viewModel.summaryState.value.summary?.longText.orEmpty()
        assertTrue("Expected dev summary text, got: $devText", devText.isNotBlank())
        assertNotEquals(weddingText, devText)
        composeRule.onNodeWithText("Ringkasan • Budi Santoso").assertIsDisplayed()

        // Tap refresh button
        composeRule.onNodeWithTag("summary_refresh_button").performClick()
        composeRule.waitUntil(timeoutMillis = 35_000L) {
            viewModel.summaryState.value.phase == SummaryPhase.READY &&
                viewModel.summaryState.value.roomScopeId == devRoomId
        }
        composeRule.onNodeWithTag("summary_long_text").assertIsDisplayed()

        // Switch to Info Penting tab and back to Statistik Chat
        composeRule.onNodeWithText("Info Penting").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Statistik Chat").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithTag("summary_card").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("summary_card").assertIsDisplayed()
        composeRule.onNodeWithText("Ringkasan • Budi Santoso").assertIsDisplayed()

        // Switch back to "Semua Arsip" -> summary_card hides again
        composeRule.onNodeWithTag("room_chip_all").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithTag("summary_card").fetchSemanticsNodes().isEmpty()
        }
    }

    @Test
    fun cancelDownloadButton_cancelsActiveDownloadAndRestoresSummary() {
        val progressFlow = MutableSharedFlow<GenAiDownloadProgress>(extraBufferCapacity = 4)
        val fakeSummarizer = object : ChatSummarizerEngine {
            override suspend fun summarize(input: ChatSummaryInput): ChatSummaryResult {
                return LocalChatSummaryAnalyzer.summarizeLocally(input, GenAiAvailability.DOWNLOADABLE)
            }

            override fun downloadGenAiModel(): Flow<GenAiDownloadProgress> = progressFlow

            override fun close() = Unit
        }
        val notifier = AndroidModelDownloadNotifier(ApplicationProvider.getApplicationContext())
        val cancelVm = AnalyticsViewModel(
            chatRoomDao = db.chatRoomDao(),
            chatMessageDao = db.chatMessageDao(),
            entityExtractorEngine = MlKitEntityExtractorEngine(notifier),
            chatSummarizerEngine = fakeSummarizer,
            modelDownloadNotifier = notifier,
        )

        composeRule.setContent {
            WaVaultTheme {
                AnalyticsScreen(
                    onNavigateBack = {},
                    viewModel = cancelVm,
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 15_000L) {
            composeRule.onAllNodesWithTag("room_chip_$weddingRoomId").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("room_chip_$weddingRoomId").performScrollTo().performClick()

        composeRule.waitUntil(timeoutMillis = 15_000L) {
            composeRule.onAllNodesWithTag("summary_long_text").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.runOnIdle {
            cancelVm.downloadGenAiAndResummarize()
            progressFlow.tryEmit(GenAiDownloadProgress.Started(50_000_000L))
            progressFlow.tryEmit(GenAiDownloadProgress.InProgress(10_000_000L))
        }

        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithTag("summary_cancel_download_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("summary_cancel_download_button").performClick()

        composeRule.waitUntil(timeoutMillis = 10_000L) {
            cancelVm.summaryState.value.phase == SummaryPhase.READY &&
                composeRule.onAllNodesWithTag("summary_long_text").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("summary_long_text").assertIsDisplayed()
    }
}
