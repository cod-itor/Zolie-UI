package com.zolie.app.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.WavingHand
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ZolieModalBottomSheet
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.feature.home.HomeLayout
import com.zolie.app.feature.home.HomePrefs
import com.zolie.app.feature.home.HomePrefsStore
import com.zolie.app.feature.home.HomeSection
import kotlinx.coroutines.launch

/** The Home layout picker with a small drawing of each layout, and the switches for each part of Home. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeLayoutSheet(onDismiss: () -> Unit) {
    val colors = ZolieTheme.colors
    val appContext = LocalContext.current.applicationContext
    val store = remember(appContext) { HomePrefsStore(appContext) }
    val prefs by store.prefs.collectAsState(initial = HomePrefs())
    val scope = rememberCoroutineScope()
    LaunchedEffect(store) { store.markHintSeen() }
    ZolieModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = ZolieRadius.sheet, topEnd = ZolieRadius.sheet),
        containerColor = colors.surfaceBackground
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = ZolieSpacing.lg)
                .padding(bottom = ZolieSpacing.xxl)
        ) {
            Text(stringResource(R.string.home_layout_title), style = MaterialTheme.typography.headlineSmall, color = colors.textPrimary)
            Spacer(Modifier.height(ZolieSpacing.lg))
            Column(verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
                HomeLayout.entries.chunked(PER_ROW).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
                        row.forEach { layout ->
                            LayoutOption(
                                layout = layout,
                                selected = prefs.layout == layout,
                                onSelect = { scope.launch { store.setLayout(layout) } },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        repeat(PER_ROW - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            SettingsSectionHeader(stringResource(R.string.home_show_title))
            SettingsCardGroup {
                SECTIONS.forEachIndexed { index, (section, icon, label) ->
                    if (index > 0) SettingsDivider()
                    SettingsToggleRow(
                        icon = icon,
                        title = stringResource(label),
                        checked = prefs.shows(section),
                        onCheckedChange = { on -> scope.launch { store.setShown(prefs, section, on) } }
                    )
                }
            }
        }
    }
}

private val SECTIONS: List<Triple<HomeSection, ImageVector, Int>> = listOf(
    Triple(HomeSection.STORIES, Icons.Outlined.AutoAwesome, R.string.home_show_stories),
    Triple(HomeSection.GREETING, Icons.Outlined.WavingHand, R.string.home_show_greeting),
    Triple(HomeSection.EVENTS, ZolieIcons.Event, R.string.home_show_events),
    Triple(HomeSection.PEOPLE, Icons.Outlined.PeopleOutline, R.string.home_show_people),
    Triple(HomeSection.CLIPS, Icons.Outlined.PlayCircleOutline, R.string.home_show_clips),
    Triple(HomeSection.TRENDING, Icons.AutoMirrored.Outlined.TrendingUp, R.string.home_show_trending)
)

@Composable
private fun LayoutOption(layout: HomeLayout, selected: Boolean, onSelect: () -> Unit, modifier: Modifier = Modifier) {
    val colors = ZolieTheme.colors
    val (title, subtitle) = when (layout) {
        HomeLayout.CLEAN -> R.string.home_layout_clean to R.string.home_layout_clean_sub
        HomeLayout.LIVELY -> R.string.home_layout_lively to R.string.home_layout_lively_sub
        HomeLayout.PHOTO -> R.string.home_layout_photo to R.string.home_layout_photo_sub
        HomeLayout.MIXED -> R.string.home_layout_mixed to R.string.home_layout_mixed_sub
        HomeLayout.CLASSIC -> R.string.home_layout_classic to R.string.home_layout_classic_sub
        HomeLayout.MOSAIC -> R.string.home_layout_mosaic to R.string.home_layout_mosaic_sub
        HomeLayout.FOCUS -> R.string.home_layout_focus to R.string.home_layout_focus_sub
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(ZolieRadius.lg))
            .border(if (selected) 2.dp else 1.dp, if (selected) colors.brandPrimary else colors.borderSubtle, RoundedCornerShape(ZolieRadius.lg))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .semantics(mergeDescendants = true) {}
            .padding(ZolieSpacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(132.dp)
                .clip(RoundedCornerShape(ZolieRadius.md))
                .background(colors.surfaceContainer)
                .padding(6.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                when (layout) {
                    HomeLayout.CLEAN -> CleanSketch()
                    HomeLayout.LIVELY -> LivelySketch()
                    HomeLayout.PHOTO -> PhotoSketch()
                    HomeLayout.MIXED -> MixedSketch()
                    HomeLayout.CLASSIC -> ClassicSketch()
                    HomeLayout.MOSAIC -> MosaicSketch()
                    HomeLayout.FOCUS -> FocusSketch()
                }
            }
            if (selected) {
                Icon(
                    ZolieIcons.Check,
                    contentDescription = null,
                    tint = colors.brandOnPrimary,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .clip(CircleShape)
                        .background(colors.brandPrimary)
                        .padding(2.dp)
                        .size(14.dp)
                )
            }
        }
        Spacer(Modifier.height(ZolieSpacing.sm))
        Text(
            stringResource(title),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = if (selected) colors.brandPrimary else colors.textPrimary
        )
        Text(
            stringResource(subtitle),
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary,
            textAlign = TextAlign.Center
        )
    }
}

private const val PER_ROW = 3

/** A small drawing of a Home style, for the picker and the styles hint. */
@Composable
fun HomeStyleSketch(layout: HomeLayout, modifier: Modifier = Modifier) {
    val colors = ZolieTheme.colors
    Box(
        modifier
            .clip(RoundedCornerShape(ZolieRadius.md))
            .background(colors.surfaceContainer)
            .padding(6.dp)
            .clearAndSetSemantics {}
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            when (layout) {
                HomeLayout.CLEAN -> CleanSketch()
                HomeLayout.LIVELY -> LivelySketch()
                HomeLayout.PHOTO -> PhotoSketch()
                HomeLayout.MIXED -> MixedSketch()
                HomeLayout.CLASSIC -> ClassicSketch()
                HomeLayout.MOSAIC -> MosaicSketch()
                HomeLayout.FOCUS -> FocusSketch()
            }
        }
    }
}

/** Plain black page, the photo edge to edge, the actions under it. */
@Composable
private fun ColumnScope.CleanSketch() {
    val colors = ZolieTheme.colors
    val page = if (colors.isDark) Color.Black else Color.White
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(page).padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Dot(colors.brandAccent.copy(alpha = 0.7f))
            Spacer(Modifier.width(4.dp))
            Line(0.45f)
        }
        Block(height = 56, color = colors.textTertiary.copy(alpha = 0.35f))
        Row(Modifier.padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Dot(colors.brandAccent)
            Dot(colors.textTertiary.copy(alpha = 0.6f))
            Dot(colors.textTertiary.copy(alpha = 0.6f))
        }
        Box(Modifier.padding(horizontal = 4.dp)) { Line(0.7f) }
    }
}

/** A card with friends' faces, emoji bubbles and a quick reply bar. */
@Composable
private fun ColumnScope.LivelySketch() {
    val colors = ZolieTheme.colors
    Card(colors.surfaceDefault) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Dot(colors.brandPrimary.copy(alpha = 0.5f))
            Spacer(Modifier.width(4.dp))
            Line(0.4f)
            Spacer(Modifier.weight(1f))
            Box(Modifier.width(14.dp).height(6.dp).clip(CircleShape).background(colors.brandPrimary))
        }
        Block(height = 40, color = colors.brandAccent.copy(alpha = 0.3f))
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            listOf(colors.brandAccent, colors.brandPrimary, colors.sunContainer).forEach { Dot(it) }
        }
        Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(colors.surfaceContainer))
    }
}

/** Photos first, edge to edge, a big heart. */
@Composable
private fun ColumnScope.PhotoSketch() {
    val colors = ZolieTheme.colors
    repeat(2) { index ->
        Box(Modifier.fillMaxWidth().height(if (index == 0) 62.dp else 44.dp).background(colors.brandPrimary.copy(alpha = if (index == 0) 0.3f else 0.2f))) {
            if (index == 0) Text("♥", color = Color.White.copy(alpha = 0.85f), modifier = Modifier.align(Alignment.Center))
        }
    }
}

/** Posts with rows between them: clips, today, people. */
@Composable
private fun ColumnScope.MixedSketch() {
    val colors = ZolieTheme.colors
    Card(colors.surfaceDefault) {
        Line(0.5f)
        Block(height = 26, color = colors.brandPrimary.copy(alpha = 0.25f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        repeat(3) { Box(Modifier.weight(1f).height(30.dp).clip(RoundedCornerShape(3.dp)).background(colors.brandAccent.copy(alpha = 0.35f))) }
    }
    Box(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(3.dp)).background(colors.sunContainer))
}

@Composable
private fun ColumnScope.ClassicSketch() {
    val colors = ZolieTheme.colors
    Card(colors.surfaceDefault) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Dot(colors.brandPrimary.copy(alpha = 0.5f))
            Spacer(Modifier.width(4.dp))
            Line(0.5f)
        }
        Block(height = 44, color = colors.brandPrimary.copy(alpha = 0.25f))
        Line(0.8f)
        Line(0.5f)
    }
}

@Composable
private fun ColumnScope.MosaicSketch() {
    val colors = ZolieTheme.colors
    repeat(2) { index ->
        Block(height = 36, color = (if (index == 0) colors.brandPrimary else colors.brandAccent).copy(alpha = 0.35f))
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(Modifier.weight(1f).height(22.dp).clip(RoundedCornerShape(3.dp)).background(colors.brandAccent.copy(alpha = 0.3f)))
            Box(Modifier.weight(1f).height(22.dp).clip(RoundedCornerShape(3.dp)).background(colors.brandPrimary.copy(alpha = 0.3f)))
        }
    }
}

@Composable
private fun ColumnScope.FocusSketch() {
    val colors = ZolieTheme.colors
    Card(colors.surfaceDefault) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Dot(colors.brandPrimary.copy(alpha = 0.5f))
            Spacer(Modifier.width(4.dp))
            Line(0.5f)
        }
        Block(height = 74, color = colors.brandPrimary.copy(alpha = 0.3f))
        Line(0.9f)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { repeat(3) { Dot(colors.textTertiary.copy(alpha = 0.6f)) } }
    }
}

@Composable
private fun Card(color: Color, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(color).padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
        content = content
    )
}

@Composable
private fun Line(fraction: Float) {
    Box(Modifier.fillMaxWidth(fraction).height(3.dp).clip(CircleShape).background(ZolieTheme.colors.textTertiary.copy(alpha = 0.5f)))
}

@Composable
private fun Dot(color: Color) {
    Box(Modifier.size(7.dp).clip(CircleShape).background(color))
}

@Composable
private fun Block(height: Int, color: Color) {
    Box(Modifier.fillMaxWidth().height(height.dp).clip(RoundedCornerShape(3.dp)).background(color))
}
