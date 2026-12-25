package com.zolie.app.feature.today

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.components.ZolieModalBottomSheet
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieMotion
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.preferences.PreferencesRepository
import com.zolie.app.core.ui.rememberAnimationsOff
import com.zolie.app.feature.people.isKhmerLocale
import kotlinx.coroutines.launch

/** Introduces the panel once, then asks for one permission at a time. See [TodayIntroRules]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TodayIntroSheet(
    vm: TodayViewModel,
    preferences: PreferencesRepository,
    onRunning: (Boolean) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val turnedOff = stringResource(R.string.today_intro_turned_off)
    val reduced = rememberAnimationsOff()
    var step by rememberSaveable { mutableStateOf(IntroStep.MEET) }
    var closed by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { onRunning(true) }
    if (closed) {
        // Wait until the choice is stored; otherwise the sheet would come straight back.
        val seen = vm.settings?.introSeen == true
        LaunchedEffect(seen) { if (seen) onRunning(false) }
        return
    }

    fun needsNotifications() = TodayIntroRules.needsNotificationPermission(
        Build.VERSION.SDK_INT,
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    )

    fun finish(choice: IntroChoice?) {
        if (choice != null) vm.choose(choice)
        if (choice == IntroChoice.NOT_NOW) onShowMessage(turnedOff)
        scope.launch {
            sheet.hide()
            closed = true
        }
    }

    // Before the choice, swiping the sheet away counts as "seen"; after it, everything is already saved.
    fun dismiss() {
        if (step == IntroStep.MEET || step == IntroStep.TURN_ON) vm.choose(IntroChoice.DISMISSED)
        closed = true
    }

    val useLocation = rememberUseLocation(vm) { found -> step = TodayIntroRules.afterLocation(found, needsNotifications()) }
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        step = TodayIntroRules.afterNotifications()
    }

    fun answerNotifications(ask: Boolean) {
        scope.launch {
            // The app's own first-run question must not follow right after this one.
            preferences.setNotificationPermissionAsked()
            if (ask && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                step = TodayIntroRules.afterNotifications()
            }
        }
    }

    ZolieModalBottomSheet(
        onDismissRequest = ::dismiss,
        sheetState = sheet,
        shape = RoundedCornerShape(topStart = ZolieRadius.sheet, topEnd = ZolieRadius.sheet),
        containerColor = ZolieTheme.colors.surfaceDefault
    ) {
        AnimatedContent(
            targetState = step,
            transitionSpec = {
                val time = if (reduced) 0 else ZolieMotion.TAB_MS
                fadeIn(tween(time)) togetherWith fadeOut(tween(time / 2))
            },
            label = "todayIntro"
        ) { current ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = ZolieSpacing.xxl)
                    .padding(bottom = ZolieSpacing.xxl),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                when (current) {
                    IntroStep.MEET -> {
                        SwipeDemo(reduced)
                        IntroText(R.string.today_intro_meet_title, R.string.today_intro_meet_body)
                        WhatItShows()
                        Actions { ZolieButton(stringResource(R.string.action_continue), { step = IntroStep.TURN_ON }, Modifier.fillMaxWidth()) }
                    }
                    IntroStep.TURN_ON -> {
                        BigIcon(ZolieIcons.LightMode)
                        IntroText(R.string.today_intro_on_title, R.string.today_intro_on_body)
                        Actions {
                            ZolieButton(
                                stringResource(R.string.today_intro_turn_on),
                                {
                                    vm.choose(IntroChoice.TURN_ON)
                                    vm.loadProvinces()
                                    step = TodayIntroRules.afterTurnOn()
                                },
                                Modifier.fillMaxWidth()
                            )
                            SecondButton(R.string.today_intro_not_now) { finish(IntroChoice.NOT_NOW) }
                        }
                    }
                    IntroStep.LOCATION -> {
                        BigIcon(ZolieIcons.LocationOn)
                        IntroText(R.string.today_intro_location_title, R.string.today_intro_location_body)
                        Actions {
                            ZolieButton(
                                stringResource(R.string.today_intro_location_yes),
                                useLocation,
                                Modifier.fillMaxWidth(),
                                loading = vm.isLocating
                            )
                            SecondButton(R.string.today_intro_location_no, enabled = !vm.isLocating) { step = IntroStep.PROVINCE }
                        }
                    }
                    IntroStep.PROVINCE -> {
                        IntroText(R.string.today_intro_province_title, R.string.today_intro_province_body)
                        LocateIssueText(vm)
                        ProvinceList(vm, isKhmerLocale(), Modifier.heightIn(max = 340.dp).padding(top = ZolieSpacing.sm)) { code ->
                            vm.pickProvince(code)
                            step = TodayIntroRules.afterProvince(needsNotifications())
                        }
                        SecondButton(R.string.today_intro_province_skip) { step = TodayIntroRules.afterProvince(needsNotifications()) }
                    }
                    IntroStep.NOTIFICATIONS -> {
                        BigIcon(Icons.Outlined.NotificationsActive)
                        IntroText(R.string.today_intro_alerts_title, R.string.today_intro_alerts_body)
                        Actions {
                            ZolieButton(stringResource(R.string.today_intro_alerts_yes), { answerNotifications(ask = true) }, Modifier.fillMaxWidth())
                            SecondButton(R.string.today_intro_not_now) { answerNotifications(ask = false) }
                        }
                    }
                    IntroStep.READY -> {
                        BigIcon(Icons.Outlined.CheckCircle)
                        IntroText(R.string.today_intro_ready_title, R.string.today_intro_ready_body)
                        Actions { ZolieButton(stringResource(R.string.action_done), { finish(null) }, Modifier.fillMaxWidth()) }
                    }
                }
            }
        }
    }
}

@Composable
private fun IntroText(title: Int, body: Int) {
    val colors = ZolieTheme.colors
    Spacer(Modifier.height(ZolieSpacing.lg))
    Text(
        stringResource(title),
        style = MaterialTheme.typography.headlineMedium,
        color = colors.textPrimary,
        textAlign = TextAlign.Center,
        modifier = Modifier.semantics { heading() }
    )
    Spacer(Modifier.height(ZolieSpacing.sm))
    Text(stringResource(body), style = MaterialTheme.typography.bodyLarge, color = colors.textSecondary, textAlign = TextAlign.Center)
}

@Composable
private fun Actions(content: @Composable ColumnScope.() -> Unit) {
    Spacer(Modifier.height(ZolieSpacing.xxl))
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm), content = content)
}

@Composable
private fun SecondButton(label: Int, enabled: Boolean = true, onClick: () -> Unit) {
    ZolieButton(stringResource(label), onClick, Modifier.fillMaxWidth(), style = ZolieButtonStyle.Tonal, enabled = enabled)
}

@Composable
private fun BigIcon(icon: ImageVector) {
    val colors = ZolieTheme.colors
    Box(
        Modifier
            .padding(top = ZolieSpacing.md)
            .size(88.dp)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(colors.brandPrimaryContainer, colors.brandAccentContainer))),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = colors.brandOnPrimaryContainer, modifier = Modifier.size(40.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WhatItShows() {
    val colors = ZolieTheme.colors
    Spacer(Modifier.height(ZolieSpacing.lg))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)
    ) {
        // Fuel is left out: its card only appears once prices are published.
        TodayCard.entries.filterNot { it == TodayCard.FUEL }.forEach { card ->
            Row(
                Modifier
                    .clip(CircleShape)
                    .background(colors.surfaceContainer)
                    .padding(horizontal = ZolieSpacing.md, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(card.icon, contentDescription = null, tint = card.accent(), modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(card.titleRes), style = MaterialTheme.typography.labelMedium, color = colors.textPrimary)
            }
        }
    }
}

/** A tiny phone that keeps showing the swipe. It moves exactly like the real panel and only redraws, never recomposes. */
@Composable
private fun SwipeDemo(reduced: Boolean) {
    val colors = ZolieTheme.colors
    val progress: State<Float> = if (reduced) {
        remember { mutableFloatStateOf(0.6f) }
    } else {
        rememberInfiniteTransition(label = "swipeDemo").animateFloat(
            initialValue = 0f,
            targetValue = 0f,
            animationSpec = infiniteRepeatable(
                keyframes {
                    durationMillis = 3600
                    0f at 0
                    0f at 500 using FastOutSlowInEasing
                    0.48f at 1300 using FastOutSlowInEasing
                    1f at 1750
                    1f at 2900 using FastOutSlowInEasing
                    0f at 3400
                },
                RepeatMode.Restart
            ),
            label = "swipeDemoProgress"
        )
    }
    val home = colors.surfaceBackground
    val block = colors.surfaceContainer
    val ring = colors.brandAccent
    val panel = listOf(colors.brandPrimary, if (colors.isDark) Color(0xFF3B137A) else Color(0xFF521AA6))
    val finger = if (colors.isDark) Color.White else Color(0xFF1B1924)
    Box(
        Modifier
            .padding(top = ZolieSpacing.sm)
            .size(width = 132.dp, height = 204.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(finger.copy(alpha = 0.16f))
            .padding(5.dp)
            .clip(RoundedCornerShape(19.dp))
            .background(block)
            .clearAndSetSemantics {}
    ) {
        Canvas(Modifier.matchParentSize()) {
            val p = progress.value
            translate(left = TodayGesture.homeShift(p, size.width, reduced)) {
                scale(TodayGesture.homeScale(p, reduced)) { drawMiniHome(home, block, ring) }
            }
            translate(left = TodayGesture.panelShift(p, size.width)) { drawMiniPanel(panel) }
            // The finger rests on the panel's edge while it pulls.
            if (p > 0.01f && p < 0.99f) {
                drawCircle(finger.copy(alpha = 0.35f), 11.dp.toPx(), Offset(size.width * (0.22f + 0.6f * p), size.height * 0.62f))
            }
        }
    }
}

private fun DrawScope.drawMiniHome(home: Color, block: Color, ring: Color) {
    val unit = size.width / 12
    drawRect(home)
    drawRoundRect(ring, Offset(unit, unit * 1.2f), Size(unit * 3.4f, unit), CornerRadius(unit / 2))
    repeat(4) { drawCircle(ring.copy(alpha = 0.5f), unit * 1.05f, Offset(unit * (2 + it * 2.7f), unit * 4.2f)) }
    drawRoundRect(block, Offset(unit, unit * 6.2f), Size(unit * 10, unit * 6), CornerRadius(unit))
    drawRoundRect(block, Offset(unit, unit * 13f), Size(unit * 10, unit * 6), CornerRadius(unit))
}

private fun DrawScope.drawMiniPanel(colors: List<Color>) {
    val unit = size.width / 12
    val glass = Color.White.copy(alpha = 0.18f)
    val ink = Color.White.copy(alpha = 0.85f)
    drawRect(Brush.verticalGradient(colors))
    drawRoundRect(ink, Offset(unit, unit * 1.2f), Size(unit * 6, unit), CornerRadius(unit / 2))
    drawRoundRect(glass, Offset(unit, unit * 3.2f), Size(unit * 10, unit * 5), CornerRadius(unit))
    drawCircle(Color(0xFFFFC94D), unit * 1.2f, Offset(unit * 8.8f, unit * 5.6f))
    drawRoundRect(ink, Offset(unit * 2, unit * 4.6f), Size(unit * 3, unit * 1.6f), CornerRadius(unit / 2))
    drawRoundRect(glass, Offset(unit, unit * 9f), Size(unit * 4.7f, unit * 4), CornerRadius(unit))
    drawRoundRect(glass, Offset(unit * 6.3f, unit * 9f), Size(unit * 4.7f, unit * 4), CornerRadius(unit))
    drawRoundRect(glass, Offset(unit, unit * 13.8f), Size(unit * 10, unit * 4), CornerRadius(unit))
}
