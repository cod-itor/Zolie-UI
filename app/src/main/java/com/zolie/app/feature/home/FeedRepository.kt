package com.zolie.app.feature.home

import android.content.Context
import com.zolie.app.R
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.api.FeedApi
import com.zolie.app.core.network.api.PostsApi
import com.zolie.app.core.network.api.SearchApi
import com.zolie.app.core.network.dto.CommentDto
import com.zolie.app.core.network.dto.CreateCommentRequestDto
import com.zolie.app.core.network.dto.CreatePostRequestDto
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.LikeResponseDto
import com.zolie.app.core.network.dto.PlaceDto
import com.zolie.app.core.network.dto.PollDto
import com.zolie.app.core.network.dto.PollVoteRequestDto
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.network.dto.ReactionRequestDto
import com.zolie.app.core.network.dto.SaveResponseDto
import com.zolie.app.core.network.dto.SavedItemDto
import com.zolie.app.core.network.dto.UserSummaryDto
import com.zolie.app.core.network.safeApiCall
import com.zolie.app.core.network.safeEmptyApiCall
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlinx.serialization.json.Json

class FeedRepository(
    private val feedApi: FeedApi,
    private val json: Json,
    private val postsApi: PostsApi? = null,
    private val searchApi: SearchApi? = null
) {
    suspend fun loadFeed(
        isGuest: Boolean,
        cursor: String? = null,
        limit: Int = 20
    ): ApiResult<CursorPageDto<PostDto>> = safeApiCall(json) {
        if (isGuest) {
            feedApi.publicFeed(cursor = cursor, limit = limit)
        } else {
            feedApi.home(cursor = cursor, limit = limit)
        }
    }

    suspend fun createPost(request: CreatePostRequestDto): ApiResult<PostDto> {
        val api = postsApi ?: return ApiResult.Failure(AppError.Unexpected("Posts API unavailable"))
        return safeApiCall(json) { api.createPost(request) }
    }

    suspend fun deletePost(postId: String): ApiResult<Unit> {
        val api = postsApi ?: return ApiResult.Failure(AppError.Unexpected("Posts API unavailable"))
        return safeEmptyApiCall(json) { api.deletePost(postId) }
    }

    suspend fun toggleLike(postId: String, currentlyLiked: Boolean): ApiResult<LikeResponseDto> {
        val api = postsApi ?: return ApiResult.Failure(AppError.Unexpected("Posts API unavailable"))
        return safeApiCall(json) {
            if (currentlyLiked) {
                api.unlikePost(postId)
            } else {
                api.likePost(postId, ReactionRequestDto(reaction = "💜"))
            }
        }
    }

    suspend fun reactToPost(postId: String, reaction: String): ApiResult<LikeResponseDto> {
        val api = postsApi ?: return ApiResult.Failure(AppError.Unexpected("Posts API unavailable"))
        return safeApiCall(json) { api.likePost(postId, ReactionRequestDto(reaction = reaction)) }
    }

    suspend fun unlikePost(postId: String): ApiResult<LikeResponseDto> {
        val api = postsApi ?: return ApiResult.Failure(AppError.Unexpected("Posts API unavailable"))
        return safeApiCall(json) { api.unlikePost(postId) }
    }

    suspend fun toggleSave(postId: String, currentlySaved: Boolean): ApiResult<SaveResponseDto> {
        val api = postsApi ?: return ApiResult.Failure(AppError.Unexpected("Posts API unavailable"))
        return safeApiCall(json) {
            if (currentlySaved) api.unsavePost(postId) else api.savePost(postId)
        }
    }

    suspend fun listComments(postId: String): ApiResult<CursorPageDto<CommentDto>> {
        val api = postsApi ?: return ApiResult.Failure(AppError.Unexpected("Posts API unavailable"))
        return safeApiCall(json) { api.listComments(postId) }
    }

    suspend fun addComment(postId: String, text: String): ApiResult<CommentDto> {
        val api = postsApi ?: return ApiResult.Failure(AppError.Unexpected("Posts API unavailable"))
        return safeApiCall(json) { api.addComment(postId, CreateCommentRequestDto(text = text.trim())) }
    }

    suspend fun votePoll(postId: String, optionId: String): ApiResult<PollDto> {
        val api = postsApi ?: return ApiResult.Failure(AppError.Unexpected("Posts API unavailable"))
        return safeApiCall(json) { api.votePoll(postId, PollVoteRequestDto(optionId = optionId)) }
    }

    suspend fun listUserPosts(userId: String): ApiResult<CursorPageDto<PostDto>> {
        val api = postsApi ?: return ApiResult.Failure(AppError.Unexpected("Posts API unavailable"))
        return safeApiCall(json) { api.listUserPosts(userId) }
    }

    suspend fun listSaved(): ApiResult<CursorPageDto<SavedItemDto>> {
        val api = postsApi ?: return ApiResult.Failure(AppError.Unexpected("Posts API unavailable"))
        return safeApiCall(json) { api.listSaved() }
    }

    suspend fun searchUsers(query: String): ApiResult<CursorPageDto<UserSummaryDto>> {
        val api = searchApi ?: return ApiResult.Failure(AppError.Unexpected("Search API unavailable"))
        return safeApiCall(json) { api.searchUsers(query = query.trim()) }
    }

    suspend fun searchPosts(query: String): ApiResult<CursorPageDto<PostDto>> {
        val api = searchApi ?: return ApiResult.Failure(AppError.Unexpected("Search API unavailable"))
        return safeApiCall(json) { api.searchPosts(query = query.trim()) }
    }

    suspend fun searchPlaces(query: String): ApiResult<CursorPageDto<PlaceDto>> {
        val api = searchApi ?: return ApiResult.Failure(AppError.Unexpected("Search API unavailable"))
        return safeApiCall(json) { api.searchPlaces(query = query.trim()) }
    }
}

enum class RelativeTimeUnit {
    NOW,
    MINUTES,
    HOURS,
    DAYS,
    WEEKS
}

data class RelativeTime(
    val unit: RelativeTimeUnit,
    val value: Long
)

object RelativeTimeFormatter {
    private val ISO_PATTERNS = listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss'Z'"
    )

    fun relativeTime(isoInstant: String, nowMillis: Long = System.currentTimeMillis()): RelativeTime? {
        val parsedMillis = parseIsoMillis(isoInstant) ?: return null
        val diffSeconds = ((nowMillis - parsedMillis) / 1000L).coerceAtLeast(0L)
        return when {
            diffSeconds < 60L -> RelativeTime(RelativeTimeUnit.NOW, 0L)
            diffSeconds < 3600L -> RelativeTime(RelativeTimeUnit.MINUTES, diffSeconds / 60L)
            diffSeconds < 86_400L -> RelativeTime(RelativeTimeUnit.HOURS, diffSeconds / 3600L)
            diffSeconds < 604_800L -> RelativeTime(RelativeTimeUnit.DAYS, diffSeconds / 86_400L)
            else -> RelativeTime(RelativeTimeUnit.WEEKS, diffSeconds / 604_800L)
        }
    }

    fun format(context: Context, isoInstant: String, nowMillis: Long = System.currentTimeMillis()): String {
        val time = relativeTime(isoInstant, nowMillis) ?: return ""
        return when (time.unit) {
            RelativeTimeUnit.NOW -> context.getString(R.string.time_now)
            RelativeTimeUnit.MINUTES -> context.getString(R.string.time_minutes_short, time.value)
            RelativeTimeUnit.HOURS -> context.getString(R.string.time_hours_short, time.value)
            RelativeTimeUnit.DAYS -> context.getString(R.string.time_days_short, time.value)
            RelativeTimeUnit.WEEKS -> context.getString(R.string.time_weeks_short, time.value)
        }
    }

    fun parseIsoMillis(raw: String): Long? {
        val trimmed = raw.trim()
        // Trim fractional nanoseconds down to milliseconds for SimpleDateFormat on API 24+
        val normalized = trimmed.replace(Regex("\\.(\\d{3})\\d+Z$"), ".$1Z")
        for (pattern in ISO_PATTERNS) {
            val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
                isLenient = false
            }
            val parsed = runCatching { sdf.parse(normalized)?.time }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }
}