package com.zolie.app.feature.sneh

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ZolieHeaderIconButton
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieMotion
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.di.AppContainer
import com.zolie.app.core.network.dto.MeDto
import com.zolie.app.core.ui.ZolieStateContent
import com.zolie.app.core.ui.dataOrNull

private const val MAX_BADGE_COUNT = 99L

@Composable
fun SnehScreen(
    container: AppContainer,
    me: MeDto?,
    onRequireAuth: () -> Unit,
    onOpenChat: (conversationId: String) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ZolieTheme.colors.surfaceBackground)
            .statusBarsPadding()
    ) {
        if (me == null) {
            Column(modifier = Modifier.fillMaxSize()) {
                SnehHeader()
                SnehGuestGate(onRequireAuth = onRequireAuth, modifier = Modifier.weight(1f))
            }
        } else {
            SnehMember(
                container = container,
                me = me,
                onOpenChat = onOpenChat,
                onShowMessage = onShowMessage
            )
        }
    }
}

@Composable
private fun SnehMember(
    container: AppContainer,
    me: MeDto,
    onOpenChat: (String) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val showMessage by rememberUpdatedState(onShowMessage)
    val repository = remember(container) {
        SnehRepository(container.datingApi, container.interestsApi, container.json)
    }
    val viewModel: SnehViewModel = viewModel(key = "sneh_${me.id}") {
        SnehViewModel(
            repository,
            container.realtime.events,
            locationRefresher = SnehLocationRefresher.device(repository, context)
        )
    }
    val editorViewModel: SnehProfileViewModel = viewModel(key = "sneh_profile_${me.id}") {
        SnehProfileViewModel(
            repository = repository,
            photoUploader = ProfileSnehPhotoUploader(
                container.profileRepository,
                context.applicationContext.contentResolver
            ),
            onChanged = viewModel::onProfileChanged
        )
    }
    var section by rememberSaveable { mutableStateOf(SnehSection.PICKS) }
    var editor by rememberSaveable { mutableStateOf<SnehEditorEntry?>(null) }

    fun openEditor(entry: SnehEditorEntry) {
        editorViewModel.restart()
        editor = entry
    }

    fun openChat(conversationId: String?) {
        if (conversationId == null) {
            section = SnehSection.MATCHES
            onShowMessage(resources.getString(R.string.sneh_notice_chat_unavailable))
        } else {
            onOpenChat(conversationId)
        }
    }

    LaunchedEffect(viewModel, editor) {
        if (editor == null) viewModel.enter()
    }
    LaunchedEffect(viewModel) {
        viewModel.notices.collect { showMessage(it.resolve(context)) }
    }

    AnimatedContent(
        targetState = editor,
        transitionSpec = {
            if (targetState != null) {
                ZolieMotion.slideInForward() togetherWith ZolieMotion.slideOutForward()
            } else {
                ZolieMotion.slideInBack() togetherWith ZolieMotion.slideOutBack()
            }
        },
        label = "snehPage"
    ) { entry ->
        if (entry == null) {
            SnehHome(
                viewModel = viewModel,
                repository = repository,
                section = section,
                onSelectSection = { section = it },
                onOpenEditor = ::openEditor,
                onOpenChat = ::openChat,
                onShowMessage = onShowMessage
            )
        } else {
            SnehProfileEditor(
                viewModel = editorViewModel,
                repository = repository,
                entry = entry,
                onClose = { editor = null },
                onShowMessage = onShowMessage
            )
        }
    }

    viewModel.introTarget?.let { target ->
        SnehIntroSheet(
            target = target,
            isSending = viewModel.isSendingIntro,
            error = viewModel.introError,
            onSend = viewModel::sendIntro,
            onDismiss = viewModel::closeIntro
        )
    }
    viewModel.celebration?.let { celebration ->
        SnehMatchDialog(
            me = me,
            celebration = celebration,
            onOpenChat = {
                viewModel.dismissCelebration()
                openChat(celebration.conversationId)
            },
            onDismiss = viewModel::dismissCelebration
        )
    }
}

@Composable
private fun SnehHome(
    viewModel: SnehViewModel,
    repository: SnehRepository,
    section: SnehSection,
    onSelectSection: (SnehSection) -> Unit,
    onOpenEditor: (SnehEditorEntry) -> Unit,
    onOpenChat: (String?) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val gate = viewModel.gate.dataOrNull()
    val hasProfile = gate == SnehGate.ACTIVE || gate == SnehGate.PAUSED || gate == SnehGate.OFF
    Column(modifier = Modifier.fillMaxSize()) {
        SnehHeader(
            onOpenProfile = if (hasProfile) ({ onOpenEditor(SnehEditorEntry.PROFILE) }) else null,
            onOpenPreferences = if (gate == SnehGate.ACTIVE) ({ onOpenEditor(SnehEditorEntry.PREFERENCES) }) else null
        )
        ZolieStateContent(
            state = viewModel.gate,
            onRetry = viewModel::loadGate,
            modifier = Modifier.weight(1f),
            loading = { SnehDeckSkeleton() }
        ) { current ->
            when (current) {
                SnehGate.UNDER_18 -> SnehUnder18Gate()
                SnehGate.UNAVAILABLE -> SnehUnavailableGate(onRetry = viewModel::loadGate)
                SnehGate.NO_PROFILE -> SnehWelcomeGate(onStart = { onOpenEditor(SnehEditorEntry.SETUP) })
                SnehGate.OFF -> SnehInactiveGate(
                    isPaused = false,
                    isTurningOn = viewModel.isTurningOn,
                    onTurnOn = viewModel::turnOn,
                    onOpenProfile = { onOpenEditor(SnehEditorEntry.PROFILE) }
                )
                SnehGate.ACTIVE, SnehGate.PAUSED -> SnehSections(
                    viewModel = viewModel,
                    repository = repository,
                    isPaused = current == SnehGate.PAUSED,
                    section = section,
                    onSelectSection = onSelectSection,
                    onOpenEditor = onOpenEditor,
                    onOpenChat = onOpenChat,
                    onShowMessage = onShowMessage
                )
            }
        }
    }
}

@Composable
private fun SnehSections(
    viewModel: SnehViewModel,
    repository: SnehRepository,
    isPaused: Boolean,
    section: SnehSection,
    onSelectSection: (SnehSection) -> Unit,
    onOpenEditor: (SnehEditorEntry) -> Unit,
    onOpenChat: (String?) -> Unit,
    onShowMessage: (String) -> Unit
) {
    LaunchedEffect(viewModel, section, isPaused) { viewModel.show(section) }
    Column(modifier = Modifier.fillMaxSize()) {
        SnehSectionTabs(
            selected = section,
            likesCount = viewModel.likesCount.takeUnless { isPaused },
            onSelect = onSelectSection
        )
        AnimatedContent(
            targetState = section,
            transitionSpec = { ZolieMotion.tabEnter() togetherWith ZolieMotion.tabExit() },
            modifier = Modifier.weight(1f),
            label = "snehSection"
        ) { current ->
            when {
                current == SnehSection.MATCHES -> SnehMatchesContent(
                    viewModel = viewModel,
                    onOpenChat = onOpenChat,
                    onOpenPicks = { onSelectSection(SnehSection.PICKS) },
                    onShowMessage = onShowMessage,
                    modifier = Modifier.fillMaxSize()
                )
                isPaused -> SnehInactiveGate(
                    isPaused = true,
                    isTurningOn = viewModel.isTurningOn,
                    onTurnOn = viewModel::turnOn,
                    onOpenProfile = { onOpenEditor(SnehEditorEntry.PROFILE) }
                )
                current == SnehSection.LIKES -> SnehReceivedContent(
                    viewModel = viewModel,
                    onShowMessage = onShowMessage,
                    modifier = Modifier.fillMaxSize()
                )
                else -> SnehDeckContent(
                    viewModel = viewModel,
                    locationPrompt = { promptModifier ->
                        SnehLocationPrompt(
                            repository = repository,
                            onSaved = { viewModel.loadDeck(showLoading = true) },
                            modifier = promptModifier
                        )
                    },
                    onOpenPreferences = { onOpenEditor(SnehEditorEntry.PREFERENCES) },
                    onOpenLikes = { onSelectSection(SnehSection.LIKES) },
                    onOpenMatches = { onSelectSection(SnehSection.MATCHES) },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
private fun SnehHeader(onOpenProfile: (() -> Unit)? = null, onOpenPreferences: (() -> Unit)? = null) {
    val colors = ZolieTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.tab_sneh),
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = stringResource(R.string.sneh_header_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (onOpenProfile != null) {
            Spacer(modifier = Modifier.width(ZolieSpacing.sm))
            ZolieHeaderIconButton(
                icon = ZolieIcons.Person,
                onClick = onOpenProfile,
                contentDescription = stringResource(R.string.sneh_profile_title)
            )
        }
        if (onOpenPreferences != null) {
            Spacer(modifier = Modifier.width(ZolieSpacing.sm))
            ZolieHeaderIconButton(
                icon = Icons.Outlined.Tune,
                onClick = onOpenPreferences,
                contentDescription = stringResource(R.string.sneh_profile_preferences)
            )
        }
    }
}

@Composable
private fun SnehSectionTabs(selected: SnehSection, likesCount: Long?, onSelect: (SnehSection) -> Unit) {
    val colors = ZolieTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ZolieSpacing.lg)
            .padding(bottom = ZolieSpacing.sm)
            .clip(CircleShape)
            .background(colors.surfaceContainer)
            .border(1.dp, colors.borderSubtle, CircleShape)
            .padding(4.dp)
            .selectableGroup()
    ) {
        SnehSection.entries.forEach { section ->
            SnehSectionTab(
                label = stringResource(section.labelRes()),
                count = likesCount?.takeIf { section == SnehSection.LIKES && it > 0 },
                selected = section == selected,
                onClick = { onSelect(section) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun SnehSectionTab(
    label: String,
    count: Long?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    val container by animateColorAsState(
        targetValue = if (selected) colors.surfaceDefault else colors.surfaceContainer,
        animationSpec = tween(ZolieMotion.FAST_MS),
        label = "snehTabContainer"
    )
    Row(
        modifier = modifier
            .heightIn(min = 40.dp)
            .clip(CircleShape)
            .background(container)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = ZolieSpacing.sm),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (selected) colors.textPrimary else colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        if (count != null) {
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (count > MAX_BADGE_COUNT) "$MAX_BADGE_COUNT+" else count.toString(),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = colors.brandAccent,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.brandAccentContainer)
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            )
        }
    }
}

private fun SnehSection.labelRes(): Int = when (this) {
    SnehSection.PICKS -> R.string.sneh_nav_picks
    SnehSection.LIKES -> R.string.sneh_nav_likes
    SnehSection.MATCHES -> R.string.sneh_nav_matches
}
