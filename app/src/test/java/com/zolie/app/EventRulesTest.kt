package com.zolie.app

import com.zolie.app.core.network.dto.RsvpStatusValues.GOING
import com.zolie.app.core.network.dto.RsvpStatusValues.INTERESTED
import com.zolie.app.feature.events.EventDraft
import com.zolie.app.feature.events.EventRange
import com.zolie.app.feature.events.EventWhen
import com.zolie.app.feature.events.eventRange
import com.zolie.app.feature.events.nextRsvp
import com.zolie.app.feature.events.phnomPenhMillis
import com.zolie.app.feature.events.pickerDayMillis
import com.zolie.app.feature.events.withRsvp
import com.zolie.app.feature.home.RelativeTimeFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EventRulesTest {
    private fun at(iso: String) = RelativeTimeFormatter.parseIsoMillis(iso)!!

    @Test
    fun rsvpMovesOneCountAndTappingAgainTakesItBack() {
        val event = testEvent(going = 3, interested = 2)

        val going = event.withRsvp(nextRsvp(null, GOING))
        assertEquals(4 to 2, going.goingCount to going.interestedCount)

        val interested = going.withRsvp(nextRsvp(going.myRsvp, INTERESTED))
        assertEquals(3 to 3, interested.goingCount to interested.interestedCount)

        assertNull(nextRsvp(INTERESTED, INTERESTED))
        val none = interested.withRsvp(null)
        assertEquals(3 to 2, none.goingCount to none.interestedCount)
    }

    @Test
    fun dayAndWeekRangesEndAtPhnomPenhMidnight() {
        // 18:00 UTC on Wednesday is already Thursday 01:00 in Phnom Penh.
        val now = at("2026-12-23T18:00:00Z")

        assertEquals(EventRange(), eventRange(EventWhen.UPCOMING, now))
        assertEquals(EventRange(to = "2026-12-24T17:00:00.000Z"), eventRange(EventWhen.TODAY, now))
        assertEquals(EventRange(to = "2026-12-30T17:00:00.000Z"), eventRange(EventWhen.WEEK, now))
        assertEquals(EventRange(to = "2027-01-22T17:00:00.000Z"), eventRange(EventWhen.MONTH, now))
    }

    @Test
    fun weekendIsSaturdayAndSundayInPhnomPenh() {
        val whole = EventRange(from = "2026-12-25T17:00:00.000Z", to = "2026-12-27T17:00:00.000Z")
        assertEquals(whole, eventRange(EventWhen.WEEKEND, at("2026-12-24T05:00:00Z")))

        val underway = EventRange(to = "2026-12-27T17:00:00.000Z")
        assertEquals(underway, eventRange(EventWhen.WEEKEND, at("2026-12-26T05:00:00Z")))
        assertEquals(underway, eventRange(EventWhen.WEEKEND, at("2026-12-27T05:00:00Z")))
    }

    @Test
    fun pickedDayAndTimeArePhnomPenhTime() {
        val day = at("2026-12-31T00:00:00Z")

        val start = phnomPenhMillis(day, 2, 30)

        assertEquals(at("2026-12-30T19:30:00Z"), start)
        assertEquals(day, pickerDayMillis(start))
    }

    @Test
    fun draftIsValidated() {
        val now = at("2026-12-24T00:00:00Z")
        val start = now + 3_600_000L
        val draft = EventDraft(title = "Picnic", startsAt = start)

        assertNull(draft.problem(now, null))
        assertEquals(R.string.feed_event_error_title, draft.copy(title = " ab ").problem(now, null))
        assertEquals(R.string.feed_event_error_start, draft.copy(startsAt = null).problem(now, null))
        assertEquals(R.string.feed_event_error_past, draft.copy(startsAt = now - 1).problem(now, null))
        // An event that already started can still be edited if its start is left alone.
        assertNull(draft.copy(startsAt = now - 1).problem(now, now - 1))
        assertEquals(R.string.feed_event_error_end, draft.copy(endsAt = start).problem(now, null))
        assertEquals(R.string.feed_event_error_long, draft.copy(endsAt = start + 31 * 86_400_000L).problem(now, null))
    }
}
