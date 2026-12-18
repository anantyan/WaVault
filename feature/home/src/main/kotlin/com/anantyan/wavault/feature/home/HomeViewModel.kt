package com.anantyan.wavault.feature.home

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.anantyan.wavault.core.database.dao.ChatRoomDao
import com.anantyan.wavault.core.database.mapper.toDomain
import com.anantyan.wavault.core.model.ChatRoom
import com.anantyan.wavault.core.model.ImportProgress
import com.anantyan.wavault.core.model.ImportState
import com.anantyan.wavault.core.model.ImportWorkKeys
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import javax.inject.Inject

@Immutable
data class HomeRoomUiModel(
    val room: ChatRoom,
    val formattedSize: String,
    val formattedTime: String,
    val dirBytes: Long = 0L,
)

@Immutable
data class HomeRoomsUiState(
    val isLoaded: Boolean = false,
    val items: List<HomeRoomUiModel> = emptyList(),
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val chatRoomDao: ChatRoomDao,
    private val workManager: WorkManager,
) : ViewModel() {

    private val dismissedWorkIds = MutableStateFlow<Set<UUID>>(emptySet())
    private var initialTerminalWorkCaptured = false
    private var latestBannerWorkId: UUID? = null

    val roomsState: StateFlow<HomeRoomsUiState> = chatRoomDao.observeAll()
        .map { entities ->
            val items = entities.map { entity ->
                val domain = entity.toDomain()
                val dirBytes = computeDirectorySizeBytes(domain.mediaDirPath)
                HomeRoomUiModel(
                    room = domain,
                    formattedSize = formatByteSize(dirBytes),
                    formattedTime = formatRoomTimestamp(domain.lastMessageEpoch),
                    dirBytes = dirBytes,
                )
            }
            HomeRoomsUiState(isLoaded = true, items = items)
        }
        .flowOn(Dispatchers.IO)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = HomeRoomsUiState(),
        )

    val importProgress: StateFlow<ImportProgress> = combine(
        workManager.getWorkInfosByTagFlow(ImportWorkKeys.WORK_TAG),
        dismissedWorkIds,
    ) { workInfos, dismissed ->
        if (!initialTerminalWorkCaptured) {
            initialTerminalWorkCaptured = true
            val staleIds = workInfos
                .filter { it.state.isFinished }
                .mapTo(HashSet()) { it.id }
            if (staleIds.isNotEmpty()) {
                dismissedWorkIds.value = dismissed + staleIds
            }
        }
        val (selectedWork, progress) = selectImportProgress(workInfos, dismissedWorkIds.value)
        latestBannerWorkId = selectedWork?.id
        progress
    }
        .onEach { progress ->
            if (progress.state == ImportState.COMPLETED) {
                val workId = latestBannerWorkId
                if (workId != null) {
                    viewModelScope.launch {
                        delay(4_000L)
                        dismissWorkId(workId)
                    }
                }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ImportProgress(),
        )

    fun renameRoom(roomId: Long, newTitle: String) {
        val trimmed = newTitle.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            chatRoomDao.rename(roomId = roomId, title = trimmed)
        }
    }

    fun deleteRoom(roomId: Long, mediaDirPath: String?) {
        viewModelScope.launch(Dispatchers.IO) {
            chatRoomDao.deleteById(roomId)
            deleteMediaDirectories(roomId = roomId, mediaDirPath = mediaDirPath)
        }
    }

    fun dismissImportBanner() {
        latestBannerWorkId?.let(::dismissWorkId)
    }

    private fun dismissWorkId(id: UUID) {
        if (id !in dismissedWorkIds.value) {
            dismissedWorkIds.value = dismissedWorkIds.value + id
            workManager.pruneWork()
        }
    }

    private fun deleteMediaDirectories(roomId: Long, mediaDirPath: String?) {
        val fallbackDir = File(context.filesDir, "chats/$roomId")
        val providedDir = mediaDirPath?.takeIf { it.isNotBlank() }?.let(::File)
        if (providedDir != null && isInsideFilesDir(providedDir)) {
            runCatching { providedDir.deleteRecursively() }
        }
        if (fallbackDir.exists()) {
            runCatching { fallbackDir.deleteRecursively() }
        }
    }

    private fun isInsideFilesDir(target: File): Boolean = runCatching {
        val canonicalFiles = context.filesDir.canonicalFile
        val canonicalTarget = target.canonicalFile
        canonicalTarget.path == canonicalFiles.path ||
            canonicalTarget.path.startsWith(canonicalFiles.path + File.separator)
    }.getOrDefault(false)

    companion object {
        private val indonesianLocale = Locale.forLanguageTag("id-ID")
        private val timeTodayFormatter = DateTimeFormatter.ofPattern("HH:mm", indonesianLocale)
        private val sameYearFormatter = DateTimeFormatter.ofPattern("d MMM", indonesianLocale)
        private val olderDateFormatter = DateTimeFormatter.ofPattern("d/M/yy", indonesianLocale)

        internal fun computeDirectorySizeBytes(dirPath: String?): Long {
            if (dirPath.isNullOrBlank()) return 0L
            val dir = File(dirPath)
            if (!dir.exists()) return 0L
            return dir.walkTopDown()
                .filter { it.isFile }
                .sumOf { it.length() }
        }

        internal fun formatByteSize(bytes: Long): String {
            if (bytes <= 0L) return "0 B"
            return when {
                bytes < 1024L -> "$bytes B"
                bytes < 1024L * 1024L -> String.format(indonesianLocale, "%.1f KB", bytes / 1024.0)
                bytes < 1024L * 1024L * 1024L -> String.format(indonesianLocale, "%.1f MB", bytes / (1024.0 * 1024.0))
                else -> String.format(indonesianLocale, "%.1f GB", bytes / (1024.0 * 1024.0 * 1024.0))
            }
        }

        internal fun formatRoomTimestamp(
            epochMillis: Long,
            zoneId: ZoneId = ZoneId.systemDefault(),
            today: LocalDate = LocalDate.now(zoneId),
        ): String {
            if (epochMillis <= 0L) return ""
            val zoned = Instant.ofEpochMilli(epochMillis).atZone(zoneId)
            val date = zoned.toLocalDate()
            return when {
                date == today -> zoned.format(timeTodayFormatter)
                date.year == today.year -> zoned.format(sameYearFormatter)
                else -> zoned.format(olderDateFormatter)
            }
        }

        internal fun selectImportProgress(
            workInfos: List<WorkInfo>,
            dismissedIds: Set<UUID> = emptySet(),
        ): Pair<WorkInfo?, ImportProgress> {
            val active = workInfos.lastOrNull { info ->
                info.state == WorkInfo.State.RUNNING ||
                    info.state == WorkInfo.State.ENQUEUED ||
                    info.state == WorkInfo.State.BLOCKED
            }
            if (active != null) {
                return active to mapWorkInfoToImportProgress(active)
            }

            val finished = workInfos.lastOrNull { info ->
                info.id !in dismissedIds &&
                    (info.state == WorkInfo.State.SUCCEEDED || info.state == WorkInfo.State.FAILED)
            } ?: return null to ImportProgress(state = ImportState.IDLE)

            return finished to mapWorkInfoToImportProgress(finished)
        }

        internal fun mapWorkInfoToImportProgress(info: WorkInfo): ImportProgress {
            return when (info.state) {
                WorkInfo.State.ENQUEUED,
                WorkInfo.State.BLOCKED,
                -> ImportProgress(state = ImportState.EXTRACTING)

                WorkInfo.State.RUNNING -> {
                    val stateRaw = info.progress.getString(ImportWorkKeys.KEY_STATE)
                    val parsedState = stateRaw
                        ?.let { runCatching { ImportState.valueOf(it) }.getOrNull() }
                        ?: ImportState.EXTRACTING
                    val roomId = info.progress.getLong(ImportWorkKeys.KEY_ROOM_ID, -1L)
                        .takeIf { it > 0L }
                    ImportProgress(
                        state = parsedState,
                        processedLines = info.progress.getInt(ImportWorkKeys.KEY_PROCESSED_LINES, 0),
                        savedMessages = info.progress.getInt(ImportWorkKeys.KEY_SAVED_MESSAGES, 0),
                        roomId = roomId,
                    )
                }

                WorkInfo.State.SUCCEEDED -> {
                    val roomId = info.outputData.getLong(ImportWorkKeys.KEY_ROOM_ID, -1L)
                        .takeIf { it > 0L }
                    ImportProgress(
                        state = ImportState.COMPLETED,
                        processedLines = info.outputData.getInt(ImportWorkKeys.KEY_PROCESSED_LINES, 0),
                        savedMessages = info.outputData.getInt(ImportWorkKeys.KEY_SAVED_MESSAGES, 0),
                        roomId = roomId,
                    )
                }

                WorkInfo.State.FAILED -> ImportProgress(
                    state = ImportState.FAILED,
                    errorMessage = info.outputData.getString(ImportWorkKeys.KEY_ERROR_MESSAGE)
                        ?: "Gagal mengimpor arsip chat.",
                )

                WorkInfo.State.CANCELLED -> ImportProgress(state = ImportState.IDLE)
            }
        }
    }
}
