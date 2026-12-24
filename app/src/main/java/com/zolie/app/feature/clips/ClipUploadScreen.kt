package com.zolie.app.feature.clips

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.components.ZolieTextField
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.di.AppContainer
import com.zolie.app.core.ui.HoldInAppBanners
import com.zolie.app.feature.media.videoUploads
import com.zolie.app.feature.people.ConfirmDialog
import com.zolie.app.feature.people.MessageEffect
import com.zolie.app.feature.people.PeopleScaffold
import com.zolie.app.feature.people.PillTabs

@Composable
fun ClipUploadScreen(soundId: String?, container: AppContainer, onBack: () -> Unit) {
    HoldInAppBanners()
    val context = LocalContext.current
    val viewModel = viewModel {
        ClipUploadViewModel(soundId, container.videoUploads(context), container.clipsRepository(), container.realtime.events, container.uploadCenter)
    }
    MessageEffect(viewModel)
    var confirmLeave by rememberSaveable { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.pick(uri.toString())
    }
    val pick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) }
    val step = viewModel.step
    val leave = {
        when (step) {
            ClipUploadStep.PICK -> onBack()
            ClipUploadStep.TRIM -> confirmLeave = true
            ClipUploadStep.DETAILS -> viewModel.backToTrim()
        }
    }
    BackHandler(enabled = step != ClipUploadStep.PICK, onBack = leave)

    PeopleScaffold(title = stringResource(R.string.people_clip_new), onBack = leave) {
        when (step) {
            ClipUploadStep.PICK -> StatusPage(
                Icons.Outlined.VideoLibrary,
                title = stringResource(R.string.people_upload_pick_title),
                body = viewModel.problem?.let { stringResource(it.messageResId) } ?: stringResource(R.string.people_upload_pick_body),
                bodyIsError = viewModel.problem != null
            ) {
                SoundNote(viewModel)
                ZolieButton(
                    stringResource(R.string.people_upload_choose), pick, loading = viewModel.isReading, modifier = Modifier.fillMaxWidth()
                )
            }
            ClipUploadStep.TRIM -> TrimStep(viewModel, onChange = pick)
            ClipUploadStep.DETAILS -> DetailsStep(viewModel, onShare = { viewModel.share(onBack) })
        }
    }
    if (confirmLeave) {
        ConfirmDialog(
            title = stringResource(R.string.people_upload_discard_title),
            body = stringResource(R.string.people_upload_discard_body),
            confirmLabel = stringResource(R.string.people_upload_discard),
            onConfirm = onBack,
            onDismiss = { confirmLeave = false }
        )
    }
}

@Composable
private fun TrimStep(viewModel: ClipUploadViewModel, onChange: () -> Unit) {
    val colors = ZolieTheme.colors
    val clip = viewModel.clip ?: return
    val trim = viewModel.trim
    val sliderColors = SliderDefaults.colors(
        thumbColor = colors.brandPrimary, activeTrackColor = colors.brandPrimary, inactiveTrackColor = colors.borderDefault
    )
    Column(Modifier.fillMaxSize().imePadding()) {
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(ZolieSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                CoverPreview(viewModel, Modifier.width(132.dp))
                Spacer(Modifier.width(ZolieSpacing.lg))
                Column {
                    SoundNote(viewModel)
                    ZolieButton(
                        stringResource(R.string.people_upload_change), onChange,
                        style = ZolieButtonStyle.Tonal, loading = viewModel.isReading
                    )
                    viewModel.problem?.let {
                        Text(
                            stringResource(it.messageResId), style = MaterialTheme.typography.bodySmall, color = colors.statusError,
                            modifier = Modifier.padding(top = ZolieSpacing.sm)
                        )
                    }
                }
            }
            Spacer(Modifier.height(ZolieSpacing.sm))

            val trimLabel = stringResource(R.string.people_trim)
            SliderLabel(trimLabel, "${clipTime(trim.startMs)} – ${clipTime(trim.endMs)}")
            RangeSlider(
                value = trim.startMs.toFloat()..trim.endMs.toFloat(),
                onValueChange = { viewModel.onTrimChange(it.start.toInt(), it.endInclusive.toInt()) },
                valueRange = 0f..clip.durationMs.toFloat(),
                colors = sliderColors,
                // Handles start at the screen edge, where a drag would otherwise be taken as "back".
                modifier = Modifier.systemGestureExclusion().semantics { contentDescription = trimLabel }
            )
            val tooLong = clip.durationMs > CLIP_MAX_MS
            Text(
                if (tooLong) stringResource(R.string.video_trim_needed, CLIP_MAX_MS / 1_000) else stringResource(R.string.people_trim_hint),
                style = MaterialTheme.typography.bodySmall,
                color = if (tooLong) colors.textPrimary else colors.textTertiary
            )

            if (clip.isHdr) {
                Text(
                    stringResource(R.string.video_hdr_note), style = MaterialTheme.typography.bodySmall, color = colors.textSecondary
                )
            }

            val coverLabel = stringResource(R.string.people_cover)
            SliderLabel(coverLabel, clipTime(trim.coverMs))
            Slider(
                value = trim.coverMs.toFloat(),
                onValueChange = { viewModel.onCoverChange(it.toInt()) },
                valueRange = trim.startMs.toFloat()..trim.endMs.toFloat(),
                colors = sliderColors,
                modifier = Modifier.systemGestureExclusion().semantics { contentDescription = coverLabel }
            )
        }
        ZolieButton(
            stringResource(R.string.video_next), viewModel::next, enabled = !viewModel.isReading,
            modifier = Modifier.fillMaxWidth().padding(ZolieSpacing.lg)
        )
    }
}

@Composable
private fun DetailsStep(viewModel: ClipUploadViewModel, onShare: () -> Unit) {
    val colors = ZolieTheme.colors
    Column(Modifier.fillMaxSize().imePadding()) {
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(ZolieSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)
        ) {
            CoverPreview(viewModel, Modifier.width(96.dp))
            ZolieTextField(
                value = viewModel.caption,
                onValueChange = viewModel::onCaptionChange,
                label = stringResource(R.string.people_caption),
                placeholder = stringResource(R.string.people_caption_hint),
                singleLine = false,
                maxLines = 6
            )
            Text(
                stringResource(R.string.people_visibility), style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary, modifier = Modifier.padding(top = ZolieSpacing.sm)
            )
            PillTabs(
                tabs = listOf(
                    "public" to stringResource(R.string.people_visibility_public),
                    "followers" to stringResource(R.string.profile_followers),
                    "close_friends" to stringResource(R.string.people_close_friend)
                ),
                selected = viewModel.visibility,
                onSelect = { viewModel.visibility = it }
            )
        }
        ZolieButton(
            stringResource(R.string.people_clip_publish), onShare, modifier = Modifier.fillMaxWidth().padding(ZolieSpacing.lg)
        )
    }
}

@Composable
private fun CoverPreview(viewModel: ClipUploadViewModel, modifier: Modifier) {
    Box(modifier.aspectRatio(9f / 16f).clip(RoundedCornerShape(ZolieRadius.lg)).background(Color.Black)) {
        viewModel.cover?.let {
            Image(
                it.asImageBitmap(), contentDescription = stringResource(R.string.people_cover),
                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun SliderLabel(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.titleSmall, color = ZolieTheme.colors.textPrimary, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.labelLarge, color = ZolieTheme.colors.textSecondary)
    }
}

@Composable
private fun SoundNote(viewModel: ClipUploadViewModel) {
    val sound = viewModel.sound ?: return
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = ZolieSpacing.md)) {
        Icon(Icons.Outlined.MusicNote, null, tint = ZolieTheme.colors.brandPrimary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(ZolieSpacing.xs))
        Text(sound.label(), style = MaterialTheme.typography.labelLarge, color = ZolieTheme.colors.textPrimary)
    }
}

@Composable
private fun StatusPage(
    icon: ImageVector,
    title: String,
    body: String,
    bodyIsError: Boolean = false,
    actions: @Composable () -> Unit
) {
    val colors = ZolieTheme.colors
    Column(
        modifier = Modifier.fillMaxSize().padding(ZolieSpacing.xxl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, null, tint = colors.brandPrimary, modifier = Modifier.size(56.dp))
        Spacer(Modifier.height(ZolieSpacing.lg))
        Text(title, style = MaterialTheme.typography.titleLarge, color = colors.textPrimary, textAlign = TextAlign.Center)
        Spacer(Modifier.height(ZolieSpacing.sm))
        Text(
            body, style = MaterialTheme.typography.bodyMedium,
            color = if (bodyIsError) colors.statusError else colors.textSecondary, textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(ZolieSpacing.xl))
        actions()
    }
}
