package com.anantyan.wavault.feature.analytics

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

internal class MlKitEntityExtractorEngine @Inject constructor() : EntityExtractorEngine {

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

        try {
            extractor.downloadModelIfNeeded().awaitResult()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw IllegalStateException(
                "Model ML Kit belum terunduh atau tidak dapat diunduh saat offline. Hubungkan internet sekali untuk mengunduh model bahasa (~12 MB).",
                e,
            )
        }

        val results = ArrayList<ExtractedEntityRecord>()
        for (message in messages) {
            coroutineContext.ensureActive()
            val boundedText = message.content.trim().take(MAX_MESSAGE_CHARS)
            if (boundedText.isEmpty()) continue

            val annotations = try {
                extractor.annotate(boundedText).awaitResult()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                continue
            }

            val seenInMessage = HashSet<Pair<ExtractedCategory, String>>()
            val snippet = buildSnippet(message.content)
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

    private fun buildSnippet(content: String): String {
        val singleLine = content.replace(Regex("\\s+"), " ").trim()
        return if (singleLine.length <= MAX_SNIPPET_CHARS) {
            singleLine
        } else {
            singleLine.take(MAX_SNIPPET_CHARS - 1).trimEnd() + "…"
        }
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
        const val MAX_MESSAGE_CHARS = 4000
        const val MAX_SNIPPET_CHARS = 140
    }
}

@Module
@InstallIn(ViewModelComponent::class)
internal abstract class AnalyticsModule {
    @Binds
    abstract fun bindEntityExtractorEngine(
        impl: MlKitEntityExtractorEngine,
    ): EntityExtractorEngine
}
