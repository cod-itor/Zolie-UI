package com.zolie.app.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ReactionPillWithPicker
import com.zolie.app.core.designsystem.components.UserAvatarCircle
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.network.dto.UserSummaryDto
import com.zolie.app.core.perf.rememberLiteMode
import com.zolie.app.core.ui.BurstOverlay
import com.zolie.app.core.ui.callingName
import com.zolie.app.feature.feed.HiddenPostCard
import com.zolie.app.feature.feed.MediaCarousel
import com.zolie.app.feature.feed.PollBlock
import com.zolie.app.feature.feed.PostCardCallbacks
import com.zolie.app.feature.feed.PostUi
import com.zolie.app.feature.feed.PosterText
import com.zolie.app.feature.feed.SoundRow
import com.zolie.app.feature.feed.compactCount
import com.zolie.app.feature.feed.isPlainText
import com.zolie.app.feature.feed.isPoster
import com.zolie.app.feature.feed.linkedText
import com.zolie.app.feature.feed.localName
import com.zolie.app.feature.people.FollowButton
import com.zolie.app.feature.people.LocalPeopleHost

private val CARD = RoundedCornerShape(24.dp)
private val MEDIA = RoundedCornerShape(18.dp)
private const val DEFAULT_POSTER = "lotus"

/** The emojis on the quick reply bar; each posts itself as a comment. */
val QUICK_REPLIES = listOf("🔥", "😂", "💜")

object LivelyRules {
    /** Up to three reaction bubbles: yours first, then the post's top ones. */
    fun bubbles(post: PostDto): List<String> = buildList {
        val mine = post.myReaction ?: if (post.likedByMe) "💜" else null
        if (mine != null) add(mine)
        post.topReactions.forEach { if (it !in this && size < 3) add(it) }
        if (isEmpty() && post.likeCount > 0) add("💜")
    }

    /** Text posts become colour posters; a post without a chosen colour gets the default one. */
    fun posterBackground(post: PostDto): String = post.textBackground?.takeIf { it.isNotBlank() } ?: DEFAULT_POSTER
}

/** Option A: a card with who among your friends reacted, emoji bubbles, big buttons, the top comment and a quick reply bar. */
@Composable
fun LivelyPost(post: PostDto, ui: PostUi, modifier: Modifier = Modifier) {
    if (post.id in ui.actions.hiddenIds) {
        HiddenPostCard(onUndo = { ui.actions.setHidden(post.id, false) }, modifier = modifier)
        return
    }
    val colors = ZolieTheme.colors
    val callbacks = ui.callbacks(post)
    val lite = rememberLiteMode()
    val haptic = LocalHapticFeedback.current
    val media = remember(post.media) { post.media.filter { !it.url.isNullOrBlank() } }
    val caption = post.caption.orEmpty().trim()
    var burst by remember(post.id) { mutableIntStateOf(0) }
    val textOnly = post.isPlainText || post.isPoster
    Column(
        modifier
            .fillMaxWidth()
            .clip(CARD)
            .background(colors.surfaceDefault)
            .padding(top = 14.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        FriendsReacted(post.friendsWhoReacted)
        LivelyHeader(post, ui, callbacks)
        if (caption.isNotEmpty() && !textOnly) {
            Text(
                linkedText(caption),
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, lineHeight = 22.sp),
                color = colors.textPrimary,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 16.dp).then(callbacks.onOpen?.let { Modifier.clickable(onClick = it) } ?: Modifier)
            )
        }
        when {
            media.isNotEmpty() -> Box(Modifier.padding(horizontal = 12.dp).clip(MEDIA)) {
                MediaCarousel(
                    media = media,
                    onClick = callbacks.onOpen,
                    onDoubleClick = {
                        if (!lite) burst++
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (!post.likedByMe && post.myReaction == null) callbacks.onQuickReact()
                    }
                )
                if (!lite) BurstOverlay(trigger = burst, emoji = post.myReaction ?: "💜", modifier = Modifier.matchParentSize())
            }
            textOnly -> Box(Modifier.padding(horizontal = 12.dp)) {
                PosterText(caption, LivelyRules.posterBackground(post), post.textStyle, callbacks.onOpen)
            }
        }
        post.poll?.takeIf { it.options.isNotEmpty() }?.let { Box(Modifier.padding(horizontal = 16.dp)) { PollBlock(it, callbacks.onVote) } }
        post.sound?.takeIf { !it.audioUrl.isNullOrBlank() && media.isEmpty() }?.let { Box(Modifier.padding(horizontal = 16.dp)) { SoundRow(it) } }
        ReactionSummary(post, callbacks)
        LivelyButtons(post, callbacks)
        TopComment(post, callbacks)
        if (post.commentCount > 0 && post.commentsEnabled) {
            Text(
                pluralStringResource(R.plurals.feed_view_all_comments, post.commentCount, post.commentCount),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textSecondary,
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .clickable(role = Role.Button, onClick = callbacks.onViewAllComments)
            )
        }
        if (post.commentsEnabled) QuickReplyBar(post, ui, callbacks)
    }
}

@Composable
private fun FriendsReacted(friends: List<UserSummaryDto>) {
    if (friends.isEmpty()) return
    val colors = ZolieTheme.colors
    val names = friends.take(2).map { callingName(it.displayName).ifBlank { it.username } }
    Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        StackedFaces(friends.take(2), 22.dp)
        Spacer(Modifier.width(8.dp))
        Text(
            if (names.size > 1) stringResource(R.string.home_lively_two_reacted, names[0], names[1]) else stringResource(R.string.home_lively_one_reacted, names[0]),
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun StackedFaces(users: List<UserSummaryDto>, size: androidx.compose.ui.unit.Dp) {
    val colors = ZolieTheme.colors
    Box(Modifier.width(size + (size * 0.68f) * (users.size - 1).coerceAtLeast(0))) {
        users.forEachIndexed { index, user ->
            UserAvatarCircle(
                avatarUrl = user.avatarUrl,
                displayName = user.displayName,
                size = size,
                modifier = Modifier
                    .padding(start = size * 0.68f * index)
                    .border(2.dp, colors.surfaceDefault, CircleShape)
            )
        }
    }
}

@Composable
private fun LivelyHeader(post: PostDto, ui: PostUi, callbacks: PostCardCallbacks) {
    val colors = ZolieTheme.colors
    val time = RelativeTimeFormatter.format(LocalContext.current, post.createdAt)
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        HomeAuthorAvatar(post.author, 44.dp, ui.env, callbacks.onAuthor)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f).then(callbacks.onAuthor?.let { Modifier.clickable(onClick = it) } ?: Modifier)) {
            Text(
                buildAnnotatedString {
                    append(post.author.displayName)
                    if (post.author.verified) withStyle(SpanStyle(color = colors.brandPrimary)) { append(" ✔") }
                },
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val meta = listOfNotNull("@${post.author.username}", time.takeIf { it.isNotEmpty() }, post.place?.let { "📍 " + it.localName() }).joinToString(" · ")
            Text(
                meta,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.then(callbacks.onPlace?.let { Modifier.clickable(role = Role.Button, onClick = it) } ?: Modifier)
            )
        }
        if (HomeStyleRules.showsFollow(post, LocalPeopleHost.current.me?.id)) FollowButton(post.author)
        callbacks.onMenu?.let { menu ->
            IconButton(onClick = menu) { Icon(ZolieIcons.MoreHoriz, contentDescription = stringResource(R.string.feed_a11y_more), tint = colors.textSecondary) }
        }
    }
}

@Composable
private fun ReactionSummary(post: PostDto, callbacks: PostCardCallbacks) {
    val colors = ZolieTheme.colors
    val showLikes = HomeStyleRules.showsLikes(post)
    val bubbles = if (showLikes) LivelyRules.bubbles(post) else emptyList()
    val right = listOfNotNull(
        post.commentCount.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.home_lively_comments, it, it) },
        post.shareCount.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.home_lively_shares, it, it) }
    ).joinToString(" · ")
    if (bubbles.isEmpty() && right.isEmpty()) return
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        if (bubbles.isNotEmpty()) {
            Row(
                Modifier.then(callbacks.onReactors?.let { Modifier.clickable(role = Role.Button, onClick = it) } ?: Modifier),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.width(22.dp + 16.dp * (bubbles.size - 1))) {
                    bubbles.forEachIndexed { index, emoji ->
                        Box(
                            Modifier
                                .padding(start = (16 * index).dp)
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(colors.surfaceContainer)
                                .border(2.dp, colors.surfaceDefault, CircleShape),
                            contentAlignment = Alignment.Center
                        ) { Text(emoji, fontSize = 11.sp) }
                    }
                }
                Spacer(Modifier.width(8.dp))
                val friend = post.friendsWhoReacted.firstOrNull()
                Text(
                    if (friend != null) {
                        val others = HomeStyleRules.othersAfterFriend(post.likeCount, 1)
                        val name = callingName(friend.displayName).ifBlank { friend.username }
                        if (others > 0) pluralStringResource(R.plurals.home_lively_name_and_others, others, name, others) else name
                    } else {
                        pluralStringResource(R.plurals.home_lively_reactions, post.likeCount, post.likeCount)
                    },
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.weight(1f))
        if (right.isNotEmpty()) {
            Text(
                right,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                color = colors.textSecondary,
                maxLines = 1,
                modifier = Modifier.clickable(onClick = callbacks.onViewAllComments)
            )
        }
    }
}

@Composable
private fun LivelyButtons(post: PostDto, callbacks: PostCardCallbacks) {
    val colors = ZolieTheme.colors
    val reacted = post.likedByMe || post.myReaction != null
    Column(Modifier.padding(horizontal = 8.dp)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.borderSubtle))
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                ReactionPillWithPicker(
                    likedByMe = post.likedByMe,
                    myReaction = post.myReaction,
                    topReactions = emptyList(),
                    count = null,
                    accessibilityLabel = stringResource(R.string.a11y_like),
                    onQuickToggle = callbacks.onQuickReact,
                    onSelectReaction = callbacks.onReact,
                    plain = true,
                    likedTint = colors.brandAccent,
                    label = stringResource(if (reacted) R.string.home_lively_loved else R.string.home_lively_love)
                )
            }
            BigButton(ZolieIcons.ChatBubble, stringResource(R.string.a11y_comment), callbacks.onComment, Modifier.weight(1f))
            BigButton(ZolieIcons.Share, stringResource(R.string.a11y_share), callbacks.onShare, Modifier.weight(1f))
        }
    }
}

@Composable
private fun BigButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit, modifier: Modifier) {
    val colors = ZolieTheme.colors
    Row(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), color = colors.textSecondary)
    }
}

@Composable
private fun TopComment(post: PostDto, callbacks: PostCardCallbacks) {
    val comment = post.topComment ?: return
    val colors = ZolieTheme.colors
    Row(
        Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surfaceBackground)
            .clickable(onClick = callbacks.onViewAllComments)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        UserAvatarCircle(avatarUrl = comment.author.avatarUrl, displayName = comment.author.displayName, size = 24.dp)
        Spacer(Modifier.width(8.dp))
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(comment.author.username) }
                append("  ")
                append(comment.text)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (comment.likeCount > 0) {
            Spacer(Modifier.width(8.dp))
            Text("♥ " + compactCount(comment.likeCount.toLong()), style = MaterialTheme.typography.labelSmall, color = colors.textTertiary)
        }
    }
}

/** "Add a comment…" opens the comments; the emojis post themselves straight away. */
@Composable
private fun QuickReplyBar(post: PostDto, ui: PostUi, callbacks: PostCardCallbacks) {
    val colors = ZolieTheme.colors
    val me = ui.env.me
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        if (me != null) {
            UserAvatarCircle(avatarUrl = me.avatarUrl, displayName = me.displayName, size = 28.dp)
            Spacer(Modifier.width(8.dp))
        }
        Text(
            stringResource(R.string.home_lively_add_comment),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textTertiary,
            modifier = Modifier
                .weight(1f)
                .clip(CircleShape)
                .background(colors.surfaceBackground)
                .clickable(role = Role.Button, onClick = callbacks.onComment)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        )
        QUICK_REPLIES.forEach { emoji ->
            val label = stringResource(R.string.home_lively_a11y_quick, emoji)
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(onClickLabel = label, role = Role.Button) { ui.env.member { ui.actions.quickComment(post.id, emoji) } }
                    .semantics { contentDescription = label },
                contentAlignment = Alignment.Center
            ) { Text(emoji, fontSize = 18.sp) }
        }
    }
}
