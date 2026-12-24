package com.zolie.app.feature.home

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import com.zolie.app.core.network.resolveMessage
import com.zolie.app.R
import com.zolie.app.core.demo.DemoContentStore
import com.zolie.app.core.designsystem.components.UserAvatarCircle
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonSize
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.components.ZolieTextField
import com.zolie.app.core.designsystem.components.ZolieTopBar
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.dto.PlaceDto
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.network.dto.UserSummaryDto
import com.zolie.app.core.preferences.AppLocale
import com.zolie.app.core.preferences.LocaleController
import com.zolie.app.feature.profile.ProfileRepository
import kotlinx.coroutines.delay

private enum class SearchTab { PEOPLE, POSTS, PLACES }

@Composable
fun SearchScreen(
    feedRepository: FeedRepository,
    profileRepository: ProfileRepository,
    // DEMO: replaced by People+Clips+Explore
    demoStore: DemoContentStore,
    isGuest: Boolean,
    onRequireAuth: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    val isKhmer = LocaleController.current() == AppLocale.KHMER
    val demoState by demoStore.state.collectAsStateWithLifecycle()

    var query by rememberSaveable { mutableStateOf("") }
    var activeTab by rememberSaveable { mutableStateOf(SearchTab.PEOPLE) }
    var isSearching by remember { mutableStateOf(false) }
    var apiUsers by remember { mutableStateOf<List<UserSummaryDto>>(emptyList()) }
    var apiPosts by remember { mutableStateOf<List<PostDto>>(emptyList()) }
    var apiPlaces by remember { mutableStateOf<List<PlaceDto>>(emptyList()) }
    var popularPlaces by remember { mutableStateOf<List<PlaceDto>>(emptyList()) }

    val context = LocalContext.current
    LaunchedEffect(Unit) {
        when (val res = profileRepository.listPopularPlaces()) {
            is ApiResult.Success -> popularPlaces = res.data
            is ApiResult.Failure -> Toast.makeText(context, res.error.resolveMessage(context), Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(query, activeTab) {
        val clean = query.trim()
        if (clean.isEmpty()) {
            apiUsers = emptyList()
            apiPosts = emptyList()
            apiPlaces = emptyList()
            isSearching = false
            return@LaunchedEffect
        }
        isSearching = true
        delay(300L)
        when (activeTab) {
            SearchTab.PEOPLE -> {
                when (val res = feedRepository.searchUsers(clean)) {
                    is ApiResult.Success -> apiUsers = res.data.items
                    is ApiResult.Failure -> {
                        apiUsers = emptyList()
                        Toast.makeText(context, res.error.resolveMessage(context), Toast.LENGTH_SHORT).show()
                    }
                }
            }
            SearchTab.POSTS -> {
                when (val res = feedRepository.searchPosts(clean)) {
                    is ApiResult.Success -> apiPosts = res.data.items
                    is ApiResult.Failure -> {
                        apiPosts = emptyList()
                        Toast.makeText(context, res.error.resolveMessage(context), Toast.LENGTH_SHORT).show()
                    }
                }
            }
            SearchTab.PLACES -> {
                when (val res = feedRepository.searchPlaces(clean)) {
                    is ApiResult.Success -> apiPlaces = res.data.items
                    is ApiResult.Failure -> {
                        apiPlaces = emptyList()
                        Toast.makeText(context, res.error.resolveMessage(context), Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
        isSearching = false
    }

    val cleanQuery = query.trim().lowercase()
    val demoAuthors = demoState.posts.map { it.author }.distinctBy { it.username }
    val mergedUsers = (apiUsers + demoAuthors.filter {
        cleanQuery.isEmpty() ||
            it.username.lowercase().contains(cleanQuery) ||
            it.displayName.lowercase().contains(cleanQuery)
    }).distinctBy { it.username }

    val mergedPosts = (apiPosts + demoState.posts.filter {
        cleanQuery.isEmpty() ||
            it.caption.orEmpty().lowercase().contains(cleanQuery) ||
            it.author.username.lowercase().contains(cleanQuery) ||
            it.place?.nameEn.orEmpty().lowercase().contains(cleanQuery)
    }).distinctBy { it.id }

    val fallbackPlaces = popularPlaces.ifEmpty { demoState.posts.mapNotNull { it.place }.distinctBy { it.id } }
    val mergedPlaces = (apiPlaces + fallbackPlaces.filter {
        cleanQuery.isEmpty() ||
            it.nameEn.lowercase().contains(cleanQuery) ||
            it.nameKm.lowercase().contains(cleanQuery)
    }).distinctBy { it.nameEn.lowercase() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        ZolieTopBar(
            title = stringResource(R.string.search_title),
            onBack = onBack
        )

        Column(modifier = Modifier.padding(horizontal = ZolieSpacing.lg)) {
            ZolieTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = stringResource(R.string.search_hint),
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = colors.textTertiary
                    )
                },
                trailingIcon = if (isSearching) {
                    {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = colors.brandPrimary
                        )
                    }
                } else null
            )

            Spacer(modifier = Modifier.height(ZolieSpacing.md))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(colors.surfaceContainer)
                    .padding(ZolieSpacing.xs)
            ) {
                SearchTab.entries.forEach { tab ->
                    val selected = tab == activeTab
                    val label = when (tab) {
                        SearchTab.PEOPLE -> stringResource(R.string.search_tab_people)
                        SearchTab.POSTS -> stringResource(R.string.search_tab_posts)
                        SearchTab.PLACES -> stringResource(R.string.search_tab_places)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(if (selected) colors.brandPrimary else colors.surfaceContainer)
                            .clickable { activeTab = tab }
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
            }
        }

        Spacer(modifier = Modifier.height(ZolieSpacing.md))

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)
        ) {
            when (activeTab) {
                SearchTab.PEOPLE -> {
                    if (mergedUsers.isEmpty()) {
                        item {
                            Text(
                                text = stringResource(R.string.search_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                                modifier = Modifier.padding(ZolieSpacing.lg)
                            )
                        }
                    } else {
                        items(mergedUsers, key = { it.username }) { user ->
                            val isFollowing = user.username in demoState.followedUsernames
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(ZolieRadius.lg))
                                    .background(colors.surfaceDefault)
                                    .border(1.dp, colors.borderSubtle, RoundedCornerShape(ZolieRadius.lg))
                                    .padding(ZolieSpacing.md),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                UserAvatarCircle(
                                    avatarUrl = user.avatarUrl,
                                    displayName = user.displayName,
                                    size = 44.dp
                                )
                                Spacer(modifier = Modifier.width(ZolieSpacing.md))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = user.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = "@${user.username}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                }
                                ZolieButton(
                                    text = stringResource(
                                        if (isFollowing) R.string.action_following else R.string.action_follow
                                    ),
                                    onClick = {
                                        if (isGuest) onRequireAuth() else demoStore.toggleFollow(user.username)
                                    },
                                    style = if (isFollowing) ZolieButtonStyle.Tonal else ZolieButtonStyle.Primary,
                                    size = ZolieButtonSize.Small
                                )
                            }
                        }
                    }
                }

                SearchTab.POSTS -> {
                    if (mergedPosts.isEmpty()) {
                        item {
                            Text(
                                text = stringResource(R.string.search_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                                modifier = Modifier.padding(ZolieSpacing.lg)
                            )
                        }
                    } else {
                        items(mergedPosts, key = { it.id }) { post ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(ZolieRadius.lg))
                                    .background(colors.surfaceDefault)
                                    .border(1.dp, colors.borderSubtle, RoundedCornerShape(ZolieRadius.lg))
                                    .padding(ZolieSpacing.md)
                            ) {
                                Text(
                                    text = "${post.author.displayName} · @${post.author.username}",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.textPrimary
                                )
                                if (!post.caption.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = post.caption,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.textSecondary,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                SearchTab.PLACES -> {
                    if (mergedPlaces.isEmpty()) {
                        item {
                            Text(
                                text = stringResource(R.string.search_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                                modifier = Modifier.padding(ZolieSpacing.lg)
                            )
                        }
                    } else {
                        items(mergedPlaces, key = { it.id }) { place ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(ZolieRadius.lg))
                                    .background(colors.surfaceDefault)
                                    .border(1.dp, colors.borderSubtle, RoundedCornerShape(ZolieRadius.lg))
                                    .padding(ZolieSpacing.md),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(colors.brandPrimaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.LocationOn,
                                        contentDescription = null,
                                        tint = colors.brandPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(ZolieSpacing.md))
                                Column {
                                    Text(
                                        text = if (isKhmer) place.nameKm else place.nameEn,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = if (isKhmer) place.nameEn else place.nameKm,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
