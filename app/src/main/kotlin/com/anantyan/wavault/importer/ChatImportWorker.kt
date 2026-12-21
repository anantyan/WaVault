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
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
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
        val displayTitle = inputData.getString(KEY_DISPLAY_TITLE) ?: "Imported Chat"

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
        var createdRoomId: Long? = null
        var roomMediaDir: File? = null

        try {
            ensureNotificationChannel()
            runCatching { setForeground(createForegroundInfo("Preparing archive...")) }

            val roomId = chatRoomDao.insert(
                ChatRoomEntity(
                    title = displayTitle,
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

            val (chatTxtFile, effectiveMediaDir) = if (primaryFile.extension.equals("zip", ignoreCase = true)) {
                runCatching { setForeground(createForegroundInfo("Extracting archive...")) }
                val extracted = archiveImportDataSource.extractZip(primaryFile, destMediaDir)
                extracted.chatTxtFile to (extracted.chatTxtFile.parentFile ?: destMediaDir)
            } else {
                stagingDir.listFiles()?.forEach { file ->
                    if (file.isFile && file.absolutePath != primaryFile.absolutePath) {
                        file.copyTo(File(destMediaDir, file.name), overwrite = true)
                    }
                }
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
                zoneId = TimeZone.getDefault().id,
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
                setProgress(
                    workDataOf(
                        ImportWorkKeys.KEY_STATE to ImportState.PARSING.name,
                        ImportWorkKeys.KEY_ROOM_ID to roomId,
                        ImportWorkKeys.KEY_SAVED_MESSAGES to savedMessages,
                    ),
                )
            }

            if (summary.parsedMessages == 0) {
                throw IllegalStateException("No valid WhatsApp messages found in selected file.")
            }

            chatRoomDao.updateStats(
                roomId = roomId,
                messageCount = summary.parsedMessages,
                lastMessagePreview = summary.lastMessagePreview,
                lastMessageEpoch = summary.lastMessageEpoch,
                mediaDirPath = effectiveMediaDir.absolutePath,
            )

            Result.success(
                workDataOf(
                    ImportWorkKeys.KEY_STATE to ImportState.COMPLETED.name,
                    ImportWorkKeys.KEY_ROOM_ID to roomId,
                    ImportWorkKeys.KEY_PROCESSED_LINES to summary.processedLines,
                    ImportWorkKeys.KEY_SAVED_MESSAGES to summary.parsedMessages,
                ),
            )
        } catch (t: Throwable) {
            withContext(NonCancellable) {
                createdRoomId?.let { id -> runCatching { chatRoomDao.deleteById(id) } }
                roomMediaDir?.let { dir -> runCatching { dir.deleteRecursively() } }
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
    }
}
