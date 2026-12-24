package com.zolie.app.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material.icons.outlined.PersonOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.zolie.app.core.network.dto.MuteDto
import com.zolie.app.core.network.dto.UserSummaryDto
import com.zolie.app.core.ui.CursorPager
import com.zolie.app.core.ui.OptimisticToggles
import com.zolie.app.core.ui.UiState
import com.zolie.app.core.ui.ZolieStateContent
import com.zolie.app.core.ui.toUiState
import com.zolie.app.feature.people.LoadMoreEffect
import com.zolie.app.feature.people.LoadingMoreFooter
import com.zolie.app.feature.people.LocalPeopleHost
import com.zolie.app.feature.people.MessageEffect
import com.zolie.app.feature.people.PagerErrorEffect
import com.zolie.app.feature.people.PeopleRepository
import com.zolie.app.feature.people.PeopleScaffold
import com.zolie.app.feature.people.PeopleViewModel
import com.zolie.app.feature.people.PillTabs
import com.zolie.app.feature.people.UserRow
import com.zolie.app.feature.people.UserRowsSkeleton
import com.zolie.app.feature.people.emptySpec
import com.zolie.app.feature.people.peopleRepository
import com.zolie.app.feature.people.restoreAt
import kotlinx.coroutines.launch

enum class PeopleListKind { CLOSE_FRIENDS, BLOCKED, MUTED, RESTRICTED }

/** Someone in a safety list; [mute] is set only in the muted list. */
data class ListedPerson(val user: UserSummaryDto, val mute: MuteDto? = null)

class SafetyListViewModel(private val kind: PeopleListKind, private val repository: PeopleRepository) : PeopleViewModel() {
    val people = CursorPager<ListedPerson, String>(viewModelScope, { it.user.id }) { load(it) }

    init {
        people.refresh()
    }

    private suspend fun load(cursor: String?): ApiResult<CursorPageDto<ListedPerson>> = when (kind) {
        PeopleListKind.MUTED -> repository.muted(cursor).mapItems { ListedPerson(it.user, it) }
        PeopleListKind.RESTRICTED -> repository.restricted(cursor).mapItems { ListedPerson(it) }
        PeopleListKind.BLOCKED -> repository.blocked(cursor).mapItems { ListedPerson(it) }
        PeopleListKind.CLOSE_FRIENDS -> repository.closeFriends(cursor).mapItems { ListedPerson(it) }
    }

    /** Takes someone off the list right away and puts them back if the server says no. */
    fun undo(person: ListedPerson) {
        val id = person.user.id
        val index = people.items.indexOfFirst { it.user.id == id }
        if (index < 0) return
        people.remove(id)
        viewModelScope.launch {
            val result = when (kind) {
                PeopleListKind.MUTED -> repository.unmute(id)
                PeopleListKind.RESTRICTED -> repository.setRestricted(id, false)
                PeopleListKind.BLOCKED -> repository.setBlocked(id, false)
                PeopleListKind.CLOSE_FRIENDS -> repository.setCloseFriend(id, false)
            }
            when (result) {
                is ApiResult.Success -> showText(
                    when (kind) {
                        PeopleListKind.MUTED -> R.string.people_unmuted_done
                        PeopleListKind.RESTRICTED -> R.string.people_unrestricted_done
                        PeopleListKind.BLOCKED -> R.string.people_unblocked_done
                        PeopleListKind.CLOSE_FRIENDS -> R.string.people_close_removed
                    },
                    person.user.displayName
                )
                is ApiResult.Failure -> {
                    people.update { restoreAt(it, person, index) }
                    showError(result.error)
                }
            }
        }
    }
}

private fun <A, B> ApiResult<CursorPageDto<A>>.mapItems(transform: (A) -> B): ApiResult<CursorPageDto<B>> = when (this) {
    is ApiResult.Success -> ApiResult.Success(CursorPageDto(items = data.items.map(transform), nextCursor = data.nextCursor))
    is ApiResult.Failure -> this
}

@Composable
fun PeopleListScreen(kind: PeopleListKind, container: AppContainer, onBack: () -> Unit) {
    if (kind == PeopleListKind.CLOSE_FRIENDS) {
        CloseFriendsScreen(container, onBack)
        return
    }
    val viewModel = viewModel { SafetyListViewModel(kind, container.peopleRepository()) }
    MessageEffect(viewModel)
    PagerErrorEffect(viewModel.people)
    val title: Int
    val note: Int
    val action: Int
    when (kind) {
        PeopleListKind.MUTED -> {
            title = R.string.people_muted_title
            note = R.string.people_muted_note
            action = R.string.people_unmute
        }
        PeopleListKind.RESTRICTED -> {
            title = R.string.people_restricted_title
            note = R.string.people_restricted_note
            action = R.string.people_unrestrict
        }
        else -> {
            title = R.string.settings_blocked
            note = R.string.people_blocked_note
            action = R.string.people_unblock
        }
    }
    val icon = when (kind) {
        PeopleListKind.MUTED -> Icons.AutoMirrored.Outlined.VolumeOff
        PeopleListKind.RESTRICTED -> Icons.Outlined.PersonOff
        else -> Icons.Outlined.Block
    }

    PeopleScaffold(title = stringResource(title), onBack = onBack) {
        ZolieStateContent(
            state = viewModel.people.state,
            onRetry = { viewModel.people.refresh() },
            empty = emptySpec(icon, R.string.people_list_empty_title, note),
            loading = { UserRowsSkeleton() }
        ) { people ->
            val listState = rememberLazyListState()
            LoadMoreEffect(listState, viewModel.people)
            LazyColumn(state = listState) {
                item(key = "note") { Note(stringResource(note)) }
                items(people, key = { it.user.id }) { person ->
                    UserRow(person.user, modifier = Modifier.animateItem(), subtitle = person.mute?.let { muteDetail(it) }) {
                        ZolieButton(
                            stringResource(action), { viewModel.undo(person) },
                            style = ZolieButtonStyle.Tonal, size = ZolieButtonSize.Small
                        )
                    }
                }
                item(key = "more") { LoadingMoreFooter(viewModel.people.isLoadingMore) }
            }
        }
    }
}

@Composable
private fun muteDetail(mute: MuteDto): String = listOfNotNull(
    stringResource(R.string.people_mute_posts).takeIf { mute.posts },
    stringResource(R.string.people_mute_stories).takeIf { mute.stories },
    stringResource(R.string.people_mute_notes).takeIf { mute.notes }
).joinToString(" · ")

@Composable
fun Note(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = ZolieTheme.colors.textSecondary,
        modifier = Modifier.padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.md)
    )
}

// Close friends

class CloseFriendsViewModel(private val myId: String, private val repository: PeopleRepository) : PeopleViewModel() {
    var friends by mutableStateOf<UiState<List<UserSummaryDto>>>(UiState.Loading)
        private set
    val following = CursorPager<UserSummaryDto, String>(viewModelScope, { it.id }) { repository.following(myId, it) }
    private val toggles = OptimisticToggles<String>(viewModelScope)

    init {
        load()
        following.refresh()
    }

    /** Reads the whole list, because "Add people" has to know who is already on it. */
    fun load() {
        friends = UiState.Loading
        viewModelScope.launch {
            val all = mutableListOf<UserSummaryDto>()
            var cursor: String? = null
            do {
                when (val page = repository.closeFriends(cursor)) {
                    is ApiResult.Success -> {
                        all += page.data.items
                        cursor = page.data.nextCursor
                    }
                    is ApiResult.Failure -> {
                        friends = UiState.Error(page.error)
                        return@launch
                    }
                }
            } while (cursor != null)
            friends = all.distinctBy { it.id }.toUiState()
        }
    }

    fun isFriend(id: String): Boolean = current().any { it.id == id }

    fun toggle(user: UserSummaryDto) {
        if (friends is UiState.Loading || friends is UiState.Error) return
        val adding = !isFriend(user.id)
        toggles.toggle(
            key = user.id, current = !adding, optimistic = adding,
            apply = { on ->
                val rest = current().filterNot { it.id == user.id }
                friends = (if (on) listOf(user) + rest else rest).toUiState()
            },
            request = { repository.setCloseFriend(user.id, adding) },
            onError = ::showError
        )
    }

    private fun current(): List<UserSummaryDto> = (friends as? UiState.Content)?.data.orEmpty()
}

@Composable
private fun CloseFriendsScreen(container: AppContainer, onBack: () -> Unit) {
    val myId = LocalPeopleHost.current.me?.id ?: return
    val viewModel = viewModel { CloseFriendsViewModel(myId, container.peopleRepository()) }
    MessageEffect(viewModel)
    PagerErrorEffect(viewModel.following)
    var adding by rememberSaveable { mutableStateOf(false) }

    PeopleScaffold(title = stringResource(R.string.settings_close_friends), onBack = onBack) {
        Column {
            PillTabs(
                tabs = listOf(
                    false to stringResource(R.string.people_close_your_list),
                    true to stringResource(R.string.people_close_add_people)
                ),
                selected = adding,
                onSelect = { adding = it },
                modifier = Modifier.padding(horizontal = ZolieSpacing.lg)
            )
            Note(stringResource(R.string.people_close_note))
            val action: @Composable (UserSummaryDto) -> Unit = { user ->
                val on = viewModel.isFriend(user.id)
                ZolieButton(
                    stringResource(if (on) R.string.people_remove else R.string.people_add), { viewModel.toggle(user) },
                    style = if (on) ZolieButtonStyle.Tonal else ZolieButtonStyle.Primary, size = ZolieButtonSize.Small
                )
            }
            // Adding needs the current list too, so its loading and error states come first on both tabs.
            val friends = viewModel.friends
            val blocked = friends is UiState.Loading || friends is UiState.Error
            if (!adding || blocked) {
                ZolieStateContent(
                    state = friends,
                    onRetry = viewModel::load,
                    empty = emptySpec(Icons.Outlined.FavoriteBorder, R.string.people_close_empty_title, R.string.people_close_empty_body),
                    loading = { UserRowsSkeleton() },
                    modifier = Modifier.weight(1f)
                ) { list ->
                    LazyColumn { items(list, key = { it.id }) { UserRow(it, modifier = Modifier.animateItem()) { action(it) } } }
                }
            } else {
                ZolieStateContent(
                    state = viewModel.following.state,
                    onRetry = { viewModel.following.refresh() },
                    empty = emptySpec(
                        Icons.Outlined.PeopleOutline, R.string.people_no_following_title, R.string.people_close_follow_first
                    ),
                    loading = { UserRowsSkeleton() },
                    modifier = Modifier.weight(1f)
                ) { list ->
                    val listState = rememberLazyListState()
                    LoadMoreEffect(listState, viewModel.following)
                    LazyColumn(state = listState) {
                        items(list, key = { it.id }) { UserRow(it) { action(it) } }
                        item(key = "more") { LoadingMoreFooter(viewModel.following.isLoadingMore) }
                    }
                }
            }
        }
    }
}
