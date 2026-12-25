package com.zolie.app.feature.today

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ZolieSwitch
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.di.AppContainer
import com.zolie.app.core.ui.rememberAnimationsOff
import com.zolie.app.feature.people.LocalPeopleHost
import com.zolie.app.feature.people.PeopleScaffold
import com.zolie.app.feature.people.isKhmerLocale
import com.zolie.app.feature.settings.SettingsCardGroup
import com.zolie.app.feature.settings.SettingsNavRow
import com.zolie.app.feature.settings.SettingsSectionHeader
import com.zolie.app.feature.settings.SettingsToggleRow
import kotlin.math.roundToInt

private val ROW = 64.dp

@Composable
fun TodaySettingsScreen(container: AppContainer, onBack: () -> Unit) {
    val vm = rememberTodayViewModel(container)
    val khmer = isKhmerLocale()
    val colors = ZolieTheme.colors
    var showProvinces by rememberSaveable { mutableStateOf(false) }
    val peopleHost = LocalPeopleHost.current
    PeopleScaffold(
        title = stringResource(R.string.today_title),
        onBack = onBack,
        containerColor = colors.surfaceContainer
    ) {
        val settings = vm.settings ?: return@PeopleScaffold
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = ZolieSpacing.lg)
                .padding(bottom = ZolieSpacing.xxl)
        ) {
            Spacer(Modifier.height(ZolieSpacing.sm))
            if (settings.enabled) {
                SettingsCardGroup {
                    SettingsNavRow(
                        icon = ZolieIcons.LightMode,
                        title = stringResource(R.string.today_open),
                        subtitle = stringResource(R.string.today_open_sub),
                        onClick = {
                            TodayOpenRequests.request()
                            peopleHost.openHomeAction?.invoke()
                        }
                    )
                }
                Spacer(Modifier.height(ZolieSpacing.md))
            }
            SettingsCardGroup {
                SettingsToggleRow(
                    icon = ZolieIcons.LightMode,
                    title = stringResource(R.string.today_settings_enable),
                    subtitle = stringResource(R.string.today_settings_enable_sub),
                    checked = settings.enabled,
                    onCheckedChange = vm::setEnabled
                )
            }
            if (settings.enabled) {
                SettingsSectionHeader(stringResource(R.string.today_settings_place))
                SettingsCardGroup {
                    val name = vm.provinces.firstOrNull { it.code == settings.provinceCode }?.name(khmer)
                    SettingsNavRow(
                        icon = ZolieIcons.LocationOn,
                        title = stringResource(R.string.today_settings_province),
                        subtitle = stringResource(
                            if (settings.autoProvince) R.string.today_settings_province_auto else R.string.today_settings_province_picked
                        ),
                        valueText = name ?: stringResource(R.string.today_settings_province_none),
                        onClick = {
                            vm.clearLocateIssue()
                            vm.loadProvinces()
                            showProvinces = true
                        }
                    )
                }
                SettingsSectionHeader(stringResource(R.string.today_settings_cards))
                CardOrderList(settings, onVisible = vm::setCardVisible, onOrder = vm::setOrder)
                Text(
                    stringResource(R.string.today_settings_cards_sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(horizontal = ZolieSpacing.xs, vertical = ZolieSpacing.sm)
                )
            }
        }
    }
    if (showProvinces) ProvincePickerSheet(vm, khmer) { showProvinces = false }
}

/** Rows of a fixed height, so a row's place follows from its index alone while it is dragged. */
@Composable
private fun CardOrderList(settings: TodaySettings, onVisible: (TodayCard, Boolean) -> Unit, onOrder: (List<TodayCard>) -> Unit) {
    val rowPx = with(LocalDensity.current) { ROW.toPx() }
    val haptics = LocalHapticFeedback.current
    val still = rememberAnimationsOff()
    var order by remember(settings.order) { mutableStateOf(settings.order) }
    var dragged by remember { mutableStateOf<TodayCard?>(null) }
    var dragY by remember { mutableFloatStateOf(0f) }
    val currentOnOrder by rememberUpdatedState(onOrder)

    SettingsCardGroup {
        Box(Modifier.fillMaxWidth().height(ROW * order.size)) {
            // Composed in a fixed order: only the offsets change, so a drag never loses its row.
            TodayCard.entries.forEach { card ->
                key(card) {
                    val index = order.indexOf(card)
                    val lifted = dragged == card
                    val restY by animateFloatAsState(
                        targetValue = index * rowPx,
                        animationSpec = if (still || lifted) snap() else spring(dampingRatio = 0.85f, stiffness = 500f),
                        label = "cardRow"
                    )
                    CardOrderRow(
                        card = card,
                        visible = card !in settings.hidden,
                        lifted = lifted,
                        onVisible = { onVisible(card, it) },
                        onMove = { step ->
                            val from = order.indexOf(card)
                            val next = TodaySettingsRules.move(order, from, from + step)
                            if (next != order && from + step in order.indices) {
                                order = next
                                currentOnOrder(next)
                                true
                            } else {
                                false
                            }
                        },
                        modifier = Modifier
                            .zIndex(if (lifted) 1f else 0f)
                            .graphicsLayer { translationY = if (lifted) dragY else restY },
                        handle = Modifier.pointerInput(card, rowPx) {
                            detectVerticalDragGestures(
                                onDragStart = {
                                    dragY = order.indexOf(card) * rowPx
                                    dragged = card
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                },
                                onDragEnd = {
                                    dragged = null
                                    currentOnOrder(order)
                                },
                                onDragCancel = {
                                    dragged = null
                                    currentOnOrder(order)
                                }
                            ) { change, amount ->
                                change.consume()
                                dragY = (dragY + amount).coerceIn(0f, (order.size - 1) * rowPx)
                                val target = (dragY / rowPx).roundToInt()
                                val from = order.indexOf(card)
                                if (target != from) {
                                    order = TodaySettingsRules.move(order, from, target)
                                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun CardOrderRow(
    card: TodayCard,
    visible: Boolean,
    lifted: Boolean,
    onVisible: (Boolean) -> Unit,
    onMove: (Int) -> Boolean,
    handle: Modifier,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    val up = stringResource(R.string.today_move_up)
    val down = stringResource(R.string.today_move_down)
    Row(
        modifier
            .fillMaxWidth()
            .height(ROW)
            .clip(RoundedCornerShape(if (lifted) ZolieRadius.md else 0.dp))
            .background(if (lifted) colors.surfaceContainerTint else colors.surfaceDefault)
            .toggleable(value = visible, role = Role.Switch, onValueChange = onVisible)
            .semantics {
                customActions = listOf(CustomAccessibilityAction(up) { onMove(-1) }, CustomAccessibilityAction(down) { onMove(1) })
            }
            .padding(start = ZolieSpacing.lg),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconTile(card.icon, card.accent())
        Spacer(Modifier.width(ZolieSpacing.md))
        Text(
            stringResource(card.titleRes),
            style = MaterialTheme.typography.titleSmall,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        ZolieSwitch(
            checked = visible,
            onCheckedChange = null
        )
        Box(handle.size(56.dp), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.DragHandle, contentDescription = null, tint = colors.textTertiary)
        }
    }
}
