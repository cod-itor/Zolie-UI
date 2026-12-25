package com.zolie.app

import androidx.compose.ui.unit.dp
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.network.dto.UserSummaryDto
import com.zolie.app.feature.home.CleanClipsRules
import com.zolie.app.feature.home.HomeLayout
import com.zolie.app.feature.home.HomeModule
import com.zolie.app.feature.home.HomePrefsRules
import com.zolie.app.feature.home.HomeStyleModules
import com.zolie.app.feature.home.HomeStyleRules
import com.zolie.app.feature.home.HomeStyleSpacing
import com.zolie.app.feature.home.LivelyRules
import com.zolie.app.feature.home.MixedModule
import com.zolie.app.feature.home.MixedRules
import com.zolie.app.feature.home.TodayTile
import com.zolie.app.feature.today.CurrentWeatherDto
import com.zolie.app.feature.today.ExchangeDto
import com.zolie.app.feature.today.GoldDto
import com.zolie.app.feature.today.ProvinceDto
import com.zolie.app.feature.today.RateDto
import com.zolie.app.feature.today.TodayDto
import com.zolie.app.feature.today.WeatherDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeStylesRulesTest {
    private fun user(
        id: String = "a",
        follow: String? = "none",
        isMe: Boolean? = null,
        active: Boolean? = null,
        unseen: Boolean? = null
    ) = UserSummaryDto(id = id, username = id, displayName = id, followStatus = follow, isMe = isMe, hasActiveStory = active, hasUnseenStory = unseen)

    private fun post(
        author: UserSummaryDto = user(),
        mine: Boolean = false,
        likes: Int = 0,
        hide: Boolean = false,
        liked: Boolean = false,
        reaction: String? = null,
        top: List<String> = emptyList(),
        bg: String? = null
    ) = PostDto(
        id = "p", type = "text", visibility = "public", author = author, createdAt = "2026-01-01T00:00:00Z",
        isMine = mine, likeCount = likes, hideLikeCount = hide, likedByMe = liked, myReaction = reaction,
        topReactions = top, textBackground = bg
    )

    // --- layoutOf & prefs rules ---
    @Test
    fun classicNotMigratedBecomesClean() = assertEquals(HomeLayout.CLEAN, HomePrefsRules.layoutOf("CLASSIC", migrated = false))

    @Test
    fun classicMigratedStaysClassic() = assertEquals(HomeLayout.CLASSIC, HomePrefsRules.layoutOf("CLASSIC", migrated = true))

    @Test
    fun nullAndUnknownAreClean() {
        assertEquals(HomeLayout.CLEAN, HomePrefsRules.layoutOf(null, migrated = true))
        assertEquals(HomeLayout.CLEAN, HomePrefsRules.layoutOf(null, migrated = false))
        assertEquals(HomeLayout.CLEAN, HomePrefsRules.layoutOf("NOPE", migrated = true))
    }

    @Test
    fun legacyNamesMap() {
        assertEquals(HomeLayout.MOSAIC, HomePrefsRules.layoutOf("COMPACT", true))
        assertEquals(HomeLayout.MOSAIC, HomePrefsRules.layoutOf("COMPACT", false))
        assertEquals(HomeLayout.FOCUS, HomePrefsRules.layoutOf("GALLERY", true))
        assertEquals(HomeLayout.FOCUS, HomePrefsRules.layoutOf("GALLERY", false))
    }

    @Test
    fun everyLayoutRoundTrips() {
        HomeLayout.entries.filter { it != HomeLayout.CLASSIC }.forEach {
            assertEquals(it, HomePrefsRules.layoutOf(it.name, migrated = false))
            assertEquals(it, HomePrefsRules.layoutOf(it.name, migrated = true))
        }
        assertEquals(HomeLayout.CLASSIC, HomePrefsRules.layoutOf("CLASSIC", true))
    }

    @Test
    fun needsDefaultMigrationOnlyForUnmigratedClassic() {
        assertTrue(HomePrefsRules.needsDefaultMigration("CLASSIC", migrated = false))
        assertFalse(HomePrefsRules.needsDefaultMigration("CLASSIC", migrated = true))
        assertFalse(HomePrefsRules.needsDefaultMigration("MOSAIC", migrated = false))
        assertFalse(HomePrefsRules.needsDefaultMigration(null, migrated = false))
    }

    @Test
    fun edgeToEdgeAndNeutralLook() {
        HomeLayout.entries.forEach {
            assertEquals(it == HomeLayout.CLEAN || it == HomeLayout.PHOTO, HomePrefsRules.isEdgeToEdge(it))
            assertEquals(it == HomeLayout.CLEAN, HomePrefsRules.usesNeutralLook(it))
        }
    }

    @Test
    fun spacing() {
        assertEquals(0.dp, HomeStyleSpacing.itemGap(HomeLayout.CLEAN))
        assertEquals(10.dp, HomeStyleSpacing.itemGap(HomeLayout.PHOTO))
        listOf(HomeLayout.LIVELY, HomeLayout.MIXED, HomeLayout.CLASSIC, HomeLayout.MOSAIC, HomeLayout.FOCUS)
            .forEach { assertEquals(16.dp, HomeStyleSpacing.itemGap(it)) }
    }

    @Test
    fun modulesForDropsClipsOnlyInClean() {
        val all = HomeModule.entries.toList()
        assertEquals(all.filterNot { it == HomeModule.CLIPS }, HomeStyleModules.modulesFor(HomeLayout.CLEAN, all))
        HomeLayout.entries.filter { it != HomeLayout.CLEAN }.forEach {
            assertEquals(all, HomeStyleModules.modulesFor(it, all))
        }
        assertTrue(HomeStyleModules.usesClipRows(HomeLayout.CLEAN))
        assertFalse(HomeStyleModules.usesClipRows(HomeLayout.MIXED))
    }

    // --- CleanClipsRules ---
    @Test
    fun cleanRowsEmptyForNothing() {
        assertTrue(CleanClipsRules.rows(0, 8).isEmpty())
        assertTrue(CleanClipsRules.rows(20, 0).isEmpty())
        assertTrue(CleanClipsRules.rows(-1, 5).isEmpty())
    }

    @Test
    fun cleanRowsEverySixPostsFourClips() {
        val rows = CleanClipsRules.rows(postCount = 30, clipCount = 12)
        assertEquals(listOf(5, 11, 17), rows.keys.toList())
        assertEquals(0..3, rows[5])
        assertEquals(4..7, rows[11])
        assertEquals(8..11, rows[17])
    }

    @Test
    fun cleanRowsStopWhenClipsRunOut() {
        val rows = CleanClipsRules.rows(postCount = 60, clipCount = 6)
        assertEquals(listOf(5, 11), rows.keys.toList())
        assertEquals(0..3, rows[5])
        assertEquals(4..5, rows[11])
    }

    @Test
    fun cleanRowsFewPostsGiveSingleRowAfterLast() {
        val rows = CleanClipsRules.rows(postCount = 3, clipCount = 20)
        assertEquals(1, rows.size)
        assertEquals(0..3, rows[2])
    }

    @Test
    fun cleanRowsNeverShareAnIndex() {
        for (posts in 1..40) for (clips in 1..30) {
            val rows = CleanClipsRules.rows(posts, clips)
            assertEquals(rows.keys.size, rows.keys.toSet().size)
            assertTrue(rows.keys.all { it in 0 until posts })
        }
    }

    // --- MixedRules ---
    @Test
    fun mixedPlacementInEnumOrderAtEveryThird() {
        val all = MixedModule.entries.reversed() // order given must not matter
        val p = MixedRules.placement(20, all)
        assertEquals(mapOf(0 to MixedModule.CLIPS, 3 to MixedModule.TODAY, 6 to MixedModule.PEOPLE, 9 to MixedModule.WEEKEND), p)
    }

    @Test
    fun mixedPlacementSkipsMissingModules() {
        val p = MixedRules.placement(20, listOf(MixedModule.PEOPLE, MixedModule.CLIPS))
        assertEquals(mapOf(0 to MixedModule.CLIPS, 3 to MixedModule.PEOPLE), p)
    }

    @Test
    fun mixedPlacementNothingPastLastPost() {
        val p = MixedRules.placement(4, MixedModule.entries)
        assertEquals(mapOf(0 to MixedModule.CLIPS, 3 to MixedModule.TODAY), p)
        assertTrue(MixedRules.placement(0, MixedModule.entries).isEmpty())
        assertEquals(mapOf(0 to MixedModule.CLIPS), MixedRules.placement(1, MixedModule.entries))
    }

    @Test
    fun mixedPlacementNoRepeats() {
        val p = MixedRules.placement(50, MixedModule.entries + MixedModule.entries)
        assertEquals(p.values.size, p.values.toSet().size)
        assertTrue(MixedRules.placement(10, emptyList()).isEmpty())
    }

    // --- todayTiles ---
    private fun today(
        temp: Double? = null,
        rates: List<RateDto>? = null,
        gold: Double? = null
    ) = TodayDto(
        province = ProvinceDto(code = "PP", nameEn = "Phnom Penh", nameKm = "ភ្នំពេញ"),
        weather = temp?.let { WeatherDto(current = CurrentWeatherDto(tempC = it)) },
        exchange = rates?.let { ExchangeDto(rates = it) },
        gold = gold?.let { GoldDto(usdPerChi = it) }
    )

    @Test
    fun todayTilesNullIsEmpty() = assertTrue(MixedRules.todayTiles(null, false).isEmpty())

    @Test
    fun todayTilesOnlyForPresentData() {
        assertTrue(MixedRules.todayTiles(TodayDto(), false).isEmpty())
        val tiles = MixedRules.todayTiles(today(temp = 31.6), false)
        assertEquals(listOf<TodayTile>(TodayTile.Weather("Phnom Penh", 32)), tiles)
        assertEquals(listOf<TodayTile>(TodayTile.Gold(250.5)), MixedRules.todayTiles(today(gold = 250.5), false))
    }

    @Test
    fun todayTilesAllThreeInOrderAndKhmerPlace() {
        val tiles = MixedRules.todayTiles(
            today(temp = 30.0, rates = listOf(RateDto("EUR", 4500.0), RateDto("USD", 4100.0)), gold = 300.0),
            khmer = true
        )
        assertEquals(listOf(TodayTile.Weather("ភ្នំពេញ", 30), TodayTile.Exchange(4100.0), TodayTile.Gold(300.0)), tiles)
    }

    @Test
    fun todayTilesUsdNeedsKhrAndMatchesCaseInsensitively() {
        assertTrue(MixedRules.todayTiles(today(rates = listOf(RateDto("USD", null))), false).isEmpty())
        assertTrue(MixedRules.todayTiles(today(rates = listOf(RateDto("EUR", 4500.0))), false).isEmpty())
        assertEquals(listOf<TodayTile>(TodayTile.Exchange(4000.0)), MixedRules.todayTiles(today(rates = listOf(RateDto("usd", 4000.0))), false))
    }

    // --- LivelyRules ---
    @Test
    fun bubblesYoursFirstThenTop() {
        assertEquals(listOf("🔥", "😂", "💜"), LivelyRules.bubbles(post(reaction = "🔥", top = listOf("😂", "🔥", "💜", "😮"))))
    }

    @Test
    fun bubblesMaxThree() {
        assertEquals(3, LivelyRules.bubbles(post(top = listOf("a", "b", "c", "d", "e"), likes = 5)).size)
    }

    @Test
    fun bubblesLikedWithoutReactionIsHeart() {
        assertEquals(listOf("💜", "😂"), LivelyRules.bubbles(post(liked = true, top = listOf("💜", "😂"))))
    }

    @Test
    fun bubblesHeartFallbackOnlyWhenLikedAndNothingElse() {
        assertEquals(listOf("💜"), LivelyRules.bubbles(post(likes = 2)))
        assertTrue(LivelyRules.bubbles(post(likes = 0)).isEmpty())
        assertEquals(listOf("😂"), LivelyRules.bubbles(post(likes = 2, top = listOf("😂"))))
    }

    @Test
    fun posterBackground() {
        assertEquals("sunset", LivelyRules.posterBackground(post(bg = "sunset")))
        assertEquals("lotus", LivelyRules.posterBackground(post(bg = null)))
        assertEquals("lotus", LivelyRules.posterBackground(post(bg = "  ")))
    }

    // --- HomeStyleRules ---
    @Test
    fun showsFollowOnlyForNoneAndNotMe() {
        assertTrue(HomeStyleRules.showsFollow(post(), myId = "me"))
        assertFalse(HomeStyleRules.showsFollow(post(author = user(follow = "following")), "me"))
        assertFalse(HomeStyleRules.showsFollow(post(author = user(follow = "requested")), "me"))
        assertFalse(HomeStyleRules.showsFollow(post(author = user(follow = null)), "me"))
        assertFalse(HomeStyleRules.showsFollow(post(mine = true), "me"))
        assertFalse(HomeStyleRules.showsFollow(post(author = user(id = "me")), "me"))
        assertFalse(HomeStyleRules.showsFollow(post(author = user(isMe = true)), "me"))
        assertTrue(HomeStyleRules.showsFollow(post(author = user(isMe = false)), null))
    }

    @Test
    fun ringsAndOpensStory() {
        assertTrue(HomeStyleRules.ringsAuthor(user(unseen = true)))
        assertFalse(HomeStyleRules.ringsAuthor(user(unseen = false, active = true)))
        assertFalse(HomeStyleRules.ringsAuthor(user()))
        assertTrue(HomeStyleRules.opensStory(user(active = true)))
        assertTrue(HomeStyleRules.opensStory(user(unseen = true)))
        assertFalse(HomeStyleRules.opensStory(user(active = false, unseen = false)))
        assertFalse(HomeStyleRules.opensStory(user()))
    }

    @Test
    fun othersAfterFriend() {
        assertEquals(4, HomeStyleRules.othersAfterFriend(5, 1))
        assertEquals(4, HomeStyleRules.othersAfterFriend(5, 3))
        assertEquals(5, HomeStyleRules.othersAfterFriend(5, 0))
        assertEquals(0, HomeStyleRules.othersAfterFriend(1, 1))
        assertEquals(0, HomeStyleRules.othersAfterFriend(0, 2))
    }

    @Test
    fun showsLikes() {
        assertTrue(HomeStyleRules.showsLikes(post(likes = 3)))
        assertFalse(HomeStyleRules.showsLikes(post(likes = 0)))
        assertFalse(HomeStyleRules.showsLikes(post(likes = 3, hide = true)))
        assertTrue(HomeStyleRules.showsLikes(post(likes = 3, hide = true, mine = true)))
        assertFalse(HomeStyleRules.showsLikes(post(likes = 0, hide = true, mine = true)))
    }
}
