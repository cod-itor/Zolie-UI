package com.zolie.app.feature.today

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonSize
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.components.ZolieHeaderIconButton
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.resolveMessage
import com.zolie.app.core.ui.RetryWhenOnline
import com.zolie.app.core.ui.ZoliePullRefresh
import com.zolie.app.feature.people.LocalPeopleHost
import com.zolie.app.feature.people.isKhmerLocale
import com.zolie.app.feature.people.openWebLink
import com.zolie.app.feature.people.skeleton
import kotlinx.coroutines.delay

@Composable
internal fun TodayPanel(
    vm: TodayViewModel,
    onClose: () -> Unit,
    onShowMessage: (String) -> Unit,
    contentModifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    val khmer = isKhmerLocale()
    val people = LocalPeopleHost.current
    val context = LocalContext.current
    val noBrowser = stringResource(R.string.today_link_failed)
    var showProvinces by rememberSaveable { mutableStateOf(false) }

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(vm.data) {
        while (true) {
            now = System.currentTimeMillis()
            delay(60_000)
        }
    }

    val cached = vm.data
    val settings = vm.settings ?: return
    val cards = TodayRules.drawable(settings.visibleCards, cached?.data, now)
    val firstLoad = cached == null && vm.error == null
    val openLink: (String) -> Unit = { link -> if (!context.openWebLink(link)) onShowMessage(noBrowser) }

    Box(
        Modifier
            .fillMaxSize()
            .background(if (colors.isDark) colors.surfaceBackground else colors.surfaceContainerTint)
            .background(
                Brush.verticalGradient(
                    0f to colors.brandPrimary.copy(alpha = if (colors.isDark) 0.30f else 0.20f),
                    0.32f to colors.brandAccent.copy(alpha = 0.05f),
                    0.5f to colors.brandAccent.copy(alpha = 0f)
                )
            )
    ) {
        Column(contentModifier.fillMaxSize().statusBarsPadding()) {
            PanelHeader(
                today = CambodiaTime.date(now),
                khmer = khmer,
                province = vm.provinces.firstOrNull { it.code == settings.provinceCode }?.name(khmer)
                    ?: cached?.data?.province?.name(khmer)?.takeIf { it.isNotBlank() }
                    ?: stringResource(R.string.today_province_choose),
                onProvince = {
                    vm.clearLocateIssue()
                    vm.loadProvinces()
                    showProvinces = true
                },
                onSettings = people::openTodaySettings,
                onClose = onClose
            )
            ZoliePullRefresh(
                isRefreshing = vm.isLoading && cached != null,
                onRefresh = vm::refresh,
                failed = vm.error != null,
                modifier = Modifier.weight(1f)
            ) {
                LazyColumn(
                    state = rememberLazyListState(),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = ZolieSpacing.lg, end = ZolieSpacing.lg, top = ZolieSpacing.sm, bottom = 120.dp),
                    verticalArrangement = Arrangement.spacedBy(ZolieSpacing.md)
                ) {
                    if (vm.isSample) item(key = "sample") { SampleNote() }
                    vm.error?.let { error ->
                        item(key = "error") {
                            LoadProblem(error, hasData = cached != null, onRetry = vm::refresh)
                        }
                    }
                    if (cached != null) {
                        item(key = "updated") {
                            val stamp = CambodiaTime.parseInstant(cached.data.updatedAt) ?: cached.savedAt
                            Text(
                                text = updatedAgo(stamp, now),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                modifier = Modifier.padding(horizontal = ZolieSpacing.xs)
                            )
                        }
                    }
                    if (firstLoad) {
                        items(settings.visibleCards.filter { it != TodayCard.ALERTS && it != TodayCard.CALENDAR }, key = { "loading_${it.id}" }) {
                            CardSkeleton(tall = it == TodayCard.WEATHER)
                        }
                    }
                    items(cards, key = { it.id }, contentType = { it }) { card ->
                        TodayCardView(card, cached?.data ?: TodayDto(), khmer, now, openLink, Modifier.animateItem())
                    }
                    if (settings.visibleCards.isEmpty()) {
                        item(key = "none") { NoCards(onSettings = people::openTodaySettings) }
                    }
                }
            }
        }
    }
    if (showProvinces) ProvincePickerSheet(vm, khmer) { showProvinces = false }
}

@Composable
private fun PanelHeader(
    today: CivilDate,
    khmer: Boolean,
    province: String,
    onProvince: () -> Unit,
    onSettings: () -> Unit,
    onClose: () -> Unit
) {
    val colors = ZolieTheme.colors
    Column(Modifier.fillMaxWidth().padding(horizontal = ZolieSpacing.lg).padding(top = ZolieSpacing.md, bottom = ZolieSpacing.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.today_title),
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).semantics { heading() }
            )
            ZolieHeaderIconButton(Icons.Outlined.Tune, onSettings, contentDescription = stringResource(R.string.today_open_settings))
            Spacer(Modifier.width(ZolieSpacing.sm))
            ZolieHeaderIconButton(Icons.AutoMirrored.Rounded.ArrowForward, onClose, contentDescription = stringResource(R.string.today_back_home))
        }
        Text(longDate(today, khmer), style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
        Text(longDate(today, !khmer), style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        Spacer(Modifier.height(ZolieSpacing.sm))
        val change = stringResource(R.string.today_province_change, province)
        Box(
            Modifier
                .heightIn(min = 48.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onProvince)
                .semantics(mergeDescendants = true) { contentDescription = change },
            contentAlignment = Alignment.CenterStart
        ) {
            Row(
                Modifier
                    .clip(CircleShape)
                    .background(colors.brandPrimaryContainer)
                    .padding(start = ZolieSpacing.md, end = ZolieSpacing.sm, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(ZolieIcons.LocationOn, null, tint = colors.brandOnPrimaryContainer, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(ZolieSpacing.xs))
                Text(
                    province,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.brandOnPrimaryContainer
                )
                Icon(Icons.Rounded.ExpandMore, null, tint = colors.brandOnPrimaryContainer, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun SampleNote() {
    val colors = ZolieTheme.colors
    Text(
        text = stringResource(R.string.today_sample),
        style = MaterialTheme.typography.labelMedium,
        color = colors.textPrimary,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ZolieRadius.md))
            .background(colors.sunContainer)
            .padding(horizontal = ZolieSpacing.md, vertical = ZolieSpacing.sm)
    )
}

@Composable
private fun LoadProblem(error: AppError, hasData: Boolean, onRetry: () -> Unit) {
    val colors = ZolieTheme.colors
    val offline = error is AppError.Network
    if (offline) RetryWhenOnline(onRetry)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ZolieRadius.lg))
            .background(colors.surfaceDefault)
            .padding(start = ZolieSpacing.lg, end = ZolieSpacing.sm, top = ZolieSpacing.sm, bottom = ZolieSpacing.sm)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Outlined.CloudOff, null, tint = colors.textSecondary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(ZolieSpacing.md))
        Text(
            text = when {
                offline && hasData -> stringResource(R.string.today_offline_cached)
                offline -> stringResource(R.string.today_offline)
                else -> error.resolveMessage(LocalContext.current)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary,
            modifier = Modifier.weight(1f)
        )
        ZolieButton(
            text = stringResource(R.string.action_retry),
            onClick = onRetry,
            style = ZolieButtonStyle.Tonal,
            size = ZolieButtonSize.Small
        )
    }
}

@Composable
private fun NoCards(onSettings: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = ZolieSpacing.xxxl), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            stringResource(R.string.today_no_cards),
            style = MaterialTheme.typography.bodyMedium,
            color = ZolieTheme.colors.textSecondary
        )
        Spacer(Modifier.height(ZolieSpacing.md))
        ZolieButton(stringResource(R.string.today_choose_cards), onSettings, style = ZolieButtonStyle.Tonal, size = ZolieButtonSize.Small)
    }
}

@Composable
private fun CardSkeleton(tall: Boolean) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ZolieRadius.xl))
            .background(ZolieTheme.colors.surfaceDefault)
            .padding(ZolieSpacing.lg)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).skeleton(RoundedCornerShape(ZolieRadius.md)))
            Spacer(Modifier.width(ZolieSpacing.md))
            Box(Modifier.width(120.dp).height(14.dp).skeleton())
        }
        Spacer(Modifier.height(ZolieSpacing.lg))
        Box(Modifier.width(180.dp).height(26.dp).skeleton())
        Spacer(Modifier.height(ZolieSpacing.md))
        Box(Modifier.fillMaxWidth().height(if (tall) 150.dp else 14.dp).skeleton())
    }
}
