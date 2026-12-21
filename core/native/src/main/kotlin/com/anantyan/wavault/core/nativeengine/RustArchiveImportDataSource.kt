package com.anantyan.wavault.core.nativeengine

import com.anantyan.wavault.core.model.MediaType
import com.anantyan.wavault.core.model.ParsedChatMessage
import com.anantyan.wavault.core.nativeengine.ffi.NativeArchiveException
import com.anantyan.wavault.core.nativeengine.ffi.NativeExtractedArchive
import com.anantyan.wavault.core.nativeengine.ffi.NativeMediaType
import com.anantyan.wavault.core.nativeengine.ffi.NativeMessageBatchCallback
import com.anantyan.wavault.core.nativeengine.ffi.NativeParseSummary
import com.anantyan.wavault.core.nativeengine.ffi.NativeParsedMessage
import com.anantyan.wavault.core.nativeengine.ffi.extractWhatsappZip
import com.anantyan.wavault.core.nativeengine.ffi.parseWhatsappTranscript
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RustArchiveImportDataSource @Inject constructor() : ArchiveImportDataSource {

    override suspend fun extractZip(zipFile: File, destDir: File): ExtractedArchive =
        withContext(Dispatchers.IO) {
            try {
                mapExtractedArchive(extractWhatsappZip(zipFile.absolutePath, destDir.absolutePath))
            } catch (e: NativeArchiveException) {
                throw mapNativeArchiveException(e)
            }
        }

    override suspend fun parseTranscript(
        transcriptFile: File,
        mediaDir: File?,
        zoneId: String,
        batchSize: Int,
        onBatch: suspend (List<ParsedChatMessage>) -> Unit,
    ): ParseSummary = withContext(Dispatchers.IO) {
        require(batchSize > 0) { "batchSize must be positive" }
        val callerContext = currentCoroutineContext()
        var callbackFailure: Throwable? = null

        val callback = object : NativeMessageBatchCallback {
            override fun onBatch(messages: List<NativeParsedMessage>) {
                try {
                    callerContext.ensureActive()
                    val mapped = messages.map(::mapParsedMessage)
                    runBlocking(callerContext) {
                        onBatch(mapped)
                    }
                } catch (t: Throwable) {
                    callbackFailure = t
                    throw NativeArchiveException.CallbackCancelled(
                        t.message ?: "Transcript import callback cancelled.",
                    )
                }
            }
        }

        try {
            val summary = parseWhatsappTranscript(
                transcriptPath = transcriptFile.absolutePath,
                mediaDir = mediaDir?.absolutePath,
                zoneId = zoneId,
                batchSize = batchSize.toUInt(),
                callback = callback,
            )
            mapParseSummary(summary)
        } catch (e: NativeArchiveException) {
            callbackFailure?.let { throw it }
            throw mapNativeArchiveException(e)
        }
    }
}

internal fun mapMediaType(type: NativeMediaType): MediaType = when (type) {
    NativeMediaType.NONE -> MediaType.NONE
    NativeMediaType.IMAGE -> MediaType.IMAGE
    NativeMediaType.VIDEO -> MediaType.VIDEO
    NativeMediaType.AUDIO -> MediaType.AUDIO
    NativeMediaType.STICKER -> MediaType.STICKER
    NativeMediaType.DOCUMENT -> MediaType.DOCUMENT
    NativeMediaType.OTHER -> MediaType.OTHER
}

internal fun mapParsedMessage(msg: NativeParsedMessage): ParsedChatMessage = ParsedChatMessage(
    sequenceIndex = msg.sequenceIndex,
    timestampRaw = msg.timestampRaw,
    timestampEpoch = msg.timestampEpoch,
    sender = msg.sender,
    content = msg.content,
    mediaRelativePath = msg.mediaRelativePath,
    mediaType = mapMediaType(msg.mediaType),
)

internal fun mapExtractedArchive(native: NativeExtractedArchive): ExtractedArchive = ExtractedArchive(
    chatTxtFile = File(native.chatTxtPath),
    mediaFiles = native.mediaPaths.map(::File),
)

internal fun mapParseSummary(native: NativeParseSummary): ParseSummary = ParseSummary(
    processedLines = native.processedLines,
    parsedMessages = native.parsedMessages,
    lastMessagePreview = native.lastMessagePreview,
    lastMessageEpoch = native.lastMessageEpoch,
    skippedDuplicates = native.skippedDuplicates,
)

internal fun mapNativeArchiveException(e: NativeArchiveException): Throwable = when (e) {
    is NativeArchiveException.ZipSlip ->
        SecurityException("Zip Slip entry rejected: ${e.entryName}", e)
    is NativeArchiveException.NoTranscriptFound ->
        IllegalStateException("No WhatsApp .txt transcript found in ZIP archive.", e)
    is NativeArchiveException.InvalidArgument ->
        IllegalArgumentException(e.reason, e)
    is NativeArchiveException.IoException ->
        IOException(e.reason, e)
    is NativeArchiveException.ZipException ->
        IllegalStateException(e.reason, e)
    is NativeArchiveException.CallbackCancelled ->
        CancellationException(e.reason).apply { initCause(e) }
}
