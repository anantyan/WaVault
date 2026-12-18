package com.anantyan.wavault.feature.search

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anantyan.wavault.core.database.dao.ChatMessageDao
import com.anantyan.wavault.core.database.dao.ChatMessageSearchRow
import com.anantyan.wavault.core.database.dao.ChatRoomDao
import com.anantyan.wavault.core.model.MediaType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

enum class DateRangePreset(val label: String) {
    ANY("Kapan saja"),
    LAST_7_DAYS("7 hari terakhir"),
    LAST_30_DAYS("30 hari terakhir"),
    THIS_YEAR("Tahun ini"),
}

@Immutable
data class SearchFilterState(
    val query: String = "",
    val scopeToRoom: Boolean = false,
    val selectedSender: String? = null,
    val selectedMediaType: MediaType? = null,
    val datePreset: DateRangePreset = DateRangePreset.ANY,
)

@Immutable
data class SearchResultUiModel(
    val id: Long,
    val roomId: Long,
    val roomTitle: String,
    val sender: String?,
    val content: String,
    val mediaType: MediaType,
    val formattedTime: String,
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val chatMessageDao: ChatMessageDao,
    private val chatRoomDao: ChatRoomDao,
) : ViewModel() {

    val initialRoomId: Long? = savedStateHandle.get<Long>("roomId")

    private val _filterState = MutableStateFlow(
        SearchFilterState(scopeToRoom = initialRoomId != null),
    )
    val filterState: StateFlow<SearchFilterState> = _filterState.asStateFlow()

    val roomContextTitle: StateFlow<String?> = if (initialRoomId != null) {
        chatRoomDao.observeById(initialRoomId)
            .map { it?.title }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    } else {
        MutableStateFlow(null)
    }

    val availableSenders: StateFlow<List<String>> = _filterState
        .map { it.scopeToRoom }
        .distinctUntilChanged()
        .flatMapLatest { scoped ->
            flow {
                val senders = withContext(Dispatchers.IO) {
                    if (scoped && initialRoomId != null) {
                        chatMessageDao.getDistinctSenders(initialRoomId)
                    } else {
                        chatMessageDao.getDistinctSendersAll()
                    }
                }
                emit(senders)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val hasActiveCriteria: StateFlow<Boolean> = _filterState
        .map { state ->
            FtsQuerySanitizer.sanitize(state.query) != null ||
                state.selectedSender != null ||
                state.selectedMediaType != null ||
                state.datePreset != DateRangePreset.ANY
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val results: StateFlow<List<SearchResultUiModel>> = _filterState
        .debounce(SEARCH_DEBOUNCE_MS)
        .flatMapLatest { state ->
            val sanitized = FtsQuerySanitizer.sanitize(state.query)
            val hasFilter = state.selectedSender != null ||
                state.selectedMediaType != null ||
                state.datePreset != DateRangePreset.ANY

            if (sanitized == null && !hasFilter) {
                return@flatMapLatest flowOf(emptyList())
            }

            val scopedRoomId = if (state.scopeToRoom) initialRoomId else null
            val startEpoch = computeStartEpoch(state.datePreset)

            val rowsFlow = if (sanitized != null) {
                chatMessageDao.searchFtsFiltered(
                    query = sanitized,
                    roomId = scopedRoomId,
                    sender = state.selectedSender,
                    mediaType = state.selectedMediaType,
                    startEpoch = startEpoch,
                    endEpoch = null,
                )
            } else {
                chatMessageDao.filterMessages(
                    roomId = scopedRoomId,
                    sender = state.selectedSender,
                    mediaType = state.selectedMediaType,
                    startEpoch = startEpoch,
                    endEpoch = null,
                )
            }

            rowsFlow.map { rows ->
                val zoneId = ZoneId.systemDefault()
                rows.map { row -> row.toUiModel(zoneId) }
            }.flowOn(Dispatchers.IO)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun onQueryChange(query: String) {
        _filterState.value = _filterState.value.copy(query = query)
    }

    fun toggleScopeToRoom() {
        if (initialRoomId == null) return
        _filterState.value = _filterState.value.copy(
            scopeToRoom = !_filterState.value.scopeToRoom,
        )
    }

    fun selectSender(sender: String?) {
        _filterState.value = _filterState.value.copy(selectedSender = sender)
    }

    fun selectMediaType(mediaType: MediaType?) {
        _filterState.value = _filterState.value.copy(selectedMediaType = mediaType)
    }

    fun selectDatePreset(preset: DateRangePreset) {
        _filterState.value = _filterState.value.copy(datePreset = preset)
    }

    fun clearAllFilters() {
        _filterState.value = _filterState.value.copy(
            selectedSender = null,
            selectedMediaType = null,
            datePreset = DateRangePreset.ANY,
        )
    }

    companion object {
        const val SEARCH_DEBOUNCE_MS = 200L

        private val resultDateFormatter =
            DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.forLanguageTag("id-ID"))

        internal fun computeStartEpoch(
            preset: DateRangePreset,
            zoneId: ZoneId = ZoneId.systemDefault(),
            nowEpochMillis: Long = System.currentTimeMillis(),
        ): Long? = when (preset) {
            DateRangePreset.ANY -> null
            DateRangePreset.LAST_7_DAYS -> nowEpochMillis - 7L * 24L * 60L * 60L * 1000L
            DateRangePreset.LAST_30_DAYS -> nowEpochMillis - 30L * 24L * 60L * 60L * 1000L
            DateRangePreset.THIS_YEAR -> LocalDate.now(zoneId)
                .withDayOfYear(1)
                .atStartOfDay(zoneId)
                .toInstant()
                .toEpochMilli()
        }

        private fun ChatMessageSearchRow.toUiModel(zoneId: ZoneId): SearchResultUiModel =
            SearchResultUiModel(
                id = id,
                roomId = roomId,
                roomTitle = roomTitle,
                sender = sender,
                content = content,
                mediaType = mediaType,
                formattedTime = Instant.ofEpochMilli(timestampEpoch)
                    .atZone(zoneId)
                    .format(resultDateFormatter),
            )
    }
}
