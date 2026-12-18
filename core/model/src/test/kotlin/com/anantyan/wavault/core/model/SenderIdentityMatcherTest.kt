package com.anantyan.wavault.core.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SenderIdentityMatcherTest {

    @Test
    fun matchesOwnerPhoneNumberAcrossIndonesianAndFormattedVariants() {
        val ownerPhone = "081234567890"
        val variants = listOf(
            "+62 812-3456-7890",
            "081234567890",
            "6281234567890",
            "~+62 812 3456 7890",
            "+6281234567890",
        )
        variants.forEach { sender ->
            assertTrue(
                "Expected $sender to match $ownerPhone",
                SenderIdentityMatcher.isOutgoing(
                    sender = sender,
                    roomOverride = null,
                    ownerPhoneNumber = ownerPhone,
                    ownerDisplayName = "",
                ),
            )
        }

        // Different trailing digit must NOT match
        assertFalse(
            SenderIdentityMatcher.isOutgoing(
                sender = "+62 812-3456-7891",
                roomOverride = null,
                ownerPhoneNumber = ownerPhone,
                ownerDisplayName = "",
            ),
        )
        assertFalse(
            SenderIdentityMatcher.isOutgoing(
                sender = "081299998888",
                roomOverride = null,
                ownerPhoneNumber = "+62 812-3456-7890",
                ownerDisplayName = "",
            ),
        )
    }

    @Test
    fun matchesOwnerDisplayNameWithOrWithoutTildePrefixAndCaseInsensitive() {
        assertTrue(
            SenderIdentityMatcher.isOutgoing(
                sender = "~Arya",
                roomOverride = null,
                ownerPhoneNumber = "081234567890",
                ownerDisplayName = "arya",
            ),
        )
        assertTrue(
            SenderIdentityMatcher.isOutgoing(
                sender = "Arya",
                roomOverride = null,
                ownerPhoneNumber = "",
                ownerDisplayName = "~ Arya ",
            ),
        )
        assertFalse(
            SenderIdentityMatcher.isOutgoing(
                sender = "Budi",
                roomOverride = null,
                ownerPhoneNumber = "081234567890",
                ownerDisplayName = "Arya",
            ),
        )
    }

    @Test
    fun roomOverrideTakesPriorityOverGlobalOwnerIdentity() {
        assertTrue(
            SenderIdentityMatcher.isOutgoing(
                sender = "~Budi",
                roomOverride = "Budi",
                ownerPhoneNumber = "081234567890",
                ownerDisplayName = "Arya",
            ),
        )
        // Global identity should not bypass explicit room override
        assertFalse(
            SenderIdentityMatcher.isOutgoing(
                sender = "Arya",
                roomOverride = "Budi",
                ownerPhoneNumber = "081234567890",
                ownerDisplayName = "Arya",
            ),
        )
    }

    @Test
    fun fallsBackToDefaultWhatsAppSelfLabelsWhenAllRulesBlank() {
        assertTrue(
            SenderIdentityMatcher.isOutgoing(
                sender = "you",
                roomOverride = null,
                ownerPhoneNumber = "",
                ownerDisplayName = "",
            ),
        )
        assertTrue(
            SenderIdentityMatcher.isOutgoing(
                sender = "Anda",
                roomOverride = null,
                ownerPhoneNumber = "",
                ownerDisplayName = "",
            ),
        )
        // Null sender (system message) never outgoing
        assertFalse(
            SenderIdentityMatcher.isOutgoing(
                sender = null,
                roomOverride = null,
                ownerPhoneNumber = "",
                ownerDisplayName = "",
            ),
        )
        // When global rule is configured, You/Anda no longer triggers automatically unless matched
        assertFalse(
            SenderIdentityMatcher.isOutgoing(
                sender = "You",
                roomOverride = null,
                ownerPhoneNumber = "081234567890",
                ownerDisplayName = "",
            ),
        )
    }
}
