package com.zolie.app.feature.people

import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.api.CollectionsApi
import com.zolie.app.core.network.api.ExploreApi
import com.zolie.app.core.network.api.PostsApi
import com.zolie.app.core.network.api.ProfilesApi
import com.zolie.app.core.network.api.ReelsApi
import com.zolie.app.core.network.api.ReportsApi
import com.zolie.app.core.network.dto.BulkFollowRequestDto
import com.zolie.app.core.network.dto.BulkFollowResponseDto
import com.zolie.app.core.network.dto.CollectionDto
import com.zolie.app.core.network.dto.CollectionItemRequestDto
import com.zolie.app.core.network.dto.CollectionRequestDto
import com.zolie.app.core.network.dto.CreateReportRequestDto
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.FollowResponseDto
import com.zolie.app.core.network.dto.MuteDto
import com.zolie.app.core.network.dto.MuteRequestDto
import com.zolie.app.core.network.dto.MuteStateDto
import com.zolie.app.core.network.dto.OnboardingSuggestionsDto
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.network.dto.ProfileDto
import com.zolie.app.core.network.dto.ReelDto
import com.zolie.app.core.network.dto.ReportDto
import com.zolie.app.core.network.dto.SavedItemDto
import com.zolie.app.core.network.dto.SuggestionsDto
import com.zolie.app.core.network.dto.UserSummaryDto
import com.zolie.app.core.network.safeApiCall
import com.zolie.app.core.network.safeEmptyApiCall
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.Json

class PeopleRepository(
    private val profilesApi: ProfilesApi,
    private val exploreApi: ExploreApi,
    private val reportsApi: ReportsApi,
    private val json: Json
) {
    suspend fun profile(username: String): ApiResult<ProfileDto> = safeApiCall(json) { profilesApi.getProfile(username) }

    suspend fun follow(userId: String): ApiResult<FollowResponseDto> = safeApiCall(json) { profilesApi.follow(userId) }
    suspend fun unfollow(userId: String): ApiResult<FollowResponseDto> = safeApiCall(json) { profilesApi.unfollow(userId) }
    suspend fun followMany(userIds: List<String>): ApiResult<BulkFollowResponseDto> =
        safeApiCall(json) { exploreApi.followMany(BulkFollowRequestDto(userIds)) }

    suspend fun followers(userId: String, cursor: String?): ApiResult<CursorPageDto<UserSummaryDto>> =
        safeApiCall(json) { profilesApi.listFollowers(userId, cursor, PEOPLE_PAGE) }
    suspend fun following(userId: String, cursor: String?): ApiResult<CursorPageDto<UserSummaryDto>> =
        safeApiCall(json) { profilesApi.listFollowing(userId, cursor, PEOPLE_PAGE) }
    suspend fun removeFollower(userId: String): ApiResult<Unit> = safeEmptyApiCall(json) { profilesApi.removeFollower(userId) }

    suspend fun followRequests(cursor: String?): ApiResult<CursorPageDto<UserSummaryDto>> =
        safeApiCall(json) { profilesApi.listFollowRequests(cursor, PEOPLE_PAGE) }
    suspend fun acceptRequest(userId: String): ApiResult<Unit> =
        safeEmptyApiCall(json) { profilesApi.acceptFollowRequest(userId) }
    suspend fun declineRequest(userId: String): ApiResult<Unit> =
        safeEmptyApiCall(json) { profilesApi.declineFollowRequest(userId) }

    suspend fun setBlocked(userId: String, blocked: Boolean): ApiResult<Unit> =
        safeEmptyApiCall(json) { if (blocked) profilesApi.block(userId) else profilesApi.unblock(userId) }
    suspend fun blocked(cursor: String?): ApiResult<CursorPageDto<UserSummaryDto>> =
        safeApiCall(json) { profilesApi.listBlocked(cursor, PEOPLE_PAGE) }

    suspend fun mute(userId: String, state: MuteStateDto): ApiResult<MuteDto> =
        safeApiCall(json) { profilesApi.mute(userId, MuteRequestDto(state.posts, state.stories, state.notes)) }
    suspend fun unmute(userId: String): ApiResult<Unit> = safeEmptyApiCall(json) { profilesApi.unmute(userId) }
    suspend fun muted(cursor: String?): ApiResult<CursorPageDto<MuteDto>> =
        safeApiCall(json) { profilesApi.listMuted(cursor, PEOPLE_PAGE) }

    suspend fun setRestricted(userId: String, restricted: Boolean): ApiResult<Unit> =
        safeEmptyApiCall(json) { if (restricted) profilesApi.restrict(userId) else profilesApi.unrestrict(userId) }
    suspend fun restricted(cursor: String?): ApiResult<CursorPageDto<UserSummaryDto>> =
        safeApiCall(json) { profilesApi.listRestricted(cursor, PEOPLE_PAGE) }

    suspend fun setCloseFriend(userId: String, closeFriend: Boolean): ApiResult<Unit> =
        safeEmptyApiCall(json) { if (closeFriend) profilesApi.addCloseFriend(userId) else profilesApi.removeCloseFriend(userId) }
    suspend fun closeFriends(cursor: String?): ApiResult<CursorPageDto<UserSummaryDto>> =
        safeApiCall(json) { profilesApi.listCloseFriends(cursor, PEOPLE_PAGE) }

    suspend fun suggested(limit: Int): ApiResult<SuggestionsDto> = safeApiCall(json) { exploreApi.suggestedUsers(limit) }
    suspend fun onboardingSuggestions(): ApiResult<OnboardingSuggestionsDto> =
        safeApiCall(json) { exploreApi.onboardingSuggestions() }

    suspend fun report(targetType: String, targetId: String, reason: String, details: String?): ApiResult<ReportDto> =
        safeApiCall(json) {
            reportsApi.createReport(CreateReportRequestDto(targetType, targetId, reason, details?.trim()?.takeIf { it.isNotEmpty() }))
        }

    private companion object {
        const val PEOPLE_PAGE = 30
    }
}

class ProfileContentRepository(
    private val postsApi: PostsApi,
    private val reelsApi: ReelsApi,
    private val collectionsApi: CollectionsApi,
    private val json: Json
) {
    suspend fun posts(userId: String, cursor: String?): ApiResult<CursorPageDto<PostDto>> = safeApiCall(json) {
        if (cursor != null) {
            postsApi.listUserPostsPage(userId, cursor, GRID_PAGE)
        } else {
            coroutineScope {
                val pinned = async { postsApi.listPinnedPosts(userId) }
                val page = postsApi.listUserPostsPage(userId, null, GRID_PAGE)
                page.copy(items = mergePinned(pinned.await(), page.items))
            }
        }
    }

    suspend fun clips(userId: String, cursor: String?): ApiResult<CursorPageDto<ReelDto>> =
        safeApiCall(json) { reelsApi.listUserReels(userId, cursor, GRID_PAGE) }

    suspend fun saved(type: String, cursor: String?): ApiResult<CursorPageDto<SavedItemDto>> =
        safeApiCall(json) { postsApi.listSavedPage(type, cursor, GRID_PAGE) }

    suspend fun post(id: String): ApiResult<PostDto> = safeApiCall(json) { postsApi.getPost(id) }

    suspend fun collections(): ApiResult<List<CollectionDto>> = safeApiCall(json) { collectionsApi.listCollections() }
    suspend fun createCollection(name: String): ApiResult<CollectionDto> =
        safeApiCall(json) { collectionsApi.createCollection(CollectionRequestDto(name.trim())) }
    suspend fun renameCollection(id: String, name: String): ApiResult<CollectionDto> =
        safeApiCall(json) { collectionsApi.renameCollection(id, CollectionRequestDto(name.trim())) }
    suspend fun deleteCollection(id: String): ApiResult<Unit> = safeEmptyApiCall(json) { collectionsApi.deleteCollection(id) }
    suspend fun collectionItems(id: String, cursor: String?): ApiResult<CursorPageDto<SavedItemDto>> =
        safeApiCall(json) { collectionsApi.listItems(id, cursor, GRID_PAGE) }
    suspend fun addToCollection(id: String, item: CollectionItemRequestDto): ApiResult<Unit> =
        safeEmptyApiCall(json) { collectionsApi.addItem(id, item) }
    suspend fun removeFromCollection(id: String, item: CollectionItemRequestDto): ApiResult<Unit> =
        safeEmptyApiCall(json) { collectionsApi.removeItem(id, item.postId, item.reelId) }

    private companion object {
        const val GRID_PAGE = 24
    }
}

/** Pinned posts first (marked), then the rest without duplicates. */
fun mergePinned(pinned: List<PostDto>, posts: List<PostDto>): List<PostDto> {
    val pinnedIds = pinned.mapTo(mutableSetOf()) { it.id }
    return pinned.map { it.copy(isPinned = true) } + posts.filterNot { it.id in pinnedIds }
}
