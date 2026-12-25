package com.zolie.app.feature.auth

import android.provider.Settings
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonSize
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.components.ZolieLogo
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.InterFontFamily
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.preferences.AppLocale
import java.util.Locale
import kotlin.math.sin
import kotlinx.coroutines.delay

@Composable
fun WelcomeScreen(
    currentLocale: AppLocale,
    onSelectLocale: (AppLocale) -> Unit,
    onContinueWithPhone: () -> Unit,
    onUseEmail: () -> Unit,
    onLogIn: () -> Unit,
    onBrowseAsGuest: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(if (colors.isDark) colors.surfaceBackground else colors.surfaceContainerTint)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        val viewportHeight = maxHeight
        val collageHeight = (viewportHeight - 420.dp).coerceIn(185.dp, 390.dp)
        val collageScale = (collageHeight / 300.dp).coerceIn(0.72f, 1.12f)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = viewportHeight)
                .padding(horizontal = ZolieSpacing.xxl, vertical = ZolieSpacing.md),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.Start
        ) {
            // Top Hero & Copy
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.Start
            ) {
                WelcomeShowcase(
                    collageScale = collageScale,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(collageHeight)
                )

                Spacer(modifier = Modifier.height(ZolieSpacing.md))

                val brandEntrance = rememberEntranceProgress(delayMillis = 120)
                val copyEntrance = rememberEntranceProgress(delayMillis = 260)

                // Brand Row
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().graphicsLayer {
                        alpha = brandEntrance
                        translationY = (1f - brandEntrance) * 12.dp.toPx()
                    }
                ) {
                    ZolieLogo(
                        size = 32.dp,
                        modifier = Modifier.graphicsLayer {
                            val pop = 0.6f + 0.4f * brandEntrance
                            scaleX = pop
                            scaleY = pop
                            rotationZ = (1f - brandEntrance) * -12f
                        }
                    )
                    Spacer(modifier = Modifier.width(ZolieSpacing.sm))
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = colors.brandPrimary
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    WelcomeLanguageToggle(selected = currentLocale, onSelect = onSelectLocale)
                }

                Spacer(modifier = Modifier.height(ZolieSpacing.sm))

                // Reserved Headline & Subtitle Region (prevents shifting on EN <-> KM)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 94.dp)
                        .graphicsLayer {
                            alpha = copyEntrance
                            translationY = (1f - copyEntrance) * 18.dp.toPx()
                        }
                ) {
                    Text(
                        text = stringResource(R.string.welcome_headline),
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.textPrimary
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = stringResource(R.string.welcome_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                }
            }

            // Bottom Actions
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = ZolieSpacing.md),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ZolieButton(
                    text = stringResource(R.string.welcome_continue_phone),
                    onClick = onContinueWithPhone,
                    modifier = Modifier.fillMaxWidth(),
                    style = ZolieButtonStyle.Primary,
                    size = ZolieButtonSize.Pill
                )

                Spacer(modifier = Modifier.height(10.dp))

                ZolieButton(
                    text = stringResource(R.string.welcome_use_email),
                    onClick = onUseEmail,
                    modifier = Modifier.fillMaxWidth(),
                    style = ZolieButtonStyle.Outline,
                    size = ZolieButtonSize.Pill,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Mail,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                )

                Spacer(modifier = Modifier.height(ZolieSpacing.md))

                // Login Link
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.welcome_already_member),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                    Spacer(modifier = Modifier.width(ZolieSpacing.xs))
                    Text(
                        text = stringResource(R.string.welcome_log_in),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = colors.textLink,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(role = Role.Button, onClick = onLogIn)
                            .heightIn(min = 48.dp)
                            .wrapContentHeight()
                            .padding(horizontal = 8.dp)
                    )
                }

                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onBrowseAsGuest)
                        .heightIn(min = 48.dp)
                        .padding(horizontal = ZolieSpacing.lg),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = ZolieIcons.Explore,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.welcome_browse_guest),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textSecondary,
                        maxLines = 1
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun WelcomeLanguageToggle(
    selected: AppLocale,
    onSelect: (AppLocale) -> Unit
) {
    val colors = ZolieTheme.colors
    Row(
        modifier = Modifier
            .height(36.dp)
            .clip(CircleShape)
            .background(colors.surfaceDefault)
            .border(1.dp, colors.borderSubtle, CircleShape)
            .padding(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        listOf(AppLocale.KHMER to "ខ្មែរ", AppLocale.ENGLISH to "EN").forEach { (locale, label) ->
            val isSelected = locale == selected
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(if (isSelected) colors.brandPrimaryContainer else Color.Transparent)
                    .selectable(selected = isSelected, role = Role.RadioButton) { onSelect(locale) }
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (isSelected) colors.brandOnPrimaryContainer else colors.textSecondary,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
internal fun WelcomeHeroCollage(
    scale: Float,
    active: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    val motionEnabled = rememberAmbientMotionEnabled()

    var tagStep by remember { mutableIntStateOf(0) }
    var reactions by remember { mutableIntStateOf(REACTIONS_START) }
    var burst by remember { mutableIntStateOf(0) }
    if (motionEnabled && active) {
        RepeatWhileResumed(intervalMs = TAG_STEP_MS, initialDelayMs = TAG_STEP_MS) { tagStep++ }
        RepeatWhileResumed(intervalMs = REACTION_STEP_MS, initialDelayMs = 900L) {
            reactions = if (reactions >= REACTIONS_END) REACTIONS_START else reactions + 1
        }
        RepeatWhileResumed(intervalMs = BURST_STEP_MS, initialDelayMs = 1_600L) { burst++ }
    }

    val places = listOf(
        stringResource(R.string.welcome_pill_siem_reap),
        stringResource(R.string.welcome_pill_phnom_penh),
        stringResource(R.string.welcome_pill_kampot),
        stringResource(R.string.welcome_pill_kep)
    )
    val festivals = listOf(
        stringResource(R.string.welcome_pill_bon_om_touk),
        stringResource(R.string.welcome_pill_khmer_new_year),
        stringResource(R.string.welcome_pill_pchum_ben)
    )

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        CollagePhotoCard(
            resId = R.drawable.welcome_dance,
            width = (92 * scale).dp,
            height = (114 * scale).dp,
            rotation = 7f,
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset(x = 8.dp, y = (12 * scale).dp)
        )
        CollagePhotoCard(
            resId = R.drawable.welcome_sunset,
            width = (98 * scale).dp,
            height = (112 * scale).dp,
            rotation = -6f,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = (-6).dp, y = 0.dp)
        )
        CollagePhotoCard(
            resId = R.drawable.welcome_food,
            width = (108 * scale).dp,
            height = (138 * scale).dp,
            rotation = -9f,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .offset(x = 6.dp, y = (-22 * scale).dp)
        )
        CollagePhotoCard(
            resId = R.drawable.welcome_beach,
            width = (110 * scale).dp,
            height = (146 * scale).dp,
            rotation = 8f,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = (-6).dp, y = (-16 * scale).dp)
        )
        CollagePhotoCard(
            resId = R.drawable.welcome_temple,
            width = (146 * scale).dp,
            height = (190 * scale).dp,
            rotation = 2f,
            modifier = Modifier
                .align(Alignment.Center)
                .offset(y = (10 * scale).dp)
        )

        // Floating Location & Event Pills
        FloatingBadgePill(
            text = festivals[tagStep % festivals.size],
            containerColor = colors.brandPrimaryContainer,
            contentColor = colors.brandOnPrimaryContainer,
            rotation = -3f,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = (-24).dp, y = (38 * scale).dp)
        )
        FloatingBadgePill(
            text = places[tagStep % places.size],
            containerColor = colors.surfaceDefault,
            contentColor = colors.textPrimary,
            rotation = -3f,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .offset(x = (-42).dp, y = (-14 * scale).dp)
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = (-38).dp, y = (-2).dp)
        ) {
            FloatingReaction(trigger = burst, modifier = Modifier.align(Alignment.TopCenter))
            ReactionCountPill(
                reactionsTenths = reactions,
                containerColor = colors.sunContainer,
                contentColor = colors.textPrimary,
                rotation = 4f
            )
        }
    }
}

@Composable
private fun FloatingReaction(trigger: Int, modifier: Modifier = Modifier) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(trigger) {
        if (trigger == 0) return@LaunchedEffect
        progress.snapTo(0f)
        progress.animateTo(1f, tween(BURST_DURATION_MS, easing = LinearOutSlowInEasing))
    }
    val emoji = if (trigger % 2 == 0) "🔥" else "❤️"
    Text(
        text = emoji,
        style = MaterialTheme.typography.titleMedium,
        modifier = modifier.graphicsLayer {
            val p = progress.value
            alpha = if (p == 0f || p == 1f) 0f else (1f - p) * minOf(1f, p * 6f)
            translationY = -p * 46.dp.toPx()
            translationX = kotlin.math.sin(p * 6f) * 4.dp.toPx()
            val grow = 0.6f + 0.6f * minOf(1f, p * 3f)
            scaleX = grow
            scaleY = grow
        }
    )
}

@Composable
private fun CollagePhotoCard(
    @DrawableRes resId: Int,
    width: Dp,
    height: Dp,
    rotation: Float,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .graphicsLayer { rotationZ = rotation }
            .size(width = width, height = height)
            .shadow(elevation = 10.dp, shape = shape, clip = false)
            .clip(shape)
            .border(3.5.dp, Color.White, shape)
    ) {
        Image(
            painter = painterResource(id = resId),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun FloatingBadgePill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    rotation: Float,
    modifier: Modifier = Modifier
) {
    PillSurface(containerColor = containerColor, rotation = rotation, modifier = modifier) {
        AnimatedContent(
            targetState = text,
            transitionSpec = {
                (slideInVertically(tween(320)) { it } + fadeIn(tween(320))) togetherWith
                    (slideOutVertically(tween(240)) { -it } + fadeOut(tween(200))) using
                    SizeTransform(clip = false)
            },
            label = "pillText"
        ) { value ->
            Text(
                text = value,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                color = contentColor
            )
        }
    }
}

@Composable
private fun ReactionCountPill(
    reactionsTenths: Int,
    containerColor: Color,
    contentColor: Color,
    rotation: Float,
    modifier: Modifier = Modifier
) {
    val pop = remember { Animatable(1f) }
    LaunchedEffect(reactionsTenths) {
        if (reactionsTenths == REACTIONS_START) return@LaunchedEffect
        pop.snapTo(1.35f)
        pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
    }
    val labelStyle = MaterialTheme.typography.labelSmall.copy(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold
    )
    PillSurface(containerColor = containerColor, rotation = rotation, modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "🙏",
                style = labelStyle,
                modifier = Modifier.graphicsLayer {
                    scaleX = pop.value
                    scaleY = pop.value
                }
            )
            Spacer(modifier = Modifier.width(4.dp))
            AnimatedContent(
                targetState = reactionsTenths,
                transitionSpec = {
                    (slideInVertically(tween(280)) { it } + fadeIn(tween(280))) togetherWith
                        (slideOutVertically(tween(220)) { -it } + fadeOut(tween(180)))
                },
                label = "reactionCount"
            ) { tenths ->
                Text(
                    text = String.format(Locale.US, "%d.%dK", tenths / 10, tenths % 10),
                    style = labelStyle,
                    maxLines = 1,
                    color = contentColor
                )
            }
        }
    }
}

@Composable
private fun PillSurface(
    containerColor: Color,
    rotation: Float,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier
            .graphicsLayer { rotationZ = rotation }
            .height(30.dp),
        shape = CircleShape,
        color = containerColor,
        shadowElevation = 4.dp
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 12.dp)
        ) {
            content()
        }
    }
}

@Composable
internal fun RepeatWhileResumed(
    intervalMs: Long,
    initialDelayMs: Long = intervalMs,
    action: () -> Unit
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val currentAction by rememberUpdatedState(action)
    LaunchedEffect(lifecycle, intervalMs, initialDelayMs) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            delay(initialDelayMs)
            while (true) {
                currentAction()
                delay(intervalMs)
            }
        }
    }
}

@Composable
internal fun rememberAmbientMotionEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }
}

private const val TAG_STEP_MS = 2_800L
private const val REACTION_STEP_MS = 2_200L
private const val REACTIONS_START = 24
private const val REACTIONS_END = 31
private const val BURST_STEP_MS = 3_200L
private const val BURST_DURATION_MS = 1_400

@Composable
private fun rememberEntranceProgress(delayMillis: Int): Float {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (delayMillis > 0) delay(delayMillis.toLong())
        progress.animateTo(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessLow)
        )
    }
    return progress.value.coerceIn(0f, 1.05f)
}
