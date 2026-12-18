package com.anantyan.wavault.core.parser

import com.anantyan.wavault.core.model.MediaType
import com.anantyan.wavault.core.model.ParsedChatMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.StringReader
import java.time.ZoneOffset

class StreamingWhatsAppParserTest {

    private val parser = StreamingWhatsAppParser(zoneId = ZoneOffset.UTC)

    @Test
    fun parse_androidAndIosMessagesWithMultilineSystemAndMedia() {
        val transcript = buildString {
            appendLine("\uFEFF25/12/2024, 09:00 - Messages and calls are end-to-end encrypted.")
            appendLine("25/12/2024, 09:01 - Alice: First line")
            appendLine("Second line continuation")
            appendLine("25/12/2024, 09:02 - Bob: IMG-20241225-WA0001.jpg (file attached)")
            appendLine("Sunset photo caption")
            appendLine("25/12/2024, 09:03 - Alice: PTT-20241225-WA0002.opus (file terlampir)")
            appendLine("\u200E[25/12/24, 9:04:05\u202FAM] Bob: \u200E<attached: 00000010-VIDEO.mp4>")
            appendLine("[25/12/24, 09.05.00] Alice: <terlampir: report.pdf>")
            appendLine("[25/12/24, 09.06.00] Bob: <attached: STK-001.webp>")
            appendLine("[25/12/24, 09.07.00] Alice: <attached: archive.bin>")
            appendLine("[25/12/24, 09.08.00] \u200EBob joined using this group's invite link")
        }

        val collected = mutableListOf<ParsedChatMessage>()
        val summary = parser.parse(StringReader(transcript).buffered(), batchSize = 500) { batch ->
            collected.addAll(batch)
        }

        assertEquals(9, summary.parsedMessages)
        assertEquals(9, collected.size)

        // System message (Android)
        assertNull(collected[0].sender)
        assertEquals(MediaType.NONE, collected[0].mediaType)
        assertEquals("Messages and calls are end-to-end encrypted.", collected[0].content)

        // Multiline merge
        assertEquals("Alice", collected[1].sender)
        assertEquals("First line\nSecond line continuation", collected[1].content)

        // Android image + caption
        assertEquals("Bob", collected[2].sender)
        assertEquals("IMG-20241225-WA0001.jpg", collected[2].mediaRelativePath)
        assertEquals(MediaType.IMAGE, collected[2].mediaType)

        // Android audio (Indonesian)
        assertEquals("PTT-20241225-WA0002.opus", collected[3].mediaRelativePath)
        assertEquals(MediaType.AUDIO, collected[3].mediaType)

        // iOS video with \u200E and \u202F
        assertEquals("Bob", collected[4].sender)
        assertEquals("00000010-VIDEO.mp4", collected[4].mediaRelativePath)
        assertEquals(MediaType.VIDEO, collected[4].mediaType)

        // iOS document (Indonesian)
        assertEquals("report.pdf", collected[5].mediaRelativePath)
        assertEquals(MediaType.DOCUMENT, collected[5].mediaType)

        // iOS sticker
        assertEquals("STK-001.webp", collected[6].mediaRelativePath)
        assertEquals(MediaType.STICKER, collected[6].mediaType)

        // Other file extension
        assertEquals("archive.bin", collected[7].mediaRelativePath)
        assertEquals(MediaType.OTHER, collected[7].mediaType)

        // iOS system message
        assertNull(collected[8].sender)
        assertEquals("Bob joined using this group's invite link", collected[8].content)
    }

    @Test
    fun parse_emitsExpectedBatchSizesAndSequentialIndices() {
        val lines = (1..5).joinToString("\n") { i ->
            "25/12/2024, 10:0$i - User: Message $i"
        }

        val batchSizes = mutableListOf<Int>()
        val all = mutableListOf<ParsedChatMessage>()
        val summary = parser.parse(StringReader(lines).buffered(), batchSize = 2) { batch ->
            batchSizes.add(batch.size)
            all.addAll(batch)
        }

        assertEquals(listOf(2, 2, 1), batchSizes)
        assertEquals(5, summary.parsedMessages)
        assertEquals(listOf(0, 1, 2, 3, 4), all.map { it.sequenceIndex })
        assertEquals("Message 5", summary.lastMessagePreview)
    }

    @Test
    fun parse_skipsBlankSystemMessagesWhileKeepingBlankSenderMessages() {
        val transcript = buildString {
            appendLine("03/11/25, 19.30 - \u200E")
            appendLine("03/11/25, 19.31 - Budi: ")
            appendLine("03/11/25, 19.32 - Ani: Halo")
        }

        val collected = mutableListOf<ParsedChatMessage>()
        val summary = parser.parse(StringReader(transcript).buffered()) { batch ->
            collected.addAll(batch)
        }

        assertEquals(2, summary.parsedMessages)
        assertEquals(2, collected.size)
        assertEquals(0, collected[0].sequenceIndex)
        assertEquals("Budi", collected[0].sender)
        assertEquals("", collected[0].content)
        assertEquals(1, collected[1].sequenceIndex)
        assertEquals("Ani", collected[1].sender)
        assertEquals("Halo", collected[1].content)
    }
}
