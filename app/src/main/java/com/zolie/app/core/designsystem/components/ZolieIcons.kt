package com.zolie.app.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zolie.app.core.designsystem.theme.ZolieTheme

/** Zolie's own icons: rounded bubbles that echo the logo. */
object ZolieIcons {
    /** Outline chat bubble with a soft tail and three dots. */
    val Chat: ImageVector by lazy {
        ImageVector.Builder(name = "ZolieChat", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 3.5f)
                curveTo(16.97f, 3.5f, 21f, 7.0f, 21f, 11.3f)
                curveTo(21f, 15.6f, 16.97f, 19.1f, 12f, 19.1f)
                curveTo(11.0f, 19.1f, 10.05f, 18.96f, 9.16f, 18.71f)
                lineTo(5.2f, 20.6f)
                curveTo(4.8f, 20.79f, 4.36f, 20.42f, 4.48f, 19.99f)
                lineTo(5.36f, 16.86f)
                curveTo(3.9f, 15.46f, 3f, 13.48f, 3f, 11.3f)
                curveTo(3f, 7.0f, 7.03f, 3.5f, 12f, 3.5f)
                close()
            }
            .path(fill = SolidColor(Color.Black)) { dot(8.2f) ; dot(12f) ; dot(15.8f) }
            .build()
    }

    /** Filled variant used when there are unread chats. */
    val ChatFilled: ImageVector by lazy {
        ImageVector.Builder(name = "ZolieChatFilled", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .path(fill = SolidColor(Color.Black), pathFillType = PathFillType.EvenOdd) {
                moveTo(12f, 3f)
                curveTo(17.25f, 3f, 21.5f, 6.72f, 21.5f, 11.3f)
                curveTo(21.5f, 15.88f, 17.25f, 19.6f, 12f, 19.6f)
                curveTo(11.0f, 19.6f, 10.03f, 19.47f, 9.12f, 19.22f)
                lineTo(5.35f, 21.05f)
                curveTo(4.6f, 21.41f, 3.8f, 20.73f, 4.03f, 19.93f)
                lineTo(4.83f, 17.0f)
                curveTo(3.38f, 15.5f, 2.5f, 13.5f, 2.5f, 11.3f)
                curveTo(2.5f, 6.72f, 6.75f, 3f, 12f, 3f)
                close()
                dotHole(8.2f); dotHole(12f); dotHole(15.8f)
            }
            .build()
    }

    private fun androidx.compose.ui.graphics.vector.PathBuilder.dot(x: Float) {
        moveTo(x + 1.1f, 11.3f)
        arcTo(1.1f, 1.1f, 0f, isMoreThanHalf = true, isPositiveArc = true, x1 = x - 1.1f, y1 = 11.3f)
        arcTo(1.1f, 1.1f, 0f, isMoreThanHalf = true, isPositiveArc = true, x1 = x + 1.1f, y1 = 11.3f)
        close()
    }

    private fun androidx.compose.ui.graphics.vector.PathBuilder.dotHole(x: Float) = dot(x)
}

object BadgeRules {
    fun label(count: Long): String? = when {
        count <= 0 -> null
        count > 9 -> "9+"
        else -> count.toString()
    }
}

/** Brand pill with the unread count; nothing when the count is zero. */
@Composable
fun CountBadge(count: Long, modifier: Modifier = Modifier) {
    val label = BadgeRules.label(count) ?: return
    val colors = ZolieTheme.colors
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
            .border(2.dp, colors.surfaceBackground, CircleShape)
            .background(colors.brandPrimary, CircleShape)
            .padding(horizontal = 5.dp)
    ) {
        Text(
            label,
            color = colors.brandOnPrimary,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold, lineHeight = 12.sp)
        )
    }
}

@Composable
fun ChatIcon(unread: Boolean, contentDescription: String?, modifier: Modifier = Modifier, tint: Color = ZolieTheme.colors.iconDefault) {
    Icon(
        imageVector = if (unread) ZolieIcons.ChatFilled else ZolieIcons.Chat,
        contentDescription = contentDescription,
        tint = if (unread) ZolieTheme.colors.brandPrimary else tint,
        modifier = modifier.size(22.dp)
    )
}
