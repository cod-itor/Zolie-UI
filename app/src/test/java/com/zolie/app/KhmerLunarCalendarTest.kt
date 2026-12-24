package com.zolie.app

import com.zolie.app.feature.today.CivilDate
import com.zolie.app.feature.today.KhmerLunarCalendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KhmerLunarCalendarTest {
    /** date,day,phase(0 waxing),month,buddhistYear,animalYear,era, generated with momentkh. */
    private val reference = checkNotNull(javaClass.getResource("/today/khmer_lunar_reference.csv")).readText().trim().lines()

    @Test
    fun matchesTheReferenceImplementation() {
        assertTrue(reference.size > 3000)
        val wrong = reference.mapNotNull { line ->
            val expected = line.split(',')
            // momentkh puts New Year 2032 (exactly midnight) one day early.
            if (expected[0] == "2032-04-13") return@mapNotNull null
            val lunar = KhmerLunarCalendar.of(CivilDate.parse(expected[0])!!)
            val actual = listOf(
                expected[0], lunar.day, if (lunar.waxing) 0 else 1, lunar.month, lunar.buddhistYear, lunar.animalYear, lunar.era
            ).joinToString(",")
            if (actual == line) null else "expected $line but was $actual"
        }
        assertEquals(emptyList<String>(), wrong.take(20))
    }
}
