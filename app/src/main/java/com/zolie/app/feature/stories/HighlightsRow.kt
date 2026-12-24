package com.zolie.app.feature.stories

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ZolieAlertDialog
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieModalBottomSheet
import com.zolie.app.core.designsystem.components.ZolieTextField
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.di.AppContainer
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.HighlightDto
import com.zolie.app.core.network.dto.StoryDto
import com.zolie.app.core.network.resolveMessage
import com.zolie.app.core.ui.CursorPager
import com.zolie.app.core.ui.UiState
import com.zolie.app.core.ui.ZolieStateContent
import com.zolie.app.feature.feed.FeedChange
import com.zolie.app.feature.feed.FeedSync
import kotlinx.coroutines.launch

class HighlightsViewModel(
    private val userId: String,
    private val repository: StoriesRepository,
    private val isMe: Boolean
) : ViewModel() {
    var highlights by mutableStateOf<UiState<List<HighlightDto>>>(UiState.Loading)
        private set
    var busy by mutableStateOf(false)
        private set
    var notice by mutableStateOf<AppError?>(null)
        private set

    val archive = CursorPager<StoryDto, String>(viewModelScope, { it.id }) { cursor -> repository.archive(cursor) }

    private val stopSync = FeedSync.shared.register { if (it == FeedChange.StoriesChanged) load() }

    override fun onCleared() {
        stopSync()
        super.onCleared()
    }

    init {
        load()
    }

    fun addStories(id: String, storyIds: List<String>, onDone: () -> Unit) =
        run({ addAll(id, storyIds) }) {
            load()
            onDone()
        }

    fun setCover(id: String, storyId: String, onDone: () -> Unit) =
        run({ repository.setHighlightCover(id, storyId) }) { updated ->
            highlights = UiState.Content(current().map { if (it.id == id) updated else it })
            onDone()
        }

    suspend fun storiesOf(id: String): ApiResult<List<StoryDto>> = when (val result = repository.highlight(id)) {
        is ApiResult.Success -> ApiResult.Success(result.data.stories)
        is ApiResult.Failure -> result
    }

    private suspend fun addAll(id: String, storyIds: List<String>): ApiResult<Unit> {
        storyIds.forEach { storyId ->
            val result = repository.addToHighlight(id, storyId)
            if (result is ApiResult.Failure) return result
        }
        return ApiResult.Success(Unit)
    }

    private var loadJob: kotlinx.coroutines.Job? = null

    fun load() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            highlights = when (val result = repository.highlights(userId)) {
                is ApiResult.Success -> if (result.data.isEmpty()) UiState.Empty else UiState.Content(result.data)
                is ApiResult.Failure -> UiState.Error(result.error)
            }
        }
    }

    fun loadArchive() {
        if (isMe && archive.items.isEmpty()) archive.refresh()
    }

    fun consumeNotice() {
        notice = null
    }

    fun create(title: String, storyIds: List<String>, onDone: () -> Unit) =
        run({ repository.createHighlight(title, storyIds) }) { created ->
            highlights = UiState.Content(listOf(created) + current())
            onDone()
        }

    fun rename(id: String, title: String, onDone: () -> Unit) =
        run({ repository.renameHighlight(id, title) }) { updated ->
            highlights = UiState.Content(current().map { if (it.id == id) updated else it })
            onDone()
        }

    fun delete(id: String) =
        run({ repository.deleteHighlight(id) }) {
            val rest = current().filterNot { it.id == id }
            highlights = if (rest.isEmpty()) UiState.Empty else UiState.Content(rest)
        }

    private fun current(): List<HighlightDto> = (highlights as? UiState.Content)?.data.orEmpty()

    private fun <T> run(request: suspend () -> ApiResult<T>, onSuccess: (T) -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            when (val result = request()) {
                is ApiResult.Success -> onSuccess(result.data)
                is ApiResult.Failure -> notice = result.error
            }
            busy = false
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun HighlightsRow(
    container: AppContainer,
    userId: String,
    isMe: Boolean,
    onOpen: (highlightIds: List<String>, startId: String) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    val vm = viewModel(key = "highlights-$userId") {
        HighlightsViewModel(userId, StoriesRepository(container.storiesApi, container.json), isMe)
    }
    var creating by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<HighlightDto?>(null) }
    var renaming by remember { mutableStateOf<HighlightDto?>(null) }
    var confirmDelete by remember { mutableStateOf<HighlightDto?>(null) }
    var addingTo by remember { mutableStateOf<HighlightDto?>(null) }
    var coverFor by remember { mutableStateOf<HighlightDto?>(null) }

    LaunchedEffect(vm.notice) {
        vm.notice?.let {
            onShowMessage(it.resolveMessage(context))
            vm.consumeNotice()
        }
    }

    val list = (vm.highlights as? UiState.Content)?.data.orEmpty()
    if (list.isEmpty() && !isMe) return

    LazyRow(
        contentPadding = PaddingValues(horizontal = ZolieSpacing.lg),
        horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.md),
        modifier = Modifier.padding(top = ZolieSpacing.md)
    ) {
        if (isMe) {
            item(key = "new") {
                HighlightBubble(label = stringResource(R.string.highlight_new), onClick = {
                    vm.loadArchive()
                    creating = true
                }) {
                    Icon(ZolieIcons.Add, contentDescription = null, tint = colors.iconDefault)
                }
            }
        }
        items(list, key = { it.id }) { highlight ->
            HighlightBubble(
                label = highlight.title?.takeIf { it.isNotBlank() } ?: stringResource(R.string.highlight_untitled),
                onClick = { onOpen(list.map { it.id }, highlight.id) },
                onLongClick = if (isMe) ({ editing = highlight }) else null
            ) {
                AsyncImage(
                    model = highlight.cover?.url,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(60.dp).clip(CircleShape)
                )
            }
        }
    }

    if (creating) {
        CreateHighlightSheet(vm = vm, onDismiss = { creating = false })
    }

    editing?.let { highlight ->
        ZolieModalBottomSheet(onDismissRequest = { editing = null }, containerColor = colors.surfaceDefault) {
            Column(Modifier.navigationBarsPadding().padding(bottom = ZolieSpacing.lg)) {
                TextButton(onClick = {
                    editing = null
                    vm.loadArchive()
                    addingTo = highlight
                }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.highlight_add_stories)) }
                TextButton(onClick = {
                    editing = null
                    coverFor = highlight
                }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.highlight_change_cover)) }
                TextButton(onClick = {
                    editing = null
                    renaming = highlight
                }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.highlight_rename)) }
                TextButton(onClick = {
                    editing = null
                    confirmDelete = highlight
                }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.highlight_delete), color = colors.statusError) }
            }
        }
    }

    addingTo?.let { highlight ->
        StoryPickerSheet(
            title = stringResource(R.string.highlight_add_stories),
            confirmLabel = stringResource(R.string.highlight_add_confirm),
            pager = vm.archive,
            single = false,
            busy = vm.busy,
            onConfirm = { ids -> vm.addStories(highlight.id, ids) { addingTo = null } },
            onDismiss = { addingTo = null }
        )
    }

    coverFor?.let { highlight ->
        val scope = rememberCoroutineScope()
        val pager = remember(highlight.id) {
            CursorPager<StoryDto, String>(scope, { it.id }) { cursor ->
                if (cursor != null) {
                    ApiResult.Success(CursorPageDto(emptyList()))
                } else {
                    when (val result = vm.storiesOf(highlight.id)) {
                        is ApiResult.Success -> ApiResult.Success(CursorPageDto(result.data))
                        is ApiResult.Failure -> result
                    }
                }
            }.also { it.refresh() }
        }
        StoryPickerSheet(
            title = stringResource(R.string.highlight_change_cover),
            confirmLabel = stringResource(R.string.highlight_save),
            pager = pager,
            single = true,
            busy = vm.busy,
            onConfirm = { ids -> ids.firstOrNull()?.let { vm.setCover(highlight.id, it) { coverFor = null } } },
            onDismiss = { coverFor = null }
        )
    }

    renaming?.let { highlight ->
        var title by rememberSaveable { mutableStateOf(highlight.title.orEmpty()) }
        ZolieAlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text(stringResource(R.string.highlight_rename)) },
            text = { ZolieTextField(value = title, onValueChange = { title = it.take(TITLE_MAX) }, placeholder = stringResource(R.string.highlight_title_hint)) },
            confirmButton = {
                TextButton(onClick = { vm.rename(highlight.id, title) { renaming = null } }, enabled = title.isNotBlank() && !vm.busy) {
                    Text(stringResource(R.string.highlight_save))
                }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text(stringResource(R.string.highlight_cancel)) } }
        )
    }

    confirmDelete?.let { highlight ->
        ZolieAlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text(stringResource(R.string.highlight_delete_title)) },
            text = { Text(stringResource(R.string.highlight_delete_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = null
                    vm.delete(highlight.id)
                }) { Text(stringResource(R.string.highlight_delete), color = colors.statusError) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text(stringResource(R.string.highlight_cancel)) } }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HighlightBubble(
    label: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val colors = ZolieTheme.colors
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(68.dp)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(64.dp)
                .border(1.dp, colors.borderDefault, CircleShape)
                .padding(2.dp)
                .background(colors.surfaceContainer, CircleShape)
        ) { content() }
        Spacer(Modifier.height(ZolieSpacing.xs))
        Text(label, style = MaterialTheme.typography.labelSmall, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateHighlightSheet(vm: HighlightsViewModel, onDismiss: () -> Unit) {
    val colors = ZolieTheme.colors
    var title by rememberSaveable { mutableStateOf("") }
    var selected by remember { mutableStateOf<List<String>>(emptyList()) }
    ZolieModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.surfaceDefault) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = ZolieSpacing.lg)) {
            Text(stringResource(R.string.highlight_new_title), style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
            Spacer(Modifier.height(ZolieSpacing.sm))
            ZolieTextField(
                value = title,
                onValueChange = { title = it.take(TITLE_MAX) },
                placeholder = stringResource(R.string.highlight_title_hint),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(ZolieSpacing.sm))
            Text(stringResource(R.string.highlight_pick_stories), style = MaterialTheme.typography.labelLarge, color = colors.textSecondary)
            Spacer(Modifier.height(ZolieSpacing.sm))
            StoryPickGrid(pager = vm.archive, selected = selected, single = false, onChange = { selected = it })
            ZolieButton(
                text = stringResource(R.string.highlight_create),
                onClick = { vm.create(title, selected, onDismiss) },
                enabled = title.isNotBlank() && selected.isNotEmpty() && !vm.busy,
                loading = vm.busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = ZolieSpacing.lg)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoryPickerSheet(
    title: String,
    confirmLabel: String,
    pager: CursorPager<StoryDto, String>,
    single: Boolean,
    busy: Boolean,
    onConfirm: (List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = ZolieTheme.colors
    var selected by remember { mutableStateOf<List<String>>(emptyList()) }
    ZolieModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.surfaceDefault) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = ZolieSpacing.lg)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
            Spacer(Modifier.height(ZolieSpacing.sm))
            StoryPickGrid(pager = pager, selected = selected, single = single, onChange = { selected = it })
            ZolieButton(
                text = confirmLabel,
                onClick = { onConfirm(selected) },
                enabled = selected.isNotEmpty() && !busy,
                loading = busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = ZolieSpacing.lg)
            )
        }
    }
}

@Composable
fun StoryPickGrid(
    pager: CursorPager<StoryDto, String>,
    selected: List<String>,
    single: Boolean,
    onChange: (List<String>) -> Unit
) {
    val colors = ZolieTheme.colors
    Box(Modifier.heightIn(min = 200.dp, max = 420.dp)) {
        ZolieStateContent(
            state = pager.state,
            onRetry = { pager.refresh() },
            loading = { Box(Modifier.fillMaxWidth().height(200.dp)) }
        ) { stories ->
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(stories, key = { it.id }) { story ->
                    val checked = story.id in selected
                    Box(
                        modifier = Modifier
                            .aspectRatio(9f / 16f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.surfaceContainer)
                            .clickable {
                                onChange(
                                    when {
                                        checked -> selected - story.id
                                        single -> listOf(story.id)
                                        else -> selected + story.id
                                    }
                                )
                            }
                    ) {
                        val url = story.media?.url
                        if (url != null) {
                            AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().aspectRatio(9f / 16f))
                        } else {
                            Text(
                                story.text.orEmpty(),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textPrimary,
                                textAlign = TextAlign.Center,
                                maxLines = 4,
                                modifier = Modifier.align(Alignment.Center).padding(4.dp)
                            )
                        }
                        if (checked) {
                            Icon(
                                Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                tint = colors.brandPrimary,
                                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).background(colors.surfaceDefault, CircleShape)
                            )
                        }
                    }
                }
                if (!pager.endReached) {
                    item {
                        LaunchedEffect(stories.size) { pager.loadMore() }
                        Box(Modifier.aspectRatio(9f / 16f))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToHighlightSheet(
    repository: StoriesRepository,
    myId: String,
    busy: Boolean,
    onPick: (String) -> Unit,
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = ZolieTheme.colors
    var state by remember { mutableStateOf<UiState<List<HighlightDto>>>(UiState.Loading) }
    var reload by remember { mutableStateOf(0) }
    var title by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(myId, reload) {
        state = when (val result = repository.highlights(myId)) {
            is ApiResult.Success -> if (result.data.isEmpty()) UiState.Empty else UiState.Content(result.data)
            is ApiResult.Failure -> UiState.Error(result.error)
        }
    }
    ZolieModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.surfaceDefault) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = ZolieSpacing.lg)) {
            Text(stringResource(R.string.highlight_add_to), style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
            Spacer(Modifier.height(ZolieSpacing.sm))
            when (val current = state) {
                is UiState.Content -> LazyRow(horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.md)) {
                    items(current.data, key = { it.id }) { highlight ->
                        HighlightBubble(
                            label = highlight.title?.takeIf { it.isNotBlank() } ?: stringResource(R.string.highlight_untitled),
                            onClick = { if (!busy) onPick(highlight.id) }
                        ) {
                            AsyncImage(
                                model = highlight.cover?.url,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(60.dp).clip(CircleShape)
                            )
                        }
                    }
                }
                is UiState.Error -> ZolieStateContent(state = current, onRetry = { reload++ }, loading = {}) {}
                UiState.Empty, UiState.Loading -> Unit
            }
            Spacer(Modifier.height(ZolieSpacing.md))
            Text(stringResource(R.string.highlight_new_title), style = MaterialTheme.typography.labelLarge, color = colors.textSecondary)
            Spacer(Modifier.height(ZolieSpacing.xs))
            ZolieTextField(
                value = title,
                onValueChange = { title = it.take(TITLE_MAX) },
                placeholder = stringResource(R.string.highlight_title_hint),
                modifier = Modifier.fillMaxWidth()
            )
            ZolieButton(
                text = stringResource(R.string.highlight_create),
                onClick = { onCreate(title) },
                enabled = title.isNotBlank() && !busy,
                loading = busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = ZolieSpacing.lg)
            )
        }
    }
}

private const val TITLE_MAX = 30
