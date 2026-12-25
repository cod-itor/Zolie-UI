package com.zolie.app.feature.home

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.UserAvatarCircle
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.dto.FollowStatusValues
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.network.dto.UserSummaryDto
import com.zolie.app.core.ui.callingName
import com.zolie.app.feature.feed.FeedEnv
import com.zolie.app.feature.feed.FeedRoute
import com.zolie.app.feature.people.LocalPeopleHost
import com.zolie.app.feature.people.PeopleMessage
import com.zolie.app.feature.people.resolve

/** Pure helpers shared by the Home styles. */
object HomeStyleRules {
    /** Follow shows only when the server says the viewer doesn't follow the author yet. */
    fun showsFollow(post: PostDto, myId: String?): Boolean =
        !post.isMine && post.author.id != myId && post.author.isMe != true && post.author.followStatus == FollowStatusValues.NONE

    fun ringsAuthor(user: UserSummaryDto): Boolean = user.hasUnseenStory == true

    fun opensStory(user: UserSummaryDto): Boolean = user.hasActiveStory == true || user.hasUnseenStory == true

    /** Likes beyond the named friend, for "Liked by X and N others". */
    fun othersAfterFriend(likeCount: Int, friends: Int): Int = (likeCount - friends.coerceAtMost(1)).coerceAtLeast(0)

    fun showsLikes(post: PostDto): Boolean = post.likeCount > 0 && (!post.hideLikeCount || post.isMine)
}

/** The author's photo; ringed when they have a story you haven't seen, and a tap opens it. */
@Composable
fun HomeAuthorAvatar(user: UserSummaryDto, size: Dp, env: FeedEnv, onAuthor: (() -> Unit)?, modifier: Modifier = Modifier) {
    val colors = ZolieTheme.colors
    val ringed = HomeStyleRules.ringsAuthor(user)
    val opensStory = HomeStyleRules.opensStory(user)
    val label = stringResource(if (opensStory) R.string.home_style_a11y_open_story else R.string.home_style_a11y_open_profile, user.displayName)
    val click: (() -> Unit)? = if (opensStory) ({ env.open(FeedRoute.Stories(listOf(user.id), user.id)) }) else onAuthor
    Box(
        modifier
            .clip(CircleShape)
            .then(if (ringed) Modifier.border(2.dp, Brush.linearGradient(listOf(colors.brandAccent, colors.brandPrimary)), CircleShape).padding(3.dp) else Modifier)
            .then(click?.let { Modifier.clickable(onClickLabel = label, role = Role.Button, onClick = it) } ?: Modifier)
    ) {
        UserAvatarCircle(avatarUrl = user.avatarUrl, displayName = user.displayName, size = if (ringed) size - 6.dp else size)
    }
}

/** A plain "Follow" link for authors you don't follow; it turns into "Following" once tapped. */
@Composable
fun HomeFollowText(user: UserSummaryDto, modifier: Modifier = Modifier) {
    val host = LocalPeopleHost.current
    val context = LocalContext.current
    val resources = LocalResources.current
    val colors = ZolieTheme.colors
    val status = host.follows.status(user.id, user.followStatus)
    val following = status != FollowStatusValues.NONE
    val label = stringResource(
        when (status) {
            FollowStatusValues.FOLLOWING -> R.string.action_following
            FollowStatusValues.REQUESTED -> R.string.people_requested
            else -> R.string.action_follow
        }
    )
    val description = stringResource(if (following) R.string.people_a11y_unfollow else R.string.people_a11y_follow, user.displayName)
    val toggle = {
        host.ifSignedIn {
            host.follows.toggle(
                userId = user.id,
                fallback = user.followStatus,
                isPrivate = false,
                onRequested = { host.showMessage(resources.getString(R.string.people_request_sent, user.displayName)) },
                onError = { host.showMessage(PeopleMessage.Error(it).resolve(context)) }
            )
        }
    }
    Text(
        label,
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
        color = if (following) colors.textSecondary else colors.brandPrimary,
        modifier = modifier
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = toggle)
            .semantics {
                contentDescription = description
                role = Role.Button
                onClick { toggle(); true }
            }
            .heightIn(min = 40.dp)
            .padding(horizontal = 8.dp, vertical = 10.dp)
    )
}

/** "Liked by X and N others", with X's photo, from the friends the server names, or a plain count. */
@Composable
fun HomeLikedByLine(post: PostDto, onClick: (() -> Unit)?, modifier: Modifier = Modifier, loved: Boolean = false) {
    if (!HomeStyleRules.showsLikes(post)) return
    val colors = ZolieTheme.colors
    val friend = post.friendsWhoReacted.firstOrNull()
    val text = if (friend != null) {
        val name = callingName(friend.displayName).ifBlank { friend.username }
        val others = HomeStyleRules.othersAfterFriend(post.likeCount, 1)
        when {
            loved && others > 0 -> pluralStringResource(R.plurals.home_photo_loved_by_others, others, name, others)
            loved -> stringResource(R.string.home_photo_loved_by_one, name)
            others > 0 -> pluralStringResource(R.plurals.post_liked_by_others, others, name, others)
            else -> stringResource(R.string.post_liked_by_one, name)
        }
    } else {
        pluralStringResource(R.plurals.home_style_likes, post.likeCount, post.likeCount)
    }
    Row(
        modifier
            .then(onClick?.let { Modifier.clickable(role = Role.Button, onClick = it) } ?: Modifier)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (friend != null) {
            if (loved && post.friendsWhoReacted.size > 1) {
                StackedFaces(post.friendsWhoReacted.take(2), 20.dp)
            } else {
                UserAvatarCircle(avatarUrl = friend.avatarUrl, displayName = friend.displayName, size = 20.dp)
            }
            Spacer(Modifier.width(6.dp))
        }
        Text(text, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = colors.textPrimary, maxLines = 1)
    }
}

@Composable
fun rememberLiteThumb(full: Dp, lite: Dp, isLite: Boolean): Dp = remember(isLite) { if (isLite) lite else full }
