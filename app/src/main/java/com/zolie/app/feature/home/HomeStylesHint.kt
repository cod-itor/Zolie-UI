package com.zolie.app.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.components.ZolieModalBottomSheet
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.feature.settings.HomeStyleSketch
import kotlinx.coroutines.launch

/** One number per app launch, so the styles hint can wait for a later one. */
object HomeSession {
    @Volatile
    var id: Int = 0
}

private val HINT_PREVIEWS = listOf(HomeLayout.CLEAN, HomeLayout.LIVELY, HomeLayout.PHOTO, HomeLayout.MIXED)

/** Tells people once that Home can look different, in the same style as the Cambodia Today intro. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeStylesHintSheet(onChoose: () -> Unit, onDismiss: () -> Unit) {
    val colors = ZolieTheme.colors
    val scope = rememberCoroutineScope()
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    fun close(then: () -> Unit) {
        scope.launch {
            sheet.hide()
            then()
        }
    }
    ZolieModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        shape = RoundedCornerShape(topStart = ZolieRadius.sheet, topEnd = ZolieRadius.sheet),
        containerColor = colors.surfaceDefault
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = ZolieSpacing.xxl)
                .padding(bottom = ZolieSpacing.xxl),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                Modifier
                    .padding(top = ZolieSpacing.md)
                    .size(88.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(colors.brandPrimaryContainer, colors.brandAccentContainer))),
                contentAlignment = Alignment.Center
            ) {
                Icon(ZolieIcons.Dashboard, contentDescription = null, tint = colors.brandOnPrimaryContainer, modifier = Modifier.size(40.dp))
            }
            Spacer(Modifier.height(ZolieSpacing.lg))
            Text(
                stringResource(R.string.home_styles_hint_title),
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() }
            )
            Spacer(Modifier.height(ZolieSpacing.sm))
            Text(
                stringResource(R.string.home_styles_hint_body),
                style = MaterialTheme.typography.bodyLarge,
                color = colors.textSecondary,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(ZolieSpacing.lg))
            Row(horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
                HINT_PREVIEWS.forEach { layout -> HomeStyleSketch(layout, Modifier.weight(1f).height(110.dp)) }
            }
            Spacer(Modifier.height(ZolieSpacing.xxl))
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
                ZolieButton(stringResource(R.string.home_styles_hint_choose), { close(onChoose) }, Modifier.fillMaxWidth())
                ZolieButton(stringResource(R.string.home_styles_hint_not_now), { close(onDismiss) }, Modifier.fillMaxWidth(), style = ZolieButtonStyle.Tonal)
            }
        }
    }
}
