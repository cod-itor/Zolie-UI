package com.zolie.app.feature.auth

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zolie.app.R
import com.zolie.app.core.auth.AuthRepository
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonSize
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.components.ZolieErrorState
import com.zolie.app.core.designsystem.components.ZolieLoadingState
import com.zolie.app.core.designsystem.theme.ZolieMotion
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.dto.InterestDto
import com.zolie.app.core.network.resolveMessage
import com.zolie.app.core.preferences.AppLocale
import com.zolie.app.core.preferences.LocaleController
import kotlinx.coroutines.launch

private enum class InterestsBodyState { LOADING, ERROR, READY }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InterestsScreen(
    authRepository: AuthRepository,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isKhmer = LocaleController.current() == AppLocale.KHMER

    var interests by remember { mutableStateOf<List<InterestDto>>(emptyList()) }
    var selectedIds by rememberSaveable { mutableStateOf(listOf<Int>()) }
    var isLoading by rememberSaveable { mutableStateOf(true) }
    var loadError by rememberSaveable { mutableStateOf<String?>(null) }
    var isSaving by rememberSaveable { mutableStateOf(false) }
    var saveError by rememberSaveable { mutableStateOf<String?>(null) }

    fun loadInterests() {
        scope.launch {
            isLoading = true
            loadError = null
            when (val result = authRepository.listAllInterests()) {
                is ApiResult.Success -> interests = result.data
                is ApiResult.Failure -> loadError = result.error.resolveMessage(context)
            }
            isLoading = false
        }
    }

    LaunchedEffect(Unit) { loadInterests() }

    fun submit() {
        if (isSaving || selectedIds.size < 3) return
        scope.launch {
            isSaving = true
            saveError = null
            when (val result = authRepository.saveMyInterests(selectedIds)) {
                is ApiResult.Success -> onDone()
                is ApiResult.Failure -> saveError = result.error.resolveMessage(context)
            }
            isSaving = false
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Header + Skip + Full Stepper
        Column(modifier = Modifier.padding(horizontal = ZolieSpacing.xxl)) {
            Spacer(modifier = Modifier.height(ZolieSpacing.md))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.action_skip),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textSecondary,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(enabled = !isSaving, onClick = onDone)
                        .padding(horizontal = ZolieSpacing.md, vertical = ZolieSpacing.xs)
                )
            }
            Spacer(modifier = Modifier.height(ZolieSpacing.lg))
            OnboardingStepBar(currentStep = 2)
        }

        val bodyState = when {
            isLoading -> InterestsBodyState.LOADING
            loadError != null -> InterestsBodyState.ERROR
            else -> InterestsBodyState.READY
        }

        Crossfade(
            targetState = bodyState,
            animationSpec = tween(ZolieMotion.STANDARD_MS, easing = FastOutSlowInEasing),
            modifier = Modifier.weight(1f),
            label = "interestsBodyCrossfade"
        ) { state ->
            when (state) {
                InterestsBodyState.LOADING -> ZolieLoadingState(modifier = Modifier.fillMaxSize())
                InterestsBodyState.ERROR -> ZolieErrorState(
                    onRetry = ::loadInterests,
                    message = loadError.orEmpty(),
                    modifier = Modifier.fillMaxSize()
                )
                InterestsBodyState.READY -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = ZolieSpacing.xxl, vertical = ZolieSpacing.xl)
                    ) {
                        Text(
                            text = stringResource(R.string.interests_title),
                            style = MaterialTheme.typography.headlineLarge,
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(ZolieSpacing.sm))
                        Text(
                            text = stringResource(R.string.interests_subtitle),
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.textSecondary
                        )

                        Spacer(modifier = Modifier.height(ZolieSpacing.xxl))

                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(ZolieSpacing.md)
                        ) {
                            interests.forEach { interest ->
                                val isSelected = interest.id in selectedIds
                                val emoji = emojiForInterest(interest.nameEn)
                                val label = if (isKhmer) interest.nameKm else interest.nameEn
                                InterestChip(
                                    label = "$emoji $label",
                                    selected = isSelected,
                                    onClick = {
                                        saveError = null
                                        selectedIds = if (isSelected) {
                                            selectedIds - interest.id
                                        } else {
                                            selectedIds + interest.id
                                        }
                                    }
                                )
                            }
                        }

                        if (!saveError.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(ZolieSpacing.lg))
                            Text(
                                text = saveError.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.statusError
                            )
                        }
                    }
                }
            }
        }

        // Bottom Count & CTA Bar
        HorizontalDivider(color = colors.borderSubtle)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ZolieSpacing.xxl, vertical = ZolieSpacing.lg)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.interests_picked, selectedIds.size),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.brandPrimary
                )
                Text(
                    text = stringResource(R.string.interests_change_later),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textTertiary
                )
            }
            Spacer(modifier = Modifier.height(ZolieSpacing.md))
            ZolieButton(
                text = stringResource(R.string.interests_lets_go),
                onClick = ::submit,
                modifier = Modifier.fillMaxWidth(),
                style = ZolieButtonStyle.Primary,
                size = ZolieButtonSize.Pill,
                loading = isSaving,
                enabled = selectedIds.size >= 3 && !isLoading
            )
        }
    }
}

@Composable
private fun InterestChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = ZolieTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "interestChipScale"
    )
    val bgColor by animateColorAsState(
        targetValue = if (selected) colors.brandPrimary else colors.surfaceDefault,
        animationSpec = tween(ZolieMotion.FAST_MS),
        label = "interestChipBg"
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) colors.brandOnPrimary else colors.textPrimary,
        animationSpec = tween(ZolieMotion.FAST_MS),
        label = "interestChipText"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) colors.brandPrimary else colors.borderDefault,
        animationSpec = tween(ZolieMotion.FAST_MS),
        label = "interestChipBorder"
    )

    Text(
        text = label,
        style = MaterialTheme.typography.titleSmall,
        color = textColor,
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(bgColor)
            .border(1.dp, borderColor, CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick
            )
            .padding(horizontal = ZolieSpacing.lg, vertical = 10.dp)
    )
}

private fun emojiForInterest(nameEn: String): String = when (nameEn.lowercase()) {
    "music" -> "🎵"
    "travel" -> "✈️"
    "food" -> "🍜"
    "coffee" -> "☕"
    "movies" -> "🎬"
    "photography" -> "📷"
    "sports" -> "🏅"
    "football" -> "⚽"
    "fitness" -> "💪"
    "reading" -> "📚"
    "gaming" -> "🎮"
    "art" -> "🎨"
    "dancing" -> "💃"
    "cooking" -> "🍳"
    "technology" -> "💻"
    "fashion" -> "👗"
    "nature" -> "🌿"
    "pets" -> "🐶"
    "volunteering" -> "🤝"
    "business" -> "💼"
    else -> "✨"
}