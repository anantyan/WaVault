package com.anantyan.wavault.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageContentFormatterTest {

    @Test
    fun format_stripsIndonesianAndEnglishEditedMarkersCleanly() {
        val idEdited = MessageContentFormatter.format("Pap yang <Pesan ini diedit>")
        assertEquals("Pap yang", idEdited.displayText)
        assertTrue(idEdited.isEdited)
        assertEquals("Diedit", idEdited.editedLabel)
        assertNull(idEdited.placeholderType)

        val idShortEdited = MessageContentFormatter.format("Halo\n<pesan diedit>")
        assertEquals("Halo", idShortEdited.displayText)
        assertTrue(idShortEdited.isEdited)
        assertEquals("Diedit", idShortEdited.editedLabel)

        val enEdited = MessageContentFormatter.format("Meet at 7 <This message was edited>")
        assertEquals("Meet at 7", enEdited.displayText)
        assertTrue(enEdited.isEdited)
        assertEquals("Edited", enEdited.editedLabel)
        assertNull(enEdited.placeholderType)
    }

    @Test
    fun format_stripsAttachmentMarkerAndPreservesEditedCaption() {
        val imageWithEditedCaption = MessageContentFormatter.format(
            rawContent = "IMG-20250101-WA0001.jpg (file attached)\nLiburan seru <Pesan ini diedit>",
            mediaType = MediaType.IMAGE,
        )
        assertEquals("Liburan seru", imageWithEditedCaption.displayText)
        assertTrue(imageWithEditedCaption.isEdited)
        assertEquals("Diedit", imageWithEditedCaption.editedLabel)
        assertNull(imageWithEditedCaption.placeholderType)

        val markerOnlyIos = MessageContentFormatter.format(
            rawContent = "\u200E<attached: PTT-001.opus>",
            mediaType = MediaType.AUDIO,
        )
        assertEquals("", markerOnlyIos.displayText)
        assertFalse(markerOnlyIos.isEdited)
        assertNull(markerOnlyIos.placeholderType)
    }

    @Test
    fun format_classifiesEmptyNullMediaOmittedAndDeletedMessages() {
        val blank = MessageContentFormatter.format("  \u200E ")
        assertEquals(MessagePlaceholderType.EMPTY_OR_UNAVAILABLE, blank.placeholderType)
        assertEquals("Pesan kosong / media sekali lihat", blank.displayText)

        val literalNull = MessageContentFormatter.format("null")
        assertEquals(MessagePlaceholderType.VIEW_ONCE_OR_CALL, literalNull.placeholderType)
        assertEquals("Media sekali lihat atau panggilan", literalNull.displayText)

        val omittedId = MessageContentFormatter.format("<Media tidak disertakan>")
        assertEquals(MessagePlaceholderType.MEDIA_OMITTED, omittedId.placeholderType)
        assertEquals("Media tidak disertakan", omittedId.displayText)
        assertTrue(omittedId.hasOmittedMedia)

        val omittedEn = MessageContentFormatter.format("<media omitted>")
        assertEquals(MessagePlaceholderType.MEDIA_OMITTED, omittedEn.placeholderType)
        assertEquals("Media tidak disertakan", omittedEn.displayText)
        assertTrue(omittedEn.hasOmittedMedia)

        val deletedId = MessageContentFormatter.format("Pesan ini dihapus")
        assertEquals(MessagePlaceholderType.DELETED, deletedId.placeholderType)
        assertEquals("Pesan ini dihapus", deletedId.displayText)

        val deletedSelf = MessageContentFormatter.format("<Anda menghapus pesan ini>")
        assertEquals(MessagePlaceholderType.DELETED, deletedSelf.placeholderType)
        assertEquals("Anda menghapus pesan ini", deletedSelf.displayText)

        val deletedEn = MessageContentFormatter.format("This message was deleted")
        assertEquals(MessagePlaceholderType.DELETED, deletedEn.placeholderType)
        assertEquals("This message was deleted", deletedEn.displayText)

        val deletedYou = MessageContentFormatter.format("[You deleted this message]")
        assertEquals(MessagePlaceholderType.DELETED, deletedYou.placeholderType)
        assertEquals("You deleted this message", deletedYou.displayText)
    }

    @Test
    fun format_separatesOmittedMediaBannerFromCaptionText() {
        val multilineCaption = MessageContentFormatter.format("<Media tidak disertakan>\nbukannya jam 11 beib\uD83D\uDE2D")
        assertTrue(multilineCaption.hasOmittedMedia)
        assertNull(multilineCaption.placeholderType)
        assertEquals("bukannya jam 11 beib\uD83D\uDE2D", multilineCaption.displayText)

        val inlineCaption = MessageContentFormatter.format("<Media tidak disertakan> ini buka jam 9")
        assertTrue(inlineCaption.hasOmittedMedia)
        assertNull(inlineCaption.placeholderType)
        assertEquals("ini buka jam 9", inlineCaption.displayText)

        val editedCaption = MessageContentFormatter.format("<Media omitted>\nCheck link <This message was edited>")
        assertTrue(editedCaption.hasOmittedMedia)
        assertTrue(editedCaption.isEdited)
        assertEquals("Edited", editedCaption.editedLabel)
        assertNull(editedCaption.placeholderType)
        assertEquals("Check link", editedCaption.displayText)

        val iosSpecificOmitted = MessageContentFormatter.format("image omitted\nFoto liburan")
        assertTrue(iosSpecificOmitted.hasOmittedMedia)
        assertNull(iosSpecificOmitted.placeholderType)
        assertEquals("Foto liburan", iosSpecificOmitted.displayText)

        val normalProseMention = MessageContentFormatter.format("Tadi media tidak disertakan di email")
        assertFalse(normalProseMention.hasOmittedMedia)
        assertNull(normalProseMention.placeholderType)
        assertEquals("Tadi media tidak disertakan di email", normalProseMention.displayText)
    }

    @Test
    fun format_preservesNormalTextUntouched() {
        val normal = MessageContentFormatter.format("  Besok ketemu jam 09:00 ya  ")
        assertEquals("Besok ketemu jam 09:00 ya", normal.displayText)
        assertFalse(normal.isEdited)
        assertNull(normal.editedLabel)
        assertNull(normal.placeholderType)
    }
}
