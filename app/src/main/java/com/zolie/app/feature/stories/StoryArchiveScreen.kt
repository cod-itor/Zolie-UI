package com.zolie.app.feature.stories

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.zolie.app.R
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.dto.StoryDto
import com.zolie.app.core.ui.CursorPager
import com.zolie.app.core.ui.EmptySpec
import com.zolie.app.core.ui.ScopedViewModelOwner
import com.zolie.app.core.ui.ZolieStateContent
import com.zolie.app.feature.events.formatPhnomPenh
import com.zolie.app.feature.feed.FeedBackgrounds
import com.zolie.app.feature.feed.FeedChange
import com.zolie.app.feature.feed.FeedEnv
import com.zolie.app.feature.feed.FeedRoute
import com.zolie.app.feature.feed.FeedSync
import com.zolie.app.feature.feed.FeedTopBar
import com.zolie.app.feature.feed.InlineRetry
import com.zolie.app.feature.feed.ListFooter
import com.zolie.app.feature.feed.SkeletonBox
import com.zolie.app.feature.feed.feedLocale
import com.zolie.app.feature.feed.skeletonPulse
import com.zolie.app.feature.home.RelativeTimeFormatter

class StoryArchiveViewModel(repository: StoriesRepository, sync: FeedSync = FeedSync.shared) : ViewModel() {
    val pager = CursorPager<StoryDto, String>(viewModelScope, key = StoryDto::id) { repository.archive(it) }
    private val unregister = sync.register { if (it is FeedChange.StoriesChanged) pager.refresh() }

    init {
        pager.refresh()
    }

    override fun onCleared() = unregister()
}

@Composable
fun StoryArchiveScreen(env: FeedEnv, onBack: () -> Unit) {
    val vm = viewModel(key = "archive") { StoryArchiveViewModel(env.stories) }
    var playing by rememberSaveable { mutableStateOf<String?>(null) }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            FeedTopBar(stringResource(R.string.feed_archive_title), onBack)
            ZolieStateContent(
                state = vm.pager.state,
                onRetry = { vm.pager.refresh() },
                modifier = Modifier.weight(1f),
                empty = EmptySpec(
                    icon = Icons.Outlined.Archive,
                    title = stringResource(R.string.feed_archive_empty_title),
                    subtitle = stringResource(R.string.feed_archive_empty_body),
                    actionLabel = stringResource(R.string.feed_story_add),
                    onAction = { env.open(FeedRoute.CreateStory) }
                ),
                loading = { ArchiveSkeleton() }
            ) { ArchiveGrid(vm) { playing = it } }
        }
        val start = playing
        if (start != null) {
            BackHandler { playing = null }
            ScopedViewModelOwner {
                val viewer = viewModel(key = "archive_viewer") {
                    StoryViewerViewModel(
                        groups = listOf(StoryGroup("archive", tracksSeen = false) { ApiResult.Success(vm.pager.items) }),
                        startGroup = 0,
                        startStoryId = start,
                        repository = env.stories,
                        realtime = env.realtime
                    )
                }
                StoryViewer(viewer, env, onClose = { playing = null }, showArchiveLink = false)
            }
        }
    }
}

@Composable
private fun ArchiveGrid(vm: StoryArchiveViewModel, onOpen: (String) -> Unit) {
    val pager = vm.pager
    LazyVerticalGrid(
        columns = GridCells.Adaptive(110.dp),
        modifier = Modifier.fillMaxSize().navigationBarsPadding(),
        contentPadding = PaddingValues(ZolieSpacing.md),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        itemsIndexed(pager.items, key = { _, story -> story.id }) { index, story ->
            if (index == pager.items.lastIndex && pager.loadMoreError == null) LaunchedEffect(story.id) { pager.loadMore() }
            ArchiveTile(story) { onOpen(story.id) }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            val error = pager.loadMoreError
            if (error != null) InlineRetry(error, pager::loadMore) else ListFooter(pager.isLoadingMore)
        }
    }
}

@Composable
private fun ArchiveTile(story: StoryDto, onClick: () -> Unit) {
    val media = story.media
    Box(
        Modifier
            .aspectRatio(9f / 16f)
            .clip(RoundedCornerShape(12.dp))
            .background(FeedBackgrounds.brush(if (media == null) story.textBackground else "night"))
            .clickable(onClick = onClick)
    ) {
        when {
            media == null -> Text(
                text = story.text.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 6,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.Center).padding(8.dp)
            )
            story.isVideo -> Icon(ZolieIcons.PlayArrow, null, tint = Color.White, modifier = Modifier.align(Alignment.Center).size(32.dp))
            else -> AsyncImage(
                model = media.url,
                contentDescription = media.altText,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        RelativeTimeFormatter.parseIsoMillis(story.createdAt)?.let { millis ->
            Text(
                text = formatPhnomPenh(millis, "d MMM", feedLocale()),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.6f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun ArchiveSkeleton() {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(110.dp),
        userScrollEnabled = false,
        contentPadding = PaddingValues(ZolieSpacing.md),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth().skeletonPulse()
    ) { items(9) { SkeletonBox(Modifier.fillMaxWidth().aspectRatio(9f / 16f), 12.dp) } }
}
