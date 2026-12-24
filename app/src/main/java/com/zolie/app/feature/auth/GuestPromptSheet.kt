package com.zolie.app.feature.auth

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonSize
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.components.ZolieModalBottomSheet
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GuestPromptSheet(
    onDismiss: () -> Unit,
    onCreateAccount: () -> Unit,
    onLogIn: () -> Unit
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
                .padding(bottom = ZolieSpacing.xxl),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 3-Photo Tilted Fan
            Box(
                modifier = Modifier.size(width = 200.dp, height = 98.dp),
                contentAlignment = Alignment.Center
            ) {
                FanPhoto(
                    resId = R.drawable.welcome_temple,
                    rotation = -8f,
                    modifier = Modifier.offset(x = (-54).dp, y = 4.dp)
                )
                FanPhoto(
                    resId = R.drawable.welcome_beach,
                    rotation = 8f,
                    modifier = Modifier.offset(x = 54.dp, y = 2.dp)
                )
                FanPhoto(
                    resId = R.drawable.welcome_food,
                    rotation = 0f,
                    modifier = Modifier.offset(y = (-2).dp)
                )
            }

            Spacer(modifier = Modifier.height(ZolieSpacing.lg))

            Text(
                text = stringResource(R.string.guest_prompt_title),
                style = MaterialTheme.typography.headlineSmall,
                color = colors.textPrimary,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(ZolieSpacing.sm))

            Text(
                text = stringResource(R.string.guest_prompt_body),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(ZolieSpacing.xl))

            ZolieButton(
                text = stringResource(R.string.guest_prompt_create),
                onClick = onCreateAccount,
                modifier = Modifier.fillMaxWidth(),
                style = ZolieButtonStyle.Primary,
                size = ZolieButtonSize.Pill
            )

            Spacer(modifier = Modifier.height(ZolieSpacing.md))

            ZolieButton(
                text = stringResource(R.string.guest_prompt_existing),
                onClick = onLogIn,
                modifier = Modifier.fillMaxWidth(),
                style = ZolieButtonStyle.Outline,
                size = ZolieButtonSize.Pill
            )
        }
    }
}

@Composable
private fun FanPhoto(
    @DrawableRes resId: Int,
    rotation: Float,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .rotate(rotation)
            .size(width = 74.dp, height = 90.dp)
            .clip(shape)
            .border(3.dp, Color.White, shape)
    ) {
        Image(
            painter = painterResource(id = resId),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
}