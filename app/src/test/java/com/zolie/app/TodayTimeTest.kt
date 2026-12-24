package com.zolie.app

import com.zolie.app.feature.today.CambodiaTime
import com.zolie.app.feature.today.CivilDate
import com.zolie.app.feature.today.KhmerLunarCalendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TodayTimeTest {
    @Test
    fun parsesRealDatesOnly() {
        assertEquals(CivilDate(2026, 12, 24), CivilDate.parse(" 2026-12-24 "))
        assertEquals(CivilDate(2028, 2, 29), CivilDate.parse("2028-02-29"))
        listOf(null, "", "2026-02-29", "2026-13-01", "2026-04-31", "2026-4-1", "2026-12-24T00:00Z")
            .forEach { assertNull(it, CivilDate.parse(it)) }
    }

    @Test
    fun datesRoundTripAndKnowTheirWeekday() {
        val date = CivilDate(2026, 12, 24)
        assertEquals("2026-12-24", date.toString())
        assertEquals(date, CivilDate.fromJulianDay(date.julianDay))
        assertEquals(4, date.weekday) // Thursday
        assertEquals(CivilDate(2027, 1, 1), date.plusDays(8))
        assertEquals(8, date.daysUntil(CivilDate(2027, 1, 1)))
    }

    @Test
    fun theCambodianDayStartsAtSeventeenUtc() {
        val before = CambodiaTime.parseInstant("2026-12-24T16:59:59.999Z")!!
        val after = before + 1
        assertEquals(CivilDate(2026, 12, 24), CambodiaTime.date(before))
        assertEquals(23, CambodiaTime.hour(before))
        assertEquals(59, CambodiaTime.minute(before))
        assertEquals(CivilDate(2026, 12, 25), CambodiaTime.date(after))
        assertEquals(0, CambodiaTime.hour(after))
    }

    @Test
    fun readsInstantsWithOrWithoutFractions() {
        val base = CambodiaTime.parseInstant("2026-12-24T10:15:30Z")!!
        assertEquals(base + 120, CambodiaTime.parseInstant("2026-12-24T10:15:30.12Z"))
        assertEquals(base + 123, CambodiaTime.parseInstant("2026-12-24T10:15:30.123Z"))
        assertEquals(base + 123, CambodiaTime.parseInstant("2026-12-24T10:15:30.123456Z"))
        assertEquals(base - 30_000, CambodiaTime.parseInstant("2026-12-24T10:15Z"))
        assertNull(CambodiaTime.parseInstant("2026-12-24T10:15:30+07:00"))
        assertNull(CambodiaTime.parseInstant(null))
        assertEquals(0L, CambodiaTime.parseInstant("1970-01-01T00:00:00Z"))
    }

    @Test
    fun instantsRoundTrip() {
        val text = "2026-12-24T10:15:30Z"
        assertEquals(text, CambodiaTime.toInstant(CambodiaTime.parseInstant(text)!!))
    }

    @Test
    fun christmasEve2026IsAFullMoonHolyDay() {
        val lunar = KhmerLunarCalendar.of(CivilDate(2026, 12, 24))
        assertEquals(15, lunar.day)
        assertTrue(lunar.waxing)
        assertEquals("មិគសិរ", lunar.monthName)
        assertEquals(2570, lunar.buddhistYear)
        assertTrue(lunar.isSila)
        assertEquals(CivilDate(2026, 12, 24), KhmerLunarCalendar.nextSila(CivilDate(2026, 12, 24)))
    }

    @Test
    fun aHolyDayIsNeverMoreThanEightDaysAway() {
        val start = CivilDate(2026, 12, 24)
        for (offset in 0..365) {
            val from = start.plusDays(offset)
            val wait = from.daysUntil(KhmerLunarCalendar.nextSila(from))
            assertTrue("$from waits $wait", wait in 0..8)
        }
    }
}
