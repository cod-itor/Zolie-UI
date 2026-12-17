package com.zolie.app

import com.zolie.app.core.auth.AuthValidator
import com.zolie.app.core.auth.BirthDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthValidatorTest {
    @Test
    fun usernameNormalizationAndValidation() {
        assertEquals("sreypich.k", AuthValidator.normalizeUsername("  @Sreypich.K  "))
        assertTrue(AuthValidator.isValidUsername("sreypich.k"))
        assertTrue(AuthValidator.isValidUsername("dara_01"))
        assertFalse(AuthValidator.isValidUsername("ab"))
        assertFalse(AuthValidator.isValidUsername("a".repeat(31)))
        assertFalse(AuthValidator.isValidUsername("bad name"))
        assertFalse(AuthValidator.isValidUsername("bad-name"))
    }

    @Test
    fun emailAndPasswordValidation() {
        assertTrue(AuthValidator.isValidEmail("sreypich.k@gmail.com"))
        assertFalse(AuthValidator.isValidEmail("not-an-email"))
        assertFalse(AuthValidator.isValidEmail(" "))

        assertFalse(AuthValidator.isValidPassword("1234567"))
        assertTrue(AuthValidator.isValidPassword("12345678"))
        assertFalse(AuthValidator.isStrongPassword("password123"))
        assertTrue(AuthValidator.isStrongPassword("Pass1234!"))
    }

    @Test
    fun cambodiaPhoneFormatting() {
        assertEquals("+85512345678", AuthValidator.formatCambodiaE164("12 345 678"))
        assertEquals("+85512345678", AuthValidator.formatCambodiaE164("012-345-678"))
        assertEquals("+85512345678", AuthValidator.formatCambodiaE164("+855 12 345 678"))
        assertEquals("+855961234567", AuthValidator.formatCambodiaE164("096 123 4567"))
        assertNull(AuthValidator.formatCambodiaE164("12345"))
        assertNull(AuthValidator.formatCambodiaE164(""))
    }

    @Test
    fun birthDateValidationAndAgeBoundaries() {
        val today = BirthDate(2026, 12, 3)

        assertTrue(BirthDate(2000, 2, 29).isValidCalendarDate())
        assertFalse(BirthDate(2001, 2, 29).isValidCalendarDate())
        assertFalse(BirthDate(1899, 5, 1).isValidCalendarDate())

        // Turns 13 today -> allowed
        assertTrue(AuthValidator.isAtLeastMinimumAge(BirthDate(2013, 12, 3), today))
        // Turns 13 tomorrow -> blocked
        assertFalse(AuthValidator.isAtLeastMinimumAge(BirthDate(2013, 12, 4), today))

        // Age formatting
        assertEquals("2003-03-12", BirthDate(2003, 3, 12).toIsoString())
        assertEquals(18, BirthDate(2008, 12, 3).ageOn(2026, 12, 3))
        assertEquals(17, BirthDate(2008, 12, 4).ageOn(2026, 12, 3))
    }

    @Test
    fun internalSyntheticEmailsAreDetected() {
        assertTrue(AuthValidator.isInternalEmail("uid123@phone.zolie.app"))
        assertTrue(AuthValidator.isInternalEmail("  UNKNOWN@PHONE.ZOLIE.APP "))
        assertFalse(AuthValidator.isInternalEmail("unknown@login.zolie.app"))
        assertFalse(AuthValidator.isInternalEmail("sreypich@gmail.com"))
        assertFalse(AuthValidator.isInternalEmail("user@zolie.app"))
        assertFalse(AuthValidator.isInternalEmail(null))
        assertFalse(AuthValidator.isInternalEmail(""))
    }

    @Test
    fun websiteUrlValidationMatchesBackend() {
        assertTrue(AuthValidator.isValidWebsiteUrl(""))
        assertTrue(AuthValidator.isValidWebsiteUrl("   "))
        assertTrue(AuthValidator.isValidWebsiteUrl("zolie.app"))
        assertTrue(AuthValidator.isValidWebsiteUrl("https://zolie.app/sreypich?ref=1"))
        assertTrue(AuthValidator.isValidWebsiteUrl("http://sub.domain.co.uk/path"))
        assertFalse(AuthValidator.isValidWebsiteUrl("not a url"))
        assertFalse(AuthValidator.isValidWebsiteUrl("javascript:alert(1)"))
        assertFalse(AuthValidator.isValidWebsiteUrl("https://zolie.app/" + "a".repeat(200)))
    }

    @Test
    fun normalizeEmailCodeKeepsDigitsAndRequiresSixOfThem() {
        assertEquals("123456", AuthValidator.normalizeEmailCode("123456"))
        assertEquals("123456", AuthValidator.normalizeEmailCode(" 123 456 "))
        assertEquals("123456", AuthValidator.normalizeEmailCode("123-456"))
        assertEquals("012345", AuthValidator.normalizeEmailCode("012345"))
        assertEquals("123456", AuthValidator.normalizeEmailCode("១២៣៤៥៦"))
        assertEquals("123456", AuthValidator.normalizeEmailCode("12៣៤56"))
        assertNull(AuthValidator.normalizeEmailCode(""))
        assertNull(AuthValidator.normalizeEmailCode("12345"))
        assertNull(AuthValidator.normalizeEmailCode("1234567"))
        assertNull(AuthValidator.normalizeEmailCode("abcdef"))
        assertEquals(6, AuthValidator.EMAIL_CODE_LENGTH)
    }

    @Test
    fun asciiDigitsConvertsAnyScriptDigitsAndDropsEverythingElse() {
        assertEquals("123456", AuthValidator.asciiDigits("១២៣ 456"))
        assertEquals("0987", AuthValidator.asciiDigits("a0-9 8_7"))
        assertEquals("", AuthValidator.asciiDigits("abc"))
        assertEquals("", AuthValidator.asciiDigits(""))
    }
}
