package com.zolie.app.feature.sneh

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zolie.app.R
import com.zolie.app.core.demo.DemoContentStore
import com.zolie.app.core.demo.DemoSnehIncoming
import com.zolie.app.core.demo.DemoSnehProfile
import com.zolie.app.core.designsystem.components.UserAvatarCircle
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonSize
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.components.ZolieEmptyState
import com.zolie.app.core.designsystem.components.ZolieHeaderIconButton
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.dto.MeDto
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

private const val TOTAL_DAILY_PICKS = 5
private const val SWIPE_THRESHOLD_PX = 210f

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SnehPlaceholderScreen(
    me: MeDto?,
    // DEMO: replaced by Chat+Notifications+Sneh
    demoStore: DemoContentStore,
    onRequireAuth: () -> Unit,
    onOpenSnehChat: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    val scope = rememberCoroutineScope()
    val demoState by demoStore.state.collectAsStateWithLifecycle()

    val isEligible = me != null && me.dating.eligible
    val isLocked = me != null && !me.dating.eligible

    var showFiltersSheet by rememberSaveable { mutableStateOf(false) }
    var showChatsSheet by rememberSaveable { mutableStateOf(false) }
    var showSparksSheet by rememberSaveable { mutableStateOf(false) }
    var sparkTarget by remember { mutableStateOf<DemoSnehProfile?>(null) }
    var sparkDraft by rememberSaveable { mutableStateOf("") }
    var matchedProfile by remember { mutableStateOf<DemoSnehProfile?>(null) }

    // Filter state (Sneh Filters v2)
    var showMeOption by rememberSaveable { mutableStateOf("Everyone") }
    var minAge by rememberSaveable { mutableIntStateOf(20) }
    var maxAge by rememberSaveable { mutableIntStateOf(30) }
    var maxDistanceKm by rememberSaveable { mutableFloatStateOf(15f) }
    var selectedProvince by rememberSaveable { mutableStateOf("Phnom Penh") }
    var verifiedOnly by rememberSaveable { mutableStateOf(false) }

    val filtersSavedToast = stringResource(R.string.sneh_filters_saved)
    val screenBackground = if (colors.isDark) colors.surfaceBackground else colors.surfaceContainerTint

    val currentProfile = demoState.snehProfiles.firstOrNull()
    val nextProfile = demoState.snehProfiles.getOrNull(1)
    val dragX = remember(currentProfile?.id) { Animatable(0f) }

    fun triggerSwipeOff(isRight: Boolean, profile: DemoSnehProfile) {
        scope.launch {
            dragX.animateTo(
                targetValue = if (isRight) 1200f else -1200f,
                animationSpec = tween(durationMillis = 220)
            )
            if (isRight) {
                val match = demoStore.likeSnehProfile(profile.id)
                if (match != null) matchedProfile = match
            } else {
                demoStore.passSnehProfile(profile.id)
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(screenBackground)
            .statusBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header (Sneh v2)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.md),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.tab_sneh),
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary
                        )
                        if (isLocked) {
                            Spacer(modifier = Modifier.width(ZolieSpacing.sm))
                            Surface(
                                shape = CircleShape,
                                color = colors.surfaceContainer
                            ) {
                                Text(
                                    text = stringResource(R.string.sneh_under18_badge),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.textSecondary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = stringResource(R.string.sneh_subtitle_separate),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (isEligible) {
                    val hasUnreadSneh = demoState.snehIncoming.isNotEmpty() ||
                        demoState.conversations.any { it.isSneh && it.unreadCount > 0 }
                    Box {
                        ZolieHeaderIconButton(
                            icon = Icons.Outlined.ChatBubbleOutline,
                            onClick = { showChatsSheet = true },
                            contentDescription = stringResource(R.string.sneh_chats_title)
                        )
                        if (hasUnreadSneh) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(2.dp)
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(colors.brandAccent)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(ZolieSpacing.sm))
                    ZolieHeaderIconButton(
                        icon = Icons.Outlined.Tune,
                        onClick = { showFiltersSheet = true },
                        contentDescription = stringResource(R.string.a11y_filters)
                    )
                }
            }

            // Real Backend Gates (Guest & Under-18)
            if (!isEligible) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(bottom = 110.dp)
                ) {
                    if (me == null) {
                        ZolieEmptyState(
                            icon = Icons.Outlined.FavoriteBorder,
                            title = stringResource(R.string.sneh_guest_title),
                            subtitle = stringResource(R.string.sneh_guest_body),
                            actionLabel = stringResource(R.string.welcome_log_in),
                            onAction = onRequireAuth
                        )
                    } else {
                        ZolieEmptyState(
                            icon = Icons.Outlined.Lock,
                            title = stringResource(R.string.sneh_under18_title),
                            subtitle = stringResource(R.string.sneh_under18_body)
                        )
                    }
                }
            } else if (currentProfile == null) {
                // Sneh Done v2
                SnehDoneView(
                    incomingCount = demoState.snehIncoming.size,
                    onSeeSparks = { showSparksSheet = true },
                    onEditFilters = { showFiltersSheet = true },
                    onRefreshDemo = { demoStore.resetSnehDeck() },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
            } else {
                // Daily Picks Progress Row (Sneh v2)
                val remainingCount = demoState.snehProfiles.size.coerceAtMost(TOTAL_DAILY_PICKS)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        repeat(TOTAL_DAILY_PICKS) { idx ->
                            val filled = idx < (TOTAL_DAILY_PICKS - remainingCount + 1)
                            Box(
                                modifier = Modifier
                                    .width(26.dp)
                                    .height(6.dp)
                                    .clip(CircleShape)
                                    .background(if (filled) colors.brandAccent else colors.borderDefault)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(ZolieSpacing.sm))
                    Text(
                        text = stringResource(R.string.sneh_picks_left, remainingCount, TOTAL_DAILY_PICKS),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textSecondary
                    )
                }

                // Scrollable Pick Content with Left/Right Swipe Card Stack
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = ZolieSpacing.lg)
                        .padding(top = ZolieSpacing.sm, bottom = 178.dp),
                    verticalArrangement = Arrangement.spacedBy(ZolieSpacing.md)
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        // Subtle Next Card Preview Behind Active Card
                        if (nextProfile != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(370.dp)
                                    .graphicsLayer {
                                        val progress = (abs(dragX.value) / SWIPE_THRESHOLD_PX).coerceIn(0f, 1f)
                                        val s = 0.94f + 0.06f * progress
                                        scaleX = s
                                        scaleY = s
                                        translationY = (1f - progress) * 14f
                                    }
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(colors.surfaceContainer)
                            ) {
                                Image(
                                    painter = painterResource(id = nextProfile.photoRes),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .alpha(0.65f)
                                )
                            }
                        }

                        // Active Swipeable Hero Photo Card
                        val currentX = dragX.value
                        val skipAlpha = ((-currentX - 24f) / 140f).coerceIn(0f, 1f)
                        val sparkAlpha = ((currentX - 24f) / 140f).coerceIn(0f, 1f)

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(370.dp)
                                .graphicsLayer {
                                    translationX = currentX
                                    rotationZ = (currentX / 36f).coerceIn(-12f, 12f)
                                }
                                .pointerInput(currentProfile.id) {
                                    detectHorizontalDragGestures(
                                        onDragEnd = {
                                            when {
                                                dragX.value > SWIPE_THRESHOLD_PX -> triggerSwipeOff(true, currentProfile)
                                                dragX.value < -SWIPE_THRESHOLD_PX -> triggerSwipeOff(false, currentProfile)
                                                else -> scope.launch {
                                                    dragX.animateTo(
                                                        0f,
                                                        spring(
                                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                                            stiffness = Spring.StiffnessMedium
                                                        )
                                                    )
                                                }
                                            }
                                        },
                                        onDragCancel = {
                                            scope.launch { dragX.animateTo(0f) }
                                        },
                                        onHorizontalDrag = { change, dragAmount ->
                                            change.consume()
                                            scope.launch { dragX.snapTo(dragX.value + dragAmount) }
                                        }
                                    )
                                }
                                .clip(RoundedCornerShape(24.dp))
                                .background(colors.surfaceContainer)
                                .border(1.dp, colors.borderSubtle, RoundedCornerShape(24.dp))
                        ) {
                            Image(
                                painter = painterResource(id = currentProfile.photoRes),
                                contentDescription = currentProfile.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )

                            // Left/Right Swipe Stamps
                            if (sparkAlpha > 0.05f) {
                                Surface(
                                    shape = RoundedCornerShape(ZolieRadius.md),
                                    color = colors.brandAccent.copy(alpha = 0.92f),
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(ZolieSpacing.lg)
                                        .rotate(-10f)
                                        .alpha(sparkAlpha)
                                ) {
                                    Text(
                                        text = stringResource(R.string.sneh_stamp_spark),
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                    )
                                }
                            }
                            if (skipAlpha > 0.05f) {
                                Surface(
                                    shape = RoundedCornerShape(ZolieRadius.md),
                                    color = colors.statusError.copy(alpha = 0.92f),
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(ZolieSpacing.lg)
                                        .rotate(10f)
                                        .alpha(skipAlpha)
                                ) {
                                    Text(
                                        text = stringResource(R.string.sneh_stamp_skip),
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                    )
                                }
                            }

                            // Bottom Identity Pill
                            Surface(
                                shape = RoundedCornerShape(ZolieRadius.lg),
                                color = Color.Black.copy(alpha = 0.62f),
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(ZolieSpacing.md)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "${currentProfile.name}, ${currentProfile.age}",
                                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                            color = Color.White
                                        )
                                        if (currentProfile.verified) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Icon(
                                                imageVector = Icons.Filled.Verified,
                                                contentDescription = null,
                                                tint = colors.brandPrimary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Outlined.LocationOn,
                                            contentDescription = null,
                                            tint = Color.White.copy(alpha = 0.85f),
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text(
                                            text = "${currentProfile.city} · ${stringResource(R.string.sneh_km_away, currentProfile.distanceKm)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.9f)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Icon(
                                            imageVector = Icons.Outlined.WorkOutline,
                                            contentDescription = null,
                                            tint = Color.White.copy(alpha = 0.85f),
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text(
                                            text = currentProfile.occupation,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.9f)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Prompt Card (Sneh v2)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(ZolieRadius.xl))
                            .background(colors.surfaceDefault)
                            .border(1.dp, colors.borderSubtle, RoundedCornerShape(ZolieRadius.xl))
                            .padding(ZolieSpacing.lg)
                    ) {
                        Text(
                            text = currentProfile.promptQuestion.uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.6.sp
                            ),
                            color = colors.brandAccent
                        )
                        Spacer(modifier = Modifier.height(ZolieSpacing.xs))
                        Text(
                            text = currentProfile.promptAnswer,
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(ZolieSpacing.md))
                        Surface(
                            shape = CircleShape,
                            color = colors.brandAccentContainer,
                            modifier = Modifier.clickable {
                                sparkTarget = currentProfile
                                sparkDraft = ""
                            }
                        ) {
                            Text(
                                text = stringResource(R.string.sneh_spark_this_answer),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.brandAccent,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                            )
                        }
                    }

                    // Interests Block: "You both like" (Sneh v2)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(ZolieRadius.xl))
                            .background(colors.surfaceDefault)
                            .border(1.dp, colors.borderSubtle, RoundedCornerShape(ZolieRadius.xl))
                            .padding(ZolieSpacing.lg)
                    ) {
                        Text(
                            text = stringResource(R.string.sneh_you_both_like),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(ZolieSpacing.sm))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)
                        ) {
                            currentProfile.interests.forEach { tag ->
                                Surface(
                                    shape = CircleShape,
                                    color = colors.surfaceContainer
                                ) {
                                    Text(
                                        text = tag,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.textPrimary,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Sticky Decision Bar (Sneh v2: Skip | Send a spark) cleanly above Dock
        if (isEligible && currentProfile != null) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(screenBackground.copy(alpha = 0.94f))
                    .padding(start = ZolieSpacing.lg, end = ZolieSpacing.lg, top = ZolieSpacing.sm, bottom = 104.dp),
                horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.md)
            ) {
                Surface(
                    shape = CircleShape,
                    color = colors.surfaceDefault,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .border(1.dp, colors.borderDefault, CircleShape)
                        .clip(CircleShape)
                        .clickable { triggerSwipeOff(false, currentProfile) }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.sneh_skip),
                            tint = colors.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.sneh_skip),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textPrimary
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = colors.brandAccent,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(CircleShape)
                        .clickable {
                            sparkTarget = currentProfile
                            sparkDraft = ""
                        }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(text = "✨", fontSize = 15.sp)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.sneh_send_spark),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White
                        )
                    }
                }
            }
        }
    }

    // Send Spark v2 Bottom Sheet
    val activeSpark = sparkTarget
    if (activeSpark != null) {
        val introSentTemplate = stringResource(R.string.sneh_intro_sent, activeSpark.name)
        ModalBottomSheet(
            onDismissRequest = { sparkTarget = null },
            containerColor = colors.surfaceDefault
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = ZolieSpacing.lg)
                    .padding(bottom = ZolieSpacing.xl)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(id = activeSpark.photoRes),
                        contentDescription = activeSpark.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                    )
                    Spacer(modifier = Modifier.width(ZolieSpacing.md))
                    Column {
                        Text(
                            text = stringResource(R.string.sneh_spark_title, activeSpark.name),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                        Text(
                            text = stringResource(R.string.sneh_spark_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(ZolieSpacing.md))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(ZolieRadius.md))
                        .background(colors.brandAccentContainer)
                        .padding(ZolieSpacing.md)
                ) {
                    Text(
                        text = activeSpark.promptQuestion.uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = colors.brandAccent
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = activeSpark.promptAnswer,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary
                    )
                }

                Spacer(modifier = Modifier.height(ZolieSpacing.md))

                OutlinedTextField(
                    value = sparkDraft,
                    onValueChange = { if (it.length <= 200) sparkDraft = it },
                    placeholder = { Text(stringResource(R.string.sneh_intro_hint, activeSpark.name)) },
                    minLines = 3,
                    maxLines = 4,
                    shape = RoundedCornerShape(ZolieRadius.lg),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.brandAccent,
                        unfocusedBorderColor = colors.borderDefault,
                        focusedContainerColor = colors.surfaceContainer,
                        unfocusedContainerColor = colors.surfaceContainer
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(ZolieSpacing.sm))

                LazyRow(horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
                    items(activeSpark.sparkIdeas) { idea ->
                        Surface(
                            shape = CircleShape,
                            color = colors.surfaceContainer,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { sparkDraft = idea }
                        ) {
                            Text(
                                text = idea,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = colors.textPrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(ZolieSpacing.md))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = colors.brandAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.sneh_spark_one_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }

                Spacer(modifier = Modifier.height(ZolieSpacing.lg))

                ZolieButton(
                    text = "✨ ${stringResource(R.string.sneh_spark_send_cta)}",
                    onClick = {
                        val match = demoStore.likeSnehProfile(
                            activeSpark.id,
                            introMessage = sparkDraft.trim().ifBlank { null }
                        )
                        sparkTarget = null
                        sparkDraft = ""
                        if (match != null) {
                            matchedProfile = match
                        } else {
                            onShowMessage(introSentTemplate)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    style = ZolieButtonStyle.Primary,
                    size = ZolieButtonSize.Pill
                )
            }
        }
    }

    // Spark Match v2 Full-Screen Celebration Dialog
    val celebrated = matchedProfile
    if (celebrated != null) {
        SparkMatchCelebrationDialog(
            me = me,
            matched = celebrated,
            onSendMessage = { msg ->
                val convId = demoStore.getOrCreateConversationForSnehMatch(celebrated)
                if (msg.isNotBlank()) demoStore.sendChatMessage(convId, msg)
                matchedProfile = null
                onOpenSnehChat(convId)
            },
            onDismiss = { matchedProfile = null }
        )
    }

    // Sneh Chats v2 Sheet
    if (showChatsSheet) {
        val snehConversations = demoState.conversations.filter { it.isSneh }
        ModalBottomSheet(
            onDismissRequest = { showChatsSheet = false },
            containerColor = colors.surfaceDefault
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = ZolieSpacing.lg)
                    .padding(bottom = ZolieSpacing.xxl)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.sneh_chats_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    if (demoState.snehIncoming.isNotEmpty()) {
                        Surface(
                            shape = CircleShape,
                            color = colors.brandAccentContainer,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    showChatsSheet = false
                                    showSparksSheet = true
                                }
                        ) {
                            Text(
                                text = "${stringResource(R.string.sneh_sparks_title)} (${demoState.snehIncoming.size})",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.brandAccent,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(ZolieSpacing.lg))

                if (demoState.snehMatches.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.sneh_new_sparks),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(ZolieSpacing.sm))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.md)) {
                        items(demoState.snehMatches, key = { it.id }) { match ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .width(76.dp)
                                    .clip(RoundedCornerShape(ZolieRadius.md))
                                    .clickable {
                                        val convId = demoStore.getOrCreateConversationForSnehMatch(match)
                                        showChatsSheet = false
                                        onOpenSnehChat(convId)
                                    }
                            ) {
                                Image(
                                    painter = painterResource(id = match.photoRes),
                                    contentDescription = match.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .width(76.dp)
                                        .height(96.dp)
                                        .clip(RoundedCornerShape(ZolieRadius.md))
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = match.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(ZolieSpacing.lg))
                }

                Text(
                    text = stringResource(R.string.sneh_conversations),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(ZolieSpacing.sm))
                if (snehConversations.isEmpty()) {
                    Text(
                        text = stringResource(R.string.sneh_matches_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(vertical = ZolieSpacing.lg)
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
                        snehConversations.forEach { conv ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(ZolieRadius.lg))
                                    .background(colors.surfaceContainer)
                                    .clickable {
                                        showChatsSheet = false
                                        onOpenSnehChat(conv.id)
                                    }
                                    .padding(ZolieSpacing.md),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (conv.avatarRes != null) {
                                    Image(
                                        painter = painterResource(id = conv.avatarRes),
                                        contentDescription = conv.peerName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                    )
                                } else {
                                    UserAvatarCircle(null, conv.peerName, size = 48.dp)
                                }
                                Spacer(modifier = Modifier.width(ZolieSpacing.md))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = conv.peerName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = conv.messages.lastOrNull()?.text.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(ZolieSpacing.lg))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(ZolieRadius.md))
                        .background(colors.surfaceContainer)
                        .padding(ZolieSpacing.md),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Shield,
                        contentDescription = null,
                        tint = colors.brandPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(ZolieSpacing.sm))
                    Text(
                        text = stringResource(R.string.sneh_safety_tip),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }
        }
    }

    // Sparks v2 Sheet (Who sparked you)
    if (showSparksSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSparksSheet = false },
            containerColor = colors.surfaceDefault
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = ZolieSpacing.lg)
                    .padding(bottom = ZolieSpacing.xxl)
            ) {
                Text(
                    text = stringResource(R.string.sneh_sparks_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary
                )
                Text(
                    text = stringResource(R.string.sneh_sparks_subtitle, demoState.snehIncoming.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(ZolieSpacing.lg))
                if (demoState.snehIncoming.isEmpty()) {
                    Text(
                        text = stringResource(R.string.sneh_likes_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(vertical = ZolieSpacing.xl)
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(ZolieSpacing.md)) {
                        demoState.snehIncoming.forEach { incoming ->
                            IncomingSparkRow(
                                incoming = incoming,
                                onPass = { demoStore.passSnehIncoming(incoming.id) },
                                onAccept = {
                                    val match = demoStore.acceptSnehIncoming(incoming.id)
                                    showSparksSheet = false
                                    if (match != null) matchedProfile = match
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    // Sneh Filters v2 Sheet
    if (showFiltersSheet) {
        ModalBottomSheet(
            onDismissRequest = { showFiltersSheet = false },
            containerColor = colors.surfaceDefault
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = ZolieSpacing.lg)
                    .padding(bottom = ZolieSpacing.xxl)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.a11y_filters),
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = {
                        showMeOption = "Everyone"
                        minAge = 20
                        maxAge = 30
                        maxDistanceKm = 15f
                        selectedProvince = "Phnom Penh"
                        verifiedOnly = false
                    }) {
                        Text(stringResource(R.string.sneh_filters_reset), color = colors.brandPrimary)
                    }
                }

                Spacer(modifier = Modifier.height(ZolieSpacing.md))
                Text(
                    text = stringResource(R.string.sneh_filters_show_me),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(ZolieSpacing.sm))
                Row(horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
                    listOf("Women", "Men", "Everyone").forEach { opt ->
                        val selected = showMeOption == opt
                        Surface(
                            shape = CircleShape,
                            color = if (selected) colors.brandPrimary else colors.surfaceContainer,
                            modifier = Modifier
                                .weight(1f)
                                .clip(CircleShape)
                                .clickable { showMeOption = opt }
                        ) {
                            Text(
                                text = opt,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = if (selected) colors.brandOnPrimary else colors.textSecondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 10.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(ZolieSpacing.lg))
                Text(
                    text = stringResource(R.string.sneh_filters_age, minAge, maxAge),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary
                )
                RangeSlider(
                    value = minAge.toFloat()..maxAge.toFloat(),
                    onValueChange = { range ->
                        minAge = range.start.toInt().coerceAtLeast(18)
                        maxAge = range.endInclusive.toInt().coerceAtLeast(minAge + 1)
                    },
                    valueRange = 18f..45f
                )

                Spacer(modifier = Modifier.height(ZolieSpacing.md))
                Text(
                    text = stringResource(R.string.sneh_filters_distance, maxDistanceKm.toInt()),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary
                )
                Slider(
                    value = maxDistanceKm,
                    onValueChange = { maxDistanceKm = it },
                    valueRange = 5f..50f
                )

                Spacer(modifier = Modifier.height(ZolieSpacing.md))
                Text(
                    text = stringResource(R.string.sneh_filters_province),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(ZolieSpacing.sm))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)
                ) {
                    listOf("Phnom Penh", "Siem Reap", "Kampot", "Battambang", "Sihanoukville").forEach { province ->
                        val selected = selectedProvince == province
                        Surface(
                            shape = CircleShape,
                            color = if (selected) colors.brandPrimaryContainer else colors.surfaceContainer,
                            modifier = Modifier
                                .border(
                                    1.dp,
                                    if (selected) colors.brandPrimary else colors.borderSubtle,
                                    CircleShape
                                )
                                .clip(CircleShape)
                                .clickable { selectedProvince = province }
                        ) {
                            Text(
                                text = province,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) colors.brandPrimary else colors.textPrimary,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(ZolieSpacing.lg))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Shield,
                        contentDescription = null,
                        tint = colors.brandPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(ZolieSpacing.md))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.sneh_filters_verified_only),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.textPrimary
                        )
                        Text(
                            text = stringResource(R.string.sneh_filters_verified_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                    Switch(checked = verifiedOnly, onCheckedChange = { verifiedOnly = it })
                }

                Spacer(modifier = Modifier.height(ZolieSpacing.xl))
                ZolieButton(
                    text = stringResource(R.string.sneh_filters_apply),
                    onClick = {
                        showFiltersSheet = false
                        onShowMessage(filtersSavedToast)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    style = ZolieButtonStyle.Primary,
                    size = ZolieButtonSize.Pill
                )
            }
        }
    }
}

@Composable
private fun SparkMatchCelebrationDialog(
    me: MeDto?,
    matched: DemoSnehProfile,
    onSendMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = ZolieTheme.colors
    var draft by rememberSaveable { mutableStateOf("") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.surfaceBackground)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = ZolieSpacing.xxl)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(vertical = ZolieSpacing.xl),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.weight(0.6f))

                // Overlapping Tilted Photo Cards + Heart Badge (Spark Match v2)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(250.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("✨", fontSize = 24.sp, modifier = Modifier.align(Alignment.TopStart).padding(16.dp))
                    Text("💜", fontSize = 22.sp, modifier = Modifier.align(Alignment.TopEnd).padding(20.dp))

                    Box(
                        modifier = Modifier
                            .graphicsLayer { translationX = -92f; rotationZ = -8f }
                            .size(width = 148.dp, height = 188.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(colors.brandPrimaryContainer)
                            .border(3.dp, colors.surfaceDefault, RoundedCornerShape(22.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        UserAvatarCircle(
                            avatarUrl = me?.avatarUrl,
                            displayName = me?.displayName ?: "You",
                            size = 84.dp
                        )
                    }

                    Box(
                        modifier = Modifier
                            .graphicsLayer { translationX = 92f; rotationZ = 8f }
                            .size(width = 148.dp, height = 188.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .border(3.dp, colors.surfaceDefault, RoundedCornerShape(22.dp))
                    ) {
                        Image(
                            painter = painterResource(id = matched.photoRes),
                            contentDescription = matched.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 8.dp)
                            .size(62.dp)
                            .clip(CircleShape)
                            .background(colors.brandAccent)
                            .border(4.dp, colors.surfaceBackground, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Favorite,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(ZolieSpacing.xl))

                Text(
                    text = stringResource(R.string.sneh_spark_match_title),
                    style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = colors.brandAccent
                )
                Spacer(modifier = Modifier.height(ZolieSpacing.xs))
                Text(
                    text = stringResource(R.string.sneh_spark_match_body, matched.name),
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.weight(1f))

                // Direct Inline Message Box (Spark Match v2)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)
                ) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        placeholder = { Text(stringResource(R.string.sneh_spark_say_nice)) },
                        singleLine = true,
                        shape = CircleShape,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.brandPrimary,
                            unfocusedBorderColor = colors.borderDefault,
                            focusedContainerColor = colors.surfaceContainer,
                            unfocusedContainerColor = colors.surfaceContainer
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { onSendMessage(draft) },
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(colors.brandPrimary)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Send,
                            contentDescription = stringResource(R.string.sneh_match_message),
                            tint = colors.brandOnPrimary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(ZolieSpacing.md))

                TextButton(onClick = onDismiss) {
                    Text(
                        text = stringResource(R.string.sneh_spark_keep_looking),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.textSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun SnehDoneView(
    incomingCount: Int,
    onSeeSparks: () -> Unit,
    onEditFilters: () -> Unit,
    onRefreshDemo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    var secondsLeft by remember { mutableIntStateOf(14 * 3600 + 22 * 60 + 5) }

    LaunchedEffect(Unit) {
        while (secondsLeft > 0) {
            delay(1000L)
            secondsLeft -= 1
        }
    }

    val hrs = secondsLeft / 3600
    val min = (secondsLeft % 3600) / 60
    val sec = secondsLeft % 60

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = ZolieSpacing.xxl)
            .padding(top = ZolieSpacing.xl, bottom = 120.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Fanned Cards Illustration (Sneh Done v2)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(170.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .graphicsLayer { translationX = -48f; rotationZ = -10f }
                    .size(width = 104.dp, height = 140.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(colors.surfaceContainer)
                    .border(1.dp, colors.borderDefault, RoundedCornerShape(18.dp))
            )
            Box(
                modifier = Modifier
                    .graphicsLayer { translationX = 48f; rotationZ = 10f }
                    .size(width = 104.dp, height = 140.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(colors.brandAccentContainer)
                    .border(1.dp, colors.borderDefault, RoundedCornerShape(18.dp))
            )
            Box(
                modifier = Modifier
                    .size(width = 112.dp, height = 148.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(colors.surfaceDefault)
                    .border(1.dp, colors.borderDefault, RoundedCornerShape(18.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text("✨", fontSize = 36.sp)
            }
        }

        Spacer(modifier = Modifier.height(ZolieSpacing.lg))

        Text(
            text = stringResource(R.string.sneh_done_title),
            style = MaterialTheme.typography.headlineSmall,
            color = colors.textPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(ZolieSpacing.xs))
        Text(
            text = stringResource(R.string.sneh_done_body),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(ZolieSpacing.lg))

        Row(horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
            CountdownBox(value = "%02d".format(hrs), unit = "hrs")
            CountdownBox(value = "%02d".format(min), unit = "min")
            CountdownBox(value = "%02d".format(sec), unit = "sec")
        }

        Spacer(modifier = Modifier.height(ZolieSpacing.xl))

        ZolieButton(
            text = stringResource(R.string.sneh_see_who_sparked, incomingCount),
            onClick = onSeeSparks,
            modifier = Modifier.fillMaxWidth(),
            style = ZolieButtonStyle.Primary,
            size = ZolieButtonSize.Pill
        )
        Spacer(modifier = Modifier.height(ZolieSpacing.sm))
        ZolieButton(
            text = stringResource(R.string.sneh_edit_filters),
            onClick = onEditFilters,
            modifier = Modifier.fillMaxWidth(),
            style = ZolieButtonStyle.Tonal,
            size = ZolieButtonSize.Pill
        )
        Spacer(modifier = Modifier.height(ZolieSpacing.xs))
        TextButton(onClick = onRefreshDemo) {
            Text(stringResource(R.string.sneh_reset_stack), color = colors.brandPrimary)
        }
    }
}

@Composable
private fun CountdownBox(value: String, unit: String) {
    val colors = ZolieTheme.colors
    Column(
        modifier = Modifier
            .width(64.dp)
            .clip(RoundedCornerShape(ZolieRadius.md))
            .background(colors.surfaceDefault)
            .border(1.dp, colors.borderSubtle, RoundedCornerShape(ZolieRadius.md))
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = colors.textPrimary
        )
        Text(
            text = unit,
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary
        )
    }
}

@Composable
private fun IncomingSparkRow(
    incoming: DemoSnehIncoming,
    onPass: () -> Unit,
    onAccept: () -> Unit
) {
    val colors = ZolieTheme.colors
    val p = incoming.profile
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ZolieRadius.lg))
            .background(colors.surfaceContainer)
            .border(1.dp, colors.borderSubtle, RoundedCornerShape(ZolieRadius.lg))
            .padding(ZolieSpacing.md)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(id = p.photoRes),
                contentDescription = p.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(ZolieRadius.md))
            )
            Spacer(modifier = Modifier.width(ZolieSpacing.md))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${p.name}, ${p.age}",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary
                )
                Text(
                    text = "${p.occupation} · ${p.city} · ${incoming.timeAgo}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        }
        if (!incoming.introMessage.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(ZolieSpacing.sm))
            Text(
                text = "“${incoming.introMessage}”",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(ZolieRadius.md))
                    .background(colors.brandAccentContainer)
                    .padding(ZolieSpacing.sm)
            )
        }
        Spacer(modifier = Modifier.height(ZolieSpacing.md))
        Row(horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
            ZolieButton(
                text = stringResource(R.string.sneh_skip),
                onClick = onPass,
                style = ZolieButtonStyle.Tonal,
                size = ZolieButtonSize.Small,
                modifier = Modifier.weight(1f)
            )
            ZolieButton(
                text = stringResource(R.string.sneh_like),
                onClick = onAccept,
                style = ZolieButtonStyle.Primary,
                size = ZolieButtonSize.Small,
                modifier = Modifier.weight(1f)
            )
        }
    }
}