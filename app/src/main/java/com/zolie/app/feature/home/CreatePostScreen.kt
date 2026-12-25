package com.zolie.app.feature.home

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Poll
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.UserAvatarCircle
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonSize
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.components.ZolieTextField
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.dto.MeDto
import com.zolie.app.feature.feed.BackgroundSwatch
import com.zolie.app.feature.feed.ConfirmDialog
import com.zolie.app.feature.feed.ErrorNote
import com.zolie.app.feature.feed.FeedBackgrounds
import com.zolie.app.feature.feed.FeedChip
import com.zolie.app.feature.feed.FeedEnv
import com.zolie.app.feature.feed.FeedTopBar
import com.zolie.app.feature.feed.FieldLabel
import com.zolie.app.feature.feed.ImageUploader
import com.zolie.app.feature.feed.MAX_CAPTION
import com.zolie.app.feature.feed.SwitchRow
import com.zolie.app.feature.feed.TextPostRules
import com.zolie.app.feature.feed.TextPostSize
import com.zolie.app.feature.feed.TextPostText
import com.zolie.app.feature.feed.VisibilityPicker
import com.zolie.app.feature.feed.feedMessage
import com.zolie.app.feature.feed.localName
import com.zolie.app.feature.feed.posterStyle
import com.zolie.app.feature.media.VideoThumbnail
import com.zolie.app.feature.media.isVideoRefused
import com.zolie.app.feature.media.percent
import com.zolie.app.feature.media.pickedMedia
import com.zolie.app.feature.media.videoUploads
import com.zolie.app.feature.places.PlacePickerSheet

@Composable
fun CreatePostScreen(
    me: MeDto,
    env: FeedEnv,
    onClose: () -> Unit,
    onShared: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    val container = env.container
    val vm = viewModel(key = "composer") {
        CreatePostViewModel(
            repository = env.feed,
            uploader = ImageUploader(context.applicationContext.contentResolver, container.mediaApi, container.uploadClient, container.json),
            videos = container.videoUploads(context),
            center = container.uploadCenter
        )
    }
    val draft = vm.draft
    val editable = !vm.isPublishing
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    var pickPlace by rememberSaveable { mutableStateOf(false) }

    fun close() {
        if (!editable) return
        if (draft.isDirty) confirmDiscard = true else onClose()
    }
    BackHandler(onBack = ::close)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        FeedTopBar(stringResource(R.string.composer_title), ::close, closeIcon = true) {
            ZolieButton(
                text = stringResource(R.string.composer_publish),
                onClick = { vm.publish(onShared) },
                size = ZolieButtonSize.Small,
                loading = vm.isPublishing,
                modifier = Modifier.padding(end = ZolieSpacing.sm)
            )
        }
        // Next to the button that was tapped; at the end of the form it could be out of sight.
        val message = vm.problem?.let { stringResource(it) } ?: vm.error?.feedMessage(context)
        if (message != null) ErrorNote(message, Modifier.padding(horizontal = ZolieSpacing.xl, vertical = ZolieSpacing.xs))
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = ZolieSpacing.xl, vertical = ZolieSpacing.md),
            verticalArrangement = Arrangement.spacedBy(ZolieSpacing.lg)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                UserAvatarCircle(avatarUrl = me.avatarUrl, displayName = me.displayName, size = 40.dp)
                Spacer(Modifier.width(ZolieSpacing.md))
                Column {
                    Text(me.displayName, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                    Text("@${me.username}", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                }
            }
            TypeSelector(draft.type, editable) { type -> vm.edit { it.copy(type = type) } }
            CaptionField(draft, editable) { text -> vm.edit { it.copy(caption = text) } }
            when (draft.type) {
                ComposerType.TEXT -> if (draft.canUseBackground) {
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        BackgroundSwatch(null, stringResource(R.string.feed_background_none), draft.textBackground == null) {
                            vm.edit { it.copy(textBackground = null) }
                        }
                        FeedBackgrounds.keys.forEachIndexed { index, key ->
                            BackgroundSwatch(key, stringResource(R.string.feed_background_number, index + 1), draft.textBackground == key) {
                                vm.edit { it.copy(textBackground = key) }
                            }
                        }
                    }
                }
                ComposerType.PHOTO -> PhotosSection(vm, editable)
                ComposerType.POLL -> PollSection(draft, editable, vm::edit)
            }
            PlaceRow(draft.place?.localName(), editable, onPick = { pickPlace = true }) { vm.edit { it.copy(place = null) } }
            Column {
                FieldLabel(stringResource(R.string.feed_audience))
                VisibilityPicker(draft.visibility, editable) { value -> vm.edit { it.copy(visibility = value) } }
            }
            SwitchRow(
                label = stringResource(R.string.feed_allow_comments),
                checked = draft.commentsEnabled,
                onChange = { value -> vm.edit { it.copy(commentsEnabled = value) } },
                enabled = editable
            )
        }
    }

    if (pickPlace) {
        PlacePickerSheet(
            repository = env.places,
            snackbar = env.snackbar,
            onPick = { place ->
                pickPlace = false
                vm.edit { it.copy(place = place) }
            },
            onDismiss = { pickPlace = false }
        )
    }
    if (confirmDiscard) {
        ConfirmDialog(
            title = stringResource(R.string.feed_discard_title),
            body = stringResource(R.string.feed_discard_body),
            confirmLabel = stringResource(R.string.feed_discard),
            onConfirm = onClose,
            onDismiss = { confirmDiscard = false }
        )
    }
}

@Composable
private fun TypeSelector(selected: ComposerType, enabled: Boolean, onSelect: (ComposerType) -> Unit) {
    val colors = ZolieTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().clip(CircleShape).background(colors.surfaceContainer).padding(ZolieSpacing.xs),
        horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.xs)
    ) {
        TypePill(Icons.Outlined.TextFields, R.string.composer_type_text, selected == ComposerType.TEXT, enabled, Modifier.weight(1f)) { onSelect(ComposerType.TEXT) }
        TypePill(ZolieIcons.Image, R.string.composer_type_photo, selected == ComposerType.PHOTO, enabled, Modifier.weight(1f)) { onSelect(ComposerType.PHOTO) }
        TypePill(Icons.Outlined.Poll, R.string.composer_type_poll, selected == ComposerType.POLL, enabled, Modifier.weight(1f)) { onSelect(ComposerType.POLL) }
    }
}

@Composable
private fun TypePill(icon: ImageVector, label: Int, selected: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = ZolieTheme.colors
    val tint = if (selected) colors.brandOnPrimary else colors.textSecondary
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(if (selected) colors.brandPrimary else Color.Transparent)
            .selectable(selected = selected, enabled = enabled, role = Role.Tab, onClick = onClick)
            .heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            text = stringResource(label),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = tint,
            maxLines = 1
        )
    }
}

@Composable
private fun CaptionField(draft: ComposerDraft, enabled: Boolean, onChange: (String) -> Unit) {
    val colors = ZolieTheme.colors
    val hint = stringResource(if (draft.type == ComposerType.POLL) R.string.feed_poll_question_hint else R.string.composer_caption_hint)
    if (draft.canUseBackground && draft.textBackground != null) {
        val base = when (TextPostRules.size(draft.caption)) {
            TextPostSize.EMOJI -> MaterialTheme.typography.displayMedium
            TextPostSize.HUGE -> MaterialTheme.typography.headlineLarge
            TextPostSize.LARGE -> MaterialTheme.typography.headlineSmall
            TextPostSize.BODY -> MaterialTheme.typography.titleLarge
        }
        val style = posterStyle("bold", base).copy(color = Color.White, textAlign = TextAlign.Center)
        BasicTextField(
            value = draft.caption,
            onValueChange = onChange,
            enabled = enabled,
            textStyle = style,
            cursorBrush = SolidColor(Color.White),
            modifier = Modifier.fillMaxWidth().animateContentSize(),
            decorationBox = { field ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 240.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(FeedBackgrounds.brush(draft.textBackground))
                        .padding(ZolieSpacing.xxl),
                    contentAlignment = Alignment.Center
                ) {
                    if (draft.caption.isEmpty()) Text(hint, style = style, color = Color.White.copy(alpha = 0.8f))
                    field()
                }
            }
        )
        return
    }
    Column {
        ZolieTextField(
            value = draft.caption,
            onValueChange = onChange,
            placeholder = hint,
            singleLine = false,
            maxLines = 8,
            enabled = enabled
        )
        if (draft.caption.length > MAX_CAPTION - 200) {
            Text(
                text = "${draft.caption.length}/$MAX_CAPTION",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                modifier = Modifier.align(Alignment.End)
            )
        }
        if (draft.type == ComposerType.TEXT && draft.photos.isEmpty() && draft.caption.isNotBlank()) {
            Text(
                stringResource(R.string.composer_preview),
                style = MaterialTheme.typography.labelLarge,
                color = colors.textSecondary,
                modifier = Modifier.padding(top = ZolieSpacing.lg, bottom = ZolieSpacing.sm)
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(ZolieRadius.xl))
                    .background(colors.surfaceDefault)
                    .border(1.dp, colors.borderSubtle, RoundedCornerShape(ZolieRadius.xl))
                    .padding(ZolieSpacing.lg)
            ) { TextPostText(draft.caption) }
        }
    }
}

@Composable
private fun PhotosSection(vm: CreatePostViewModel, enabled: Boolean) {
    val context = LocalContext.current
    val photos = vm.draft.photos
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(CreatePostViewModel.MAX_PHOTOS)
    ) { uris: List<Uri> -> vm.addMedia(uris.map(context::pickedMedia)) }
    Column(verticalArrangement = Arrangement.spacedBy(ZolieSpacing.md)) {
        photos.forEach { photo -> PhotoRow(photo, vm, enabled) }
        if (photos.size < CreatePostViewModel.MAX_PHOTOS) {
            ZolieButton(
                text = stringResource(if (photos.isEmpty()) R.string.feed_pick_photos else R.string.feed_add_photos),
                onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
                modifier = Modifier.fillMaxWidth(),
                style = ZolieButtonStyle.Tonal,
                size = ZolieButtonSize.Pill,
                enabled = enabled
            )
        }
        Text(
            text = stringResource(R.string.feed_photo_count, photos.size, CreatePostViewModel.MAX_PHOTOS),
            style = MaterialTheme.typography.bodySmall,
            color = ZolieTheme.colors.textSecondary
        )
        Text(
            text = stringResource(R.string.video_limits),
            style = MaterialTheme.typography.bodySmall,
            color = ZolieTheme.colors.textSecondary
        )
    }
}

@Composable
private fun PhotoRow(photo: ComposerPhoto, vm: CreatePostViewModel, enabled: Boolean) {
    val colors = ZolieTheme.colors
    val error = photo.error
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ZolieRadius.lg))
            .border(1.dp, if (error != null) colors.statusError else colors.borderSubtle, RoundedCornerShape(ZolieRadius.lg))
            .padding(ZolieSpacing.sm)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Box(Modifier.size(88.dp).clip(RoundedCornerShape(ZolieRadius.md)), contentAlignment = Alignment.Center) {
                if (photo.isVideo) {
                    VideoThumbnail(photo.uri, ContentScale.Crop, vm::videoFrame, Modifier.fillMaxSize())
                } else {
                    AsyncImage(
                        model = Uri.parse(photo.uri),
                        contentDescription = photo.altText.ifBlank { stringResource(R.string.feed_a11y_photo) },
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                if (error != null && !error.isVideoRefused) {
                    IconButton(
                        onClick = { vm.retryPhoto(photo.key) },
                        modifier = Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.6f))
                    ) { Icon(Icons.Rounded.Refresh, stringResource(R.string.action_retry), tint = Color.White) }
                } else if (error == null && photo.mediaId == null) {
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            progress = { photo.progress },
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.3f),
                            modifier = Modifier.size(40.dp)
                        )
                        Text("${percent(photo.progress)}%", style = MaterialTheme.typography.labelSmall, color = Color.White)
                    }
                }
            }
            Spacer(Modifier.width(ZolieSpacing.sm))
            ZolieTextField(
                value = photo.altText,
                onValueChange = { vm.setAltText(photo.key, it) },
                placeholder = stringResource(if (photo.isVideo) R.string.video_alt_hint else R.string.feed_alt_hint),
                singleLine = false,
                maxLines = 3,
                enabled = enabled,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { vm.removePhoto(photo.key) }, enabled = enabled) {
                Icon(ZolieIcons.Close, stringResource(if (photo.isVideo) R.string.video_remove else R.string.feed_remove_photo), tint = colors.iconInactive)
            }
        }
        if (error != null) {
            Text(
                text = error.feedMessage(LocalContext.current),
                style = MaterialTheme.typography.bodySmall,
                color = colors.statusError,
                modifier = Modifier.padding(top = ZolieSpacing.xs)
            )
        }
    }
}

@Composable
private fun PollSection(draft: ComposerDraft, enabled: Boolean, edit: ((ComposerDraft) -> ComposerDraft) -> Unit) {
    val colors = ZolieTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
        draft.pollOptions.forEachIndexed { index, option ->
            ZolieTextField(
                value = option,
                onValueChange = { value ->
                    edit { d ->
                        d.copy(pollOptions = d.pollOptions.toMutableList().also { it[index] = value.take(CreatePostViewModel.MAX_POLL_OPTION) })
                    }
                },
                placeholder = stringResource(R.string.composer_poll_option_hint, index + 1),
                enabled = enabled,
                trailingIcon = if (draft.pollOptions.size > 2) {
                    {
                        IconButton(
                            onClick = { edit { d -> d.copy(pollOptions = d.pollOptions.filterIndexed { i, _ -> i != index }) } },
                            enabled = enabled
                        ) { Icon(ZolieIcons.Close, stringResource(R.string.feed_remove_option), tint = colors.iconInactive) }
                    }
                } else null
            )
        }
        if (draft.pollOptions.size < CreatePostViewModel.MAX_POLL_OPTIONS) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(enabled = enabled, role = Role.Button) { edit { it.copy(pollOptions = it.pollOptions + "") } }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = ZolieSpacing.md),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(ZolieIcons.Add, contentDescription = null, tint = colors.brandPrimary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.composer_poll_add_option), style = MaterialTheme.typography.labelLarge, color = colors.brandPrimary)
            }
        }
        FieldLabel(stringResource(R.string.feed_poll_length))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
            PollDuration.entries.forEach { duration ->
                val label = when (duration) {
                    PollDuration.ONE_DAY -> R.string.feed_poll_one_day
                    PollDuration.THREE_DAYS -> R.string.feed_poll_three_days
                    PollDuration.ONE_WEEK -> R.string.feed_poll_one_week
                    PollDuration.NO_END -> R.string.feed_poll_no_end
                }
                FeedChip(stringResource(label), draft.pollDuration == duration, { edit { it.copy(pollDuration = duration) } }, enabled = enabled)
            }
        }
        SwitchRow(stringResource(R.string.feed_poll_allow_multiple), draft.pollAllowMultiple, { v -> edit { it.copy(pollAllowMultiple = v) } }, enabled = enabled)
        SwitchRow(stringResource(R.string.feed_poll_show_results), draft.pollShowResults, { v -> edit { it.copy(pollShowResults = v) } }, enabled = enabled)
    }
}

@Composable
fun PlaceRow(name: String?, enabled: Boolean, onPick: () -> Unit, onClear: (() -> Unit)?) {
    val colors = ZolieTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ZolieRadius.lg))
            .background(colors.surfaceContainer)
            .clickable(enabled = enabled, role = Role.Button, onClick = onPick)
            .heightIn(min = 52.dp)
            .padding(start = ZolieSpacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(ZolieIcons.LocationOn, contentDescription = null, tint = colors.brandPrimary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(ZolieSpacing.sm))
        Text(
            text = name ?: stringResource(R.string.composer_place_label),
            style = MaterialTheme.typography.bodyMedium,
            color = if (name == null) colors.textSecondary else colors.textPrimary,
            modifier = Modifier.weight(1f)
        )
        if (name != null && onClear != null) {
            IconButton(onClick = onClear, enabled = enabled) {
                Icon(ZolieIcons.Close, stringResource(R.string.feed_remove_place), tint = colors.iconInactive)
            }
        }
    }
}
