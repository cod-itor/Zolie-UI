package com.zolie.app.feature.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ZolieModalBottomSheet
import com.zolie.app.core.designsystem.components.ZolieSwitch
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.feature.main.DockBadge
import com.zolie.app.feature.main.DockItem
import com.zolie.app.feature.main.DockProblem
import com.zolie.app.feature.main.DockRules
import com.zolie.app.feature.main.DockStore
import com.zolie.app.feature.main.ZolieDock
import kotlinx.coroutines.launch

private val ROW_HEIGHT = 60.dp

/** Pick and order what sits in the bottom bar, with a live preview of the bar on top. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DockSettingsSheet(snehEligible: Boolean, onDismiss: () -> Unit) {
    val colors = ZolieTheme.colors
    val appContext = LocalContext.current.applicationContext
    val store = remember(appContext) { DockStore(appContext) }
    val saved by store.saved.collectAsState(initial = null)
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf(DockRules.effective(null, snehEligible)) }
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(saved) {
        if (!loaded || saved != null) items = DockRules.effective(saved, snehEligible)
        loaded = true
    }
    var problem by remember { mutableStateOf<DockProblem?>(null) }
    fun commit(next: List<DockItem>) {
        items = next
        scope.launch { store.save(next) }
    }

    ZolieModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        sheetGesturesEnabled = false,
        shape = RoundedCornerShape(topStart = ZolieRadius.sheet, topEnd = ZolieRadius.sheet),
        containerColor = colors.surfaceBackground
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = ZolieSpacing.lg)
                .padding(bottom = ZolieSpacing.xl)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.dock_settings_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.dock_settings_done), color = colors.brandPrimary) }
            }
            Text(stringResource(R.string.dock_settings_hint), style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
            Spacer(Modifier.height(ZolieSpacing.md))
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(ZolieRadius.xl))
                    .background(colors.surfaceContainer)
            ) {
                ZolieDock(
                    items = items,
                    selected = DockItem.HOME,
                    onSelect = {},
                    onCreateClick = {},
                    badges = mapOf(DockItem.MESSAGES to DockBadge(count = 2), DockItem.NOTIFICATIONS to DockBadge(dot = true)),
                    applyInsets = false,
                    compact = true
                )
            }
            AnimatedVisibility(visible = problem != null) {
                Row(
                    Modifier
                        .padding(top = ZolieSpacing.md)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(ZolieRadius.md))
                        .background(colors.brandPrimaryContainer)
                        .padding(ZolieSpacing.md),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.Info, contentDescription = null, tint = colors.brandPrimary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(ZolieSpacing.sm))
                    Text(
                        stringResource(if (problem == DockProblem.TOO_FEW) R.string.dock_settings_too_few else R.string.dock_settings_full),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textPrimary
                    )
                }
            }

            SettingsSectionHeader(stringResource(R.string.dock_settings_in_bar, items.size, DockRules.MAX))
            SettingsCardGroup {
                ReorderableDockList(
                    items = items,
                    onMove = { from, to ->
                        problem = null
                        items = DockRules.move(items, from, to)
                    },
                    onMoveDone = { commit(items) },
                    onToggleOff = { item ->
                        val change = DockRules.toggle(items, item, on = false, snehEligible = snehEligible)
                        problem = change.problem
                        if (change.problem == null) commit(change.items)
                    }
                )
            }
            val more = DockRules.available(snehEligible).filter { it !in items }
            if (more.isNotEmpty()) {
                SettingsSectionHeader(stringResource(R.string.dock_settings_more))
                SettingsCardGroup {
                    more.forEachIndexed { index, item ->
                        if (index > 0) SettingsDivider()
                        DockRow(item = item, inBar = false, onToggle = {
                            val change = DockRules.toggle(items, item, on = true, snehEligible = snehEligible)
                            problem = change.problem
                            if (change.problem == null) commit(change.items)
                        })
                    }
                }
            }
            Spacer(Modifier.height(ZolieSpacing.md))
            TextButton(
                onClick = {
                    problem = null
                    items = DockRules.effective(null, snehEligible)
                    scope.launch { store.reset() }
                },
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) { Text(stringResource(R.string.dock_settings_reset), color = colors.brandPrimary) }
        }
    }
}

@Composable
private fun ReorderableDockList(
    items: List<DockItem>,
    onMove: (Int, Int) -> Unit,
    onMoveDone: () -> Unit,
    onToggleOff: (DockItem) -> Unit
) {
    val rowPx = with(LocalDensity.current) { ROW_HEIGHT.toPx() }
    var dragging by remember { mutableStateOf<DockItem?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    val moveUp = stringResource(R.string.dock_settings_move_up)
    val moveDown = stringResource(R.string.dock_settings_move_down)
    Column {
        items.forEachIndexed { index, item ->
            key(item) {
                if (index > 0) SettingsDivider()
                val isDragging = dragging == item
                val currentItems by androidx.compose.runtime.rememberUpdatedState(items)
                DockRow(
                    item = item,
                    inBar = true,
                    onToggle = { onToggleOff(item) },
                    modifier = Modifier
                        .graphicsLayer { translationY = if (isDragging) offset else 0f }
                        .then(if (isDragging) Modifier.shadow(8.dp) else Modifier)
                        .semantics {
                            customActions = buildList {
                                if (index > 0) add(CustomAccessibilityAction(moveUp) { onMove(index, index - 1); onMoveDone(); true })
                                if (index < items.lastIndex) add(CustomAccessibilityAction(moveDown) { onMove(index, index + 1); onMoveDone(); true })
                            }
                        },
                    handle = Modifier.pointerInput(item) {
                        detectVerticalDragGestures(
                            onDragStart = {
                                dragging = item
                                offset = 0f
                            },
                            onVerticalDrag = { change, delta ->
                                change.consume()
                                offset += delta
                                val at = currentItems.indexOf(item)
                                when {
                                    offset > rowPx / 2 && at < currentItems.lastIndex -> {
                                        onMove(at, at + 1)
                                        offset -= rowPx
                                    }
                                    offset < -rowPx / 2 && at > 0 -> {
                                        onMove(at, at - 1)
                                        offset += rowPx
                                    }
                                }
                            },
                            onDragEnd = {
                                dragging = null
                                offset = 0f
                                onMoveDone()
                            },
                            onDragCancel = {
                                dragging = null
                                offset = 0f
                                onMoveDone()
                            }
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun DockRow(
    item: DockItem,
    inBar: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    handle: Modifier? = null
) {
    val colors = ZolieTheme.colors
    val locked = DockRules.isLocked(item)
    val lockedLabel = stringResource(R.string.dock_settings_locked)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = ROW_HEIGHT)
            .background(colors.surfaceDefault)
            .padding(start = ZolieSpacing.xs, end = ZolieSpacing.lg),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (handle != null) {
            Box(Modifier.size(48.dp).then(handle), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.DragHandle, contentDescription = null, tint = colors.iconInactive)
            }
        } else {
            Spacer(Modifier.width(48.dp))
        }
        Icon(item.unselectedIcon, contentDescription = null, tint = colors.iconDefault, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(ZolieSpacing.md))
        Text(stringResource(item.labelRes), style = MaterialTheme.typography.titleSmall, color = colors.textPrimary, modifier = Modifier.weight(1f))
        if (locked) {
            Icon(ZolieIcons.Lock, contentDescription = null, tint = colors.textTertiary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(lockedLabel, style = MaterialTheme.typography.labelMedium, color = colors.textTertiary)
        } else {
            ZolieSwitch(checked = inBar, onCheckedChange = { onToggle() })
        }
    }
}
