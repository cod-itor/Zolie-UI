package com.zolie.app.feature.stories

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.PersonAddAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.UserAvatarCircle
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.dto.MeDto
import com.zolie.app.core.network.dto.StoryRingDto
import com.zolie.app.core.ui.UiState
import com.zolie.app.core.ui.callingName
import com.zolie.app.core.ui.dataOrNull
import com.zolie.app.feature.feed.FeedEnv
import com.zolie.app.feature.feed.FeedRoute
import com.zolie.app.feature.feed.InlineRetry
import com.zolie.app.feature.feed.SkeletonBox
import com.zolie.app.feature.feed.skeletonPulse

@Composable
fun StoryStrip(viewModel: StoryRingsViewModel, me: MeDto, env: FeedEnv, onFindFriends: (() -> Unit)? = null) {
    val state = viewModel.state
    val rings = state.dataOrNull().orEmpty()
    val mine = rings.firstOrNull { it.user.id == me.id }
    val others = rings.filterNot { it.user.id == me.id }

    fun play(userId: String) = env.open(FeedRoute.Stories(rings.map { it.user.id }, userId))

    Column {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
            item(key = "mine") {
                OwnRing(
                    me = me,
                    ring = mine,
                    onOpen = { if (mine != null) play(me.id) else env.open(FeedRoute.CreateStory) },
                    onAdd = { env.open(FeedRoute.CreateStory) }
                )
            }
            if (state is UiState.Loading) {
                items(4, key = { "skeleton:$it" }) {
                    Column(Modifier.width(76.dp).skeletonPulse(), horizontalAlignment = Alignment.CenterHorizontally) {
                        SkeletonBox(Modifier.size(68.dp), 34.dp)
                        Spacer(Modifier.height(8.dp))
                        SkeletonBox(Modifier.width(48.dp).height(10.dp))
                    }
                }
            }
            items(others, key = { it.user.id }) { ring ->
                val status = stringResource(
                    if (ring.hasUnseen) R.string.feed_a11y_story_new else R.string.feed_a11y_story_seen,
                    ring.user.displayName
                )
                RingItem(
                    ring = ring,
                    label = callingName(ring.user.displayName),
                    description = status,
                    modifier = Modifier.animateItem(),
                    onClick = { play(ring.user.id) }
                )
            }
            if (onFindFriends != null && state is UiState.Content && others.size < FEW_RINGS) {
                item(key = "find-friends") { FindFriendsBubble(onFindFriends, Modifier.animateItem()) }
            }
        }
        if (state is UiState.Error) InlineRetry(state.error, viewModel::load)
    }
}

@Composable
private fun ringBrush(ring: StoryRingDto): Brush {
    val colors = ZolieTheme.colors
    return when {
        !ring.hasUnseen -> SolidColor(colors.borderDefault)
        ring.isCloseFriends -> SolidColor(colors.statusSuccess)
        else -> Brush.linearGradient(listOf(colors.brandAccent, colors.brandPrimary))
    }
}

@Composable
private fun RingItem(ring: StoryRingDto, label: String, description: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = ZolieTheme.colors
    Column(
        modifier = modifier
            .width(76.dp)
            .clip(RoundedCornerShape(ZolieRadius.md))
            .clickable(onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                onClick { onClick(); true }
            }
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(68.dp).border(if (ring.hasUnseen) 3.dp else 1.5.dp, ringBrush(ring), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            UserAvatarCircle(avatarUrl = ring.user.avatarUrl, displayName = ring.user.displayName, size = 58.dp)
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (ring.hasUnseen) FontWeight.SemiBold else FontWeight.Normal),
            color = if (ring.hasUnseen) colors.textPrimary else colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun OwnRing(me: MeDto, ring: StoryRingDto?, onOpen: () -> Unit, onAdd: () -> Unit) {
    val colors = ZolieTheme.colors
    Column(Modifier.width(76.dp).padding(vertical = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(68.dp)) {
            Box(
                modifier = Modifier
                    .size(68.dp)
                    .clip(CircleShape)
                    .border(
                        width = if (ring != null) 3.dp else 1.dp,
                        brush = if (ring != null) Brush.linearGradient(listOf(colors.brandAccent, colors.brandPrimary))
                        else SolidColor(colors.borderDefault),
                        shape = CircleShape
                    )
                    .clickable(
                        onClickLabel = stringResource(if (ring != null) R.string.feed_story_yours else R.string.feed_story_add),
                        role = Role.Button,
                        onClick = onOpen
                    ),
                contentAlignment = Alignment.Center
            ) { UserAvatarCircle(avatarUrl = me.avatarUrl, displayName = me.displayName, size = 58.dp) }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(colors.brandPrimary)
                    .border(2.dp, colors.surfaceDefault, CircleShape)
                    .clickable(role = Role.Button, onClick = onAdd),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Add, stringResource(R.string.feed_story_add), tint = colors.brandOnPrimary, modifier = Modifier.size(15.dp))
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.feed_story_yours),
            style = MaterialTheme.typography.labelSmall,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private const val FEW_RINGS = 3

@Composable
private fun FindFriendsBubble(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = ZolieTheme.colors
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .width(76.dp)
            .clip(RoundedCornerShape(ZolieRadius.md))
            .clickable(role = Role.Button, onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(68.dp)
                .drawBehind {
                    val stroke = 1.5.dp.toPx()
                    drawCircle(
                        color = colors.brandPrimary.copy(alpha = 0.55f),
                        radius = size.minDimension / 2 - stroke,
                        style = Stroke(width = stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())))
                    )
                }
        ) {
            Icon(Icons.Outlined.PersonAddAlt, contentDescription = null, tint = colors.brandPrimary, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.home_find_friends),
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
