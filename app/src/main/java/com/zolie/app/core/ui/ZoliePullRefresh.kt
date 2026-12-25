package com.zolie.app.core.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.derivedStateOf
import kotlin.math.roundToInt
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.zolie.app.R
import com.zolie.app.core.designsystem.theme.ZolieTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val TRIGGER = 72.dp
private val REST = 64.dp
private val MAX = 200.dp
private const val WATCHDOG_MS = 450L

@Composable
fun ZoliePullRefresh(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    failed: Boolean = false,
    triggerKey: Int = 0,
    /** When set, the content stays put and gets the pull distance instead (a profile cover stretches with it). */
    onPullOffset: ((Float) -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val density = LocalDensity.current
    val math = remember(density) {
        with(density) { PullRefreshMath(TRIGGER.toPx(), REST.toPx(), MAX.toPx()) }
    }
    val reduced = rememberAnimationsOff()
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    var drag by remember { mutableStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    var phase by remember { mutableStateOf(PullPhase.IDLE) }
    var startedAt by remember { mutableLongStateOf(0L) }
    val pop = remember { Animatable(1f) }
    val shake = remember { Animatable(0f) }
    val currentOnRefresh by rememberUpdatedState(onRefresh)
    val currentFailed by rememberUpdatedState(failed)
    var requested by remember { mutableStateOf(false) }

    fun setDrag(value: Float) {
        drag = value.coerceAtLeast(0f)
        val next = if (reduced) 0f else math.offsetFor(drag)
        scope.launch { offset.snapTo(next) }
        if (phase == PullPhase.REFRESHING || phase == PullPhase.DONE || phase == PullPhase.FAILED) return
        val newPhase = math.phaseWhileDragging(if (reduced) math.offsetFor(drag) else next)
        if (newPhase == PullPhase.ARMED && phase != PullPhase.ARMED) {
            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            scope.launch {
                pop.snapTo(1f)
                pop.animateTo(1.18f, tween(90))
                pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
            }
        }
        phase = newPhase
    }

    fun release() {
        if (!dragging) return
        dragging = false
        val effective = math.offsetFor(drag)
        val refreshing = phase == PullPhase.REFRESHING
        val willRefresh = math.shouldRefreshOnRelease(effective, refreshing || isRefreshing)
        drag = 0f
        if (willRefresh) {
            phase = PullPhase.REFRESHING
            startedAt = System.currentTimeMillis()
            requested = true
            currentOnRefresh()
        } else if (!refreshing) {
            phase = PullPhase.IDLE
        }
        val target = if (reduced) 0f else math.settleTarget(phase == PullPhase.REFRESHING, willRefresh)
        scope.launch { offset.animateTo(target, spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow)) }
    }

    val currentRefreshing by rememberUpdatedState(isRefreshing)

    suspend fun finish() {
        val shown = System.currentTimeMillis() - startedAt
        if (shown < PullRefreshMath.MIN_VISIBLE_MS) delay(PullRefreshMath.MIN_VISIBLE_MS - shown)
        phase = if (currentFailed) PullPhase.FAILED else PullPhase.DONE
        if (phase == PullPhase.FAILED && !reduced) {
            scope.launch {
                shake.animateTo(0f, keyframes {
                    durationMillis = 360
                    -10f at 60
                    10f at 120
                    -7f at 180
                    7f at 240
                    -3f at 300
                })
            }
        } else if (!reduced) {
            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
        }
        delay(PullRefreshMath.RESULT_BEAT_MS)
        if (!dragging) offset.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow))
        phase = PullPhase.IDLE
        requested = false
    }

    var sawRefreshing by remember { mutableStateOf(false) }
    LaunchedEffect(isRefreshing) {
        if (isRefreshing) {
            sawRefreshing = true
            return@LaunchedEffect
        }
        if (phase == PullPhase.REFRESHING && sawRefreshing) {
            sawRefreshing = false
            finish()
        }
    }
    LaunchedEffect(requested) {
        if (!requested) return@LaunchedEffect
        delay(WATCHDOG_MS)
        if (phase == PullPhase.REFRESHING && !sawRefreshing && !currentRefreshing) finish()
    }

    LaunchedEffect(triggerKey) {
        if (triggerKey <= 0 || phase != PullPhase.IDLE || isRefreshing) return@LaunchedEffect
        phase = PullPhase.REFRESHING
        startedAt = System.currentTimeMillis()
        requested = true
        currentOnRefresh()
        if (!reduced) offset.animateTo(math.restPx, spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow))
    }

    val connection = remember(math, reduced) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || available.y >= 0f || drag <= 0f) return Offset.Zero
                val before = drag
                setDrag(drag + available.y)
                return Offset(0f, -(before - drag).coerceAtLeast(0f))
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
                if (!dragging) {
                    dragging = true
                    if (phase == PullPhase.REFRESHING) drag = math.dragFor(offset.value)
                }
                setDrag(drag + available.y * 0.9f)
                return Offset(0f, available.y)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (!dragging) return Velocity.Zero
                val pulled = drag > 0f
                release()
                return if (pulled) available else Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (dragging) release()
                return Velocity.Zero
            }
        }
    }

    val progress = if (reduced) math.progress(math.offsetFor(drag)) else math.progress(offset.value)
    val currentOnPull by rememberUpdatedState(onPullOffset)
    if (onPullOffset != null) {
        LaunchedEffect(Unit) { snapshotFlow { offset.value }.collect { currentOnPull?.invoke(it) } }
    }
    Box(modifier.nestedScroll(connection)) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { translationY = if (onPullOffset != null) 0f else offset.value }
        ) { content() }
        if (reduced) {
            if (phase == PullPhase.REFRESHING || drag > 0f) {
                CircularProgressIndicator(
                    progress = { if (phase == PullPhase.REFRESHING) 0.75f else progress },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp)
                        .size(32.dp)
                        .graphicsLayer { alpha = if (phase == PullPhase.REFRESHING) 1f else progress },
                    color = ZolieTheme.colors.brandPrimary,
                    strokeWidth = 3.dp
                )
            }
        } else {
            val shown by remember { derivedStateOf { offset.value > 0.5f } }
            PullHeader(
                phase = phase,
                shown = shown,
                progress = { math.progress(offset.value) },
                heightPx = { offset.value },
                popScale = { pop.value },
                shakePx = { shake.value },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .then(if (onPullOffset != null) Modifier.statusBarsPadding().padding(top = 48.dp) else Modifier)
            )
        }
    }
}

@Composable
private fun PullHeader(
    phase: PullPhase,
    shown: Boolean,
    progress: () -> Float,
    heightPx: () -> Float,
    popScale: () -> Float,
    shakePx: () -> Float,
    modifier: Modifier = Modifier
) {
    if (!shown && phase == PullPhase.IDLE) return
    val colors = ZolieTheme.colors
    val label = when (phase) {
        PullPhase.ARMED -> stringResource(R.string.refresh_release)
        PullPhase.REFRESHING -> stringResource(R.string.refresh_refreshing)
        PullPhase.DONE -> stringResource(R.string.refresh_done)
        PullPhase.FAILED -> stringResource(R.string.refresh_failed)
        else -> stringResource(R.string.refresh_pull)
    }
    val loop = rememberInfiniteTransition(label = "refreshLoop")
    val spin = loop.animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "spin")
    val bounce = loop.animateFloat(1f, 1.07f, infiniteRepeatable(tween(420, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "bounce")
    val refreshing = phase == PullPhase.REFRESHING
    val primary = colors.brandPrimary
    val accent = colors.brandAccent
    val track = colors.borderSubtle

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxWidth()
            .layout { measurable, constraints ->
                val height = heightPx().roundToInt().coerceAtLeast(0)
                val placeable = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
                layout(placeable.width, height) { placeable.place(0, 0) }
            }
            .graphicsLayer {
                translationX = shakePx() * density
                alpha = progress().coerceAtLeast(if (phase == PullPhase.IDLE) 0f else 0.0001f).coerceIn(0f, 1f)
            }
            .semantics { liveRegion = LiveRegionMode.Polite }
    ) {
        Spacer(
            Modifier.layout { measurable, constraints ->
                val height = ((heightPx() - 60.dp.toPx()) / 2).roundToInt().coerceAtLeast(0)
                val placeable = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
                layout(placeable.width, height) { placeable.place(0, 0) }
            }
        )
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(44.dp)) {
            Canvas(Modifier.size(44.dp)) {
                val progress = progress()
                val stroke = 3.dp.toPx()
                val inset = stroke / 2 + 1.dp.toPx()
                val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
                val topLeft = Offset(inset, inset)
                val petals = 6
                val petalReach = size.minDimension / 2 + 5.dp.toPx() * progress
                repeat(petals) { i ->
                    val angle = (i * 360f / petals + 90f * progress) * (PI / 180f).toFloat()
                    val center = Offset(
                        size.width / 2 + cos(angle) * petalReach,
                        size.height / 2 + sin(angle) * petalReach
                    )
                    drawCircle(accent.copy(alpha = 0.55f * progress), radius = 2.2.dp.toPx() * progress, center = center)
                }
                drawArc(track, 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
                when (phase) {
                    PullPhase.REFRESHING -> rotate(spin.value) {
                        drawArc(
                            brush = Brush.sweepGradient(listOf(Color.Transparent, accent, primary)),
                            startAngle = 0f,
                            sweepAngle = 300f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(stroke, cap = StrokeCap.Round)
                        )
                    }
                    PullPhase.DONE, PullPhase.FAILED -> drawArc(
                        color = if (phase == PullPhase.DONE) primary else colors.statusError,
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(stroke)
                    )
                    else -> drawArc(
                        brush = Brush.linearGradient(listOf(accent, primary)),
                        startAngle = -90f,
                        sweepAngle = 360f * progress,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(stroke, cap = StrokeCap.Round)
                    )
                }
            }
            if (phase == PullPhase.DONE) {
                Text("✓", color = primary, style = MaterialTheme.typography.titleMedium)
            } else {
                Image(
                    painter = painterResource(R.drawable.ic_zolie_logo),
                    contentDescription = null,
                    modifier = Modifier
                        .size(30.dp)
                        .graphicsLayer {
                            val p = progress()
                            val logoScale = (0.4f + 0.6f * p) * popScale() * (if (refreshing) bounce.value else 1f)
                            scaleX = logoScale
                            scaleY = logoScale
                            rotationZ = if (refreshing) 0f else (1f - p) * -120f
                        }
                        .clip(CircleShape)
                        .background(colors.surfaceDefault)
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (phase == PullPhase.FAILED) colors.statusError else colors.textSecondary,
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}
