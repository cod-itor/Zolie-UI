package com.zolie.app.feature.places

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonSize
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.dto.PlaceDetailDto
import com.zolie.app.core.ui.UiState
import com.zolie.app.core.ui.ZolieStateContent
import com.zolie.app.feature.feed.FeedBackgrounds
import com.zolie.app.feature.feed.FeedEnv
import com.zolie.app.feature.feed.FeedMessage
import com.zolie.app.feature.feed.FeedPostCard
import com.zolie.app.feature.feed.FeedSync
import com.zolie.app.feature.feed.FeedTopBar
import com.zolie.app.feature.feed.InlineRetry
import com.zolie.app.feature.feed.ListFooter
import com.zolie.app.feature.feed.LoadMoreEffect
import com.zolie.app.feature.feed.PostCardSkeleton
import com.zolie.app.feature.feed.PostSheets
import com.zolie.app.feature.feed.compactCount
import com.zolie.app.feature.feed.isKhmer
import com.zolie.app.feature.feed.rememberPostUi
import java.net.URLEncoder

fun mapsUrl(place: PlaceDetailDto): String {
    val query = if (place.latitude != null && place.longitude != null) "${place.latitude},${place.longitude}"
    else "${place.nameEn ?: place.nameKm.orEmpty()}, Cambodia"
    return "https://www.google.com/maps/search/?api=1&query=" + URLEncoder.encode(query, "UTF-8")
}

@Composable
fun PlaceScreen(placeId: String, env: FeedEnv, onBack: () -> Unit) {
    val vm = viewModel(key = "place") { PlaceViewModel(placeId, env.places, env.feed) }
    val ui = rememberPostUi(env, vm.actions)
    val pager = vm.pager
    val listState = rememberLazyListState()
    LoadMoreEffect(listState, enabled = pager.loadMoreError == null, onLoadMore = pager::loadMore)
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        FeedTopBar(stringResource(R.string.feed_place_title), onBack)
        ZolieStateContent(
            state = vm.state,
            onRetry = { vm.load(); pager.refresh() },
            modifier = Modifier.weight(1f),
            loading = { PostCardSkeleton(Modifier.padding(ZolieSpacing.lg)) }
        ) { place ->
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(ZolieSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(ZolieSpacing.lg)
            ) {
                item(key = "place") { PlaceHeader(place) { env.member(vm::toggleSave) } }
                when (val posts = pager.state) {
                    UiState.Loading -> items(2) { PostCardSkeleton() }
                    is UiState.Error -> item(key = "error") { InlineRetry(posts.error, { pager.refresh() }) }
                    UiState.Empty -> item(key = "empty") {
                        Text(
                            stringResource(R.string.feed_place_no_posts),
                            style = MaterialTheme.typography.bodyMedium,
                            color = ZolieTheme.colors.textSecondary,
                            modifier = Modifier.padding(vertical = ZolieSpacing.xxl)
                        )
                    }
                    is UiState.Content -> {
                        items(posts.data, key = { it.id }) { FeedPostCard(it, ui, Modifier.animateItem()) }
                        item(key = "footer") {
                            val error = pager.loadMoreError
                            Column(Modifier.navigationBarsPadding()) {
                                if (error != null) InlineRetry(error, pager::loadMore) else ListFooter(pager.isLoadingMore)
                            }
                        }
                    }
                }
            }
        }
    }
    PostSheets(ui) { id -> pager.items.firstOrNull { it.id == id } }
}

@Composable
private fun PlaceHeader(place: PlaceDetailDto, onSave: () -> Unit) {
    val context = LocalContext.current
    val khmer = isKhmer()
    val name = (if (khmer) place.nameKm else place.nameEn) ?: place.nameEn ?: place.nameKm.orEmpty()
    val other = (if (khmer) place.nameEn else place.nameKm)?.takeIf { it != name }
    Column(verticalArrangement = Arrangement.spacedBy(ZolieSpacing.md)) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(ZolieRadius.xl))
                .background(FeedBackgrounds.brush("mekong"))
                .padding(ZolieSpacing.xl)
        ) {
            Icon(Icons.Rounded.LocationOn, contentDescription = null, tint = Color.White, modifier = Modifier.size(32.dp))
            Spacer(Modifier.height(ZolieSpacing.sm))
            Text(name, style = MaterialTheme.typography.headlineSmall, color = Color.White)
            if (!other.isNullOrBlank()) Text(other, style = MaterialTheme.typography.bodyMedium, color = Color.White)
            Spacer(Modifier.height(ZolieSpacing.sm))
            Text(
                stringResource(R.string.feed_place_counts, compactCount(place.postCount), compactCount(place.saveCount)),
                style = MaterialTheme.typography.labelLarge,
                color = Color.White
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
            ZolieButton(
                text = stringResource(if (place.savedByMe) R.string.feed_place_saved else R.string.feed_place_save),
                onClick = onSave,
                style = if (place.savedByMe) ZolieButtonStyle.Tonal else ZolieButtonStyle.Primary,
                size = ZolieButtonSize.Pill,
                modifier = Modifier.weight(1f)
            )
            ZolieButton(
                text = stringResource(R.string.feed_place_map),
                onClick = {
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(mapsUrl(place))))
                    } catch (_: ActivityNotFoundException) {
                        FeedSync.shared.show(FeedMessage.Text(R.string.feed_no_app))
                    }
                },
                style = ZolieButtonStyle.Outline,
                size = ZolieButtonSize.Pill,
                modifier = Modifier.weight(1f)
            )
        }
    }
}
