package com.zolie.app.feature.profile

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.DeletionPendingCard
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonSize
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.components.ZolieEmptyState
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.di.AppContainer
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.dto.CollectionDto
import com.zolie.app.core.network.dto.MeDto
import com.zolie.app.core.network.dto.NotificationTypeValues
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.network.dto.ReelDto
import com.zolie.app.core.network.dto.SavedItemDto
import com.zolie.app.core.network.dto.SavedTypeValues
import com.zolie.app.core.network.resolveMessage
import com.zolie.app.core.realtime.RealtimeEvent
import com.zolie.app.core.ui.CursorPager
import com.zolie.app.core.ui.EmptySpec
import com.zolie.app.core.ui.UiState
import com.zolie.app.core.ui.ZoliePullRefresh
import com.zolie.app.core.ui.toUiState
import com.zolie.app.feature.people.AddToCollectionSheet
import com.zolie.app.feature.people.CollectionNameDialog
import com.zolie.app.feature.people.CollectionRow
import com.zolie.app.feature.people.InlineError
import com.zolie.app.feature.people.LoadMoreEffect
import com.zolie.app.feature.people.LocalPeopleHost
import com.zolie.app.feature.people.MediaTile
import com.zolie.app.feature.people.MessageEffect
import com.zolie.app.feature.people.NewCollectionRow
import com.zolie.app.feature.people.PagerErrorEffect
import com.zolie.app.feature.people.PeopleRepository
import com.zolie.app.feature.people.PeopleViewModel
import com.zolie.app.feature.people.PillTabs
import com.zolie.app.feature.people.ProfileBarButton
import com.zolie.app.feature.people.ProfileContentRepository
import com.zolie.app.feature.people.ProfileHeader
import com.zolie.app.feature.people.ProfileHero
import com.zolie.app.feature.people.ProfileTabs
import com.zolie.app.feature.people.ProfileTopBar
import com.zolie.app.feature.people.UserRowsSkeleton
import com.zolie.app.feature.people.emptySpec
import com.zolie.app.feature.people.followFeedSync
import com.zolie.app.feature.people.fullWidthItem
import com.zolie.app.feature.people.isCoveringShell
import com.zolie.app.feature.people.key
import com.zolie.app.feature.people.mediaGrid
import com.zolie.app.feature.people.peopleRepository
import com.zolie.app.feature.people.profileContentRepository
import com.zolie.app.feature.people.rememberHeroProgress
import com.zolie.app.feature.people.rememberTabsPinned
import com.zolie.app.feature.people.shareText
import com.zolie.app.feature.people.toHeader
import com.zolie.app.feature.people.toTile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.launch

enum class MyProfileTab { POSTS, CLIPS, SAVED, COLLECTIONS }

class MyProfileViewModel(
    private val userId: String,
    private val content: ProfileContentRepository,
    private val people: PeopleRepository,
    events: Flow<RealtimeEvent>
) : PeopleViewModel() {
    val posts = CursorPager<PostDto, String>(viewModelScope, { it.id }) { content.posts(userId, it) }
    val clips = CursorPager<ReelDto, String>(viewModelScope, { it.id }) { content.clips(userId, it) }
    val savedPosts = CursorPager<SavedItemDto, String>(viewModelScope, { it.key() }) { content.saved(SavedTypeValues.POST, it) }
    val savedClips = CursorPager<SavedItemDto, String>(viewModelScope, { it.key() }) { content.saved(SavedTypeValues.REEL, it) }
    var collections by mutableStateOf<UiState<List<CollectionDto>>>(UiState.Loading)
        private set

    /** People waiting for an answer: the number on the first page, and whether there are more. */
    var pendingRequests by mutableStateOf(0)
        private set
    var morePendingRequests by mutableStateOf(false)
        private set

    private val stopSync = posts.followFeedSync { userId }

    override fun onCleared() {
        stopSync()
        super.onCleared()
    }

    init {
        posts.refresh()
        clips.refresh()
        viewModelScope.launch {
            events.filterIsInstance<RealtimeEvent.ReelStatus>().collect { clips.refresh() }
        }
        viewModelScope.launch {
            events.filterIsInstance<RealtimeEvent.Notification>().collect {
                if (it.notification.type == NotificationTypeValues.FOLLOW_REQUEST) loadRequests()
            }
        }
    }

    fun refresh(tab: MyProfileTab) {
        when (tab) {
            MyProfileTab.POSTS -> posts.refresh()
            MyProfileTab.CLIPS -> clips.refresh()
            MyProfileTab.SAVED -> {
                savedPosts.refresh()
                savedClips.refresh()
            }
            MyProfileTab.COLLECTIONS -> loadCollections()
        }
    }

    fun loadRequests() {
        viewModelScope.launch {
            when (val result = people.followRequests(null)) {
                is ApiResult.Success -> {
                    pendingRequests = result.data.items.size
                    morePendingRequests = result.data.nextCursor != null
                }
                is ApiResult.Failure -> showError(result.error)
            }
        }
    }

    fun loadCollections() {
        viewModelScope.launch {
            when (val result = content.collections()) {
                is ApiResult.Success -> collections = result.data.toUiState()
                is ApiResult.Failure ->
                    if (collections is UiState.Content) showError(result.error) else collections = UiState.Error(result.error)
            }
        }
    }

    fun createCollection(name: String) {
        viewModelScope.launch {
            when (val result = content.createCollection(name)) {
                is ApiResult.Success -> {
                    val current = (collections as? UiState.Content)?.data.orEmpty()
                    collections = (listOf(result.data) + current).toUiState()
                }
                is ApiResult.Failure -> showError(result.error)
            }
        }
    }

    fun onAddedToCollection() {
        showText(R.string.people_added_to_collection)
        loadCollections()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    me: MeDto?,
    container: AppContainer,
    postsRefreshKey: Int,
    onRequireAuth: () -> Unit,
    onEditProfile: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    highlights: @Composable () -> Unit = {},
    scrollToTopKey: Int = 0
) {
    val colors = ZolieTheme.colors
    if (me == null) {
        ZolieEmptyState(
            icon = ZolieIcons.Person,
            title = stringResource(R.string.me_guest_title),
            subtitle = stringResource(R.string.me_guest_body),
            actionLabel = stringResource(R.string.welcome_log_in),
            onAction = onRequireAuth,
            modifier = modifier.background(colors.surfaceBackground).padding(bottom = 110.dp)
        )
        return
    }

    val host = LocalPeopleHost.current
    val context = LocalContext.current
    val contentRepository = remember(container) { container.profileContentRepository() }
    val viewModel = viewModel(key = "my-profile-${me.id}") {
        MyProfileViewModel(me.id, contentRepository, container.peopleRepository(), container.realtime.events)
    }
    MessageEffect(viewModel)
    PagerErrorEffect(viewModel.posts)
    PagerErrorEffect(viewModel.clips)
    PagerErrorEffect(viewModel.savedPosts)
    PagerErrorEffect(viewModel.savedClips)

    var tab by rememberSaveable { mutableStateOf(MyProfileTab.POSTS) }
    var savedClips by rememberSaveable { mutableStateOf(false) }
    var newCollection by rememberSaveable { mutableStateOf(false) }
    var addTile by remember { mutableStateOf<MediaTile?>(null) }
    var seenRefreshKey by rememberSaveable { mutableStateOf(postsRefreshKey) }

    LaunchedEffect(postsRefreshKey) {
        if (postsRefreshKey != seenRefreshKey) {
            seenRefreshKey = postsRefreshKey
            viewModel.posts.refresh()
        }
    }
    // Saved items, collections and requests change on other screens, so read them again when we come back.
    val covered = host.isCoveringShell()
    LaunchedEffect(tab, covered) {
        if (!covered && (tab == MyProfileTab.SAVED || tab == MyProfileTab.COLLECTIONS)) viewModel.refresh(tab)
    }
    LaunchedEffect(covered) { if (!covered) viewModel.loadRequests() }

    val pager: CursorPager<*, *>? = when (tab) {
        MyProfileTab.POSTS -> viewModel.posts
        MyProfileTab.CLIPS -> viewModel.clips
        MyProfileTab.SAVED -> if (savedClips) viewModel.savedClips else viewModel.savedPosts
        MyProfileTab.COLLECTIONS -> null
    }
    val gridState = rememberLazyGridState()
    LaunchedEffect(scrollToTopKey) {
        if (scrollToTopKey > 0) {
            if (gridState.firstVisibleItemIndex > 18) gridState.scrollToItem(18)
            gridState.animateScrollToItem(0)
        }
    }
    if (pager != null) LoadMoreEffect(gridState, pager)

    val noPosts = emptySpec(ZolieIcons.GridOn, R.string.profile_new_title, R.string.profile_new_body)
    val noClips = EmptySpec(
        icon = ZolieIcons.VideoLibrary,
        title = stringResource(R.string.people_my_no_clips_title),
        subtitle = stringResource(R.string.people_my_no_clips_body),
        actionLabel = stringResource(R.string.people_clip_new),
        onAction = { host.openClipUpload() }
    )
    val noSaved = emptySpec(ZolieIcons.Bookmark, R.string.people_saved_empty_title, R.string.people_saved_empty_body)
    val shareMessage = stringResource(R.string.profile_share_text, me.username)

    var pull by remember { mutableFloatStateOf(0f) }
    var refreshingHeader by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val tabs = listOf(
        MyProfileTab.POSTS to stringResource(R.string.profile_posts),
        MyProfileTab.CLIPS to stringResource(R.string.tab_clips),
        MyProfileTab.SAVED to stringResource(R.string.people_tab_saved),
        MyProfileTab.COLLECTIONS to stringResource(R.string.people_tab_collections)
    )
    Box(modifier.fillMaxSize().background(colors.surfaceBackground)) {
        ZoliePullRefresh(
            isRefreshing = pager?.isRefreshing == true || refreshingHeader,
            failed = pager?.refreshFailed == true,
            onRefresh = {
                viewModel.refresh(tab)
                viewModel.loadRequests()
                refreshingHeader = true
                scope.launch {
                    container.sessionManager.refreshSession()
                    refreshingHeader = false
                }
            },
            onPullOffset = { pull = it },
            modifier = Modifier.fillMaxSize()
        ) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                state = gridState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 120.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                fullWidthItem("header") {
                    ProfileHero(
                        data = me.toHeader(),
                        pullPx = pull,
                        onFollowers = { host.openFollows(me.id, me.username, following = false) },
                        onFollowing = { host.openFollows(me.id, me.username, following = true) },
                        highlights = highlights,
                        banner = {
                            DeletionBanner(me, container)
                            if (viewModel.pendingRequests > 0) {
                                RequestsCard(viewModel.pendingRequests, viewModel.morePendingRequests, host::openFollowRequests)
                            }
                            ProfileChecklist(me, onEditProfile)
                        }
                    ) {
                        ZolieButton(
                            text = stringResource(R.string.profile_edit),
                            onClick = onEditProfile,
                            style = ZolieButtonStyle.Primary,
                            size = ZolieButtonSize.Small,
                            leadingIcon = { Icon(ZolieIcons.Edit, null, modifier = Modifier.size(16.dp)) }
                        )
                        ZolieButton(
                            text = stringResource(R.string.profile_share),
                            onClick = { context.shareText(shareMessage) },
                            style = ZolieButtonStyle.Tonal,
                            size = ZolieButtonSize.Small
                        )
                    }
                }
                fullWidthItem("tabs") { ProfileTabs(tabs, tab, { tab = it }) }
                when (tab) {
                    MyProfileTab.POSTS ->
                        mediaGrid(viewModel.posts, tall = false, empty = noPosts, toTile = { it.toTile() }, isHidden = host::isDeleted)
                    MyProfileTab.CLIPS ->
                        mediaGrid(viewModel.clips, tall = true, empty = noClips, toTile = { it.toTile() }, isHidden = host::isDeleted)
                    MyProfileTab.SAVED -> {
                        fullWidthItem("saved-type") { SavedTypeRow(savedClips) { savedClips = it } }
                        mediaGrid(
                            if (savedClips) viewModel.savedClips else viewModel.savedPosts,
                            tall = savedClips, empty = noSaved, toTile = { it.toTile() }, isHidden = host::isDeleted,
                            onLongClick = { addTile = it }
                        )
                    }
                    MyProfileTab.COLLECTIONS -> collections(
                        viewModel.collections,
                        onNew = { newCollection = true },
                        onOpen = { host.openCollection(it.id, it.name) },
                        onRetry = viewModel::loadCollections
                    )
                }
            }
        }
        val progress by rememberHeroProgress(gridState)
        val pinned by rememberTabsPinned(gridState, "tabs")
        Column(Modifier.fillMaxWidth()) {
            ProfileTopBar(
                progress = progress,
                title = me.displayName,
                avatarUrl = me.avatarUrl,
                actions = {
                    ProfileBarButton(ZolieIcons.PersonAdd, stringResource(R.string.people_suggested_title), progress, host::openSuggested)
                    ProfileBarButton(ZolieIcons.Settings, stringResource(R.string.settings_title), progress, onOpenSettings)
                }
            )
            if (pinned) ProfileTabs(tabs, tab, { tab = it })
        }
    }

    if (newCollection) {
        CollectionNameDialog(
            stringResource(R.string.people_new_collection), initial = "",
            onSave = viewModel::createCollection, onDismiss = { newCollection = false }
        )
    }
    addTile?.let { tile ->
        AddToCollectionSheet(tile, contentRepository, onAdded = viewModel::onAddedToCollection, onDismiss = { addTile = null })
    }
}

private fun LazyGridScope.collections(
    state: UiState<List<CollectionDto>>,
    onNew: () -> Unit,
    onOpen: (CollectionDto) -> Unit,
    onRetry: () -> Unit
) {
    when (state) {
        UiState.Loading -> fullWidthItem("collections-loading") { UserRowsSkeleton(count = 4) }
        is UiState.Error -> fullWidthItem("collections-error") { InlineError(state.error, onRetry = onRetry) }
        UiState.Empty -> {
            fullWidthItem("collections-new") { NewCollectionRow(onNew) }
            fullWidthItem("collections-hint") {
                Text(
                    stringResource(R.string.people_collections_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = ZolieTheme.colors.textSecondary,
                    modifier = Modifier.padding(ZolieSpacing.lg)
                )
            }
        }
        is UiState.Content -> {
            fullWidthItem("collections-new") { NewCollectionRow(onNew) }
            items(state.data, key = { "collection-${it.id}" }, span = { GridItemSpan(maxLineSpan) }) {
                CollectionRow(it) { onOpen(it) }
            }
        }
    }
}

@Composable
private fun SavedTypeRow(clips: Boolean, onChange: (Boolean) -> Unit) {
    Column(Modifier.padding(horizontal = ZolieSpacing.lg).padding(bottom = ZolieSpacing.md)) {
        PillTabs(
            tabs = listOf(false to stringResource(R.string.profile_posts), true to stringResource(R.string.tab_clips)),
            selected = clips,
            onSelect = onChange
        )
        Spacer(Modifier.height(ZolieSpacing.sm))
        Text(
            stringResource(R.string.people_saved_private),
            style = MaterialTheme.typography.bodySmall,
            color = ZolieTheme.colors.textTertiary
        )
    }
}

@Composable
private fun RequestsCard(count: Int, more: Boolean, onClick: () -> Unit) {
    val colors = ZolieTheme.colors
    Spacer(Modifier.height(ZolieSpacing.md))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ZolieRadius.lg))
            .background(colors.brandPrimaryContainer)
            .clickable(onClick = onClick)
            .heightIn(min = 52.dp)
            .padding(horizontal = ZolieSpacing.lg),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(ZolieIcons.PersonAdd, null, tint = colors.brandPrimary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(ZolieSpacing.md))
        Text(
            stringResource(R.string.people_requests_count, if (more) "$count+" else "$count"),
            style = MaterialTheme.typography.titleSmall,
            color = colors.brandOnPrimaryContainer,
            modifier = Modifier.weight(1f)
        )
        Icon(Icons.Rounded.ChevronRight, null, tint = colors.brandPrimary)
    }
}

@Composable
private fun DeletionBanner(me: MeDto, container: AppContainer) {
    if (me.deleteAfter.isNullOrBlank()) return
    val host = LocalPeopleHost.current
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    var cancelling by remember { mutableStateOf(false) }
    Spacer(Modifier.height(ZolieSpacing.lg))
    DeletionPendingCard(
        deleteAfter = me.deleteAfter.substringBefore("T"),
        loading = cancelling,
        onCancelDeletion = {
            if (cancelling) return@DeletionPendingCard
            cancelling = true
            scope.launch {
                when (val result = container.authRepository.cancelAccountDeletion()) {
                    is ApiResult.Success -> {
                        container.sessionManager.refreshSession()
                        host.showMessage(resources.getString(R.string.profile_deletion_cancelled))
                    }
                    is ApiResult.Failure -> host.showMessage(result.error.resolveMessage(context))
                }
                cancelling = false
            }
        }
    )
}

/** Shown until the profile has a photo, a bio and at least one place. */
@Composable
private fun ProfileChecklist(me: MeDto, onEditProfile: () -> Unit) {
    val steps = listOf(
        R.string.profile_checklist_photo to !me.avatarUrl.isNullOrBlank(),
        R.string.profile_checklist_bio to !me.bio.isNullOrBlank(),
        R.string.profile_checklist_places to me.favoritePlaces.isNotEmpty()
    )
    if (steps.all { it.second }) return
    val colors = ZolieTheme.colors
    val shape = RoundedCornerShape(ZolieRadius.lg)
    Spacer(Modifier.height(ZolieSpacing.lg))
    Column(
        Modifier.fillMaxWidth().clip(shape).background(colors.brandPrimaryContainer.copy(alpha = 0.45f))
            .padding(vertical = ZolieSpacing.md)
    ) {
        Text(
            stringResource(R.string.profile_checklist_title), style = MaterialTheme.typography.titleSmall,
            color = colors.textPrimary, modifier = Modifier.padding(horizontal = ZolieSpacing.lg)
        )
        steps.forEach { (label, done) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !done, onClick = onEditProfile)
                    .heightIn(min = 48.dp)
                    .padding(horizontal = ZolieSpacing.lg),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    if (done) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked, null,
                    tint = if (done) colors.statusSuccess else colors.textTertiary, modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(ZolieSpacing.md))
                Text(
                    stringResource(label), style = MaterialTheme.typography.bodyMedium,
                    color = if (done) colors.textTertiary else colors.textPrimary
                )
            }
        }
    }
}
