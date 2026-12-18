package com.anantyan.wavault.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentFileSupportTest {

    @Test
    fun classifyMediaType_andMimeHelpers_coverSupportedFormats() {
        assertEquals(MediaType.DOCUMENT, DocumentFileSupport.classifyMediaType("report.PDF"))
        assertEquals(MediaType.DOCUMENT, DocumentFileSupport.classifyMediaType("notes.json"))
        assertEquals(MediaType.IMAGE, DocumentFileSupport.classifyMediaType("photo.jpg"))
        assertEquals(MediaType.STICKER, DocumentFileSupport.classifyMediaType("stk.webp"))
        assertEquals(MediaType.VIDEO, DocumentFileSupport.classifyMediaType("clip.mp4"))
        assertEquals(MediaType.AUDIO, DocumentFileSupport.classifyMediaType("ptt.opus"))
        assertEquals(MediaType.OTHER, DocumentFileSupport.classifyMediaType("archive.bin"))

        assertEquals("application/pdf", DocumentFileSupport.mimeTypeForFileName("Laporan.pdf"))
        assertEquals("PDF", DocumentFileSupport.extensionBadge("Laporan.pdf"))
        assertEquals("FILE", DocumentFileSupport.extensionBadge("README"))
        assertTrue(DocumentFileSupport.isPdf("contract.PDF"))
        assertTrue(DocumentFileSupport.isInlineTextPreviewable("log.txt"))
        assertTrue(DocumentFileSupport.isVCard("card.vcf"))
        assertFalse(DocumentFileSupport.isInlineTextPreviewable("card.vcf"))
        assertFalse(DocumentFileSupport.isInlineTextPreviewable("sheet.xlsx"))
        assertTrue(DocumentFileSupport.isApk("installer.apk"))
    }

    @Test
    fun sanitizeAttachmentFileName_neutralizesTraversalAndControlChars() {
        assertEquals("passwd", DocumentFileSupport.sanitizeAttachmentFileName("../../etc/passwd"))
        assertEquals("secret.pdf", DocumentFileSupport.sanitizeAttachmentFileName("..\\..\\secret.pdf"))
        assertEquals("document", DocumentFileSupport.sanitizeAttachmentFileName(".."))
        assertEquals("document", DocumentFileSupport.sanitizeAttachmentFileName("   \u0000\n  "))
        assertEquals("file_name_.txt", DocumentFileSupport.sanitizeAttachmentFileName("file:name*.txt"))
    }

    @Test
    fun formatFileSizeBytes_formatsIndonesianUnits() {
        assertEquals("0 B", DocumentFileSupport.formatFileSizeBytes(0L))
        assertEquals("512 B", DocumentFileSupport.formatFileSizeBytes(512L))
        assertEquals("1,5 KB", DocumentFileSupport.formatFileSizeBytes(1536L))
        assertEquals("2,0 MB", DocumentFileSupport.formatFileSizeBytes(2L * 1024L * 1024L))
    }
}
