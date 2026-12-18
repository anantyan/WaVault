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
    val errorMessage: String? = null,
)

@HiltViewModel
class AnalyticsViewModel @Inject constructor(
    private val chatRoomDao: ChatRoomDao,
    private val chatMessageDao: ChatMessageDao,
    private val entityExtractorEngine: EntityExtractorEngine,
) : ViewModel() {

    private var extractionJob: Job? = null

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
        _selectedRoomId.value = roomId
        extractionJob?.cancel()
        _extractionState.value = ExtractionUiState(roomScopeId = roomId)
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
                val inputs = withContext(Dispatchers.IO) {
                    val roomTitles = chatRoomDao.observeAll().first()
                        .associate { it.id to it.title }
                    val entities = chatMessageDao.getRecentMessagesForExtraction(
                        roomId = targetRoomId,
                        limit = MAX_EXTRACTION_MESSAGES,
                    )
                    entities.map { entity ->
                        ExtractionInputMessage(
                            roomId = entity.roomId,
                            roomTitle = roomTitles[entity.roomId] ?: "Arsip #${entity.roomId}",
                            messageId = entity.id,
                            sender = entity.sender,
                            timestampEpoch = entity.timestampEpoch,
                            content = entity.content,
                        )
                    }
                }
                scannedCount = inputs.size
                if (inputs.isEmpty()) {
                    _extractionState.value = ExtractionUiState(
                        phase = ExtractionPhase.READY,
                        roomScopeId = targetRoomId,
                        items = emptyList(),
                        scannedMessageCount = 0,
                    )
                    return@launch
                }

                val extracted = entityExtractorEngine.extract(inputs)
                _extractionState.value = ExtractionUiState(
                    phase = ExtractionPhase.READY,
                    roomScopeId = targetRoomId,
                    items = extracted,
                    scannedMessageCount = scannedCount,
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

    override fun onCleared() {
        entityExtractorEngine.close()
        super.onCleared()
    }

    companion object {
        private const val MAX_TOP_SENDERS = 10
        private const val MAX_MONTHLY_BUCKETS = 12
        internal const val MAX_EXTRACTION_MESSAGES = 400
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
