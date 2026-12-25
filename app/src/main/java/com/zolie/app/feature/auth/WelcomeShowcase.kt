package com.zolie.app.feature.auth

import android.os.SystemClock
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zolie.app.R
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val SHOWCASE_PAGES = 3
private const val AUTO_ADVANCE_MS = 4_500L
private const val TOUCH_PAUSE_MS = 9_000L
private val DOTS_AREA = 18.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun WelcomeShowcase(
    collageScale: Float,
    modifier: Modifier = Modifier
) {
    val motionEnabled = rememberAmbientMotionEnabled()
    val pagerState = rememberPagerState(pageCount = { SHOWCASE_PAGES })
    val scope = rememberCoroutineScope()
    var lastTouch by remember { mutableLongStateOf(0L) }

    if (motionEnabled) {
        RepeatWhileResumed(intervalMs = AUTO_ADVANCE_MS) {
            val idle = SystemClock.uptimeMillis() - lastTouch > TOUCH_PAUSE_MS
            if (idle && !pagerState.isScrollInProgress) {
                scope.launch {
                    pagerState.animateScrollToPage(
                        page = (pagerState.currentPage + 1) % SHOWCASE_PAGES,
                        animationSpec = tween(620, easing = FastOutSlowInEasing)
                    )
                }
            }
        }
    }

    Column(modifier = modifier) {
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            pageSpacing = 16.dp,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        lastTouch = SystemClock.uptimeMillis()
                    }
                }
        ) { page ->
            Box(modifier = Modifier.fillMaxSize().clipToBounds()) {
            val active = pagerState.settledPage == page
            val animate = motionEnabled && active
            when (page) {
                0 -> WelcomeHeroCollage(
                    scale = collageScale * 0.94f,
                    active = active,
                    modifier = Modifier.fillMaxSize()
                )
                1 -> ChatPreviewSlide(animate = animate, staticFinal = !motionEnabled)
                else -> SnehPreviewSlide(animate = animate, staticFinal = !motionEnabled)
            }
            }
        }
        ShowcaseDots(pagerState = pagerState)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShowcaseDots(pagerState: PagerState) {
    val colors = ZolieTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(DOTS_AREA),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.Bottom
    ) {
        repeat(SHOWCASE_PAGES) { index ->
            Box(
                modifier = Modifier
                    .padding(horizontal = 5.dp)
                    .size(7.dp)
                    .graphicsLayer {
                        val distance = kotlin.math.abs(
                            (pagerState.currentPage + pagerState.currentPageOffsetFraction) - index
                        ).coerceIn(0f, 1f)
                        val grow = 1.35f - 0.35f * distance
                        scaleX = grow
                        scaleY = grow
                        alpha = 1f - 0.65f * distance
                    }
                    .clip(CircleShape)
                    .background(colors.brandPrimary)
            )
        }
    }
}

@Composable
private fun rememberSequenceStep(animate: Boolean, staticFinal: Boolean, delays: List<Long>): Int {
    var step by remember { mutableIntStateOf(if (staticFinal) delays.size else 0) }
    LaunchedEffect(animate, staticFinal) {
        if (staticFinal) {
            step = delays.size
            return@LaunchedEffect
        }
        if (!animate) return@LaunchedEffect
        step = 0
        for (wait in delays) {
            delay(wait)
            step++
        }
    }
    return step
}

@Composable
private fun appearAlpha(visible: Boolean): Float {
    val progress = remember { Animatable(if (visible) 1f else 0f) }
    LaunchedEffect(visible) {
        progress.animateTo(
            if (visible) 1f else 0f,
            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)
        )
    }
    return progress.value
}

@Composable
private fun ChatPreviewSlide(animate: Boolean, staticFinal: Boolean) {
    val colors = ZolieTheme.colors
    val step = rememberSequenceStep(
        animate = animate,
        staticFinal = staticFinal,
        delays = listOf(250L, 750L, 650L, 450L, 750L, 400L, 450L)
    )
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier
                .widthIn(max = 320.dp)
                .fillMaxWidth()
                .shadow(12.dp, RoundedCornerShape(26.dp), clip = false)
                .clip(RoundedCornerShape(26.dp))
                .background(colors.surfaceDefault)
                .border(1.dp, colors.borderSubtle, RoundedCornerShape(26.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(colors.brandPrimaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.welcome_chat_name).take(1),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = colors.brandOnPrimaryContainer
                    )
                }
                Spacer(modifier = Modifier.width(ZolieSpacing.sm))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.welcome_chat_name),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary,
                        maxLines = 1
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(colors.statusSuccess)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.welcome_chat_active),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IncomingSlot(
                    text = stringResource(R.string.welcome_chat_line_1),
                    typingVisible = step == 1,
                    bubbleVisible = step >= 2
                )
                OutgoingBubble(
                    text = stringResource(R.string.welcome_chat_line_2),
                    visible = step >= 3,
                    reactionVisible = step >= 6,
                    seenVisible = step >= 7
                )
                IncomingSlot(
                    text = stringResource(R.string.welcome_chat_line_3),
                    typingVisible = step == 4,
                    bubbleVisible = step >= 5
                )
            }
        }
    }
}

@Composable
private fun IncomingSlot(text: String, typingVisible: Boolean, bubbleVisible: Boolean) {
    val colors = ZolieTheme.colors
    val bubble = appearAlpha(bubbleVisible)
    val typing = appearAlpha(typingVisible)
    Box(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth(0.78f)
                .graphicsLayer {
                    alpha = bubble.coerceIn(0f, 1f)
                    val sc = 0.85f + 0.15f * bubble
                    scaleX = sc
                    scaleY = sc
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 1f)
                }
                .clip(RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp))
                .background(colors.surfaceContainer)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        )
        TypingDots(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .graphicsLayer { alpha = typing.coerceIn(0f, 1f) },
            running = typingVisible
        )
    }
}

@Composable
private fun OutgoingBubble(text: String, visible: Boolean, reactionVisible: Boolean, seenVisible: Boolean) {
    val colors = ZolieTheme.colors
    val bubble = appearAlpha(visible)
    val reaction = appearAlpha(reactionVisible)
    val seen = appearAlpha(seenVisible)
    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
        Box {
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = colors.brandOnPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .widthIn(max = 220.dp)
                    .graphicsLayer {
                        alpha = bubble.coerceIn(0f, 1f)
                        val sc = 0.85f + 0.15f * bubble
                        scaleX = sc
                        scaleY = sc
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 1f)
                    }
                    .clip(RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp))
                    .background(colors.brandPrimary)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            )
            Text(
                text = "❤️",
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 2.dp)
                    .graphicsLayer {
                        translationY = 10.dp.toPx()
                        translationX = (-8).dp.toPx()
                        alpha = reaction.coerceIn(0f, 1f)
                        scaleX = reaction
                        scaleY = reaction
                    }
                    .clip(CircleShape)
                    .background(colors.surfaceDefault)
                    .padding(horizontal = 3.dp)
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .padding(top = 4.dp)
                .graphicsLayer { alpha = seen.coerceIn(0f, 1f) }
        ) {
            Icon(
                imageVector = Icons.Rounded.DoneAll,
                contentDescription = null,
                tint = colors.brandPrimary,
                modifier = Modifier.size(12.dp)
            )
            Spacer(modifier = Modifier.width(2.dp))
            Text(
                text = stringResource(R.string.welcome_chat_seen),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textTertiary
            )
        }
    }
}

@Composable
private fun TypingDots(running: Boolean, modifier: Modifier = Modifier) {
    val colors = ZolieTheme.colors
    val transition = rememberInfiniteTransition(label = "typing")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Restart),
        label = "typingPhase"
    )
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp))
            .background(colors.surfaceContainer)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        repeat(3) { index ->
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .graphicsLayer {
                        val local = ((phase - index + 3f) % 3f)
                        val lift = if (running && local < 1f) kotlin.math.sin(local * Math.PI).toFloat() else 0f
                        translationY = -lift * 3.dp.toPx()
                        alpha = 0.45f + 0.55f * lift
                    }
                    .clip(CircleShape)
                    .background(colors.textSecondary)
            )
        }
    }
}

@Composable
private fun SnehPreviewSlide(animate: Boolean, staticFinal: Boolean) {
    val colors = ZolieTheme.colors
    val step = rememberSequenceStep(
        animate = animate,
        staticFinal = staticFinal,
        delays = listOf(1_100L, 700L)
    )
    val like = appearAlpha(step >= 1)
    val match = appearAlpha(step >= 2)
    val cardShape = RoundedCornerShape(24.dp)
    val matchText = stringResource(R.string.welcome_sneh_match)
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .fillMaxHeight(0.86f)
                .widthIn(max = 300.dp)
                .fillMaxWidth(0.88f)
                .graphicsLayer { rotationZ = -2f }
                .shadow(14.dp, cardShape, clip = false)
                .clip(cardShape)
                .semantics { contentDescription = matchText }
        ) {
            SlidePhoto(R.drawable.welcome_sunset, Modifier.fillMaxSize())
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.35f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.78f)
                        )
                    )
            )
            Text(
                text = stringResource(R.string.welcome_sneh_badge),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.35f))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 14.dp, end = 14.dp, bottom = 52.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(colors.brandPrimaryContainer)
                            .border(1.5.dp, Color.White, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.welcome_sneh_name).take(1),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = colors.brandOnPrimaryContainer
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.welcome_sneh_name),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = Color.White
                    )
                }
                Text(
                    text = stringResource(R.string.welcome_sneh_prompt),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.86f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    listOf(
                        R.string.welcome_sneh_chip_1,
                        R.string.welcome_sneh_chip_2,
                        R.string.welcome_sneh_chip_3
                    ).forEach { chip ->
                        Text(
                            text = stringResource(chip),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Color(0xFF1C1B22),
                            maxLines = 1,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.92f))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                SnehActionCircle(icon = ZolieIcons.Close, tint = colors.textSecondary, emphasis = 0f)
                SnehActionCircle(icon = Icons.Rounded.Favorite, tint = Color(0xFFF43F6E), emphasis = like)
            }
            MatchBadge(progress = match, text = matchText)
        }
    }
}

@Composable
private fun SnehActionCircle(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, emphasis: Float) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .graphicsLayer {
                val pop = 1f + 0.28f * kotlin.math.sin(emphasis.coerceIn(0f, 1f) * Math.PI).toFloat()
                scaleX = pop
                scaleY = pop
            }
            .shadow(6.dp, CircleShape)
            .clip(CircleShape)
            .background(Color.White),
        contentAlignment = Alignment.Center
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun BoxScope.MatchBadge(progress: Float, text: String) {
    val colors = ZolieTheme.colors
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
        color = colors.brandOnPrimary,
        modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(top = 64.dp)
            .graphicsLayer {
                alpha = progress.coerceIn(0f, 1f)
                val sc = 0.6f + 0.4f * progress
                scaleX = sc
                scaleY = sc
                rotationZ = -4f
            }
            .shadow(10.dp, CircleShape)
            .clip(CircleShape)
            .background(colors.brandPrimary)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    )
}

@Composable
private fun SlidePhoto(@DrawableRes resId: Int, modifier: Modifier) {
    Image(
        painter = painterResource(id = resId),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier
    )
}
