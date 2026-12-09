package com.zolie.app.core.designsystem.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zolie.app.core.designsystem.theme.ZolieMotion
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme

enum class ZolieButtonStyle {
    Primary,
    Tonal,
    Outline,
    Destructive
}

enum class ZolieButtonSize {
    Pill,
    Medium,
    Small
}

@Composable
fun ZolieButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: ZolieButtonStyle = ZolieButtonStyle.Primary,
    size: ZolieButtonSize = ZolieButtonSize.Medium,
    enabled: Boolean = true,
    loading: Boolean = false,
    leadingIcon: (@Composable () -> Unit)? = null
) {
    val colors = ZolieTheme.colors

    val containerColor = when (style) {
        ZolieButtonStyle.Primary -> colors.brandPrimary
        ZolieButtonStyle.Tonal -> colors.surfaceContainer
        ZolieButtonStyle.Outline -> colors.surfaceDefault
        ZolieButtonStyle.Destructive -> colors.statusError
    }

    val contentColor = when (style) {
        ZolieButtonStyle.Primary -> colors.brandOnPrimary
        ZolieButtonStyle.Tonal -> colors.textPrimary
        ZolieButtonStyle.Outline -> colors.textPrimary
        ZolieButtonStyle.Destructive -> colors.brandOnPrimary
    }

    val border = when (style) {
        ZolieButtonStyle.Outline -> BorderStroke(1.dp, colors.borderDefault)
        else -> null
    }

    val shape = when (size) {
        ZolieButtonSize.Pill -> CircleShape
        ZolieButtonSize.Medium -> RoundedCornerShape(ZolieRadius.md)
        ZolieButtonSize.Small -> RoundedCornerShape(ZolieRadius.sm)
    }

    val contentPadding = when (size) {
        ZolieButtonSize.Pill -> PaddingValues(horizontal = ZolieSpacing.xl, vertical = 0.dp)
        ZolieButtonSize.Medium -> PaddingValues(horizontal = ZolieSpacing.xl, vertical = 0.dp)
        ZolieButtonSize.Small -> PaddingValues(horizontal = ZolieSpacing.lg, vertical = 0.dp)
    }

    val buttonHeight = when (size) {
        ZolieButtonSize.Pill -> 52.dp
        ZolieButtonSize.Medium -> 48.dp
        ZolieButtonSize.Small -> 36.dp
    }

    val textStyle = when (size) {
        ZolieButtonSize.Pill -> MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
        ZolieButtonSize.Medium -> MaterialTheme.typography.labelLarge
        ZolieButtonSize.Small -> MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
    }

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && enabled && !loading) 0.97f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "buttonScale"
    )

    Button(
        onClick = onClick,
        modifier = modifier
            .height(buttonHeight)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            },
        enabled = enabled && !loading,
        interactionSource = interactionSource,
        shape = shape,
        border = border,
        contentPadding = contentPadding,
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = 0.dp,
            pressedElevation = 0.dp,
            disabledElevation = 0.dp
        ),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = containerColor.copy(alpha = 0.45f),
            disabledContentColor = contentColor.copy(alpha = 0.7f)
        )
    ) {
        Crossfade(
            targetState = loading,
            animationSpec = tween(ZolieMotion.FAST_MS),
            label = "buttonContent"
        ) { isLoading ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = contentColor
                    )
                } else {
                    if (leadingIcon != null) {
                        leadingIcon()
                        Spacer(modifier = Modifier.width(ZolieSpacing.sm))
                    }
                    Text(
                        text = text,
                        style = textStyle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}