package com.zolie.app.feature.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ChatIcon
import com.zolie.app.core.designsystem.components.CountBadge
import com.zolie.app.core.designsystem.components.UserAvatarCircle
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonSize
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.components.ZolieEmptyState
import com.zolie.app.core.designsystem.components.ZolieHeaderIconButton
import com.zolie.app.core.designsystem.components.ZolieLogo
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.InterFontFamily
import com.zolie.app.core.designsystem.theme.ZolieMotion
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.dto.MeDto
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.network.dto.ReelDto
import com.zolie.app.core.preferences.AppLocale
import com.zolie.app.core.preferences.LocaleController
import com.zolie.app.core.perf.rememberLiteMode
import com.zolie.app.core.ui.CursorPager
import com.zolie.app.core.ui.HoldInAppBanners
import com.zolie.app.core.ui.RetryWhenOnline
import com.zolie.app.core.ui.UiState
import com.zolie.app.core.ui.ZoliePullRefresh
import com.zolie.app.core.ui.callingName
import com.zolie.app.core.ui.rememberAnimationsOff
import com.zolie.app.core.ui.rememberPopScale
import com.zolie.app.feature.events.EventWhen
import com.zolie.app.feature.events.EventsViewModel
import com.zolie.app.feature.events.HomeEventsSection
import com.zolie.app.feature.feed.ConfirmDialog
import com.zolie.app.feature.feed.FeedEnv
import com.zolie.app.feature.feed.FeedSheet
import com.zolie.app.feature.feed.ListFooter
import com.zolie.app.feature.feed.LoadMoreEffect
import com.zolie.app.feature.feed.MenuRow
import com.zolie.app.feature.feed.PostCard
import com.zolie.app.feature.feed.PostCardCallbacks
import com.zolie.app.feature.feed.PostCardSkeleton
import com.zolie.app.feature.feed.PostSheets
import com.zolie.app.feature.feed.PostUi
import com.zolie.app.feature.feed.feedMessage
import com.zolie.app.feature.feed.rememberPostUi
import com.zolie.app.feature.stories.StoryRingsViewModel
import com.zolie.app.feature.stories.StoryStrip
import com.zolie.app.feature.today.LocalOpenToday
import com.zolie.app.feature.today.TodayIntroGate
import com.zolie.app.feature.today.rememberTodayViewModel
import com.zolie.app.feature.people.isKhmerLocale
import com.zolie.app.feature.today.TodaySettingsStore
import com.zolie.app.feature.settings.HomeLayoutSheet
import java.util.Calendar
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

private const val POST_KEY = "post:"
private const val POST_KEY_JOIN = "|"
private const val FOCUS_HEIGHT = 0.8f
private const val EVENTS_AFTER_POST = 2

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    env: FeedEnv,
    onLogInClick: () -> Unit,
    onProfileClick: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenMessages: () -> Unit,
    onOpenActivity: () -> Unit,
    onCreatePost: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    hasUnreadMessages: Boolean = false,
    hasUnreadActivity: Boolean = false,
    scrollToTopKey: Int = 0,
    unreadMessages: Long = 0,
    greetingAllowed: Boolean = false,
    showSearchIcon: Boolean = true,
    showMessagesIcon: Boolean = true,
    showActivityIcon: Boolean = true,
    chromeHidden: Boolean = false,
    onOpenClips: () -> Unit = {}
) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val me = env.me
    val account = me?.id ?: "guest"
    val vm = viewModel(key = "home_$account") { HomeViewModel(env.feed, env.isGuest, me?.id, env.realtime) }
    val events = viewModel(key = "home_events_$account") { EventsViewModel(env.events) }
    val weekend = viewModel(key = "home_weekend_$account") { EventsViewModel(env.events).also { it.select(EventWhen.WEEKEND) } }
    val rings = if (me == null) null else viewModel(key = "home_rings_$account") {
        StoryRingsViewModel(env.stories, me.id, env.realtime)
    }
    val discover = viewModel(key = "home_discover_$account") {
        HomeDiscoverViewModel(env.container.exploreApi, env.container.hashtagsApi, env.container.reelsApi, env.container.json, me != null)
    }
    val ui = rememberPostUi(env, vm.actions)
    val listStates = HomeTab.entries.associateWith { rememberLazyListState() }
    val listState = listStates.getValue(vm.tab)
    var refreshTrigger by remember { mutableIntStateOf(0) }
    LaunchedEffect(scrollToTopKey) {
        if (scrollToTopKey > 0) {
            if (listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0) {
                refreshTrigger++
            } else {
                if (listState.firstVisibleItemIndex > SCROLL_JUMP_ITEMS) listState.scrollToItem(SCROLL_JUMP_ITEMS)
                listState.animateScrollToItem(0)
            }
        }
    }
    val pager = vm.pager
    // An empty feed reloads with skeletons; the pull indicator still has to follow that load.
    var pulled by remember { mutableStateOf(false) }
    val isRefreshing = pager.isRefreshing || (pulled && pager.state is UiState.Loading)
    LaunchedEffect(isRefreshing) { if (!isRefreshing) pulled = false }

    LaunchedEffect(pager, pager.loadMoreError) {
        pager.loadMoreError?.let {
            onShowMessage(it.feedMessage(context))
            pager.consumeLoadMoreError()
        }
    }
    LoadMoreEffect(listState, enabled = pager.items.isNotEmpty() && !pager.endReached, onLoadMore = pager::loadMore)
    LaunchedEffect(vm, listState) {
        snapshotFlow {
            listState.layoutInfo.visibleItemsInfo.mapNotNull { (it.key as? String)?.takeIf { k -> k.startsWith(POST_KEY) } }
                .flatMap { key -> key.split(POST_KEY_JOIN).map { it.removePrefix(POST_KEY) } }
        }.distinctUntilChanged().collect(vm::onVisiblePosts)
    }

    val appContext = LocalContext.current.applicationContext
    val prefsStore = remember(appContext) { HomePrefsStore(appContext) }
    val prefs by prefsStore.prefs.collectAsState(initial = HomePrefs())
    LaunchedEffect(prefsStore) { prefsStore.migrateDefault() }
    val layout = prefs.layout
    val todayVm = if (layout == HomeLayout.MIXED && me != null) rememberTodayViewModel(env.container) else null
    val khmerUi = isKhmerLocale()
    val edgeToEdge = HomePrefsRules.isEdgeToEdge(layout)
    val greetingStore = remember(appContext) { DailyGreetingStore(appContext) }
    var greetingPart by remember { mutableStateOf<DayPart?>(null) }
    var resumes by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        resumes++
        onPauseOrDispose {}
    }
    val gateBlocking by env.container.greetingGate.blocking.collectAsState()
    val wantsGreeting = me != null && greetingAllowed && !gateBlocking && prefs.shows(HomeSection.GREETING)
    LaunchedEffect(wantsGreeting, resumes) {
        if (!wantsGreeting) return@LaunchedEffect
        val now = Calendar.getInstance()
        val slot = DailyGreetingRules.slotKey(now)
        if (DailyGreetingRules.shouldShow(slot, greetingStore.lastShown())) {
            greetingStore.markShown(slot)
            greetingPart = DailyGreetingRules.part(now.get(Calendar.HOUR_OF_DAY))
        }
    }
    LaunchedEffect(greetingAllowed) { if (!greetingAllowed) greetingPart = null }
    HoldInAppBanners(greetingPart != null)

    // HOME STYLES HINT: once, on a later launch than the Cambodia Today intro, after some scrolling
    val hintState by prefsStore.hint.collectAsState(initial = null)
    val todaySettings by remember(appContext) { TodaySettingsStore(appContext).settings }.collectAsState(initial = null)
    val introBlocking by TodayIntroGate.blocking.collectAsState()
    var scrolledItems by remember { mutableIntStateOf(0) }
    var hintOpen by rememberSaveable { mutableStateOf(false) }
    var layoutSheetOpen by rememberSaveable { mutableStateOf(false) }
    var session by remember { mutableIntStateOf(HomeSession.id) }
    LaunchedEffect(me?.id) {
        if (me != null && HomeSession.id == 0) HomeSession.id = prefsStore.startSession()
        session = HomeSession.id
    }
    LaunchedEffect(todaySettings, session) {
        val today = todaySettings ?: return@LaunchedEffect
        if (me != null && session > 0 && HomeStylesHintRules.todayIntroDone(today.enabled, today.introSeen)) {
            prefsStore.noteTodayIntroDone(session)
        }
    }
    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex }.collect { if (it > scrolledItems) scrolledItems = it }
    }
    val hintWanted = hintState?.let { state ->
        val today = todaySettings
        HomeStylesHintRules.shouldShow(
            state,
            StylesHintContext(
                signedIn = me != null,
                session = session,
                todayIntroDone = today != null && HomeStylesHintRules.todayIntroDone(today.enabled, today.introSeen),
                todayIntroBlocking = introBlocking,
                homeUncovered = greetingAllowed,
                greetingShowing = greetingPart != null,
                scrolledItems = scrolledItems
            )
        )
    } == true
    LaunchedEffect(hintWanted) {
        if (hintWanted && !hintOpen) {
            hintOpen = true
            prefsStore.markHintSeen()
        }
    }
    LaunchedEffect(greetingAllowed) { if (!greetingAllowed) hintOpen = false }
    HoldInAppBanners(hintOpen)

    Box(modifier.fillMaxSize()) {
    HomeStyleColors(layout) {
    val styleColors = ZolieTheme.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                when {
                    HomePrefsRules.usesNeutralLook(layout) -> styleColors.surfaceBackground
                    layout == HomeLayout.PHOTO -> if (styleColors.isDark) HomeLook.PhotoGapDark else styleColors.surfaceContainer
                    styleColors.isDark -> styleColors.surfaceBackground
                    else -> styleColors.surfaceContainerTint
                }
            )
            .statusBarsPadding()
    ) {
        val reducedChrome = rememberAnimationsOff()
        AnimatedVisibility(
            visible = !chromeHidden,
            enter = if (reducedChrome) fadeIn() else expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
            exit = if (reducedChrome) fadeOut() else shrinkVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeOut()
        ) {
        if (layout == HomeLayout.CLEAN) {
            CleanHomeHeader(
                signedIn = me != null,
                showSearch = showSearchIcon,
                showMessages = showMessagesIcon,
                showActivity = showActivityIcon,
                unreadMessages = if (unreadMessages > 0) unreadMessages else if (hasUnreadMessages) 1 else 0,
                hasUnreadActivity = hasUnreadActivity,
                onSearchClick = onOpenSearch,
                onInboxClick = onOpenMessages,
                onActivityClick = onOpenActivity,
                onLogInClick = onLogInClick
            )
        } else if (me != null) {
            SignedInHomeHeader(
                showSearch = showSearchIcon,
                showMessages = showMessagesIcon,
                showActivity = showActivityIcon,
                unreadMessages = if (unreadMessages > 0) unreadMessages else if (hasUnreadMessages) 1 else 0,
                hasUnreadActivity = hasUnreadActivity,
                onSearchClick = onOpenSearch,
                onInboxClick = onOpenMessages,
                onActivityClick = onOpenActivity
            )
        } else {
            GuestHomeHeader(onSearchClick = onOpenSearch, onLogInClick = onLogInClick)
        }
        }

        val openToday = LocalOpenToday.current
        val openTodayLabel = stringResource(R.string.today_open)
        ZoliePullRefresh(
            isRefreshing = isRefreshing,
            failed = pager.refreshFailed,
            triggerKey = refreshTrigger,
            onRefresh = {
                pulled = true
                vm.refresh()
                rings?.load()
                events.pager.refresh()
                if (layout == HomeLayout.MIXED) weekend.pager.refresh()
                discover.load()
            },
            modifier = Modifier.weight(1f)
        ) {
            LazyColumn(
                state = listState,
                flingBehavior = if (layout == HomeLayout.FOCUS) {
                    rememberSnapFlingBehavior(listState, SnapPosition.Start)
                } else {
                    ScrollableDefaults.flingBehavior()
                },
                modifier = Modifier
                    .fillMaxSize()
                    .semantics {
                        if (openToday != null) {
                            customActions = listOf(CustomAccessibilityAction(openTodayLabel) { openToday(); true })
                        }
                    },
                contentPadding = if (edgeToEdge) {
                    PaddingValues(top = ZolieSpacing.xs, bottom = 120.dp)
                } else {
                    PaddingValues(start = ZolieSpacing.lg, end = ZolieSpacing.lg, top = ZolieSpacing.xs, bottom = 120.dp)
                },
                verticalArrangement = Arrangement.spacedBy(HomeStyleSpacing.itemGap(layout))
            ) {
                if (me != null && rings != null && prefs.shows(HomeSection.STORIES)) {
                    item(key = "stories", contentType = "stories") {
                        StoryStrip(rings, me, env, onFindFriends = onOpenSearch, edgePadding = if (edgeToEdge) 14.dp else 0.dp)
                    }
                }
                item(key = "tabs", contentType = "tabs") {
                    val select = { next: HomeTab -> if (next == HomeTab.FOR_YOU) vm.selectTab(next) else env.member { vm.selectTab(next) } }
                    if (layout == HomeLayout.CLEAN) CleanHomeTabs(vm.tab, select) else HomeTabBar(vm.tab, select)
                }
                homePosts(
                    pager = pager,
                    tab = vm.tab,
                    ui = ui,
                    onEmptyAction = {
                        when (vm.tab) {
                            HomeTab.FOLLOWING -> onOpenSearch()
                            else -> onCreatePost()
                        }
                    },
                    modules = HomeStyleModules.modulesFor(layout, HomePrefsRules.visibleModules(discover.available(), prefs)),
                    layout = layout,
                    showEvents = prefs.shows(HomeSection.EVENTS),
                    moduleContent = { module ->
                        Box(if (edgeToEdge) Modifier.padding(horizontal = 14.dp) else Modifier) { HomeModuleView(module, discover, onSeeAllPeople = onOpenSearch) }
                    },
                    clips = if (prefs.shows(HomeSection.CLIPS)) discover.clips else emptyList(),
                    clipsRow = { clips -> CleanClipsRow(clips, onSeeAll = onOpenClips) },
                    onDiscover = onOpenSearch,
                    eventsSection = { showEmpty ->
                        Box(if (edgeToEdge) Modifier.padding(horizontal = 14.dp) else Modifier) { HomeEventsSection(events, env, showEmpty = showEmpty) }
                    },
                    mixedAvailable = if (layout == HomeLayout.MIXED) {
                        buildList {
                            if (prefs.shows(HomeSection.CLIPS) && discover.clips.isNotEmpty()) add(MixedModule.CLIPS)
                            if (todayVm != null && todayStripTiles(todayVm, khmerUi).isNotEmpty()) add(MixedModule.TODAY)
                            if (prefs.shows(HomeSection.PEOPLE) && discover.people.isNotEmpty()) add(MixedModule.PEOPLE)
                            if (prefs.shows(HomeSection.EVENTS) && weekend.pager.items.isNotEmpty()) add(MixedModule.WEEKEND)
                        }
                    } else {
                        emptyList()
                    },
                    mixedContent = { module ->
                        when (module) {
                            MixedModule.CLIPS -> HomeModuleView(HomeModule.CLIPS, discover, onSeeAllPeople = onOpenSearch)
                            MixedModule.TODAY -> todayVm?.let { TodayMiniStrip(it) }
                            MixedModule.PEOPLE -> HomeModuleView(HomeModule.PEOPLE, discover, onSeeAllPeople = onOpenSearch)
                            MixedModule.WEEKEND -> HomeEventsSection(weekend, env, showEmpty = false, title = R.string.home_mixed_weekend)
                        }
                    }
                )
            }
            NewPostsPill(
                count = if (vm.tab == HomeTab.NEARBY) 0 else vm.newPostIds.size,
                loading = vm.isLoadingNewPosts,
                onClick = {
                    vm.showNewPosts()
                    scope.launch { listState.animateScrollToItem(0) }
                },
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
    }
    }
    if (me != null) {
        DailyGreetingBanner(
            part = greetingPart,
            name = callingName(me.displayName).ifEmpty { me.username },
            onDismiss = { greetingPart = null },
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }
    }
    PostSheets(ui) { id -> pager.items.firstOrNull { it.id == id } }
    if (hintOpen) {
        HomeStylesHintSheet(
            onChoose = {
                hintOpen = false
                layoutSheetOpen = true
            },
            onDismiss = { hintOpen = false }
        )
    }
    if (layoutSheetOpen) HomeLayoutSheet(onDismiss = { layoutSheetOpen = false })
}

private fun LazyListScope.homePosts(
    pager: CursorPager<PostDto, String>,
    tab: HomeTab,
    ui: PostUi,
    onEmptyAction: () -> Unit,
    modules: List<HomeModule>,
    moduleContent: @Composable (HomeModule) -> Unit,
    onDiscover: () -> Unit,
    eventsSection: @Composable (showEmpty: Boolean) -> Unit,
    layout: HomeLayout = HomeLayout.CLASSIC,
    showEvents: Boolean = true,
    clips: List<ReelDto> = emptyList(),
    clipsRow: @Composable (List<ReelDto>) -> Unit = {},
    mixedAvailable: List<MixedModule> = emptyList(),
    mixedContent: @Composable (MixedModule) -> Unit = {}
) {
    when (val state = pager.state) {
        UiState.Loading -> items(3, key = { "skeleton:$it" }, contentType = { "skeleton" }) {
            PostCardSkeleton(Modifier.animateItem().then(if (HomePrefsRules.isEdgeToEdge(layout)) Modifier.padding(horizontal = 14.dp) else Modifier))
        }
        is UiState.Error -> item(key = "error", contentType = "state") { HomeErrorState(state.error) { pager.refresh() } }
        UiState.Empty -> {
            item(key = "empty", contentType = "state") { HomeEmptyState(tab, onEmptyAction) }
            modules.forEach { module -> item(key = "module:$module", contentType = "module") { Box(Modifier.animateItem()) { moduleContent(module) } } }
            if (showEvents) item(key = "events", contentType = "events") { eventsSection(true) }
        }
        is UiState.Content -> {
            val posts = state.data
            val mixed = layout == HomeLayout.MIXED
            val placement = if (mixed) emptyMap() else HomeModuleRules.placement(posts.size, modules)
            val mixedPlacement = if (mixed) MixedRules.placement(posts.size, mixedAvailable) else emptyMap()
            val eventsAt = if (mixed) -1 else minOf(EVENTS_AFTER_POST, posts.lastIndex)
            val clipRows = if (HomeStyleModules.usesClipRows(layout)) CleanClipsRules.rows(posts.size, clips.size) else emptyMap()
            fun extrasAfter(index: Int) {
                mixedPlacement[index]?.let { module ->
                    item(key = "mixed:$module", contentType = "mixed:$module") { Box(Modifier.animateItem()) { mixedContent(module) } }
                }
                clipRows[index]?.let { range ->
                    item(key = "cliprow:${range.first}", contentType = "cliprow") { Box(Modifier.animateItem()) { clipsRow(clips.subList(range.first, range.last + 1)) } }
                }
                placement[index]?.forEach { module ->
                    item(key = "module:$module", contentType = "module") { Box(Modifier.animateItem()) { moduleContent(module) } }
                }
                if (showEvents && index == eventsAt) item(key = "events_inline", contentType = "events") { Box(Modifier.animateItem()) { eventsSection(false) } }
            }
            if (layout == HomeLayout.MOSAIC) {
                HomePrefsRules.mosaicGroups(posts.size).forEach { range ->
                    val group = posts.subList(range.first, range.last + 1)
                    item(key = POST_KEY + group.joinToString(POST_KEY_JOIN) { it.id }, contentType = "mosaic") {
                        MosaicGroup(group, ui, Modifier.animateItem())
                    }
                    range.forEach(::extrasAfter)
                }
            } else {
                posts.forEachIndexed { index, post ->
                    item(key = POST_KEY + post.id, contentType = "post") {
                        val itemModifier = Modifier.animateItem().then(if (layout == HomeLayout.FOCUS) Modifier.fillParentMaxHeight(FOCUS_HEIGHT) else Modifier)
                        if (rememberLiteMode()) {
                            Box(itemModifier) { HomePostItem(post, ui, layout) }
                        } else {
                            Crossfade(
                                targetState = layout,
                                animationSpec = tween(ZolieMotion.FAST_MS),
                                label = "homeLayout",
                                modifier = itemModifier
                            ) { shown -> HomePostItem(post, ui, shown) }
                        }
                    }
                    extrasAfter(index)
                }
            }
            item(key = "footer", contentType = "footer") {
                Box(if (HomePrefsRules.isEdgeToEdge(layout)) Modifier.padding(horizontal = 14.dp, vertical = 12.dp) else Modifier) {
                    if (pager.endReached) CaughtUpCard(onDiscover) else ListFooter(pager.isLoadingMore, null)
                }
            }
        }
    }
}

@Composable
private fun HomeEmptyState(tab: HomeTab, onAction: () -> Unit) {
    val (icon, title, body) = when (tab) {
        HomeTab.FOR_YOU -> Triple(Icons.Outlined.Forum, R.string.home_empty_title, R.string.feed_empty_for_you)
        HomeTab.FOLLOWING -> Triple(ZolieIcons.Group, R.string.feed_empty_following_title, R.string.feed_empty_following)
        HomeTab.NEARBY -> Triple(ZolieIcons.LocationOn, R.string.feed_empty_nearby_title, R.string.feed_empty_nearby)
    }
    Box(Modifier.fillMaxWidth().height(340.dp)) {
        ZolieEmptyState(
            icon = icon,
            title = stringResource(title),
            subtitle = stringResource(body),
            actionLabel = stringResource(if (tab == HomeTab.FOLLOWING) R.string.feed_find_people else R.string.feed_create_first),
            onAction = onAction
        )
    }
}

@Composable
private fun HomeErrorState(error: AppError, onRetry: () -> Unit) {
    val offline = error is AppError.Network
    if (offline) RetryWhenOnline(onRetry)
    Box(Modifier.fillMaxWidth().height(340.dp)) {
        ZolieEmptyState(
            icon = Icons.Outlined.CloudOff,
            title = stringResource(if (offline) R.string.home_offline_title else R.string.state_error_generic),
            subtitle = if (offline) stringResource(R.string.home_offline_body) else error.feedMessage(LocalContext.current),
            actionLabel = stringResource(R.string.action_retry),
            onAction = onRetry
        )
    }
}

@Composable
private fun NewPostsPill(count: Int, loading: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = ZolieTheme.colors
    var shown by remember { mutableIntStateOf(count) }
    if (count > 0) shown = count
    AnimatedVisibility(
        visible = count > 0,
        enter = slideInVertically { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut(),
        modifier = modifier.padding(top = ZolieSpacing.sm)
    ) {
        Row(
            modifier = Modifier
                .padding(ZolieSpacing.sm)
                .shadow(8.dp, CircleShape)
                .clip(CircleShape)
                .background(colors.brandPrimary)
                .clickable(enabled = !loading, role = Role.Button, onClick = onClick)
                .heightIn(min = 44.dp)
                .padding(horizontal = ZolieSpacing.lg),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (loading) {
                CircularProgressIndicator(Modifier.size(16.dp), color = colors.brandOnPrimary, strokeWidth = 2.dp)
            } else {
                Icon(Icons.Rounded.ArrowUpward, contentDescription = null, tint = colors.brandOnPrimary, modifier = Modifier.size(16.dp))
            }
            Spacer(Modifier.width(ZolieSpacing.sm))
            Text(
                text = pluralStringResource(R.plurals.feed_new_posts, shown, shown),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = colors.brandOnPrimary
            )
        }
    }
}

@Composable
private fun SignedInHomeHeader(
    showSearch: Boolean,
    showMessages: Boolean,
    showActivity: Boolean,
    unreadMessages: Long,
    hasUnreadActivity: Boolean,
    onSearchClick: () -> Unit,
    onInboxClick: () -> Unit,
    onActivityClick: () -> Unit
) {
    val colors = ZolieTheme.colors
    Column(Modifier.fillMaxWidth().padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.sm)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            ZolieLogo(size = 30.dp)
            Spacer(modifier = Modifier.width(ZolieSpacing.sm))
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    brush = Brush.linearGradient(listOf(colors.brandPrimary, colors.brandAccent))
                ),
                modifier = Modifier.weight(1f)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
                if (showSearch) {
                    ZolieHeaderIconButton(
                        icon = ZolieIcons.Search,
                        onClick = onSearchClick,
                        contentDescription = stringResource(R.string.a11y_search)
                    )
                }
                if (showMessages) MessagesHeaderButton(count = unreadMessages, onClick = onInboxClick)
                if (showActivity) {
                    BadgedHeaderIcon(
                        icon = ZolieIcons.Notifications,
                        contentDescription = stringResource(R.string.a11y_activity),
                        showDot = hasUnreadActivity,
                        onClick = onActivityClick
                    )
                }
            }
        }
    }
}

@Composable
private fun MessagesHeaderButton(count: Long, onClick: () -> Unit) {
    val colors = ZolieTheme.colors
    var arrivals by remember { mutableIntStateOf(0) }
    var previous by remember { mutableStateOf(count) }
    LaunchedEffect(count) {
        if (count > previous) arrivals++
        previous = count
    }
    val pop = rememberPopScale(arrivals, peak = 1.3f)
    val description = if (count > 0) {
        pluralStringResource(R.plurals.home_messages_unread, count.toInt().coerceAtMost(99), count.toInt().coerceAtMost(99))
    } else {
        stringResource(R.string.a11y_messages)
    }
    Box {
        Box(
            modifier = Modifier
                .size(40.dp)
                .graphicsLayer {
                    scaleX = pop
                    scaleY = pop
                }
                .clip(CircleShape)
                .background(if (count > 0) colors.brandPrimaryContainer else colors.surfaceDefault)
                .border(1.dp, if (count > 0) colors.brandPrimary.copy(alpha = 0.35f) else colors.borderSubtle, CircleShape)
                .clickable(role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            ChatIcon(unread = count > 0, contentDescription = description)
        }
        CountBadge(count = count, modifier = Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-4).dp))
    }
}

@Composable
private fun BadgedHeaderIcon(
    icon: ImageVector,
    contentDescription: String,
    showDot: Boolean,
    onClick: () -> Unit
) {
    val colors = ZolieTheme.colors
    Box {
        ZolieHeaderIconButton(
            icon = icon,
            onClick = onClick,
            contentDescription = contentDescription
        )
        if (showDot) {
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
}

@Composable
private fun GuestHomeHeader(
    onSearchClick: () -> Unit,
    onLogInClick: () -> Unit
) {
    val colors = ZolieTheme.colors

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ZolieLogo(size = 34.dp)
        Spacer(modifier = Modifier.width(ZolieSpacing.sm))
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineSmall.copy(
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.ExtraBold
            ),
            color = colors.brandPrimary,
            modifier = Modifier.weight(1f)
        )
        ZolieHeaderIconButton(
            icon = ZolieIcons.Search,
            onClick = onSearchClick,
            contentDescription = stringResource(R.string.a11y_search)
        )
        Spacer(modifier = Modifier.width(ZolieSpacing.sm))
        ZolieButton(
            text = stringResource(R.string.welcome_log_in),
            onClick = onLogInClick,
            style = ZolieButtonStyle.Primary,
            size = ZolieButtonSize.Small
        )
    }
}

@Composable
private fun HomeTabBar(selected: HomeTab, onSelect: (HomeTab) -> Unit) {
    val colors = ZolieTheme.colors
    val count = HomeTab.entries.size
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(colors.surfaceDefault)
            .border(1.dp, colors.borderSubtle, CircleShape)
            .padding(ZolieSpacing.xs)
    ) {
        val slot = maxWidth / count
        val offset by animateDpAsState(
            targetValue = slot * selected.ordinal,
            animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
            label = "homeTabIndicator"
        )
        Box(
            Modifier
                .offset { IntOffset(offset.roundToPx(), 0) }
                .width(slot)
                .height(48.dp)
                .clip(CircleShape)
                .background(colors.brandPrimary)
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            HomeTab.entries.forEach { tab ->
                FeedFilterItem(
                    label = stringResource(
                        when (tab) {
                            HomeTab.FOR_YOU -> R.string.home_tab_for_you
                            HomeTab.FOLLOWING -> R.string.action_following
                            HomeTab.NEARBY -> R.string.home_tab_nearby
                        }
                    ),
                    selected = selected == tab,
                    onClick = { onSelect(tab) },
                    leadingIcon = if (tab == HomeTab.NEARBY) ZolieIcons.LocationOn else null,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun FeedFilterItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null
) {
    val colors = ZolieTheme.colors
    val content by animateColorAsState(
        targetValue = if (selected) colors.brandOnPrimary else colors.textSecondary,
        animationSpec = tween(ZolieMotion.FAST_MS),
        label = "feedFilterContent"
    )
    Row(
        modifier = modifier
            .clip(CircleShape)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = content,
            maxLines = 1
        )
    }
}

/** Post card for screens that keep their own post list (the profile). */
@Composable
fun HomePostCard(
    post: PostDto,
    isKhmer: Boolean,
    onLikeClick: () -> Unit,
    onSelectReaction: (String) -> Unit = { onLikeClick() },
    onCommentClick: () -> Unit,
    onShareClick: () -> Unit,
    onBookmarkClick: () -> Unit,
    onVotePollOption: (String) -> Unit,
    onDeleteClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    onAuthorClick: (() -> Unit)? = null
) {
    var menuOpen by rememberSaveable(post.id) { mutableStateOf(false) }
    var confirmDelete by rememberSaveable(post.id) { mutableStateOf(false) }
    PostCard(
        post = post,
        callbacks = PostCardCallbacks(
            onQuickReact = onLikeClick,
            onReact = onSelectReaction,
            onComment = onCommentClick,
            onShare = onShareClick,
            onSave = onBookmarkClick,
            onVote = onVotePollOption,
            onMenu = if (onDeleteClick != null) ({ menuOpen = true }) else null,
            onAuthor = onAuthorClick
        ),
        modifier = modifier,
        showPinned = true
    )
    if (menuOpen) {
        FeedSheet(snackbar = null, onDismiss = { menuOpen = false }) {
            MenuRow(Icons.Outlined.DeleteOutline, stringResource(R.string.feed_delete), danger = true) {
                menuOpen = false
                confirmDelete = true
            }
            Spacer(Modifier.height(ZolieSpacing.md))
        }
    }
    if (confirmDelete && onDeleteClick != null) {
        ConfirmDialog(
            title = stringResource(R.string.feed_delete_post_title),
            body = stringResource(R.string.feed_delete_post_body),
            confirmLabel = stringResource(R.string.feed_delete),
            onConfirm = onDeleteClick,
            onDismiss = { confirmDelete = false }
        )
    }
}

private const val SCROLL_JUMP_ITEMS = 6
