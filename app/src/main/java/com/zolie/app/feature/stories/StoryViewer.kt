package com.zolie.app.feature.stories

import android.app.Activity
import android.content.ContextWrapper
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import coil.compose.AsyncImage
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.UserAvatarCircle
import com.zolie.app.core.designsystem.components.ZOLIE_REACTIONS
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieLoadingIndicator
import com.zolie.app.core.designsystem.components.ZolieTextField
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.media.rememberStalled
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.network.dto.ReportTargetTypeValues
import com.zolie.app.core.network.dto.StickerAnswerDto
import com.zolie.app.core.network.dto.StickerDto
import com.zolie.app.core.network.dto.StickerTypeValues
import com.zolie.app.core.network.dto.StoryAudienceValues
import com.zolie.app.core.network.dto.StoryDto
import com.zolie.app.core.network.dto.UserSummaryDto
import com.zolie.app.core.ui.CursorPager
import com.zolie.app.core.ui.HoldInAppBanners
import com.zolie.app.core.ui.UiState
import com.zolie.app.feature.feed.ConfirmDialog
import com.zolie.app.feature.feed.FeedBackgrounds
import com.zolie.app.feature.feed.FeedEnv
import com.zolie.app.feature.feed.FeedRoute
import com.zolie.app.feature.feed.FeedSheet
import com.zolie.app.feature.feed.MenuRow
import com.zolie.app.feature.feed.PagedSheet
import com.zolie.app.feature.feed.PersonRow
import com.zolie.app.feature.feed.PlayerSurface
import com.zolie.app.feature.feed.ReportSheet
import com.zolie.app.feature.feed.SheetTitle
import com.zolie.app.feature.feed.feedMessage
import com.zolie.app.feature.feed.rememberSimplePlayer
import com.zolie.app.feature.home.RelativeTimeFormatter
import com.zolie.app.feature.media.previewUrl
import kotlin.math.abs
import kotlin.math.roundToInt

private const val HOLD_MS = 180L
private const val MAX_FRAME_MS = 100f

private sealed interface StorySheet {
    data object Menu : StorySheet
    data object Viewers : StorySheet
    data object Report : StorySheet
    data object Delete : StorySheet
    data object AddToHighlight : StorySheet
    data object AddStories : StorySheet
    data class Answers(val sticker: StickerDto) : StorySheet
    data class Ask(val sticker: StickerDto) : StorySheet
}

/** Full-screen story player. Used for current stories and the archive; highlights can pass their own [StoryGroup]s. */
@Composable
fun StoryViewer(viewModel: StoryViewerViewModel, env: FeedEnv, onClose: () -> Unit, showArchiveLink: Boolean = true) {
    HoldInAppBanners()
    val vm = viewModel
    LaunchedEffect(vm.finished) { if (vm.finished) onClose() }
    LightStatusBarIcons()
    Box(Modifier.fillMaxSize().background(StoryBackdrop)) {
        val story = vm.story
        when (val state = vm.state) {
            is UiState.Error -> StoryError(state.error.feedMessage(LocalContext.current), vm::retry, onClose)
            is UiState.Content -> if (story != null) StoryPage(story, vm, env, onClose, showArchiveLink)
            else -> Box(Modifier.fillMaxSize().statusBarsPadding()) {
                ZolieLoadingIndicator(Modifier.align(Alignment.Center).size(56.dp), color = Color.White)
                CloseButton(onClose, Modifier.align(Alignment.TopEnd))
            }
        }
        val next = vm.nextStory?.media
        if (next != null && next.kind != "video") {
            // Loaded invisibly at full size so the next photo appears at once.
            AsyncImage(
                model = next.url,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = 0f }
            )
        }
    }
}

/** The player is always black, so the status bar needs light icons while it is open. */
@Composable
private fun LightStatusBarIcons() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = generateSequence(view.context) { (it as? ContextWrapper)?.baseContext }
            .filterIsInstance<Activity>().firstOrNull()?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val before = controller?.isAppearanceLightStatusBars
        controller?.isAppearanceLightStatusBars = false
        onDispose { if (before != null) controller.isAppearanceLightStatusBars = before }
    }
}

@Composable
private fun StoryError(message: String, onRetry: () -> Unit, onClose: () -> Unit) {
    Box(Modifier.fillMaxSize().statusBarsPadding()) {
        Column(
            Modifier.align(Alignment.Center).padding(ZolieSpacing.xxl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(ZolieSpacing.lg)
        ) {
            Text(message, style = MaterialTheme.typography.bodyLarge, color = Color.White, textAlign = TextAlign.Center)
            ZolieButton(stringResource(R.string.action_retry), onRetry)
        }
        CloseButton(onClose, Modifier.align(Alignment.TopEnd))
    }
}

@Composable
private fun CloseButton(onClose: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick = onClose, modifier = modifier) {
        Icon(ZolieIcons.Close, stringResource(R.string.action_close), tint = Color.White)
    }
}

@Composable
private fun StoryPage(story: StoryDto, vm: StoryViewerViewModel, env: FeedEnv, onClose: () -> Unit, showArchiveLink: Boolean) {
    var sheet by remember { mutableStateOf<StorySheet?>(null) }
    var pressed by remember { mutableStateOf(false) }
    var held by remember { mutableStateOf(false) }
    var typing by remember { mutableStateOf(false) }
    var dragY by remember { mutableFloatStateOf(0f) }
    var progress by remember(story.id) { mutableFloatStateOf(0f) }
    var mediaReady by remember(story.id) { mutableStateOf(story.media == null || story.isVideo) }
    var mediaFailed by remember(story.id) { mutableStateOf(false) }
    val paused = pressed || typing || sheet != null || !mediaReady || vm.isReplying || env.navigator.current?.route is FeedRoute.Post
    val focus = LocalFocusManager.current

    if (!story.isVideo) {
        LaunchedEffect(story.id, paused) {
            if (paused) return@LaunchedEffect
            var last = withFrameNanos { it }
            while (progress < 1f) {
                withFrameNanos { now ->
                    progress += ((now - last) / 1_000_000f).coerceAtMost(MAX_FRAME_MS) / STORY_IMAGE_MS
                    last = now
                }
            }
            vm.next()
        }
    }

    val close by rememberUpdatedState(onClose)
    val replyFocus = remember { FocusRequester() }
    val canReply = !story.isMine
    val isTyping by rememberUpdatedState(typing)
    // The gesture layer itself stays still, otherwise the finger position would move along with the drag.
    val dragged = Modifier.graphicsLayer {
        translationY = dragY
        val shrink = 1f - (dragY / size.height).coerceIn(0f, 1f) * 0.15f
        scaleX = shrink
        scaleY = shrink
    }
    Box(Modifier.fillMaxSize()) {
        Box(dragged.fillMaxSize()) {
            key(story.id) {
                StoryMedia(
                    story = story,
                    paused = paused,
                    onReady = { mediaReady = true },
                    onFailed = { mediaFailed = true; mediaReady = true },
                    onProgress = { progress = it },
                    onFinished = vm::next
                )
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(150.dp)
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent)))
        )
        val nextLabel = stringResource(R.string.feed_story_next)
        val previousLabel = stringResource(R.string.feed_story_previous)
        val description = storyDescription(story)
        Box(
            Modifier
                .fillMaxSize()
                .semantics {
                    contentDescription = description
                    customActions = listOf(
                        CustomAccessibilityAction(nextLabel) { vm.next(); true },
                        CustomAccessibilityAction(previousLabel) { vm.previous(); true }
                    )
                }
                .pointerInput(vm) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        if (isTyping) {
                            focus.clearFocus()
                            return@awaitEachGesture
                        }
                        pressed = true
                        var position = down.position
                        var released = false
                        var time = down.uptimeMillis
                        while (true) {
                            val event = withTimeoutOrNull(HOLD_MS) { awaitPointerEvent() }
                            if (event == null) {
                                if (abs(position.y - down.position.y) < viewConfiguration.touchSlop) held = true
                                time = down.uptimeMillis + HOLD_MS
                                continue
                            }
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            position = change.position
                            time = maxOf(time, change.uptimeMillis)
                            dragY = (position.y - down.position.y).coerceAtLeast(0f)
                                .takeIf { it > abs(position.x - down.position.x) && it > viewConfiguration.touchSlop } ?: 0f
                            if (!change.pressed) {
                                released = true
                                break
                            }
                        }
                        val dx = position.x - down.position.x
                        val dy = position.y - down.position.y
                        val wasHeld = held
                        pressed = false
                        held = false
                        dragY = 0f
                        if (!released) return@awaitEachGesture
                        when {
                            dy > 120.dp.toPx() && dy > abs(dx) -> close()
                            canReply && dy < -80.dp.toPx() && abs(dy) > abs(dx) -> runCatching { replyFocus.requestFocus() }
                            abs(dx) > size.width * 0.2f && abs(dx) > abs(dy) -> if (dx < 0) vm.nextGroup() else vm.previousGroup()
                            !wasHeld && time - down.uptimeMillis <= HOLD_MS * 2 && abs(dx) < viewConfiguration.touchSlop * 2 ->
                                if (down.position.x < size.width / 3f) vm.previous() else vm.next()
                        }
                    }
                }
        )

        Box(dragged.fillMaxSize()) {
            StoryStickers(story, vm, env, onAsk = { sheet = StorySheet.Ask(it) }, onAnswers = { sheet = StorySheet.Answers(it) }, onOpenPost = { env.open(FeedRoute.Post(it.id)) })
        }

        if (mediaFailed) {
            Text(
                text = stringResource(R.string.feed_story_media_failed),
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White,
                modifier = Modifier.align(Alignment.Center)
            )
        } else if (!mediaReady) {
            ZolieLoadingIndicator(Modifier.align(Alignment.Center).size(56.dp), color = Color.White)
        }

        AnimatedVisibility(visible = !held, modifier = dragged, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
                StoryHeader(story, vm, progress = { progress }, env = env, onMenu = { sheet = StorySheet.Menu }, onClose = onClose)
                if (story.isMine) {
                    ViewersButton(story, Modifier.align(Alignment.BottomStart)) { sheet = StorySheet.Viewers }
                } else {
                    ReplyBar(vm, story, onTyping = { typing = it }, focusRequester = replyFocus, modifier = Modifier.align(Alignment.BottomCenter))
                }
            }
        }
    }
    StorySheets(sheet, story, vm, env, showArchiveLink) { sheet = it }
}

@Composable
private fun storyDescription(story: StoryDto): String {
    val content = story.media?.altText?.takeIf { it.isNotBlank() } ?: story.text.orEmpty()
    return stringResource(R.string.feed_a11y_story, story.author.displayName, content)
}

@Composable
private fun StoryMedia(
    story: StoryDto,
    paused: Boolean,
    onReady: () -> Unit,
    onFailed: () -> Unit,
    onProgress: (Float) -> Unit,
    onFinished: () -> Unit
) {
    val media = story.media
    when {
        media != null && story.isVideo -> {
            val player = rememberSimplePlayer(media.url.orEmpty())
            LaunchedEffect(player, paused) { if (paused) player.pause() else player.play() }
            LaunchedEffect(player.progress) { onProgress(player.progress) }
            LaunchedEffect(player.completions) { if (player.completions > 0) onFinished() }
            LaunchedEffect(player.hasFailed) { if (player.hasFailed) onFailed() }
            PlayerSurface(player, fit = true)
            if (!player.hasFrame) {
                media.previewUrl?.let { poster ->
                    AsyncImage(model = poster, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                }
            }
            if (rememberStalled(!paused && !player.hasFailed && (!player.isReady || player.isBuffering))) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { ZolieLoadingIndicator(Modifier.size(56.dp), color = Color.White) }
            }
        }
        media != null -> AsyncImage(
            model = media.url,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            onSuccess = { onReady() },
            onError = { onFailed() },
            modifier = Modifier.fillMaxSize()
        )
        else -> Box(
            Modifier.fillMaxSize().background(FeedBackgrounds.brush(story.textBackground)).padding(ZolieSpacing.xxxl),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = story.text.orEmpty(),
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun StoryStickers(
    story: StoryDto,
    vm: StoryViewerViewModel,
    env: FeedEnv,
    onAsk: (StickerDto) -> Unit,
    onAnswers: (StickerDto) -> Unit,
    onOpenPost: (PostDto) -> Unit
) {
    Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(top = 72.dp, bottom = 116.dp, start = 16.dp, end = 16.dp)) {
        val shared = story.sharedPost
        val reel = story.sharedReel
        if (shared != null) {
            SharedCard(shared.author, shared.caption, shared.media.firstOrNull { it.kind != "video" }?.url, Modifier.align(Alignment.Center)) { onOpenPost(shared) }
        } else if (reel != null) {
            SharedCard(reel.author, reel.caption, null, Modifier.align(Alignment.Center), onClick = null)
        }
        story.stickers.forEach { sticker ->
            Box(Modifier.stickerPosition(sticker.x, sticker.y)) {
                Box(
                    Modifier.graphicsLayer {
                        val scale = sticker.scale.coerceIn(0.5f, 2f)
                        scaleX = scale
                        scaleY = scale
                        rotationZ = sticker.rotation
                    }
                ) {
                    val hasAnswers = sticker.type != StickerTypeValues.LINK && sticker.type != StickerTypeValues.MENTION && sticker.type != StickerTypeValues.COUNTDOWN
                    StickerCard(
                        sticker = sticker,
                        interactive = !story.isMine,
                        callbacks = StickerCallbacks(
                            onVote = { vm.vote(sticker, it) },
                            onSlide = { vm.answer(sticker, value = it) },
                            onAsk = { onAsk(sticker) },
                            onReminder = { vm.toggleReminder(sticker) },
                            onMention = sticker.mentionedUser?.let(env::profileClick),
                            onSeeAnswers = if (story.isMine && hasAnswers) ({ onAnswers(sticker) }) else null
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun SharedCard(author: UserSummaryDto, caption: String?, imageUrl: String?, modifier: Modifier, onClick: (() -> Unit)?) {
    Column(
        modifier
            .width(260.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White)
            .then(onClick?.let { Modifier.clickable(role = Role.Button, onClick = it) } ?: Modifier)
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            UserAvatarCircle(avatarUrl = author.avatarUrl, displayName = author.displayName, size = 28.dp)
            Spacer(Modifier.width(ZolieSpacing.sm))
            Text(author.displayName, style = MaterialTheme.typography.titleSmall, color = Color(0xFF1C1430), maxLines = 1)
        }
        if (imageUrl != null) {
            AsyncImage(imageUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().height(240.dp))
        }
        if (!caption.isNullOrBlank()) {
            Text(
                caption,
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFF1C1430),
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(12.dp)
            )
        }
    }
}

@Composable
private fun StoryHeader(
    story: StoryDto,
    vm: StoryViewerViewModel,
    progress: () -> Float,
    env: FeedEnv,
    onMenu: () -> Unit,
    onClose: () -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = ZolieSpacing.sm, vertical = ZolieSpacing.sm)) {
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            repeat(vm.stories.size) { index ->
                Box(
                    Modifier.weight(1f).height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.35f))
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .fillMaxHeight()
                            .graphicsLayer {
                                val value = if (index < vm.storyIndex) 1f else if (index == vm.storyIndex) progress().coerceIn(0f, 1f) else 0f
                                scaleX = value
                                transformOrigin = TransformOrigin(0f, 0.5f)
                            }
                            .background(Brush.horizontalGradient(listOf(Color.White, StoryProgressTint)))
                    )
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier
                    .weight(1f)
                    .then(env.profileClick(story.author)?.let { Modifier.clickable(onClick = it) } ?: Modifier)
                    .padding(ZolieSpacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                UserAvatarCircle(avatarUrl = story.author.avatarUrl, displayName = story.author.displayName, size = 34.dp)
                Spacer(Modifier.width(ZolieSpacing.sm))
                Column {
                    Text(
                        story.author.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val time = RelativeTimeFormatter.format(LocalContext.current, story.createdAt)
                    val audience = if (story.audience == StoryAudienceValues.CLOSE_FRIENDS) stringResource(R.string.feed_visibility_close_friends) else null
                    Text(
                        listOfNotNull(time, audience).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
            }
            IconButton(onClick = onMenu) { Icon(ZolieIcons.MoreHoriz, stringResource(R.string.feed_a11y_more), tint = Color.White) }
            CloseButton(onClose)
        }
    }
}

@Composable
private fun ViewersButton(story: StoryDto, modifier: Modifier, onClick: () -> Unit) {
    val count = story.viewCount ?: 0
    Row(
        modifier = modifier
            .padding(ZolieSpacing.lg)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.5f))
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = ZolieSpacing.lg),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Outlined.Visibility, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(ZolieSpacing.sm))
        Text(pluralStringResource(R.plurals.feed_story_views, count, count), style = MaterialTheme.typography.labelLarge, color = Color.White)
    }
}

@Composable
private fun ReplyBar(vm: StoryViewerViewModel, story: StoryDto, onTyping: (Boolean) -> Unit, focusRequester: FocusRequester, modifier: Modifier) {
    val focus = LocalFocusManager.current
    val hint = stringResource(R.string.story_reply_placeholder)
    fun send() = vm.sendReply { focus.clearFocus() }
    Column(modifier.fillMaxWidth().padding(horizontal = ZolieSpacing.md, vertical = ZolieSpacing.sm)) {
        Row(Modifier.fillMaxWidth()) {
            ZOLIE_REACTIONS.forEach { emoji ->
                val mine = story.myReaction == emoji
                Box(
                    Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(CircleShape)
                        .background(if (mine) Color.White.copy(alpha = 0.3f) else Color.Transparent)
                        .clickable(role = Role.Button) { vm.react(emoji) },
                    contentAlignment = Alignment.Center
                ) { Text(emoji, fontSize = if (mine) 28.sp else 24.sp) }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(
                value = vm.replyDraft,
                onValueChange = { vm.replyDraft = it.take(1000) },
                enabled = !vm.isReplying,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = Color.White),
                cursorBrush = SolidColor(Color.White),
                maxLines = 3,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { send() }),
                modifier = Modifier.weight(1f).focusRequester(focusRequester).onFocusChanged { onTyping(it.isFocused) }.semantics { contentDescription = hint },
                decorationBox = { field ->
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color.Black.copy(alpha = 0.35f))
                            .border(1.dp, Color.White.copy(alpha = 0.6f), RoundedCornerShape(24.dp))
                            .heightIn(min = 48.dp)
                            .padding(horizontal = ZolieSpacing.lg, vertical = 12.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (vm.replyDraft.isEmpty()) Text(hint, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f))
                        field()
                    }
                }
            )
            if (vm.replyDraft.isNotBlank()) {
                IconButton(onClick = ::send, enabled = !vm.isReplying) {
                    if (vm.isReplying) CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                    else Icon(Icons.AutoMirrored.Rounded.Send, stringResource(R.string.comments_send), tint = Color.White)
                }
            }
        }
    }
}

@Composable
private fun StorySheets(
    sheet: StorySheet?,
    story: StoryDto,
    vm: StoryViewerViewModel,
    env: FeedEnv,
    showArchiveLink: Boolean,
    show: (StorySheet?) -> Unit
) {
    val dismiss = { show(null) }
    when (sheet) {
        null -> Unit
        StorySheet.Menu -> FeedSheet(env.snackbar, dismiss) {
            if (story.isMine && vm.group?.highlightId != null) {
                MenuRow(Icons.Outlined.AddPhotoAlternate, stringResource(R.string.highlight_add_stories)) { show(StorySheet.AddStories) }
                MenuRow(ZolieIcons.Image, stringResource(R.string.highlight_make_cover)) {
                    dismiss()
                    vm.makeCover(story.id)
                }
                MenuRow(Icons.Outlined.RemoveCircleOutline, stringResource(R.string.highlight_remove_story), danger = true) {
                    dismiss()
                    vm.removeFromHighlight(story.id)
                }
            } else if (story.isMine) {
                MenuRow(Icons.Outlined.BookmarkAdd, stringResource(R.string.highlight_add_to)) { show(StorySheet.AddToHighlight) }
                if (showArchiveLink) {
                    MenuRow(Icons.Outlined.Archive, stringResource(R.string.feed_archive_title)) {
                        dismiss()
                        env.navigator.replace(FeedRoute.StoryArchive)
                    }
                }
                MenuRow(Icons.Outlined.DeleteOutline, stringResource(R.string.feed_story_delete), danger = true) { show(StorySheet.Delete) }
            } else {
                MenuRow(Icons.Outlined.Flag, stringResource(R.string.feed_report), danger = true) { show(StorySheet.Report) }
            }
            Spacer(Modifier.height(ZolieSpacing.md))
        }
        StorySheet.Report -> ReportSheet(env, ReportTargetTypeValues.STORY, story.id, dismiss)
        StorySheet.Delete -> ConfirmDialog(
            title = stringResource(R.string.feed_story_delete),
            body = stringResource(R.string.feed_story_delete_body),
            confirmLabel = stringResource(R.string.feed_delete),
            onConfirm = { vm.delete(story.id) },
            onDismiss = dismiss
        )
        StorySheet.Viewers -> ViewersSheet(story.id, env, dismiss)
        StorySheet.AddToHighlight -> env.me?.let { me ->
            AddToHighlightSheet(
                repository = env.stories,
                myId = me.id,
                busy = vm.highlightBusy,
                onPick = { id -> vm.addToHighlight(id, story.id, dismiss) },
                onCreate = { title -> vm.createHighlightWith(title, story.id, dismiss) },
                onDismiss = dismiss
            )
        }
        StorySheet.AddStories -> {
            val scope = rememberCoroutineScope()
            val archive = remember { CursorPager<StoryDto, String>(scope, { it.id }) { env.stories.archive(it) }.also { it.refresh() } }
            StoryPickerSheet(
                title = stringResource(R.string.highlight_add_stories),
                confirmLabel = stringResource(R.string.highlight_add_confirm),
                pager = archive,
                single = false,
                busy = vm.highlightBusy,
                onConfirm = { ids ->
                    vm.addStoriesToCurrent(ids)
                    dismiss()
                },
                onDismiss = dismiss
            )
        }
        is StorySheet.Answers -> AnswersSheet(story.id, sheet.sticker, env, dismiss)
        is StorySheet.Ask -> AskSheet(sheet.sticker, env, dismiss) { text ->
            vm.answer(sheet.sticker, text = text)
            dismiss()
        }
    }
}

@Composable
private fun ViewersSheet(storyId: String, env: FeedEnv, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val pager = remember(storyId) {
        CursorPager<UserSummaryDto, String>(scope, key = { it.id }) { env.stories.viewers(storyId, it) }.also { it.refresh() }
    }
    PagedSheet(
        title = stringResource(R.string.feed_story_viewers),
        emptyText = stringResource(R.string.feed_story_no_viewers),
        pager = pager,
        key = { it.id },
        snackbar = env.snackbar,
        onDismiss = onDismiss
    ) { PersonRow(it) }
}

@Composable
private fun AnswersSheet(storyId: String, sticker: StickerDto, env: FeedEnv, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var average by remember { mutableStateOf<Double?>(null) }
    val pager = remember(sticker.id) {
        CursorPager<StickerAnswerDto, String>(scope, key = { it.user.id + it.createdAt }) { cursor ->
            when (val result = env.stories.stickerAnswers(storyId, sticker.id, cursor)) {
                is ApiResult.Success -> {
                    average = result.data.sliderAverage
                    ApiResult.Success(CursorPageDto(result.data.items, result.data.nextCursor))
                }
                is ApiResult.Failure -> result
            }
        }.also { it.refresh() }
    }
    PagedSheet(
        title = stringResource(R.string.feed_story_answers),
        emptyText = stringResource(R.string.feed_story_no_answers),
        pager = pager,
        key = { it.user.id + it.createdAt },
        snackbar = env.snackbar,
        onDismiss = onDismiss,
        header = {
            average?.let {
                Text(
                    stringResource(R.string.feed_story_slider_average, it.roundToInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = ZolieSpacing.lg)
                )
            }
        }
    ) { answer ->
        val option = answer.option?.let { index -> sticker.options.firstOrNull { it.index == index }?.text }
        PersonRow(answer.user, subtitle = answer.text ?: option ?: answer.value?.let { "${sticker.emoji.orEmpty()} $it%" }.orEmpty())
    }
}

@Composable
private fun AskSheet(sticker: StickerDto, env: FeedEnv, onDismiss: () -> Unit, onSend: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    FeedSheet(env.snackbar, onDismiss) {
        SheetTitle(sticker.prompt ?: stringResource(R.string.feed_sticker_answer))
        ZolieTextField(
            value = text,
            onValueChange = { text = it.take(STORY_TEXT_MAX) },
            placeholder = stringResource(R.string.feed_sticker_answer_hint),
            singleLine = false,
            modifier = Modifier.padding(horizontal = ZolieSpacing.lg)
        )
        ZolieButton(
            text = stringResource(R.string.comments_send),
            onClick = { onSend(text) },
            enabled = text.isNotBlank(),
            modifier = Modifier.fillMaxWidth().padding(ZolieSpacing.lg)
        )
    }
}

private val StoryBackdrop = Color(0xFF0E0A1A)
private val StoryProgressTint = Color(0xFFE9D8FF)
