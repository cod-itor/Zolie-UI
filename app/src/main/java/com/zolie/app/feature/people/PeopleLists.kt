package com.zolie.app.feature.people

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material.icons.outlined.PersonAddAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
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
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.FollowStatusValues
import com.zolie.app.core.network.dto.NotificationTypeValues
import com.zolie.app.core.network.dto.SuggestionItemDto
import com.zolie.app.core.network.dto.SuggestionReasonValues
import com.zolie.app.core.network.dto.UserSummaryDto
import com.zolie.app.core.realtime.RealtimeEvent
import com.zolie.app.core.ui.CursorPager
import com.zolie.app.core.ui.EmptySpec
import com.zolie.app.core.ui.UiState
import com.zolie.app.core.ui.ZoliePullRefresh
import com.zolie.app.core.ui.ZolieStateContent
import com.zolie.app.core.ui.callingName
import com.zolie.app.core.ui.toUiState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.launch

/** A pager of people whose follow statuses feed the shared [FollowStore]. */
fun peoplePager(
    viewModel: PeopleViewModel,
    follows: FollowStore,
    load: suspend (String?) -> ApiResult<CursorPageDto<UserSummaryDto>>
) = CursorPager<UserSummaryDto, String>(viewModel.viewModelScope, { it.id }) { cursor ->
    load(cursor).alsoSuccess { follows.absorb(it.items) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserPagerList(
    pager: CursorPager<UserSummaryDto, String>,
    empty: EmptySpec,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(vertical = ZolieSpacing.sm),
    trailing: @Composable (UserSummaryDto) -> Unit = { FollowButton(it) }
) {
    PagerErrorEffect(pager)
    ZolieStateContent(
        state = pager.state,
        onRetry = { pager.refresh() },
        empty = empty,
        loading = { UserRowsSkeleton() },
        modifier = modifier.fillMaxSize()
    ) { users ->
        ZoliePullRefresh(isRefreshing = pager.isRefreshing, failed = pager.refreshFailed, onRefresh = { pager.refresh() }) {
            val listState = rememberLazyListState()
            LoadMoreEffect(listState, pager)
            LazyColumn(state = listState, contentPadding = contentPadding, modifier = Modifier.fillMaxSize()) {
                items(users, key = { it.id }) { user ->
                    UserRow(user, modifier = Modifier.animateItem(), trailing = { trailing(user) })
                }
                item(key = "more") { LoadingMoreFooter(pager.isLoadingMore) }
            }
        }
    }
}

// Followers and following

class FollowsViewModel(
    userId: String,
    private val repository: PeopleRepository,
    follows: FollowStore,
    private val onFollowerRemoved: () -> Unit
) : PeopleViewModel() {
    val followers = peoplePager(this, follows) { repository.followers(userId, it) }
    val following = peoplePager(this, follows) { repository.following(userId, it) }

    init {
        followers.refresh()
        following.refresh()
    }

    fun removeFollower(user: UserSummaryDto) {
        val before = followers.items
        followers.remove(user.id)
        viewModelScope.launch {
            when (val result = repository.removeFollower(user.id)) {
                is ApiResult.Success -> {
                    onFollowerRemoved()
                    showText(R.string.people_follower_removed, callingName(user.displayName))
                }
                is ApiResult.Failure -> {
                    followers.update { now -> restoreAt(now, user, before.indexOf(user)) }
                    showError(result.error)
                }
            }
        }
    }
}

/** Puts an item back where it was after a failed removal, keeping anything loaded since. */
fun <T> restoreAt(current: List<T>, item: T, index: Int): List<T> =
    if (item in current) current else current.toMutableList().apply { add(index.coerceIn(0, size), item) }

@Composable
fun FollowsScreen(
    userId: String,
    username: String,
    startOnFollowing: Boolean,
    container: AppContainer,
    onBack: () -> Unit
) {
    val host = LocalPeopleHost.current
    val viewModel = viewModel {
        FollowsViewModel(userId, container.peopleRepository(), host.follows) {
            host.me?.let { me ->
                container.sessionManager.updateCachedMe(me.copy(followerCount = (me.followerCount - 1).coerceAtLeast(0)))
            }
        }
    }
    MessageEffect(viewModel)
    val isMine = userId == host.me?.id
    var removing by remember { mutableStateOf<UserSummaryDto?>(null) }
    val pagerState = rememberPagerState(initialPage = if (startOnFollowing) 1 else 0) { 2 }
    val scope = rememberCoroutineScope()

    PeopleScaffold(title = username, onBack = onBack) {
        Column {
            PillTabs(
                tabs = listOf(0 to stringResource(R.string.profile_followers), 1 to stringResource(R.string.profile_following)),
                selected = pagerState.targetPage,
                onSelect = { scope.launch { pagerState.animateScrollToPage(it) } },
                modifier = Modifier.padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.sm)
            )
            HorizontalPager(pagerState, modifier = Modifier.weight(1f)) { page ->
                if (page == 0) {
                    UserPagerList(
                        viewModel.followers,
                        emptySpec(Icons.Outlined.PeopleOutline, R.string.people_no_followers_title, R.string.people_no_followers_body)
                    ) { user ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FollowButton(user, followsMe = isMine)
                            if (isMine) {
                                IconButton(onClick = { removing = user }) {
                                    Icon(
                                        Icons.Outlined.Close,
                                        contentDescription = stringResource(R.string.people_a11y_remove_follower, user.displayName),
                                        tint = ZolieTheme.colors.textTertiary
                                    )
                                }
                            }
                        }
                    }
                } else {
                    UserPagerList(
                        viewModel.following,
                        emptySpec(Icons.Outlined.PeopleOutline, R.string.people_no_following_title, R.string.people_no_following_body)
                    )
                }
            }
        }
    }

    removing?.let { user ->
        ConfirmDialog(
            title = stringResource(R.string.people_remove_follower_title, callingName(user.displayName)),
            body = stringResource(R.string.people_remove_follower_body),
            confirmLabel = stringResource(R.string.people_remove),
            onConfirm = { viewModel.removeFollower(user) },
            onDismiss = { removing = null }
        )
    }
}

// Follow requests

class FollowRequestsViewModel(
    private val repository: PeopleRepository,
    follows: FollowStore,
    events: Flow<RealtimeEvent>,
    private val onAccepted: () -> Unit
) : PeopleViewModel() {
    val requests = peoplePager(this, follows) { repository.followRequests(it) }

    init {
        requests.refresh()
        viewModelScope.launch {
            events.filterIsInstance<RealtimeEvent.Notification>().collect {
                if (it.notification.type == NotificationTypeValues.FOLLOW_REQUEST) requests.refresh()
            }
        }
    }

    fun answer(user: UserSummaryDto, accept: Boolean) {
        val index = requests.items.indexOf(user)
        if (index < 0) return
        requests.remove(user.id)
        viewModelScope.launch {
            when (val result = if (accept) repository.acceptRequest(user.id) else repository.declineRequest(user.id)) {
                is ApiResult.Success -> if (accept) {
                    onAccepted()
                    showText(R.string.people_request_accepted, callingName(user.displayName))
                }
                is ApiResult.Failure -> {
                    requests.update { restoreAt(it, user, index) }
                    showError(result.error)
                }
            }
        }
    }
}

@Composable
fun FollowRequestsScreen(container: AppContainer, onBack: () -> Unit) {
    val host = LocalPeopleHost.current
    val viewModel = viewModel {
        FollowRequestsViewModel(container.peopleRepository(), host.follows, container.realtime.events) {
            host.me?.let { container.sessionManager.updateCachedMe(it.copy(followerCount = it.followerCount + 1)) }
        }
    }
    MessageEffect(viewModel)
    PeopleScaffold(title = stringResource(R.string.people_requests_title), onBack = onBack) {
        UserPagerList(
            viewModel.requests,
            emptySpec(Icons.Outlined.PersonAddAlt, R.string.people_requests_empty_title, R.string.people_requests_empty_body)
        ) { user ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.xs)) {
                ZolieButton(
                    text = stringResource(R.string.people_accept),
                    onClick = { viewModel.answer(user, accept = true) },
                    size = ZolieButtonSize.Small
                )
                IconButton(onClick = { viewModel.answer(user, accept = false) }) {
                    Icon(
                        Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.people_a11y_decline, user.displayName),
                        tint = ZolieTheme.colors.textSecondary
                    )
                }
            }
        }
    }
}

// Suggested people

class SuggestedPeopleViewModel(
    private val repository: PeopleRepository,
    private val follows: FollowStore,
    private val limit: Int
) : PeopleViewModel() {
    var state by mutableStateOf<UiState<List<SuggestionItemDto>>>(UiState.Loading)
        private set
    var isFollowingAll by mutableStateOf(false)
        private set

    init {
        load()
    }

    fun load() {
        state = UiState.Loading
        viewModelScope.launch {
            state = when (val result = repository.suggested(limit)) {
                is ApiResult.Success -> {
                    follows.absorb(result.data.items.map { it.user })
                    result.data.items.distinctBy { it.user.id }.toUiState()
                }
                is ApiResult.Failure -> UiState.Error(result.error)
            }
        }
    }

    fun followAll() {
        val items = (state as? UiState.Content)?.data ?: return
        val ids = items.map { it.user }.filter { follows.status(it.id, it.followStatus) == FollowStatusValues.NONE }.map { it.id }
        if (ids.isEmpty() || isFollowingAll) return
        isFollowingAll = true
        viewModelScope.launch {
            when (val result = follows.followMany(ids)) {
                is ApiResult.Success -> showText(R.string.people_followed_all, ids.size)
                is ApiResult.Failure -> showError(result.error)
            }
            isFollowingAll = false
        }
    }
}

/** Why someone is suggested. The server only writes English labels, so Khmer uses our own text. */
@Composable
fun suggestionReason(item: SuggestionItemDto): String {
    val mutual = item.mutualName?.let(::callingName)
    if (item.reason == SuggestionReasonValues.MUTUAL && mutual != null) {
        val others = (item.mutualCount ?: 1L) - 1
        return if (others > 0) {
            stringResource(R.string.people_followed_by_others, mutual, others)
        } else {
            stringResource(R.string.people_followed_by, mutual)
        }
    }
    if (!isKhmerLocale() && !item.reasonLabel.isNullOrBlank()) return item.reasonLabel
    return stringResource(
        when (item.reason) {
            SuggestionReasonValues.INTEREST -> R.string.people_reason_interest
            SuggestionReasonValues.NEARBY -> R.string.people_reason_nearby
            SuggestionReasonValues.MUTUAL -> R.string.people_reason_mutual
            SuggestionReasonValues.FOLLOWS_YOU -> R.string.people_follows_you
            else -> R.string.people_reason_popular
        }
    )
}

@Composable
fun SuggestedPeopleScreen(container: AppContainer, onBack: () -> Unit) {
    val host = LocalPeopleHost.current
    val viewModel = viewModel { SuggestedPeopleViewModel(container.peopleRepository(), host.follows, limit = 30) }
    MessageEffect(viewModel)
    PeopleScaffold(title = stringResource(R.string.people_suggested_title), onBack = onBack) {
        ZolieStateContent(
            state = viewModel.state,
            onRetry = viewModel::load,
            empty = emptySpec(Icons.Outlined.PeopleOutline, R.string.people_suggested_empty_title, R.string.people_suggested_empty_body),
            loading = { UserRowsSkeleton() }
        ) { items ->
            val anyLeft = items.any { host.follows.status(it.user.id, it.user.followStatus) == FollowStatusValues.NONE }
            Column {
                LazyColumn(Modifier.weight(1f)) {
                    items(items, key = { it.user.id }) { UserRow(it.user, subtitle = suggestionReason(it)) }
                }
                ZolieButton(
                    text = stringResource(R.string.people_follow_all),
                    onClick = viewModel::followAll,
                    enabled = anyLeft,
                    loading = viewModel.isFollowingAll,
                    style = ZolieButtonStyle.Primary,
                    size = ZolieButtonSize.Pill,
                    modifier = Modifier.fillMaxWidth().padding(ZolieSpacing.lg)
                )
            }
        }
    }
}
