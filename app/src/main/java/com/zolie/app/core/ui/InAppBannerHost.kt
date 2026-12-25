package com.zolie.app.core.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.UserAvatarCircle
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import kotlinx.coroutines.delay

private const val SHOW_MS = 4_000L
/** A short breath before each banner: the last one leaves, and things that arrive together meet. */
private const val GAP_MS = 350L

/** Screens that must not be covered (camera, stories, full-screen Clips, greeting) hold banners back while shown. */
object InAppBannerHolds {
    private var holders by mutableIntStateOf(0)
    val held: Boolean get() = holders > 0

    internal fun acquire() {
        holders++
    }

    internal fun release() {
        holders--
    }
}

/** Holds in-app banners back while this is on screen and [active]. They show afterwards if they are still fresh. */
@Composable
fun HoldInAppBanners(active: Boolean = true) {
    DisposableEffect(active) {
        if (active) InAppBannerHolds.acquire()
        onDispose { if (active) InAppBannerHolds.release() }
    }
}

/** [InAppBannerQueue] as Compose state. Use it from the main thread. */
@Stable
class InAppBannerState<T>(private val clock: () -> Long = android.os.SystemClock::elapsedRealtime) {
    private val queue = InAppBannerQueue<T>()
    var current by mutableStateOf<BannerGroup<T>?>(null)
        private set
    internal var version by mutableIntStateOf(0)
        private set

    fun add(banner: InAppBanner<T>, at: Long = clock()) = change { queue.add(banner, at) }
    fun dismiss() = change { queue.dismiss() }
    fun remove(matches: (InAppBanner<T>) -> Boolean) = change { queue.remove(matches) }
    internal fun showNext(blocked: Boolean) = change { queue.showNext(clock(), blocked) }
    internal val hasWaiting: Boolean get() = queue.hasWaiting

    private inline fun change(block: () -> Unit) {
        block()
        current = queue.current
        version++
    }
}

/** Slides one banner at a time down under the status bar. Tap to open, swipe up to dismiss, hold to keep it. */
@Composable
fun <T> InAppBannerHost(
    state: InAppBannerState<T>,
    blocked: Boolean,
    onOpen: (BannerGroup<T>) -> Unit,
    modifier: Modifier = Modifier
) {
    val held = blocked || InAppBannerHolds.held
    val animationsOff = rememberAnimationsOff()
    val view = LocalView.current
    val accessibility = LocalAccessibilityManager.current
    val current = state.current
    var touched by remember { mutableStateOf(false) }
    var lastShown by remember { mutableStateOf(current) }
    if (current != null) lastShown = current

    LaunchedEffect(state.version, held) {
        when {
            held && current != null -> state.dismiss()
            !held && current == null && state.hasWaiting -> {
                delay(GAP_MS)
                state.showNext(blocked = false)
            }
        }
    }
    LaunchedEffect(current, touched) {
        if (current == null || touched) return@LaunchedEffect
        delay(accessibility?.calculateRecommendedTimeoutMillis(SHOW_MS, containsIcons = true, containsText = true, containsControls = true) ?: SHOW_MS)
        state.dismiss()
    }
    LaunchedEffect(current) {
        if (current == null) touched = false
        if (current?.banners?.lastOrNull()?.isMessage == true) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    val slide = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow, visibilityThreshold = IntOffset.VisibilityThreshold)
    AnimatedVisibility(
        visible = current != null,
        enter = if (animationsOff) fadeIn() else slideInVertically(slide) { -it } + fadeIn(),
        exit = if (animationsOff) fadeOut() else slideOutVertically { -it } + fadeOut(),
        modifier = modifier
    ) {
        val shown = lastShown ?: return@AnimatedVisibility
        BannerCard(
            group = shown,
            onTouched = { touched = it },
            onOpen = {
                if (state.current != null) {
                    state.dismiss()
                    onOpen(shown)
                }
            },
            onDismiss = state::dismiss
        )
    }
}

@Composable
private fun <T> BannerCard(group: BannerGroup<T>, onTouched: (Boolean) -> Unit, onOpen: () -> Unit, onDismiss: () -> Unit) {
    val colors = ZolieTheme.colors
    val shape = RoundedCornerShape(ZolieRadius.xl)
    var dragged by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    val settled by animateFloatAsState(if (dragging) dragged else 0f, spring(stiffness = Spring.StiffnessMedium), label = "bannerDrag")
    val swipeAway = with(LocalDensity.current) { 24.dp.toPx() }
    // The card can be reused for the next banner while the swiped one is still leaving.
    LaunchedEffect(group.firstAt) {
        dragging = false
        dragged = 0f
    }
    val single = group.single
    Row(
        modifier = Modifier
            .statusBarsPadding()
            .padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.sm)
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .graphicsLayer { translationY = (if (dragging) dragged else settled).coerceAtMost(0f) }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    onTouched(true)
                    try {
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                        } while (event.changes.any { it.pressed })
                    } finally {
                        onTouched(false)
                    }
                }
            }
            .draggable(
                orientation = Orientation.Vertical,
                state = rememberDraggableState { delta -> dragged += delta },
                onDragStarted = {
                    dragged = 0f
                    dragging = true
                },
                onDragStopped = { velocity ->
                    if (dragged < -swipeAway || velocity < -400f) onDismiss() else dragging = false
                }
            )
            .shadow(10.dp, shape)
            .clip(shape)
            .background(colors.surfaceDefault)
            .background(Brush.horizontalGradient(listOf(colors.brandPrimaryContainer, colors.brandAccentContainer.copy(alpha = 0.6f))))
            .border(1.dp, colors.brandPrimary.copy(alpha = 0.25f), shape)
            .clickable(role = Role.Button, onClick = onOpen)
            .semantics(mergeDescendants = true) {
                liveRegion = LiveRegionMode.Polite
                dismiss { onDismiss(); true }
            }
            .padding(ZolieSpacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (single != null) {
            UserAvatarCircle(avatarUrl = single.avatarUrl, displayName = single.title, size = 40.dp)
        } else {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(colors.brandAccent, colors.brandPrimary))),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Rounded.Notifications, contentDescription = null, tint = colors.brandOnPrimary, modifier = Modifier.size(22.dp)) }
        }
        Spacer(Modifier.width(ZolieSpacing.md))
        Column(Modifier.weight(1f)) {
            Text(
                single?.title ?: pluralStringResource(
                    if (group.allMessages) R.plurals.inapp_new_messages else R.plurals.notification_summary_activity, group.count, group.count
                ),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val body = single?.body ?: group.banners.map { it.title }.distinct().asReversed().take(3).joinToString(" · ")
            if (body.isNotBlank()) {
                Text(
                    body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        single?.thumbnailUrl?.let { url ->
            Spacer(Modifier.width(ZolieSpacing.md))
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(ZolieRadius.md)).background(colors.surfaceContainer)
            )
        }
    }
}
