package com.zolie.app.core.auth

import java.util.Calendar
import java.util.Locale

data class BirthDate(
    val year: Int,
    val month: Int,
    val day: Int
) {
    fun toIsoString(): String = String.format(Locale.US, "%04d-%02d-%02d", year, month, day)

    fun isValidCalendarDate(): Boolean {
        if (year < MIN_BIRTH_YEAR || month !in 1..12) return false
        val maxDay = daysInMonth(year, month)
        return day in 1..maxDay
    }

    fun ageOn(todayYear: Int, todayMonth: Int, todayDay: Int): Int {
        var age = todayYear - year
        if (todayMonth < month || (todayMonth == month && todayDay < day)) {
            age -= 1
        }
        return age
    }

    companion object {
        const val MIN_BIRTH_YEAR = 1900

        fun today(): BirthDate {
            val cal = Calendar.getInstance()
            return BirthDate(
                year = cal.get(Calendar.YEAR),
                month = cal.get(Calendar.MONTH) + 1,
                day = cal.get(Calendar.DAY_OF_MONTH)
            )
        }

        fun daysInMonth(year: Int, month: Int): Int = when (month) {
            1, 3, 5, 7, 8, 10, 12 -> 31
            4, 6, 9, 11 -> 30
            2 -> if ((year % 4 == 0 && year % 100 != 0) || year % 400 == 0) 29 else 28
            else -> 0
        }
    }
}

object AuthValidator {
    const val MIN_AGE = 13
    const val ADULT_AGE = 18
    const val MIN_PASSWORD_LENGTH = 8
    const val MAX_DISPLAY_NAME = 50
    const val MAX_USERNAME = 30
    const val MAX_EMAIL = 254
    const val MAX_WEBSITE = 200
    const val EMAIL_CODE_LENGTH = 6

    private val USERNAME_REGEX = Regex("^[a-z0-9._]{3,30}$")
    private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
    private val WEBSITE_REGEX = Regex(
        "^(https?://)?[a-z0-9][a-z0-9.-]*\\.[a-z]{2,}(/[\\w\\-./?%&=#~+]*)?$",
        RegexOption.IGNORE_CASE
    )
    private val KH_PHONE_DIGITS_REGEX = Regex("^[0-9]{8,10}$")
    private const val INTERNAL_PHONE_DOMAIN = "@phone.zolie.app"

    fun normalizeUsername(raw: String): String =
        raw.trim().removePrefix("@").lowercase(Locale.US)

    fun isInternalEmail(raw: String?): Boolean {
        val normalized = raw?.trim()?.lowercase(Locale.US).orEmpty()
        return normalized.endsWith(INTERNAL_PHONE_DOMAIN)
    }

    fun isValidUsername(raw: String): Boolean =
        USERNAME_REGEX.matches(normalizeUsername(raw))

    fun isValidEmail(raw: String): Boolean {
        val trimmed = raw.trim()
        return trimmed.length <= MAX_EMAIL && EMAIL_REGEX.matches(trimmed)
    }

    fun isValidDisplayName(raw: String): Boolean {
        val trimmed = raw.trim()
        return trimmed.isNotEmpty() && trimmed.length <= MAX_DISPLAY_NAME
    }

    fun isValidWebsiteUrl(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return true
        return trimmed.length <= MAX_WEBSITE && WEBSITE_REGEX.matches(trimmed)
    }

    fun isValidPassword(raw: String): Boolean = raw.length >= MIN_PASSWORD_LENGTH

    fun asciiDigits(raw: String): String =
        raw.mapNotNull { char -> Character.digit(char, 10).takeIf { it >= 0 } }.joinToString("")

    fun normalizeEmailCode(raw: String): String? =
        asciiDigits(raw).takeIf { it.length == EMAIL_CODE_LENGTH }

    fun isStrongPassword(raw: String): Boolean {
        if (raw.length < MIN_PASSWORD_LENGTH) return false
        val hasLetter = raw.any { it.isLetter() }
        val hasDigit = raw.any { it.isDigit() }
        val hasSymbol = raw.any { !it.isLetterOrDigit() }
        return hasLetter && hasDigit && hasSymbol
    }

    fun formatCambodiaE164(rawLocalNumber: String): String? {
        val digits = rawLocalNumber.filter { it.isDigit() }
        val stripped = when {
            digits.startsWith("855") -> digits.removePrefix("855")
            digits.startsWith("0") -> digits.removePrefix("0")
            else -> digits
        }
        if (!KH_PHONE_DIGITS_REGEX.matches(stripped)) return null
        return "+855$stripped"
    }

    fun isAtLeastMinimumAge(
        birthDate: BirthDate,
        today: BirthDate = BirthDate.today()
    ): Boolean {
        if (!birthDate.isValidCalendarDate()) return false
        val age = birthDate.ageOn(today.year, today.month, today.day)
        return age >= MIN_AGE
    }
}