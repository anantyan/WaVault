package com.anantyan.wavault.feature.analytics

import com.anantyan.wavault.core.database.dao.MessageScanRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalChatSummaryAnalyzerTest {

    private fun message(
        id: Long,
        sender: String?,
        content: String,
        epoch: Long = 1_767_225_600_000L + (id * 60_000L),
    ) = ExtractionInputMessage(
        roomId = 1L,
        roomTitle = "Test Room",
        messageId = id,
        sender = sender,
        timestampEpoch = epoch,
        content = content,
    )

    @Test
    fun `cleanMessageContent filters WhatsApp placeholders and strips edited tags`() {
        assertEquals("", LocalChatSummaryAnalyzer.cleanMessageContent("<Media tidak disertakan>"))
        assertEquals("", LocalChatSummaryAnalyzer.cleanMessageContent("<Media omitted>"))
        assertEquals("", LocalChatSummaryAnalyzer.cleanMessageContent("Pesan dan panggilan terenkripsi secara end-to-end"))
        assertEquals("", LocalChatSummaryAnalyzer.cleanMessageContent("Pesan ini dihapus"))
        assertEquals("", LocalChatSummaryAnalyzer.cleanMessageContent("null"))
        assertEquals(
            "Jadwal meeting dipindah ke Jumat",
            LocalChatSummaryAnalyzer.cleanMessageContent("Jadwal meeting dipindah ke Jumat <Pesan ini diedit>"),
        )
        assertEquals(
            "Updated agenda sent",
            LocalChatSummaryAnalyzer.cleanMessageContent("Updated agenda sent <This message was edited>"),
        )
    }

    @Test
    fun `extractKeyTopics ranks recurring themes and excludes Indonesian English slang stopwords`() {
        val cleaned = listOf(
            "Rina" to "Konfirmasi dekorasi pelaminan untuk acara pernikahan bulan depan",
            "Budi" to "Vendor dekorasi pelaminan sudah kirim penawaran harga terbaru",
            "Siti" to "Catering juga siap, tinggal cek dekorasi pelaminan dan jadwal fitting kebaya",
            "Rina" to "Oke siap banget ya guys wkwk terima kasih buat infonya",
            "Budi" to "Untuk undangan digital dan catering sudah beres, that is very good",
        )
        val topics = LocalChatSummaryAnalyzer.extractKeyTopics(cleaned, maxTopics = 5)
        assertTrue("Expected non-empty topics", topics.isNotEmpty())
        assertTrue("Expected dekorasi pelaminan bigram or word in $topics", topics.any { it.contains("dekorasi") || it.contains("pelaminan") })
        assertTrue("Expected catering in $topics", topics.any { it.contains("catering") })
        val forbidden = setOf("banget", "wkwk", "guys", "terima", "kasih", "untuk", "that", "very", "good")
        topics.forEach { topic ->
            topic.split(' ').forEach { word ->
                assertFalse("Stopword '$word' leaked into topics: $topics", word in forbidden)
            }
        }
    }

    @Test
    fun `summarizeLocally builds natural long text for group one-on-one media-only and empty chats`() {
        val groupMessages = listOf(
            message(1, "Rina", "Kita finalisasi venue pernikahan di Balai Kartini untuk bulan Maret ya"),
            message(2, "Budi", "Siap, vendor dekorasi pelaminan sudah konfirmasi desain bunga putih"),
            message(3, "Siti", "Catering 500 porsi sudah saya pesan, silakan cek https://example.com/menu"),
            message(4, "Rina", "Besok jam 10 pagi kita rapat koordinasi dengan tim dokumentasi"),
        )
        val groupResult = LocalChatSummaryAnalyzer.summarizeLocally(
            ChatSummaryInput(
                roomId = 1L,
                scopeTitle = "Tim Wedding Organizer",
                totalMessages = 4,
                textMessages = 4,
                mediaMessages = 0,
                firstTimestampEpoch = 1_767_225_600_000L,
                lastTimestampEpoch = 1_772_323_200_000L,
                peakHourShort = "10:00",
                topSenders = listOf(
                    SenderStat("Rina", 2, 1f),
                    SenderStat("Budi", 1, 0.5f),
                    SenderStat("Siti", 1, 0.5f),
                ),
                sampledMessages = groupMessages,
            ),
            genAiAvailability = GenAiAvailability.UNAVAILABLE,
        )
        assertTrue(groupResult.longText.contains("Obrolan grup Tim Wedding Organizer"))
        assertTrue(groupResult.longText.contains("3 partisipan aktif"))
        assertTrue(groupResult.longText.contains("10:00"))
        assertTrue(groupResult.longText.contains("Info Penting"))
        assertTrue(groupResult.longText.length >= 180)
        assertEquals(SummaryEngineSource.LOCAL_ON_DEVICE, groupResult.source)

        val directResult = LocalChatSummaryAnalyzer.summarizeLocally(
            ChatSummaryInput(
                roomId = 2L,
                scopeTitle = "Budi Santoso",
                totalMessages = 2,
                textMessages = 2,
                mediaMessages = 0,
                firstTimestampEpoch = 1_767_225_600_000L,
                lastTimestampEpoch = 1_767_225_720_000L,
                peakHourShort = "14:00",
                topSenders = listOf(SenderStat("Arya", 1, 1f), SenderStat("Budi", 1, 1f)),
                sampledMessages = listOf(
                    message(1, "Arya", "Migrasi database Room versi terbaru sudah lolos pengujian lokal"),
                    message(2, "Budi", "Mantap, lanjut cek performa query indeks dan rilis APK minggu ini"),
                ),
            ),
            genAiAvailability = GenAiAvailability.DOWNLOADABLE,
        )
        assertTrue(directResult.longText.contains("Arya dan Budi"))
        assertEquals(GenAiAvailability.DOWNLOADABLE, directResult.genAiAvailability)

        val mediaOnlyResult = LocalChatSummaryAnalyzer.summarizeLocally(
            ChatSummaryInput(
                roomId = 3L,
                scopeTitle = "Galeri Foto",
                totalMessages = 10,
                textMessages = 0,
                mediaMessages = 10,
                firstTimestampEpoch = 1_767_225_600_000L,
                lastTimestampEpoch = 1_767_312_000_000L,
                peakHourShort = "20:00",
                topSenders = listOf(SenderStat("Arya", 10, 1f)),
                sampledMessages = listOf(message(1, "Arya", "<Media tidak disertakan>")),
            ),
            genAiAvailability = GenAiAvailability.UNAVAILABLE,
        )
        assertTrue(mediaOnlyResult.longText.contains("berbagi media"))
        assertTrue(mediaOnlyResult.keyTopics.isEmpty())

        val emptyResult = LocalChatSummaryAnalyzer.summarizeLocally(
            ChatSummaryInput(
                roomId = 4L,
                scopeTitle = "Arsip Kosong",
                totalMessages = 0,
                textMessages = 0,
                mediaMessages = 0,
                firstTimestampEpoch = 0L,
                lastTimestampEpoch = 0L,
                peakHourShort = null,
                topSenders = emptyList(),
                sampledMessages = emptyList(),
            ),
            genAiAvailability = GenAiAvailability.UNAVAILABLE,
        )
        assertTrue(emptyResult.longText.contains("Belum ada pesan"))
        assertEquals(0, emptyResult.analyzedMessageCount)
    }

    @Test
    fun `buildGeminiNanoPrompt enforces maxChars and retains earliest plus recent turns`() {
        val messages = (1..400).map { idx ->
            val marker = when (idx) {
                1 -> "AWAL_UNIK_START"
                400 -> "AKHIR_UNIK_LATEST"
                else -> "diskusi fitur migrasi rust uniffi ke nomor $idx dengan penjelasan detail"
            }
            message(idx.toLong(), if (idx % 2 == 0) "Arya" else "Budi", marker)
        }
        val input = ChatSummaryInput(
            roomId = 1L,
            scopeTitle = "Diskusi Teknis Panjang",
            totalMessages = 400,
            textMessages = 400,
            mediaMessages = 0,
            firstTimestampEpoch = 1_767_225_600_000L,
            lastTimestampEpoch = 1_772_323_200_000L,
            peakHourShort = "21:00",
            topSenders = listOf(SenderStat("Arya", 200, 1f), SenderStat("Budi", 200, 1f)),
            sampledMessages = messages,
        )
        val local = LocalChatSummaryAnalyzer.summarizeLocally(input, GenAiAvailability.AVAILABLE)
        val defaultPrompt = LocalChatSummaryAnalyzer.buildGeminiNanoPrompt(input, local)
        assertTrue(
            "Default prompt length ${defaultPrompt.length} exceeded ${LocalChatSummaryAnalyzer.DEFAULT_MAX_PROMPT_CHARS}",
            defaultPrompt.length <= LocalChatSummaryAnalyzer.DEFAULT_MAX_PROMPT_CHARS,
        )
        val prompt = LocalChatSummaryAnalyzer.buildGeminiNanoPrompt(input, local, maxChars = 3_200)

        assertTrue("Prompt length ${prompt.length} exceeded 3200", prompt.length <= 3_200)
        assertTrue("Prompt must contain earliest turn marker", prompt.contains("AWAL_UNIK_START"))
        assertTrue("Prompt must contain latest turn marker", prompt.contains("AKHIR_UNIK_LATEST"))
        assertTrue("Prompt must contain omission separator", prompt.contains("[...]"))
    }

    @Test
    fun `cleanMessageContent and extractKeyTopics scrub WhatsApp attachments and colloquial slang`() {
        assertEquals("", LocalChatSummaryAnalyzer.cleanMessageContent("STK-20260301-WA0001.webp (file terlampir)"))
        assertEquals("", LocalChatSummaryAnalyzer.cleanMessageContent("IMG-20260301-WA0002.jpg (file attached)"))
        assertEquals(
            "Foto desain sudah saya kirim",
            LocalChatSummaryAnalyzer.cleanMessageContent("IMG-20260301-WA0003.jpeg (file terlampir) Foto desain sudah saya kirim"),
        )

        val cleaned = listOf(
            "Umi" to LocalChatSummaryAnalyzer.cleanMessageContent("STK-20260301-WA0001.webp (file terlampir) nnti udh blm bgt ya"),
            "Umi" to LocalChatSummaryAnalyzer.cleanMessageContent("STK-20260301-WA0004.webp (file terlampir) nnti udh blm bgt logo wedding"),
            "Arya" to LocalChatSummaryAnalyzer.cleanMessageContent("Revisi logo wedding kita finalisasi besok pagi"),
            "Umi" to LocalChatSummaryAnalyzer.cleanMessageContent("Logo wedding warna emas terlihat elegan"),
        ).filter { it.second.isNotEmpty() }

        val topics = LocalChatSummaryAnalyzer.extractKeyTopics(cleaned, maxTopics = 5)
        assertTrue("Expected logo or wedding in $topics", topics.any { it.contains("logo") || it.contains("wedding") })
        val noise = setOf("webp", "terlampir", "attached", "nnti", "udh", "blm", "bgt", "stk")
        topics.forEach { topic ->
            topic.split(' ').forEach { word ->
                assertFalse("Attachment/slang noise '$word' leaked into topics: $topics", word in noise)
            }
        }
    }

    @Test
    fun `FullHistorySummaryAccumulator scans all batches captures mid-history topic and bounds prompt`() {
        val totalRows = 5_000
        val accumulator = FullHistorySummaryAccumulator(totalExpectedMessages = totalRows)

        val casualFiller = listOf(
            "Oke siap ya",
            "Sudah makan belum",
            "Lagi di jalan nih",
            "Sip baik banget",
            "Iya nanti dulu ya",
        )
        val rows = (0 until totalRows).map { seq ->
            val text = when (seq) {
                in 2_000..2_099 -> "Revisi sertifikat tanah dan dokumen legalitas nomor $seq"
                0 -> "Pembukaan koordinasi proyek awal di kantor utama bersama tim inti"
                totalRows - 1 -> "Penutupan progres akhir proyek selesai tepat waktu hari ini"
                else -> casualFiller[seq % casualFiller.size]
            }
            MessageScanRow(
                id = (seq + 1).toLong(),
                roomId = 7L,
                sequenceIndex = seq,
                timestampEpoch = 1_767_225_600_000L + (seq * 60_000L),
                sender = if (seq % 2 == 0) "Arya" else "Budi",
                content = text,
            )
        }

        // Feed in 3 keyset-style batches (2000 + 2000 + 1000)
        accumulator.ingest(rows.subList(0, 2_000))
        accumulator.ingest(rows.subList(2_000, 4_000))
        accumulator.ingest(rows.subList(4_000, 5_000))

        val digest = accumulator.buildDigest()
        assertEquals(totalRows, digest.scannedMessageCount)
        assertTrue(
            "Expected mid-history topic 'sertifikat' in ${digest.keyTopics}",
            digest.keyTopics.any { it.contains("sertifikat") },
        )
        assertEquals(3, digest.highlights.size)

        val input = ChatSummaryInput(
            roomId = 7L,
            scopeTitle = "Proyek Besar",
            totalMessages = totalRows,
            textMessages = totalRows,
            mediaMessages = 0,
            firstTimestampEpoch = 1_767_225_600_000L,
            lastTimestampEpoch = 1_767_225_600_000L + (totalRows * 60_000L),
            peakHourShort = "10:00",
            topSenders = listOf(SenderStat("Arya", 2500, 1f), SenderStat("Budi", 2500, 1f)),
            sampledMessages = emptyList(),
            fullHistoryDigest = digest,
        )
        val local = LocalChatSummaryAnalyzer.summarizeLocally(input, GenAiAvailability.AVAILABLE)
        assertEquals(totalRows, local.analyzedMessageCount)
        assertTrue(local.longText.contains("sertifikat"))

        val prompt = LocalChatSummaryAnalyzer.buildGeminiNanoPrompt(input, local)
        assertTrue(
            "Default prompt length ${prompt.length} exceeded ${LocalChatSummaryAnalyzer.DEFAULT_MAX_PROMPT_CHARS}",
            prompt.length <= LocalChatSummaryAnalyzer.DEFAULT_MAX_PROMPT_CHARS,
        )
    }
}
