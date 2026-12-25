package com.zolie.app.feature.people

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.UserAvatarCircle
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.KantumruyProFontFamily
import com.zolie.app.core.designsystem.theme.Purple200
import com.zolie.app.core.designsystem.theme.Purple900
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.dto.MeDto
import com.zolie.app.core.network.dto.PlaceDto
import com.zolie.app.core.network.dto.ProfileDto
import com.zolie.app.core.network.dto.UserSummaryDto
import com.zolie.app.core.ui.callingName

/** What the header shows, for my own profile and for other people. */
data class ProfileHeaderData(
    val displayName: String,
    val username: String,
    val khmerName: String?,
    val bio: String?,
    val websiteUrl: String?,
    val city: String?,
    val avatarUrl: String?,
    val coverUrl: String?,
    val verified: Boolean = false,
    val isPrivate: Boolean = false,
    val isOnline: Boolean = false,
    val followsMe: Boolean = false,
    val isCloseFriend: Boolean = false,
    val followerCount: Int,
    val followingCount: Int,
    val postCount: Int,
    val places: List<PlaceDto>,
    val mutuals: List<UserSummaryDto> = emptyList(),
    val mutualCount: Long = 0,
    val joinedAt: String? = null
)

fun MeDto.toHeader() = ProfileHeaderData(
    displayName = displayName, username = username, khmerName = khmerName, bio = bio, websiteUrl = websiteUrl, city = city,
    avatarUrl = avatarUrl, coverUrl = coverUrl, isPrivate = settings.isPrivate, followerCount = followerCount,
    followingCount = followingCount, postCount = postCount, places = favoritePlaces, joinedAt = createdAt
)

/** [followStatus] is the live status, so the follower count moves together with the follow button. */
fun ProfileDto.toHeader(followStatus: String?) = ProfileHeaderData(
    displayName = displayName, username = username, khmerName = khmerName, bio = bio, websiteUrl = websiteUrl, city = city,
    avatarUrl = avatarUrl, coverUrl = coverUrl, verified = verified, isPrivate = isPrivate, isOnline = isOnline && !isMe,
    followsMe = followsMe, isCloseFriend = isCloseFriend,
    followerCount = (followerCount + followerDelta(this.followStatus, followStatus)).coerceAtLeast(0),
    followingCount = followingCount, postCount = postCount, places = favoritePlaces,
    mutuals = mutualFollowers, mutualCount = mutualFollowerCount, joinedAt = joinedAt
)

fun ProfileDto.toSummary() = UserSummaryDto(id, username, displayName, avatarUrl, verified, followStatus, isMe)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileHeader(
    data: ProfileHeaderData,
    modifier: Modifier = Modifier,
    onFollowers: (() -> Unit)? = null,
    onFollowing: (() -> Unit)? = null,
    highlights: @Composable () -> Unit = {},
    banner: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit
) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    val host = LocalPeopleHost.current
    val khmer = isKhmerLocale()
    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            Modifier.fillMaxWidth().height(132.dp).background(if (colors.isDark) Purple900 else Purple200)
        ) {
            if (!data.coverUrl.isNullOrBlank()) {
                AsyncImage(data.coverUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().height(52.dp).padding(horizontal = ZolieSpacing.lg),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.offset(y = (-22).dp).zIndex(1f)) {
                Box(Modifier.requiredSize(92.dp).clip(CircleShape).background(colors.surfaceBackground).border(3.dp, Brush.linearGradient(listOf(colors.brandAccent, colors.brandPrimary)), CircleShape).padding(5.dp)) {
                    UserAvatarCircle(data.avatarUrl, data.displayName, size = 82.dp)
                }
                if (data.isOnline) {
                    val online = stringResource(R.string.people_online)
                    Box(
                        Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = (-4).dp, y = (-4).dp)
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceBackground)
                            .padding(3.dp)
                            .clip(CircleShape)
                            .background(colors.statusSuccess)
                            .semantics { contentDescription = online }
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Row(
                horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                content = actions
            )
        }

        Column(Modifier.padding(horizontal = ZolieSpacing.lg).padding(top = ZolieSpacing.lg)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = data.displayName,
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (data.verified) VerifiedBadge(size = 20.dp)
                if (data.isCloseFriend) {
                    Icon(
                        ZolieIcons.StarFilled, contentDescription = stringResource(R.string.people_close_friend),
                        tint = colors.statusSuccess, modifier = Modifier.size(20.dp)
                    )
                }
                if (data.isPrivate) {
                    Icon(
                        ZolieIcons.Lock, contentDescription = stringResource(R.string.people_private_account),
                        tint = colors.textSecondary, modifier = Modifier.size(18.dp)
                    )
                }
            }
            if (!data.khmerName.isNullOrBlank()) {
                Text(
                    data.khmerName,
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = KantumruyProFontFamily),
                    color = colors.textSecondary
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = listOfNotNull("@${data.username}", data.city?.takeIf { it.isNotBlank() }).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (data.followsMe) {
                    Spacer(Modifier.width(ZolieSpacing.sm))
                    Text(
                        text = stringResource(R.string.people_follows_you),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary,
                        modifier = Modifier.clip(CircleShape).background(colors.surfaceContainer).padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            if (!data.bio.isNullOrBlank()) {
                Spacer(Modifier.height(ZolieSpacing.md))
                RichCaption(data.bio, color = colors.textPrimary)
            }
            if (!data.websiteUrl.isNullOrBlank()) {
                val failed = stringResource(R.string.profile_website_open_failed)
                Row(
                    modifier = Modifier
                        .heightIn(min = 40.dp)
                        .clip(RoundedCornerShape(ZolieRadius.xs))
                        .clickable { if (!context.openWebLink(data.websiteUrl)) host.showMessage(failed) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(ZolieIcons.Link, contentDescription = null, tint = colors.textLink, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(ZolieSpacing.xs))
                    Text(
                        data.websiteUrl, style = MaterialTheme.typography.labelMedium, color = colors.textLink,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (data.mutuals.isNotEmpty()) {
                Spacer(Modifier.height(ZolieSpacing.sm))
                MutualLine(data.mutuals, data.mutualCount)
            }
            banner()
            Spacer(Modifier.height(ZolieSpacing.lg))
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(ZolieRadius.lg)).background(colors.surfaceContainer),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                Stat(data.followerCount, stringResource(R.string.profile_followers), onFollowers, Modifier.weight(1f))
                Stat(data.followingCount, stringResource(R.string.profile_following), onFollowing, Modifier.weight(1f))
                Stat(data.postCount, stringResource(R.string.profile_posts), null, Modifier.weight(1f))
            }
            if (data.places.isNotEmpty()) {
                Spacer(Modifier.height(ZolieSpacing.lg))
                Text(
                    stringResource(R.string.profile_places_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary
                )
                Spacer(Modifier.height(ZolieSpacing.sm))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)
                ) {
                    data.places.forEach { place ->
                        val open = host.openPlaceAction
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(colors.brandPrimaryContainer)
                                .then(if (open != null) Modifier.clickable { open(place) } else Modifier)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(ZolieIcons.LocationOn, null, tint = colors.brandPrimary, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(ZolieSpacing.xs))
                            Text(
                                if (khmer) place.nameKm else place.nameEn,
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.brandOnPrimaryContainer
                            )
                        }
                    }
                }
            }
            // Slot for story highlights (Feed+Stories+Events)
            highlights()
            Spacer(Modifier.height(ZolieSpacing.lg))
        }
    }
}

@Composable
internal fun MutualLine(mutuals: List<UserSummaryDto>, count: Long) {
    val colors = ZolieTheme.colors
    val names = mutuals.take(2).joinToString(", ") { callingName(it.displayName) }
    val others = (count - mutuals.take(2).size).coerceAtLeast(0)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) {
            mutuals.take(3).forEach { user ->
                Box(Modifier.clip(CircleShape).background(colors.surfaceBackground).padding(1.5.dp)) {
                    UserAvatarCircle(user.avatarUrl, user.displayName, size = 22.dp)
                }
            }
        }
        Spacer(Modifier.width(ZolieSpacing.sm))
        Text(
            text = if (others > 0) {
                stringResource(R.string.people_followed_by_others, names, others)
            } else {
                stringResource(R.string.people_followed_by, names)
            },
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            maxLines = 2
        )
    }
}

@Composable
private fun Stat(count: Int, label: String, onClick: (() -> Unit)?, modifier: Modifier) {
    val colors = ZolieTheme.colors
    Column(
        modifier = modifier
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = ZolieSpacing.md),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            compactCount(count.toLong()),
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = colors.textPrimary
        )
        Text(label, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
    }
}

@Composable
fun ProfileSkeleton(modifier: Modifier = Modifier) {
    val colors = ZolieTheme.colors
    Column(modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().height(132.dp).skeleton(RoundedCornerShape(0.dp)))
        Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = ZolieSpacing.lg)) {
            Box(Modifier.offset(y = (-42).dp).size(92.dp).clip(CircleShape).background(colors.surfaceBackground).padding(4.dp)) {
                Box(Modifier.fillMaxSize().skeleton(CircleShape))
            }
            Spacer(Modifier.weight(1f))
            Box(Modifier.align(Alignment.CenterVertically).width(110.dp).height(36.dp).skeleton(CircleShape))
        }
        Column(Modifier.padding(ZolieSpacing.lg), verticalArrangement = Arrangement.spacedBy(ZolieSpacing.md)) {
            Box(Modifier.width(180.dp).height(24.dp).skeleton())
            Box(Modifier.width(120.dp).height(14.dp).skeleton())
            Box(Modifier.fillMaxWidth().height(14.dp).skeleton())
            Box(Modifier.fillMaxWidth().height(64.dp).skeleton(RoundedCornerShape(ZolieRadius.lg)))
        }
    }
}
