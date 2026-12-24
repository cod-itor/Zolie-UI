package com.zolie.app.feature.clips

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ReactionPillWithPicker
import com.zolie.app.core.designsystem.components.UserAvatarCircle
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonSize
import com.zolie.app.core.designsystem.components.ZolieHeaderIconButton
import com.zolie.app.core.designsystem.theme.ZolieMotion
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.di.AppContainer
import com.zolie.app.core.media.mediaCacheKey
import com.zolie.app.core.media.rememberStalled
import com.zolie.app.core.network.dto.PlaceDto
import com.zolie.app.core.network.dto.ReelDto
import com.zolie.app.core.network.dto.ReelFeedTabValues
import com.zolie.app.core.network.dto.ReportTargetTypeValues
import com.zolie.app.core.network.dto.SoundDto
import com.zolie.app.core.ui.CursorPager
import com.zolie.app.core.ui.EmptySpec
import com.zolie.app.core.ui.ZolieStateContent
import com.zolie.app.core.ui.rememberAnimationsOff
import com.zolie.app.feature.people.ConfirmDialog
import com.zolie.app.feature.people.ContentCommentsSheet
import com.zolie.app.feature.people.FollowButton
import com.zolie.app.feature.people.LocalPeopleHost
import com.zolie.app.feature.people.MessageEffect
import com.zolie.app.feature.people.PagerErrorEffect
import com.zolie.app.feature.people.PeopleSheet
import com.zolie.app.feature.people.PillTabs
import com.zolie.app.feature.people.ReportSheet
import com.zolie.app.feature.people.RichCaption
import com.zolie.app.feature.people.SheetAction
import com.zolie.app.feature.people.VerifiedBadge
import com.zolie.app.feature.people.compactCount
import com.zolie.app.feature.people.isCoveringShell
import com.zolie.app.feature.people.isKhmerLocale
import com.zolie.app.feature.people.peopleRepository
import com.zolie.app.feature.people.rememberReducedMotion
import com.zolie.app.feature.people.shareText
import com.zolie.app.feature.people.skeleton
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The Clips tab, or one clip opened from somewhere else ([firstClipId]) with the feed after it.
 * @param onBack null on the tab.
 */
@Composable
fun ClipsScreen(
    container: AppContainer,
    modifier: Modifier = Modifier,
    firstClipId: String? = null,
    focusCommentId: String? = null,
    onOpenSearch: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null,
    immersive: Boolean = false,
    onImmersiveChange: ((Boolean) -> Unit)? = null
) {
    val host = LocalPeopleHost.current
    val colors = ZolieTheme.colors
    val myId = host.me?.id
    val viewModel = viewModel(key = "clips-$firstClipId-$myId") {
        ClipsViewModel(
            repository = container.clipsRepository(),
            signedIn = myId != null,
            firstClipId = firstClipId,
            events = container.realtime.events,
            watchClip = { container.realtime.watches.set("clips-$firstClipId", reels = listOf(it)) }
        )
    }
    MessageEffect(viewModel)
    PagerErrorEffect(viewModel.clips)

    var started by remember { mutableStateOf(false) }
    LifecycleStartEffect(viewModel) {
        started = true
        onStopOrDispose {
            started = false
            viewModel.flushViews()
        }
    }
    DisposableEffect(viewModel) {
        onDispose { container.realtime.watches.clear("clips-$firstClipId") }
    }
    val covered = onBack == null && host.isCoveringShell()
    var localImmersive by rememberSaveable { mutableStateOf(ClipsViewRules.startsImmersive(firstClipId != null, false)) }
    val isImmersive = if (onImmersiveChange != null) immersive else localImmersive
    val setImmersive: (Boolean) -> Unit = { on -> if (onImmersiveChange != null) onImmersiveChange(on) else localImmersive = on }
    val shownNow = started && !covered
    ImmersiveSystemBars(on = isImmersive && shownNow)
    BackHandler(enabled = isImmersive && onBack == null && shownNow) { setImmersive(false) }
    val animationsOff = rememberAnimationsOff()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                when {
                    isImmersive -> Color.Black
                    colors.isDark -> colors.surfaceBackground
                    else -> colors.surfaceContainerTint
                }
            )
            .then(if (isImmersive) Modifier else Modifier.statusBarsPadding())
            .then(if (onBack != null && !isImmersive) Modifier.navigationBarsPadding() else Modifier)
    ) {
        AnimatedVisibility(
            visible = !isImmersive,
            enter = if (animationsOff) EnterTransition.None else expandVertically() + fadeIn(),
            exit = if (animationsOff) ExitTransition.None else shrinkVertically() + fadeOut()
        ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)
        ) {
            if (onBack != null) {
                ZolieHeaderIconButton(
                    Icons.AutoMirrored.Rounded.ArrowBack, onBack, contentDescription = stringResource(R.string.people_back)
                )
            }
            if (firstClipId == null) {
                PillTabs(
                    tabs = listOf(
                        ReelFeedTabValues.FOR_YOU to stringResource(R.string.home_tab_for_you),
                        ReelFeedTabValues.FOLLOWING to stringResource(R.string.profile_following)
                    ),
                    selected = viewModel.tab,
                    onSelect = { if (it == ReelFeedTabValues.FOLLOWING) host.ifSignedIn { viewModel.selectTab(it) } else viewModel.selectTab(it) },
                    modifier = Modifier.weight(1f)
                )
            } else {
                Text(
                    stringResource(R.string.tab_clips), style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary, modifier = Modifier.weight(1f)
                )
            }
            ZolieHeaderIconButton(
                Icons.Outlined.Add, { host.openClipUpload() }, contentDescription = stringResource(R.string.people_clip_new)
            )
            if (onOpenSearch != null) {
                ZolieHeaderIconButton(
                    Icons.Outlined.Search, onOpenSearch, contentDescription = stringResource(R.string.a11y_search)
                )
            }
        }
        }

        val following = viewModel.tab == ReelFeedTabValues.FOLLOWING
        ZolieStateContent(
            state = viewModel.clips.state,
            onRetry = { viewModel.clips.refresh() },
            empty = EmptySpec(
                icon = Icons.Outlined.VideoLibrary,
                title = stringResource(if (following) R.string.people_clips_following_title else R.string.people_clips_empty_title),
                subtitle = stringResource(if (following) R.string.people_clips_following_body else R.string.people_clips_empty_body),
                actionLabel = stringResource(if (following) R.string.people_suggested_title else R.string.people_clip_new),
                onAction = { if (following) host.openSuggested() else host.openClipUpload() }
            ),
            loading = {
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = ZolieSpacing.lg)
                        .padding(bottom = if (onBack == null) 170.dp else 70.dp)
                        .skeleton(RoundedCornerShape(24.dp))
                )
            },
            modifier = Modifier.weight(1f)
        ) {
            ClipPager(
                viewModel = viewModel,
                clips = viewModel.clips,
                container = container,
                active = started && !covered,
                bottomPadding = when {
                    isImmersive -> 0.dp
                    onBack == null -> 108.dp
                    else -> ZolieSpacing.sm
                },
                immersive = isImmersive,
                onToggleImmersive = { setImmersive(!isImmersive) },
                firstClipId = firstClipId,
                focusCommentId = focusCommentId,
                onDeleted = { id ->
                    host.markDeleted(id)
                    if (id == firstClipId) onBack?.invoke()
                }
            )
        }
    }
}

@Composable
private fun ClipPager(
    viewModel: ClipsViewModel,
    clips: CursorPager<ReelDto, String>,
    container: AppContainer,
    active: Boolean,
    bottomPadding: Dp,
    immersive: Boolean,
    onToggleImmersive: () -> Unit,
    firstClipId: String?,
    focusCommentId: String?,
    onDeleted: (String) -> Unit
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val host = LocalPeopleHost.current
    val visible = clips.items.filterNot { host.isDeleted(it.id) }
    val pagerState = key(clips) { rememberPagerState { visible.size } }
    val pool = remember { ClipPlayerPool(context.applicationContext, viewModel::onPlaybackError) }
    val dataSaver = host.me?.settings?.dataSaver == true
    val videoCache = container.videoCache
    val current = visible.getOrNull(pagerState.settledPage)
    val upcoming = visible.drop(pagerState.settledPage + 1).take(2)
    var paused by remember(current?.id) { mutableStateOf(false) }
    var commentsFor by rememberSaveable { mutableStateOf<String?>(null) }
    var focusHandled by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(focusCommentId, clips.items.size) {
        if (focusCommentId != null && !focusHandled && clips.items.any { it.id == firstClipId }) {
            focusHandled = true
            commentsFor = firstClipId
        }
    }
    var menuFor by rememberSaveable { mutableStateOf<String?>(null) }

    DisposableEffect(pool) { onDispose { pool.releaseAll() } }
    val view = LocalView.current
    val playing = active && !paused && current != null
    DisposableEffect(view, playing) {
        view.keepScreenOn = playing
        onDispose { view.keepScreenOn = false }
    }
    LaunchedEffect(active) { if (!active) pool.releaseAll() }
    LaunchedEffect(current?.id, current?.videoUrl, viewModel.linkVersions[current?.id], active, paused, ClipSound.muted) {
        val url = current?.videoUrl
        if (!active) return@LaunchedEffect
        if (url == null) {
            // A clip that isn't ready has no video; the one before it must not play on unseen.
            pool.pauseAll()
            return@LaunchedEffect
        }
        // The clip before stops at once, also while the preload of this one is being ended.
        if (pool.playerFor(current.id) == null) pool.pauseAll()
        videoCache.stopPreload(url)
        pool.show(id = current.id, url = url, playing = !paused, muted = ClipSound.muted)
    }
    LaunchedEffect(current?.id, upcoming.map { it.videoUrl?.let(::mediaCacheKey) }, active, dataSaver) {
        val id = current?.id ?: return@LaunchedEffect
        if (!active || dataSaver) return@LaunchedEffect
        // On a slow network the clip being watched comes first.
        while (pool.playerFor(id)?.hasReserve != true) delay(250)
        upcoming.take(videoCache.preloadLimit).forEachIndexed { index, clip ->
            val url = clip.videoUrl ?: return@forEachIndexed
            videoCache.preload(url)
            if (index == 0) pool.prepareNext(clip.id, url, currentId = id)
        }
    }
    LaunchedEffect(current?.id, active) {
        val id = current?.id ?: return@LaunchedEffect
        if (!active) return@LaunchedEffect
        viewModel.onClipShown(id)
        var last = pool.playerFor(id)?.positionMs ?: 0L
        while (true) {
            delay(500)
            val player = pool.playerFor(id) ?: continue
            val position = player.positionMs
            viewModel.onWatched(id, watchedDelta(last, position, player.durationMs))
            last = position
        }
    }
    LaunchedEffect(pagerState.settledPage, visible.size) {
        if (pagerState.settledPage >= visible.size - 3) clips.loadMore()
    }

    VerticalPager(
        state = pagerState,
        key = { visible.getOrNull(it)?.id ?: it },
        beyondViewportPageCount = 1,
        modifier = Modifier.fillMaxSize()
    ) { page ->
        val clip = visible.getOrNull(page) ?: return@VerticalPager
        val isCurrent = clip.id == current?.id
        ClipPage(
            clip = clip,
            player = pool.playerFor(clip.id),
            isCurrent = isCurrent,
            paused = isCurrent && paused,
            failed = viewModel.failedClips[clip.id] == true,
            topReactions = viewModel.topReactions[clip.id] ?: listOfNotNull(clip.myReaction),
            bottomPadding = bottomPadding,
            immersive = immersive,
            onToggleImmersive = onToggleImmersive,
            onTogglePause = { paused = !paused },
            onRetry = { viewModel.retryPlayback(clip.id) },
            onDoubleTap = { host.ifSignedIn { viewModel.like(clip) } },
            onReact = { host.ifSignedIn { viewModel.react(clip, it) } },
            onComment = { commentsFor = clip.id },
            onShare = {
                context.shareText(resources.getString(R.string.people_clip_share, clip.author.username, clip.caption.orEmpty()).trim())
                viewModel.countShare(clip)
            },
            onSave = { host.ifSignedIn { viewModel.toggleSave(clip) } },
            onMore = { host.ifSignedIn { menuFor = clip.id } }
        )
    }

    clips.items.firstOrNull { it.id == commentsFor }?.let { clip ->
        ContentCommentsSheet(
            targetId = clip.id, isClip = true, commentsEnabled = clip.commentsEnabled, container = container,
            onCountChange = { viewModel.changeCommentCount(clip.id, it) }, onDismiss = { commentsFor = null },
            ownsContent = clip.author.id == host.me?.id,
            focusCommentId = focusCommentId.takeIf { clip.id == firstClipId }
        )
    }
    clips.items.firstOrNull { it.id == menuFor }?.let { clip ->
        ClipMenu(clip, container, onDelete = { viewModel.delete(clip) { onDeleted(clip.id) } }, onDismiss = { menuFor = null })
    }
}

@Composable
private fun ClipMenu(clip: ReelDto, container: AppContainer, onDelete: () -> Unit, onDismiss: () -> Unit) {
    var step by rememberSaveable(clip.id) { mutableStateOf(false) }
    when {
        !step -> PeopleSheet(onDismiss = onDismiss) {
            if (clip.isMine) {
                SheetAction(Icons.Outlined.DeleteOutline, stringResource(R.string.people_delete), destructive = true) { step = true }
            } else {
                SheetAction(Icons.Outlined.Flag, stringResource(R.string.people_report), destructive = true) { step = true }
            }
        }
        clip.isMine -> ConfirmDialog(
            title = stringResource(R.string.people_delete_clip_title),
            body = stringResource(R.string.people_delete_body),
            confirmLabel = stringResource(R.string.people_delete),
            onConfirm = onDelete,
            onDismiss = onDismiss
        )
        else -> ReportSheet(
            ReportTargetTypeValues.REEL, clip.id, remember { container.peopleRepository() }, onDismiss = onDismiss
        )
    }
}

@Composable
private fun ClipPage(
    clip: ReelDto,
    player: ClipPlayer?,
    isCurrent: Boolean,
    paused: Boolean,
    failed: Boolean,
    topReactions: List<String>,
    bottomPadding: Dp,
    immersive: Boolean,
    onToggleImmersive: () -> Unit,
    onTogglePause: () -> Unit,
    onRetry: () -> Unit,
    onDoubleTap: () -> Unit,
    onReact: (String) -> Unit,
    onComment: () -> Unit,
    onShare: () -> Unit,
    onSave: () -> Unit,
    onMore: () -> Unit
) {
    val colors = ZolieTheme.colors
    val host = LocalPeopleHost.current
    Column(
        Modifier
            .fillMaxSize()
            .then(
                if (immersive) Modifier
                else Modifier.padding(horizontal = ZolieSpacing.lg).padding(top = ZolieSpacing.xs, bottom = bottomPadding)
            )
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(if (immersive) RectangleShape else RoundedCornerShape(24.dp))
                .background(Color.Black)
        ) {
            if (player != null) key(player) { ClipVideo(player, Modifier.fillMaxSize()) }
            // The cover stays until the first frame is drawn, so swiping never flashes black.
            val coverAlpha by animateFloatAsState(
                if (player?.hasFrame == true) 0f else 1f, tween(ZolieMotion.FAST_MS), label = "cover"
            )
            AsyncImage(
                model = clip.thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = coverAlpha }
            )
            if (clip.state == ClipState.READY) TapLayer(paused, onTogglePause, onDoubleTap)
            val stalled = rememberStalled(isCurrent && !paused && player?.isBuffering == true)
            when {
                clip.state != ClipState.READY -> ClipNotReady(clip.state, Modifier.align(Alignment.Center))
                failed -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.people_clip_failed), style = MaterialTheme.typography.titleSmall, color = Color.White)
                    Spacer(Modifier.height(ZolieSpacing.md))
                    ZolieButton(stringResource(R.string.people_retry), onRetry, size = ZolieButtonSize.Small)
                }
                stalled -> CircularProgressIndicator(
                    color = Color.White, strokeWidth = 3.dp, modifier = Modifier.align(Alignment.Center).size(36.dp)
                )
            }
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .then(
                        if (immersive) Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                        else Modifier
                    )
                    .padding(ZolieSpacing.sm)
            ) {
                OverlayIcon(
                    if (ClipSound.muted) Icons.AutoMirrored.Outlined.VolumeOff else Icons.AutoMirrored.Outlined.VolumeUp,
                    stringResource(if (ClipSound.muted) R.string.people_a11y_unmute else R.string.people_a11y_mute)
                ) { ClipSound.muted = !ClipSound.muted }
                OverlayIcon(
                    if (immersive) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen,
                    stringResource(if (immersive) R.string.clips_a11y_exit_full_screen else R.string.clips_a11y_full_screen),
                    onToggleImmersive
                )
            }
            ClipInfo(clip, Modifier.align(Alignment.BottomStart))
        }

        ProgressBar(player.takeIf { isCurrent })

        Row(
            modifier = if (immersive) {
                Modifier
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                    .padding(horizontal = ZolieSpacing.sm)
            } else Modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // The server refuses these until the clip is ready.
            if (clip.state == ClipState.READY) {
                ReactionPillWithPicker(
                    likedByMe = clip.likedByMe,
                    myReaction = clip.myReaction,
                    topReactions = topReactions,
                    count = clip.likeCount,
                    accessibilityLabel = stringResource(R.string.a11y_like),
                    onQuickToggle = { onReact(clip.myReaction?.takeIf { clip.likedByMe } ?: DEFAULT_REACTION) },
                    onSelectReaction = onReact
                )
                CountPill(Icons.Outlined.ChatBubbleOutline, stringResource(R.string.a11y_comment), clip.commentCount, onComment)
                CountPill(Icons.Outlined.Share, stringResource(R.string.a11y_share), clip.shareCount, onShare)
                Spacer(Modifier.weight(1f))
                PlainIcon(
                    if (clip.savedByMe) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                    stringResource(if (clip.savedByMe) R.string.people_a11y_unsave else R.string.action_save),
                    when {
                        clip.savedByMe -> colors.brandPrimary
                        immersive -> Color.White
                        else -> colors.iconDefault
                    },
                    onSave
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            if (!host.isGuest) PlainIcon(Icons.Outlined.MoreHoriz, stringResource(R.string.people_more_options), if (immersive) Color.White else colors.iconDefault, onMore)
        }
    }
}

/** Only the owner sees this: other people get a clip once it is ready. */
@Composable
private fun ClipNotReady(state: ClipState, modifier: Modifier) {
    val failed = state == ClipState.FAILED
    Column(
        modifier.padding(horizontal = ZolieSpacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)
    ) {
        if (failed) {
            Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = Color.White, modifier = Modifier.size(44.dp))
        } else {
            CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp, modifier = Modifier.size(36.dp))
        }
        Text(
            stringResource(if (failed) R.string.people_clip_process_failed else R.string.people_processing),
            style = MaterialTheme.typography.titleMedium, color = Color.White, textAlign = TextAlign.Center
        )
        Text(
            stringResource(if (failed) R.string.video_clip_failed_hint else R.string.video_clip_processing_hint),
            style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f), textAlign = TextAlign.Center
        )
    }
}

/** Tap to pause, double tap to like with a heart burst. */
@Composable
private fun TapLayer(paused: Boolean, onTogglePause: () -> Unit, onDoubleTap: () -> Unit) {
    val scope = rememberCoroutineScope()
    val reducedMotion = rememberReducedMotion()
    val burst = remember { Animatable(0f) }
    val togglePause by rememberUpdatedState(onTogglePause)
    val doubleTap by rememberUpdatedState(onDoubleTap)
    val label = stringResource(if (paused) R.string.people_a11y_play else R.string.people_a11y_pause)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .semantics {
                contentDescription = label
                onClick {
                    togglePause()
                    true
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { togglePause() },
                    onDoubleTap = {
                        doubleTap()
                        scope.launch {
                            if (reducedMotion) {
                                burst.snapTo(1f)
                                delay(400)
                                burst.snapTo(0f)
                            } else {
                                burst.snapTo(0.3f)
                                burst.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 500f))
                                burst.animateTo(0f, tween(ZolieMotion.STANDARD_MS))
                            }
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.Filled.Favorite, contentDescription = null, tint = Color.White,
            modifier = Modifier.size(110.dp).graphicsLayer {
                scaleX = burst.value
                scaleY = burst.value
                alpha = burst.value.coerceIn(0f, 1f)
            }
        )
        if (paused) {
            Icon(
                Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White,
                modifier = Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)).padding(16.dp).size(40.dp)
            )
        }
    }
}

@Composable
private fun ClipInfo(clip: ReelDto, modifier: Modifier) {
    val host = LocalPeopleHost.current
    var expanded by rememberSaveable(clip.id) { mutableStateOf(false) }
    Column(
        modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f))))
            .padding(ZolieSpacing.lg)
    ) {
        Spacer(Modifier.height(ZolieSpacing.xl))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .heightIn(min = 48.dp)
                    .clickable { host.openProfile(clip.author.username) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)
            ) {
                UserAvatarCircle(clip.author.avatarUrl, clip.author.displayName, size = 34.dp)
                Text(
                    "@${clip.author.username}", style = MaterialTheme.typography.titleSmall, color = Color.White,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
                )
                if (clip.author.verified) VerifiedBadge(size = 14.dp)
            }
            Spacer(Modifier.width(ZolieSpacing.sm))
            if (!clip.isMine) FollowButton(clip.author, onDark = true)
        }
        if (!clip.caption.isNullOrBlank()) {
            RichCaption(
                clip.caption, color = Color.White, linkColor = Color.White,
                maxLines = if (expanded) 12 else 2,
                modifier = Modifier.clickable(interactionSource = null, indication = null) { expanded = !expanded }
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.md), verticalAlignment = Alignment.CenterVertically) {
            clip.sound?.let { sound -> InfoLink(Icons.Outlined.MusicNote, sound.label()) { host.openSound(sound.id) } }
            clip.place?.let { place ->
                val open = host.openPlaceAction
                InfoLink(Icons.Outlined.LocationOn, place.label(), open?.let { { it(place) } })
            }
            if (clip.sound == null && clip.place == null) {
                Text(
                    stringResource(R.string.people_views, compactCount(clip.viewCount)),
                    style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.padding(top = ZolieSpacing.sm)
                )
            }
        }
    }
}

@Composable
private fun RowScope.InfoLink(icon: ImageVector, text: String, onClick: (() -> Unit)?) {
    Row(
        modifier = Modifier
            .weight(1f, fill = false)
            .clickable(enabled = onClick != null) { onClick?.invoke() }
            .heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(
            text, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.85f),
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}

fun SoundDto.label(): String = if (artistName.isNullOrBlank()) title else "$title · $artistName"

@Composable
fun PlaceDto.label(): String = if (isKhmerLocale() && nameKm.isNotBlank()) nameKm else nameEn

/** Drawn, not recomposed: only the draw phase runs while the clip plays. */
@Composable
private fun ProgressBar(player: ClipPlayer?) {
    val colors = ZolieTheme.colors
    var progress by remember(player?.clipId) { mutableFloatStateOf(0f) }
    LaunchedEffect(player) {
        while (player != null) {
            withFrameMillis { }
            val duration = player.durationMs
            progress = if (duration > 0) (player.positionMs / duration.toFloat()).coerceIn(0f, 1f) else 0f
        }
    }
    Box(
        Modifier.fillMaxWidth().padding(vertical = 10.dp).height(4.dp).clip(CircleShape).background(colors.borderDefault)
            .drawBehind {
                drawRoundRect(
                    colors.brandPrimary, size = size.copy(width = size.width * progress), cornerRadius = CornerRadius(size.height / 2)
                )
            }
    )
}

@Composable
private fun CountPill(icon: ImageVector, label: String, count: Int, onClick: () -> Unit) {
    val colors = ZolieTheme.colors
    Box(
        modifier = Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(colors.surfaceDefault)
                .border(1.dp, colors.borderSubtle, CircleShape)
                .padding(horizontal = 11.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = label, tint = colors.iconDefault, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                compactCount(count.toLong()),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = colors.textPrimary
            )
        }
    }
}

@Composable
private fun OverlayIcon(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = Color.White,
            modifier = Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)).padding(9.dp).size(18.dp)
        )
    }
}

@Composable
private fun PlainIcon(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp)) }
}
