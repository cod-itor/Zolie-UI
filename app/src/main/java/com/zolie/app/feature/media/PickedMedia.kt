package com.zolie.app.feature.media

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.zolie.app.R

data class PickedMedia(val uri: String, val isVideo: Boolean)

fun Context.pickedMedia(uri: Uri): PickedMedia =
    PickedMedia(uri.toString(), isVideo = contentResolver.getType(uri)?.startsWith("video/") == true)

/** The first frame of a picked video, with a camera sign so it isn't taken for a photo. */
@Composable
fun VideoThumbnail(uri: String, contentScale: ContentScale, loadFrame: suspend (String) -> Bitmap?, modifier: Modifier = Modifier) {
    val frame by produceState<Bitmap?>(null, uri) { value = loadFrame(uri) }
    Box(modifier.background(Color.Black)) {
        frame?.let {
            Image(
                it.asImageBitmap(), contentDescription = stringResource(R.string.video_a11y),
                contentScale = contentScale, modifier = Modifier.fillMaxSize()
            )
        }
        Icon(
            Icons.Outlined.Videocam,
            contentDescription = if (frame == null) stringResource(R.string.video_a11y) else null,
            tint = Color.White,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(4.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.55f))
                .padding(4.dp)
                .size(14.dp)
        )
    }
}
