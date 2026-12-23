package com.anantyan.wavault.feature.analytics

import android.util.Log
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.GenerateContentRequest
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.TextPart
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

internal class HybridMlKitChatSummarizerEngine @Inject constructor() : ChatSummarizerEngine {

    private val clientInitialized = AtomicBoolean(false)

    private val generativeModel: GenerativeModel by lazy {
        clientInitialized.set(true)
        Generation.getClient()
    }

    override suspend fun summarize(input: ChatSummaryInput): ChatSummaryResult =
        withContext(Dispatchers.Default) {
            val availability = checkGenAiAvailability()
            val localResult = LocalChatSummaryAnalyzer.summarizeLocally(input, availability)

            val hasContent = input.sampledMessages.isNotEmpty() ||
                (input.fullHistoryDigest?.cleanedTextMessageCount ?: 0) > 0
            if (availability != GenAiAvailability.AVAILABLE || !hasContent) {
                Log.i(TAG, "Using local summarizer (genAiStatus=$availability, hasContent=$hasContent)")
                return@withContext localResult
            }

            try {
                val startedAt = System.currentTimeMillis()
                val prompt = LocalChatSummaryAnalyzer.buildGeminiNanoPrompt(input, localResult)
                val request = GenerateContentRequest.Builder(TextPart(prompt)).apply {
                    temperature = 0.25f
                    candidateCount = 1
                    maxOutputTokens = MAX_OUTPUT_TOKENS
                }.build()

                val response = withTimeoutOrNull(INFERENCE_TIMEOUT_MS) {
                    generativeModel.generateContent(request)
                }
                if (response == null) {
                    Log.i(TAG, "Gemini Nano inference timed out after ${INFERENCE_TIMEOUT_MS}ms, falling back to local")
                    return@withContext localResult
                }
                val nanoText = response.candidates.firstOrNull()?.text
                    ?.replace(Regex("""\s+"""), " ")
                    ?.trim()

                val elapsedMs = System.currentTimeMillis() - startedAt
                if (!nanoText.isNullOrEmpty() && nanoText.length >= MIN_NANO_SUMMARY_CHARS) {
                    Log.i(TAG, "Gemini Nano summary generated in ${elapsedMs}ms (chars=${nanoText.length})")
                    localResult.copy(
                        longText = nanoText,
                        source = SummaryEngineSource.GEMINI_NANO,
                    )
                } else {
                    Log.i(TAG, "Gemini Nano output too short (len=${nanoText?.length ?: 0}), falling back to local")
                    localResult
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.i(TAG, "Gemini Nano inference failed (${e.javaClass.simpleName}), falling back to local")
                localResult
            }
        }

    override fun downloadGenAiModel(): Flow<GenAiDownloadProgress> =
        generativeModel.download()
            .map { status ->
                when (status) {
                    is DownloadStatus.DownloadStarted ->
                        GenAiDownloadProgress.Started(status.bytesToDownload)
                    is DownloadStatus.DownloadProgress ->
                        GenAiDownloadProgress.InProgress(status.totalBytesDownloaded)
                    DownloadStatus.DownloadCompleted ->
                        GenAiDownloadProgress.Completed
                    is DownloadStatus.DownloadFailed ->
                        GenAiDownloadProgress.Failed(status.e.message ?: "Gagal mengunduh model Gemini Nano.")
                }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                emit(GenAiDownloadProgress.Failed(err.message ?: "Gagal mengunduh model Gemini Nano."))
            }
            .flowOn(Dispatchers.IO)

    override fun close() {
        if (clientInitialized.get()) {
            runCatching { generativeModel.close() }
        }
    }

    private suspend fun checkGenAiAvailability(): GenAiAvailability {
        return try {
            val status = withTimeoutOrNull(STATUS_TIMEOUT_MS) { generativeModel.checkStatus() }
            if (status == null) {
                Log.i(TAG, "checkStatus timed out after ${STATUS_TIMEOUT_MS}ms -> UNAVAILABLE")
                return GenAiAvailability.UNAVAILABLE
            }
            val mapped = when (status) {
                FeatureStatus.AVAILABLE -> GenAiAvailability.AVAILABLE
                FeatureStatus.DOWNLOADABLE -> GenAiAvailability.DOWNLOADABLE
                FeatureStatus.DOWNLOADING -> GenAiAvailability.DOWNLOADING
                else -> GenAiAvailability.UNAVAILABLE
            }
            Log.i(TAG, "checkStatus=$status -> $mapped")
            mapped
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.i(TAG, "checkStatus failed (${e.javaClass.simpleName}) -> UNAVAILABLE")
            GenAiAvailability.UNAVAILABLE
        }
    }

    private companion object {
        const val TAG = "WaVaultSummarizer"
        const val STATUS_TIMEOUT_MS = 5_000L
        const val INFERENCE_TIMEOUT_MS = 30_000L
        const val MAX_OUTPUT_TOKENS = 200
        const val MIN_NANO_SUMMARY_CHARS = 40
    }
}
