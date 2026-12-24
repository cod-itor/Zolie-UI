package com.zolie.app.feature.today

/**
 * One day of the Khmer lunar calendar.
 * [dayIndex] counts from 0 at the new moon: 0..14 are ១កើត..១៥កើត, 15.. are ១រោច onwards.
 */
data class KhmerLunarDate(
    val dayIndex: Int,
    val month: Int,
    val monthLength: Int,
    val buddhistYear: Int,
    val animalYear: Int,
    val era: Int
) {
    val waxing: Boolean get() = dayIndex < 15
    val day: Int get() = if (waxing) dayIndex + 1 else dayIndex - 14

    /** ថ្ងៃសីល: the 8th and 15th waxing days, the 8th waning day and the last day of the month. */
    val isSila: Boolean get() = dayIndex == 7 || dayIndex == 14 || dayIndex == 22 || dayIndex == monthLength - 1

    val monthName: String get() = KhmerLunarCalendar.MONTHS[month]
    val animalName: String get() = KhmerLunarCalendar.ANIMALS[animalYear]
    val eraName: String get() = KhmerLunarCalendar.ERAS[era]

    /** "១៥កើត" */
    val dayName: String get() = khmerDigits(day) + if (waxing) "កើត" else "រោច"
}

fun khmerDigits(value: Int): String = value.toString().map { if (it.isDigit()) '០' + (it - '0') else it }.joinToString("")

/**
 * Khmer lunisolar calendar (Chhankitek), computed on the phone.
 *
 * Ported from momentkh, https://github.com/ThyrithSor/momentkh
 * MIT License, Copyright (c) 2018 ThyrithSor.
 * Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated
 * documentation files (the "Software"), to deal in the Software without restriction, including without limitation the
 * rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to
 * permit persons to whom the Software is furnished to do so, subject to the following conditions: the above copyright
 * notice and this permission notice shall be included in all copies or substantial portions of the Software.
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE
 * WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR
 * COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR
 * OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.
 */
object KhmerLunarCalendar {
    val MONTHS = listOf(
        "មិគសិរ", "បុស្ស", "មាឃ", "ផល្គុន", "ចេត្រ", "ពិសាខ", "ជេស្ឋ", "អាសាឍ", "ស្រាពណ៍", "ភទ្របទ", "អស្សុជ", "កត្ដិក",
        "បឋមាសាឍ", "ទុតិយាសាឍ"
    )
    val ANIMALS = listOf("ជូត", "ឆ្លូវ", "ខាល", "ថោះ", "រោង", "ម្សាញ់", "មមី", "មមែ", "វក", "រកា", "ច", "កុរ")
    val ERAS = listOf("សំរឹទ្ធិស័ក", "ឯកស័ក", "ទោស័ក", "ត្រីស័ក", "ចត្វាស័ក", "បញ្ចស័ក", "ឆស័ក", "សប្តស័ក", "អដ្ឋស័ក", "នព្វស័ក")

    private const val BOSS = 1
    private const val PISAKH = 5
    private const val JESTH = 6
    private const val SRAP = 8
    private const val KADEUK = 11
    private const val FIRST_ASADH = 12
    private const val SECOND_ASADH = 13

    private enum class Leap { NONE, MONTH, DAY }

    /** 1 January 1900 was ១កើត ខែបុស្ស. */
    private val EPOCH = CivilDate(1900, 1, 1).julianDay

    private val yearTurns = HashMap<Int, Int>()

    fun of(date: CivilDate): KhmerLunarDate {
        val (month, dayIndex) = monthAndDay(date)
        val buddhistYear = date.year + if (date.julianDay >= buddhistYearTurn(date.year)) 544 else 543
        val solarYear = date.year - 638
        val animalYear = date.year + if (date.julianDay >= newYear(solarYear)) 0 else -1
        val eraYear = solarYear - if (date.julianDay >= lerngSak(solarYear)) 0 else 1
        return KhmerLunarDate(
            dayIndex = dayIndex,
            month = month,
            monthLength = monthLength(month, workingYear(date)),
            buddhistYear = buddhistYear,
            animalYear = Math.floorMod(animalYear - 4, 12),
            era = Math.floorMod(eraYear, 10)
        )
    }

    /** The next Buddhist holy day, [from] included. */
    fun nextSila(from: CivilDate): CivilDate =
        (0..15).map(from::plusDays).first { of(it).isSila }

    private fun monthAndDay(date: CivilDate): Pair<Int, Int> {
        var epoch = EPOCH
        var left = date.julianDay - epoch
        require(left >= 0) { "Dates before 1900 are not supported" }
        while (true) {
            val at = CivilDate.fromJulianDay(epoch)
            val days = yearLength(workingYear(at) + 1)
            if (left <= days) break
            left -= days
            epoch += days
        }
        var month = BOSS
        while (left > 0) {
            val year = workingYear(CivilDate.fromJulianDay(epoch))
            val days = monthLength(month, year)
            if (left <= days) break
            left -= days
            epoch += days
            month = nextMonth(month, year)
        }
        val year = workingYear(date)
        val length = monthLength(month, year)
        return if (left >= length) nextMonth(month, year) to left % length else month to left
    }

    /** Good enough for leap rules; the exact Buddhist year turns on ១រោច ពិសាខ. */
    private fun workingYear(date: CivilDate): Int = date.year + if (date.month <= 4) 543 else 544

    /** Julian day of ១រោច ខែពិសាខ, the day after Visak Bochea. */
    private fun buddhistYearTurn(year: Int): Int = synchronized(yearTurns) {
        yearTurns.getOrPut(year) {
            val start = CivilDate(year, 4, 1)
            (0..90).map(start::plusDays).first { monthAndDay(it) == PISAKH to 15 }.julianDay
        }
    }

    /** Julian day of Lerng Sak, the last day of Khmer New Year, when the era changes. */
    private fun lerngSak(solarYear: Int): Int = (solarYear * 292_207 + 373) / 800 + 1_954_168

    /** Julian day of Moha Songkran, the first day of Khmer New Year, when the animal year changes. */
    private fun newYear(solarYear: Int): Int = kotlin.math.floor((solarYear * 292_207 + 373) / 800.0 + 1_954_165.83625).toInt()

    private fun aharkun(year: Int): Int = (year * 292_207 + 499) / 800 + 4

    private fun avoman(year: Int): Int = (aharkun(year) * 11 + 25) % 692

    private fun bodithey(year: Int): Int {
        val aharkun = aharkun(year)
        return ((aharkun * 11 + 25) / 692 + aharkun + 29) % 30
    }

    private fun isSolarLeap(year: Int): Boolean = 800 - (year * 292_207 + 499) % 800 <= 207

    private fun isLeapDay(year: Int): Boolean {
        val avoman = avoman(year)
        return when {
            avoman == 0 && avoman(year - 1) == 137 -> true
            isSolarLeap(year) -> avoman < 127
            avoman == 137 && avoman(year + 1) == 0 -> false
            else -> avoman < 138
        }
    }

    private fun isLeapMonth(year: Int): Boolean {
        val bodithey = bodithey(year)
        val next = bodithey(year + 1)
        if (bodithey == 25 && next == 5) return false
        return (bodithey == 24 && next == 6) || bodithey >= 25 || bodithey < 6
    }

    /** A year can't have both a leap month and a leap day; the leap day then moves to the next year. */
    private fun leap(year: Int): Leap {
        if (isLeapMonth(year)) return Leap.MONTH
        if (isLeapDay(year)) return Leap.DAY
        var previous = year - 1
        while (isLeapMonth(previous)) {
            if (isLeapDay(previous)) return Leap.DAY
            previous--
        }
        return Leap.NONE
    }

    private fun monthLength(month: Int, year: Int): Int = when {
        month == JESTH && leap(year) == Leap.DAY -> 30
        month == FIRST_ASADH || month == SECOND_ASADH -> if (leap(year) == Leap.MONTH) 30 else 0
        else -> if (month % 2 == 0) 29 else 30
    }

    private fun yearLength(year: Int): Int = when (leap(year)) {
        Leap.MONTH -> 384
        Leap.DAY -> 355
        Leap.NONE -> 354
    }

    private fun nextMonth(month: Int, year: Int): Int = when {
        month == JESTH && leap(year) == Leap.MONTH -> FIRST_ASADH
        month == KADEUK -> 0
        month == SECOND_ASADH -> SRAP
        else -> month + 1
    }
}
