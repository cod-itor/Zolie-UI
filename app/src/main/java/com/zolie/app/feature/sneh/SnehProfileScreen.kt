package com.zolie.app.feature.sneh

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonSize
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.components.ZolieTopBar
import com.zolie.app.core.designsystem.theme.ZolieMotion
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.dto.DatingProfileDto
import com.zolie.app.core.ui.ZolieStateContent

internal enum class SnehEditorEntry {
    PROFILE,
    PREFERENCES,
    SETUP
}

@Composable
internal fun SnehProfileEditor(
    viewModel: SnehProfileViewModel,
    repository: SnehRepository,
    entry: SnehEditorEntry,
    onClose: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val showMessage by rememberUpdatedState(onShowMessage)
    val isSetup = entry == SnehEditorEntry.SETUP
    var step by rememberSaveable {
        mutableStateOf(
            when (entry) {
                SnehEditorEntry.PROFILE -> null
                SnehEditorEntry.PREFERENCES -> SnehEditStep.PREFERENCES
                SnehEditorEntry.SETUP -> SnehEditStep.ABOUT
            }
        )
    }

    fun close() {
        viewModel.leaveStep()
        onClose()
    }

    fun openOverview() {
        viewModel.leaveStep()
        step = null
    }

    fun goBack() {
        val current = step
        val previous = current?.let { SnehEditStep.entries.getOrNull(it.ordinal - 1) }
        when {
            current == null -> close()
            isSetup && previous != null -> step = previous
            entry == SnehEditorEntry.PROFILE -> openOverview()
            else -> close()
        }
    }

    fun goForward(from: SnehEditStep) {
        val next = SnehEditStep.entries.getOrNull(from.ordinal + 1)
        when {
            isSetup && next != null -> step = next
            entry == SnehEditorEntry.PROFILE -> openOverview()
            else -> close()
        }
    }

    val advance by rememberUpdatedState(::goForward)
    BackHandler { goBack() }
    LaunchedEffect(viewModel) { viewModel.enter() }
    LaunchedEffect(viewModel) { viewModel.notices.collect { showMessage(it.resolve(context)) } }
    LaunchedEffect(viewModel) {
        viewModel.saved.collect { savedStep ->
            if (!isSetup) showMessage(resources.getString(R.string.sneh_notice_saved))
            advance(savedStep)
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        ZolieTopBar(
            title = stringResource(step.titleRes()),
            containerColor = Color.Transparent,
            onBack = ::goBack
        )
        ZolieStateContent(
            state = viewModel.snapshot,
            onRetry = viewModel::load,
            modifier = Modifier.weight(1f),
            loading = { SnehListSkeleton(rowHeight = 140.dp) }
        ) { snapshot ->
            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    val forward = (targetState?.ordinal ?: -1) > (initialState?.ordinal ?: -1)
                    if (forward) {
                        ZolieMotion.slideInForward() togetherWith ZolieMotion.slideOutForward()
                    } else {
                        ZolieMotion.slideInBack() togetherWith ZolieMotion.slideOutBack()
                    }
                },
                label = "snehEditorStep"
            ) { current ->
                val profile = snapshot.profile
                when {
                    current != null -> SnehEditStepContent(
                        viewModel = viewModel,
                        repository = repository,
                        step = current,
                        isSetup = isSetup,
                        onSkip = { goForward(current) }
                    )
                    profile != null -> SnehProfileOverview(
                        profile = profile,
                        isChangingStatus = viewModel.isChangingStatus,
                        onEdit = { step = it },
                        onSetStatus = viewModel::setStatus
                    )
                    else -> SnehWelcomeGate(onStart = { step = SnehEditStep.ABOUT })
                }
            }
        }
    }
}

private fun SnehEditStep?.titleRes(): Int = when (this) {
    null -> R.string.sneh_profile_title
    SnehEditStep.ABOUT -> R.string.sneh_setup_about_title
    SnehEditStep.PHOTOS -> R.string.sneh_setup_photos_title
    SnehEditStep.PROMPTS -> R.string.sneh_setup_prompts_title
    SnehEditStep.PREFERENCES -> R.string.sneh_setup_preferences_title
    SnehEditStep.LOCATION -> R.string.sneh_setup_location_title
}

@Composable
private fun SnehProfileOverview(
    profile: DatingProfileDto,
    isChangingStatus: Boolean,
    onEdit: (SnehEditStep) -> Unit,
    onSetStatus: (SnehStatus) -> Unit
) {
    val preview = profile.toPreviewCard()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = ZolieSpacing.lg)
            .padding(bottom = SnehDockSpace),
        verticalArrangement = Arrangement.spacedBy(ZolieSpacing.md)
    ) {
        StatusPanel(
            selected = SnehStatus.fromProfile(profile.status),
            enabled = !isChangingStatus,
            onSelect = onSetStatus
        )
        SnehPanel {
            SectionTitle(stringResource(R.string.sneh_profile_edit))
            EditRow(
                icon = Icons.Outlined.PhotoCamera,
                label = stringResource(R.string.sneh_profile_photos, profile.photos.size, SnehLimits.PHOTOS),
                needsAttention = profile.photos.isEmpty(),
                onClick = { onEdit(SnehEditStep.PHOTOS) }
            )
            EditRow(
                icon = Icons.Outlined.Edit,
                label = stringResource(R.string.sneh_profile_about),
                needsAttention = false,
                onClick = { onEdit(SnehEditStep.ABOUT) }
            )
            EditRow(
                icon = Icons.Outlined.FormatQuote,
                label = stringResource(R.string.sneh_profile_prompts, profile.promptAnswers.size, SnehLimits.PROMPTS),
                needsAttention = profile.promptAnswers.isEmpty(),
                onClick = { onEdit(SnehEditStep.PROMPTS) }
            )
            EditRow(
                icon = Icons.Outlined.Tune,
                label = stringResource(R.string.sneh_profile_preferences),
                needsAttention = false,
                onClick = { onEdit(SnehEditStep.PREFERENCES) }
            )
            EditRow(
                icon = Icons.Outlined.LocationOn,
                label = stringResource(
                    if (profile.hasLocation) R.string.sneh_profile_location_update else R.string.sneh_profile_location_add
                ),
                needsAttention = !profile.hasLocation,
                onClick = { onEdit(SnehEditStep.LOCATION) }
            )
        }
        SectionTitle(stringResource(R.string.sneh_profile_preview))
        SnehHeroPhoto(
            card = preview,
            modifier = Modifier
                .fillMaxWidth()
                .height(380.dp)
                .clip(RoundedCornerShape(ZolieRadius.xl))
        )
        SnehCardDetails(card = preview)
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = ZolieTheme.colors.textPrimary,
        modifier = Modifier.semantics { heading() }
    )
}

@Composable
private fun EditRow(icon: ImageVector, label: String, needsAttention: Boolean, onClick: () -> Unit) {
    val colors = ZolieTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ZolieRadius.md))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = ZolieSpacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(colors.brandPrimaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.brandOnPrimaryContainer,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(ZolieSpacing.md))
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = colors.textPrimary,
            modifier = Modifier.weight(1f)
        )
        if (needsAttention) {
            SnehTag(text = stringResource(R.string.sneh_profile_add), highlighted = true)
            Spacer(modifier = Modifier.width(ZolieSpacing.sm))
        }
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.iconInactive,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun StatusPanel(selected: SnehStatus?, enabled: Boolean, onSelect: (SnehStatus) -> Unit) {
    SnehPanel(modifier = Modifier.selectableGroup()) {
        SectionTitle(stringResource(R.string.sneh_profile_status))
        Spacer(modifier = Modifier.height(ZolieSpacing.sm))
        Column(verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
            StatusRow(
                icon = Icons.Outlined.FavoriteBorder,
                title = stringResource(R.string.sneh_status_on),
                body = stringResource(R.string.sneh_status_on_body),
                selected = selected == SnehStatus.ON,
                enabled = enabled,
                onSelect = { onSelect(SnehStatus.ON) }
            )
            StatusRow(
                icon = Icons.Outlined.Pause,
                title = stringResource(R.string.sneh_status_paused),
                body = stringResource(R.string.sneh_status_paused_body),
                selected = selected == SnehStatus.PAUSED,
                enabled = enabled,
                onSelect = { onSelect(SnehStatus.PAUSED) }
            )
            StatusRow(
                icon = Icons.Outlined.PowerSettingsNew,
                title = stringResource(R.string.sneh_status_off),
                body = stringResource(R.string.sneh_status_off_body),
                selected = selected == SnehStatus.OFF,
                enabled = enabled,
                onSelect = { onSelect(SnehStatus.OFF) }
            )
        }
    }
}

@Composable
private fun StatusRow(
    icon: ImageVector,
    title: String,
    body: String,
    selected: Boolean,
    enabled: Boolean,
    onSelect: () -> Unit
) {
    val colors = ZolieTheme.colors
    val shape = RoundedCornerShape(ZolieRadius.lg)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) colors.brandAccentContainer else colors.surfaceDefault)
            .border(1.dp, if (selected) colors.brandAccent else colors.borderSubtle, shape)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onSelect)
            .padding(ZolieSpacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) colors.brandAccent else colors.iconInactive,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(ZolieSpacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
            Text(text = body, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        }
        Spacer(modifier = Modifier.width(ZolieSpacing.sm))
        RadioButton(selected = selected, onClick = null, enabled = enabled)
    }
}

@Composable
internal fun SnehStepFooter(
    isSetup: Boolean,
    enabled: Boolean,
    isSaving: Boolean,
    onSave: () -> Unit,
    onSkip: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = ZolieSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)
    ) {
        ZolieButton(
            text = stringResource(if (isSetup) R.string.action_continue else R.string.action_save),
            onClick = onSave,
            enabled = enabled || isSaving,
            loading = isSaving,
            modifier = Modifier.fillMaxWidth(),
            size = ZolieButtonSize.Pill
        )
        if (isSetup && onSkip != null) {
            ZolieButton(
                text = stringResource(R.string.sneh_setup_later),
                onClick = onSkip,
                enabled = !isSaving,
                modifier = Modifier.fillMaxWidth(),
                style = ZolieButtonStyle.Tonal,
                size = ZolieButtonSize.Pill
            )
        }
    }
}
