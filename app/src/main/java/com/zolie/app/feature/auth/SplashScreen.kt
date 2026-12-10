package com.zolie.app.feature.auth

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ZolieLogo
import com.zolie.app.core.designsystem.theme.InterFontFamily
import com.zolie.app.core.designsystem.theme.ZolieMotion
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme

@Composable
fun SplashScreen(modifier: Modifier = Modifier) {
    val colors = ZolieTheme.colors
    var entered by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { entered = true }

    val logoScale by animateFloatAsState(
        targetValue = if (entered) 1f else 0.94f,
        animationSpec = tween(ZolieMotion.STANDARD_MS, easing = FastOutSlowInEasing),
        label = "splashLogoScale"
    )
    val copyAlpha by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(ZolieMotion.STANDARD_MS, easing = FastOutSlowInEasing),
        label = "splashCopyAlpha"
    )
    val copyOffsetY by animateDpAsState(
        targetValue = if (entered) 0.dp else 8.dp,
        animationSpec = tween(ZolieMotion.STANDARD_MS, easing = FastOutSlowInEasing),
        label = "splashCopyOffset"
    )
    val footerAlpha by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(ZolieMotion.STANDARD_MS, delayMillis = 80, easing = FastOutSlowInEasing),
        label = "splashFooterAlpha"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceBackground)
    ) {
        // Brand Lockup
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ZolieLogo(
                size = 116.dp,
                modifier = Modifier.graphicsLayer {
                    scaleX = logoScale
                    scaleY = logoScale
                }
            )
            Spacer(modifier = Modifier.height(14.dp))
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .offset(y = copyOffsetY)
                    .graphicsLayer { alpha = copyAlpha }
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontFamily = InterFontFamily,
                        fontSize = 48.sp,
                        lineHeight = 56.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-1).sp
                    ),
                    color = colors.brandPrimary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.brand_tagline),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textSecondary
                )
            }
        }

        // Origin Footer
        Text(
            text = stringResource(R.string.brand_origin),
            style = MaterialTheme.typography.labelMedium,
            color = colors.textTertiary,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = ZolieSpacing.xxl)
                .graphicsLayer { alpha = footerAlpha }
        )
    }
}