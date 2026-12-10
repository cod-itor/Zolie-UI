package com.zolie.app

import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.NetworkClient
import com.zolie.app.core.network.api.FeedApi
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.feature.home.FeedRepository
import com.zolie.app.feature.home.RelativeTimeFormatter
import java.util.Calendar
import java.util.TimeZone
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedRepositoryTest {
    private val json = NetworkClient.createJson()

    @Test
    fun selectsPublicFeedForGuestsAndHomeFeedForMembers() = runTest {
        var lastCalled = ""
        val fakeApi = object : FeedApi {
            override suspend fun home(cursor: String?, limit: Int?): CursorPageDto<PostDto> {
                lastCalled = "home"
                return CursorPageDto(items = emptyList(), nextCursor = null)
            }

            override suspend fun publicFeed(cursor: String?, limit: Int?): CursorPageDto<PostDto> {
                lastCalled = "public"
                return CursorPageDto(items = emptyList(), nextCursor = "next-1")
            }
        }
        val repo = FeedRepository(fakeApi, json)

        val guestResult = repo.loadFeed(isGuest = true)
        assertTrue(guestResult is ApiResult.Success)
        assertEquals("public", lastCalled)
        assertEquals("next-1", (guestResult as ApiResult.Success).data.nextCursor)

        val memberResult = repo.loadFeed(isGuest = false)
        assertTrue(memberResult is ApiResult.Success)
        assertEquals("home", lastCalled)
    }

    @Test
    fun formatsRelativeTimeAcrossUnits() {
        val now = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(2025, Calendar.DECEMBER, 3, 0, 0, 0)
        }.timeInMillis
        assertEquals("now", RelativeTimeFormatter.format("2025-12-02T23:59:30Z", now))
        assertEquals("5m", RelativeTimeFormatter.format("2025-12-02T23:54:30.123456Z", now))
        assertEquals("3h", RelativeTimeFormatter.format("2025-12-02T21:00:00Z", now))
        assertEquals("2d", RelativeTimeFormatter.format("2025-12-01T00:00:00Z", now))
        assertEquals("", RelativeTimeFormatter.format("invalid-date", now))
    }
}