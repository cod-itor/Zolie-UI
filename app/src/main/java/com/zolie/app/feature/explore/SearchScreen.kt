package com.zolie.app.feature.explore

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.UserAvatarCircle
import com.zolie.app.core.designsystem.components.ZolieTextField
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieMotion
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.di.AppContainer
import com.zolie.app.core.network.dto.HashtagDto
import com.zolie.app.core.network.dto.InterestChipDto
import com.zolie.app.core.network.dto.PlaceDto
import com.zolie.app.core.network.dto.SuggestionItemDto
import com.zolie.app.core.ui.CursorPager
import com.zolie.app.core.ui.EmptySpec
import com.zolie.app.core.ui.UiState
import com.zolie.app.core.ui.ZoliePullRefresh
import com.zolie.app.core.ui.ZolieStateContent
import com.zolie.app.feature.clips.label
import com.zolie.app.feature.people.FollowButton
import com.zolie.app.feature.people.LoadMoreEffect
import com.zolie.app.feature.people.LoadingMoreFooter
import com.zolie.app.feature.people.LocalPeopleHost
import com.zolie.app.feature.people.MediaTile
import com.zolie.app.feature.people.MessageEffect
import com.zolie.app.feature.people.PagerErrorEffect
import com.zolie.app.feature.people.PeopleScaffold
import com.zolie.app.feature.people.PillTabs
import com.zolie.app.feature.people.SuggestedPeopleViewModel
import com.zolie.app.feature.people.UserRow
import com.zolie.app.feature.people.UserRowsSkeleton
import com.zolie.app.feature.people.compactCount
import com.zolie.app.feature.people.emptySpec
import com.zolie.app.feature.people.fullWidthItem
import com.zolie.app.feature.people.isKhmerLocale
import com.zolie.app.feature.people.mediaGrid
import com.zolie.app.feature.people.peopleRepository
import com.zolie.app.feature.people.suggestionReason
import com.zolie.app.feature.people.toTile

/** Explore while the box is empty, search results while it isn't. Works for guests too. */
@Composable
fun SearchScreen(container: AppContainer, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val host = LocalPeopleHost.current
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val colors = ZolieTheme.colors
    val viewModel = viewModel(key = "search-${host.me?.id}") {
        SearchViewModel(container.exploreRepository(), host.follows, StoredRecentSearches(context, host.me?.id))
    }
    MessageEffect(viewModel)

    PeopleScaffold(title = stringResource(R.string.search_title), onBack = onBack, modifier = modifier) {
        Column(Modifier.fillMaxSize().imePadding()) {
            ZolieTextField(
                value = viewModel.query,
                onValueChange = viewModel::onQueryChange,
                placeholder = stringResource(R.string.people_search_hint),
                leadingIcon = { Icon(ZolieIcons.Search, contentDescription = null, tint = colors.textTertiary) },
                trailingIcon = if (viewModel.query.isEmpty()) null else {
                    {
                        IconButton(onClick = { viewModel.onQueryChange("") }) {
                            Icon(ZolieIcons.Close, stringResource(R.string.people_a11y_clear), tint = colors.textTertiary)
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    viewModel.remember()
                    focus.clearFocus()
                }),
                modifier = Modifier.padding(horizontal = ZolieSpacing.lg).padding(bottom = ZolieSpacing.md)
            )
            AnimatedContent(
                targetState = viewModel.query.isBlank(),
                transitionSpec = { fadeIn(tween(ZolieMotion.FAST_MS)) togetherWith fadeOut(tween(ZolieMotion.FAST_MS)) },
                label = "searchMode"
            ) { exploring ->
                if (exploring) ExploreGrid(viewModel, container) else ResultsPane(viewModel)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExploreGrid(viewModel: SearchViewModel, container: AppContainer) {
    val host = LocalPeopleHost.current
    val gridState = rememberLazyGridState()
    LoadMoreEffect(gridState, viewModel.explore)
    PagerErrorEffect(viewModel.explore)
    val suggestions = if (host.isGuest) null else {
        viewModel(key = "search-suggestions-${host.me?.id}") {
            SuggestedPeopleViewModel(container.peopleRepository(), host.follows, limit = 12)
        }
    }
    val empty = emptySpec(ZolieIcons.Explore, R.string.people_explore_empty_title, R.string.people_explore_empty_body)

    ZoliePullRefresh(isRefreshing = viewModel.explore.isRefreshing, failed = viewModel.explore.refreshFailed, onRefresh = viewModel::refreshExplore) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (viewModel.recent.isNotEmpty()) {
                fullWidthItem("recent") { Recents(viewModel) }
            }
            val people = (suggestions?.state as? UiState.Content)?.data
            if (!people.isNullOrEmpty()) {
                fullWidthItem("suggested") { SuggestedRow(people, onSeeAll = host::openSuggested) }
            }
            if (viewModel.chips.isNotEmpty()) {
                fullWidthItem("chips") { InterestChips(viewModel.chips, viewModel.interest, viewModel::selectInterest) }
            }
            mediaGrid(viewModel.explore, tall = false, empty = empty, toTile = { it.toTile() }, isHidden = host::isDeleted)
        }
    }
}

@Composable
private fun Recents(viewModel: SearchViewModel) {
    val colors = ZolieTheme.colors
    Column(Modifier.padding(bottom = ZolieSpacing.md)) {
        SectionTitle(stringResource(R.string.people_recent), stringResource(R.string.people_clear_all), viewModel::clearRecent)
        viewModel.recent.take(5).forEach { text ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.useRecent(text) }
                    .padding(start = ZolieSpacing.lg, end = ZolieSpacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.History, contentDescription = null, tint = colors.textTertiary, modifier = Modifier.size(20.dp))
                Text(
                    text, style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = ZolieSpacing.md)
                )
                IconButton(onClick = { viewModel.removeRecent(text) }) {
                    Icon(
                        ZolieIcons.Close, stringResource(R.string.people_a11y_remove_recent, text),
                        tint = colors.textTertiary, modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String, action: String, onAction: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = ZolieSpacing.lg, end = ZolieSpacing.xs), verticalAlignment = Alignment.CenterVertically) {
        Text(
            title, style = MaterialTheme.typography.titleMedium, color = ZolieTheme.colors.textPrimary, modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onAction) { Text(action, color = ZolieTheme.colors.textLink) }
    }
}

@Composable
private fun SuggestedRow(people: List<SuggestionItemDto>, onSeeAll: () -> Unit) {
    val host = LocalPeopleHost.current
    val colors = ZolieTheme.colors
    val shape = RoundedCornerShape(ZolieRadius.xl)
    Column(Modifier.padding(bottom = ZolieSpacing.md)) {
        SectionTitle(stringResource(R.string.people_suggested_title), stringResource(R.string.people_see_all), onSeeAll)
        LazyRow(
            contentPadding = PaddingValues(horizontal = ZolieSpacing.lg),
            horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)
        ) {
            items(people, key = { it.user.id }) { item ->
                Column(
                    modifier = Modifier
                        .width(148.dp)
                        .clip(shape)
                        .background(Brush.verticalGradient(listOf(colors.brandPrimaryContainer.copy(alpha = 0.7f), colors.surfaceDefault)))
                        .clickable { host.openProfile(item.user.username) }
                        .padding(ZolieSpacing.md),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    UserAvatarCircle(item.user.avatarUrl, item.user.displayName, size = 60.dp)
                    Spacer(Modifier.height(ZolieSpacing.sm))
                    Text(
                        item.user.displayName, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        suggestionReason(item), style = MaterialTheme.typography.bodySmall, color = colors.textSecondary,
                        minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(ZolieSpacing.sm))
                    FollowButton(item.user)
                }
            }
        }
    }
}

@Composable
private fun InterestChips(chips: List<InterestChipDto>, selected: Int?, onSelect: (Int?) -> Unit) {
    val khmer = isKhmerLocale()
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = ZolieSpacing.lg).padding(bottom = ZolieSpacing.sm),
        horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)
    ) {
        InterestChip(stringResource(R.string.people_chip_all), selected == null) { if (selected != null) onSelect(null) }
        chips.forEach { chip ->
            val name = (if (khmer) chip.nameKm else chip.nameEn) ?: chip.nameEn ?: return@forEach
            InterestChip(name, selected == chip.id) { onSelect(chip.id) }
        }
    }
}

@Composable
private fun InterestChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = ZolieTheme.colors
    Box(Modifier.clip(CircleShape).clickable(onClick = onClick).heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) colors.brandOnPrimary else colors.textPrimary,
            modifier = Modifier
                .clip(CircleShape)
                .background(if (selected) colors.brandPrimary else colors.surfaceContainer)
                .padding(horizontal = ZolieSpacing.lg, vertical = 9.dp)
        )
    }
}

@Composable
private fun ResultsPane(viewModel: SearchViewModel) {
    val host = LocalPeopleHost.current
    Column(Modifier.fillMaxSize()) {
        PillTabs(
            tabs = listOf(
                SearchTab.PEOPLE to stringResource(R.string.search_tab_people),
                SearchTab.POSTS to stringResource(R.string.search_tab_posts),
                SearchTab.CLIPS to stringResource(R.string.tab_clips),
                SearchTab.TAGS to stringResource(R.string.people_tab_tags),
                SearchTab.PLACES to stringResource(R.string.search_tab_places)
            ),
            selected = viewModel.tab,
            onSelect = viewModel::selectTab,
            modifier = Modifier.padding(horizontal = ZolieSpacing.lg).padding(bottom = ZolieSpacing.sm)
        )
        val none = EmptySpec(
            ZolieIcons.Search,
            title = stringResource(R.string.people_search_empty_title),
            subtitle = stringResource(R.string.people_search_empty_body, viewModel.query.trim())
        )
        when (val results = viewModel.results) {
            null -> UserRowsSkeleton()
            is SearchResults.People -> ResultList(results.pager, none, { it.id }) { user ->
                UserRow(user, onClick = {
                    viewModel.remember()
                    host.openProfile(user.username)
                })
            }
            is SearchResults.Tags -> ResultList(results.pager, none, { it.tag }) { tag ->
                TagRow(tag) {
                    viewModel.remember()
                    host.openHashtag(tag.tag)
                }
            }
            is SearchResults.Places -> ResultList(results.pager, none, { it.id }) { place ->
                PlaceRow(place, host.openPlaceAction?.let { open ->
                    {
                        viewModel.remember()
                        open(place)
                    }
                })
            }
            is SearchResults.Posts -> ResultGrid(results.pager, tall = false, none) { it.toTile() }
            is SearchResults.Clips -> ResultGrid(results.pager, tall = true, none) { it.toTile() }
        }
    }
}

@Composable
private fun <T> ResultList(pager: CursorPager<T, String>, empty: EmptySpec, key: (T) -> String, row: @Composable (T) -> Unit) {
    PagerErrorEffect(pager)
    ZolieStateContent(pager.state, onRetry = { pager.refresh() }, empty = empty, loading = { UserRowsSkeleton() }) { found ->
        val listState = rememberLazyListState()
        LoadMoreEffect(listState, pager)
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
            items(found, key = key) { row(it) }
            item(key = "more") { LoadingMoreFooter(pager.isLoadingMore) }
        }
    }
}

@Composable
private fun <T> ResultGrid(pager: CursorPager<T, String>, tall: Boolean, empty: EmptySpec, toTile: (T) -> MediaTile?) {
    val host = LocalPeopleHost.current
    val gridState = rememberLazyGridState()
    PagerErrorEffect(pager)
    LoadMoreEffect(gridState, pager)
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        state = gridState,
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) { mediaGrid(pager, tall, empty, toTile, isHidden = host::isDeleted) }
}

@Composable
private fun TagRow(tag: HashtagDto, onClick: () -> Unit) = IconRow(
    Icons.Outlined.Tag, "#${tag.tag}",
    pluralStringResource(R.plurals.people_tag_posts, tag.postCount.toInt(), compactCount(tag.postCount)), onClick
)

@Composable
private fun PlaceRow(place: PlaceDto, onClick: (() -> Unit)?) = IconRow(ZolieIcons.LocationOn, place.label(), null, onClick)

@Composable
private fun IconRow(icon: ImageVector, title: String, subtitle: String?, onClick: (() -> Unit)?) {
    val colors = ZolieTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(enabled = onClick != null) { onClick?.invoke() }
            .padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(colors.surfaceContainer), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = colors.brandPrimary, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(ZolieSpacing.md))
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        }
    }
}
