package com.zolie.app.feature.feed

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.zolie.app.R
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.network.dto.MediaItemDto
import kotlin.math.abs
import kotlinx.coroutines.launch

object ZoomRules {
    const val MIN = 1f
    const val MAX = 4f
    const val DOUBLE_TAP = 2.5f
    const val DISMISS_FRACTION = 0.18f

    fun clampScale(scale: Float): Float = scale.coerceIn(MIN, MAX)

    fun toggled(scale: Float): Float = if (scale > 1.05f) MIN else DOUBLE_TAP

    fun clampPan(pan: Offset, scale: Float, width: Float, height: Float): Offset {
        val maxX = (width * (scale - 1f)) / 2f
        val maxY = (height * (scale - 1f)) / 2f
        return Offset(pan.x.coerceIn(-maxX, maxX), pan.y.coerceIn(-maxY, maxY))
    }

    fun shouldDismiss(dragY: Float, height: Float): Boolean = height > 0f && abs(dragY) > height * DISMISS_FRACTION
}

private val ViewerBackdrop = Color(0xFF0E0A1A)

@Composable
fun MediaViewer(media: List<MediaItemDto>, startIndex: Int, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        BackHandler(onBack = onDismiss)
        val pager = rememberPagerState(initialPage = startIndex.coerceIn(0, media.lastIndex)) { media.size }
        val drag = remember { Animatable(0f) }
        val scope = rememberCoroutineScope()
        var zoomed by remember { mutableStateOf(false) }
        Box(
            Modifier
                .fillMaxSize()
                .background(ViewerBackdrop.copy(alpha = (1f - abs(drag.value) / 900f).coerceIn(0.35f, 1f)))
        ) {
            HorizontalPager(state = pager, userScrollEnabled = !zoomed, modifier = Modifier.fillMaxSize()) { page ->
                ZoomableImage(
                    url = media[page].url,
                    description = media[page].altText,
                    onZoomChanged = { zoomed = it },
                    onVerticalDrag = { dy -> scope.launch { drag.snapTo(drag.value + dy) } },
                    onDragEnd = { height ->
                        if (ZoomRules.shouldDismiss(drag.value, height)) onDismiss()
                        else scope.launch { drag.animateTo(0f, spring()) }
                    },
                    modifier = Modifier.graphicsLayer { translationY = drag.value }
                )
            }
            Row(Modifier.statusBarsPadding().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(ZolieIcons.Close, contentDescription = stringResource(R.string.feed_viewer_close), tint = Color.White)
                }
                if (media.size > 1) {
                    Text(
                        "${pager.currentPage + 1}/${media.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        modifier = Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.16f)).padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ZoomableImage(
    url: String?,
    description: String?,
    onZoomChanged: (Boolean) -> Unit,
    onVerticalDrag: (Float) -> Unit,
    onDragEnd: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    Box(
        modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = {
                    scale = ZoomRules.toggled(scale)
                    if (scale == ZoomRules.MIN) pan = Offset.Zero
                    onZoomChanged(scale > ZoomRules.MIN)
                })
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var dragging = false
                    do {
                        val event = awaitPointerEvent()
                        val pointers = event.changes.count { it.pressed }
                        val zoom = event.calculateZoom()
                        val move = event.calculatePan()
                        if (pointers >= 2 || scale > ZoomRules.MIN) {
                            scale = ZoomRules.clampScale(scale * zoom)
                            pan = ZoomRules.clampPan(pan + move, scale, size.width.toFloat(), size.height.toFloat())
                            onZoomChanged(scale > ZoomRules.MIN)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        } else if (abs(move.y) > abs(move.x) || dragging) {
                            dragging = true
                            onVerticalDrag(move.y)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                    if (scale <= ZoomRules.MIN) pan = Offset.Zero
                    if (dragging) onDragEnd(size.height.toFloat())
                }
            },
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = url,
            contentDescription = description,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = pan.x
                    translationY = pan.y
                }
        )
    }
}
