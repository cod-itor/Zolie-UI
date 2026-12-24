package com.zolie.app

import com.zolie.app.feature.home.DailyGreetingRules
import com.zolie.app.feature.home.DayPart
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyGreetingRulesTest {
    private fun at(day: Int, hour: Int, minute: Int): Calendar = Calendar.getInstance().apply {
        clear()
        set(2026, Calendar.DECEMBER, day, hour, minute)
    }

    @Test
    fun dayPartBoundaries() {
        assertEquals(DayPart.EVENING, DailyGreetingRules.part(4))
        assertEquals(DayPart.MORNING, DailyGreetingRules.part(5))
        assertEquals(DayPart.MORNING, DailyGreetingRules.part(11))
        assertEquals(DayPart.AFTERNOON, DailyGreetingRules.part(12))
        assertEquals(DayPart.AFTERNOON, DailyGreetingRules.part(17))
        assertEquals(DayPart.EVENING, DailyGreetingRules.part(18))
        assertEquals(DayPart.EVENING, DailyGreetingRules.part(0))
    }

    @Test
    fun slotsAtTheEdges() {
        assertEquals("2026-12-23/EVENING", DailyGreetingRules.slotKey(at(24, 4, 59)))
        assertEquals("2026-12-24/MORNING", DailyGreetingRules.slotKey(at(24, 5, 0)))
        assertEquals("2026-12-24/MORNING", DailyGreetingRules.slotKey(at(24, 11, 59)))
        assertEquals("2026-12-24/AFTERNOON", DailyGreetingRules.slotKey(at(24, 12, 0)))
        assertEquals("2026-12-24/AFTERNOON", DailyGreetingRules.slotKey(at(24, 17, 59)))
        assertEquals("2026-12-24/EVENING", DailyGreetingRules.slotKey(at(24, 18, 0)))
    }

    @Test
    fun afterMidnightIsStillTheEveningBefore() {
        assertEquals(DailyGreetingRules.slotKey(at(24, 23, 30)), DailyGreetingRules.slotKey(at(25, 0, 30)))
        assertEquals("2026-12-31/EVENING", DailyGreetingRules.slotKey(Calendar.getInstance().apply { clear(); set(2027, Calendar.JANUARY, 1, 2, 0) }))
    }

    @Test
    fun showsOncePerPart() {
        val two = DailyGreetingRules.slotKey(at(24, 14, 0))
        assertTrue(DailyGreetingRules.shouldShow(two, null))
        assertFalse(DailyGreetingRules.shouldShow(DailyGreetingRules.slotKey(at(24, 16, 0)), two))
        assertTrue(DailyGreetingRules.shouldShow(DailyGreetingRules.slotKey(at(24, 18, 30)), two))
        assertTrue(DailyGreetingRules.shouldShow(DailyGreetingRules.slotKey(at(25, 14, 0)), two))
    }
}
