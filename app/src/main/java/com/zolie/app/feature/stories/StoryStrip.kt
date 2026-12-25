package com.zolie.app.feature.stories

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.UserAvatarCircle
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.dto.MeDto
import com.zolie.app.core.network.dto.StoryRingDto
import com.zolie.app.core.perf.rememberLiteMode
import com.zolie.app.core.ui.UiState
import com.zolie.app.core.ui.callingName
import com.zolie.app.core.ui.dataOrNull
import com.zolie.app.feature.feed.FeedBackgrounds
import com.zolie.app.feature.feed.FeedEnv
import com.zolie.app.feature.feed.FeedRoute
import com.zolie.app.feature.feed.InlineRetry
import com.zolie.app.feature.feed.SkeletonBox
import com.zolie.app.feature.feed.skeletonPulse
import com.zolie.app.feature.home.RelativeTimeFormatter

private val CARD_WIDTH = 110.dp
private val CARD_HEIGHT = 180.dp
private val CARD_RADIUS = 22.dp
private val CARD_SHAPE = RoundedCornerShape(CARD_RADIUS)
private val BOTTOM_SHADE = Brush.verticalGradient(0f to Color.Transparent, 0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.7f))
private val TOP_SHADE = Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.28f), 0.3f to Color.Transparent)

/** What a story card shows, decided without Compose so it can be tested. */
enum class StoryCardLook { PICTURE, TEXT, AVATAR }

object StoryCardRules {
    fun look(ring: StoryRingDto): StoryCardLook {
        val preview = ring.preview ?: return StoryCardLook.AVATAR
        return when {
            !preview.thumbnailUrl.isNullOrBlank() -> StoryCardLook.PICTURE
            preview.kind == "text" && !preview.text.isNullOrBlank() -> StoryCardLook.TEXT
            else -> StoryCardLook.AVATAR
        }
    }

    enum class Ring { UNSEEN, CLOSE_FRIENDS, SEEN }

    fun ring(ring: StoryRingDto): Ring = when {
        !ring.hasUnseen -> Ring.SEEN
        ring.isCloseFriends -> Ring.CLOSE_FRIENDS
        else -> Ring.UNSEEN
    }
}

/** Stories on Home as tall cards: yours first to add one, then everyone else's, unseen first. */
@Composable
fun StoryStrip(
    viewModel: StoryRingsViewModel,
    me: MeDto,
    env: FeedEnv,
    onFindFriends: (() -> Unit)? = null,
    edgePadding: Dp = 0.dp
) {
    val colors = ZolieTheme.colors
    val state = viewModel.state
    val rings = state.dataOrNull().orEmpty()
    val mine = rings.firstOrNull { it.user.id == me.id }
    val others = rings.filterNot { it.user.id == me.id }

    fun play(userId: String) = env.open(FeedRoute.Stories(rings.map { it.user.id }, userId))

    Column {
        Row(
            Modifier.fillMaxWidth().padding(start = edgePadding, end = (edgePadding - 10.dp).coerceAtLeast(0.dp)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                stringResource(R.string.home_stories_title),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary,
                modifier = Modifier.weight(1f).semantics { heading() }
            )
            if (rings.isNotEmpty()) {
                Text(
                    stringResource(R.string.home_moments_see_all),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.brandPrimary,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(role = Role.Button) { play((others.firstOrNull() ?: rings.first()).user.id) }
                        .padding(horizontal = 10.dp, vertical = 12.dp)
                )
            }
        }
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            contentPadding = PaddingValues(horizontal = edgePadding)
        ) {
            item(key = "mine", contentType = "mine") {
                OwnCard(
                    me = me,
                    hasStory = mine != null,
                    onOpen = { if (mine != null) play(me.id) else env.open(FeedRoute.CreateStory) },
                    onAdd = { env.open(FeedRoute.CreateStory) }
                )
            }
            if (state is UiState.Loading) {
                items(3, key = { "skeleton:$it" }, contentType = { "skeleton" }) {
                    SkeletonBox(Modifier.size(CARD_WIDTH, CARD_HEIGHT).skeletonPulse(), CARD_RADIUS)
                }
            }
            items(others, key = { it.user.id }, contentType = { "story" }) { ring ->
                StoryCard(ring, Modifier.animateItem()) { play(ring.user.id) }
            }
            if (onFindFriends != null && state is UiState.Content && others.size < FEW_RINGS) {
                item(key = "find-friends", contentType = "find") { FindFriendsCard(onFindFriends, Modifier.animateItem()) }
            }
        }
        if (state is UiState.Error) InlineRetry(state.error, viewModel::load)
    }
}

@Composable
private fun StoryCard(ring: StoryRingDto, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    val preview = ring.preview
    val look = StoryCardRules.look(ring)
    val name = callingName(ring.user.displayName).ifBlank { ring.user.username }
    val age = preview?.createdAt?.let { RelativeTimeFormatter.format(context, it) }.orEmpty()
    val description = stringResource(if (ring.hasUnseen) R.string.feed_a11y_story_new else R.string.feed_a11y_story_seen, ring.user.displayName)
    val ringBrush = when (StoryCardRules.ring(ring)) {
        StoryCardRules.Ring.UNSEEN -> Brush.linearGradient(listOf(colors.brandAccent, colors.brandPrimary))
        StoryCardRules.Ring.CLOSE_FRIENDS -> SolidColor(colors.statusSuccess)
        StoryCardRules.Ring.SEEN -> SolidColor(if (look == StoryCardLook.AVATAR) colors.borderDefault else Color.White.copy(alpha = 0.45f))
    }
    val onPicture = look != StoryCardLook.AVATAR
    Box(
        modifier
            .size(CARD_WIDTH, CARD_HEIGHT)
            .clip(CARD_SHAPE)
            .then(
                when (look) {
                    StoryCardLook.TEXT -> Modifier.background(FeedBackgrounds.brush(preview?.textBackground))
                    else -> Modifier.background(colors.surfaceContainer)
                }
            )
            .clickable(onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                onClick { onClick(); true }
            }
    ) {
        when (look) {
            StoryCardLook.PICTURE -> AsyncImage(
                model = rememberCardImage(preview?.thumbnailUrl),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            StoryCardLook.TEXT -> Text(
                preview?.text.orEmpty(),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 10.dp)
            )
            StoryCardLook.AVATAR -> UserAvatarCircle(
                avatarUrl = ring.user.avatarUrl,
                displayName = ring.user.displayName,
                size = 64.dp,
                modifier = Modifier.align(Alignment.Center).padding(bottom = 18.dp)
            )
        }
        if (onPicture) {
            Box(Modifier.fillMaxSize().background(TOP_SHADE))
            Box(Modifier.fillMaxSize().background(BOTTOM_SHADE))
        }
        Box(
            Modifier
                .padding(8.dp)
                .size(38.dp)
                .border(if (ring.hasUnseen) 2.5.dp else 1.dp, ringBrush, CircleShape)
                .padding(3.dp)
        ) {
            UserAvatarCircle(avatarUrl = ring.user.avatarUrl, displayName = ring.user.displayName, size = 32.dp)
        }
        Column(Modifier.align(Alignment.BottomStart).padding(start = 9.dp, end = 9.dp, bottom = 9.dp)) {
            Text(
                name,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = if (onPicture) Color.White else colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (age.isNotEmpty()) {
                Text(
                    age,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (onPicture) Color.White.copy(alpha = 0.85f) else colors.textSecondary,
                    maxLines = 1
                )
            }
        }
    }
}

/** Decoded at card size; smaller and in RGB565 in Lite mode. */
@Composable
private fun rememberCardImage(url: String?): ImageRequest {
    val context = LocalContext.current
    val lite = rememberLiteMode()
    val density = LocalDensity.current
    val scale = if (lite) 0.6f else 1f
    val width = with(density) { (CARD_WIDTH.toPx() * scale).toInt() }
    val height = with(density) { (CARD_HEIGHT.toPx() * scale).toInt() }
    return remember(url, lite, width, height) {
        ImageRequest.Builder(context)
            .data(url)
            .size(width, height)
            .apply { if (lite) bitmapConfig(Bitmap.Config.RGB_565) }
            .build()
    }
}

@Composable
private fun OwnCard(me: MeDto, hasStory: Boolean, onOpen: () -> Unit, onAdd: () -> Unit) {
    val colors = ZolieTheme.colors
    val label = stringResource(if (hasStory) R.string.feed_story_yours else R.string.feed_story_add)
    Column(
        Modifier
            .size(CARD_WIDTH, CARD_HEIGHT)
            .clip(CARD_SHAPE)
            .background(colors.surfaceContainer)
            .clickable(onClickLabel = label, role = Role.Button, onClick = onOpen)
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(Modifier.size(72.dp)) {
            UserAvatarCircle(avatarUrl = me.avatarUrl, displayName = me.displayName, size = 72.dp)
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(colors.brandAccent, colors.brandPrimary)))
                    .border(2.dp, colors.surfaceContainer, CircleShape)
                    .clickable(onClickLabel = stringResource(R.string.feed_story_add), role = Role.Button, onClick = onAdd),
                contentAlignment = Alignment.Center
            ) {
                Icon(ZolieIcons.Add, contentDescription = stringResource(R.string.feed_story_add), tint = Color.White, modifier = Modifier.size(15.dp))
            }
        }
        Spacer(Modifier.height(ZolieSpacing.md))
        Text(
            label,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = colors.textPrimary,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private const val FEW_RINGS = 3

@Composable
private fun FindFriendsCard(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = ZolieTheme.colors
    Column(
        modifier
            .size(CARD_WIDTH, CARD_HEIGHT)
            .clip(CARD_SHAPE)
            .border(1.dp, colors.borderSubtle, CARD_SHAPE)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            Modifier.size(56.dp).clip(CircleShape).background(colors.brandPrimary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(ZolieIcons.PersonAdd, contentDescription = null, tint = colors.brandPrimary, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.height(ZolieSpacing.md))
        Text(
            stringResource(R.string.home_find_friends),
            style = MaterialTheme.typography.labelLarge,
            color = colors.textPrimary,
            textAlign = TextAlign.Center,
            maxLines = 2
        )
    }
}
