package com.anantyan.wavault.importer

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.anantyan.wavault.MainActivity
import com.anantyan.wavault.R
import com.anantyan.wavault.core.database.dao.ChatMessageDao
import com.anantyan.wavault.core.database.dao.ChatRoomDao
import com.anantyan.wavault.core.database.entity.ChatMessageEntity
import com.anantyan.wavault.core.database.entity.ChatRoomEntity
import com.anantyan.wavault.core.model.ImportState
import com.anantyan.wavault.core.model.ImportWorkKeys
import com.anantyan.wavault.core.nativeengine.ArchiveImportDataSource
import com.anantyan.wavault.core.nativeengine.DeltaConfig
import com.anantyan.wavault.core.nativeengine.DeltaStatus
import com.anantyan.wavault.core.nativeengine.MessageAnchor
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.TimeZone

@HiltWorker
class ChatImportWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val chatRoomDao: ChatRoomDao,
    private val chatMessageDao: ChatMessageDao,
    private val archiveImportDataSource: ArchiveImportDataSource,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val stagingDirPath = inputData.getString(KEY_STAGING_DIR)
        val primaryFilePath = inputData.getString(KEY_PRIMARY_FILE_PATH)
        val displayTitle = inputData.getString(KEY_DISPLAY_TITLE) ?: ChatImportEnqueuer.FALLBACK_TITLE

        if (stagingDirPath.isNullOrBlank() || primaryFilePath.isNullOrBlank()) {
            return@withContext Result.failure(
                workDataOf(
                    ImportWorkKeys.KEY_STATE to ImportState.FAILED.name,
                    ImportWorkKeys.KEY_ERROR_MESSAGE to "Missing staged import parameters.",
                ),
            )
        }

        val stagingDir = File(stagingDirPath)
        val primaryFile = File(primaryFilePath)
        val isZip = primaryFile.extension.equals("zip", ignoreCase = true)
        val zoneId = TimeZone.getDefault().id
        var createdRoomId: Long? = null
        var roomMediaDir: File? = null
        var importCommitted = false
        var lastProgressEmitMs = 0L

        suspend fun emitParsingProgress(roomId: Long, savedMessages: Int, force: Boolean = false) {
            val now = System.currentTimeMillis()
            if (!force && now - lastProgressEmitMs < PROGRESS_THROTTLE_MS) return
            lastProgressEmitMs = now
            setProgress(
                workDataOf(
                    ImportWorkKeys.KEY_STATE to ImportState.PARSING.name,
                    ImportWorkKeys.KEY_ROOM_ID to roomId,
                    ImportWorkKeys.KEY_SAVED_MESSAGES to savedMessages,
                ),
            )
        }

        try {
            ensureNotificationChannel()
            runCatching { setForeground(createForegroundInfo("Preparing archive...")) }

            // Extract only the primary transcript first so Delta Replace can skip full decompression.
            val probeTxtFile = if (isZip) {
                runCatching { setForeground(createForegroundInfo("Checking archive...")) }
                val probeDir = File(stagingDir, "probe")
                archiveImportDataSource.extractTranscriptOnly(primaryFile, probeDir)
            } else {
                primaryFile
            }

            val effectiveTitle = if (displayTitle == ChatImportEnqueuer.FALLBACK_TITLE) {
                val fromTranscript = ChatImportEnqueuer.deriveRoomTitle(probeTxtFile.nameWithoutExtension)
                if (fromTranscript != ChatImportEnqueuer.FALLBACK_TITLE) fromTranscript else displayTitle
            } else {
                displayTitle
            }

            val existingMatches = selectRoomsToReplace(
                allRooms = chatRoomDao.getAll(),
                newRoomId = -1L,
                effectiveTitle = effectiveTitle,
            )

            // Delta Fast Path: verify head/tail anchors + media count in Rust and skip unchanged rows/media.
            if (existingMatches.isNotEmpty()) {
                val targetRoom = existingMatches.first()
                val staleDuplicateRooms = existingMatches.drop(1)
                val firstMsg = chatMessageDao.getFirstMessage(targetRoom.id)
                val tailDesc = chatMessageDao.getLastMessages(targetRoom.id, DELTA_TAIL_ANCHOR_COUNT)
                val existingMediaCount = chatMessageDao.countMediaMessages(targetRoom.id)

                if (firstMsg != null &&
                    tailDesc.isNotEmpty() &&
                    targetRoom.messageCount == tailDesc.first().sequenceIndex + 1
                ) {
                    val existingRootDir = File(applicationContext.filesDir, "chats/${targetRoom.id}")
                    val existingMediaDir = targetRoom.mediaDirPath
                        ?.takeIf { it.isNotBlank() }
                        ?.let(::File)
                        ?.takeIf { it.isDirectory }
                        ?: existingRootDir

                    val deltaConfig = DeltaConfig(
                        existingMessageCount = targetRoom.messageCount,
                        existingMediaMessageCount = existingMediaCount,
                        firstMessage = firstMsg.toAnchor(),
                        tailMessages = tailDesc.map { it.toAnchor() },
                    )
                    val probe = archiveImportDataSource.probeDelta(
                        transcriptFile = probeTxtFile,
                        mediaDir = existingMediaDir,
                        zoneId = zoneId,
                        config = deltaConfig,
                    )

                    if (probe.status == DeltaStatus.UP_TO_DATE) {
                        val protectedDirs = setOfNotNull(
                            runCatching { existingRootDir.canonicalPath }.getOrNull(),
                            runCatching { existingMediaDir.canonicalPath }.getOrNull(),
                        )
                        if (staleDuplicateRooms.isNotEmpty()) {
                            withContext(NonCancellable) {
                                for (oldRoom in staleDuplicateRooms) {
                                    chatRoomDao.deleteById(oldRoom.id)
                                }
                                scheduleAsyncMediaCleanup(staleDuplicateRooms, protectedDirs)
                            }
                        }
                        return@withContext Result.success(
                            workDataOf(
                                ImportWorkKeys.KEY_STATE to ImportState.COMPLETED.name,
                                ImportWorkKeys.KEY_ROOM_ID to targetRoom.id,
                                ImportWorkKeys.KEY_PROCESSED_LINES to probe.processedLines,
                                ImportWorkKeys.KEY_SAVED_MESSAGES to probe.totalMessages,
                            ),
                        )
                    }

                    if (probe.status == DeltaStatus.COMPATIBLE) {
                        setProgress(
                            workDataOf(
                                ImportWorkKeys.KEY_STATE to ImportState.EXTRACTING.name,
                                ImportWorkKeys.KEY_ROOM_ID to targetRoom.id,
                            ),
                        )
                        existingRootDir.mkdirs()
                        val (parseFile, effectiveMediaDir) = if (isZip) {
                            runCatching { setForeground(createForegroundInfo("Updating archive...")) }
                            val extracted = archiveImportDataSource.extractZipIncremental(
                                primaryFile,
                                existingRootDir,
                            )
                            extracted.chatTxtFile to (extracted.chatTxtFile.parentFile ?: existingRootDir)
                        } else {
                            copySiblingFiles(stagingDir, primaryFile, existingRootDir, skipSameSize = true)
                            primaryFile to existingRootDir
                        }

                        setProgress(
                            workDataOf(
                                ImportWorkKeys.KEY_STATE to ImportState.PARSING.name,
                                ImportWorkKeys.KEY_ROOM_ID to targetRoom.id,
                            ),
                        )
                        runCatching { setForeground(createForegroundInfo("Updating messages...")) }

                        var savedMessages = targetRoom.messageCount
                        val summary = archiveImportDataSource.parseTranscriptFrom(
                            transcriptFile = parseFile,
                            mediaDir = effectiveMediaDir,
                            zoneId = zoneId,
                            skipMessages = targetRoom.messageCount,
                            batchSize = ArchiveImportDataSource.DEFAULT_BATCH_SIZE,
                        ) { batch ->
                            val entities = batch.map { msg ->
                                ChatMessageEntity(
                                    roomId = targetRoom.id,
                                    sequenceIndex = msg.sequenceIndex,
                                    timestampRaw = msg.timestampRaw,
                                    timestampEpoch = msg.timestampEpoch,
                                    sender = msg.sender,
                                    content = msg.content,
                                    mediaRelativePath = msg.mediaRelativePath,
                                    mediaType = msg.mediaType,
                                )
                            }
                            chatMessageDao.insertBatch(entities)
                            savedMessages += entities.size
                            emitParsingProgress(targetRoom.id, savedMessages)
                        }
                        emitParsingProgress(targetRoom.id, summary.parsedMessages, force = true)

                        val protectedDirs = setOfNotNull(
                            runCatching { existingRootDir.canonicalPath }.getOrNull(),
                            runCatching { effectiveMediaDir.canonicalPath }.getOrNull(),
                        )
                        withContext(NonCancellable) {
                            chatRoomDao.finalizeImportAndReplace(
                                newRoomId = targetRoom.id,
                                title = effectiveTitle,
                                messageCount = summary.parsedMessages,
                                lastMessagePreview = summary.lastMessagePreview,
                                lastMessageEpoch = summary.lastMessageEpoch,
                                mediaDirPath = effectiveMediaDir.absolutePath,
                                mySenderName = null,
                                replacedRoomIds = staleDuplicateRooms.map { it.id },
                            )
                            importCommitted = true
                            scheduleAsyncMediaCleanup(staleDuplicateRooms, protectedDirs)
                        }

                        return@withContext Result.success(
                            workDataOf(
                                ImportWorkKeys.KEY_STATE to ImportState.COMPLETED.name,
                                ImportWorkKeys.KEY_ROOM_ID to targetRoom.id,
                                ImportWorkKeys.KEY_PROCESSED_LINES to summary.processedLines,
                                ImportWorkKeys.KEY_SAVED_MESSAGES to summary.parsedMessages,
                            ),
                        )
                    }
                }
            }

            // Full Import / Safe Fallback Full Replace Path.
            val roomId = chatRoomDao.insert(
                ChatRoomEntity(
                    title = effectiveTitle,
                    createdAtEpoch = System.currentTimeMillis(),
                ),
            )
            createdRoomId = roomId

            val destMediaDir = File(applicationContext.filesDir, "chats/$roomId").apply { mkdirs() }
            roomMediaDir = destMediaDir

            setProgress(
                workDataOf(
                    ImportWorkKeys.KEY_STATE to ImportState.EXTRACTING.name,
                    ImportWorkKeys.KEY_ROOM_ID to roomId,
                ),
            )

            val (chatTxtFile, effectiveMediaDir) = if (isZip) {
                runCatching { setForeground(createForegroundInfo("Extracting archive...")) }
                val extracted = archiveImportDataSource.extractZip(primaryFile, destMediaDir)
                extracted.chatTxtFile to (extracted.chatTxtFile.parentFile ?: destMediaDir)
            } else {
                copySiblingFiles(stagingDir, primaryFile, destMediaDir, skipSameSize = false)
                primaryFile to destMediaDir
            }

            setProgress(
                workDataOf(
                    ImportWorkKeys.KEY_STATE to ImportState.PARSING.name,
                    ImportWorkKeys.KEY_ROOM_ID to roomId,
                ),
            )
            runCatching { setForeground(createForegroundInfo("Importing messages...")) }

            var savedMessages = 0
            val summary = archiveImportDataSource.parseTranscript(
                transcriptFile = chatTxtFile,
                mediaDir = effectiveMediaDir,
                zoneId = zoneId,
                batchSize = ArchiveImportDataSource.DEFAULT_BATCH_SIZE,
            ) { batch ->
                val entities = batch.map { msg ->
                    ChatMessageEntity(
                        roomId = roomId,
                        sequenceIndex = msg.sequenceIndex,
                        timestampRaw = msg.timestampRaw,
                        timestampEpoch = msg.timestampEpoch,
                        sender = msg.sender,
                        content = msg.content,
                        mediaRelativePath = msg.mediaRelativePath,
                        mediaType = msg.mediaType,
                    )
                }
                chatMessageDao.insertBatch(entities)
                savedMessages += entities.size
                emitParsingProgress(roomId, savedMessages)
            }
            emitParsingProgress(roomId, summary.parsedMessages, force = true)

            if (summary.parsedMessages == 0) {
                throw IllegalStateException("No valid WhatsApp messages found in selected file.")
            }

            val roomsToReplace = selectRoomsToReplace(
                allRooms = chatRoomDao.getAll(),
                newRoomId = roomId,
                effectiveTitle = effectiveTitle,
            )
            val preservedMySenderName = roomsToReplace.firstNotNullOfOrNull { it.mySenderName }

            withContext(NonCancellable) {
                chatRoomDao.finalizeImportAndReplace(
                    newRoomId = roomId,
                    title = effectiveTitle,
                    messageCount = summary.parsedMessages,
                    lastMessagePreview = summary.lastMessagePreview,
                    lastMessageEpoch = summary.lastMessageEpoch,
                    mediaDirPath = effectiveMediaDir.absolutePath,
                    mySenderName = preservedMySenderName,
                    replacedRoomIds = roomsToReplace.map { it.id },
                )
                importCommitted = true
                val protectedDirs = setOfNotNull(
                    runCatching { destMediaDir.canonicalPath }.getOrNull(),
                    runCatching { effectiveMediaDir.canonicalPath }.getOrNull(),
                )
                scheduleAsyncMediaCleanup(roomsToReplace, protectedDirs)
            }

            Result.success(
                workDataOf(
                    ImportWorkKeys.KEY_STATE to ImportState.COMPLETED.name,
                    ImportWorkKeys.KEY_ROOM_ID to roomId,
                    ImportWorkKeys.KEY_PROCESSED_LINES to summary.processedLines,
                    ImportWorkKeys.KEY_SAVED_MESSAGES to summary.parsedMessages,
                ),
            )
        } catch (t: Throwable) {
            if (!importCommitted) {
                withContext(NonCancellable) {
                    createdRoomId?.let { id -> runCatching { chatRoomDao.deleteById(id) } }
                    roomMediaDir?.let { dir -> runCatching { dir.deleteRecursively() } }
                }
            }
            Result.failure(
                workDataOf(
                    ImportWorkKeys.KEY_STATE to ImportState.FAILED.name,
                    ImportWorkKeys.KEY_ERROR_MESSAGE to (t.message ?: "Chat import failed."),
                ),
            )
        } finally {
            withContext(NonCancellable) {
                runCatching { stagingDir.deleteRecursively() }
            }
        }
    }

    private fun copySiblingFiles(
        stagingDir: File,
        primaryFile: File,
        destDir: File,
        skipSameSize: Boolean,
    ) {
        stagingDir.listFiles()?.forEach { file ->
            if (file.isFile && file.absolutePath != primaryFile.absolutePath) {
                val target = File(destDir, file.name)
                if (skipSameSize && target.isFile && target.length() == file.length()) {
                    return@forEach
                }
                file.copyTo(target, overwrite = true)
            }
        }
    }

    private fun scheduleAsyncMediaCleanup(
        rooms: List<ChatRoomEntity>,
        protectedDirs: Set<String>,
    ) {
        if (rooms.isEmpty()) return
        // shortcut: best-effort async disk cleanup; upgrade to a WorkManager cleanup job if orphan folders accumulate on abrupt process kills
        cleanupScope.launch {
            for (oldRoom in rooms) {
                deleteReplacedMediaDir(oldRoom, protectedDirs)
            }
        }
    }

    private fun ChatMessageEntity.toAnchor(): MessageAnchor = MessageAnchor(
        sequenceIndex = sequenceIndex,
        timestampEpoch = timestampEpoch,
        sender = sender,
        content = content,
        mediaRelativePath = mediaRelativePath,
        mediaType = mediaType,
    )

    private fun deleteReplacedMediaDir(oldRoom: ChatRoomEntity, protectedDirs: Set<String>) {
        val canonicalFiles = runCatching { applicationContext.filesDir.canonicalFile }.getOrNull() ?: return
        val allowedPrefix = canonicalFiles.path + File.separator
        val fallbackDir = File(applicationContext.filesDir, "chats/${oldRoom.id}")
        val candidates = listOfNotNull(
            oldRoom.mediaDirPath?.takeIf { it.isNotBlank() }?.let(::File),
            fallbackDir,
        )
        for (dir in candidates) {
            val canonical = runCatching { dir.canonicalFile }.getOrNull() ?: continue
            if (!canonical.path.startsWith(allowedPrefix)) continue
            if (canonical.path in protectedDirs) continue
            if (canonical.exists()) {
                runCatching { canonical.deleteRecursively() }
            }
        }
    }

    private fun ensureNotificationChannel() {
        val manager = applicationContext.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Archive Import",
                NotificationManager.IMPORTANCE_LOW,
            )
            manager.createNotificationChannel(channel)
        }
    }

    private fun createForegroundInfo(statusText: String): ForegroundInfo {
        val launchIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("WaVault")
            .setContentText(statusText)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    companion object {
        const val KEY_STAGING_DIR = "staging_dir"
        const val KEY_PRIMARY_FILE_PATH = "primary_file_path"
        const val KEY_DISPLAY_TITLE = "display_title"

        private const val CHANNEL_ID = "wavault_import"
        private const val NOTIFICATION_ID = 1001
        private const val DELTA_TAIL_ANCHOR_COUNT = 5
        private const val PROGRESS_THROTTLE_MS = 250L
        private val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        internal fun selectRoomsToReplace(
            allRooms: List<ChatRoomEntity>,
            newRoomId: Long,
            effectiveTitle: String,
        ): List<ChatRoomEntity> {
            val targetKey = ChatImportEnqueuer.canonicalTitleKey(effectiveTitle) ?: return emptyList()
            return allRooms
                .filter { room ->
                    room.id != newRoomId &&
                        ChatImportEnqueuer.canonicalTitleKey(room.title) == targetKey
                }
                .sortedWith(
                    compareByDescending<ChatRoomEntity> { it.lastMessageEpoch }
                        .thenByDescending { it.createdAtEpoch },
                )
        }
    }
}
