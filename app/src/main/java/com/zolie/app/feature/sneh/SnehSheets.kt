package com.zolie.app.feature.sneh

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonSize
import com.zolie.app.core.designsystem.components.ZolieModalBottomSheet
import com.zolie.app.core.designsystem.components.ZolieTextField
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.dto.MeDto

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SnehIntroSheet(
    target: SnehIntroTarget,
    isSending: Boolean,
    error: AppError?,
    onSend: (String, String?) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    val isKhmer = isKhmerLocale()
    val card = target.card
    var draft by rememberSaveable(card.userId) { mutableStateOf("") }
    var promptAnswerId by rememberSaveable(card.userId, target.promptAnswerId) { mutableStateOf(target.promptAnswerId) }

    val sending by rememberUpdatedState(isSending)

    ZolieModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = true,
            confirmValueChange = { it != SheetValue.Hidden || !sending }
        ),
        containerColor = colors.surfaceDefault
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = ZolieSpacing.lg)
                .padding(bottom = ZolieSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(ZolieSpacing.md)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SnehPhoto(
                    url = card.photos.firstOrNull()?.url,
                    contentDescription = null,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape),
                    iconSize = 24.dp
                )
                Spacer(modifier = Modifier.width(ZolieSpacing.md))
                Column {
                    Text(
                        text = stringResource(R.string.sneh_introsheet_title, card.displayName),
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary
                    )
                    Text(
                        text = stringResource(R.string.sneh_introsheet_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }
            if (card.promptAnswers.isNotEmpty()) {
                Column(
                    modifier = Modifier.selectableGroup(),
                    verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)
                ) {
                    Text(
                        text = stringResource(R.string.sneh_introsheet_reply_to),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textPrimary
                    )
                    card.promptAnswers.forEach { answer ->
                        ReplyChoice(
                            title = answer.promptLabel(isKhmer),
                            body = answer.answer,
                            selected = promptAnswerId == answer.id,
                            onSelect = { promptAnswerId = answer.id }
                        )
                    }
                    ReplyChoice(
                        title = null,
                        body = stringResource(R.string.sneh_introsheet_just_message),
                        selected = promptAnswerId == null,
                        onSelect = { promptAnswerId = null }
                    )
                }
            }
            ZolieTextField(
                value = draft,
                onValueChange = { draft = it.take(SnehLimits.INTRO) },
                placeholder = stringResource(R.string.sneh_introsheet_placeholder),
                helperText = stringResource(R.string.sneh_field_counter, draft.length, SnehLimits.INTRO),
                errorText = error?.snehMessage(context),
                enabled = !isSending,
                singleLine = false,
                maxLines = 5
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    tint = colors.brandAccent,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.sneh_introsheet_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            ZolieButton(
                text = stringResource(R.string.sneh_introsheet_send),
                onClick = { onSend(draft, promptAnswerId) },
                modifier = Modifier.fillMaxWidth(),
                size = ZolieButtonSize.Pill,
                enabled = draft.isNotBlank(),
                loading = isSending
            )
        }
    }
}

@Composable
private fun ReplyChoice(title: String?, body: String, selected: Boolean, onSelect: () -> Unit) {
    val colors = ZolieTheme.colors
    val shape = RoundedCornerShape(ZolieRadius.md)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) colors.brandAccentContainer else colors.surfaceContainer)
            .border(1.dp, if (selected) colors.brandAccent else colors.borderSubtle, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(ZolieSpacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(modifier = Modifier.width(ZolieSpacing.md))
        Column {
            if (title != null) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.brandAccent
                )
            }
            Text(text = body, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
        }
    }
}

@Composable
internal fun SnehMatchDialog(
    me: MeDto,
    celebration: SnehCelebration,
    onOpenChat: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = ZolieTheme.colors
    val isKhmer = isKhmerLocale()
    val card = celebration.card
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    androidx.compose.runtime.LaunchedEffect(celebration) {
        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.Confirm)
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.surfaceBackground)
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = ZolieSpacing.xxl, vertical = ZolieSpacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(250.dp),
                contentAlignment = Alignment.Center
            ) {
                MatchPhoto(url = me.avatarUrl, name = me.displayName, offsetX = -62, tilt = -8f)
                MatchPhoto(url = card.photos.firstOrNull()?.url, name = card.displayName, offsetX = 62, tilt = 8f)
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 8.dp)
                        .size(62.dp)
                        .clip(CircleShape)
                        .background(colors.brandAccent)
                        .border(4.dp, colors.surfaceBackground, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = ZolieIcons.FavoriteFilled,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(ZolieSpacing.xl))
            Text(
                text = stringResource(R.string.sneh_matched_title),
                style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.ExtraBold),
                color = colors.brandAccent,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
            Spacer(modifier = Modifier.height(ZolieSpacing.xs))
            Text(
                text = stringResource(R.string.sneh_matched_body, card.displayName),
                style = MaterialTheme.typography.bodyLarge,
                color = colors.textSecondary,
                textAlign = TextAlign.Center
            )
            if (card.sharedInterests.isNotEmpty()) {
                Spacer(modifier = Modifier.height(ZolieSpacing.lg))
                SnehTagFlow(card.sharedInterests.map { it.label(isKhmer) }, highlighted = true)
            }
            Spacer(modifier = Modifier.height(ZolieSpacing.xxxl))
            ZolieButton(
                text = stringResource(R.string.sneh_matched_chat, card.displayName),
                onClick = onOpenChat,
                modifier = Modifier.fillMaxWidth(),
                size = ZolieButtonSize.Pill
            )
            Spacer(modifier = Modifier.height(ZolieSpacing.sm))
            TextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(R.string.sneh_matched_keep_looking),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary
                )
            }
        }
    }
}

@Composable
private fun MatchPhoto(url: String?, name: String, offsetX: Int, tilt: Float) {
    val shape = RoundedCornerShape(22.dp)
    SnehPhoto(
        url = url,
        contentDescription = name,
        modifier = Modifier
            .offset(x = offsetX.dp)
            .rotate(tilt)
            .size(width = 140.dp, height = 184.dp)
            .clip(shape)
            .border(3.dp, ZolieTheme.colors.surfaceDefault, shape),
        iconSize = 56.dp
    )
}
