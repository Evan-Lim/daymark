package com.example

import com.example.data.ContentModerationValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContentModerationValidatorTest {

    @Test
    fun displayName_blocksEmailsPhonesUrlsAndSpam() {
        assertTrue(ContentModerationValidator.validateDisplayName("Hye Van") is ContentModerationValidator.ValidationResult.Valid)
        assertTrue(ContentModerationValidator.validateDisplayName("a") is ContentModerationValidator.ValidationResult.Invalid)
        assertTrue(ContentModerationValidator.validateDisplayName("me@gmail.com") is ContentModerationValidator.ValidationResult.Invalid)
        assertTrue(ContentModerationValidator.validateDisplayName("+60 12-345 6789") is ContentModerationValidator.ValidationResult.Invalid)
        assertTrue(ContentModerationValidator.validateDisplayName("https://spam.com") is ContentModerationValidator.ValidationResult.Invalid)
        assertTrue(ContentModerationValidator.validateDisplayName("aaaaaaaaaa") is ContentModerationValidator.ValidationResult.Invalid)
    }

    @Test
    fun bio_allowsCleanTwoLinesAndBlocksDoxxing() {
        assertTrue(ContentModerationValidator.validateBio("CS undergrad · 5 AM club\nAlgorithms & ML") is ContentModerationValidator.ValidationResult.Valid)
        assertTrue(ContentModerationValidator.validateBio("Line 1\nLine 2\nLine 3") is ContentModerationValidator.ValidationResult.Invalid)
        assertTrue(ContentModerationValidator.validateBio("123 Main Street") is ContentModerationValidator.ValidationResult.Invalid)
        assertTrue(ContentModerationValidator.validateBio("DM me test@domain.org") is ContentModerationValidator.ValidationResult.Invalid)
    }

    @Test
    fun extractInviteCode_parsesDeepLinkAndRawCode() {
        assertEquals("AB3K9X", ContentModerationValidator.extractInviteCode("ticksh://join/ab3k9x"))
        assertEquals("CS2026", ContentModerationValidator.extractInviteCode("  cs2026  "))
        assertNull(ContentModerationValidator.extractInviteCode("short"))
        assertNull(ContentModerationValidator.extractInviteCode(""))
    }
}
