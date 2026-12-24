package com.zolie.app

import com.zolie.app.feature.today.TodayCacheRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class TodayCacheRulesTest {
    @Test
    fun sampleAndLiveAnswersNeverShareAKey() {
        assertNotEquals(TodayCacheRules.dataKey(TodayCacheRules.LIVE, "12"), TodayCacheRules.dataKey(TodayCacheRules.SAMPLE, "12"))
        assertNotEquals(TodayCacheRules.savedAtKey(TodayCacheRules.LIVE, null), TodayCacheRules.savedAtKey(TodayCacheRules.SAMPLE, null))
    }

    @Test
    fun oldUntaggedKeysAreNeverRead() {
        val live = TodayCacheRules.dataKey(TodayCacheRules.LIVE, "12")
        assertNotEquals(TodayCacheRules.legacyDataKey("12"), live)
        assertEquals("today_12", TodayCacheRules.legacyDataKey("12"))
        assertEquals("today_live_auto", TodayCacheRules.dataKey(TodayCacheRules.source(false), null))
        assertEquals("today_sample_auto", TodayCacheRules.dataKey(TodayCacheRules.source(true), null))
    }
}
