package com.anantyan.wavault.core.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class SafeZipExtractorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val extractor = SafeZipExtractor()

    private fun buildZipBytes(entries: List<Pair<String, String>>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            for ((name, body) in entries) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(body.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }

    @Test
    fun extract_validZipSelectsPrimaryChatAndExtractsMedia() {
        val destDir = tempFolder.newFolder("vault_room")
        val zipBytes = buildZipBytes(
            listOf(
                "__MACOSX/._chat.txt" to "apple metadata",
                "_chat.txt" to "[25/12/24, 10:00:00] Alice: Hello",
                "notes.txt" to "secondary text file",
                "IMG-001.jpg" to "fake-jpeg-bytes",
            ),
        )

        val result = extractor.extract(ByteArrayInputStream(zipBytes), destDir)

        assertEquals("_chat.txt", result.chatTxtFile.name)
        assertTrue(result.chatTxtFile.exists())
        assertEquals(2, result.mediaFiles.size)
        assertTrue(result.mediaFiles.any { it.name == "IMG-001.jpg" && it.exists() })
        assertFalse(File(destDir, "__MACOSX/._chat.txt").exists())
    }

    @Test
    fun extract_rejectsParentTraversalZipSlipWithoutWritingOutsideDestDir() {
        val parentDir = tempFolder.newFolder("sandbox")
        val destDir = File(parentDir, "extracted").apply { mkdirs() }
        val evilTarget = File(parentDir, "evil_pwned.txt")

        val maliciousZip = buildZipBytes(
            listOf(
                "../evil_pwned.txt" to "malicious payload",
            ),
        )

        var thrown: SecurityException? = null
        try {
            extractor.extract(ByteArrayInputStream(maliciousZip), destDir)
        } catch (e: SecurityException) {
            thrown = e
        }

        assertTrue("Expected SecurityException for Zip Slip entry", thrown != null)
        assertFalse("File must never be written outside destDir", evilTarget.exists())
    }

    @Test
    fun extract_rejectsNestedTraversalAndAbsolutePaths() {
        val parentDir = tempFolder.newFolder("sandbox_abs")
        val destDir = File(parentDir, "extracted").apply { mkdirs() }
        val escapedFile = File(parentDir, "escaped.txt")

        for (maliciousName in listOf("sub/../../escaped.txt", "/tmp/evil.txt", "\\\\evil\\share.txt")) {
            val maliciousZip = buildZipBytes(listOf(maliciousName to "bad"))
            var thrown: SecurityException? = null
            try {
                extractor.extract(ByteArrayInputStream(maliciousZip), destDir)
            } catch (e: SecurityException) {
                thrown = e
            }
            assertTrue("Expected SecurityException for '$maliciousName'", thrown != null)
            assertFalse(escapedFile.exists())
        }
    }
}
