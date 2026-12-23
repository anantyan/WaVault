package com.anantyan.wavault.feature.analytics

import android.util.Log
import com.google.android.gms.tasks.Task
import com.google.mlkit.nl.entityextraction.Entity
import com.google.mlkit.nl.entityextraction.EntityExtraction
import com.google.mlkit.nl.entityextraction.EntityExtractor
import com.google.mlkit.nl.entityextraction.EntityExtractorOptions
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.components.ViewModelComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import kotlin.coroutines.coroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal object LocalEntityFallbackExtractor {

    private val urlRegex = Regex("""https?://\S+|www\.\S+""", RegexOption.IGNORE_CASE)
    private val emailRegex = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")
    private val phoneRegex = Regex("""(?:\+62|62|08)[\s-]?\d{2,4}[\s-]?\d{3,4}[\s-]?\d{2,5}""")
    private val nonDigitRegex = Regex("""\D""")
    private val numericDateRegex = Regex("""\b\d{1,2}[/-]\d{1,2}[/-]\d{2,4}\b""")
    private val monthDateRegex = Regex(
        pattern = """\b\d{1,2}\s+(?:Jan(?:uari)?|Feb(?:ruari)?|Mar(?:et)?|Apr(?:il)?|Mei|Jun(?:i)?|Jul(?:i)?|Agu(?:stus)?|Sep(?:tember)?|Okt(?:ober)?|Nov(?:ember)?|Des(?:ember)?)(?:\s+\d{2,4})?\b""",
        option = RegexOption.IGNORE_CASE,
    )
    private val relativeScheduleRegex = Regex(
        pattern = """\b(?:besok|lusa|senin|selasa|rabu|kamis|jumat|sabtu|minggu)\s+(?:jam|pukul)\s+\d{1,2}(?:[:.]\d{2})?\b""",
        option = RegexOption.IGNORE_CASE,
    )
    private val clockTimeRegex = Regex(
        pattern = """\b(?:jam|pukul)\s+\d{1,2}[:.]\d{2}\b""",
        option = RegexOption.IGNORE_CASE,
    )
    private val addressRegex = Regex(
        pattern = """\b(?:Jl\.?|Jalan)\s+[A-Za-z0-9](?:[^\n,;.!?]|\.(?=\s*\d)){4,60}""",
        option = RegexOption.IGNORE_CASE,
    )
    private val whitespaceRegex = Regex("""\s+""")
    private val scheduleHintRegex = Regex(
        pattern = """\b(?:jan|feb|mar|apr|mei|jun|jul|agu|sep|okt|nov|des|besok|lusa|senin|selasa|rabu|kamis|jumat|sabtu|minggu|jam|pukul|jl\.?|jalan)\b""",
        option = RegexOption.IGNORE_CASE,
    )

    internal fun isEntityCandidate(content: String): Boolean {
        if (content.isBlank()) return false
        for (ch in content) {
            if (ch in '0'..'9' || ch == '@') return true
        }
        val lower = content.lowercase()
        return lower.contains("http") ||
            lower.contains("www.") ||
            scheduleHintRegex.containsMatchIn(lower)
    }

    fun extract(messages: List<ExtractionInputMessage>): List<ExtractedEntityRecord> {
        if (messages.isEmpty()) return emptyList()
        val results = ArrayList<ExtractedEntityRecord>()
        for (message in messages) {
            extractFromMessage(
                message = message,
                seenInMessage = HashSet(),
                target = results,
            )
        }
        return results
    }

    fun extractFromMessage(
        message: ExtractionInputMessage,
        seenInMessage: MutableSet<Pair<ExtractedCategory, String>>,
        target: MutableList<ExtractedEntityRecord>,
    ) {
        val boundedText = message.content.trim().take(MAX_MESSAGE_CHARS)
        if (boundedText.isEmpty()) return

        val snippet = buildSnippet(message.content)

        fun addRecord(category: ExtractedCategory, rawValue: String) {
            val cleaned = rawValue.trim()
            if (cleaned.isEmpty()) return
            val dedupKey = category to cleaned.lowercase()
            if (!seenInMessage.add(dedupKey)) return
            target += ExtractedEntityRecord(
                id = "${message.messageId}:${category.name}:$cleaned",
                roomId = message.roomId,
                roomTitle = message.roomTitle,
                messageId = message.messageId,
                sender = message.sender,
                timestampEpoch = message.timestampEpoch,
                category = category,
                extractedText = cleaned,
                snippet = snippet,
            )
        }

        val urlRanges = ArrayList<IntRange>()
        for (match in urlRegex.findAll(boundedText)) {
            val trimmedUrl = match.value.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '}')
            if (trimmedUrl.isNotEmpty()) {
                urlRanges += match.range.first until (match.range.first + trimmedUrl.length)
                addRecord(ExtractedCategory.URL, trimmedUrl)
            }
        }

        for (match in emailRegex.findAll(boundedText)) {
            addRecord(ExtractedCategory.EMAIL, match.value)
        }

        for (match in phoneRegex.findAll(boundedText)) {
            val overlapsUrl = urlRanges.any { urlRange ->
                match.range.first <= urlRange.last && match.range.last >= urlRange.first
            }
            if (overlapsUrl) continue
            val digitsCount = match.value.replace(nonDigitRegex, "").length
            if (digitsCount >= 9) {
                addRecord(ExtractedCategory.PHONE, match.value.trim())
            }
        }

        for (regex in listOf(numericDateRegex, monthDateRegex, relativeScheduleRegex, clockTimeRegex)) {
            for (match in regex.findAll(boundedText)) {
                addRecord(ExtractedCategory.DATE_TIME, match.value)
            }
        }

        for (match in addressRegex.findAll(boundedText)) {
            addRecord(ExtractedCategory.ADDRESS, match.value.trimEnd('.', ',', ';', ':', '!', '?'))
        }
    }

    fun buildSnippet(content: String): String {
        val singleLine = content.replace(whitespaceRegex, " ").trim()
        return if (singleLine.length <= MAX_SNIPPET_CHARS) {
            singleLine
        } else {
            singleLine.take(MAX_SNIPPET_CHARS - 1).trimEnd() + "…"
        }
    }

    internal const val MAX_MESSAGE_CHARS = 4000
    internal const val MAX_SNIPPET_CHARS = 140
}

internal class MlKitEntityExtractorEngine @Inject constructor(
    private val modelDownloadNotifier: ModelDownloadNotifier,
) : EntityExtractorEngine {

    private val clientInitialized = AtomicBoolean(false)

    private val extractor: EntityExtractor by lazy {
        clientInitialized.set(true)
        EntityExtraction.getClient(
            EntityExtractorOptions.Builder(EntityExtractorOptions.ENGLISH).build(),
        )
    }

    override suspend fun extract(
        messages: List<ExtractionInputMessage>,
    ): List<ExtractedEntityRecord> = withContext(Dispatchers.Default) {
        if (messages.isEmpty()) return@withContext emptyList()

        val alreadyDownloaded = runCatching { extractor.isModelDownloaded().awaitResult() }.getOrDefault(false)
        Log.i(TAG, "ML Kit entity model alreadyDownloaded=$alreadyDownloaded")
        val mlKitReady = if (alreadyDownloaded) {
            try {
                extractor.downloadModelIfNeeded().awaitResult()
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(
                    TAG,
                    "ML Kit entity model unavailable (${e.javaClass.simpleName}: ${e.message}), using local fallback",
                )
                false
            }
        } else {
            modelDownloadNotifier.showMlKitDownloading()
            try {
                extractor.downloadModelIfNeeded().awaitResult()
                modelDownloadNotifier.showMlKitCompleted()
                true
            } catch (e: CancellationException) {
                modelDownloadNotifier.dismissMlKit()
                throw e
            } catch (e: Exception) {
                modelDownloadNotifier.dismissMlKit()
                Log.w(
                    TAG,
                    "ML Kit entity model unavailable (${e.javaClass.simpleName}: ${e.message}), using local fallback",
                )
                false
            }
        }

        if (!mlKitReady) {
            return@withContext LocalEntityFallbackExtractor.extract(messages)
        }

        val results = ArrayList<ExtractedEntityRecord>()
        for (message in messages) {
            coroutineContext.ensureActive()
            val boundedText = message.content.trim().take(LocalEntityFallbackExtractor.MAX_MESSAGE_CHARS)
            if (boundedText.isEmpty()) continue

            val seenInMessage = HashSet<Pair<ExtractedCategory, String>>()
            val snippet = LocalEntityFallbackExtractor.buildSnippet(message.content)

            val annotations = try {
                extractor.annotate(boundedText).awaitResult()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }

            for (annotation in annotations) {
                val rawText = annotation.annotatedText.trim()
                if (rawText.isEmpty()) continue

                for (entity in annotation.entities) {
                    val category = entity.type.toCategoryOrNull() ?: continue
                    val dedupKey = category to rawText.lowercase()
                    if (!seenInMessage.add(dedupKey)) continue

                    results += ExtractedEntityRecord(
                        id = "${message.messageId}:${category.name}:$rawText",
                        roomId = message.roomId,
                        roomTitle = message.roomTitle,
                        messageId = message.messageId,
                        sender = message.sender,
                        timestampEpoch = message.timestampEpoch,
                        category = category,
                        extractedText = rawText,
                        snippet = snippet,
                    )
                }
            }

            // Merge local Indonesian patterns not detected by the English ML Kit model.
            LocalEntityFallbackExtractor.extractFromMessage(
                message = message,
                seenInMessage = seenInMessage,
                target = results,
            )
        }
        results
    }

    override fun close() {
        if (clientInitialized.get()) {
            extractor.close()
        }
    }

    private fun Int.toCategoryOrNull(): ExtractedCategory? = when (this) {
        Entity.TYPE_DATE_TIME -> ExtractedCategory.DATE_TIME
        Entity.TYPE_PHONE -> ExtractedCategory.PHONE
        Entity.TYPE_URL -> ExtractedCategory.URL
        Entity.TYPE_EMAIL -> ExtractedCategory.EMAIL
        Entity.TYPE_ADDRESS -> ExtractedCategory.ADDRESS
        else -> null
    }

    private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { result ->
            if (cont.isActive) cont.resume(result)
        }
        addOnFailureListener { exception ->
            if (cont.isActive) cont.resumeWithException(exception)
        }
        addOnCanceledListener {
            if (cont.isActive) cont.cancel()
        }
    }

    private companion object {
        const val TAG = "WaVaultEntity"
    }
}

@Module
@InstallIn(ViewModelComponent::class)
internal abstract class AnalyticsModule {
    @Binds
    abstract fun bindEntityExtractorEngine(
        impl: MlKitEntityExtractorEngine,
    ): EntityExtractorEngine

    @Binds
    abstract fun bindChatSummarizerEngine(
        impl: HybridMlKitChatSummarizerEngine,
    ): ChatSummarizerEngine

    @Binds
    abstract fun bindModelDownloadNotifier(
        impl: AndroidModelDownloadNotifier,
    ): ModelDownloadNotifier
}
