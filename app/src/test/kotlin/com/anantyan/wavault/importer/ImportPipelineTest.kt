package com.anantyan.wavault.importer

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.work.Operation
import androidx.work.WorkManager
import androidx.work.WorkRequest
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
}
