package com.zolie.app

import com.zolie.app.feature.today.BUNDLED_PROVINCES
import com.zolie.app.feature.today.ProvinceDto
import com.zolie.app.feature.today.ProvinceRules
import com.zolie.app.feature.today.TodayCard
import com.zolie.app.feature.today.TodaySettings
import com.zolie.app.feature.today.TodaySettingsRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TodaySettingsRulesTest {
    private val cards = TodayCard.entries.toList()

    @Test
    fun savedOrderDropsUnknownAndRepeatedCardsAndAppendsNewOnes() {
        val order = TodaySettingsRules.parseOrder("gold, weather,lottery,gold")
        assertEquals(listOf(TodayCard.GOLD, TodayCard.WEATHER), order.take(2))
        assertEquals(cards.size, order.size)
        assertEquals(cards - TodayCard.GOLD - TodayCard.WEATHER, order.drop(2))
        assertEquals(cards, TodaySettingsRules.parseOrder(null))
        assertEquals(cards, TodaySettingsRules.parseOrder(""))
    }

    @Test
    fun encodingRoundTrips() {
        val reversed = cards.reversed()
        assertEquals(reversed, TodaySettingsRules.parseOrder(TodaySettingsRules.encode(reversed)))
        val hidden = setOf(TodayCard.FUEL, TodayCard.AIR)
        assertEquals(hidden, TodaySettingsRules.parseHidden(TodaySettingsRules.encode(hidden)))
        assertEquals(emptySet<TodayCard>(), TodaySettingsRules.parseHidden(null))
    }

    @Test
    fun movingACardClampsTheTarget() {
        assertEquals(cards[2], TodaySettingsRules.move(cards, 2, 0).first())
        assertEquals(cards[0], TodaySettingsRules.move(cards, 0, 99).last())
        assertEquals(cards, TodaySettingsRules.move(cards, -1, 2))
        assertEquals(cards, TodaySettingsRules.move(cards, 99, 2))
        assertEquals(cards, TodaySettingsRules.move(cards, 3, 3))
    }

    @Test
    fun visibleCardsKeepTheOrderWithoutHiddenOnes() {
        val settings = TodaySettings(order = cards.reversed(), hidden = setOf(TodayCard.GOLD))
        assertEquals(cards.reversed() - TodayCard.GOLD, settings.visibleCards)
    }

    @Test
    fun nearestProvinceInsideCambodia() {
        assertEquals("12", ProvinceRules.nearest(11.57, 104.90, BUNDLED_PROVINCES)?.code)
        assertEquals("17", ProvinceRules.nearest(13.36, 103.86, BUNDLED_PROVINCES)?.code)
    }

    @Test
    fun outsideCambodiaOrWithoutCoordinatesGivesNothing() {
        assertNull(ProvinceRules.nearest(1.35, 103.82, BUNDLED_PROVINCES))
        assertNull(ProvinceRules.nearest(11.57, 104.90, listOf(ProvinceDto("12"), ProvinceDto("1", lat = 11.57))))
        val mixed = listOf(ProvinceDto("x"), ProvinceDto("y", lat = 12.0, lon = 105.0))
        assertEquals("y", ProvinceRules.nearest(11.57, 104.90, mixed)?.code)
    }

    @Test
    fun bundledProvincesAreTheTwentyFive() {
        assertEquals(25, BUNDLED_PROVINCES.size)
        assertEquals((1..25).map(Int::toString).toSet(), BUNDLED_PROVINCES.map { it.code }.toSet())
        assertEquals(ProvinceRules.DEFAULT_CODE, BUNDLED_PROVINCES.first().code)
    }
}
