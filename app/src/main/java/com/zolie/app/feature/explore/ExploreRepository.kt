package com.zolie.app.feature.explore

import android.content.Context
import com.zolie.app.core.di.AppContainer
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.api.ExploreApi
import com.zolie.app.core.network.api.HashtagsApi
import com.zolie.app.core.network.api.SearchApi
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.ExploreItemDto
import com.zolie.app.core.network.dto.HashtagDto
import com.zolie.app.core.network.dto.HashtagFollowDto
import com.zolie.app.core.network.dto.InterestChipDto
import com.zolie.app.core.network.dto.PlaceDto
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.network.dto.ReelDto
import com.zolie.app.core.network.dto.UserSummaryDto
import com.zolie.app.core.network.safeApiCall
import kotlinx.serialization.json.Json

class ExploreRepository(
    private val exploreApi: ExploreApi,
    private val searchApi: SearchApi,
    private val hashtagsApi: HashtagsApi,
    private val json: Json
) {
    suspend fun explore(interest: Int?, cursor: String?): ApiResult<CursorPageDto<ExploreItemDto>> =
        safeApiCall(json) { exploreApi.explore(interest, cursor, GRID) }
    suspend fun chips(): ApiResult<List<InterestChipDto>> = safeApiCall(json) { exploreApi.listInterestChips() }

    suspend fun users(query: String, cursor: String?): ApiResult<CursorPageDto<UserSummaryDto>> =
        safeApiCall(json) { searchApi.searchUsersPage(query, cursor = cursor, limit = LIST) }
    suspend fun posts(query: String, cursor: String?): ApiResult<CursorPageDto<PostDto>> =
        safeApiCall(json) { searchApi.searchPostsPage(query, cursor = cursor, limit = GRID) }
    suspend fun clips(query: String, cursor: String?): ApiResult<CursorPageDto<ReelDto>> =
        safeApiCall(json) { searchApi.searchReels(query, cursor = cursor, limit = GRID) }
    suspend fun tags(query: String, cursor: String?): ApiResult<CursorPageDto<HashtagDto>> =
        safeApiCall(json) { searchApi.searchHashtags(query, cursor = cursor, limit = LIST) }

    /** Places come as one page: the search has no cursor for them. */
    suspend fun places(query: String): ApiResult<CursorPageDto<PlaceDto>> =
        safeApiCall(json) { searchApi.searchPlaces(query, limit = 50).copy(nextCursor = null) }

    suspend fun tagPosts(tag: String, cursor: String?): ApiResult<CursorPageDto<PostDto>> =
        safeApiCall(json) { hashtagsApi.listPosts(tag, cursor, GRID) }
    suspend fun tagClips(tag: String, cursor: String?): ApiResult<CursorPageDto<ReelDto>> =
        safeApiCall(json) { hashtagsApi.listReels(tag, cursor, GRID) }
    suspend fun followedTags(): ApiResult<List<HashtagDto>> = safeApiCall(json) { hashtagsApi.listFollowed() }
    suspend fun setTagFollowed(tag: String, followed: Boolean): ApiResult<HashtagFollowDto> =
        safeApiCall(json) { if (followed) hashtagsApi.follow(tag) else hashtagsApi.unfollow(tag) }

    private companion object {
        const val GRID = 24
        const val LIST = 20
    }
}

fun AppContainer.exploreRepository() = ExploreRepository(exploreApi, searchApi, hashtagsApi, json)

/** Recent searches stay on this phone, separately for each account. */
interface RecentSearches {
    fun load(): List<String>
    fun save(items: List<String>)
}

class StoredRecentSearches(context: Context, userId: String?) : RecentSearches {
    private val store = context.applicationContext.getSharedPreferences("recent_searches", Context.MODE_PRIVATE)
    private val key = "recent_${userId ?: "guest"}"

    override fun load(): List<String> = store.getString(key, null)?.split('\n')?.filter { it.isNotBlank() }.orEmpty()
    override fun save(items: List<String>) {
        store.edit().putString(key, items.joinToString("\n")).apply()
    }
}

/** Newest first, no repeats, at most ten. */
fun addRecent(items: List<String>, query: String): List<String> {
    val clean = query.replace('\n', ' ').trim()
    if (clean.length < 2) return items
    return (listOf(clean) + items.filterNot { it.equals(clean, ignoreCase = true) }).take(10)
}
