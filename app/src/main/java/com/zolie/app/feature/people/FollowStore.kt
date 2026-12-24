package com.zolie.app.feature.people

import androidx.compose.runtime.mutableStateMapOf
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.dto.FollowStatusValues
import com.zolie.app.core.network.dto.UserSummaryDto
import com.zolie.app.core.ui.OptimisticToggles
import kotlinx.coroutines.CoroutineScope

/**
 * The follow status of every person seen in this session, shared by all screens,
 * so following someone in one list updates their profile, their clips and every other list.
 */
class FollowStore(
    scope: CoroutineScope,
    private val repository: PeopleRepository,
    private val onFollowingCountChange: (Int) -> Unit = {}
) {
    private val statuses = mutableStateMapOf<String, String>()
    private val toggles = OptimisticToggles<String>(scope)

    fun status(userId: String, fallback: String?): String = statuses[userId] ?: fallback ?: FollowStatusValues.NONE

    /** Takes fresh server values, except for people with a follow request still in flight. */
    fun absorb(users: List<UserSummaryDto>) = users.forEach { absorb(it.id, it.followStatus) }

    fun absorb(userId: String, status: String?) {
        if (status != null && !toggles.isBusy(userId) && statuses[userId] != status) statuses[userId] = status
    }

    fun toggle(
        userId: String,
        fallback: String?,
        isPrivate: Boolean = false,
        onRequested: () -> Unit = {},
        onError: (AppError) -> Unit
    ) {
        val current = status(userId, fallback)
        val following = current == FollowStatusValues.NONE
        val optimistic = when {
            !following -> FollowStatusValues.NONE
            isPrivate -> FollowStatusValues.REQUESTED
            else -> FollowStatusValues.FOLLOWING
        }
        toggles.toggle(
            key = userId,
            current = current,
            optimistic = optimistic,
            apply = { statuses[userId] = it },
            request = {
                val result = if (following) repository.follow(userId) else repository.unfollow(userId)
                if (result is ApiResult.Success) {
                    val next = result.data.followStatus
                    statuses[userId] = next
                    val delta = followerDelta(current, next)
                    if (delta != 0) onFollowingCountChange(delta)
                    if (following && next == FollowStatusValues.REQUESTED) onRequested()
                }
                result
            },
            onError = onError
        )
    }

    suspend fun followMany(userIds: List<String>): ApiResult<Unit> {
        if (userIds.isEmpty()) return ApiResult.Success(Unit)
        return when (val result = repository.followMany(userIds)) {
            is ApiResult.Success -> {
                result.data.results.forEach { statuses[it.userId] = it.followStatus }
                if (result.data.following > 0) onFollowingCountChange(result.data.following)
                ApiResult.Success(Unit)
            }
            is ApiResult.Failure -> result
        }
    }
}

/** How a follower count moves between two statuses (only "following" counts). */
fun followerDelta(from: String?, to: String?): Int =
    (if (to == FollowStatusValues.FOLLOWING) 1 else 0) - (if (from == FollowStatusValues.FOLLOWING) 1 else 0)
