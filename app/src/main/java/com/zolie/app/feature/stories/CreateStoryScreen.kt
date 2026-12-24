package com.zolie.app.feature.stories

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonSize
import com.zolie.app.core.designsystem.components.ZolieTextField
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.dto.StickerTypeValues
import com.zolie.app.core.network.dto.StoryAudienceValues
import com.zolie.app.core.ui.HoldInAppBanners
import com.zolie.app.feature.feed.BackgroundSwatch
import com.zolie.app.feature.feed.ConfirmDialog
import com.zolie.app.feature.feed.ErrorNote
import com.zolie.app.feature.feed.FeedBackgrounds
import com.zolie.app.feature.feed.FeedChip
import com.zolie.app.feature.feed.FeedEnv
import com.zolie.app.feature.feed.FeedRoute
import com.zolie.app.feature.feed.FeedSheet
import com.zolie.app.feature.feed.FeedTopBar
import com.zolie.app.feature.feed.FieldLabel
import com.zolie.app.feature.feed.ImageUploader
import com.zolie.app.feature.feed.SheetTitle
import com.zolie.app.feature.feed.feedMessage
import com.zolie.app.feature.media.VideoThumbnail
import com.zolie.app.feature.media.isVideoRefused
import com.zolie.app.feature.media.percent
import com.zolie.app.feature.media.pickedMedia
import com.zolie.app.feature.media.videoUploads

private val STICKER_LABELS = listOf(
    StickerTypeValues.POLL to R.string.feed_sticker_poll,
    StickerTypeValues.QUIZ to R.string.feed_sticker_quiz,
    StickerTypeValues.QUESTION to R.string.feed_sticker_question,
    StickerTypeValues.EMOJI_SLIDER to R.string.feed_sticker_slider,
    StickerTypeValues.COUNTDOWN to R.string.feed_sticker_countdown,
    StickerTypeValues.LINK to R.string.feed_sticker_link
)

@Composable
fun CreateStoryScreen(env: FeedEnv, onClose: () -> Unit) {
    HoldInAppBanners()
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    val container = env.container
    val vm = viewModel(key = "create_story") {
        CreateStoryViewModel(
            env.stories,
            ImageUploader(context.applicationContext.contentResolver, container.mediaApi, container.uploadClient, container.json),
            container.videoUploads(context),
            container.uploadCenter
        )
    }
    var editing by remember { mutableStateOf<StickerDraft?>(null) }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) vm.pickMedia(context.pickedMedia(uri))
    }
    fun close() {
        if (vm.isPosting) return
        if (vm.isDirty) confirmDiscard = true else onClose()
    }
    BackHandler(onBack = ::close)

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        FeedTopBar(stringResource(R.string.feed_story_new), ::close, closeIcon = true) {
            if (!vm.isDirty) {
                IconButton(onClick = { env.navigator.replace(FeedRoute.StoryArchive) }) {
                    Icon(Icons.Outlined.Archive, stringResource(R.string.feed_archive_title), tint = colors.iconDefault)
                }
            }
            ZolieButton(
                text = stringResource(R.string.feed_story_share),
                onClick = { vm.share(onClose) },
                enabled = vm.canShare || vm.isPosting,
                loading = vm.isPosting,
                size = ZolieButtonSize.Small,
                modifier = Modifier.padding(end = ZolieSpacing.sm)
            )
        }
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = ZolieSpacing.lg), contentAlignment = Alignment.Center) {
            StoryPreview(vm, onEditSticker = { editing = it })
        }
        Column(Modifier.padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.sm)) {
            val error = vm.error ?: vm.photo?.error
            if (error != null) {
                ErrorNote(error.feedMessage(context))
                if (vm.photo?.error?.isVideoRefused == false) {
                    TextButton(onClick = vm::upload) { Text(stringResource(R.string.action_retry), color = colors.brandPrimary) }
                }
            }
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FeedChip(
                    label = stringResource(if (vm.photo == null) R.string.video_photo_or_video else R.string.video_change_media),
                    selected = false,
                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
                    icon = ZolieIcons.Image,
                    enabled = !vm.isPosting
                )
                if (vm.photo == null) {
                    FeedBackgrounds.storyKeys.forEachIndexed { index, key ->
                        BackgroundSwatch(key, stringResource(R.string.feed_background_number, index + 1), vm.background == key) {
                            vm.changeBackground(key)
                        }
                    }
                } else {
                    TextButton(onClick = vm::clearPhoto, enabled = !vm.isPosting) {
                        Text(stringResource(if (vm.photo?.isVideo == true) R.string.video_remove else R.string.feed_remove_photo), color = colors.textSecondary)
                    }
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
                STICKER_LABELS.forEach { (type, label) ->
                    val existing = vm.stickers.firstOrNull { it.type == type }
                    FeedChip(
                        label = stringResource(label),
                        selected = existing != null,
                        onClick = { editing = existing ?: StickerDraft(type) },
                        enabled = !vm.isPosting && (existing != null || vm.stickers.size < MAX_STICKERS)
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
                FeedChip(
                    stringResource(R.string.feed_story_everyone),
                    vm.audience == StoryAudienceValues.EVERYONE,
                    { vm.changeAudience(StoryAudienceValues.EVERYONE) }
                )
                FeedChip(
                    stringResource(R.string.feed_visibility_close_friends),
                    vm.audience == StoryAudienceValues.CLOSE_FRIENDS,
                    { vm.changeAudience(StoryAudienceValues.CLOSE_FRIENDS) }
                )
            }
        }
    }

    editing?.let { sticker ->
        StickerEditor(
            initial = sticker,
            exists = vm.stickers.any { it.type == sticker.type },
            env = env,
            onSave = { vm.saveSticker(it); editing = null },
            onRemove = { vm.removeSticker(sticker.type); editing = null },
            onDismiss = { editing = null }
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
private fun StoryPreview(vm: CreateStoryViewModel, onEditSticker: (StickerDraft) -> Unit) {
    val photo = vm.photo
    val now = remember { System.currentTimeMillis() }
    val hint = stringResource(R.string.feed_story_text_hint)
    BoxWithConstraints(
        Modifier
            .fillMaxHeight()
            .aspectRatio(9f / 16f, matchHeightConstraintsFirst = true)
            .clip(RoundedCornerShape(24.dp))
            .background(if (photo == null) FeedBackgrounds.brush(vm.background) else SolidColor(Color.Black))
    ) {
        val width = constraints.maxWidth.toFloat()
        val height = constraints.maxHeight.toFloat()
        if (photo != null) {
            if (photo.isVideo) {
                VideoThumbnail(photo.uri, ContentScale.Fit, vm::videoFrame, Modifier.fillMaxSize())
            } else {
                AsyncImage(
                    model = Uri.parse(photo.uri),
                    contentDescription = stringResource(R.string.feed_a11y_photo),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (photo.mediaId == null && photo.error == null) {
                Column(
                    Modifier.align(Alignment.Center).clip(RoundedCornerShape(18.dp)).background(Color.Black.copy(alpha = 0.55f)).padding(ZolieSpacing.lg),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(progress = { vm.uploadProgress }, color = Color.White, trackColor = Color.White.copy(alpha = 0.3f))
                    Text("${percent(vm.uploadProgress)}%", style = MaterialTheme.typography.labelMedium, color = Color.White)
                }
            }
        } else {
            val style = MaterialTheme.typography.headlineSmall.copy(color = Color.White, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            BasicTextField(
                value = vm.text,
                onValueChange = vm::changeText,
                enabled = !vm.isPosting,
                textStyle = style,
                cursorBrush = SolidColor(Color.White),
                modifier = Modifier.fillMaxSize().semantics { contentDescription = hint },
                decorationBox = { field ->
                    Box(Modifier.fillMaxSize().padding(ZolieSpacing.xl), contentAlignment = Alignment.Center) {
                        if (vm.text.isEmpty()) Text(hint, style = style, color = Color.White.copy(alpha = 0.8f))
                        field()
                    }
                }
            )
        }
        vm.stickers.forEach { sticker ->
            Box(Modifier.stickerPosition(sticker.x, sticker.y)) {
                Box(
                    Modifier
                        .pointerInput(sticker.type, width, height) {
                            detectDragGestures { change, drag ->
                                change.consume()
                                vm.moveSticker(sticker.type, drag.x / width, drag.y / height)
                            }
                        }
                ) {
                    StickerCard(sticker.toPreview(now), interactive = false, callbacks = StickerCallbacks())
                    Box(
                        Modifier
                            .matchParentSize()
                            .clickable(onClickLabel = stringResource(R.string.feed_edit), role = Role.Button) { onEditSticker(sticker) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StickerEditor(
    initial: StickerDraft,
    exists: Boolean,
    env: FeedEnv,
    onSave: (StickerDraft) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = ZolieTheme.colors
    var draft by remember(initial.type) { mutableStateOf(initial) }
    var showProblem by remember { mutableStateOf(false) }
    val hasOptions = draft.type == StickerTypeValues.POLL || draft.type == StickerTypeValues.QUIZ
    val isQuiz = draft.type == StickerTypeValues.QUIZ
    FeedSheet(env.snackbar, onDismiss) {
        SheetTitle(stringResource(STICKER_LABELS.first { it.first == draft.type }.second))
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = ZolieSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)
        ) {
            ZolieTextField(
                value = draft.prompt,
                onValueChange = { draft = draft.copy(prompt = it.take(STICKER_PROMPT_MAX)) },
                placeholder = stringResource(
                    when (draft.type) {
                        StickerTypeValues.LINK -> R.string.feed_sticker_link_label
                        StickerTypeValues.COUNTDOWN -> R.string.feed_sticker_countdown_hint
                        else -> R.string.feed_sticker_prompt_hint
                    }
                )
            )
            if (hasOptions) {
                if (isQuiz) FieldLabel(stringResource(R.string.feed_quiz_pick_right))
                draft.options.forEachIndexed { index, option ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isQuiz) {
                            val label = stringResource(R.string.feed_a11y_right_answer, index + 1)
                            RadioButton(
                                selected = draft.correctOption == index,
                                onClick = { draft = draft.copy(correctOption = index) },
                                modifier = Modifier.semantics { contentDescription = label }
                            )
                        }
                        ZolieTextField(
                            value = option,
                            onValueChange = { value ->
                                draft = draft.copy(options = draft.options.toMutableList().also { it[index] = value.take(STICKER_OPTION_MAX) })
                            },
                            placeholder = stringResource(R.string.composer_poll_option_hint, index + 1),
                            modifier = Modifier.weight(1f)
                        )
                        if (draft.options.size > 2) {
                            IconButton(onClick = {
                                val correct = draft.correctOption
                                draft = draft.copy(
                                    options = draft.options.filterIndexed { i, _ -> i != index },
                                    correctOption = if (correct == index) 0 else if (correct > index) correct - 1 else correct
                                )
                            }) { Icon(ZolieIcons.Close, stringResource(R.string.feed_remove_option), tint = colors.iconInactive) }
                        }
                    }
                }
                if (draft.options.size < 4) {
                    TextButton(onClick = { draft = draft.copy(options = draft.options + "") }) {
                        Text(stringResource(R.string.composer_poll_add_option), color = colors.brandPrimary)
                    }
                }
            }
            when (draft.type) {
                StickerTypeValues.EMOJI_SLIDER -> FlowRow {
                    StickerDraft.SLIDER_EMOJIS.forEach { emoji ->
                        Box(
                            Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(if (draft.emoji == emoji) colors.brandPrimaryContainer else Color.Transparent)
                                .clickable(role = Role.RadioButton) { draft = draft.copy(emoji = emoji) },
                            contentAlignment = Alignment.Center
                        ) { Text(emoji, fontSize = 24.sp) }
                    }
                }
                StickerTypeValues.COUNTDOWN -> FlowRow(horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
                    StickerDraft.COUNTDOWN_HOURS.forEach { hours ->
                        FeedChip(stringResource(R.string.feed_in_hours, hours), draft.countdownHours == hours, { draft = draft.copy(countdownHours = hours) })
                    }
                }
                StickerTypeValues.LINK -> ZolieTextField(
                    value = draft.url,
                    onValueChange = { draft = draft.copy(url = it.take(500)) },
                    placeholder = "https://"
                )
            }
            val problem = draft.problem()
            if (showProblem && problem != null) {
                ErrorNote(
                    stringResource(
                        when (problem) {
                            StickerDraft.Problem.PROMPT -> R.string.feed_sticker_error_prompt
                            StickerDraft.Problem.OPTIONS -> R.string.composer_error_poll_options
                            StickerDraft.Problem.CORRECT -> R.string.feed_sticker_error_correct
                            StickerDraft.Problem.URL -> R.string.feed_sticker_error_url
                        }
                    )
                )
            }
        }
        Row(Modifier.padding(ZolieSpacing.lg), verticalAlignment = Alignment.CenterVertically) {
            if (exists) {
                TextButton(onClick = onRemove, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.feed_remove), color = colors.statusError)
                }
            }
            ZolieButton(
                text = stringResource(R.string.action_done),
                onClick = { if (draft.problem() == null) onSave(draft) else showProblem = true },
                modifier = Modifier.weight(1f)
            )
        }
    }
}
