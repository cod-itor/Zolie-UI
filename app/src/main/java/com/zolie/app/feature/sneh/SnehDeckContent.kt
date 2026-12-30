package com.zolie.app.feature.sneh

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonSize
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieMotion
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.dto.DatingCardDto
import com.zolie.app.core.ui.ZolieStateContent
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val SwipeThreshold = 96.dp
private val HeroHeight = 400.dp

@Composable
internal fun SnehDeckContent(
    viewModel: SnehViewModel,
    locationPrompt: @Composable (Modifier) -> Unit,
    onOpenPreferences: () -> Unit,
    onOpenLikes: () -> Unit,
    onOpenMatches: () -> Unit,
    modifier: Modifier = Modifier
) {
    ZolieStateContent(
        state = viewModel.deck,
        onRetry = { viewModel.loadDeck(showLoading = true) },
        modifier = modifier,
        loading = { SnehDeckSkeleton() }
    ) { deck ->
        when (deck.stage) {
            SnehDeckStage.CARDS -> SnehCardStack(
                deck = deck,
                dailyPicks = viewModel.dailyPicks,
                onDecide = viewModel::decide,
                onIntro = viewModel::openIntro
            )
            SnehDeckStage.LOCATION_REQUIRED -> locationPrompt(Modifier.fillMaxSize())
            // Without location permission the update button could not work, so ask for it like the first time.
            SnehDeckStage.NO_ONE_NEARBY -> if (!hasLocationPermission()) locationPrompt(Modifier.fillMaxSize()) else SnehMessageState(
                icon = Icons.Outlined.SearchOff,
                title = stringResource(R.string.sneh_deck_nearby_empty_title),
                body = stringResource(R.string.sneh_deck_nearby_empty_body),
                primaryLabel = stringResource(R.string.sneh_deck_adjust_preferences),
                onPrimary = onOpenPreferences,
                secondaryLabel = stringResource(R.string.sneh_deck_update_location),
                onSecondary = { viewModel.loadDeck(showLoading = true, refreshLocation = true) }
            )
            SnehDeckStage.DAILY_LIMIT -> SnehDoneForToday(
                dailyPicks = viewModel.dailyPicks,
                nextPicksAtMillis = deck.nextPicksAtMillis,
                likesCount = viewModel.likesCount,
                onPicksReady = { viewModel.loadDeck(showLoading = true) },
                onOpenLikes = onOpenLikes,
                onOpenMatches = onOpenMatches
            )
        }
    }
}

@Composable
private fun SnehCardStack(
    deck: SnehDeck,
    dailyPicks: Int,
    onDecide: (DatingCardDto, Boolean) -> Boolean,
    onIntro: (DatingCardDto, String?) -> Unit
) {
    val card = deck.cards.firstOrNull() ?: return
    val next = deck.cards.getOrNull(1)
    val colors = ZolieTheme.colors
    val scope = rememberCoroutineScope()
    val thresholdPx = with(LocalDensity.current) { SwipeThreshold.toPx() }
    var cardWidthPx by remember { mutableStateOf(1080) }
    val dragX = remember(card.userId, deck.restoredCount) { Animatable(0f) }
    var isLeaving by remember(card.userId, deck.restoredCount) { mutableStateOf(false) }

    fun springBack() {
        scope.launch {
            dragX.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
        }
    }

    fun fling(like: Boolean) {
        if (isLeaving) return
        isLeaving = true
        scope.launch {
            val distance = cardWidthPx * 1.4f
            dragX.animateTo(if (like) distance else -distance, tween(ZolieMotion.TAB_MS))
            if (!onDecide(card, like)) {
                isLeaving = false
                springBack()
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SnehPicksBar(picksLeft = deck.picksLeft, total = dailyPicks)
        key(card.userId) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(ZolieSpacing.md)
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    if (next != null) {
                        SnehPhoto(
                            url = next.photos.firstOrNull()?.url,
                            contentDescription = null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(HeroHeight)
                                .graphicsLayer {
                                    val progress = (abs(dragX.value) / thresholdPx).coerceIn(0f, 1f)
                                    val scale = 0.94f + 0.06f * progress
                                    scaleX = scale
                                    scaleY = scale
                                    translationY = (1f - progress) * 14.dp.toPx()
                                    alpha = 0.6f + 0.4f * progress
                                }
                                .clip(RoundedCornerShape(ZolieRadius.xl)),
                            iconSize = 72.dp
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(HeroHeight)
                            .onSizeChanged { cardWidthPx = it.width }
                            .graphicsLayer {
                                translationX = dragX.value
                                rotationZ = (dragX.value / 40f).coerceIn(-12f, 12f)
                            }
                            .pointerInput(card.userId, deck.restoredCount) {
                                detectHorizontalDragGestures(
                                    onDragEnd = {
                                        when {
                                            isLeaving -> Unit
                                            dragX.value > thresholdPx -> fling(true)
                                            dragX.value < -thresholdPx -> fling(false)
                                            else -> springBack()
                                        }
                                    },
                                    onDragCancel = { if (!isLeaving) springBack() },
                                    onHorizontalDrag = { change, amount ->
                                        change.consume()
                                        if (!isLeaving) scope.launch { dragX.snapTo(dragX.value + amount) }
                                    }
                                )
                            }
                            .clip(RoundedCornerShape(ZolieRadius.xl))
                            .border(1.dp, colors.borderSubtle, RoundedCornerShape(ZolieRadius.xl))
                    ) {
                        SnehHeroPhoto(card = card, modifier = Modifier.fillMaxSize())
                        SwipeStamp(
                            text = stringResource(R.string.sneh_deck_stamp_like),
                            color = colors.brandAccent,
                            tilt = -10f,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .graphicsLayer { alpha = (dragX.value / thresholdPx).coerceIn(0f, 1f) }
                        )
                        SwipeStamp(
                            text = stringResource(R.string.sneh_deck_stamp_pass),
                            color = colors.statusError,
                            tilt = 10f,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .graphicsLayer { alpha = (-dragX.value / thresholdPx).coerceIn(0f, 1f) }
                        )
                    }
                }
                SnehCardDetails(card = card, onReplyToPrompt = { onIntro(card, it.id) })
            }
        }
        SnehDecisionBar(
            enabled = !isLeaving,
            onPass = { fling(false) },
            onIntro = { onIntro(card, null) },
            onLike = { fling(true) }
        )
    }
}

@Composable
private fun SnehPicksBar(picksLeft: Int, total: Int) {
    val colors = ZolieTheme.colors
    val left = picksLeft.coerceIn(0, total)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (total <= SnehLimits.DAILY_PICKS) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(total) { position ->
                    Box(
                        modifier = Modifier
                            .width(22.dp)
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(if (position < total - left) colors.borderDefault else colors.brandAccent)
                    )
                }
            }
        } else {
            // More picks than segments fit: one bar that empties as picks are used.
            Box(
                modifier = Modifier
                    .width(126.dp)
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(colors.borderDefault)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(left.toFloat() / total)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(colors.brandAccent)
                )
            }
        }
        Spacer(modifier = Modifier.width(ZolieSpacing.sm))
        Text(
            text = stringResource(R.string.sneh_deck_picks_left, left, total),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = colors.textSecondary
        )
    }
}

@Composable
private fun SwipeStamp(text: String, color: Color, tilt: Float, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
        color = Color.White,
        modifier = modifier
            .padding(ZolieSpacing.xl)
            .rotate(tilt)
            .clip(RoundedCornerShape(ZolieRadius.md))
            .background(color.copy(alpha = 0.92f))
            .padding(horizontal = 14.dp, vertical = 6.dp)
    )
}

@Composable
private fun SnehDecisionBar(
    enabled: Boolean,
    onPass: () -> Unit,
    onIntro: () -> Unit,
    onLike: () -> Unit
) {
    val colors = ZolieTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ZolieSpacing.lg)
            .padding(top = ZolieSpacing.sm, bottom = SnehDockSpace),
        horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)
    ) {
        DecisionButton(
            icon = ZolieIcons.Close,
            label = stringResource(R.string.sneh_deck_pass),
            container = colors.surfaceDefault,
            content = colors.textPrimary,
            outline = colors.borderDefault,
            enabled = enabled,
            onClick = onPass
        )
        DecisionButton(
            icon = Icons.Outlined.AutoAwesome,
            label = stringResource(R.string.sneh_deck_intro),
            container = colors.brandPrimaryContainer,
            content = colors.brandOnPrimaryContainer,
            outline = colors.brandPrimaryContainer,
            enabled = enabled,
            onClick = onIntro
        )
        DecisionButton(
            icon = ZolieIcons.FavoriteFilled,
            label = stringResource(R.string.sneh_deck_like),
            container = colors.brandAccent,
            content = Color.White,
            outline = colors.brandAccent,
            enabled = enabled,
            onClick = onLike
        )
    }
}

@Composable
private fun RowScope.DecisionButton(
    icon: ImageVector,
    label: String,
    container: Color,
    content: Color,
    outline: Color,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .weight(1f)
            .height(48.dp)
            .alpha(if (enabled) 1f else 0.6f)
            .clip(CircleShape)
            .background(container)
            .border(1.dp, outline, CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = ZolieSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = content, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SnehDoneForToday(
    dailyPicks: Int,
    nextPicksAtMillis: Long?,
    likesCount: Long?,
    onPicksReady: () -> Unit,
    onOpenLikes: () -> Unit,
    onOpenMatches: () -> Unit
) {
    val colors = ZolieTheme.colors
    val picksReady by rememberUpdatedState(onPicksReady)
    var secondsLeft by remember(nextPicksAtMillis) { mutableLongStateOf(secondsUntil(nextPicksAtMillis)) }
    LaunchedEffect(nextPicksAtMillis) {
        if (secondsLeft <= 0L) return@LaunchedEffect
        while (secondsLeft > 0L) {
            delay(1_000L)
            secondsLeft = secondsUntil(nextPicksAtMillis)
        }
        picksReady()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = ZolieSpacing.xxl)
            .padding(top = ZolieSpacing.xl, bottom = SnehDockSpace),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        FannedCards()
        Spacer(modifier = Modifier.height(ZolieSpacing.lg))
        Text(
            text = stringResource(R.string.sneh_deck_limit_title),
            style = MaterialTheme.typography.headlineSmall,
            color = colors.textPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(ZolieSpacing.xs))
        Text(
            text = stringResource(R.string.sneh_deck_limit_body, dailyPicks),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            textAlign = TextAlign.Center
        )
        if (secondsLeft > 0L) {
            Spacer(modifier = Modifier.height(ZolieSpacing.lg))
            Row(horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
                CountdownBox(secondsLeft / 3600, stringResource(R.string.sneh_deck_unit_hours))
                CountdownBox((secondsLeft % 3600) / 60, stringResource(R.string.sneh_deck_unit_minutes))
                CountdownBox(secondsLeft % 60, stringResource(R.string.sneh_deck_unit_seconds))
            }
        }
        Spacer(modifier = Modifier.height(ZolieSpacing.xl))
        ZolieButton(
            text = if (likesCount != null && likesCount > 0) {
                stringResource(R.string.sneh_deck_see_likes_count, likesCount)
            } else {
                stringResource(R.string.sneh_deck_see_likes)
            },
            onClick = onOpenLikes,
            modifier = Modifier.fillMaxWidth(),
            size = ZolieButtonSize.Pill
        )
        Spacer(modifier = Modifier.height(ZolieSpacing.sm))
        ZolieButton(
            text = stringResource(R.string.sneh_deck_see_matches),
            onClick = onOpenMatches,
            modifier = Modifier.fillMaxWidth(),
            style = ZolieButtonStyle.Tonal,
            size = ZolieButtonSize.Pill
        )
        if (secondsLeft <= 0L) {
            Spacer(modifier = Modifier.height(ZolieSpacing.sm))
            ZolieButton(
                text = stringResource(R.string.sneh_deck_check_again),
                onClick = onPicksReady,
                modifier = Modifier.fillMaxWidth(),
                style = ZolieButtonStyle.Outline,
                size = ZolieButtonSize.Pill
            )
        }
    }
}

private fun secondsUntil(targetMillis: Long?): Long {
    if (targetMillis == null) return 0L
    return ((targetMillis - System.currentTimeMillis() + 999L) / 1_000L).coerceAtLeast(0L)
}

@Composable
private fun FannedCards() {
    val colors = ZolieTheme.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(170.dp),
        contentAlignment = Alignment.Center
    ) {
        FannedCard(offset = -40f, tilt = -10f, color = colors.surfaceContainer)
        FannedCard(offset = 40f, tilt = 10f, color = colors.brandAccentContainer)
        FannedCard(offset = 0f, tilt = 0f, color = colors.surfaceDefault)
        Text(text = "✨", fontSize = 36.sp)
    }
}

@Composable
private fun FannedCard(offset: Float, tilt: Float, color: Color) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = Modifier
            .graphicsLayer {
                translationX = offset.dp.toPx()
                rotationZ = tilt
            }
            .size(width = 108.dp, height = 144.dp)
            .clip(shape)
            .background(color)
            .border(1.dp, ZolieTheme.colors.borderDefault, shape)
    )
}

@Composable
private fun CountdownBox(value: Long, unit: String) {
    val colors = ZolieTheme.colors
    val shape = RoundedCornerShape(ZolieRadius.md)
    Column(
        modifier = Modifier
            .width(68.dp)
            .clip(shape)
            .background(colors.surfaceDefault)
            .border(1.dp, colors.borderSubtle, shape)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = String.format(Locale.US, "%02d", value),
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = colors.textPrimary
        )
        Text(text = unit, style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
    }
}

@Composable
private fun hasLocationPermission(): Boolean {
    val context = androidx.compose.ui.platform.LocalContext.current
    return androidx.core.content.ContextCompat.checkSelfPermission(
        context,
        android.Manifest.permission.ACCESS_COARSE_LOCATION
    ) == android.content.pm.PackageManager.PERMISSION_GRANTED
}
