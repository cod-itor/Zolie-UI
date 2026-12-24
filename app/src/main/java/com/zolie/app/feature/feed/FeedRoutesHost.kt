package com.zolie.app.feature.feed

import androidx.activity.compose.BackHandler
import com.zolie.app.core.network.ApiResult
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zolie.app.core.designsystem.theme.ZolieMotion
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.ui.ScopedViewModelStores
import com.zolie.app.feature.events.EventDetailScreen
import com.zolie.app.feature.events.EventFormScreen
import com.zolie.app.feature.events.EventsScreen
import com.zolie.app.feature.places.PlaceScreen
import com.zolie.app.feature.stories.CreateStoryScreen
import com.zolie.app.feature.stories.StoryArchiveScreen
import com.zolie.app.feature.stories.StoryGroup
import com.zolie.app.feature.stories.StoryViewer
import com.zolie.app.feature.stories.StoryViewerViewModel

private data class HostState(val entry: FeedEntry?, val depth: Int)

/** Draws the top screen of [FeedNavigator] over the main shell. Screens below keep their data and scroll position. */
@Composable
fun FeedRoutesHost(env: FeedEnv, modifier: Modifier = Modifier) {
    val navigator = env.navigator
    val current = navigator.current
    val stores: ScopedViewModelStores = viewModel(key = "feed_routes") { ScopedViewModelStores() }
    val saved = rememberSaveableStateHolder()

    BackHandler(enabled = current != null) { navigator.back() }
    LaunchedEffect(current, env.isGuest) {
        if (env.isGuest && current?.route?.needsAccount == true) navigator.close(current)
    }

    AnimatedContent(
        targetState = HostState(current, navigator.stack.size),
        contentKey = { it.entry?.key },
        transitionSpec = {
            val opening = targetState.depth >= initialState.depth
            val modal = (if (opening) targetState else initialState).entry?.route?.isModal == true
            val transform = when {
                opening && modal -> ZolieMotion.modalEnter() togetherWith ZolieMotion.modalBackgroundExit()
                opening -> ZolieMotion.slideInForward() togetherWith ZolieMotion.slideOutForward()
                modal -> ZolieMotion.modalBackgroundEnter() togetherWith ZolieMotion.modalExit()
                else -> ZolieMotion.slideInBack() togetherWith ZolieMotion.slideOutBack()
            }
            ContentTransform(transform.targetContentEnter, transform.initialContentExit, targetContentZIndex = targetState.depth.toFloat())
        },
        modifier = modifier.fillMaxSize(),
        label = "feedRoutes"
    ) { state ->
        val entry = state.entry ?: return@AnimatedContent
        val owner = remember(entry.key) {
            object : ViewModelStoreOwner {
                override val viewModelStore: ViewModelStore = stores.storeFor(entry.key)
            }
        }
        DisposableEffect(entry.key) {
            onDispose {
                if (navigator.stack.none { it.key == entry.key }) {
                    stores.clear(entry.key)
                    saved.removeState(entry.key)
                }
            }
        }
        saved.SaveableStateProvider(entry.key) {
            CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
                Surface(color = ZolieTheme.colors.surfaceBackground, modifier = Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize()) {
                        FeedRouteContent(entry, env)
                        SnackbarHost(
                            hostState = env.snackbar,
                            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(ZolieSpacing.lg)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FeedRouteContent(entry: FeedEntry, env: FeedEnv) {
    val close = { env.navigator.close(entry) }
    when (val route = entry.route) {
        is FeedRoute.Post -> PostDetailScreen(route.postId, route.focusComments, env, close, focusCommentId = route.commentId)
        is FeedRoute.Place -> PlaceScreen(route.placeId, env, close)
        FeedRoute.Events -> EventsScreen(env, close)
        is FeedRoute.Event -> EventDetailScreen(route.eventId, env, close)
        is FeedRoute.EventForm -> EventFormScreen(route.eventId, env, close) { event ->
            if (route.eventId == null) env.navigator.replace(FeedRoute.Event(event.id)) else close()
        }
        FeedRoute.CreateStory -> CreateStoryScreen(env, close)
        FeedRoute.StoryArchive -> StoryArchiveScreen(env, close)
        is FeedRoute.Stories -> {
            val vm = viewModel(key = "stories") {
                StoryViewerViewModel(
                    groups = route.userIds.map { id -> StoryGroup(key = id, userId = id) { env.stories.userStories(id) } },
                    startGroup = route.userIds.indexOf(route.startUserId),
                    startStoryId = route.storyId,
                    repository = env.stories,
                    realtime = env.realtime
                )
            }
            StoryViewer(vm, env, close)
        }
        is FeedRoute.Highlights -> {
            val vm = viewModel(key = "highlights") {
                StoryViewerViewModel(
                    groups = route.highlightIds.map { id ->
                        StoryGroup(key = "highlight:$id", tracksSeen = false, highlightId = id) {
                            when (val result = env.stories.highlight(id)) {
                                is ApiResult.Success -> ApiResult.Success(result.data.stories)
                                is ApiResult.Failure -> result
                            }
                        }
                    },
                    startGroup = route.highlightIds.indexOf(route.startId).coerceAtLeast(0),
                    startStoryId = null,
                    repository = env.stories,
                    realtime = env.realtime
                )
            }
            StoryViewer(vm, env, close)
        }
    }
}
