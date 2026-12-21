package com.anantyan.wavault.core.nativeengine

import com.anantyan.wavault.core.model.MediaType
import com.anantyan.wavault.core.nativeengine.ffi.NativeArchiveException
import com.anantyan.wavault.core.nativeengine.ffi.NativeDeltaProbeResult
import com.anantyan.wavault.core.nativeengine.ffi.NativeDeltaStatus
import com.anantyan.wavault.core.nativeengine.ffi.NativeExtractedArchive
import com.anantyan.wavault.core.nativeengine.ffi.NativeMediaType
import com.anantyan.wavault.core.nativeengine.ffi.NativeParseSummary
import com.anantyan.wavault.core.nativeengine.ffi.NativeParsedMessage
import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException

class NativeMappersTest {

    @Test
    fun mapMediaType_mapsAllVariantsExhaustively() {
        assertEquals(MediaType.NONE, mapMediaType(NativeMediaType.NONE))
        assertEquals(MediaType.IMAGE, mapMediaType(NativeMediaType.IMAGE))
        assertEquals(MediaType.VIDEO, mapMediaType(NativeMediaType.VIDEO))
        assertEquals(MediaType.AUDIO, mapMediaType(NativeMediaType.AUDIO))
        assertEquals(MediaType.STICKER, mapMediaType(NativeMediaType.STICKER))
        assertEquals(MediaType.DOCUMENT, mapMediaType(NativeMediaType.DOCUMENT))
        assertEquals(MediaType.OTHER, mapMediaType(NativeMediaType.OTHER))
    }

    @Test
    fun mapParsedMessageAndSummaryAndArchive_preserveFields() {
        val message = mapParsedMessage(
            NativeParsedMessage(
                sequenceIndex = 4,
                timestampRaw = "25/12/2024 09:02",
                timestampEpoch = 1735117320000L,
                sender = "Bob",
                content = "IMG-001.jpg (file attached)",
                mediaRelativePath = "IMG-001.jpg",
                mediaType = NativeMediaType.IMAGE,
            ),
        )
        assertEquals(4, message.sequenceIndex)
        assertEquals("Bob", message.sender)
        assertEquals(MediaType.IMAGE, message.mediaType)
        assertEquals("IMG-001.jpg", message.mediaRelativePath)

        val summary = mapParseSummary(
            NativeParseSummary(
                processedLines = 15,
                parsedMessages = 8,
                lastMessagePreview = "Hello",
                lastMessageEpoch = 1735117380000L,
                skippedDuplicates = 3,
            ),
        )
        assertEquals(15, summary.processedLines)
        assertEquals(8, summary.parsedMessages)
        assertEquals(3, summary.skippedDuplicates)
        assertEquals("Hello", summary.lastMessagePreview)

        val archive = mapExtractedArchive(
            NativeExtractedArchive(
                chatTxtPath = "/tmp/chat/_chat.txt",
                mediaPaths = listOf("/tmp/chat/IMG-001.jpg"),
            ),
        )
        assertEquals(File("/tmp/chat/_chat.txt"), archive.chatTxtFile)
        assertEquals(listOf(File("/tmp/chat/IMG-001.jpg")), archive.mediaFiles)
    }

    @Test
    fun mapNativeArchiveException_mapsSemanticExceptionTypes() {
        val zipSlip = mapNativeArchiveException(NativeArchiveException.ZipSlip("../evil.txt"))
        assertTrue(zipSlip is SecurityException)
        assertTrue(zipSlip.message.orEmpty().contains("../evil.txt"))

        assertTrue(
            mapNativeArchiveException(NativeArchiveException.NoTranscriptFound()) is IllegalStateException,
        )
        assertTrue(
            mapNativeArchiveException(NativeArchiveException.InvalidArgument("bad")) is IllegalArgumentException,
        )
        assertEquals(
            "disk full",
            mapNativeArchiveException(NativeArchiveException.IoException("disk full")).message,
        )
        assertTrue(
            mapNativeArchiveException(NativeArchiveException.IoException("disk full")) is IOException,
        )
        assertTrue(
            mapNativeArchiveException(NativeArchiveException.ZipException("corrupt")) is IllegalStateException,
        )
        assertTrue(
            mapNativeArchiveException(NativeArchiveException.CallbackCancelled("stop")) is CancellationException,
        )
    }

    @Test
    fun mapDeltaTypes_roundTripMediaAndMapProbeResults() {
        for (mediaType in MediaType.entries) {
            assertEquals(mediaType, mapMediaType(mapMediaTypeToNative(mediaType)))
        }

        assertEquals(DeltaStatus.UP_TO_DATE, mapDeltaStatus(NativeDeltaStatus.UP_TO_DATE))
        assertEquals(DeltaStatus.COMPATIBLE, mapDeltaStatus(NativeDeltaStatus.COMPATIBLE))
        assertEquals(DeltaStatus.INCOMPATIBLE, mapDeltaStatus(NativeDeltaStatus.INCOMPATIBLE))

        val anchor = MessageAnchor(
            sequenceIndex = 12,
            timestampEpoch = 1735117320000L,
            sender = "Alice",
            content = "Halo",
            mediaRelativePath = null,
            mediaType = MediaType.NONE,
        )
        val nativeAnchor = mapMessageAnchorToNative(anchor)
        assertEquals(12, nativeAnchor.sequenceIndex)
        assertEquals("Alice", nativeAnchor.sender)
        assertEquals(NativeMediaType.NONE, nativeAnchor.mediaType)

        val probe = mapDeltaProbeResult(
            NativeDeltaProbeResult(
                status = NativeDeltaStatus.COMPATIBLE,
                totalMessages = 25010,
                newMessages = 10,
                processedLines = 25100,
                lastMessagePreview = "Pesan terbaru",
                lastMessageEpoch = 1735118000000L,
                skippedDuplicates = 4,
            ),
        )
        assertEquals(DeltaStatus.COMPATIBLE, probe.status)
        assertEquals(25010, probe.totalMessages)
        assertEquals(10, probe.newMessages)
        assertEquals(4, probe.skippedDuplicates)
        assertEquals("Pesan terbaru", probe.lastMessagePreview)
    }
}
