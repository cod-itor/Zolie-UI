package com.zolie.app.feature.sneh

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zolie.app.R
import com.zolie.app.core.demo.DemoContentStore
import com.zolie.app.core.demo.DemoSnehProfile
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonSize
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.components.ZolieEmptyState
import com.zolie.app.core.designsystem.components.ZolieHeaderIconButton
import com.zolie.app.core.designsystem.components.ZolieTextField
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.dto.MeDto

private enum class SnehTab { DISCOVER, LIKES, MATCHES }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SnehPlaceholderScreen(
    me: MeDto?,
    demoStore: DemoContentStore,
    onRequireAuth: () -> Unit,
    onOpenSnehChat: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    val screenBackground = if (colors.isDark) colors.surfaceBackground else colors.surfaceContainerTint
    val isEligible = me?.dating?.eligible == true
    val demoState by demoStore.state.collectAsStateWithLifecycle()

    var activeTab by rememberSaveable { mutableStateOf(SnehTab.DISCOVER) }
    var matchedProfile by remember { mutableStateOf<DemoSnehProfile?>(null) }
    var introTarget by remember { mutableStateOf<DemoSnehProfile?>(null) }
    var introDraft by rememberSaveable { mutableStateOf("") }
    var showFiltersSheet by rememberSaveable { mutableStateOf(false) }
    var maxDistanceKm by rememberSaveable { mutableFloatStateOf(25f) }
    var maxAge by rememberSaveable { mutableFloatStateOf(30f) }

    val filtersSavedToast = stringResource(R.string.sneh_filters_saved)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(screenBackground)
            .statusBarsPadding()
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.tab_sneh),
                style = MaterialTheme.typography.headlineSmall,
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.width(ZolieSpacing.sm))
            val isLocked = me != null && !me.dating.eligible
            Surface(
                shape = CircleShape,
                color = if (isLocked) colors.surfaceContainer else colors.brandAccentContainer
            ) {
                Text(
                    text = stringResource(
                        if (isEligible) R.string.sneh_eligible_badge else R.string.sneh_under18_badge
                    ),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (isLocked) colors.textSecondary else colors.brandAccent,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            if (isEligible) {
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
                        iconTint = colors.brandAccent,
                        title = stringResource(R.string.sneh_guest_title),
                        subtitle = stringResource(R.string.sneh_guest_body),
                        actionLabel = stringResource(R.string.welcome_log_in),
                        onAction = onRequireAuth
                    )
                } else {
                    ZolieEmptyState(
                        icon = Icons.Outlined.Lock,
                        iconTint = colors.textSecondary,
                        title = stringResource(R.string.sneh_under18_title),
                        subtitle = stringResource(R.string.sneh_under18_body)
                    )
                }
            }
            return
        }

        // Working Filter Bar (18+ Eligible)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ZolieSpacing.lg)
                .clip(CircleShape)
                .background(colors.surfaceDefault)
                .border(1.dp, colors.borderSubtle, CircleShape)
                .padding(ZolieSpacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SnehTabPill(
                label = stringResource(R.string.sneh_tab_discover),
                selected = activeTab == SnehTab.DISCOVER,
                onClick = { activeTab = SnehTab.DISCOVER },
                modifier = Modifier.weight(1f)
            )
            SnehTabPill(
                label = "${stringResource(R.string.sneh_tab_likes)} (${demoState.snehIncoming.size})",
                selected = activeTab == SnehTab.LIKES,
                onClick = { activeTab = SnehTab.LIKES },
                modifier = Modifier.weight(1f)
            )
            SnehTabPill(
                label = "${stringResource(R.string.sneh_tab_matches)} (${demoState.snehMatches.size})",
                selected = activeTab == SnehTab.MATCHES,
                onClick = { activeTab = SnehTab.MATCHES },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(ZolieSpacing.md))

        when (activeTab) {
            SnehTab.DISCOVER -> {
                val filteredDeck = demoState.snehProfiles.filter {
                    it.distanceKm <= maxDistanceKm.toInt() && it.age <= maxAge.toInt()
                }
                val topProfile = filteredDeck.firstOrNull()
                if (topProfile == null) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(bottom = 110.dp)
                    ) {
                        ZolieEmptyState(
                            icon = Icons.Outlined.FavoriteBorder,
                            iconTint = colors.brandAccent,
                            title = stringResource(R.string.sneh_caught_up_title),
                            subtitle = stringResource(R.string.sneh_caught_up_body),
                            actionLabel = stringResource(R.string.sneh_reset_stack),
                            onAction = {
                                maxDistanceKm = 50f
                                maxAge = 40f
                                demoStore.resetSnehDeck()
                            }
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = ZolieSpacing.lg)
                            .padding(bottom = 124.dp)
                    ) {
                        SnehDiscoveryCard(
                            profile = topProfile,
                            onPass = { demoStore.passSnehProfile(topProfile.id) },
                            onIntro = {
                                introDraft = ""
                                introTarget = topProfile
                            },
                            onLike = {
                                val match = demoStore.likeSnehProfile(topProfile.id)
                                if (match != null) {
                                    matchedProfile = match
                                }
                            }
                        )
                    }
                }
            }

            SnehTab.LIKES -> {
                if (demoState.snehIncoming.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(bottom = 110.dp)
                    ) {
                        ZolieEmptyState(
                            icon = Icons.Outlined.FavoriteBorder,
                            iconTint = colors.brandAccent,
                            title = stringResource(R.string.sneh_likes_empty),
                            subtitle = ""
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(
                            start = ZolieSpacing.lg,
                            end = ZolieSpacing.lg,
                            bottom = 120.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(ZolieSpacing.md)
                    ) {
                        items(demoState.snehIncoming, key = { it.id }) { incoming ->
                            val p = incoming.profile
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(ZolieRadius.xl))
                                    .background(colors.surfaceDefault)
                                    .border(1.dp, colors.borderSubtle, RoundedCornerShape(ZolieRadius.xl))
                                    .padding(ZolieSpacing.md)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Image(
                                        painter = painterResource(id = p.photoRes),
                                        contentDescription = p.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(56.dp)
                                            .clip(CircleShape)
                                    )
                                    Spacer(modifier = Modifier.width(ZolieSpacing.md))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${p.name}, ${p.age}",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = colors.textPrimary
                                        )
                                        Text(
                                            text = "${p.occupation} · ${p.city}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary
                                        )
                                    }
                                    Text(
                                        text = incoming.timeAgo,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textTertiary
                                    )
                                }
                                if (!incoming.introMessage.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(ZolieSpacing.md))
                                    Surface(
                                        shape = RoundedCornerShape(ZolieRadius.md),
                                        color = colors.brandAccentContainer
                                    ) {
                                        Text(
                                            text = "“${incoming.introMessage}”",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.textPrimary,
                                            modifier = Modifier.padding(ZolieSpacing.md)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(ZolieSpacing.md))
                                Row(horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
                                    ZolieButton(
                                        text = stringResource(R.string.sneh_pass),
                                        onClick = { demoStore.passSnehIncoming(incoming.id) },
                                        style = ZolieButtonStyle.Outline,
                                        size = ZolieButtonSize.Small,
                                        modifier = Modifier.weight(1f)
                                    )
                                    ZolieButton(
                                        text = stringResource(R.string.sneh_like),
                                        onClick = {
                                            val matched = demoStore.acceptSnehIncoming(incoming.id)
                                            if (matched != null) matchedProfile = matched
                                        },
                                        style = ZolieButtonStyle.Primary,
                                        size = ZolieButtonSize.Small,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            SnehTab.MATCHES -> {
                if (demoState.snehMatches.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(bottom = 110.dp)
                    ) {
                        ZolieEmptyState(
                            icon = Icons.Outlined.ChatBubbleOutline,
                            iconTint = colors.brandAccent,
                            title = stringResource(R.string.sneh_matches_empty),
                            subtitle = ""
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(
                            start = ZolieSpacing.lg,
                            end = ZolieSpacing.lg,
                            bottom = 120.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)
                    ) {
                        items(demoState.snehMatches, key = { it.id }) { match ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(ZolieRadius.lg))
                                    .background(colors.surfaceDefault)
                                    .border(1.dp, colors.borderSubtle, RoundedCornerShape(ZolieRadius.lg))
                                    .clickable {
                                        val convId = demoStore.getOrCreateConversationForSnehMatch(match)
                                        onOpenSnehChat(convId)
                                    }
                                    .padding(ZolieSpacing.md),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Image(
                                    painter = painterResource(id = match.photoRes),
                                    contentDescription = match.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                )
                                Spacer(modifier = Modifier.width(ZolieSpacing.md))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${match.name}, ${match.age}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = "${match.city} · ${match.occupation}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Outlined.ChatBubbleOutline,
                                    contentDescription = stringResource(R.string.sneh_match_message),
                                    tint = colors.brandAccent
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // One-Time Intro Message ("Spark") Dialog
    val pendingIntro = introTarget
    if (pendingIntro != null) {
        val introSentFmt = stringResource(R.string.sneh_intro_sent, pendingIntro.name)
        AlertDialog(
            onDismissRequest = { introTarget = null },
            containerColor = colors.surfaceDefault,
            title = {
                Text(
                    text = stringResource(R.string.sneh_intro_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
            },
            text = {
                ZolieTextField(
                    value = introDraft,
                    onValueChange = { if (it.length <= 160) introDraft = it },
                    placeholder = stringResource(R.string.sneh_intro_hint, pendingIntro.name),
                    singleLine = false,
                    maxLines = 3
                )
            },
            confirmButton = {
                TextButton(
                    enabled = introDraft.isNotBlank(),
                    onClick = {
                        val match = demoStore.likeSnehProfile(pendingIntro.id, introMessage = introDraft)
                        introTarget = null
                        if (match != null) {
                            matchedProfile = match
                        } else {
                            onShowMessage(introSentFmt)
                        }
                    }
                ) {
                    Text(stringResource(R.string.comments_send), color = colors.brandPrimary)
                }
            },
            dismissButton = {
                TextButton(onClick = { introTarget = null }) {
                    Text(stringResource(R.string.action_cancel), color = colors.textSecondary)
                }
            }
        )
    }

    // Mutual Match Celebration Dialog
    val celebrated = matchedProfile
    if (celebrated != null) {
        AlertDialog(
            onDismissRequest = { matchedProfile = null },
            containerColor = colors.surfaceDefault,
            title = {
                Text(
                    text = stringResource(R.string.sneh_match_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.brandAccent
                )
            },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = painterResource(id = celebrated.photoRes),
                        contentDescription = celebrated.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(96.dp)
                            .clip(CircleShape)
                            .border(3.dp, colors.brandAccent, CircleShape)
                    )
                    Spacer(modifier = Modifier.height(ZolieSpacing.md))
                    Text(
                        text = stringResource(R.string.sneh_match_body, celebrated.name),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(ZolieSpacing.lg))
                    ZolieButton(
                        text = stringResource(R.string.sneh_match_message),
                        onClick = {
                            val convId = demoStore.getOrCreateConversationForSnehMatch(celebrated)
                            matchedProfile = null
                            onOpenSnehChat(convId)
                        },
                        style = ZolieButtonStyle.Primary,
                        size = ZolieButtonSize.Pill,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(ZolieSpacing.xs))
                    TextButton(
                        onClick = { matchedProfile = null },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.sneh_match_keep_browsing), color = colors.textSecondary)
                    }
                }
            },
            confirmButton = {}
        )
    }

    // Dating Preferences Sheet
    if (showFiltersSheet) {
        ModalBottomSheet(
            onDismissRequest = { showFiltersSheet = false },
            containerColor = colors.surfaceDefault
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = ZolieSpacing.xxl, vertical = ZolieSpacing.md)
            ) {
                Text(
                    text = stringResource(R.string.sneh_filters_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(ZolieSpacing.xl))
                Text(
                    text = stringResource(R.string.sneh_filters_age, 18, maxAge.toInt()),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary
                )
                Slider(
                    value = maxAge,
                    onValueChange = { maxAge = it },
                    valueRange = 20f..45f,
                    colors = SliderDefaults.colors(
                        thumbColor = colors.brandAccent,
                        activeTrackColor = colors.brandAccent
                    )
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
                    valueRange = 5f..50f,
                    colors = SliderDefaults.colors(
                        thumbColor = colors.brandAccent,
                        activeTrackColor = colors.brandAccent
                    )
                )
                Spacer(modifier = Modifier.height(ZolieSpacing.xl))
                ZolieButton(
                    text = stringResource(R.string.action_save),
                    onClick = {
                        showFiltersSheet = false
                        onShowMessage(filtersSavedToast)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    style = ZolieButtonStyle.Primary,
                    size = ZolieButtonSize.Pill
                )
                Spacer(modifier = Modifier.height(ZolieSpacing.lg))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SnehDiscoveryCard(
    profile: DemoSnehProfile,
    onPass: () -> Unit,
    onIntro: () -> Unit,
    onLike: () -> Unit
) {
    val colors = ZolieTheme.colors
    val cardShape = RoundedCornerShape(ZolieRadius.xl)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(colors.surfaceDefault)
            .border(1.dp, colors.borderSubtle, cardShape)
            .padding(ZolieSpacing.md)
    ) {
        // Photo Hero
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(4f / 3.1f)
                .clip(RoundedCornerShape(18.dp))
                .background(colors.surfaceContainer)
        ) {
            Image(
                painter = painterResource(id = profile.photoRes),
                contentDescription = profile.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Surface(
                shape = RoundedCornerShape(ZolieRadius.md),
                color = Color.Black.copy(alpha = 0.6f),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(ZolieSpacing.md)
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Text(
                        text = "${profile.name}, ${profile.age}",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.LocationOn,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = "${profile.city} · ${stringResource(R.string.sneh_km_away, profile.distanceKm)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.9f)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(ZolieSpacing.md))

        // Occupation & Bio
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Outlined.WorkOutline,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = profile.occupation,
                style = MaterialTheme.typography.labelLarge,
                color = colors.textSecondary
            )
        }

        Spacer(modifier = Modifier.height(ZolieSpacing.sm))
        Text(
            text = profile.bio,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary
        )

        Spacer(modifier = Modifier.height(ZolieSpacing.md))

        // Prompt Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(ZolieRadius.md))
                .background(colors.brandAccentContainer)
                .padding(ZolieSpacing.md)
        ) {
            Text(
                text = profile.promptQuestion,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = colors.brandAccent
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = profile.promptAnswer,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary
            )
        }

        Spacer(modifier = Modifier.height(ZolieSpacing.md))

        // Interest Chips
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)
        ) {
            profile.interests.forEach { tag ->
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

        Spacer(modifier = Modifier.height(ZolieSpacing.lg))

        // Action Bar: Pass / One-Time Intro / Like
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceContainer)
                    .border(1.dp, colors.borderDefault, CircleShape)
                    .clickable(onClick = onPass),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.sneh_pass),
                    tint = colors.textSecondary,
                    modifier = Modifier.size(26.dp)
                )
            }
            ZolieButton(
                text = stringResource(R.string.sneh_intro_cta),
                onClick = onIntro,
                style = ZolieButtonStyle.Tonal,
                size = ZolieButtonSize.Pill,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(colors.brandAccent)
                    .clickable(onClick = onLike),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Favorite,
                    contentDescription = stringResource(R.string.sneh_like),
                    tint = colors.brandOnPrimary,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    }
}

@Composable
private fun SnehTabPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(if (selected) colors.brandAccent else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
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