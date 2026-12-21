package com.anantyan.wavault.core.nativeengine

import com.anantyan.wavault.core.model.MediaType
import com.anantyan.wavault.core.model.ParsedChatMessage
import com.anantyan.wavault.core.nativeengine.ffi.NativeArchiveException
import com.anantyan.wavault.core.nativeengine.ffi.NativeDeltaConfig
import com.anantyan.wavault.core.nativeengine.ffi.NativeDeltaProbeResult
import com.anantyan.wavault.core.nativeengine.ffi.NativeDeltaStatus
import com.anantyan.wavault.core.nativeengine.ffi.NativeExtractedArchive
import com.anantyan.wavault.core.nativeengine.ffi.NativeMediaType
import com.anantyan.wavault.core.nativeengine.ffi.NativeMessageAnchor
import com.anantyan.wavault.core.nativeengine.ffi.NativeMessageBatchCallback
import com.anantyan.wavault.core.nativeengine.ffi.NativeParseSummary
import com.anantyan.wavault.core.nativeengine.ffi.NativeParsedMessage
import com.anantyan.wavault.core.nativeengine.ffi.extractWhatsappTranscriptOnly
import com.anantyan.wavault.core.nativeengine.ffi.extractWhatsappZip
import com.anantyan.wavault.core.nativeengine.ffi.extractWhatsappZipIncremental
import com.anantyan.wavault.core.nativeengine.ffi.parseWhatsappTranscriptFrom
import com.anantyan.wavault.core.nativeengine.ffi.probeWhatsappDelta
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

    override suspend fun extractZipIncremental(zipFile: File, destDir: File): ExtractedArchive =
        withContext(Dispatchers.IO) {
            try {
                mapExtractedArchive(
                    extractWhatsappZipIncremental(zipFile.absolutePath, destDir.absolutePath),
                )
            } catch (e: NativeArchiveException) {
                throw mapNativeArchiveException(e)
            }
        }

    override suspend fun extractTranscriptOnly(zipFile: File, destDir: File): File =
        withContext(Dispatchers.IO) {
            try {
                File(extractWhatsappTranscriptOnly(zipFile.absolutePath, destDir.absolutePath))
            } catch (e: NativeArchiveException) {
                throw mapNativeArchiveException(e)
            }
        }

    override suspend fun probeDelta(
        transcriptFile: File,
        mediaDir: File?,
        zoneId: String,
        config: DeltaConfig,
    ): DeltaProbeResult = withContext(Dispatchers.IO) {
        try {
            mapDeltaProbeResult(
                probeWhatsappDelta(
                    transcriptPath = transcriptFile.absolutePath,
                    mediaDir = mediaDir?.absolutePath,
                    zoneId = zoneId,
                    config = mapDeltaConfigToNative(config),
                ),
            )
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
    ): ParseSummary = parseTranscriptFrom(
        transcriptFile = transcriptFile,
        mediaDir = mediaDir,
        zoneId = zoneId,
        skipMessages = 0,
        batchSize = batchSize,
        onBatch = onBatch,
    )

    override suspend fun parseTranscriptFrom(
        transcriptFile: File,
        mediaDir: File?,
        zoneId: String,
        skipMessages: Int,
        batchSize: Int,
        onBatch: suspend (List<ParsedChatMessage>) -> Unit,
    ): ParseSummary = withContext(Dispatchers.IO) {
        require(batchSize > 0) { "batchSize must be positive" }
        require(skipMessages >= 0) { "skipMessages must not be negative" }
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
            val summary = parseWhatsappTranscriptFrom(
                transcriptPath = transcriptFile.absolutePath,
                mediaDir = mediaDir?.absolutePath,
                zoneId = zoneId,
                skipMessages = skipMessages.toUInt(),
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

internal fun mapMediaTypeToNative(type: MediaType): NativeMediaType = when (type) {
    MediaType.NONE -> NativeMediaType.NONE
    MediaType.IMAGE -> NativeMediaType.IMAGE
    MediaType.VIDEO -> NativeMediaType.VIDEO
    MediaType.AUDIO -> NativeMediaType.AUDIO
    MediaType.STICKER -> NativeMediaType.STICKER
    MediaType.DOCUMENT -> NativeMediaType.DOCUMENT
    MediaType.OTHER -> NativeMediaType.OTHER
}

internal fun mapDeltaStatus(status: NativeDeltaStatus): DeltaStatus = when (status) {
    NativeDeltaStatus.UP_TO_DATE -> DeltaStatus.UP_TO_DATE
    NativeDeltaStatus.COMPATIBLE -> DeltaStatus.COMPATIBLE
    NativeDeltaStatus.INCOMPATIBLE -> DeltaStatus.INCOMPATIBLE
}

internal fun mapMessageAnchorToNative(anchor: MessageAnchor): NativeMessageAnchor = NativeMessageAnchor(
    sequenceIndex = anchor.sequenceIndex,
    timestampEpoch = anchor.timestampEpoch,
    sender = anchor.sender,
    content = anchor.content,
    mediaRelativePath = anchor.mediaRelativePath,
    mediaType = mapMediaTypeToNative(anchor.mediaType),
)

internal fun mapDeltaConfigToNative(config: DeltaConfig): NativeDeltaConfig = NativeDeltaConfig(
    existingMessageCount = config.existingMessageCount,
    existingMediaMessageCount = config.existingMediaMessageCount,
    firstMessage = mapMessageAnchorToNative(config.firstMessage),
    tailMessages = config.tailMessages.map(::mapMessageAnchorToNative),
)

internal fun mapDeltaProbeResult(native: NativeDeltaProbeResult): DeltaProbeResult = DeltaProbeResult(
    status = mapDeltaStatus(native.status),
    totalMessages = native.totalMessages,
    newMessages = native.newMessages,
    processedLines = native.processedLines,
    lastMessagePreview = native.lastMessagePreview,
    lastMessageEpoch = native.lastMessageEpoch,
    skippedDuplicates = native.skippedDuplicates,
)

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
