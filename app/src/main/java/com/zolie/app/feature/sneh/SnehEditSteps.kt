package com.zolie.app.feature.sneh

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonSize
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.components.ZolieDropdownMenu
import com.zolie.app.core.designsystem.components.ZolieSlider
import com.zolie.app.core.designsystem.components.ZolieSwitch
import com.zolie.app.core.designsystem.components.ZolieTextField
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.dto.DatingPromptDto
import com.zolie.app.core.ui.UiState
import com.zolie.app.core.ui.ZolieStateContent
import kotlin.math.roundToInt

private const val PHOTO_COLUMNS = 3

@Composable
internal fun SnehEditStepContent(
    viewModel: SnehProfileViewModel,
    repository: SnehRepository,
    step: SnehEditStep,
    isSetup: Boolean,
    onSkip: () -> Unit
) {
    LaunchedEffect(viewModel, step) { viewModel.open(step, isSetup) }
    when (step) {
        SnehEditStep.ABOUT -> StepPage(step, isSetup) { AboutStep(viewModel, isSetup) }
        SnehEditStep.PHOTOS -> StepPage(step, isSetup) { PhotosStep(viewModel, isSetup, onSkip) }
        SnehEditStep.PROMPTS -> StepPage(step, isSetup) { PromptsStep(viewModel, isSetup, onSkip) }
        SnehEditStep.PREFERENCES -> StepPage(step, isSetup) { PreferencesStep(viewModel, isSetup) }
        SnehEditStep.LOCATION -> Column(modifier = Modifier.fillMaxSize()) {
            if (isSetup) StepProgress(step, Modifier.padding(horizontal = ZolieSpacing.lg))
            SnehLocationPrompt(
                repository = repository,
                onSaved = viewModel::onLocationSaved,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                secondaryLabel = if (isSetup) stringResource(R.string.sneh_setup_later) else null,
                onSecondary = onSkip
            )
        }
    }
}

@Composable
private fun StepPage(step: SnehEditStep, isSetup: Boolean, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = ZolieSpacing.lg)
            .padding(bottom = SnehDockSpace),
        verticalArrangement = Arrangement.spacedBy(ZolieSpacing.lg)
    ) {
        if (isSetup) StepProgress(step)
        content()
    }
}

@Composable
private fun StepProgress(step: SnehEditStep, modifier: Modifier = Modifier) {
    val colors = ZolieTheme.colors
    val total = SnehEditStep.entries.size
    Column(modifier = modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(total) { position ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(if (position <= step.ordinal) colors.brandAccent else colors.borderSubtle)
                )
            }
        }
        Spacer(modifier = Modifier.height(ZolieSpacing.sm))
        Text(
            text = stringResource(R.string.sneh_setup_step, step.ordinal + 1, total),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = colors.textSecondary
        )
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = ZolieTheme.colors.textPrimary
    )
}

@Composable
private fun InlineError(error: AppError, onRetry: () -> Unit) {
    val colors = ZolieTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
        Text(
            text = error.snehMessage(LocalContext.current),
            style = MaterialTheme.typography.bodySmall,
            color = colors.statusError
        )
        ZolieButton(
            text = stringResource(R.string.action_retry),
            onClick = onRetry,
            style = ZolieButtonStyle.Tonal,
            size = ZolieButtonSize.Small
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OptionGroup(
    label: String,
    options: List<SnehOption>,
    selected: String?,
    onSelect: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
        FieldLabel(label)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)
        ) {
            options.forEach { option ->
                SnehChoiceChip(
                    label = stringResource(option.labelRes),
                    selected = option.value == selected,
                    onClick = { onSelect(option.value) },
                    singleChoice = true
                )
            }
        }
    }
}

@Composable
private fun ColumnScope.AboutStep(viewModel: SnehProfileViewModel, isSetup: Boolean) {
    val form = viewModel.about
    OptionGroup(
        label = stringResource(R.string.sneh_setup_gender),
        options = SnehGenderOptions,
        selected = form.gender,
        onSelect = { value -> viewModel.updateAbout { it.copy(gender = value) } }
    )
    OptionGroup(
        label = stringResource(R.string.sneh_setup_goal),
        options = SnehGoalOptions,
        selected = form.lookingFor,
        onSelect = { value -> viewModel.updateAbout { it.copy(lookingFor = value) } }
    )
    ZolieTextField(
        value = form.bio,
        onValueChange = { value -> viewModel.updateAbout { it.copy(bio = value.take(SnehLimits.BIO)) } },
        label = stringResource(R.string.sneh_setup_bio),
        placeholder = stringResource(R.string.sneh_setup_bio_hint),
        helperText = stringResource(R.string.sneh_field_counter, form.bio.length, SnehLimits.BIO),
        singleLine = false,
        maxLines = 5
    )
    ZolieTextField(
        value = form.occupation,
        onValueChange = { value -> viewModel.updateAbout { it.copy(occupation = value.take(SnehLimits.WORK)) } },
        label = stringResource(R.string.sneh_setup_work)
    )
    ZolieTextField(
        value = form.education,
        onValueChange = { value -> viewModel.updateAbout { it.copy(education = value.take(SnehLimits.WORK)) } },
        label = stringResource(R.string.sneh_setup_education)
    )
    ZolieTextField(
        value = form.city,
        onValueChange = { value -> viewModel.updateAbout { it.copy(city = value.take(SnehLimits.CITY)) } },
        label = stringResource(R.string.sneh_setup_city)
    )
    InterestPicker(viewModel)
    SnehPanel {
        FieldLabel(stringResource(R.string.sneh_setup_show_title))
        VisibilityRow(stringResource(R.string.sneh_setup_show_age), form.showAge) { on ->
            viewModel.updateAbout { it.copy(showAge = on) }
        }
        VisibilityRow(stringResource(R.string.sneh_setup_show_distance), form.showDistance) { on ->
            viewModel.updateAbout { it.copy(showDistance = on) }
        }
        VisibilityRow(stringResource(R.string.sneh_setup_show_city), form.showCity) { on ->
            viewModel.updateAbout { it.copy(showCity = on) }
        }
        VisibilityRow(stringResource(R.string.sneh_setup_show_work), form.showOccupation) { on ->
            viewModel.updateAbout { it.copy(showOccupation = on) }
        }
        VisibilityRow(stringResource(R.string.sneh_setup_show_education), form.showEducation) { on ->
            viewModel.updateAbout { it.copy(showEducation = on) }
        }
    }
    if (form.gender == null) {
        Text(
            text = stringResource(R.string.sneh_setup_gender_required),
            style = MaterialTheme.typography.bodySmall,
            color = ZolieTheme.colors.textSecondary
        )
    }
    SnehStepFooter(
        isSetup = isSetup,
        enabled = viewModel.canSaveAbout,
        isSaving = viewModel.isSaving,
        onSave = { viewModel.save(SnehEditStep.ABOUT) }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InterestPicker(viewModel: SnehProfileViewModel) {
    val isKhmer = isKhmerLocale()
    val picked = viewModel.about.interestIds
    Column(verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
        FieldLabel(stringResource(R.string.sneh_setup_interests, picked.size))
        when (val state = viewModel.interests) {
            UiState.Loading -> SnehSkeletonBlock(modifier = Modifier.fillMaxWidth().height(88.dp))
            UiState.Empty -> Text(
                text = stringResource(R.string.sneh_setup_interests_empty),
                style = MaterialTheme.typography.bodySmall,
                color = ZolieTheme.colors.textSecondary
            )
            is UiState.Error -> InlineError(state.error, viewModel::loadInterests)
            is UiState.Content -> FlowRow(
                horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)
            ) {
                state.data.forEach { interest ->
                    SnehChoiceChip(
                        label = interest.label(isKhmer),
                        selected = interest.id in picked,
                        onClick = { viewModel.toggleInterest(interest.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun VisibilityRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = ZolieSpacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = ZolieTheme.colors.textPrimary,
            modifier = Modifier.weight(1f)
        )
        ZolieSwitch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun ColumnScope.PhotosStep(viewModel: SnehProfileViewModel, isSetup: Boolean, onSkip: () -> Unit) {
    val colors = ZolieTheme.colors
    val photos = viewModel.photos
    val room = SnehLimits.PHOTOS - photos.size
    val request = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
    val manyPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(SnehLimits.PHOTOS)
    ) { uris -> if (uris.isNotEmpty()) viewModel.addPhotos(uris.map(Uri::toString)) }
    val singlePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) viewModel.addPhotos(listOf(uri.toString())) }

    Text(
        text = stringResource(R.string.sneh_setup_photos_body, SnehLimits.PHOTOS),
        style = MaterialTheme.typography.bodyMedium,
        color = colors.textSecondary
    )
    Column(verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
        (0 until SnehLimits.PHOTOS).chunked(PHOTO_COLUMNS).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
                row.forEach { index ->
                    val tile = Modifier
                        .weight(1f)
                        .aspectRatio(3f / 4f)
                    val slot = photos.getOrNull(index)
                    if (slot != null) {
                        PhotoTile(
                            slot = slot,
                            index = index,
                            count = photos.size,
                            onMove = { target -> viewModel.movePhoto(slot.key, target) },
                            onRemove = { viewModel.removePhoto(slot.key) },
                            onRetry = { viewModel.retryPhoto(slot.key) },
                            modifier = tile
                        )
                    } else {
                        AddPhotoTile(
                            onClick = { if (room == 1) singlePicker.launch(request) else manyPicker.launch(request) },
                            modifier = tile
                        )
                    }
                }
            }
        }
    }
    Text(
        text = stringResource(R.string.sneh_setup_photos_hint),
        style = MaterialTheme.typography.bodySmall,
        color = colors.textTertiary
    )
    SnehStepFooter(
        isSetup = isSetup,
        enabled = viewModel.canSavePhotos,
        isSaving = viewModel.isSaving,
        onSave = { viewModel.save(SnehEditStep.PHOTOS) },
        onSkip = onSkip
    )
}

@Composable
private fun AddPhotoTile(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = ZolieTheme.colors
    val shape = RoundedCornerShape(ZolieRadius.lg)
    Column(
        modifier = modifier
            .clip(shape)
            .background(colors.surfaceContainer)
            .border(1.dp, colors.borderDefault, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(ZolieSpacing.sm),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Outlined.AddPhotoAlternate,
            contentDescription = null,
            tint = colors.brandPrimary,
            modifier = Modifier.size(26.dp)
        )
        Spacer(modifier = Modifier.height(ZolieSpacing.xs))
        Text(
            text = stringResource(R.string.sneh_setup_photo_add),
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun PhotoTile(
    slot: SnehPhotoSlot,
    index: Int,
    count: Int,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    var menuOpen by remember { mutableStateOf(false) }
    val description = stringResource(R.string.sneh_setup_photo_position, index + 1, count)
    Box(modifier = modifier) {
        SnehPhoto(
            url = slot.image,
            contentDescription = null,
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(ZolieRadius.lg))
                .clickable(role = Role.Button, onClickLabel = stringResource(R.string.sneh_setup_photo_options)) { menuOpen = true }
                .semantics { contentDescription = description }
        )
        when (slot.status) {
            SnehPhotoStatus.READY -> Unit
            SnehPhotoStatus.UPLOADING -> PhotoOverlay {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(26.dp))
            }
            SnehPhotoStatus.FAILED -> PhotoOverlay(onClick = onRetry) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Outlined.Refresh, contentDescription = null, tint = Color.White)
                    Text(
                        text = stringResource(R.string.action_retry),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White
                    )
                }
            }
        }
        if (index == 0) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
                    .clip(CircleShape)
                    .background(colors.brandAccent)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Star, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = stringResource(R.string.sneh_setup_photo_main),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White
                )
            }
        }
        IconButton(onClick = onRemove, modifier = Modifier.align(Alignment.TopEnd)) {
            Icon(
                imageVector = ZolieIcons.Close,
                contentDescription = stringResource(R.string.sneh_setup_photo_remove, index + 1),
                tint = Color.White,
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(4.dp)
            )
        }
        PhotoMenu(
            expanded = menuOpen,
            index = index,
            count = count,
            onDismiss = { menuOpen = false },
            onMove = onMove,
            onRemove = onRemove
        )
    }
}

@Composable
private fun PhotoOverlay(onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(ZolieRadius.lg))
            .background(Color.Black.copy(alpha = 0.45f))
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun PhotoMenu(
    expanded: Boolean,
    index: Int,
    count: Int,
    onDismiss: () -> Unit,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit
) {
    val colors = ZolieTheme.colors

    @Composable
    fun entry(labelRes: Int, action: () -> Unit) {
        DropdownMenuItem(
            text = { Text(text = stringResource(labelRes), color = colors.textPrimary) },
            onClick = {
                onDismiss()
                action()
            }
        )
    }

    ZolieDropdownMenu(expanded = expanded, onDismissRequest = onDismiss, containerColor = colors.surfaceDefault) {
        if (index > 0) {
            entry(R.string.sneh_setup_photo_make_main) { onMove(0) }
            entry(R.string.sneh_setup_photo_earlier) { onMove(index - 1) }
        }
        if (index < count - 1) entry(R.string.sneh_setup_photo_later) { onMove(index + 1) }
        entry(R.string.sneh_setup_photo_delete, onRemove)
    }
}

@Composable
private fun ColumnScope.PromptsStep(viewModel: SnehProfileViewModel, isSetup: Boolean, onSkip: () -> Unit) {
    val colors = ZolieTheme.colors
    val isKhmer = isKhmerLocale()
    val drafts = viewModel.promptDrafts
    val savedLabels = viewModel.profile?.promptAnswers.orEmpty().associate { it.promptId to it.promptLabel(isKhmer) }

    Text(
        text = stringResource(R.string.sneh_setup_prompts_body, SnehLimits.PROMPTS),
        style = MaterialTheme.typography.bodyMedium,
        color = colors.textSecondary
    )
    when (val state = viewModel.prompts) {
        UiState.Loading -> SnehSkeletonBlock(modifier = Modifier.fillMaxWidth().height(140.dp))
        UiState.Empty -> Text(
            text = stringResource(R.string.sneh_setup_prompts_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary
        )
        is UiState.Error -> InlineError(state.error, viewModel::loadPrompts)
        is UiState.Content -> {
            val labels = savedLabels + state.data.associate { it.id to it.label(isKhmer) }
            drafts.forEach { draft ->
                PromptEditor(
                    label = labels[draft.promptId].orEmpty(),
                    draft = draft,
                    onChange = { viewModel.updatePrompt(draft.promptId, it) },
                    onRemove = { viewModel.removePrompt(draft.promptId) }
                )
            }
            val unused = state.data.filter { prompt -> drafts.none { it.promptId == prompt.id } }
            if (drafts.size < SnehLimits.PROMPTS && unused.isNotEmpty()) {
                AddPromptButton(prompts = unused, isKhmer = isKhmer, onPick = viewModel::addPrompt)
            }
            if (drafts.any { it.answer.isBlank() }) {
                Text(
                    text = stringResource(R.string.sneh_setup_prompts_incomplete),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        }
    }
    SnehStepFooter(
        isSetup = isSetup,
        enabled = viewModel.canSavePrompts,
        isSaving = viewModel.isSaving,
        onSave = { viewModel.save(SnehEditStep.PROMPTS) },
        onSkip = onSkip
    )
}

@Composable
private fun PromptEditor(label: String, draft: SnehPromptDraft, onChange: (String) -> Unit, onRemove: () -> Unit) {
    val colors = ZolieTheme.colors
    SnehPanel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = colors.brandAccent,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onRemove) {
                Icon(
                    imageVector = ZolieIcons.Close,
                    contentDescription = stringResource(R.string.sneh_setup_prompt_remove),
                    tint = colors.iconInactive
                )
            }
        }
        ZolieTextField(
            value = draft.answer,
            onValueChange = onChange,
            placeholder = stringResource(R.string.sneh_setup_prompt_hint),
            helperText = stringResource(R.string.sneh_field_counter, draft.answer.length, SnehLimits.PROMPT_ANSWER),
            singleLine = false,
            maxLines = 4
        )
    }
}

@Composable
private fun AddPromptButton(prompts: List<DatingPromptDto>, isKhmer: Boolean, onPick: (Int) -> Unit) {
    val colors = ZolieTheme.colors
    var open by remember { mutableStateOf(false) }
    Box {
        ZolieButton(
            text = stringResource(R.string.sneh_setup_prompt_add),
            onClick = { open = true },
            modifier = Modifier.fillMaxWidth(),
            style = ZolieButtonStyle.Outline,
            leadingIcon = { ButtonIcon(ZolieIcons.Add) }
        )
        ZolieDropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = colors.surfaceDefault) {
            prompts.forEach { prompt ->
                DropdownMenuItem(
                    text = { Text(text = prompt.label(isKhmer), color = colors.textPrimary) },
                    onClick = {
                        open = false
                        onPick(prompt.id)
                    }
                )
            }
        }
    }
}

@Composable
private fun ButtonIcon(icon: ImageVector) {
    Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.PreferencesStep(viewModel: SnehProfileViewModel, isSetup: Boolean) {
    val colors = ZolieTheme.colors
    ZolieStateContent(
        state = viewModel.preferences,
        onRetry = { viewModel.loadPreferences(keepGenders = !isSetup) },
        loading = {
            Column(verticalArrangement = Arrangement.spacedBy(ZolieSpacing.lg)) {
                repeat(3) { SnehSkeletonBlock(modifier = Modifier.fillMaxWidth().height(72.dp)) }
            }
        }
    ) { form ->
        Column(verticalArrangement = Arrangement.spacedBy(ZolieSpacing.lg)) {
            Column(verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
                FieldLabel(stringResource(R.string.sneh_setup_show_me))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)
                ) {
                    SnehGenderGroupOptions.forEach { option ->
                        SnehChoiceChip(
                            label = stringResource(option.labelRes),
                            selected = option.value in form.genders,
                            onClick = {
                                viewModel.updatePreferences {
                                    val genders = if (option.value in it.genders) it.genders - option.value else it.genders + option.value
                                    it.copy(genders = genders)
                                }
                            }
                        )
                    }
                }
                if (form.genders.isEmpty()) {
                    Text(
                        text = stringResource(R.string.sneh_setup_show_me_required),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }
            val ageLabel = stringResource(R.string.sneh_setup_age_range, form.minAge, form.maxAge)
            Column {
                FieldLabel(ageLabel)
                RangeSlider(
                    value = form.minAge.toFloat()..form.maxAge.toFloat(),
                    onValueChange = { range ->
                        viewModel.updatePreferences {
                            it.copy(minAge = range.start.roundToInt(), maxAge = range.endInclusive.roundToInt())
                        }
                    },
                    valueRange = SnehLimits.MIN_AGE.toFloat()..SnehLimits.MAX_AGE.toFloat(),
                    modifier = Modifier.semantics { contentDescription = ageLabel }
                )
            }
            val distanceLabel = stringResource(R.string.sneh_setup_distance, form.maxDistanceKm)
            Column {
                FieldLabel(distanceLabel)
                ZolieSlider(
                    value = form.maxDistanceKm.toFloat(),
                    onValueChange = { value -> viewModel.updatePreferences { it.copy(maxDistanceKm = value.roundToInt()) } },
                    valueRange = SnehLimits.MIN_DISTANCE_KM.toFloat()..SnehLimits.MAX_DISTANCE_KM.toFloat(),
                    modifier = Modifier.semantics { contentDescription = distanceLabel }
                )
                Text(
                    text = stringResource(R.string.sneh_location_point_range),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textTertiary
                )
            }
            SnehStepFooter(
                isSetup = isSetup,
                enabled = viewModel.canSavePreferences,
                isSaving = viewModel.isSaving,
                onSave = { viewModel.save(SnehEditStep.PREFERENCES) }
            )
        }
    }
}
