package com.zolie.app.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ZolieAlertDialog
import com.zolie.app.core.designsystem.components.ZolieModalBottomSheet
import com.zolie.app.core.designsystem.components.ZolieSwitch
import com.zolie.app.core.designsystem.theme.InterFontFamily
import com.zolie.app.core.designsystem.theme.KantumruyProFontFamily
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.preferences.AppLocale
import com.zolie.app.core.preferences.ThemeMode

/** The text typed in the settings search; rows that don't match hide themselves. */
val LocalSettingsQuery = compositionLocalOf { "" }

fun settingsMatches(query: String, vararg texts: String?): Boolean =
    query.isBlank() || texts.any { !it.isNullOrBlank() && it.contains(query.trim(), ignoreCase = true) }

/** The colour of the icon squares in one settings group. */
val LocalSettingsTint = compositionLocalOf<Color?> { null }

/** Group colours, so each part of Settings is easy to spot. */
object SettingsTints {
    val app = Color(0xFF3B82F6)
    val more = Color(0xFFF59E0B)
    val safety = Color(0xFF10B981)
}

private val ROW_ICON_BOX = 36.dp

@Composable
fun SettingsSectionHeader(title: String) {
    if (LocalSettingsQuery.current.isNotBlank()) return
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
        color = ZolieTheme.colors.textSecondary,
        modifier = Modifier.padding(start = ZolieSpacing.sm, top = ZolieSpacing.xl, bottom = ZolieSpacing.sm)
    )
}

@Composable
fun SettingsCardGroup(
    modifier: Modifier = Modifier,
    tint: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = ZolieTheme.colors
    val shape = RoundedCornerShape(ZolieRadius.xl)
    CompositionLocalProvider(LocalSettingsTint provides (tint ?: LocalSettingsTint.current ?: colors.brandPrimary)) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .clip(shape)
                .background(colors.surfaceDefault)
                .then(if (LocalSettingsQuery.current.isBlank()) Modifier.border(1.dp, colors.borderSubtle.copy(alpha = 0.6f), shape) else Modifier),
            content = content
        )
    }
}

@Composable
fun SettingsDivider() {
    if (LocalSettingsQuery.current.isNotBlank()) return
    HorizontalDivider(
        color = ZolieTheme.colors.borderSubtle,
        modifier = Modifier.padding(start = ZolieSpacing.lg + ROW_ICON_BOX + ZolieSpacing.md)
    )
}

/** A leading icon on a soft rounded square in the group colour. */
@Composable
fun SettingsIcon(icon: ImageVector, destructive: Boolean = false) {
    val colors = ZolieTheme.colors
    val tint = if (destructive) colors.statusError else LocalSettingsTint.current ?: colors.brandPrimary
    Box(
        Modifier
            .size(ROW_ICON_BOX)
            .clip(RoundedCornerShape(10.dp))
            .background(tint.copy(alpha = if (colors.isDark) 0.22f else 0.13f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
    }
}

@Composable
fun SettingsNavRow(
    icon: ImageVector? = null,
    title: String,
    subtitle: String? = null,
    valueText: String? = null,
    destructive: Boolean = false,
    showChevron: Boolean = true,
    leadingContent: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null
) {
    if (!settingsMatches(LocalSettingsQuery.current, title, subtitle, valueText)) return
    val colors = ZolieTheme.colors
    val titleColor = if (destructive) colors.statusError else colors.textPrimary

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (subtitle.isNullOrBlank()) 60.dp else 72.dp)
            .let { base -> if (onClick != null) base.clickable(onClick = onClick) else base }
            .padding(horizontal = ZolieSpacing.lg, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        when {
            leadingContent != null -> Box(Modifier.size(ROW_ICON_BOX), contentAlignment = Alignment.Center) { leadingContent() }
            icon != null -> SettingsIcon(icon, destructive)
        }
        if (leadingContent != null || icon != null) Spacer(modifier = Modifier.width(ZolieSpacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                color = titleColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (!valueText.isNullOrBlank()) {
            Spacer(modifier = Modifier.width(ZolieSpacing.sm))
            Text(
                text = valueText,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
                maxLines = 1
            )
        }
        if (showChevron && onClick != null) {
            Spacer(modifier = Modifier.width(ZolieSpacing.xs))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.textTertiary,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
fun SettingsToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    if (!settingsMatches(LocalSettingsQuery.current, title, subtitle)) return
    val colors = ZolieTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (subtitle.isNullOrBlank()) 60.dp else 72.dp)
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = ZolieSpacing.lg, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsIcon(icon)
        Spacer(modifier = Modifier.width(ZolieSpacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.width(ZolieSpacing.sm))
        ZolieSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemePickerSheet(
    selected: ThemeMode,
    onSelect: (ThemeMode) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = ZolieTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ZolieModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = ZolieRadius.sheet, topEnd = ZolieRadius.sheet),
        containerColor = colors.surfaceBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = ZolieSpacing.xxl)
                .padding(bottom = ZolieSpacing.xxl)
        ) {
            Text(
                text = stringResource(R.string.theme_title),
                style = MaterialTheme.typography.headlineSmall,
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.height(ZolieSpacing.lg))

            listOf(
                ThemeMode.LIGHT to stringResource(R.string.theme_light),
                ThemeMode.DARK to stringResource(R.string.theme_dark),
                ThemeMode.SYSTEM to stringResource(R.string.theme_system)
            ).forEach { (mode, label) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(ZolieRadius.md))
                        .clickable {
                            onSelect(mode)
                            onDismiss()
                        }
                        .padding(vertical = ZolieSpacing.md, horizontal = ZolieSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = selected == mode, onClick = {
                        onSelect(mode)
                        onDismiss()
                    })
                    Spacer(modifier = Modifier.width(ZolieSpacing.sm))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(ZolieSpacing.sm))
            Text(
                text = stringResource(R.string.theme_system_hint),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LanguagePickerSheet(
    selected: AppLocale,
    onSelect: (AppLocale) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = ZolieTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ZolieModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = ZolieRadius.sheet, topEnd = ZolieRadius.sheet),
        containerColor = colors.surfaceBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = ZolieSpacing.xxl)
                .padding(bottom = ZolieSpacing.xxl)
        ) {
            Text(
                text = stringResource(R.string.language_title),
                style = MaterialTheme.typography.headlineSmall,
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.height(ZolieSpacing.lg))

            listOf(
                AppLocale.ENGLISH to stringResource(R.string.language_english),
                AppLocale.KHMER to stringResource(R.string.language_khmer)
            ).forEach { (locale, label) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(ZolieRadius.md))
                        .clickable {
                            onSelect(locale)
                            onDismiss()
                        }
                        .padding(vertical = ZolieSpacing.md, horizontal = ZolieSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = if (locale == AppLocale.KHMER) KantumruyProFontFamily else InterFontFamily
                        ),
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    if (selected == locale) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = null,
                            tint = colors.brandPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LogOutDialog(
    username: String,
    onDismiss: () -> Unit,
    onConfirmLogOut: (rememberLogin: Boolean) -> Unit
) {
    val colors = ZolieTheme.colors
    var rememberLogin by rememberSaveable { mutableStateOf(true) }

    ZolieAlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceDefault,
        title = {
            Text(
                text = stringResource(R.string.logout_dialog_title),
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary
            )
        },
        text = {
            Column {
                Text(
                    text = stringResource(R.string.logout_dialog_body, username),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(ZolieSpacing.md))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { rememberLogin = !rememberLogin }
                ) {
                    Checkbox(
                        checked = rememberLogin,
                        onCheckedChange = { rememberLogin = it }
                    )
                    Text(
                        text = stringResource(R.string.logout_remember),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textPrimary
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirmLogOut(rememberLogin) }) {
                Text(
                    text = stringResource(R.string.action_log_out),
                    color = colors.statusError,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(R.string.action_cancel),
                    color = colors.textSecondary
                )
            }
        }
    )
}