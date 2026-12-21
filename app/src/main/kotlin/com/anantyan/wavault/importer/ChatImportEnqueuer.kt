package com.anantyan.wavault.importer

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.anantyan.wavault.core.model.ImportWorkKeys
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ChatImportEnqueuer @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val workManager: WorkManager,
    private val uriValidator: ImportUriValidator,
) {
    suspend fun enqueue(uris: List<Uri>): Result<UUID> = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("No files selected for import."))
        }

        val validatedUris = try {
            uris.map { uriValidator.requireContentUri(it) }
        } catch (e: SecurityException) {
            return@withContext Result.failure(e)
        }

        val stagingDir = File(context.filesDir, "imports/${UUID.randomUUID()}")
        try {
            stagingDir.mkdirs()
            val stagedFiles = validatedUris.mapIndexed { index, uri ->
                copyUriToStaging(uri = uri, stagingDir = stagingDir, index = index)
            }

            val primaryFile = stagedFiles.firstOrNull { it.extension.equals("zip", ignoreCase = true) }
                ?: stagedFiles.firstOrNull { it.extension.equals("txt", ignoreCase = true) }
                ?: throw IllegalArgumentException("Unsupported archive. Select a WhatsApp .zip or .txt file.")

            val title = deriveRoomTitle(primaryFile.nameWithoutExtension)
            val request = OneTimeWorkRequestBuilder<ChatImportWorker>()
                .addTag(ImportWorkKeys.WORK_TAG)
                .setInputData(
                    workDataOf(
                        ChatImportWorker.KEY_STAGING_DIR to stagingDir.absolutePath,
                        ChatImportWorker.KEY_PRIMARY_FILE_PATH to primaryFile.absolutePath,
                        ChatImportWorker.KEY_DISPLAY_TITLE to title,
                    ),
                )
                .build()

            workManager.enqueue(request)
            Result.success(request.id)
        } catch (t: Throwable) {
            stagingDir.deleteRecursively()
            Result.failure(t)
        }
    }

    private fun copyUriToStaging(uri: Uri, stagingDir: File, index: Int): File {
        val resolver = context.contentResolver
        val displayName = queryDisplayName(uri)
        val mimeType = resolver.getType(uri).orEmpty().lowercase(Locale.ENGLISH)
        val fallbackExt = when {
            mimeType.contains("zip") -> "zip"
            mimeType.startsWith("text/") -> "txt"
            else -> "bin"
        }
        val safeName = uriValidator.sanitizeFileName(displayName, fallback = "import_$index.$fallbackExt")
        var destFile = File(stagingDir, safeName)
        if (destFile.exists()) {
            destFile = File(stagingDir, "${index}_$safeName")
        }

        val input = resolver.openInputStream(uri)
            ?: throw IllegalStateException("Cannot open stream for URI: $uri")
        input.use { stream ->
            FileOutputStream(destFile).use { output ->
                stream.copyTo(output)
            }
        }
        return destFile
    }

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor ->
            val column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (column >= 0 && cursor.moveToFirst()) cursor.getString(column) else null
        }
    }.getOrNull()

    companion object {
        const val FALLBACK_TITLE = "Imported Chat"

        private val EXPORT_PREFIX_REGEX = Regex(
            pattern = "^(?:whatsapp\\s+chat\\s+(?:with|-)|chat\\s+whatsapp\\s+(?:dengan|-))\\s*",
            option = RegexOption.IGNORE_CASE,
        )
        private val COPY_SUFFIX_REGEX = Regex(
            pattern = "(?:\\s*\\([1-9]\\d?\\)|\\s*-\\s*copy(?:\\s*\\([1-9]\\d?\\))?)+$",
            option = RegexOption.IGNORE_CASE,
        )
        private val WHITESPACE_REGEX = Regex("\\s+")
        private val FALLBACK_STEM_REGEX = Regex("^import_\\d+$", RegexOption.IGNORE_CASE)

        internal fun deriveRoomTitle(rawStem: String): String {
            val withoutPrefix = rawStem.replace(EXPORT_PREFIX_REGEX, "")
            val withoutCopySuffix = withoutPrefix.replace(COPY_SUFFIX_REGEX, "")
            val cleaned = withoutCopySuffix.replace(WHITESPACE_REGEX, " ").trim()
            return if (
                cleaned.isEmpty() ||
                cleaned.equals("_chat", ignoreCase = true) ||
                FALLBACK_STEM_REGEX.matches(cleaned)
            ) {
                FALLBACK_TITLE
            } else {
                cleaned
            }
        }

        internal fun canonicalTitleKey(title: String): String? {
            val normalized = title.replace(WHITESPACE_REGEX, " ").trim().lowercase(Locale.ROOT)
            if (normalized.isEmpty() || normalized == FALLBACK_TITLE.lowercase(Locale.ROOT)) {
                return null
            }
            return normalized
        }
    }
}
