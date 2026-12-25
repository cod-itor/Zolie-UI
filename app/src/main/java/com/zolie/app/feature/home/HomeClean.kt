package com.zolie.app.feature.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.CountBadge
import com.zolie.app.core.designsystem.components.ReactionPillWithPicker
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonSize
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.InterFontFamily
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.network.dto.ReelDto
import com.zolie.app.core.perf.rememberLiteMode
import com.zolie.app.core.ui.BurstOverlay
import com.zolie.app.feature.feed.FeedEnv
import com.zolie.app.feature.feed.HiddenPostCard
import com.zolie.app.feature.feed.MediaCarousel
import com.zolie.app.feature.feed.PollBlock
import com.zolie.app.feature.feed.PostCardCallbacks
import com.zolie.app.feature.feed.PostUi
import com.zolie.app.feature.feed.PosterText
import com.zolie.app.feature.feed.localName
import com.zolie.app.feature.feed.SoundRow
import com.zolie.app.feature.feed.TextPostRules
import com.zolie.app.feature.feed.TextPostSize
import com.zolie.app.feature.feed.compactCount
import com.zolie.app.feature.feed.isPlainText
import com.zolie.app.feature.feed.isPoster
import com.zolie.app.feature.feed.linkedText
import com.zolie.app.feature.people.LocalPeopleHost

private val SIDE = 14.dp

/** Option D's compact header: the wordmark and three plain icons, 52 dp tall. */
@Composable
fun CleanHomeHeader(
    signedIn: Boolean,
    showSearch: Boolean,
    showMessages: Boolean,
    showActivity: Boolean,
    unreadMessages: Long,
    hasUnreadActivity: Boolean,
    onSearchClick: () -> Unit,
    onInboxClick: () -> Unit,
    onActivityClick: () -> Unit,
    onLogInClick: () -> Unit
) {
    val colors = ZolieTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .padding(start = 16.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            buildAnnotatedString {
                append(stringResource(R.string.home_style_wordmark))
                withStyle(SpanStyle(color = colors.brandPrimary)) { append(".") }
            },
            style = MaterialTheme.typography.headlineSmall.copy(
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 25.sp,
                letterSpacing = (-0.5).sp
            ),
            color = colors.textPrimary,
            modifier = Modifier
                .weight(1f)
                .semantics {
                    heading()
                    contentDescription = "Zolie"
                }
        )
        if (showSearch) PlainHeaderIcon(ZolieIcons.Search, stringResource(R.string.a11y_search), onSearchClick)
        if (signedIn) {
            if (showMessages) {
                val label = if (unreadMessages > 0) {
                    pluralStringResource(R.plurals.home_messages_unread, unreadMessages.toInt().coerceAtMost(99), unreadMessages.toInt().coerceAtMost(99))
                } else {
                    stringResource(R.string.a11y_messages)
                }
                Box {
                    PlainHeaderIcon(ZolieIcons.ChatBubble, label, onInboxClick)
                    CountBadge(count = unreadMessages, modifier = Modifier.align(Alignment.TopEnd).offset(x = (-2).dp, y = 4.dp))
                }
            }
            if (showActivity) {
                Box {
                    PlainHeaderIcon(ZolieIcons.Notifications, stringResource(R.string.a11y_activity), onActivityClick)
                    if (hasUnreadActivity) {
                        Box(
                            Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 11.dp, end = 11.dp)
                                .size(10.dp)
                                .border(2.dp, colors.surfaceBackground, CircleShape)
                                .padding(2.dp)
                                .clip(CircleShape)
                                .background(HomeLook.liked())
                        )
                    }
                }
            }
        } else {
            Spacer(Modifier.width(8.dp))
            ZolieButton(text = stringResource(R.string.welcome_log_in), onClick = onLogInClick, style = ZolieButtonStyle.Primary, size = ZolieButtonSize.Small)
            Spacer(Modifier.width(10.dp))
        }
    }
}

@Composable
private fun PlainHeaderIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(icon, contentDescription = label, tint = ZolieTheme.colors.iconDefault, modifier = Modifier.size(26.dp))
    }
}

/** Text tabs with an underline under the chosen one, on a thin rule. */
@Composable
fun CleanHomeTabs(selected: HomeTab, onSelect: (HomeTab) -> Unit) {
    val colors = ZolieTheme.colors
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
            HomeTab.entries.forEach { tab ->
                val on = tab == selected
                Column(
                    Modifier
                        .width(IntrinsicSize.Max)
                        .selectable(selected = on, role = Role.Tab, onClick = { onSelect(tab) })
                        .heightIn(min = 44.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        stringResource(
                            when (tab) {
                                HomeTab.FOR_YOU -> R.string.home_tab_for_you
                                HomeTab.FOLLOWING -> R.string.action_following
                                HomeTab.NEARBY -> R.string.home_tab_nearby
                            }
                        ),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
                        color = if (on) colors.textPrimary else colors.textTertiary,
                        modifier = Modifier.padding(top = 10.dp, bottom = 9.dp)
                    )
                    Box(Modifier.fillMaxWidth().height(2.5.dp).background(if (on) colors.textPrimary else Color.Transparent))
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.borderSubtle))
    }
}

/**
 * A post in Option D: edge to edge, no card, the actions under the media, then likes, caption and one comment.
 * [photo] is Option B: the same rhythm as its own block on the page, with "Loved by" and no divider.
 */
@Composable
fun CleanPost(post: PostDto, ui: PostUi, modifier: Modifier = Modifier, photo: Boolean = false) {
    if (post.id in ui.actions.hiddenIds) {
        Box(modifier.padding(horizontal = SIDE, vertical = 8.dp)) { HiddenPostCard(onUndo = { ui.actions.setHidden(post.id, false) }) }
        return
    }
    val callbacks = ui.callbacks(post)
    if (post.isPlainText) {
        CleanTextPost(post, ui.env, callbacks, modifier, photo)
        return
    }
    val colors = ZolieTheme.colors
    val lite = rememberLiteMode()
    val haptic = LocalHapticFeedback.current
    val media = remember(post.media) { post.media.filter { !it.url.isNullOrBlank() } }
    val caption = post.caption.orEmpty().trim()
    var page by remember(post.id) { mutableIntStateOf(0) }
    var burst by remember(post.id) { mutableIntStateOf(0) }
    Column(
        modifier
            .fillMaxWidth()
            .then(if (photo) Modifier.background(colors.surfaceBackground).padding(bottom = 10.dp) else Modifier)
            .padding(top = 12.dp)
    ) {
        CleanPostHeader(post, ui.env, callbacks)
        Spacer(Modifier.height(10.dp))
        when {
            media.isNotEmpty() -> Box {
                MediaCarousel(
                    media = media,
                    onClick = callbacks.onOpen,
                    onDoubleClick = {
                        if (!lite) burst++
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (!post.likedByMe && post.myReaction == null) callbacks.onQuickReact()
                    },
                    showDots = false,
                    onPage = { page = it }
                )
                if (!lite) BurstOverlay(trigger = burst, emoji = post.myReaction ?: "💜", modifier = Modifier.matchParentSize())
            }
            post.isPoster -> Box(Modifier.padding(horizontal = SIDE)) { PosterText(caption, post.textBackground, post.textStyle, callbacks.onOpen) }
        }
        post.poll?.takeIf { it.options.isNotEmpty() }?.let {
            Box(Modifier.padding(horizontal = SIDE, vertical = 6.dp)) { PollBlock(it, callbacks.onVote) }
        }
        post.sound?.takeIf { !it.audioUrl.isNullOrBlank() && media.isEmpty() }?.let {
            Box(Modifier.padding(horizontal = SIDE, vertical = 6.dp)) { SoundRow(it) }
        }
        CleanActionBar(post, callbacks, pages = media.size, page = page, start = 8.dp)
        Column(Modifier.padding(start = SIDE, end = SIDE, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            HomeLikedByLine(post, callbacks.onReactors, loved = photo)
            if (caption.isNotEmpty() && !post.isPoster) {
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(post.author.username) }
                        append(" ")
                        append(linkedText(caption))
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                    color = colors.textPrimary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.then(callbacks.onOpen?.let { Modifier.clickable(onClick = it) } ?: Modifier)
                )
            }
            CommentPreview(post, callbacks)
        }
        if (!photo) Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(1.dp).background(colors.borderSubtle))
    }
}

@Composable
private fun CleanPostHeader(post: PostDto, env: FeedEnv, callbacks: PostCardCallbacks) {
    val colors = ZolieTheme.colors
    val time = RelativeTimeFormatter.format(LocalContext.current, post.createdAt)
    Row(Modifier.fillMaxWidth().padding(start = SIDE, end = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        HomeAuthorAvatar(post.author, 36.dp, env, callbacks.onAuthor)
        Spacer(Modifier.width(10.dp))
        Column(
            Modifier
                .weight(1f)
                .then(callbacks.onAuthor?.let { Modifier.clickable(onClick = it) } ?: Modifier)
        ) {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = colors.textPrimary)) { append(post.author.username) }
                    if (post.author.verified) withStyle(SpanStyle(color = colors.brandPrimary)) { append(" ✔") }
                    if (time.isNotEmpty()) withStyle(SpanStyle(color = colors.textTertiary)) { append(" · $time") }
                },
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            post.place?.let { place ->
                Text(
                    place.localName(),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.then(callbacks.onPlace?.let { Modifier.clickable(role = Role.Button, onClick = it) } ?: Modifier)
                )
            }
        }
        if (HomeStyleRules.showsFollow(post, LocalPeopleHost.current.me?.id)) HomeFollowText(post.author)
        callbacks.onMenu?.let { menu ->
            IconButton(onClick = menu) {
                Icon(ZolieIcons.MoreHoriz, contentDescription = stringResource(R.string.feed_a11y_more), tint = colors.textSecondary)
            }
        }
    }
}

/** Heart, comment, share, the photo dots in the middle, and save at the end. */
@Composable
fun CleanActionBar(post: PostDto, callbacks: PostCardCallbacks, pages: Int, page: Int, start: androidx.compose.ui.unit.Dp) {
    val colors = ZolieTheme.colors
    val showLikes = !post.hideLikeCount || post.isMine
    Box(Modifier.fillMaxWidth().padding(start = start, end = 2.dp)) {
        Row(Modifier.align(Alignment.CenterStart), verticalAlignment = Alignment.CenterVertically) {
            ReactionPillWithPicker(
                likedByMe = post.likedByMe,
                myReaction = post.myReaction,
                topReactions = emptyList(),
                count = post.likeCount.takeIf { showLikes },
                accessibilityLabel = stringResource(R.string.a11y_like),
                onQuickToggle = callbacks.onQuickReact,
                onSelectReaction = callbacks.onReact,
                plain = true,
                likedTint = HomeLook.liked()
            )
            PlainCount(ZolieIcons.ChatBubble, stringResource(R.string.a11y_comment), post.commentCount, callbacks.onComment)
            PlainCount(ZolieIcons.Share, stringResource(R.string.a11y_share), 0, callbacks.onShare)
        }
        if (pages > 1) {
            Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(pages) { index ->
                    Box(Modifier.size(6.dp).clip(CircleShape).background(if (index == page) colors.brandPrimary else colors.borderSubtle))
                }
            }
        }
        IconButton(onClick = callbacks.onSave, modifier = Modifier.align(Alignment.CenterEnd)) {
            Icon(
                if (post.savedByMe) ZolieIcons.BookmarkFilled else ZolieIcons.Bookmark,
                contentDescription = stringResource(if (post.savedByMe) R.string.feed_a11y_unsave else R.string.a11y_save_post),
                tint = colors.iconDefault,
                modifier = Modifier.size(26.dp)
            )
        }
    }
}

@Composable
private fun PlainCount(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, count: Int, onClick: () -> Unit) {
    val colors = ZolieTheme.colors
    Row(
        Modifier
            .clip(CircleShape)
            .clickable(onClickLabel = label, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label }
            .heightIn(min = 48.dp)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = colors.iconDefault, modifier = Modifier.size(26.dp))
        if (count > 0) {
            Spacer(Modifier.width(6.dp))
            Text(compactCount(count.toLong()), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), color = colors.textPrimary)
        }
    }
}

/** The top comment when the server sends one, then "View all N comments". */
@Composable
fun CommentPreview(post: PostDto, callbacks: PostCardCallbacks) {
    val colors = ZolieTheme.colors
    post.topComment?.let { comment ->
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(comment.author.username) }
                append(" ")
                append(comment.text)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.clickable(onClick = callbacks.onViewAllComments)
        )
    }
    if (post.commentCount > 0 && post.commentsEnabled) {
        Text(
            pluralStringResource(R.plurals.feed_view_all_comments, post.commentCount, post.commentCount),
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
            color = colors.textSecondary,
            modifier = Modifier.clickable(role = Role.Button, onClick = callbacks.onViewAllComments)
        )
    }
}

/** X-style text post: avatar on the left, then the words big, and the action row lined up under them. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CleanTextPost(post: PostDto, env: FeedEnv, callbacks: PostCardCallbacks, modifier: Modifier, photo: Boolean) {
    val colors = ZolieTheme.colors
    val time = RelativeTimeFormatter.format(LocalContext.current, post.createdAt)
    val caption = post.caption.orEmpty().trim()
    val size = remember(caption) { TextPostRules.size(caption) }
    Column(
        modifier
            .fillMaxWidth()
            .then(if (photo) Modifier.background(colors.surfaceBackground).padding(bottom = 10.dp) else Modifier)
            .combinedClickable(
                onClick = { callbacks.onOpen?.invoke() },
                onDoubleClick = { if (!post.likedByMe && post.myReaction == null) callbacks.onQuickReact() }
            )
            .padding(top = 12.dp)
    ) {
        Row(Modifier.fillMaxWidth().padding(start = SIDE, end = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            HomeAuthorAvatar(post.author, 36.dp, env, callbacks.onAuthor)
            Spacer(Modifier.width(10.dp))
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = colors.textPrimary)) { append(post.author.displayName) }
                    if (post.author.verified) withStyle(SpanStyle(color = colors.brandPrimary)) { append(" ✔") }
                    withStyle(SpanStyle(color = colors.textTertiary)) { append(" @${post.author.username}" + if (time.isNotEmpty()) " · $time" else "") }
                },
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .then(callbacks.onAuthor?.let { Modifier.clickable(onClick = it) } ?: Modifier)
            )
            callbacks.onMenu?.let { menu ->
                IconButton(onClick = menu) {
                    Icon(ZolieIcons.MoreHoriz, contentDescription = stringResource(R.string.feed_a11y_more), tint = colors.textSecondary)
                }
            }
        }
        Text(
            linkedText(caption),
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = if (size == TextPostSize.BODY) 17.sp else 22.sp,
                lineHeight = if (size == TextPostSize.BODY) 24.sp else 29.sp,
                letterSpacing = (-0.2).sp
            ),
            color = colors.textPrimary,
            maxLines = 8,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 60.dp, end = 16.dp)
        )
        CleanActionBar(post, callbacks, pages = 0, page = 0, start = 54.dp)
        Column(Modifier.padding(start = 60.dp, end = SIDE, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            CommentPreview(post, callbacks)
        }
        if (!photo) Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(1.dp).background(colors.borderSubtle))
    }
}

/** "Clips for you": a short row of clips between posts. */
@Composable
fun CleanClipsRow(clips: List<ReelDto>, onSeeAll: () -> Unit, modifier: Modifier = Modifier) {
    if (clips.isEmpty()) return
    val colors = ZolieTheme.colors
    val host = LocalPeopleHost.current
    val lite = rememberLiteMode()
    val width = if (lite) 104.dp else 128.dp
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(start = SIDE, end = 4.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.home_style_clips_for_you),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 16.sp),
                color = colors.textPrimary,
                modifier = Modifier.weight(1f).semantics { heading() }
            )
            Text(
                stringResource(R.string.home_moments_see_all),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = colors.brandPrimary,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onSeeAll)
                    .padding(horizontal = 10.dp, vertical = 12.dp)
            )
        }
        LazyRow(contentPadding = PaddingValues(horizontal = SIDE), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(clips, key = { it.id }, contentType = { "clip" }) { clip ->
                val label = stringResource(R.string.home_style_a11y_clip, clip.author.displayName, compactCount(clip.viewCount))
                Box(
                    Modifier
                        .width(width)
                        .aspectRatio(9f / 16f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceContainer)
                        .clickable(onClickLabel = label, role = Role.Button) { host.openClip(clip.id) }
                        .semantics { contentDescription = label }
                ) {
                    AsyncImage(model = clip.thumbnailUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    if (clip.viewCount > 0) {
                        Text(
                            "▶ " + compactCount(clip.viewCount),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                shadow = Shadow(Color.Black.copy(alpha = 0.8f), blurRadius = 6f)
                            ),
                            color = Color.White,
                            modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)
                        )
                    }
                }
            }
        }
        Box(Modifier.padding(top = 14.dp).fillMaxWidth().height(1.dp).background(colors.borderSubtle))
    }
}

/** Splits the clips so each "Clips for you" row shows new ones. */
object CleanClipsRules {
    const val EVERY = 6
    const val PER_ROW = 4

    /** Post indexes after which a clips row goes, and which clips each row shows. */
    fun rows(postCount: Int, clipCount: Int): Map<Int, IntRange> {
        if (clipCount <= 0 || postCount <= 0) return emptyMap()
        val result = linkedMapOf<Int, IntRange>()
        var start = 0
        var after = EVERY - 1
        while (start < clipCount) {
            val at = after.coerceAtMost(postCount - 1)
            if (result.containsKey(at)) break
            result[at] = start until minOf(start + PER_ROW, clipCount)
            start += PER_ROW
            after += EVERY
        }
        return result
    }
}
