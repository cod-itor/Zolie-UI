package com.zolie.app.feature.explore

import com.zolie.app.core.ui.ZoliePullRefresh
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonSize
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.di.AppContainer
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.network.dto.ReelDto
import com.zolie.app.core.ui.CursorPager
import com.zolie.app.core.ui.OptimisticToggles
import com.zolie.app.feature.people.LoadMoreEffect
import com.zolie.app.feature.people.LocalPeopleHost
import com.zolie.app.feature.people.MessageEffect
import com.zolie.app.feature.people.PagerErrorEffect
import com.zolie.app.feature.people.PeopleScaffold
import com.zolie.app.feature.people.PeopleViewModel
import com.zolie.app.feature.people.PillTabs
import com.zolie.app.feature.people.alsoSuccess
import com.zolie.app.feature.people.emptySpec
import com.zolie.app.feature.people.fullWidthItem
import com.zolie.app.feature.people.mediaGrid
import com.zolie.app.feature.people.toTile
import kotlinx.coroutines.launch

class HashtagViewModel(
    private val tag: String,
    private val signedIn: Boolean,
    private val repository: ExploreRepository
) : PeopleViewModel() {
    val posts = CursorPager<PostDto, String>(viewModelScope, { it.id }) { repository.tagPosts(tag, it) }
    val clips = CursorPager<ReelDto, String>(viewModelScope, { it.id }) { repository.tagClips(tag, it) }

    /** Null until known, so the button never shows the wrong state. */
    var isFollowed by mutableStateOf<Boolean?>(if (signedIn) null else false)
        private set
    private val toggles = OptimisticToggles<String>(viewModelScope)

    init {
        posts.refresh()
        clips.refresh()
        loadFollowed()
    }

    private fun loadFollowed() {
        if (!signedIn) return
        viewModelScope.launch {
            when (val result = repository.followedTags()) {
                is ApiResult.Success -> isFollowed = result.data.any { it.tag.equals(tag, ignoreCase = true) }
                is ApiResult.Failure -> showError(result.error)
            }
        }
    }

    fun refresh(clipsTab: Boolean) {
        if (clipsTab) clips.refresh() else posts.refresh()
        if (isFollowed == null) loadFollowed()
    }

    fun toggleFollow() {
        val current = isFollowed ?: return
        toggles.toggle(
            key = tag, current = current, optimistic = !current,
            apply = { isFollowed = it },
            request = { repository.setTagFollowed(tag, !current).alsoSuccess { isFollowed = it.following } },
            onError = ::showError
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HashtagScreen(tag: String, container: AppContainer, onBack: () -> Unit) {
    val host = LocalPeopleHost.current
    val signedIn = !host.isGuest
    val viewModel = viewModel(key = "tag-$tag-$signedIn") { HashtagViewModel(tag, signedIn, container.exploreRepository()) }
    MessageEffect(viewModel)
    PagerErrorEffect(viewModel.posts)
    PagerErrorEffect(viewModel.clips)
    var showClips by rememberSaveable { mutableStateOf(false) }
    val pager: CursorPager<*, *> = if (showClips) viewModel.clips else viewModel.posts
    val gridState = rememberLazyGridState()
    LoadMoreEffect(gridState, pager)
    val empty = emptySpec(Icons.Outlined.Tag, R.string.people_tag_empty_title, R.string.people_tag_empty_body)

    PeopleScaffold(title = "#$tag", onBack = onBack) {
        ZoliePullRefresh(isRefreshing = pager.isRefreshing, failed = pager.refreshFailed, onRefresh = { viewModel.refresh(showClips) }) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                state = gridState,
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                fullWidthItem("follow") {
                    Row(Modifier.fillMaxWidth().padding(ZolieSpacing.lg), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "#$tag",
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = ZolieTheme.colors.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        viewModel.isFollowed?.let { followed ->
                            ZolieButton(
                                stringResource(if (followed) R.string.action_following else R.string.action_follow),
                                onClick = { host.ifSignedIn(viewModel::toggleFollow) },
                                style = if (followed) ZolieButtonStyle.Tonal else ZolieButtonStyle.Primary,
                                size = ZolieButtonSize.Small
                            )
                        }
                    }
                }
                fullWidthItem("tabs") {
                    PillTabs(
                        tabs = listOf(false to stringResource(R.string.profile_posts), true to stringResource(R.string.tab_clips)),
                        selected = showClips,
                        onSelect = { showClips = it },
                        modifier = Modifier.padding(horizontal = ZolieSpacing.lg).padding(bottom = ZolieSpacing.md)
                    )
                }
                if (showClips) {
                    mediaGrid(viewModel.clips, tall = true, empty = empty, toTile = { it.toTile() }, isHidden = host::isDeleted)
                } else {
                    mediaGrid(viewModel.posts, tall = false, empty = empty, toTile = { it.toTile() }, isHidden = host::isDeleted)
                }
            }
        }
    }
}
