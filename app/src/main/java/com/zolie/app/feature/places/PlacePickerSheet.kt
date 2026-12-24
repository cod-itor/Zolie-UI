package com.zolie.app.feature.places

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ZolieTextField
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.dto.PlaceDto
import com.zolie.app.core.ui.UiState
import com.zolie.app.core.ui.toUiState
import com.zolie.app.feature.feed.FeedSheet
import com.zolie.app.feature.feed.InlineRetry
import com.zolie.app.feature.feed.PersonRowsSkeleton
import com.zolie.app.feature.feed.SheetTitle
import com.zolie.app.feature.feed.localName
import kotlinx.coroutines.delay

@Composable
fun PlacePickerSheet(
    repository: PlacesRepository,
    snackbar: SnackbarHostState?,
    onPick: (PlaceDto) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = ZolieTheme.colors
    var query by rememberSaveable { mutableStateOf("") }
    var attempt by remember { mutableIntStateOf(0) }
    var state by remember { mutableStateOf<UiState<List<PlaceDto>>>(UiState.Loading) }
    LaunchedEffect(query, attempt) {
        if (query.isNotBlank()) delay(300)
        state = UiState.Loading
        state = when (val result = repository.search(query)) {
            is ApiResult.Success -> result.data.toUiState()
            is ApiResult.Failure -> UiState.Error(result.error)
        }
    }
    FeedSheet(snackbar, onDismiss) {
        SheetTitle(stringResource(R.string.feed_place_pick))
        ZolieTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = stringResource(R.string.feed_place_search),
            leadingIcon = { Icon(ZolieIcons.Search, contentDescription = null, tint = colors.iconInactive) },
            modifier = Modifier.padding(horizontal = ZolieSpacing.lg)
        )
        when (val current = state) {
            UiState.Loading -> PersonRowsSkeleton(4)
            is UiState.Error -> InlineRetry(current.error, { attempt++ }, Modifier.padding(ZolieSpacing.lg))
            UiState.Empty -> Text(
                text = stringResource(R.string.feed_place_none),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
                modifier = Modifier.padding(ZolieSpacing.xxl)
            )
            is UiState.Content -> LazyColumn(Modifier.fillMaxWidth().heightIn(min = 240.dp, max = 460.dp)) {
                items(current.data, key = { it.id }) { place ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPick(place) }
                            .heightIn(min = 52.dp)
                            .padding(horizontal = ZolieSpacing.lg),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(ZolieIcons.LocationOn, null, tint = colors.brandPrimary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(ZolieSpacing.md))
                        Text(place.localName(), style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
                    }
                }
            }
        }
    }
}
