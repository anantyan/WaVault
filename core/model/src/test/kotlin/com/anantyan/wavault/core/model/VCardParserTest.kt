package com.anantyan.wavault.core.model

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class VCardParserTest {

    @Test
    fun parse_parsesWhatsAppContactWithoutPhoto() {
        val raw = """
            BEGIN:VCARD
            VERSION:3.0
            N:;;;;
            FN:Tri Marlisa 26 Januari Wedding
            item1.TEL;waid=6283154955405:+62 831-5495-5405
            item1.X-ABLabel:Ponsel
            END:VCARD
        """.trimIndent()

        val contacts = VCardParser.parse(raw)
        assertEquals(1, contacts.size)
        val contact = contacts.single()
        assertEquals("Tri Marlisa 26 Januari Wedding", contact.fullName)
        assertEquals(1, contact.phones.size)
        assertEquals("+62 831-5495-5405", contact.phones[0].number)
        assertEquals("Ponsel", contact.phones[0].label)
        assertEquals("6283154955405", contact.phones[0].whatsappId)
        assertNull(contact.photoBytes)
    }

    @Test
    fun parse_decodesWhatsAppUnfoldedMultilinePhotoBase64() {
        val expectedBytes = ByteArray(120) { (it * 7).toByte() }
        val base64Chunks = Base64.getEncoder().encodeToString(expectedBytes).chunked(32)
        val raw = buildString {
            appendLine("BEGIN:VCARD")
            appendLine("VERSION:3.0")
            appendLine("N:;;;;")
            appendLine("FN:Desi 29 Januari Wedding")
            appendLine("item1.TEL;waid=6285642645536:+62 856-4264-5536")
            appendLine("item1.X-ABLabel:Ponsel")
            append("PHOTO;BASE64:")
            appendLine(base64Chunks.first())
            base64Chunks.drop(1).forEach { appendLine(it) }
            appendLine("END:VCARD")
        }

        val contacts = VCardParser.parse(raw)
        assertEquals(1, contacts.size)
        val contact = contacts.single()
        assertEquals("Desi 29 Januari Wedding", contact.fullName)
        assertEquals("Ponsel", contact.phones.single().label)
        assertArrayEquals(expectedBytes, contact.photoBytes)
    }

    @Test
    fun parse_supportsRfcSpaceFoldedPhotoAndVCard4DataUri() {
        val rfcBytes = "PNGDATA_123456".toByteArray()
        val rfcB64 = Base64.getEncoder().encodeToString(rfcBytes)
        val dataUriBytes = "JPGDATA_7890".toByteArray()
        val dataUriB64 = Base64.getEncoder().encodeToString(dataUriBytes)

        val raw = """
            BEGIN:VCARD
            VERSION:3.0
            N:Santoso;Budi;;;
            TEL;TYPE=WORK,VOICE:+6221123456
            EMAIL;TYPE=HOME:budi@example.com
            ORG:PT Nusantara
            TITLE:Lead
            NOTE:Line 1\nLine\, 2
            PHOTO;ENCODING=b;TYPE=PNG:${rfcB64.take(8)}
             ${rfcB64.drop(8)}
            END:VCARD
            BEGIN:VCARD
            VERSION:4.0
            FN;ENCODING=QUOTED-PRINTABLE:Siti=20Aminah
            PHOTO:data:image/jpeg;base64,$dataUriB64
            END:VCARD
        """.trimIndent()

        val contacts = VCardParser.parse(raw)
        assertEquals(2, contacts.size)

        val first = contacts[0]
        assertEquals("Budi Santoso", first.fullName)
        assertEquals("Kantor", first.phones.single().label)
        assertEquals("budi@example.com", first.emails.single().value)
        assertEquals("Rumah", first.emails.single().label)
        assertEquals("PT Nusantara", first.organization)
        assertEquals("Lead", first.title)
        assertEquals("Line 1\nLine, 2", first.note)
        assertArrayEquals(rfcBytes, first.photoBytes)

        val second = contacts[1]
        assertEquals("Siti Aminah", second.fullName)
        assertArrayEquals(dataUriBytes, second.photoBytes)
    }

    @Test
    fun parse_returnsEmptyListForNonVCardContent() {
        assertTrue(VCardParser.parse("Just normal text").isEmpty())
        assertTrue(VCardParser.parse("").isEmpty())
    }
}
