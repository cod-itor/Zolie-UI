package com.zolie.app.feature.people

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ZolieTextField
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.di.AppContainer
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.dto.CollectionDto
import com.zolie.app.core.network.dto.SavedItemDto
import com.zolie.app.core.network.resolveMessage
import com.zolie.app.core.ui.CursorPager
import com.zolie.app.core.ui.UiState
import com.zolie.app.core.ui.ZolieStateContent
import com.zolie.app.core.ui.toUiState
import kotlinx.coroutines.launch

@Composable
fun CollectionRow(collection: CollectionDto, onClick: () -> Unit) {
    val colors = ZolieTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(48.dp).clip(RoundedCornerShape(ZolieRadius.md)).background(colors.brandPrimaryContainer),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Outlined.Folder, contentDescription = null, tint = colors.brandPrimary) }
        Spacer(Modifier.width(ZolieSpacing.md))
        Column {
            Text(collection.name, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary, maxLines = 1)
            Text(
                pluralStringResource(R.plurals.people_collection_items, collection.itemCount.toInt(), collection.itemCount),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
    }
}

@Composable
fun NewCollectionRow(onClick: () -> Unit) {
    val colors = ZolieTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = ZolieSpacing.lg),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Outlined.Add, contentDescription = null, tint = colors.brandPrimary, modifier = Modifier.padding(12.dp))
        Spacer(Modifier.width(ZolieSpacing.md))
        Text(stringResource(R.string.people_new_collection), style = MaterialTheme.typography.titleSmall, color = colors.brandPrimary)
    }
}

@Composable
fun CollectionNameDialog(title: String, initial: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    val colors = ZolieTheme.colors
    var name by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceDefault,
        title = { Text(title, style = MaterialTheme.typography.titleLarge, color = colors.textPrimary) },
        text = {
            ZolieTextField(name, { name = it.take(60) }, placeholder = stringResource(R.string.people_collection_name))
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { onDismiss(); onSave(name.trim()) }) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } }
    )
}

/** Adds one saved post or clip to a collection, or to a new one. */
@Composable
fun AddToCollectionSheet(tile: MediaTile, repository: ProfileContentRepository, onAdded: () -> Unit, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var state by remember { mutableStateOf<UiState<List<CollectionDto>>>(UiState.Loading) }
    var attempt by remember { mutableStateOf(0) }
    var naming by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(attempt) {
        state = when (val result = repository.collections()) {
            is ApiResult.Success -> result.data.toUiState()
            is ApiResult.Failure -> UiState.Error(result.error)
        }
    }

    fun add(create: suspend () -> ApiResult<String>) {
        if (busy) return
        busy = true
        errorText = null
        scope.launch {
            val target = create()
            val result = if (target is ApiResult.Success) repository.addToCollection(target.data, tile.collectionItem) else target
            if (result is ApiResult.Failure) {
                errorText = result.error.resolveMessage(context)
                attempt++
            } else {
                onAdded()
                onDismiss()
            }
            busy = false
        }
    }

    PeopleSheet(onDismiss = onDismiss, title = stringResource(R.string.people_add_to_collection)) {
        NewCollectionRow { naming = true }
        when (val current = state) {
            UiState.Loading -> UserRowsSkeleton(count = 3)
            UiState.Empty -> Unit
            is UiState.Error -> InlineError(current.error) {
                state = UiState.Loading
                attempt++
            }
            is UiState.Content -> LazyColumn(Modifier.heightIn(max = 360.dp)) {
                items(current.data, key = { it.id }) { CollectionRow(it) { add { ApiResult.Success(it.id) } } }
            }
        }
        errorText?.let {
            Text(
                it, style = MaterialTheme.typography.bodySmall, color = ZolieTheme.colors.statusError,
                modifier = Modifier.padding(horizontal = ZolieSpacing.lg)
            )
        }
    }
    if (naming) {
        CollectionNameDialog(
            title = stringResource(R.string.people_new_collection), initial = "",
            onSave = { name ->
                add {
                    when (val created = repository.createCollection(name)) {
                        is ApiResult.Success -> ApiResult.Success(created.data.id)
                        is ApiResult.Failure -> created
                    }
                }
            },
            onDismiss = { naming = false }
        )
    }
}

class CollectionViewModel(
    private val id: String,
    initialName: String,
    private val repository: ProfileContentRepository
) : PeopleViewModel() {
    var name by mutableStateOf(initialName)
        private set
    var deleted by mutableStateOf(false)
        private set
    val items = CursorPager<SavedItemDto, String>(viewModelScope, { it.key() }) { repository.collectionItems(id, it) }

    init {
        items.refresh()
    }

    fun rename(next: String) {
        val before = name
        name = next
        viewModelScope.launch {
            when (val result = repository.renameCollection(id, next)) {
                is ApiResult.Success -> name = result.data.name
                is ApiResult.Failure -> {
                    name = before
                    showError(result.error)
                }
            }
        }
    }

    fun delete() {
        viewModelScope.launch {
            when (val result = repository.deleteCollection(id)) {
                is ApiResult.Success -> {
                    showText(R.string.people_collection_deleted)
                    deleted = true
                }
                is ApiResult.Failure -> showError(result.error)
            }
        }
    }

    fun remove(tile: MediaTile) {
        val index = items.items.indexOfFirst { it.toTile()?.key == tile.key }
        val item = items.items.getOrNull(index) ?: return
        items.remove(item.key())
        viewModelScope.launch {
            val result = repository.removeFromCollection(id, tile.collectionItem)
            if (result is ApiResult.Failure) {
                items.update { restoreAt(it, item, index) }
                showError(result.error)
            }
        }
    }
}

fun SavedItemDto.key(): String = toTile()?.key ?: "$type-$addedAt"

@Composable
fun CollectionScreen(id: String, name: String, container: AppContainer, onBack: () -> Unit) {
    val viewModel = viewModel { CollectionViewModel(id, name, container.profileContentRepository()) }
    val host = LocalPeopleHost.current
    MessageEffect(viewModel)
    PagerErrorEffect(viewModel.items)
    LaunchedEffect(viewModel.deleted) { if (viewModel.deleted) onBack() }
    var menu by rememberSaveable { mutableStateOf(false) }
    var renaming by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf<MediaTile?>(null) }

    PeopleScaffold(
        title = viewModel.name,
        onBack = onBack,
        actions = {
            IconButton(onClick = { menu = true }) {
                Icon(Icons.Outlined.MoreHoriz, stringResource(R.string.people_more_options), tint = ZolieTheme.colors.iconDefault)
            }
        }
    ) {
        val gridState = rememberLazyGridState()
        LoadMoreEffect(gridState, viewModel.items)
        val empty = emptySpec(Icons.Outlined.BookmarkBorder, R.string.people_collection_empty_title, R.string.people_collection_empty_body)
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = ZolieSpacing.xxl),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            mediaGrid(
                viewModel.items, tall = false, empty = empty, toTile = { it.toTile() },
                isHidden = host::isDeleted, onLongClick = { selected = it }
            )
        }
    }

    if (menu) {
        PeopleSheet(onDismiss = { menu = false }) {
            SheetAction(Icons.Outlined.Edit, stringResource(R.string.people_rename)) {
                menu = false
                renaming = true
            }
            SheetAction(Icons.Outlined.DeleteOutline, stringResource(R.string.people_delete), destructive = true) {
                menu = false
                deleting = true
            }
        }
    }
    if (renaming) {
        CollectionNameDialog(stringResource(R.string.people_rename), viewModel.name, viewModel::rename) { renaming = false }
    }
    if (deleting) {
        ConfirmDialog(
            title = stringResource(R.string.people_delete_collection_title),
            body = stringResource(R.string.people_delete_collection_body),
            confirmLabel = stringResource(R.string.people_delete),
            onConfirm = viewModel::delete,
            onDismiss = { deleting = false }
        )
    }
    selected?.let { tile ->
        PeopleSheet(onDismiss = { selected = null }) {
            SheetAction(Icons.Outlined.DeleteOutline, stringResource(R.string.people_remove_from_collection), destructive = true) {
                selected = null
                viewModel.remove(tile)
            }
        }
    }
}
