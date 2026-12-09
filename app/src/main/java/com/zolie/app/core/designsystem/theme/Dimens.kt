package com.zolie.app.core.designsystem.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

object ZolieSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
    val xxxl = 32.dp
}

object ZolieRadius {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val sheet = 28.dp
}

val ZolieShapes = Shapes(
    extraSmall = RoundedCornerShape(ZolieRadius.xs),
    small = RoundedCornerShape(ZolieRadius.sm),
    medium = RoundedCornerShape(ZolieRadius.md),
    large = RoundedCornerShape(ZolieRadius.lg),
    extraLarge = RoundedCornerShape(ZolieRadius.xl)
)