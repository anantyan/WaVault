package com.anantyan.wavault.feature.analytics

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anantyan.wavault.core.database.dao.ChatMessageDao
import com.anantyan.wavault.core.database.dao.ChatRoomDao
import com.anantyan.wavault.core.database.dao.MediaTypeCount
import com.anantyan.wavault.core.database.dao.SenderMessageCount
import com.anantyan.wavault.core.database.dao.TimeBucketCount
import com.anantyan.wavault.core.database.mapper.toDomain
import com.anantyan.wavault.core.model.ChatRoom
import com.anantyan.wavault.core.model.MediaType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.util.Locale
import javax.inject.Inject
import kotlin.math.roundToInt

@Immutable
data class ChartBucket(
    val label: String,
    val count: Int,
)

@Immutable
data class SenderStat(
    val sender: String,
    val count: Int,
    val fraction: Float,
)

@Immutable
data class ChatStatsSummary(
    val isLoading: Boolean = true,
    val totalMessages: Int = 0,
    val textMessageCount: Int = 0,
    val mediaMessageCount: Int = 0,
    val mediaBreakdown: List<MediaTypeCount> = emptyList(),
    val topSenders: List<SenderStat> = emptyList(),
    val hourlyActivity: List<ChartBucket> = emptyList(),
    val dayOfWeekActivity: List<ChartBucket> = emptyList(),
    val monthlyTrend: List<ChartBucket> = emptyList(),
    val peakHourShort: String? = null,
    val peakHourLabel: String? = null,
    val topSenderLabel: String? = null,
)

enum class ExtractionPhase {
    IDLE,
    LOADING,
    READY,
    ERROR,
}

@Immutable
data class ExtractionUiState(
    val phase: ExtractionPhase = ExtractionPhase.IDLE,
    val roomScopeId: Long? = null,
    val items: List<ExtractedEntityRecord> = emptyList(),
    val scannedMessageCount: Int = 0,
    val isCapped: Boolean = false,
    val errorMessage: String? = null,
)

enum class SummaryPhase {
    IDLE,
    LOADING,
    DOWNLOADING_MODEL,
    READY,
    ERROR,
}

@Immutable
data class ChatSummaryUiState(
    val phase: SummaryPhase = SummaryPhase.IDLE,
    val roomScopeId: Long? = null,
    val summary: ChatSummaryResult? = null,
    val scannedProgressCount: Int = 0,
    val totalProgressCount: Int = 0,
    val downloadProgressBytes: Long = 0L,
    val downloadTotalBytes: Long = 0L,
    val errorMessage: String? = null,
)

@HiltViewModel
class AnalyticsViewModel @Inject constructor(
    private val chatRoomDao: ChatRoomDao,
    private val chatMessageDao: ChatMessageDao,
    private val entityExtractorEngine: EntityExtractorEngine,
    private val chatSummarizerEngine: ChatSummarizerEngine,
    private val modelDownloadNotifier: ModelDownloadNotifier,
) : ViewModel() {

    private var extractionJob: Job? = null
    private var summaryJob: Job? = null
    private var summaryBeforeDownload: ChatSummaryResult? = null
    private var lastDownloadNotifyMs: Long = 0L
    private val summaryCache = LinkedHashMap<Pair<Long?, Int>, ChatSummaryResult>()

    init {
        viewModelScope.launch {
            GeminiNanoDownloadCancellationBus.cancelEvents.collect {
                cancelGenAiDownload()
            }
        }
    }

    val rooms: StateFlow<List<ChatRoom>> = chatRoomDao.observeAll()
        .map { entities -> entities.map { it.toDomain() } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    private val _selectedRoomId = MutableStateFlow<Long?>(null)
    val selectedRoomId: StateFlow<Long?> = _selectedRoomId.asStateFlow()

    private val _selectedCategory = MutableStateFlow<ExtractedCategory?>(null)
    val selectedCategory: StateFlow<ExtractedCategory?> = _selectedCategory.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val stats: StateFlow<ChatStatsSummary> = combine(
        _selectedRoomId,
        rooms.map { list -> list.size to list.sumOf { it.messageCount } }.distinctUntilChanged(),
    ) { roomId, _ -> roomId }
        .flatMapLatest { roomId ->
            flow {
                val summary = withContext(Dispatchers.IO) {
                    val total = chatMessageDao.getTotalMessageCount(roomId)
                    val topSendersRaw = chatMessageDao.getTopSenders(roomId, limit = MAX_TOP_SENDERS)
                    val mediaRaw = chatMessageDao.getMediaTypeBreakdown(roomId)
                    val hourlyRaw = chatMessageDao.getHourlyActivity(roomId)
                    val dayRaw = chatMessageDao.getDayOfWeekActivity(roomId)
                    val monthlyRaw = chatMessageDao.getMonthlyTrend(roomId, limit = MAX_MONTHLY_BUCKETS)
                    buildStatsSummary(
                        totalMessages = total,
                        topSenders = topSendersRaw,
                        mediaCounts = mediaRaw,
                        hourlyRaw = hourlyRaw,
                        dayRaw = dayRaw,
                        monthlyRaw = monthlyRaw,
                    )
                }
                emit(summary)
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ChatStatsSummary(isLoading = true),
        )

    private val _extractionState = MutableStateFlow(ExtractionUiState())
    val extractionState: StateFlow<ExtractionUiState> = _extractionState.asStateFlow()

    private val _summaryState = MutableStateFlow(ChatSummaryUiState())
    val summaryState: StateFlow<ChatSummaryUiState> = _summaryState.asStateFlow()

    val filteredInfoItems: StateFlow<List<ExtractedEntityRecord>> = combine(
        _extractionState,
        _selectedCategory,
    ) { state, category ->
        if (category == null) {
            state.items
        } else {
            state.items.filter { it.category == category }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
    )

    fun selectRoom(roomId: Long?) {
        if (_selectedRoomId.value == roomId) return
        if (_summaryState.value.phase == SummaryPhase.DOWNLOADING_MODEL) {
            modelDownloadNotifier.dismissGeminiNano()
            summaryBeforeDownload = null
        }
        _selectedRoomId.value = roomId
        extractionJob?.cancel()
        summaryJob?.cancel()
        _extractionState.value = ExtractionUiState(roomScopeId = roomId)
        _summaryState.value = ChatSummaryUiState(roomScopeId = roomId)
        if (roomId != null) {
            summarizeChat()
        }
    }

    fun selectCategory(category: ExtractedCategory?) {
        _selectedCategory.value = category
    }

    fun extractImportantInfo(force: Boolean = false) {
        val targetRoomId = _selectedRoomId.value
        val current = _extractionState.value
        if (!force && current.roomScopeId == targetRoomId &&
            (current.phase == ExtractionPhase.READY || current.phase == ExtractionPhase.LOADING)
        ) {
            return
        }

        extractionJob?.cancel()
        extractionJob = viewModelScope.launch {
            _extractionState.value = ExtractionUiState(
                phase = ExtractionPhase.LOADING,
                roomScopeId = targetRoomId,
            )
            var scannedCount = 0
            try {
                val roomTitles = withContext(Dispatchers.IO) {
                    chatRoomDao.observeAll().first().associate { it.id to it.title }
                }

                val localEntities = ArrayList<ExtractedEntityRecord>()
                val mlKitCandidates = ArrayList<ExtractionInputMessage>(MAX_MLKIT_CANDIDATES)
                val fallbackCandidates = ArrayList<ExtractionInputMessage>(FALLBACK_MLKIT_CANDIDATES)
                var isCapped = false
                var cursorId = Long.MAX_VALUE

                while (true) {
                    coroutineContext.ensureActive()
                    val batch = withContext(Dispatchers.IO) {
                        chatMessageDao.getMessagesBatchBeforeId(
                            roomId = targetRoomId,
                            beforeId = cursorId,
                            limit = STREAM_BATCH_SIZE,
                        )
                    }
                    if (batch.isEmpty()) break

                    withContext(Dispatchers.Default) {
                        for (row in batch) {
                            coroutineContext.ensureActive()
                            scannedCount++
                            if (row.content.isBlank()) continue

                            val roomTitle = roomTitles[row.roomId] ?: "Arsip #${row.roomId}"
                            val inputMsg = ExtractionInputMessage(
                                roomId = row.roomId,
                                roomTitle = roomTitle,
                                messageId = row.id,
                                sender = row.sender,
                                timestampEpoch = row.timestampEpoch,
                                content = row.content,
                            )

                            val seenInMessage = HashSet<Pair<ExtractedCategory, String>>()
                            val beforeSize = localEntities.size
                            if (localEntities.size < MAX_EXTRACTED_ENTITIES) {
                                LocalEntityFallbackExtractor.extractFromMessage(
                                    message = inputMsg,
                                    seenInMessage = seenInMessage,
                                    target = localEntities,
                                )
                                if (localEntities.size > MAX_EXTRACTED_ENTITIES) {
                                    isCapped = true
                                    while (localEntities.size > MAX_EXTRACTED_ENTITIES) {
                                        localEntities.removeAt(localEntities.lastIndex)
                                    }
                                }
                            } else if (!isCapped) {
                                val probe = ArrayList<ExtractedEntityRecord>(1)
                                LocalEntityFallbackExtractor.extractFromMessage(
                                    message = inputMsg,
                                    seenInMessage = seenInMessage,
                                    target = probe,
                                )
                                if (probe.isNotEmpty()) isCapped = true
                            }

                            if (mlKitCandidates.size < MAX_MLKIT_CANDIDATES &&
                                LocalEntityFallbackExtractor.isEntityCandidate(row.content)
                            ) {
                                mlKitCandidates += inputMsg
                            } else if (beforeSize == 0 &&
                                fallbackCandidates.size < FALLBACK_MLKIT_CANDIDATES
                            ) {
                                fallbackCandidates += inputMsg
                            }
                        }
                    }

                    _extractionState.value = ExtractionUiState(
                        phase = ExtractionPhase.LOADING,
                        roomScopeId = targetRoomId,
                        scannedMessageCount = scannedCount,
                    )

                    cursorId = batch.last().id
                    if (batch.size < STREAM_BATCH_SIZE) break
                }

                if (scannedCount == 0) {
                    _extractionState.value = ExtractionUiState(
                        phase = ExtractionPhase.READY,
                        roomScopeId = targetRoomId,
                        items = emptyList(),
                        scannedMessageCount = 0,
                        isCapped = false,
                    )
                    return@launch
                }

                val mlKitInput = if (mlKitCandidates.isNotEmpty()) {
                    mlKitCandidates
                } else if (localEntities.isEmpty()) {
                    fallbackCandidates
                } else {
                    emptyList()
                }
                val mlKitEntities = if (mlKitInput.isNotEmpty()) {
                    entityExtractorEngine.extract(mlKitInput)
                } else {
                    emptyList()
                }

                val merged = withContext(Dispatchers.Default) {
                    val seen = HashSet<Triple<Long, ExtractedCategory, String>>()
                    val combined = ArrayList<ExtractedEntityRecord>(mlKitEntities.size + localEntities.size)
                    for (item in mlKitEntities) {
                        if (seen.add(Triple(item.messageId, item.category, item.extractedText.lowercase()))) {
                            combined += item
                        }
                    }
                    for (item in localEntities) {
                        if (seen.add(Triple(item.messageId, item.category, item.extractedText.lowercase()))) {
                            combined += item
                        }
                    }
                    combined.sortWith(
                        compareByDescending<ExtractedEntityRecord> { it.timestampEpoch }
                            .thenByDescending { it.messageId },
                    )
                    if (combined.size > MAX_EXTRACTED_ENTITIES) {
                        isCapped = true
                        combined.subList(0, MAX_EXTRACTED_ENTITIES).toList()
                    } else {
                        combined
                    }
                }

                _extractionState.value = ExtractionUiState(
                    phase = ExtractionPhase.READY,
                    roomScopeId = targetRoomId,
                    items = merged,
                    scannedMessageCount = scannedCount,
                    isCapped = isCapped,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _extractionState.value = ExtractionUiState(
                    phase = ExtractionPhase.ERROR,
                    roomScopeId = targetRoomId,
                    scannedMessageCount = scannedCount,
                    errorMessage = e.message ?: "Gagal mengekstrak informasi penting.",
                )
            }
        }
    }

    fun summarizeChat(force: Boolean = false) {
        val targetRoomId = _selectedRoomId.value
        if (targetRoomId == null) {
            summaryJob?.cancel()
            summaryJob = null
            _summaryState.value = ChatSummaryUiState(
                phase = SummaryPhase.IDLE,
                roomScopeId = null,
                summary = null,
            )
            return
        }
        val current = _summaryState.value
        if (!force && current.roomScopeId == targetRoomId &&
            (current.phase == SummaryPhase.READY ||
                current.phase == SummaryPhase.LOADING ||
                current.phase == SummaryPhase.DOWNLOADING_MODEL)
        ) {
            return
        }

        summaryJob?.cancel()
        summaryJob = viewModelScope.launch {
            _summaryState.value = ChatSummaryUiState(
                phase = SummaryPhase.LOADING,
                roomScopeId = targetRoomId,
            )
            try {
                val meta = withContext(Dispatchers.IO) {
                    val total = chatMessageDao.getTotalMessageCount(targetRoomId)
                    val cacheKey = targetRoomId to total
                    if (!force) {
                        summaryCache[cacheKey]?.let { cached ->
                            return@withContext SummaryLoadResult.Cached(cached)
                        }
                    }
                    if (total == 0) {
                        return@withContext SummaryLoadResult.Empty
                    }

                    val roomTitles = chatRoomDao.observeAll().first()
                        .associate { it.id to it.title }
                    val scopeTitle = roomTitles[targetRoomId] ?: "Arsip #$targetRoomId"

                    val topSendersRaw = chatMessageDao.getTopSenders(targetRoomId, limit = MAX_TOP_SENDERS)
                    val mediaRaw = chatMessageDao.getMediaTypeBreakdown(targetRoomId)
                    val hourlyRaw = chatMessageDao.getHourlyActivity(targetRoomId)
                    val dateSpan = chatMessageDao.getDateSpan(targetRoomId)
                    val statsSummary = buildStatsSummary(
                        totalMessages = total,
                        topSenders = topSendersRaw,
                        mediaCounts = mediaRaw,
                        hourlyRaw = hourlyRaw,
                        dayRaw = emptyList(),
                        monthlyRaw = emptyList(),
                    )
                    SummaryLoadResult.MetadataReady(
                        cacheKey = cacheKey,
                        scopeTitle = scopeTitle,
                        statsSummary = statsSummary,
                        firstEpoch = dateSpan?.firstEpoch ?: 0L,
                        lastEpoch = dateSpan?.lastEpoch ?: 0L,
                    )
                }

                when (meta) {
                    is SummaryLoadResult.Cached -> {
                        _summaryState.value = ChatSummaryUiState(
                            phase = SummaryPhase.READY,
                            roomScopeId = targetRoomId,
                            summary = meta.result,
                        )
                    }

                    SummaryLoadResult.Empty -> {
                        _summaryState.value = ChatSummaryUiState(
                            phase = SummaryPhase.READY,
                            roomScopeId = targetRoomId,
                            summary = null,
                        )
                    }

                    is SummaryLoadResult.MetadataReady -> {
                        val totalExpected = meta.statsSummary.totalMessages
                        val accumulator = FullHistorySummaryAccumulator(totalExpected)
                        var lastSeq = Int.MIN_VALUE
                        var scanned = 0
                        while (true) {
                            coroutineContext.ensureActive()
                            val batch = withContext(Dispatchers.IO) {
                                chatMessageDao.getMessagesBatchAfterSequence(
                                    roomId = targetRoomId,
                                    afterSequenceIndex = lastSeq,
                                    limit = STREAM_BATCH_SIZE,
                                )
                            }
                            if (batch.isEmpty()) break
                            withContext(Dispatchers.Default) {
                                accumulator.ingest(batch)
                            }
                            scanned += batch.size
                            lastSeq = batch.last().sequenceIndex
                            _summaryState.value = ChatSummaryUiState(
                                phase = SummaryPhase.LOADING,
                                roomScopeId = targetRoomId,
                                scannedProgressCount = scanned,
                                totalProgressCount = totalExpected,
                            )
                            if (batch.size < STREAM_BATCH_SIZE) break
                        }

                        val digest = withContext(Dispatchers.Default) { accumulator.buildDigest() }
                        val input = ChatSummaryInput(
                            roomId = targetRoomId,
                            scopeTitle = meta.scopeTitle,
                            totalMessages = meta.statsSummary.totalMessages,
                            textMessages = meta.statsSummary.textMessageCount,
                            mediaMessages = meta.statsSummary.mediaMessageCount,
                            firstTimestampEpoch = meta.firstEpoch,
                            lastTimestampEpoch = meta.lastEpoch,
                            peakHourShort = meta.statsSummary.peakHourShort,
                            topSenders = meta.statsSummary.topSenders,
                            sampledMessages = emptyList(),
                            fullHistoryDigest = digest,
                        )
                        val result = chatSummarizerEngine.summarize(input)
                        summaryCache[meta.cacheKey] = result
                        _summaryState.value = ChatSummaryUiState(
                            phase = SummaryPhase.READY,
                            roomScopeId = targetRoomId,
                            summary = result,
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _summaryState.value = ChatSummaryUiState(
                    phase = SummaryPhase.ERROR,
                    roomScopeId = targetRoomId,
                    errorMessage = e.message ?: "Gagal merangkum percakapan.",
                )
            }
        }
    }

    fun cancelGenAiDownload() {
        if (_summaryState.value.phase != SummaryPhase.DOWNLOADING_MODEL) return
        summaryJob?.cancel()
        summaryJob = null
        modelDownloadNotifier.showGeminiNanoCancelled()
        val targetRoomId = _selectedRoomId.value
        val fallback = summaryBeforeDownload ?: _summaryState.value.summary
        summaryBeforeDownload = null
        if (fallback != null && fallback.scopeTitle.isNotBlank()) {
            _summaryState.value = ChatSummaryUiState(
                phase = SummaryPhase.READY,
                roomScopeId = targetRoomId,
                summary = fallback,
            )
        } else {
            _summaryState.value = ChatSummaryUiState(roomScopeId = targetRoomId)
            summarizeChat(force = false)
        }
    }

    fun downloadGenAiAndResummarize() {
        val targetRoomId = _selectedRoomId.value
        val previousSummary = _summaryState.value.summary
        summaryBeforeDownload = previousSummary
        lastDownloadNotifyMs = 0L
        summaryJob?.cancel()
        modelDownloadNotifier.showGeminiNanoDownloading(0L, 0L)
        summaryJob = viewModelScope.launch {
            var totalBytes = 0L
            _summaryState.value = ChatSummaryUiState(
                phase = SummaryPhase.DOWNLOADING_MODEL,
                roomScopeId = targetRoomId,
                summary = previousSummary,
            )
            try {
                chatSummarizerEngine.downloadGenAiModel().collect { progress ->
                    when (progress) {
                        is GenAiDownloadProgress.Started -> {
                            totalBytes = progress.totalBytes
                            modelDownloadNotifier.showGeminiNanoDownloading(0L, totalBytes)
                            _summaryState.value = ChatSummaryUiState(
                                phase = SummaryPhase.DOWNLOADING_MODEL,
                                roomScopeId = targetRoomId,
                                summary = previousSummary,
                                downloadTotalBytes = totalBytes,
                            )
                        }

                        is GenAiDownloadProgress.InProgress -> {
                            val now = System.currentTimeMillis()
                            if (now - lastDownloadNotifyMs >= DOWNLOAD_NOTIFY_THROTTLE_MS ||
                                (totalBytes > 0L && progress.downloadedBytes >= totalBytes)
                            ) {
                                lastDownloadNotifyMs = now
                                modelDownloadNotifier.showGeminiNanoDownloading(
                                    downloadedBytes = progress.downloadedBytes,
                                    totalBytes = totalBytes,
                                )
                            }
                            _summaryState.value = ChatSummaryUiState(
                                phase = SummaryPhase.DOWNLOADING_MODEL,
                                roomScopeId = targetRoomId,
                                summary = previousSummary,
                                downloadProgressBytes = progress.downloadedBytes,
                                downloadTotalBytes = totalBytes,
                            )
                        }

                        GenAiDownloadProgress.Completed -> {
                            summaryBeforeDownload = null
                            modelDownloadNotifier.showGeminiNanoCompleted()
                            summarizeChat(force = true)
                        }

                        is GenAiDownloadProgress.Failed -> {
                            summaryBeforeDownload = null
                            modelDownloadNotifier.showGeminiNanoFailed(progress.message)
                            _summaryState.value = ChatSummaryUiState(
                                phase = SummaryPhase.ERROR,
                                roomScopeId = targetRoomId,
                                summary = previousSummary,
                                errorMessage = progress.message,
                            )
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                summaryBeforeDownload = null
                val msg = e.message ?: "Gagal mengunduh model Gemini Nano."
                modelDownloadNotifier.showGeminiNanoFailed(msg)
                _summaryState.value = ChatSummaryUiState(
                    phase = SummaryPhase.ERROR,
                    roomScopeId = targetRoomId,
                    summary = previousSummary,
                    errorMessage = msg,
                )
            }
        }
    }

    override fun onCleared() {
        if (_summaryState.value.phase == SummaryPhase.DOWNLOADING_MODEL) {
            modelDownloadNotifier.dismissGeminiNano()
        }
        entityExtractorEngine.close()
        chatSummarizerEngine.close()
        super.onCleared()
    }

    private sealed interface SummaryLoadResult {
        data class Cached(val result: ChatSummaryResult) : SummaryLoadResult
        data object Empty : SummaryLoadResult
        data class MetadataReady(
            val cacheKey: Pair<Long?, Int>,
            val scopeTitle: String,
            val statsSummary: ChatStatsSummary,
            val firstEpoch: Long,
            val lastEpoch: Long,
        ) : SummaryLoadResult
    }

    companion object {
        private const val MAX_TOP_SENDERS = 10
        private const val MAX_MONTHLY_BUCKETS = 12
        private const val DOWNLOAD_NOTIFY_THROTTLE_MS = 350L
        internal const val STREAM_BATCH_SIZE = 2_000
        internal const val MAX_MLKIT_CANDIDATES = 300
        internal const val FALLBACK_MLKIT_CANDIDATES = 20
        internal const val MAX_EXTRACTED_ENTITIES = 500
    }
}

internal fun buildStatsSummary(
    totalMessages: Int,
    topSenders: List<SenderMessageCount>,
    mediaCounts: List<MediaTypeCount>,
    hourlyRaw: List<TimeBucketCount>,
    dayRaw: List<TimeBucketCount>,
    monthlyRaw: List<TimeBucketCount>,
): ChatStatsSummary {
    val mediaBreakdown = mediaCounts
        .filter { it.mediaType != MediaType.NONE && it.count > 0 }
        .sortedByDescending { it.count }
    val mediaCount = mediaBreakdown.sumOf { it.count }
    val explicitTextCount = mediaCounts
        .filter { it.mediaType == MediaType.NONE }
        .sumOf { it.count }
    val total = maxOf(totalMessages, explicitTextCount + mediaCount)
    val textCount = if (mediaCounts.isEmpty()) total else explicitTextCount

    val maxSenderCount = topSenders.maxOfOrNull { it.messageCount }?.coerceAtLeast(1) ?: 1
    val senderStats = topSenders.map { row ->
        SenderStat(
            sender = row.sender,
            count = row.messageCount,
            fraction = row.messageCount.toFloat() / maxSenderCount.toFloat(),
        )
    }

    val hourly = normalizeHourlyActivity(hourlyRaw)
    val days = normalizeDayOfWeekActivity(dayRaw)
    val monthly = normalizeMonthlyTrend(monthlyRaw)
    val peakBucket = hourly.maxByOrNull { it.count }?.takeIf { it.count > 0 }
    val peakHourShort = peakBucket?.let { "${it.label}:00" }
    val peakHour = peakBucket?.let { "${it.label}:00 (${formatIndonesianCount(it.count)})" }
    val topSender = senderStats.firstOrNull()
        ?.let { "${it.sender} (${formatIndonesianCount(it.count)})" }

    return ChatStatsSummary(
        isLoading = false,
        totalMessages = total,
        textMessageCount = textCount,
        mediaMessageCount = mediaCount,
        mediaBreakdown = mediaBreakdown,
        topSenders = senderStats,
        hourlyActivity = hourly,
        dayOfWeekActivity = days,
        monthlyTrend = monthly,
        peakHourShort = peakHourShort,
        peakHourLabel = peakHour,
        topSenderLabel = topSender,
    )
}

internal val indonesianLocale: Locale = Locale.forLanguageTag("id-ID")

internal fun formatIndonesianCount(value: Int): String =
    NumberFormat.getIntegerInstance(indonesianLocale).format(value)

internal fun formatSharePercent(part: Int, total: Int): String {
    if (total <= 0 || part <= 0) return "0%"
    if (part >= total) return "100%"
    val pct = (part.toDouble() * 100.0) / total.toDouble()
    return when {
        pct < 1.0 -> String.format(indonesianLocale, "%.1f%%", maxOf(0.1, pct))
        pct > 99.0 -> String.format(indonesianLocale, "%.1f%%", minOf(99.9, pct))
        else -> "${pct.roundToInt()}%"
    }
}

internal fun normalizeHourlyActivity(raw: List<TimeBucketCount>): List<ChartBucket> {
    val countsByHour = raw.associate { it.bucket.padStart(2, '0') to it.count }
    return (0..23).map { hour ->
        val key = hour.toString().padStart(2, '0')
        ChartBucket(label = key, count = countsByHour[key] ?: 0)
    }
}

internal fun normalizeDayOfWeekActivity(raw: List<TimeBucketCount>): List<ChartBucket> {
    val countsByDay = raw.associate { it.bucket to it.count }
    val orderedDays = listOf(
        "1" to "Sen",
        "2" to "Sel",
        "3" to "Rab",
        "4" to "Kam",
        "5" to "Jum",
        "6" to "Sab",
        "0" to "Min",
    )
    return orderedDays.map { (bucketKey, label) ->
        ChartBucket(label = label, count = countsByDay[bucketKey] ?: 0)
    }
}

internal fun normalizeMonthlyTrend(raw: List<TimeBucketCount>): List<ChartBucket> {
    return raw
        .sortedBy { it.bucket }
        .map { bucket ->
            val shortLabel = if (bucket.bucket.length == 7 && bucket.bucket[4] == '-') {
                bucket.bucket.substring(2)
            } else {
                bucket.bucket
            }
            ChartBucket(label = shortLabel, count = bucket.count)
        }
}
