package com.zolie.app.feature.people

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ZolieEmptyState
import com.zolie.app.core.designsystem.components.ZolieErrorState
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.dto.CollectionItemRequestDto
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.network.dto.PostTypeValues
import com.zolie.app.core.network.dto.ReelDto
import com.zolie.app.core.network.dto.SavedItemDto
import com.zolie.app.core.network.resolveMessage
import com.zolie.app.core.ui.CursorPager
import com.zolie.app.core.ui.EmptySpec
import com.zolie.app.core.ui.TrimBlackBarsTransformation
import com.zolie.app.core.ui.UiState
import com.zolie.app.feature.clips.ClipState
import com.zolie.app.feature.clips.state
import com.zolie.app.feature.media.previewUrl
import com.zolie.app.feature.media.videoLength

/** One square (post) or tall (clip) tile. */
data class MediaTile(
    val id: String,
    val isClip: Boolean,
    val imageUrl: String?,
    val text: String,
    val author: String,
    val badge: TileBadge? = null,
    val videoLength: Int? = null,
    val pinned: Boolean = false,
    val views: Long? = null,
    val clipState: ClipState = ClipState.READY
) {
    val key: String get() = (if (isClip) "clip-" else "post-") + id
    val collectionItem: CollectionItemRequestDto
        get() = if (isClip) CollectionItemRequestDto(reelId = id) else CollectionItemRequestDto(postId = id)
}

enum class TileBadge { MULTI, VIDEO, POLL, AUDIO }

fun PostDto.toTile(): MediaTile {
    val first = media.firstOrNull()
    return MediaTile(
        id = id,
        isClip = false,
        imageUrl = first?.previewUrl,
        videoLength = first?.takeIf { it.kind == "video" && media.size == 1 }?.durationMs,
        text = caption.orEmpty(),
        author = author.username,
        badge = when {
            type == PostTypeValues.POLL -> TileBadge.POLL
            type == PostTypeValues.AUDIO -> TileBadge.AUDIO
            media.size > 1 -> TileBadge.MULTI
            first?.kind == "video" -> TileBadge.VIDEO
            else -> null
        },
        pinned = isPinned
    )
}

fun ReelDto.toTile(): MediaTile = MediaTile(
    id = id,
    isClip = true,
    imageUrl = thumbnailUrl,
    text = caption.orEmpty(),
    author = author.username,
    views = viewCount.takeIf { state == ClipState.READY },
    clipState = state
)

/** The post or clip a saved item wraps; null when the content is gone. */
fun SavedItemDto.toTile(): MediaTile? = post?.toTile() ?: reel?.toTile()

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MediaTileView(
    tile: MediaTile,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null
) {
    val host = LocalPeopleHost.current
    val colors = ZolieTheme.colors
    val description = tile.text.ifBlank {
        stringResource(if (tile.isClip) R.string.people_a11y_clip_by else R.string.people_a11y_post_by, tile.author)
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(ZolieRadius.xs))
            .background(colors.surfaceContainer)
            .combinedClickable(
                onLongClick = onLongClick,
                onClick = { if (tile.isClip) host.openClip(tile.id) else host.openPost(tile.id) }
            )
            .semantics { contentDescription = description }
    ) {
        if (tile.imageUrl != null) {
            val context = LocalContext.current
            AsyncImage(
                model = remember(tile.imageUrl) {
                    ImageRequest.Builder(context).data(tile.imageUrl).transformations(TrimBlackBarsTransformation()).build()
                },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.linearGradient(listOf(colors.brandPrimaryContainer, colors.brandAccentContainer)))
                    .padding(ZolieSpacing.sm),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = tile.text,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textPrimary,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        val badge: ImageVector? = when {
            tile.pinned -> Icons.Filled.PushPin
            tile.badge == TileBadge.MULTI -> Icons.Filled.Collections
            tile.badge == TileBadge.VIDEO -> ZolieIcons.PlayArrow
            tile.badge == TileBadge.POLL -> ZolieIcons.BarChart
            tile.badge == TileBadge.AUDIO -> Icons.Outlined.MusicNote
            else -> null
        }
        if (badge != null) {
            Icon(
                imageVector = badge,
                contentDescription = if (tile.pinned) stringResource(R.string.people_pinned) else null,
                tint = Color.White,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(ZolieRadius.xs))
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(3.dp)
                    .size(14.dp)
            )
        }
        videoLength(tile.videoLength)?.let { length ->
            Text(
                text = length,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(ZolieRadius.xs))
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            )
        }
        if (tile.clipState != ClipState.READY) {
            val failed = tile.clipState == ClipState.FAILED
            Column(
                modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).padding(ZolieSpacing.sm),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (failed) {
                    Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
                } else {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                }
                Text(
                    text = stringResource(if (failed) R.string.video_tile_failed else R.string.video_tile_processing),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = ZolieSpacing.xs)
                )
            }
        }
        if (tile.views != null) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f))))
                    .padding(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(ZolieIcons.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(2.dp))
                Text(
                    text = compactCount(tile.views),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White
                )
            }
        }
    }
}

fun LazyGridScope.fullWidthItem(key: String, content: @Composable LazyGridItemScope.() -> Unit) =
    item(key = key, span = { GridItemSpan(maxLineSpan) }, contentType = key, content = content)

/** A pager's loading, empty, error and content states as cells of a three-column grid. */
fun <T> LazyGridScope.mediaGrid(
    pager: CursorPager<T, *>,
    tall: Boolean,
    empty: EmptySpec,
    toTile: (T) -> MediaTile?,
    isHidden: (String) -> Boolean = { false },
    onLongClick: ((MediaTile) -> Unit)? = null
) {
    val ratio = if (tall) 9f / 16f else 1f
    when (val state = pager.state) {
        UiState.Loading -> items(if (tall) 6 else 9, key = { "skeleton-$it" }, contentType = { "skeleton" }) {
            Box(Modifier.aspectRatio(ratio).skeleton(RoundedCornerShape(ZolieRadius.xs)))
        }
        UiState.Empty -> fullWidthItem("grid-empty") { InlineEmpty(empty) }
        is UiState.Error -> fullWidthItem("grid-error") { InlineError(state.error) { pager.refresh() } }
        is UiState.Content -> {
            val tiles = pager.items.mapNotNull(toTile).filterNot { isHidden(it.id) }
            if (tiles.isEmpty()) {
                fullWidthItem("grid-empty") { InlineEmpty(empty) }
            } else {
                items(tiles, key = { it.key }, contentType = { "tile" }) { tile ->
                    MediaTileView(
                        tile = tile,
                        modifier = Modifier.aspectRatio(ratio).animateItem(),
                        onLongClick = onLongClick?.let { { it(tile) } }
                    )
                }
            }
            if (pager.isLoadingMore) fullWidthItem("grid-more") { LoadingMoreFooter(visible = true) }
        }
    }
}

@Composable
fun InlineEmpty(spec: EmptySpec, modifier: Modifier = Modifier) {
    ZolieEmptyState(
        icon = spec.icon,
        title = spec.title,
        subtitle = spec.subtitle,
        actionLabel = spec.actionLabel,
        onAction = spec.onAction,
        modifier = modifier.heightIn(min = 240.dp)
    )
}

@Composable
fun InlineError(error: AppError, modifier: Modifier = Modifier, onRetry: () -> Unit) {
    val context = LocalContext.current
    if (error is AppError.Network) {
        ZolieErrorState(onRetry = onRetry, modifier = modifier.heightIn(min = 240.dp))
    } else {
        ZolieErrorState(
            onRetry = onRetry,
            title = stringResource(R.string.state_error_generic),
            message = error.resolveMessage(context),
            modifier = modifier.heightIn(min = 240.dp)
        )
    }
}
