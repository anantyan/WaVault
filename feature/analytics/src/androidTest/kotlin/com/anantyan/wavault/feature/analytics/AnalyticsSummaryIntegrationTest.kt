package com.anantyan.wavault.feature.analytics

import android.util.Log
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.anantyan.wavault.core.database.WaVaultDatabase
import com.anantyan.wavault.core.database.entity.ChatMessageEntity
import com.anantyan.wavault.core.database.entity.ChatRoomEntity
import com.anantyan.wavault.core.model.MediaType
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AnalyticsSummaryIntegrationTest {

    private lateinit var db: WaVaultDatabase
    private lateinit var summarizerEngine: HybridMlKitChatSummarizerEngine
    private lateinit var extractorEngine: MlKitEntityExtractorEngine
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
                messageCount = 18,
                lastMessagePreview = "Rapat gladi bersih hari Jumat pukul 19:00",
                lastMessageEpoch = 1_772_900_000_000L,
            ),
        )
        devRoomId = roomDao.insert(
            ChatRoomEntity(
                title = "Budi Santoso",
                messageCount = 14,
                lastMessagePreview = "Performa indexing SQLite sudah meningkat drastis",
                lastMessageEpoch = 1_773_100_000_000L,
            ),
        )

        val weddingMsgs = listOf(
            "Rina" to "Halo tim, kita mulai koordinasi persiapan pernikahan klien bulan Maret",
            "Siti" to "Vendor dekorasi pelaminan sudah kirim tiga opsi sketsa bunga putih",
            "Andi" to "Harga sewa gedung resepsi sudah disetujui dan uang muka lunas",
            "Rina" to "Catering untuk 500 tamu perlu konfirmasi menu nusantara minggu ini",
            "Siti" to "Tim dekorasi pelaminan minta ukuran panggung resepsi lebih detail",
            "Andi" to "Sound system dan pencahayaan gedung resepsi sudah masuk kontrak",
            "Rina" to "Silakan cek referensi dekorasi pelaminan di https://example.com/dekor",
            "Siti" to "Catering juga menyediakan opsi dessert corner untuk tamu keluarga",
            "Andi" to "Hubungi koordinator gedung di +6281234567890 untuk jadwal loading",
            "Rina" to "Fitting busana pengantin dijadwalkan hari Selasa pukul 14:00",
            "Siti" to "Dekorasi pelaminan bagian lorong tamu kita tambahkan lampu gantung hangat",
            "Andi" to "Kue pengantin dan souvenir sudah dikonfirmasi selesai sebelum Jumat",
            "Rina" to "Undangan digital mulai dikirim ke keluarga inti besok pagi",
            "Siti" to "Catering konfirmasi ulang jumlah meja prasmanan di area utama",
            "Andi" to "Tim dokumentasi foto dan video siap hadir sejak akad pagi",
            "Rina" to "Cek ulang rundown acara resepsi agar transisi musik berjalan mulus",
            "Siti" to "Pembayaran tahap kedua dekorasi pelaminan dijadwalkan besok",
            "Andi" to "Rapat gladi bersih hari Jumat pukul 19:00 di lokasi gedung",
        ).mapIndexed { index, (sender, text) ->
            ChatMessageEntity(
                roomId = weddingRoomId,
                sequenceIndex = index,
                timestampRaw = "01/03/2026, 10:${index.toString().padStart(2, '0')}",
                timestampEpoch = 1_772_300_000_000L + (index * 3600_000L),
                sender = sender,
                content = text,
                mediaRelativePath = null,
                mediaType = MediaType.NONE,
            )
        }

        val devMsgs = listOf(
            "Arya" to "Kita mulai migrasi parser arsip WhatsApp ke library Rust lewat UniFFI",
            "Budi" to "Target ABI Android harus lengkap arm64-v8a, armeabi-v7a, dan x86_64",
            "Arya" to "Parser Rust sudah selesai dan berhasil memproses puluhan ribu baris chat",
            "Budi" to "Pastikan kompilasi Rust memakai page alignment 16KB agar aman di Android baru",
            "Arya" to "Pengujian delta replace database Room berhasil menjaga pesan lama tetap utuh",
            "Budi" to "Mantap, sekarang tambahkan ringkasan otomatis di layar Analitik Arsip",
            "Arya" to "Saya pakai ML Kit GenAI Prompt API dengan fallback ekstraktif lokal di perangkat",
            "Budi" to "Kalau perangkat mendukung Gemini Nano, ringkasan paragraf bakal makin natural",
            "Arya" to "Cek dokumentasi API terbaru di https://developer.android.com/ai",
            "Budi" to "Unit test migrasi Rust dan parser Kotlin semuanya sudah lolos hijau",
            "Arya" to "Optimasi query database Room untuk statistik harian berjalan sangat cepat",
            "Budi" to "Jadwal rilis versi internal kita lakukan besok sore setelah pengujian fisik",
            "Arya" to "Semua pengujian regresi navigasi Compose sudah diverifikasi lancar",
            "Budi" to "Performa indexing SQLite sudah meningkat drastis di perangkat nyata",
        ).mapIndexed { index, (sender, text) ->
            ChatMessageEntity(
                roomId = devRoomId,
                sequenceIndex = index,
                timestampRaw = "10/03/2026, 15:${index.toString().padStart(2, '0')}",
                timestampEpoch = 1_773_000_000_000L + (index * 3600_000L),
                sender = sender,
                content = text,
                mediaRelativePath = null,
                mediaType = MediaType.NONE,
            )
        }

        msgDao.insertBatch(weddingMsgs)
        msgDao.insertBatch(devMsgs)

        val notifier = AndroidModelDownloadNotifier(ApplicationProvider.getApplicationContext())
        summarizerEngine = HybridMlKitChatSummarizerEngine()
        extractorEngine = MlKitEntityExtractorEngine(notifier)
        viewModel = AnalyticsViewModel(
            chatRoomDao = roomDao,
            chatMessageDao = msgDao,
            entityExtractorEngine = extractorEngine,
            chatSummarizerEngine = summarizerEngine,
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
    fun realRoomAndRealHybridSummarizer_produceDistinctLongTextPerRoom() = runBlocking {
        val weddingSpan = db.chatMessageDao().getDateSpan(weddingRoomId)
        assertNotNull(weddingSpan)
        assertTrue((weddingSpan?.firstEpoch ?: 0L) < (weddingSpan?.lastEpoch ?: 0L))

        val earliest = db.chatMessageDao().getEarliestMessagesForSummary(weddingRoomId, limit = 3)
        assertEquals(3, earliest.size)
        assertTrue(earliest.first().content.contains("koordinasi persiapan pernikahan"))

        // Room 1: Wedding Organizer group chat
        viewModel.selectRoom(weddingRoomId)
        val weddingState = withTimeout(35_000L) {
            viewModel.summaryState
                .filter { it.roomScopeId == weddingRoomId && it.phase == SummaryPhase.READY }
                .first()
        }
        val weddingSummary = requireNotNull(weddingState.summary)
        Log.i(
            "AnalyticsIntegrationTest",
            "Wedding summary source=${weddingSummary.source} genAi=${weddingSummary.genAiAvailability} chars=${weddingSummary.longText.length} topics=${weddingSummary.keyTopics}",
        )
        assertTrue("Expected longText > 100 chars, got ${weddingSummary.longText.length}", weddingSummary.longText.length > 100)
        assertTrue("Expected wedding topics, got ${weddingSummary.keyTopics}", weddingSummary.keyTopics.any { it.contains("dekorasi") || it.contains("pelaminan") || it.contains("catering") })

        // Room 2: Budi Santoso dev chat
        viewModel.selectRoom(devRoomId)
        val devState = withTimeout(35_000L) {
            viewModel.summaryState
                .filter { it.roomScopeId == devRoomId && it.phase == SummaryPhase.READY }
                .first()
        }
        val devSummary = requireNotNull(devState.summary)
        Log.i(
            "AnalyticsIntegrationTest",
            "Dev summary source=${devSummary.source} genAi=${devSummary.genAiAvailability} chars=${devSummary.longText.length} topics=${devSummary.keyTopics}",
        )
        assertTrue("Expected longText > 100 chars, got ${devSummary.longText.length}", devSummary.longText.length > 100)
        assertTrue("Expected dev topics, got ${devSummary.keyTopics}", devSummary.keyTopics.any { it.contains("rust") || it.contains("room") || it.contains("database") || it.contains("perangkat") || it.contains("parser") })
        assertNotEquals(weddingSummary.longText, devSummary.longText)

        // Verify Info Penting entity extraction on Wedding room always reaches READY (ML Kit or offline fallback)
        viewModel.selectRoom(weddingRoomId)
        viewModel.extractImportantInfo(force = true)
        val extractionState = withTimeout(35_000L) {
            viewModel.extractionState
                .filter {
                    it.roomScopeId == weddingRoomId &&
                        (it.phase == ExtractionPhase.READY || it.phase == ExtractionPhase.ERROR)
                }
                .first()
        }
        Log.i(
            "AnalyticsIntegrationTest",
            "Extraction phase=${extractionState.phase} count=${extractionState.items.size} err=${extractionState.errorMessage}",
        )
        assertEquals("Expected READY instead of ERROR (${extractionState.errorMessage})", ExtractionPhase.READY, extractionState.phase)
        assertTrue(
            "Expected phone +6281234567890 in ${extractionState.items}",
            extractionState.items.any { it.category == ExtractedCategory.PHONE && it.extractedText.contains("81234567890") },
        )
        assertTrue(
            "Expected URL https://example.com/dekor in ${extractionState.items}",
            extractionState.items.any { it.category == ExtractedCategory.URL && it.extractedText.contains("example.com/dekor") },
        )
        assertTrue(
            "Expected DATE_TIME in ${extractionState.items}",
            extractionState.items.any { it.category == ExtractedCategory.DATE_TIME },
        )
    }
}
