package com.anantyan.wavault.core.ui.component

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WaVaultAvatarHelperTest {

    @Test
    fun extractInitials_handlesMultiWordSingleWordAndPhoneNumbers() {
        assertEquals("HB", WaVaultAvatarHelper.extractInitials("Honey Bee Dilla"))
        assertEquals("FA", WaVaultAvatarHelper.extractInitials("Family"))
        assertEquals("AR", WaVaultAvatarHelper.extractInitials("~Arya"))
        assertNull(WaVaultAvatarHelper.extractInitials("+62 819-3306-8383"))
        assertTrue(WaVaultAvatarHelper.isPhoneLike("+62 819-3306-8383"))
        assertTrue(WaVaultAvatarHelper.isPhoneLike("081234567890"))
        assertFalse(WaVaultAvatarHelper.isPhoneLike("Honey Bee Dilla"))
    }

    @Test
    fun toneIndex_isDeterministicAndBounded() {
        val index = WaVaultAvatarHelper.toneIndex("Honey Bee Dilla", 4)
        assertEquals(index, WaVaultAvatarHelper.toneIndex("Honey Bee Dilla", 4))
        assertTrue(index in 0 until 4)
    }
}
