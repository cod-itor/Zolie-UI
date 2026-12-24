package com.zolie.app.feature.bubbles

import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.MarkChatUnread
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.di.AppContainer
import com.zolie.app.feature.people.PeopleScaffold
import com.zolie.app.feature.settings.SettingsCardGroup
import com.zolie.app.feature.settings.SettingsDivider
import com.zolie.app.feature.settings.SettingsSectionHeader
import com.zolie.app.feature.settings.SettingsToggleRow
import kotlinx.coroutines.launch

@Composable
fun ChatBubblesSettingsScreen(container: AppContainer, onBack: () -> Unit) {
    val context = LocalContext.current
    val colors = ZolieTheme.colors
    val store = remember { BubbleSettingsStore(context) }
    val settings by store.settings.collectAsStateWithLifecycle(BubbleSettings())
    val scope = rememberCoroutineScope()
    var systemAllowed by remember { mutableStateOf(ChatBubbles.bubblesAllowedBySystem(context)) }
    LifecycleResumeEffect(Unit) {
        systemAllowed = ChatBubbles.bubblesAllowedBySystem(context)
        onPauseOrDispose {}
    }
    fun update(transform: (BubbleSettings) -> BubbleSettings) = scope.launch { store.update(transform) }
    val supported = BubbleRules.supported(Build.VERSION.SDK_INT)

    PeopleScaffold(
        title = stringResource(R.string.bubbles_title),
        onBack = onBack,
        containerColor = if (colors.isDark) colors.surfaceBackground else colors.surfaceContainerTint
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = ZolieSpacing.lg)
                .padding(bottom = ZolieSpacing.xxxl)
        ) {
            BubblePreviewCard(settings)
            Spacer(Modifier.height(ZolieSpacing.md))
            if (!supported) {
                Text(stringResource(R.string.bubbles_unsupported), style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                return@Column
            }
            SettingsCardGroup {
                SettingsToggleRow(
                    icon = Icons.Outlined.ChatBubbleOutline,
                    title = stringResource(R.string.bubbles_toggle),
                    subtitle = stringResource(R.string.bubbles_toggle_body),
                    checked = settings.enabled,
                    onCheckedChange = { on -> update { it.copy(enabled = on) } }
                )
            }
            if (settings.enabled && !systemAllowed) {
                Spacer(Modifier.height(ZolieSpacing.sm))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(ZolieRadius.lg))
                        .background(colors.brandPrimaryContainer.copy(alpha = 0.6f))
                        .padding(ZolieSpacing.md)
                ) {
                    Text(stringResource(R.string.bubbles_system_off), style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                    Spacer(Modifier.height(ZolieSpacing.sm))
                    ZolieButton(
                        text = stringResource(R.string.bubbles_system_open),
                        onClick = { runCatching { context.startActivity(ChatBubbles.systemSettingsIntent(context)) } },
                        style = ZolieButtonStyle.Tonal
                    )
                }
            }
            if (settings.enabled) {
                SettingsSectionHeader(stringResource(R.string.bubbles_which))
                SettingsCardGroup {
                    ScopeRow(stringResource(R.string.bubbles_all), settings.scope == BubbleScope.ALL) { update { it.copy(scope = BubbleScope.ALL) } }
                    SettingsDivider()
                    ScopeRow(stringResource(R.string.bubbles_chosen), settings.scope == BubbleScope.CHOSEN) { update { it.copy(scope = BubbleScope.CHOSEN) } }
                }
                if (settings.scope == BubbleScope.CHOSEN) {
                    Text(
                        stringResource(R.string.bubbles_chosen_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(top = ZolieSpacing.xs, start = ZolieSpacing.xs)
                    )
                }
                SettingsSectionHeader(stringResource(R.string.bubbles_look))
                SettingsCardGroup {
                    Column(Modifier.padding(ZolieSpacing.md)) {
                        Text(stringResource(R.string.bubbles_icon_style), style = MaterialTheme.typography.labelLarge, color = colors.textSecondary)
                        Spacer(Modifier.height(ZolieSpacing.sm))
                        Row(horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.md)) {
                            BubbleIconStyle.entries.forEach { style ->
                                StyleOption(settings.copy(style = style), selected = settings.style == style, label = styleLabel(style)) {
                                    update { it.copy(style = style) }
                                }
                            }
                        }
                        Spacer(Modifier.height(ZolieSpacing.md))
                        Text(stringResource(R.string.bubbles_ring_colour), style = MaterialTheme.typography.labelLarge, color = colors.textSecondary)
                        Spacer(Modifier.height(ZolieSpacing.sm))
                        Row(horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.md)) {
                            BUBBLE_ACCENTS.forEachIndexed { index, color ->
                                val selected = settings.accent == index
                                Box(
                                    Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .border(if (selected) 3.dp else 0.dp, colors.textPrimary, CircleShape)
                                        .padding(if (selected) 4.dp else 0.dp)
                                        .clip(CircleShape)
                                        .background(Color(color))
                                        .clickable(role = Role.RadioButton) { update { it.copy(accent = index) } }
                                )
                            }
                        }
                    }
                    SettingsDivider()
                    SettingsToggleRow(
                        icon = Icons.Outlined.MarkChatUnread,
                        title = stringResource(R.string.bubbles_unread_dot),
                        subtitle = stringResource(R.string.bubbles_unread_dot_body),
                        checked = settings.unreadDot,
                        onCheckedChange = { on -> update { it.copy(unreadDot = on) } }
                    )
                }
                Spacer(Modifier.height(ZolieSpacing.lg))
                ZolieButton(
                    text = stringResource(R.string.bubbles_preview),
                    onClick = { container.pushNotifier.postBubblePreview(settings) },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    stringResource(R.string.bubbles_preview_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(top = ZolieSpacing.xs)
                )
            }
        }
    }
}

@Composable
private fun styleLabel(style: BubbleIconStyle): String = stringResource(
    when (style) {
        BubbleIconStyle.PLAIN -> R.string.bubbles_style_plain
        BubbleIconStyle.RING -> R.string.bubbles_style_ring
        BubbleIconStyle.RING_LOGO -> R.string.bubbles_style_logo
    }
)

@Composable
private fun ScopeRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = ZolieSpacing.md, vertical = ZolieSpacing.xs)
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(label, style = MaterialTheme.typography.bodyLarge, color = ZolieTheme.colors.textPrimary)
    }
}

@Composable
private fun StyleOption(settings: BubbleSettings, selected: Boolean, label: String, onClick: () -> Unit) {
    val colors = ZolieTheme.colors
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(84.dp)
            .clip(RoundedCornerShape(ZolieRadius.lg))
            .background(if (selected) colors.brandPrimaryContainer else Color.Transparent)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(ZolieSpacing.sm)
    ) {
        BubbleIconImage(settings, size = 52)
        Spacer(Modifier.height(ZolieSpacing.xs))
        Text(label, style = MaterialTheme.typography.labelSmall, color = colors.textPrimary, maxLines = 2)
    }
}

@Composable
private fun BubbleIconImage(settings: BubbleSettings, size: Int, name: String = "Sreypich Lim") {
    val context = LocalContext.current
    val bitmap = remember(settings.style, settings.accent) { ChatBubbles.icon(context, name, settings).asImageBitmap() }
    Image(bitmap = bitmap, contentDescription = null, modifier = Modifier.size(size.dp).clip(CircleShape))
}

/** A mini phone screen with a floating bubble that follows the chosen look. */
@Composable
private fun BubblePreviewCard(settings: BubbleSettings) {
    val colors = ZolieTheme.colors
    Box(
        Modifier
            .fillMaxWidth()
            .height(180.dp)
            .clip(RoundedCornerShape(ZolieRadius.xl))
            .background(Brush.verticalGradient(listOf(colors.brandPrimaryContainer, colors.surfaceDefault)))
            .padding(ZolieSpacing.md)
    ) {
        Column(Modifier.align(Alignment.CenterStart).padding(end = 96.dp)) {
            Text(stringResource(R.string.bubbles_preview_title), style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
            Spacer(Modifier.height(ZolieSpacing.xs))
            Text(stringResource(R.string.bubbles_preview_body), style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        }
        Box(Modifier.align(Alignment.CenterEnd).padding(end = ZolieSpacing.sm)) {
            BubbleIconImage(settings, size = 72)
            if (settings.unreadDot) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .size(16.dp)
                        .border(2.dp, colors.surfaceDefault, CircleShape)
                        .background(colors.statusError, CircleShape)
                )
            }
        }
    }
}

/** "Show as bubble" for one chat; only shown when bubbles are on for chosen chats. */
@Composable
fun BubbleChatToggle(conversationId: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val store = remember { BubbleSettingsStore(context) }
    val settings by store.settings.collectAsStateWithLifecycle(BubbleSettings())
    val scope = rememberCoroutineScope()
    if (!BubbleRules.supported(Build.VERSION.SDK_INT) || !settings.enabled || settings.scope != BubbleScope.CHOSEN) return
    val on = conversationId in settings.chosen
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clickable(role = Role.Switch) { scope.launch { store.update { BubbleRules.toggleChat(it, conversationId, !on) } } }
            .padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.sm)
    ) {
        androidx.compose.material3.Icon(Icons.Outlined.ChatBubbleOutline, contentDescription = null, tint = ZolieTheme.colors.brandPrimary)
        Spacer(Modifier.width(ZolieSpacing.md))
        Text(stringResource(R.string.bubbles_show_in_chat), style = MaterialTheme.typography.bodyLarge, color = ZolieTheme.colors.textPrimary, modifier = Modifier.weight(1f))
        androidx.compose.material3.Switch(checked = on, onCheckedChange = { next -> scope.launch { store.update { BubbleRules.toggleChat(it, conversationId, next) } } })
    }
}
