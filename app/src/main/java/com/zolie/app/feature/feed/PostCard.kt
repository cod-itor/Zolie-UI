package com.zolie.app.feature.feed

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ReactionPillWithPicker
import com.zolie.app.core.designsystem.components.UserAvatarCircle
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieMotion
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.media.mediaCacheKey
import com.zolie.app.core.media.rememberStalled
import com.zolie.app.core.media.videoCache
import com.zolie.app.core.network.dto.MediaItemDto
import com.zolie.app.core.network.dto.PollDto
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.network.dto.SoundDto
import com.zolie.app.core.network.dto.UserSummaryDto
import com.zolie.app.core.network.dto.VisibilityValues
import com.zolie.app.core.ui.BurstOverlay
import com.zolie.app.core.ui.MediaFrame
import com.zolie.app.core.image.SmallBlurTransformation
import com.zolie.app.core.ui.TrimBlackBarsTransformation
import com.zolie.app.core.ui.callingName
import com.zolie.app.core.ui.rememberPopScale
import com.zolie.app.feature.home.RelativeTimeFormatter
import com.zolie.app.feature.media.previewUrl
import com.zolie.app.feature.media.videoLength
import com.zolie.app.feature.today.LocalOpenToday

data class PostCardCallbacks(
    val onQuickReact: () -> Unit,
    val onReact: (String) -> Unit,
    val onComment: () -> Unit,
    val onShare: () -> Unit,
    val onSave: () -> Unit,
    val onVote: (String) -> Unit,
    val onMenu: (() -> Unit)? = null,
    val onOpen: (() -> Unit)? = null,
    val onAuthor: (() -> Unit)? = null,
    val onPlace: (() -> Unit)? = null,
    val onReactors: (() -> Unit)? = null,
    val onViewAllComments: () -> Unit = onComment
)

@Composable
fun PostCard(
    post: PostDto,
    callbacks: PostCardCallbacks,
    modifier: Modifier = Modifier,
    expanded: Boolean = false,
    showPinned: Boolean = false,
    detail: Boolean = false,
    likers: List<UserSummaryDto> = emptyList(),
    headerAction: (@Composable () -> Unit)? = null
) {
    if (!detail && post.isPlainText) {
        TextPostCard(post, callbacks, modifier, showPinned)
        return
    }
    val colors = ZolieTheme.colors
    val shape = RoundedCornerShape(ZolieRadius.xl)
    val inset = Modifier.padding(horizontal = ZolieSpacing.md)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(if (detail) Modifier else Modifier.clip(shape).background(colors.surfaceDefault))
            .padding(vertical = if (detail) ZolieSpacing.sm else ZolieSpacing.md)
    ) {
        if (post.isPinned && showPinned) Box(inset) { PinnedBadge() }
        Column(inset) { PostHeader(post, callbacks, ring = detail, action = headerAction) }
        val media = post.media.filter { !it.url.isNullOrBlank() }
        val caption = post.caption.orEmpty().trim()
        val captionAfterActions = detail && media.isNotEmpty() && !post.isPoster
        if (media.isNotEmpty()) {
            Spacer(Modifier.height(ZolieSpacing.md))
            val haptic = LocalHapticFeedback.current
            var burst by remember(post.id) { mutableIntStateOf(0) }
            Box {
                MediaCarousel(
                    media = media,
                    onClick = callbacks.onOpen,
                    onDoubleClick = {
                        burst++
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (!post.likedByMe && post.myReaction == null) callbacks.onQuickReact()
                    }
                )
                BurstOverlay(trigger = burst, emoji = post.myReaction ?: "💜", modifier = Modifier.matchParentSize())
            }
        }
        if (caption.isNotEmpty() && !captionAfterActions) {
            Spacer(Modifier.height(ZolieSpacing.md))
            Box(inset) {
                when {
                    post.isPoster -> PosterText(caption, post.textBackground, post.textStyle, callbacks.onOpen)
                    post.isPlainText -> TextPostText(caption, Modifier.padding(horizontal = ZolieSpacing.xs), expanded = expanded, onOpen = callbacks.onOpen)
                    else -> Caption(caption, expanded, callbacks.onOpen)
                }
            }
        }
        post.sound?.takeIf { !it.audioUrl.isNullOrBlank() && media.isEmpty() }?.let {
            Spacer(Modifier.height(ZolieSpacing.md))
            Box(inset) { SoundRow(it) }
        }
        post.poll?.takeIf { it.options.isNotEmpty() }?.let {
            Spacer(Modifier.height(ZolieSpacing.md))
            Box(inset) { PollBlock(it, callbacks.onVote) }
        }
        Spacer(Modifier.height(ZolieSpacing.sm))
        Box(inset) { PostActionRow(post, callbacks) }
        if (detail) {
            if (likers.isNotEmpty() && post.likeCount > 0 && !post.hideLikeCount) {
                LikedByRow(likers, post.likeCount, callbacks.onReactors, inset)
            }
            if (caption.isNotEmpty() && captionAfterActions) {
                Spacer(Modifier.height(ZolieSpacing.xs))
                Box(inset) { Caption(caption, expanded = true, onOpen = null) }
            }
            DetailFooter(post, inset)
        } else if (post.commentCount > 0 && post.commentsEnabled) {
            Text(
                text = pluralStringResource(R.plurals.feed_view_all_comments, post.commentCount, post.commentCount),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                modifier = Modifier
                    .padding(horizontal = ZolieSpacing.md)
                    .clip(RoundedCornerShape(ZolieRadius.sm))
                    .clickable(role = Role.Button, onClick = callbacks.onViewAllComments)
                    .padding(horizontal = ZolieSpacing.xs, vertical = 2.dp)
            )
        }
    }
}

@Composable
internal fun PinnedBadge() {
    val colors = ZolieTheme.colors
    Row(
        modifier = Modifier.padding(start = ZolieSpacing.xs, bottom = ZolieSpacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Outlined.PushPin, contentDescription = null, tint = colors.brandPrimary, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(
            text = stringResource(R.string.feed_pinned),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = colors.brandPrimary
        )
    }
}

@Composable
private fun PostHeader(post: PostDto, callbacks: PostCardCallbacks, ring: Boolean = false, action: (@Composable () -> Unit)? = null) {
    val colors = ZolieTheme.colors
    val time = RelativeTimeFormatter.format(LocalContext.current, post.createdAt)
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(ZolieRadius.md))
                .then(callbacks.onAuthor?.let { Modifier.clickable(onClick = it) } ?: Modifier)
                .padding(horizontal = ZolieSpacing.xs, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (ring) {
                Box(
                    Modifier
                        .border(2.dp, Brush.linearGradient(listOf(colors.brandAccent, colors.brandPrimary)), CircleShape)
                        .padding(3.dp)
                ) { UserAvatarCircle(avatarUrl = post.author.avatarUrl, displayName = post.author.displayName, size = 38.dp) }
            } else {
                UserAvatarCircle(avatarUrl = post.author.avatarUrl, displayName = post.author.displayName, size = 40.dp)
            }
            Spacer(Modifier.width(ZolieSpacing.md))
            Column(Modifier.weight(1f)) {
                DisplayName(post.author)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = listOf("@${post.author.username}", time).filter { it.isNotEmpty() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    audienceIcon(post.visibility)?.let { (icon, label) ->
                        Spacer(Modifier.width(6.dp))
                        Icon(icon, contentDescription = stringResource(label), tint = colors.textSecondary, modifier = Modifier.size(13.dp))
                    }
                }
            }
        }
        action?.invoke()
        if (callbacks.onMenu != null) {
            IconButton(onClick = callbacks.onMenu) {
                Icon(ZolieIcons.MoreHoriz, contentDescription = stringResource(R.string.feed_a11y_more), tint = colors.iconDefault)
            }
        }
    }
    val place = post.place
    if (place != null) {
        Row(
            modifier = Modifier
                .padding(top = ZolieSpacing.xs)
                .clip(CircleShape)
                .background(colors.surfaceContainer)
                .then(callbacks.onPlace?.let { Modifier.clickable(role = Role.Button, onClick = it) } ?: Modifier)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(ZolieIcons.LocationOn, contentDescription = null, tint = colors.brandPrimary, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text(
                text = place.localName(),
                style = MaterialTheme.typography.labelMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun LikedByRow(likers: List<UserSummaryDto>, likeCount: Int, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    val colors = ZolieTheme.colors
    val first = likers.first()
    val others = PostDetailRules.othersCount(likeCount, likers.size)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(onClick?.let { Modifier.clickable(role = Role.Button, onClick = it) } ?: Modifier)
            .then(modifier)
            .padding(horizontal = ZolieSpacing.xs, vertical = ZolieSpacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width((20 + 12 * (likers.size - 1)).dp)) {
            likers.forEachIndexed { index, user ->
                UserAvatarCircle(
                    avatarUrl = user.avatarUrl,
                    displayName = user.displayName,
                    size = 20.dp,
                    modifier = Modifier
                        .padding(start = (12 * index).dp)
                        .border(1.5.dp, colors.surfaceBackground, CircleShape)
                )
            }
        }
        Spacer(Modifier.width(ZolieSpacing.sm))
        val name = callingName(first.displayName).ifBlank { first.username }
        Text(
            text = if (others > 0) pluralStringResource(R.plurals.post_liked_by_others, others, name, others)
            else stringResource(R.string.post_liked_by_one, name),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DetailFooter(post: PostDto, modifier: Modifier = Modifier) {
    val colors = ZolieTheme.colors
    val locale = LocalConfiguration.current.locales[0]
    val date = remember(post.createdAt, locale) {
        RelativeTimeFormatter.parseIsoMillis(post.createdAt)?.let {
            java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.LONG, java.text.DateFormat.SHORT, locale).format(java.util.Date(it))
        }
    }
    val audience = stringResource(
        when (post.visibility) {
            VisibilityValues.FOLLOWERS -> R.string.feed_visibility_followers
            VisibilityValues.CLOSE_FRIENDS -> R.string.feed_visibility_close_friends
            VisibilityValues.PRIVATE -> R.string.feed_visibility_private
            else -> R.string.feed_visibility_public
        }
    )
    Text(
        text = listOfNotNull(date, audience).joinToString(" · "),
        style = MaterialTheme.typography.labelSmall,
        color = colors.textTertiary,
        modifier = modifier.padding(horizontal = ZolieSpacing.xs, vertical = ZolieSpacing.xs)
    )
}

private fun audienceIcon(visibility: String): Pair<ImageVector, Int>? = when (visibility) {
    VisibilityValues.FOLLOWERS -> ZolieIcons.Group to R.string.feed_visibility_followers
    VisibilityValues.CLOSE_FRIENDS -> ZolieIcons.Star to R.string.feed_visibility_close_friends
    VisibilityValues.PRIVATE -> ZolieIcons.Lock to R.string.feed_visibility_private
    else -> null
}

@Composable
internal fun Caption(text: String, expanded: Boolean, onOpen: (() -> Unit)?) {
    val colors = ZolieTheme.colors
    var open by rememberSaveable(text) { mutableStateOf(expanded) }
    var overflows by remember(text) { mutableStateOf(false) }
    Column(Modifier.animateContentSize()) {
        Text(
            text = linkedText(text),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary,
            maxLines = if (open) Int.MAX_VALUE else 6,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!open) overflows = it.hasVisualOverflow },
            modifier = Modifier
                .fillMaxWidth()
                .then(onOpen?.let { Modifier.clickable(onClick = it) } ?: Modifier)
                .padding(horizontal = ZolieSpacing.xs)
        )
        if (overflows && !open) {
            TextButton(onClick = { open = true }) {
                Text(stringResource(R.string.feed_see_more), color = colors.brandPrimary)
            }
        }
    }
}

fun posterStyle(style: String?, base: TextStyle): TextStyle = when (style) {
    "classic" -> base.copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Medium)
    "mono" -> base.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium)
    else -> base.copy(fontWeight = FontWeight.Bold)
}

@Composable
internal fun PosterText(text: String, background: String?, style: String?, onOpen: (() -> Unit)?) {
    val size = remember(text) { TextPostRules.size(text) }
    val base = when (size) {
        TextPostSize.EMOJI -> MaterialTheme.typography.displayMedium
        TextPostSize.HUGE -> MaterialTheme.typography.headlineLarge
        TextPostSize.LARGE -> MaterialTheme.typography.headlineSmall
        TextPostSize.BODY -> MaterialTheme.typography.titleLarge
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 260.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(FeedBackgrounds.brush(background))
            .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.14f), Color.Transparent, Color.Black.copy(alpha = 0.12f))))
            .then(onOpen?.let { Modifier.clickable(onClick = it) } ?: Modifier)
            .padding(horizontal = ZolieSpacing.xxl, vertical = 40.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = posterStyle(style, base),
            color = Color.White,
            textAlign = TextAlign.Center
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MediaCarousel(
    media: List<MediaItemDto>,
    onClick: (() -> Unit)?,
    onDoubleClick: () -> Unit,
    showDots: Boolean = true,
    onPage: ((Int) -> Unit)? = null
) {
    val first = media.first()
    val declared = remember(first.id) { MediaFrame.rawRatio(first.width, first.height) }
    var loaded by remember(first.id) { mutableStateOf<Float?>(null) }
    val raw = loaded ?: declared
    val target = MediaFrame.frameRatio(raw)
    val ratio by animateFloatAsState(target, spring(stiffness = Spring.StiffnessMediumLow), label = "mediaRatio")
    val pager = rememberPagerState { media.size }
    if (onPage != null) LaunchedEffect(pager.currentPage) { onPage(pager.currentPage) }
    var viewerAt by remember(first.id) { mutableStateOf<Int?>(null) }
    viewerAt?.let { start ->
        MediaViewer(media = media.filter { it.kind != "video" }, startIndex = start, onDismiss = { viewerAt = null })
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(ratio)
            .background(ZolieTheme.colors.surfaceContainer)
    ) {
        HorizontalPager(
            state = pager,
            key = { media[it].id },
            // CAMBODIA TODAY: where the panel is on, a single photo leaves sideways swipes to it
            userScrollEnabled = media.size > 1 || LocalOpenToday.current == null,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val item = media[page]
            if (item.kind == "video") {
                PostVideo(item, active = pager.settledPage == page)
            } else {
                PostImage(
                    item = item,
                    letterbox = MediaFrame.needsLetterbox(if (page == 0) raw else MediaFrame.rawRatio(item.width, item.height)),
                    onRatio = { if (page == 0) loaded = it },
                    modifier = Modifier
                        .fillMaxSize()
                        .combinedClickable(
                            onClick = { viewerAt = media.filter { it.kind != "video" }.indexOfFirst { it.id == item.id }.coerceAtLeast(0) },
                            onDoubleClick = onDoubleClick
                        )
                )
            }
        }
        if (media.size > 1) {
            Text(
                text = stringResource(R.string.feed_media_position, pager.currentPage + 1, media.size),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(ZolieSpacing.md)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.6f))
                    .padding(horizontal = 9.dp, vertical = 4.dp)
            )
            if (showDots) Row(
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = ZolieSpacing.md),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                repeat(media.size) { index ->
                    Box(
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = if (index == pager.currentPage) 1f else 0.5f))
                    )
                }
            }
        }
    }
}

@Composable
private fun PostVideo(item: MediaItemDto, active: Boolean) {
    var started by rememberSaveable(item.id) { mutableStateOf(false) }
    val url = item.url.orEmpty()
    val videoCache = LocalContext.current.videoCache
    val playing = started && active
    // The list composes a post when it is on screen or about to be.
    LaunchedEffect(mediaCacheKey(url), playing) { if (!playing && active && url.isNotEmpty()) videoCache.preloadPost(url) }
    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        if (playing) {
            val player = rememberSimplePlayer(url)
            LaunchedEffect(player) {
                videoCache.stopPreload(url)
                player.play()
            }
            val stalled = rememberStalled(!player.hasFailed && (!player.isReady || (player.isPlaying && player.isBuffering)))
            PlayerSurface(player)
            if (!player.hasFrame) VideoPoster(item)
            Box(
                Modifier
                    .fillMaxSize()
                    .clickable(
                        onClickLabel = stringResource(if (player.isPlaying) R.string.feed_a11y_pause else R.string.feed_a11y_play)
                    ) { if (player.isPlaying) player.pause() else player.play() },
                contentAlignment = Alignment.Center
            ) {
                when {
                    player.hasFailed -> Text(
                        text = stringResource(R.string.feed_video_failed),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White
                    )
                    stalled -> CircularProgressIndicator(color = Color.White)
                    player.isReady && !player.isPlaying -> PlayBadge()
                }
            }
        } else {
            Box(
                Modifier.fillMaxSize().clickable { started = true },
                contentAlignment = Alignment.Center
            ) {
                VideoPoster(item)
                PlayBadge()
                videoLength(item.durationMs)?.let { length ->
                    Text(
                        text = length,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(ZolieSpacing.md)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.6f))
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun VideoPoster(item: MediaItemDto) {
    item.previewUrl?.let { poster ->
        AsyncImage(
            model = poster,
            contentDescription = item.altText,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun PlayBadge() {
    Box(
        modifier = Modifier.size(60.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.22f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            ZolieIcons.PlayArrow,
            contentDescription = stringResource(R.string.feed_a11y_play),
            tint = Color.White,
            modifier = Modifier.size(34.dp)
        )
    }
}

@Composable
internal fun SoundRow(sound: SoundDto) {
    val colors = ZolieTheme.colors
    val player = rememberSimplePlayer(sound.audioUrl.orEmpty())
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ZolieRadius.lg))
            .background(colors.surfaceContainer)
            .padding(ZolieSpacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = { if (player.isPlaying) player.pause() else player.play() }) {
            Icon(
                imageVector = if (player.isPlaying) Icons.Rounded.Pause else ZolieIcons.PlayArrow,
                contentDescription = stringResource(if (player.isPlaying) R.string.feed_a11y_pause else R.string.feed_a11y_play),
                tint = colors.brandPrimary
            )
        }
        Column(Modifier.weight(1f)) {
            Text(sound.title, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val detail = if (player.hasFailed) stringResource(R.string.feed_video_failed) else sound.artistName
            if (!detail.isNullOrBlank()) {
                Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, maxLines = 1)
            }
        }
    }
}

@Composable
fun PollBlock(poll: PollDto, onVote: (String) -> Unit) {
    val colors = ZolieTheme.colors
    val now = rememberNow(30_000L)
    val left = poll.timeLeft(now)
    val ended = left == TimeLeft.Ended
    val shown = if (ended && !poll.ended) poll.copy(ended = true) else poll
    Column(verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
        shown.options.forEach { option ->
            val voted = option.id in shown.votedOptionIds
            val fraction by animateFloatAsState(
                targetValue = if (shown.showsResults) option.percent / 100f else 0f,
                animationSpec = tween(ZolieMotion.EMPHASIZED_MS),
                label = "pollBar"
            )
            val barColor = if (voted) colors.brandPrimary.copy(alpha = 0.24f) else colors.brandPrimary.copy(alpha = 0.1f)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(ZolieRadius.md))
                    .background(colors.surfaceContainer)
                    .drawBehind { drawRect(barColor, size = Size(size.width * fraction, size.height)) }
                    .border(1.dp, if (voted) colors.brandPrimary else Color.Transparent, RoundedCornerShape(ZolieRadius.md))
                    .clickable(enabled = shown.canVote(option.id), role = Role.Button) { onVote(option.id) }
                    .padding(horizontal = ZolieSpacing.md, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = option.text,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (voted) FontWeight.SemiBold else FontWeight.Normal),
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                if (voted) {
                    Icon(
                        Icons.Rounded.CheckCircle,
                        contentDescription = stringResource(R.string.feed_a11y_your_vote),
                        tint = colors.brandPrimary,
                        modifier = Modifier.padding(horizontal = 6.dp).size(18.dp)
                    )
                }
                if (shown.showsResults) {
                    Text(
                        text = "${option.percent}%",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textPrimary
                    )
                }
            }
        }
        val details = listOfNotNull(
            pluralStringResource(R.plurals.feed_poll_votes, shown.totalVotes, shown.totalVotes),
            when (left) {
                null -> null
                TimeLeft.Ended -> stringResource(R.string.feed_poll_ended)
                is TimeLeft.Days -> stringResource(R.string.feed_poll_days_left, left.value)
                is TimeLeft.Hours -> stringResource(R.string.feed_poll_hours_left, left.value)
                is TimeLeft.Minutes -> stringResource(R.string.feed_poll_minutes_left, left.value)
            },
            if (shown.allowMultiple && !ended) stringResource(R.string.feed_poll_multiple) else null
        )
        Text(
            text = details.joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            modifier = Modifier.padding(horizontal = ZolieSpacing.xs)
        )
    }
}

@Composable
private fun PostActionRow(post: PostDto, callbacks: PostCardCallbacks) {
    val colors = ZolieTheme.colors
    val showLikes = !post.hideLikeCount || post.isMine
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        ReactionPillWithPicker(
            likedByMe = post.likedByMe,
            myReaction = post.myReaction,
            topReactions = if (showLikes) post.topReactions else emptyList(),
            count = post.likeCount.takeIf { showLikes },
            accessibilityLabel = stringResource(R.string.a11y_like),
            onQuickToggle = callbacks.onQuickReact,
            onSelectReaction = callbacks.onReact
        )
        if (callbacks.onReactors != null && showLikes && post.likeCount > 0) {
            IconButton(onClick = callbacks.onReactors, modifier = Modifier.size(width = 40.dp, height = 48.dp)) {
                Icon(
                    ZolieIcons.Group,
                    contentDescription = stringResource(R.string.feed_menu_reactions),
                    tint = colors.iconInactive,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Spacer(Modifier.weight(1f))
        ActionButton(
            icon = ZolieIcons.ChatBubble,
            label = stringResource(R.string.a11y_comment),
            count = post.commentCount,
            onClick = callbacks.onComment
        )
        ActionButton(
            icon = ZolieIcons.Share,
            label = stringResource(R.string.a11y_share),
            count = post.shareCount,
            onClick = callbacks.onShare
        )
        val saveScale = rememberPopScale(post.savedByMe)
        val saveTint by animateColorAsState(if (post.savedByMe) colors.brandPrimary else colors.iconInactive, label = "saveTint")
        IconButton(onClick = callbacks.onSave) {
            Icon(
                imageVector = if (post.savedByMe) ZolieIcons.BookmarkFilled else ZolieIcons.Bookmark,
                contentDescription = stringResource(if (post.savedByMe) R.string.feed_a11y_unsave else R.string.a11y_save_post),
                tint = saveTint,
                modifier = Modifier.size(22.dp).graphicsLayer { scaleX = saveScale; scaleY = saveScale }
            )
        }
    }
}

@Composable
private fun ActionButton(icon: ImageVector, label: String, count: Int, onClick: () -> Unit) {
    val colors = ZolieTheme.colors
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClickLabel = label, role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = label, tint = colors.iconInactive, modifier = Modifier.size(20.dp))
        if (count > 0) {
            Spacer(Modifier.width(5.dp))
            Text(
                text = compactCount(count.toLong()),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 13.sp),
                color = colors.textPrimary
            )
        }
    }
}

@Composable
fun HiddenPostCard(onUndo: () -> Unit, modifier: Modifier = Modifier) {
    val colors = ZolieTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ZolieRadius.xl))
            .background(colors.surfaceContainer)
            .padding(ZolieSpacing.lg),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Outlined.VisibilityOff, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(ZolieSpacing.md))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.feed_hidden_title), style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
            Text(stringResource(R.string.feed_hidden_body), style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        }
        TextButton(onClick = onUndo) { Text(stringResource(R.string.feed_undo), color = colors.brandPrimary) }
    }
}

@Composable
private fun PostImage(item: MediaItemDto, letterbox: Boolean, onRatio: (Float) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val request = remember(item.url) {
        ImageRequest.Builder(context)
            .data(item.url)
            .transformations(TrimBlackBarsTransformation())
            .build()
    }
    val description = item.altText?.takeIf { it.isNotBlank() } ?: stringResource(R.string.feed_a11y_photo)
    val backdrop = remember(item.url) {
        ImageRequest.Builder(context)
            .data(item.url)
            .size(BACKDROP_PX)
            .transformations(TrimBlackBarsTransformation(), SmallBlurTransformation())
            .crossfade(false)
            .build()
    }
    Box(modifier) {
        if (letterbox) {
            AsyncImage(
                model = backdrop,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.Low,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = 1.15f
                        scaleY = 1.15f
                        alpha = 0.85f
                    }
            )
        }
        AsyncImage(
            model = request,
            contentDescription = description,
            contentScale = if (letterbox) ContentScale.Fit else ContentScale.Crop,
            onSuccess = { state ->
                val drawable = state.result.drawable
                MediaFrame.rawRatio(drawable.intrinsicWidth, drawable.intrinsicHeight)?.let(onRatio)
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}

/** A text-only post, X-style: avatar on the left, then name and time, the words, and a quiet action row. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TextPostCard(post: PostDto, callbacks: PostCardCallbacks, modifier: Modifier, showPinned: Boolean) {
    val colors = ZolieTheme.colors
    val haptic = LocalHapticFeedback.current
    val time = RelativeTimeFormatter.format(LocalContext.current, post.createdAt)
    var burst by remember(post.id) { mutableIntStateOf(0) }
    Box(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ZolieRadius.xl))
            .background(colors.surfaceDefault.copy(alpha = if (colors.isDark) 0.6f else 0.75f))
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = { callbacks.onOpen?.invoke() },
                    onDoubleClick = {
                        burst++
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (!post.likedByMe && post.myReaction == null) callbacks.onQuickReact()
                    }
                )
                .padding(start = ZolieSpacing.md, top = ZolieSpacing.md, bottom = ZolieSpacing.xs)
        ) {
            UserAvatarCircle(
                avatarUrl = post.author.avatarUrl,
                displayName = post.author.displayName,
                size = 42.dp,
                modifier = Modifier.clip(CircleShape).then(callbacks.onAuthor?.let { Modifier.clickable(onClick = it) } ?: Modifier)
            )
            Spacer(Modifier.width(ZolieSpacing.md))
            Column(Modifier.weight(1f)) {
                if (post.isPinned && showPinned) PinnedBadge()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier
                            .weight(1f)
                            .then(callbacks.onAuthor?.let { Modifier.clickable(onClick = it) } ?: Modifier),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            post.author.displayName,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Text(
                            " @${post.author.username} · $time",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                    callbacks.onMenu?.let { menu ->
                        IconButton(onClick = menu, modifier = Modifier.size(40.dp)) {
                            Icon(ZolieIcons.MoreHoriz, contentDescription = stringResource(R.string.feed_a11y_more), tint = colors.iconInactive)
                        }
                    }
                }
                TextPostText(post.caption.orEmpty(), Modifier.padding(end = ZolieSpacing.md, top = 2.dp), onOpen = callbacks.onOpen)
                Spacer(Modifier.height(ZolieSpacing.xs))
                Box(Modifier.padding(end = ZolieSpacing.sm)) { PostActionRow(post, callbacks) }
            }
        }
        BurstOverlay(trigger = burst, emoji = post.myReaction ?: "💜", modifier = Modifier.matchParentSize())
    }
}

/** The letterbox fill is decoded this small and blurred once; stretched, it reads like a live blur. */
private const val BACKDROP_PX = 48
