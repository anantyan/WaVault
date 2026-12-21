package com.anantyan.wavault.importer

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.work.Operation
import androidx.work.WorkManager
import androidx.work.WorkRequest
import com.anantyan.wavault.core.database.entity.ChatRoomEntity
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File

class ImportPipelineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val validator = ImportUriValidator()

    @Test
    fun validator_acceptsContentUriAndRejectsFileAndOtherSchemes() {
        val contentUri = mockk<Uri> { every { scheme } returns "content" }
        val fileUri = mockk<Uri> { every { scheme } returns "file" }
        val httpUri = mockk<Uri> { every { scheme } returns "https" }
        val nullSchemeUri = mockk<Uri> { every { scheme } returns null }

        assertTrue(validator.isValidContentUri(contentUri))
        assertFalse(validator.isValidContentUri(fileUri))
        assertFalse(validator.isValidContentUri(httpUri))
        assertFalse(validator.isValidContentUri(nullSchemeUri))
        assertFalse(validator.isValidContentUri(null))
    }

    @Test(expected = SecurityException::class)
    fun validator_requireContentUriThrowsOnFileScheme() {
        val fileUri = mockk<Uri> { every { scheme } returns "file" }
        validator.requireContentUri(fileUri)
    }

    @Test
    fun validator_sanitizeFileNameRemovesTraversalAndSeparators() {
        assertEquals("passwd", validator.sanitizeFileName("../../etc/passwd", "fallback.txt"))
        assertEquals("evil.txt", validator.sanitizeFileName("..\\evil.txt", "fallback.txt"))
        assertEquals("fallback.txt", validator.sanitizeFileName("..", "fallback.txt"))
        assertEquals("WhatsApp Chat.zip", validator.sanitizeFileName("WhatsApp Chat.zip", "fallback.zip"))
    }

    @Test
    fun enqueuer_rejectsFileUriWithoutCallingWorkManager() = runTest {
        val filesDir = tempFolder.newFolder("files")
        val context = mockk<Context> {
            every { this@mockk.filesDir } returns filesDir
        }
        val workManager = mockk<WorkManager>(relaxed = true)
        val enqueuer = ChatImportEnqueuer(context, workManager, validator)
        val fileUri = mockk<Uri> { every { scheme } returns "file" }

        val result = enqueuer.enqueue(listOf(fileUri))

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is SecurityException)
        verify(exactly = 0) { workManager.enqueue(any<WorkRequest>()) }
    }

    @Test
    fun enqueuer_rejectsEmptyList() = runTest {
        val context = mockk<Context>()
        val workManager = mockk<WorkManager>(relaxed = true)
        val enqueuer = ChatImportEnqueuer(context, workManager, validator)

        val result = enqueuer.enqueue(emptyList())

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
        verify(exactly = 0) { workManager.enqueue(any<WorkRequest>()) }
    }

    @Test
    fun enqueuer_copiesContentUriToStagingAndEnqueuesWorker() = runTest {
        val filesDir = tempFolder.newFolder("files_valid")
        val contentUri = mockk<Uri> { every { scheme } returns "content" }
        val resolver = mockk<ContentResolver> {
            every { query(contentUri, any(), null, null, null) } returns null
            every { getType(contentUri) } returns "text/plain"
            every { openInputStream(contentUri) } returns ByteArrayInputStream(
                "25/12/2024, 10:00 - Alice: Hi".toByteArray(),
            )
        }
        val context = mockk<Context> {
            every { this@mockk.filesDir } returns filesDir
            every { contentResolver } returns resolver
        }
        val workManager = mockk<WorkManager> {
            every { enqueue(any<WorkRequest>()) } returns mockk<Operation>()
        }
        val enqueuer = ChatImportEnqueuer(context, workManager, validator)

        val result = enqueuer.enqueue(listOf(contentUri))

        assertTrue("Expected enqueue success, got: ${result.exceptionOrNull()}", result.isSuccess)
        verify(exactly = 1) { workManager.enqueue(any<WorkRequest>()) }

        val importsDir = File(filesDir, "imports")
        val stagedDirs = importsDir.listFiles()?.toList().orEmpty()
        assertEquals(1, stagedDirs.size)
        val stagedFiles = stagedDirs.first().listFiles()?.toList().orEmpty()
        assertEquals(1, stagedFiles.size)
        assertEquals("import_0.txt", stagedFiles.first().name)
    }

    @Test
    fun enqueuer_cleansUpStagingDirWhenStreamFails() = runTest {
        val filesDir = tempFolder.newFolder("files_fail")
        val contentUri = mockk<Uri> { every { scheme } returns "content" }
        val resolver = mockk<ContentResolver> {
            every { query(contentUri, any(), null, null, null) } returns null
            every { getType(contentUri) } returns "application/zip"
            every { openInputStream(contentUri) } returns null
        }
        val context = mockk<Context> {
            every { this@mockk.filesDir } returns filesDir
            every { contentResolver } returns resolver
        }
        val workManager = mockk<WorkManager>(relaxed = true)
        val enqueuer = ChatImportEnqueuer(context, workManager, validator)

        val result = enqueuer.enqueue(listOf(contentUri))

        assertTrue(result.isFailure)
        verify(exactly = 0) { workManager.enqueue(any<WorkRequest>()) }
        val importsDir = File(filesDir, "imports")
        assertTrue(importsDir.listFiles()?.isEmpty() ?: true)
    }

    @Test
    fun deriveRoomTitle_stripsPrefixesAndCopySuffixesButPreservesYearsAndFallbacks() {
        assertEquals("Budi", ChatImportEnqueuer.deriveRoomTitle("Chat WhatsApp dengan Budi"))
        assertEquals("Budi", ChatImportEnqueuer.deriveRoomTitle("chat whatsapp dengan Budi (1)"))
        assertEquals("Budi", ChatImportEnqueuer.deriveRoomTitle("WhatsApp Chat with Budi (2)"))
        assertEquals("Tim Proyek", ChatImportEnqueuer.deriveRoomTitle("WhatsApp Chat - Tim Proyek - copy (1)"))
        assertEquals("Reuni (2025)", ChatImportEnqueuer.deriveRoomTitle("WhatsApp Chat with Reuni (2025)"))
        assertEquals(ChatImportEnqueuer.FALLBACK_TITLE, ChatImportEnqueuer.deriveRoomTitle("_chat"))
        assertEquals(ChatImportEnqueuer.FALLBACK_TITLE, ChatImportEnqueuer.deriveRoomTitle("import_0"))
        assertEquals(ChatImportEnqueuer.FALLBACK_TITLE, ChatImportEnqueuer.deriveRoomTitle("   "))
    }

    @Test
    fun canonicalTitleKey_normalizesCaseAndWhitespaceAndIgnoresFallback() {
        assertEquals("tim proyek", ChatImportEnqueuer.canonicalTitleKey("  Tim   Proyek "))
        assertEquals("tim proyek", ChatImportEnqueuer.canonicalTitleKey("TIM PROYEK"))
        assertEquals(null, ChatImportEnqueuer.canonicalTitleKey("Imported Chat"))
        assertEquals(null, ChatImportEnqueuer.canonicalTitleKey("   "))
    }

    @Test
    fun selectRoomsToReplace_matchesTitleOrdersNewestFirstAndSkipsFallback() {
        val rooms = listOf(
            ChatRoomEntity(id = 1L, title = "Budi", mySenderName = "Lama", lastMessageEpoch = 100L, createdAtEpoch = 10L),
            ChatRoomEntity(id = 2L, title = "  budi ", mySenderName = "Arya", lastMessageEpoch = 500L, createdAtEpoch = 20L),
            ChatRoomEntity(id = 3L, title = "Budi", mySenderName = null, lastMessageEpoch = 900L, createdAtEpoch = 30L),
            ChatRoomEntity(id = 4L, title = "Dilla", mySenderName = "Arya", lastMessageEpoch = 950L, createdAtEpoch = 40L),
            ChatRoomEntity(id = 5L, title = "Imported Chat", mySenderName = "X", lastMessageEpoch = 999L, createdAtEpoch = 50L),
        )

        val matched = ChatImportWorker.selectRoomsToReplace(rooms, newRoomId = 3L, effectiveTitle = "Budi")
        assertEquals(listOf(2L, 1L), matched.map { it.id })
        assertEquals("Arya", matched.firstNotNullOfOrNull { it.mySenderName })

        val skippedFallback = ChatImportWorker.selectRoomsToReplace(
            rooms,
            newRoomId = 9L,
            effectiveTitle = ChatImportEnqueuer.FALLBACK_TITLE,
        )
        assertTrue(skippedFallback.isEmpty())
    }
}
