package com.zolie.app.feature.clips

import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zolie.app.R
import com.zolie.app.core.demo.DemoClip
import com.zolie.app.core.demo.DemoContentStore
import com.zolie.app.core.designsystem.components.ReactionPillWithPicker
import com.zolie.app.core.designsystem.components.UserAvatarCircle
import com.zolie.app.core.designsystem.components.ZolieEmptyState
import com.zolie.app.core.designsystem.components.ZolieHeaderIconButton
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.dto.MeDto
import com.zolie.app.feature.home.CommentsSheet
import com.zolie.app.feature.home.FeedRepository
import kotlinx.coroutines.delay

@Composable
fun ClipsPlaceholderScreen(
    me: MeDto?,
    feedRepository: FeedRepository,
    // DEMO: replaced by People+Clips+Explore
    demoStore: DemoContentStore,
    onRequireAuth: () -> Unit,
    onOpenSearch: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    val isGuest = me == null
    val demoState by demoStore.state.collectAsStateWithLifecycle()

    var followingOnly by rememberSaveable { mutableStateOf(false) }
    var commentClipId by rememberSaveable { mutableStateOf<String?>(null) }

    val savedToast = stringResource(R.string.post_saved_toast)
    val unsavedToast = stringResource(R.string.post_unsaved_toast)
    val screenBackground = if (colors.isDark) colors.surfaceBackground else colors.surfaceContainerTint

    val visibleClips = remember(demoState.clips, followingOnly) {
        if (followingOnly) demoState.clips.filter { it.isFollowingAuthor } else demoState.clips
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(screenBackground)
            .statusBarsPadding()
    ) {
        // Header (Clips v2: Title + Tabs + Search)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.tab_clips),
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.width(ZolieSpacing.md))
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(colors.surfaceDefault)
                    .border(1.dp, colors.borderSubtle, CircleShape)
                    .padding(3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ClipHeaderTab(
                    label = stringResource(R.string.home_tab_for_you),
                    selected = !followingOnly,
                    onClick = { followingOnly = false },
                    modifier = Modifier.weight(1f)
                )
                ClipHeaderTab(
                    label = stringResource(R.string.profile_following),
                    selected = followingOnly,
                    onClick = {
                        if (isGuest) onRequireAuth() else followingOnly = true
                    },
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.width(ZolieSpacing.sm))
            ZolieHeaderIconButton(
                icon = Icons.Outlined.Search,
                onClick = onOpenSearch,
                contentDescription = stringResource(R.string.a11y_search)
            )
        }

        if (visibleClips.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(bottom = 110.dp)
            ) {
                ZolieEmptyState(
                    icon = Icons.Outlined.VideoLibrary,
                    title = stringResource(R.string.clips_placeholder_title),
                    subtitle = stringResource(R.string.clips_placeholder_body)
                )
            }
        } else {
            val pagerState = rememberPagerState(pageCount = { visibleClips.size })

            VerticalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) { page ->
                val clip = visibleClips[page]
                ClipCardPage(
                    clip = clip,
                    isActivePage = pagerState.currentPage == page,
                    onQuickReact = {
                        if (isGuest) onRequireAuth() else demoStore.toggleClipLike(clip.id)
                    },
                    onSelectReaction = { emoji ->
                        if (isGuest) onRequireAuth() else demoStore.reactToDemoClip(clip.id, emoji)
                    },
                    onComment = { commentClipId = clip.id },
                    onSave = {
                        if (isGuest) {
                            onRequireAuth()
                        } else {
                            val willSave = !clip.savedByMe
                            demoStore.toggleClipSave(clip.id)
                            onShowMessage(if (willSave) savedToast else unsavedToast)
                        }
                    },
                    onShare = {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(
                                Intent.EXTRA_TEXT,
                                context.getString(R.string.post_share_text, clip.author.username, clip.caption)
                            )
                        }
                        context.startActivity(Intent.createChooser(intent, null))
                    },
                    onFollow = {
                        if (isGuest) onRequireAuth() else demoStore.toggleFollow(clip.author.username)
                    }
                )
            }
        }
    }

    val activeCommentId = commentClipId
    if (activeCommentId != null) {
        CommentsSheet(
            targetId = activeCommentId,
            me = me,
            feedRepository = feedRepository,
            demoStore = demoStore,
            onRequireAuth = onRequireAuth,
            onCommentAdded = {},
            onDismiss = { commentClipId = null }
        )
    }
}

@Composable
private fun ClipHeaderTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(if (selected) colors.brandPrimary else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = if (selected) colors.brandOnPrimary else colors.textSecondary,
            maxLines = 1
        )
    }
}

@Composable
private fun ClipCardPage(
    clip: DemoClip,
    isActivePage: Boolean,
    onQuickReact: () -> Unit,
    onSelectReaction: (String) -> Unit,
    onComment: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit,
    onFollow: () -> Unit
) {
    val colors = ZolieTheme.colors
    var isPaused by remember(clip.id) { mutableStateOf(false) }
    var progress by remember(clip.id) { mutableFloatStateOf(0f) }

    LaunchedEffect(isActivePage, isPaused) {
        if (!isActivePage) {
            progress = 0f
            return@LaunchedEffect
        }
        while (!isPaused) {
            delay(80L)
            progress = if (progress >= 1f) 0f else progress + 0.008f
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = ZolieSpacing.lg, end = ZolieSpacing.lg, top = ZolieSpacing.xs, bottom = 108.dp)
    ) {
        // Rounded Clip Frame (Clips v2)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(24.dp))
                .background(Color.Black)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { isPaused = !isPaused }
        ) {
            Image(
                painter = painterResource(id = clip.imageRes),
                contentDescription = clip.caption,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            if (isPaused) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = stringResource(R.string.clips_paused),
                        tint = Color.White,
                        modifier = Modifier.size(40.dp)
                    )
                }
            }

            // Bottom Creator & Caption Overlay inside Clip Card
            Surface(
                shape = RoundedCornerShape(ZolieRadius.lg),
                color = Color.Black.copy(alpha = 0.58f),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(ZolieSpacing.md)
            ) {
                Column(modifier = Modifier.padding(ZolieSpacing.md)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        UserAvatarCircle(
                            avatarUrl = clip.author.avatarUrl,
                            displayName = clip.author.displayName,
                            size = 32.dp
                        )
                        Spacer(modifier = Modifier.width(ZolieSpacing.sm))
                        Text(
                            text = "@${clip.author.username}",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(modifier = Modifier.width(ZolieSpacing.sm))
                        Text(
                            text = stringResource(
                                if (clip.isFollowingAuthor) R.string.action_following else R.string.action_follow
                            ),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(
                                    if (clip.isFollowingAuthor) Color.White.copy(alpha = 0.22f) else colors.brandPrimary
                                )
                                .clickable(onClick = onFollow)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = clip.caption,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.md)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = Icons.Outlined.MusicNote,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = clip.soundTitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.LocationOn,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.8f),
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                text = clip.placeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.8f),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Progress Bar (Clips v2)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(CircleShape)
                .background(colors.borderDefault)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress.coerceIn(0.02f, 1f))
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(colors.brandPrimary)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Horizontal Actions Row below Clip (Clips v2: Reactions pill + Comment + Share + Bookmark)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)
        ) {
            ReactionPillWithPicker(
                likedByMe = clip.likedByMe,
                myReaction = clip.myReaction,
                topReactions = clip.topReactions,
                count = clip.likeCount,
                accessibilityLabel = stringResource(R.string.a11y_like),
                onQuickToggle = onQuickReact,
                onSelectReaction = onSelectReaction
            )
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.surfaceDefault)
                    .border(1.dp, colors.borderSubtle, CircleShape)
                    .clickable(onClick = onComment)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.ChatBubbleOutline,
                    contentDescription = stringResource(R.string.a11y_comment),
                    tint = colors.iconDefault,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = clip.commentCount.toString(),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textPrimary
                )
            }
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.surfaceDefault)
                    .border(1.dp, colors.borderSubtle, CircleShape)
                    .clickable(onClick = onShare)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Share,
                    contentDescription = stringResource(R.string.a11y_share),
                    tint = colors.iconDefault,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.a11y_share),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textPrimary
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceDefault)
                    .border(1.dp, colors.borderSubtle, CircleShape)
                    .clickable(onClick = onSave),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (clip.savedByMe) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                    contentDescription = stringResource(R.string.a11y_save_post),
                    tint = if (clip.savedByMe) colors.brandPrimary else colors.iconDefault,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}