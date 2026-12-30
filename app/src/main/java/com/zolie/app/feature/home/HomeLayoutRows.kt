package com.zolie.app.feature.home

import androidx.compose.foundation.layout.height
import com.zolie.app.core.designsystem.theme.LocalZolieColors
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ReactionPillWithPicker
import com.zolie.app.core.designsystem.components.UserAvatarCircle
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.ui.BurstOverlay
import com.zolie.app.core.ui.TrimBlackBarsTransformation
import com.zolie.app.feature.feed.FeedBackgrounds
import com.zolie.app.feature.feed.HiddenPostCard
import com.zolie.app.feature.feed.PostCard
import com.zolie.app.feature.feed.PostCardCallbacks
import com.zolie.app.feature.feed.PostUi
import com.zolie.app.feature.feed.TextPostRules
import com.zolie.app.feature.feed.TextPostSize
import com.zolie.app.feature.feed.compactCount
import com.zolie.app.feature.feed.linkedText
import com.zolie.app.feature.feed.posterStyle
import com.zolie.app.feature.media.previewUrl
import com.zolie.app.feature.media.videoLength

/** A post drawn the way the chosen Home layout asks. Every layout uses the same callbacks, so gestures match. */
@Composable
fun HomePostItem(post: PostDto, ui: PostUi, layout: HomeLayout, modifier: Modifier = Modifier) {
    if (post.id in ui.actions.hiddenIds) {
        HiddenPostCard(onUndo = { ui.actions.setHidden(post.id, false) }, modifier = modifier)
        return
    }
    when (layout) {
        HomeLayout.CLEAN -> return CleanPost(post, ui, modifier)
        HomeLayout.PHOTO -> return CleanPost(post, ui, modifier, photo = true)
        HomeLayout.LIVELY -> return LivelyPost(post, ui, modifier)
        else -> Unit
    }
    val callbacks = ui.callbacks(post)
    when (layout) {
        HomeLayout.CLEAN, HomeLayout.LIVELY, HomeLayout.PHOTO, HomeLayout.MIXED,
        HomeLayout.CLASSIC -> PostCard(post = post, callbacks = callbacks, modifier = modifier)
        HomeLayout.MOSAIC -> MosaicTile(post, callbacks, big = true, modifier = modifier)
        HomeLayout.FOCUS -> FocusPostCard(post, callbacks, modifier)
    }
}

/** Mosaic: one large tile, then two side by side. */
@Composable
fun MosaicGroup(posts: List<PostDto>, ui: PostUi, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
        posts.firstOrNull()?.let { HomePostItem(it, ui, HomeLayout.MOSAIC) }
        val pair = posts.drop(1)
        if (pair.size == 1) {
            HomePostItem(pair.first(), ui, HomeLayout.MOSAIC)
        } else if (pair.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
                pair.forEach { post ->
                    Box(Modifier.weight(1f)) {
                        if (post.id in ui.actions.hiddenIds) {
                            HiddenPostCard(onUndo = { ui.actions.setHidden(post.id, false) })
                        } else {
                            MosaicTile(post, ui.callbacks(post), big = false)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MosaicTile(post: PostDto, callbacks: PostCardCallbacks, big: Boolean, modifier: Modifier = Modifier) {
    val colors = ZolieTheme.colors
    val haptic = LocalHapticFeedback.current
    val media = post.media.filter { !it.url.isNullOrBlank() }
    val first = media.firstOrNull()
    val caption = post.caption.orEmpty().trim()
    var burst by remember(post.id) { mutableIntStateOf(0) }
    val description = listOf(stringResource(R.string.people_a11y_post_by, post.author.displayName), caption)
        .filter { it.isNotBlank() }.joinToString(". ")
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(if (big) 4f / 3f else 3f / 4f)
            .clip(RoundedCornerShape(ZolieRadius.xl))
            .then(if (first != null) Modifier.background(colors.surfaceContainer) else Modifier.background(FeedBackgrounds.brush(post.textBackground)))
            .combinedClickable(
                onClick = { callbacks.onOpen?.invoke() },
                onLongClick = callbacks.onMenu,
                onDoubleClick = {
                    burst++
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (!post.likedByMe && post.myReaction == null) callbacks.onQuickReact()
                }
            )
            .semantics { contentDescription = description }
    ) {
        if (first != null) {
            AsyncImage(trimmedRequest(first.previewUrl), first.altText, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            MediaBadge(isVideo = first.kind == "video", many = media.size > 1, length = videoLength(first.durationMs), modifier = Modifier.align(Alignment.TopEnd))
        } else if (caption.isNotEmpty()) {
            Text(
                caption,
                style = posterStyle(post.textStyle, tileTextStyle(caption, big)),
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = if (big) 5 else 6,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.Center).padding(horizontal = ZolieSpacing.lg, vertical = 48.dp)
            )
        }
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))))
                .padding(start = ZolieSpacing.md, end = ZolieSpacing.sm, top = ZolieSpacing.xxl, bottom = ZolieSpacing.sm)
        ) {
            if (big && first != null && caption.isNotEmpty()) {
                Text(
                    caption,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.size(ZolieSpacing.xs))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                UserAvatarCircle(
                    avatarUrl = post.author.avatarUrl,
                    displayName = post.author.displayName,
                    size = if (big) 28.dp else 22.dp,
                    modifier = Modifier.clip(CircleShape).clickable { callbacks.onAuthor?.invoke() }
                )
                Spacer(Modifier.width(ZolieSpacing.sm))
                Text(
                    post.author.displayName,
                    style = (if (big) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelLarge).copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (big) {
                    ReactionPillWithPicker(
                        likedByMe = post.likedByMe,
                        myReaction = post.myReaction,
                        topReactions = post.topReactions,
                        count = post.likeCount.takeIf { !post.hideLikeCount || post.isMine },
                        accessibilityLabel = stringResource(R.string.a11y_like),
                        onQuickToggle = callbacks.onQuickReact,
                        onSelectReaction = callbacks.onReact
                    )
                    CountIcon(ZolieIcons.ChatBubble, stringResource(R.string.a11y_comment), post.commentCount, Color.White, callbacks.onComment)
                } else if (post.likeCount > 0 && (!post.hideLikeCount || post.isMine)) {
                    Icon(ZolieIcons.FavoriteFilled, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(3.dp))
                    Text(compactCount(post.likeCount.toLong()), style = MaterialTheme.typography.labelMedium, color = Color.White)
                }
            }
        }
        BurstOverlay(trigger = burst, emoji = post.myReaction ?: "💜", modifier = Modifier.matchParentSize())
    }
}

/**
 * Focus: one post fills the screen like a Reel. The photo covers the whole card, the author sits on top, the caption
 * at the bottom and the actions in a column on the right, all in white over soft shades. Then it snaps to the next.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FocusPostCard(post: PostDto, callbacks: PostCardCallbacks, modifier: Modifier = Modifier) {
    val base = ZolieTheme.colors
    val onMedia = remember(base) {
        base.copy(
            textPrimary = Color.White,
            textSecondary = Color.White.copy(alpha = 0.82f),
            iconDefault = Color.White,
            iconInactive = Color.White
        )
    }
    val haptic = LocalHapticFeedback.current
    val media = post.media.filter { !it.url.isNullOrBlank() }
    val first = media.firstOrNull()
    val caption = post.caption.orEmpty().trim()
    val time = RelativeTimeFormatter.format(LocalContext.current, post.createdAt)
    var burst by remember(post.id) { mutableIntStateOf(0) }
    Box(
        modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(ZolieRadius.xl))
            .then(if (first != null) Modifier.background(Color.Black) else Modifier.background(FeedBackgrounds.brush(post.textBackground)))
            .combinedClickable(
                onClick = { callbacks.onOpen?.invoke() },
                onDoubleClick = {
                    burst++
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (!post.likedByMe && post.myReaction == null) callbacks.onQuickReact()
                }
            )
    ) {
        if (first != null) {
            AsyncImage(trimmedRequest(first.previewUrl), first.altText, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Text(
                caption,
                style = posterStyle(post.textStyle, tileTextStyle(caption, big = true)),
                color = Color.White,
                textAlign = TextAlign.Center,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.Center).padding(horizontal = ZolieSpacing.xxl, vertical = 96.dp)
            )
        }
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(FOCUS_TOP_SHADE)
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent)))
        )
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(FOCUS_BOTTOM_SHADE)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))))
        )
        BurstOverlay(trigger = burst, emoji = post.myReaction ?: "💜", modifier = Modifier.matchParentSize())
        CompositionLocalProvider(LocalZolieColors provides onMedia) {
            Row(
                Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .padding(start = ZolieSpacing.md, end = ZolieSpacing.xs, top = ZolieSpacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    Modifier.weight(1f).clip(RoundedCornerShape(ZolieRadius.md)).clickable { callbacks.onAuthor?.invoke() },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.clip(CircleShape).background(Color.White).padding(2.dp)) {
                        UserAvatarCircle(avatarUrl = post.author.avatarUrl, displayName = post.author.displayName, size = 36.dp)
                    }
                    Spacer(Modifier.width(ZolieSpacing.sm))
                    Column {
                        Text(
                            post.author.displayName,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(time, style = MaterialTheme.typography.bodySmall, color = onMedia.textSecondary)
                    }
                }
                if (first != null) {
                    MediaBadge(isVideo = first.kind == "video", many = media.size > 1, length = videoLength(first.durationMs))
                }
                callbacks.onMenu?.let { menu ->
                    IconButton(onClick = menu) {
                        Icon(ZolieIcons.MoreHoriz, contentDescription = stringResource(R.string.feed_a11y_more), tint = Color.White)
                    }
                }
            }
            if (first != null && caption.isNotEmpty()) {
                Text(
                    linkedText(caption),
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = Color.White,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = ZolieSpacing.lg, end = FOCUS_RAIL_SPACE, bottom = ZolieSpacing.xl)
                )
            }
            Column(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = ZolieSpacing.xs, bottom = ZolieSpacing.md),
                horizontalAlignment = Alignment.End
            ) {
                ReactionPillWithPicker(
                    likedByMe = post.likedByMe,
                    myReaction = post.myReaction,
                    topReactions = post.topReactions,
                    count = post.likeCount.takeIf { !post.hideLikeCount || post.isMine },
                    accessibilityLabel = stringResource(R.string.a11y_like),
                    onQuickToggle = callbacks.onQuickReact,
                    onSelectReaction = callbacks.onReact,
                    plain = true,
                    likedTint = HomeLook.LikedDark
                )
                CountIcon(ZolieIcons.ChatBubble, stringResource(R.string.a11y_comment), post.commentCount, Color.White, callbacks.onComment)
                CountIcon(ZolieIcons.Share, stringResource(R.string.a11y_share), post.shareCount, Color.White, callbacks.onShare)
                IconButton(onClick = callbacks.onSave) {
                    Icon(
                        if (post.savedByMe) ZolieIcons.BookmarkFilled else ZolieIcons.Bookmark,
                        contentDescription = stringResource(R.string.action_save),
                        tint = Color.White
                    )
                }
            }
        }
    }
}

private val FOCUS_TOP_SHADE = 112.dp
private val FOCUS_BOTTOM_SHADE = 260.dp
private val FOCUS_RAIL_SPACE = 84.dp

@Composable
private fun MediaBadge(isVideo: Boolean, many: Boolean, length: String?, modifier: Modifier = Modifier) {
    if (!isVideo && !many) return
    Row(
        modifier
            .padding(ZolieSpacing.sm)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.5f))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(if (isVideo) ZolieIcons.PlayArrow else Icons.Filled.Collections, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
        if (isVideo && length != null) {
            Spacer(Modifier.width(3.dp))
            Text(length, style = MaterialTheme.typography.labelMedium, color = Color.White)
        }
    }
}

@Composable
private fun CountIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, count: Int, tint: Color, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = label }
            .padding(horizontal = ZolieSpacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        if (count > 0) {
            Spacer(Modifier.width(4.dp))
            Text(compactCount(count.toLong()), style = MaterialTheme.typography.labelLarge, color = tint)
        }
    }
}

@Composable
private fun trimmedRequest(url: String?): ImageRequest {
    val context = LocalContext.current
    return remember(url) { ImageRequest.Builder(context).data(url).transformations(TrimBlackBarsTransformation()).build() }
}

/** Text tiles scale with how much there is to read, like text posts in the feed. */
@Composable
private fun tileTextStyle(text: String, big: Boolean): androidx.compose.ui.text.TextStyle {
    val type = MaterialTheme.typography
    return when (TextPostRules.size(text)) {
        TextPostSize.EMOJI -> if (big) type.displayLarge else type.displaySmall
        TextPostSize.HUGE -> if (big) type.headlineLarge else type.headlineSmall
        TextPostSize.LARGE -> if (big) type.headlineSmall else type.titleLarge
        TextPostSize.BODY -> if (big) type.titleLarge else type.titleMedium
    }
}
