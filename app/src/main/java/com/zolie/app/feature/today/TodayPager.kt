package com.zolie.app.feature.today

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ZolieHeaderIconButton
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.di.AppContainer
import com.zolie.app.core.ui.rememberAnimationsOff
import com.zolie.app.feature.sneh.DeviceSnehLocationSource
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

private val EDGE = 24.dp
private val PANEL_CORNER = 28.dp
private val BULGE = 34.dp
private val BULGE_HALF = 96.dp
private val HINT_MARGIN = 12.dp
private val HINT_GAP = 40.dp
private val DOCK_SPACE = 96.dp

/** Opens the panel; null when it is turned off or there is no panel around. */
val LocalOpenToday = staticCompositionLocalOf<(() -> Unit)?> { null }

/** Asks Home to open the panel the next time it shows (from Settings, for people who can't use the swipe). */
object TodayOpenRequests {
    val pending = kotlinx.coroutines.flow.MutableStateFlow(false)
    fun request() {
        pending.value = true
    }
}

@Stable
class TodayPanelState(startOpen: Boolean, private val scope: CoroutineScope) {
    var progress by mutableFloatStateOf(if (startOpen) 1f else 0f)
        private set
    var isOpen by mutableStateOf(startOpen)
        private set
    var isPulling by mutableStateOf(false)
        private set
    var isArmed by mutableStateOf(false)
        private set

    /** Where the finger is, for what follows it. It keeps its last place while the panel settles. */
    var finger by mutableStateOf(Offset.Zero)
        private set

    /** Counts the drags, so each one starts at the finger instead of sliding there from the last one. */
    var drags by mutableIntStateOf(0)
        private set

    private var settling: Job? = null

    fun open(velocity: Float = 0f) = settle(open = true, velocity = velocity)

    fun close(velocity: Float = 0f) = settle(open = false, velocity = velocity)

    fun startDrag(opening: Boolean, at: Offset) {
        finger = at
        drags++
        settling?.cancel()
        isPulling = opening
        isArmed = false
    }

    /** Returns true at the moment the pull passes the point where letting go opens the panel. */
    fun dragTo(value: Float, at: Offset): Boolean {
        finger = at
        progress = value
        val armed = isPulling && TodayGesture.isArmed(value)
        val crossed = armed && !isArmed
        isArmed = armed
        return crossed
    }

    private fun settle(open: Boolean, velocity: Float) {
        isOpen = open
        isPulling = false
        isArmed = false
        settling?.cancel()
        settling = scope.launch {
            animate(
                initialValue = progress,
                targetValue = if (open) 1f else 0f,
                initialVelocity = velocity,
                animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow, visibilityThreshold = 0.001f)
            ) { value, _ -> progress = value.coerceIn(0f, 1f) }
        }
    }
}

@Composable
internal fun rememberTodayViewModel(container: AppContainer): TodayViewModel {
    val context = LocalContext.current.applicationContext
    return viewModel(key = "cambodia_today") {
        TodayViewModel(
            repository = container.todayRepository(),
            preferences = TodaySettingsStore(context),
            cache = TodayCacheStore(context, container.json),
            location = DeviceSnehLocationSource(context),
            canLocate = { context.hasCoarseLocation() }
        )
    }
}

internal fun Context.hasCoarseLocation(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

/**
 * Home with the Cambodia Today page one swipe to its right.
 *
 * [homeTaps] counts taps on Home in the dock; [content] gets the count without the taps that only closed the panel.
 * [covered] is true while another screen lies on top, so Back and the intro stay out of its way.
 */
@Composable
fun TodayPager(
    container: AppContainer,
    signedIn: Boolean,
    homeTaps: Int,
    covered: Boolean,
    onOpened: () -> Unit,
    onShowMessage: (String) -> Unit,
    onPanelShownChange: (Boolean) -> Unit = {},
    content: @Composable (homeTaps: Int) -> Unit
) {
    val vm = rememberTodayViewModel(container)
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val reduced = rememberAnimationsOff()
    val activity = LocalContext.current.findActivity()
    val state = remember { TodayPanelState(vm.panelOpen, scope) }
    val taps = remember { HomeTapFilter(homeTaps) }
    val enabled = vm.settings?.enabled == true
    val currentOnOpened by rememberUpdatedState(onOpened)

    fun opened() {
        vm.onOpen()
        currentOnOpened()
    }

    fun close(velocity: Float = 0f) {
        vm.panelOpen = false
        state.close(velocity)
    }

    val homeKey = taps.keyFor(homeTaps, state.isOpen)
    LaunchedEffect(homeTaps) { if (homeTaps > 0 && state.isOpen) close() }
    LaunchedEffect(enabled) { if (!enabled && vm.settings != null && state.isOpen) close() }
    BackHandler(enabled = state.isOpen && !covered) { close() }
    DisposableEffect(vm) {
        onDispose { if (activity?.isChangingConfigurations != true) vm.panelOpen = false }
    }

    val gesture = if (!enabled) Modifier else Modifier.pointerInput(state, reduced) {
        val edge = EDGE.toPx()
        val velocityScale = 1f / density
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val width = size.width.toFloat()
            val opening = !state.isOpen
            val start = awaitClaim(down, opening) ?: return@awaitEachGesture
            if (!TodayGesture.canStart(down.position.x, width, edge)) return@awaitEachGesture
            val from = if (opening) state.progress else 1f
            state.startDrag(opening, start)
            if (opening) vm.loadProvinces()
            val tracker = VelocityTracker()
            var released = false
            while (true) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                tracker.addPointerInputChange(change)
                if (!change.pressed) {
                    released = true
                    break
                }
                val drag = change.position.x - start.x
                change.consume()
                val progress = if (opening) TodayGesture.openProgress(drag, width, from, reduced) else TodayGesture.closeProgress(drag, width)
                if (state.dragTo(progress, change.position)) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
            }
            val velocity = if (released) tracker.calculateVelocity().x else 0f
            val speed = velocity * velocityScale
            val open = if (opening) {
                released && TodayGesture.opensOnRelease(state.progress, speed)
            } else {
                !released || !TodayGesture.closesOnRelease(state.progress, speed)
            }
            if (open) {
                state.open(velocity / width)
                if (opening) opened()
            } else {
                close(velocity / width)
            }
        }
    }

    val openToday = remember(enabled, state) {
        if (!enabled) null else ({ state.open(); opened() })
    }
    val openRequested by TodayOpenRequests.pending.collectAsState()
    LaunchedEffect(openRequested, enabled) {
        if (openRequested && enabled) {
            TodayOpenRequests.pending.value = false
            state.open()
            opened()
        }
    }
    val panelVisible by remember(state) { derivedStateOf { state.isOpen || state.isPulling || state.progress > 0f } }
    val currentOnPanelShown by rememberUpdatedState(onPanelShownChange)
    LaunchedEffect(enabled, panelVisible) { currentOnPanelShown(enabled && panelVisible) }
    DisposableEffect(Unit) { onDispose { currentOnPanelShown(false) } }

    Box(Modifier.fillMaxSize().background(ZolieTheme.colors.surfaceContainer).then(gesture)) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val progress = state.progress
                    translationX = TodayGesture.homeShift(progress, size.width, reduced)
                    val scale = TodayGesture.homeScale(progress, reduced)
                    scaleX = scale
                    scaleY = scale
                    // Fully covered by the panel: nothing to draw.
                    alpha = if (progress >= 1f) 0f else 1f
                }
                .then(if (state.isOpen) Modifier.clearAndSetSemantics {} else Modifier)
        ) {
            CompositionLocalProvider(LocalOpenToday provides openToday) { content(homeKey) }
        }

        if (enabled && panelVisible && !state.isOpen) {
            val y = rememberFollowedY(state, reduced)
            if (!reduced) PullBulge(state, y)
        }

        if (enabled && panelVisible) {
            val title = stringResource(R.string.today_title)
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationX = TodayGesture.panelShift(state.progress, size.width)
                        val corner = PANEL_CORNER * (1f - state.progress)
                        shape = RoundedCornerShape(topEnd = corner, bottomEnd = corner)
                        clip = true
                    }
                    .then(if (state.isOpen) Modifier.semantics { paneTitle = title } else Modifier.clearAndSetSemantics {})
            ) {
                TodayPanel(
                    vm = vm,
                    onClose = { close() },
                    onShowMessage = onShowMessage,
                    contentModifier = Modifier.graphicsLayer {
                        translationX = TodayGesture.panelParallax(state.progress, size.width, reduced)
                    }
                )
            }
        }

        if (state.isPulling) {
            PullHint(state, rememberFollowedY(state, reduced))
        }
    }

    // The gate is set before any effect elsewhere can look at it.
    val showIntro = TodayIntroRules.shouldShow(signedIn, vm.settings)
    var introRunning by rememberSaveable { mutableStateOf(false) }
    SideEffect { TodayIntroGate.update(signedIn && (vm.settings == null || showIntro || introRunning)) }
    if ((showIntro && !covered) || introRunning) {
        TodayIntroSheet(
            vm = vm,
            preferences = container.preferences,
            onRunning = { introRunning = it },
            onShowMessage = onShowMessage
        )
    }
}

/** Waits until the finger clearly moves sideways. Null when a row, the feed or a second finger took over. */
private suspend fun AwaitPointerEventScope.awaitClaim(down: PointerInputChange, opening: Boolean): Offset? {
    while (true) {
        val event = awaitPointerEvent()
        if (event.changes.size > 1) return null
        val change = event.changes.firstOrNull { it.id == down.id } ?: return null
        if (!change.pressed || change.isConsumed) return null
        val moved = change.position - down.position
        when (TodayGesture.claim(moved.x, moved.y, viewConfiguration.touchSlop, opening)) {
            DragClaim.CLAIM -> {
                change.consume()
                return change.position
            }
            DragClaim.REJECT -> {
                // Nobody uses a sideways drag the wrong way, but it must not end as a tap on what lies under it.
                if (abs(moved.x) > abs(moved.y) && !(opening && moved.x < 0f)) change.consume()
                return null
            }
            DragClaim.WAIT -> Unit
        }
    }
}

/** The finger's height, followed softly. With animations off it is exact. */
@Composable
private fun rememberFollowedY(state: TodayPanelState, reduced: Boolean): State<Float> {
    val follow = remember(state.drags) { Animatable(state.finger.y) }
    LaunchedEffect(follow, reduced) {
        snapshotFlow { state.finger.y }.collectLatest { y ->
            if (reduced) follow.snapTo(y) else follow.animateTo(y, spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium))
        }
    }
    return follow.asState()
}

/** The panel's edge, pulled out like a sheet where the finger holds it. It is drawn behind the panel. */
@Composable
private fun PullBulge(state: TodayPanelState, fingerY: State<Float>) {
    val colors = ZolieTheme.colors
    val pulled = animateFloatAsState(if (state.isPulling) 1f else 0f, label = "todayBulge")
    val path = remember { Path() }
    Canvas(Modifier.fillMaxSize()) {
        val out = TodayGesture.bulge(state.progress) * pulled.value * BULGE.toPx()
        if (out < 0.5f) return@Canvas
        val edge = state.progress * size.width
        val half = BULGE_HALF.toPx()
        val y = TodayGesture.bulgeY(fingerY.value, half, size.height, PANEL_CORNER.toPx())
        path.rewind()
        path.moveTo(edge - 1f, y - half)
        path.cubicTo(edge, y - half * 0.5f, edge + out, y - half * 0.45f, edge + out, y)
        path.cubicTo(edge + out, y + half * 0.45f, edge, y + half * 0.5f, edge - 1f, y + half)
        path.close()
        drawPath(path, colors.brandPrimaryContainer)
        val grip = Size(3.dp.toPx(), 28.dp.toPx())
        drawRoundRect(
            color = colors.brandPrimary,
            topLeft = Offset(edge + out * 0.6f, y - grip.height / 2),
            size = grip,
            cornerRadius = CornerRadius(grip.width / 2),
            alpha = pulled.value
        )
    }
}

@Composable
private fun PullHint(state: TodayPanelState, fingerY: State<Float>) {
    val colors = ZolieTheme.colors
    val armed = state.isArmed
    val insets = WindowInsets.safeDrawing
    Text(
        text = stringResource(if (armed) R.string.today_release else R.string.today_pull),
        style = MaterialTheme.typography.labelMedium,
        color = if (armed) colors.brandOnPrimary else colors.brandOnPrimaryContainer,
        modifier = Modifier
            .layout { measurable, constraints ->
                val hint = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                val width = constraints.maxWidth
                val height = constraints.maxHeight
                val top = insets.getTop(this) + HINT_MARGIN.toPx()
                val bottom = insets.getBottom(this) + DOCK_SPACE.toPx()
                layout(width, height) {
                    // Read inside the layer, so following the finger only moves it and never lays it out again.
                    hint.placeWithLayer(0, 0) {
                        translationX = TodayGesture.hintX(state.finger.x, hint.width.toFloat(), width.toFloat(), HINT_MARGIN.toPx())
                        translationY = TodayGesture.hintY(fingerY.value, hint.height.toFloat(), height.toFloat(), top, bottom, HINT_GAP.toPx())
                    }
                }
            }
            .clip(CircleShape)
            .background(if (armed) colors.brandPrimary else colors.brandPrimaryContainer)
            .padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.sm)
            .clearAndSetSemantics {}
    )
}

/** The way in for people who don't swipe. Draws nothing while the panel is turned off. */
private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
