package com.zolie.app.core.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.PopupProperties
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieTheme

/*
 * Zolie's take on the Material 3 building blocks. Each one takes the same main parameters as the Material
 * component it wraps, so screens use these instead of the stock look.
 */

val ZolieDialogShape = RoundedCornerShape(28.dp)
val ZolieSheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
val ZolieMenuShape = RoundedCornerShape(18.dp)

/** A dialog with a 28 dp shape, the icon on a soft brand circle and a bold title. */
@Composable
fun ZolieAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    shape: Shape = ZolieDialogShape,
    containerColor: Color = ZolieTheme.colors.surfaceDefault,
    properties: DialogProperties = DialogProperties()
) {
    val colors = ZolieTheme.colors
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = confirmButton,
        modifier = modifier,
        dismissButton = dismissButton,
        icon = icon?.let { content ->
            {
                Box(
                    Modifier.size(56.dp).clip(CircleShape).background(colors.brandPrimaryContainer),
                    contentAlignment = androidx.compose.ui.Alignment.Center
                ) { content() }
            }
        },
        title = title?.let { content ->
            { androidx.compose.material3.ProvideTextStyle(MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)) { content() } }
        },
        text = text,
        shape = shape,
        containerColor = containerColor,
        iconContentColor = colors.brandPrimary,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        tonalElevation = 0.dp,
        properties = properties
    )
}

/** A bottom sheet with 28 dp top corners, a soft handle and the app background. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ZolieModalBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(),
    sheetGesturesEnabled: Boolean = true,
    shape: Shape = ZolieSheetShape,
    containerColor: Color = ZolieTheme.colors.surfaceBackground,
    dragHandle: (@Composable () -> Unit)? = { ZolieSheetHandle() },
    content: @Composable ColumnScope.() -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        sheetGesturesEnabled = sheetGesturesEnabled,
        shape = shape,
        containerColor = containerColor,
        contentColor = ZolieTheme.colors.textPrimary,
        tonalElevation = 0.dp,
        scrimColor = Color.Black.copy(alpha = if (ZolieTheme.colors.isDark) 0.6f else 0.42f),
        dragHandle = dragHandle,
        content = content
    )
}

@Composable
fun ZolieSheetHandle() {
    Box(
        Modifier
            .padding(top = 12.dp, bottom = 8.dp)
            .size(width = 44.dp, height = 5.dp)
            .clip(CircleShape)
            .background(ZolieTheme.colors.textTertiary.copy(alpha = 0.5f))
    )
}

/** A rounded menu on the card surface with a hairline border. */
@Composable
fun ZolieDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset(0.dp, 0.dp),
    containerColor: Color = ZolieTheme.colors.surfaceDefault,
    properties: PopupProperties = PopupProperties(focusable = true),
    content: @Composable ColumnScope.() -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        offset = offset,
        properties = properties,
        shape = ZolieMenuShape,
        containerColor = containerColor,
        tonalElevation = 0.dp,
        shadowElevation = 10.dp,
        border = BorderStroke(1.dp, ZolieTheme.colors.borderSubtle),
        content = content
    )
}

/** Brand-coloured switch with a check in the thumb when on. */
@Composable
fun ZolieSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val colors = ZolieTheme.colors
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        enabled = enabled,
        thumbContent = if (checked) {
            { Icon(ZolieIcons.Check, contentDescription = null, modifier = Modifier.size(SwitchDefaults.IconSize), tint = colors.brandPrimary) }
        } else null,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = colors.brandPrimary,
            checkedBorderColor = colors.brandPrimary,
            uncheckedThumbColor = colors.textTertiary,
            uncheckedTrackColor = colors.surfaceContainer,
            uncheckedBorderColor = colors.borderDefault
        )
    )
}

/** Brand-coloured slider. */
@Composable
fun ZolieSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
    /** The track and thumb colour. Over video, pass white so the bar reads on any picture. */
    tint: Color = ZolieTheme.colors.brandPrimary
) {
    Slider(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        valueRange = valueRange,
        steps = steps,
        onValueChangeFinished = onValueChangeFinished,
        colors = SliderDefaults.colors(
            thumbColor = tint,
            activeTrackColor = tint,
            inactiveTrackColor = tint.copy(alpha = if (tint == Color.White) 0.35f else 0.18f),
            activeTickColor = Color.White.copy(alpha = 0.7f),
            inactiveTickColor = tint.copy(alpha = 0.5f)
        )
    )
}

/** The Material 3 Expressive shape-morphing loader in the brand colour. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ZolieLoadingIndicator(modifier: Modifier = Modifier, color: Color = ZolieTheme.colors.brandPrimary) {
    LoadingIndicator(modifier = modifier, color = color)
}
