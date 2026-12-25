package com.zolie.app.feature.sneh

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ZolieModalBottomSheet
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.dto.DatingCardDto
import com.zolie.app.core.network.dto.PromptAnswerDto
import com.zolie.app.core.preferences.AppLocale
import com.zolie.app.core.preferences.LocaleController

@Composable
internal fun isKhmerLocale(): Boolean = LocaleController.current() == AppLocale.KHMER

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SnehHeroPhoto(card: DatingCardDto, modifier: Modifier = Modifier) {
    val photos = card.photos
    var photoIndex by rememberSaveable(card.userId) { mutableIntStateOf(0) }
    val index = photoIndex.coerceIn(0, (photos.size - 1).coerceAtLeast(0))
    val nextLabel = stringResource(R.string.sneh_card_next_photo)
    val previousLabel = stringResource(R.string.sneh_card_previous_photo)
    val pager = if (photos.size > 1) {
        Modifier
            .pointerInput(card.userId, photos.size) {
                detectTapGestures { offset ->
                    val current = photoIndex.coerceIn(0, photos.lastIndex)
                    photoIndex = if (offset.x > size.width / 2f) {
                        (current + 1).coerceAtMost(photos.lastIndex)
                    } else {
                        (current - 1).coerceAtLeast(0)
                    }
                }
            }
            .semantics {
                customActions = listOf(
                    CustomAccessibilityAction(nextLabel) {
                        photoIndex = (index + 1).coerceAtMost(photos.lastIndex)
                        true
                    },
                    CustomAccessibilityAction(previousLabel) {
                        photoIndex = (index - 1).coerceAtLeast(0)
                        true
                    }
                )
            }
    } else {
        Modifier
    }

    Box(modifier = modifier.then(pager)) {
        SnehPhoto(
            url = photos.getOrNull(index)?.url,
            contentDescription = if (photos.isEmpty()) {
                stringResource(R.string.sneh_card_no_photo, card.displayName)
            } else {
                stringResource(R.string.sneh_card_photo, card.displayName, index + 1, photos.size)
            },
            modifier = Modifier.fillMaxSize(),
            iconSize = 72.dp
        )
        if (photos.size > 1) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = ZolieSpacing.md, vertical = ZolieSpacing.sm),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                photos.indices.forEach { position ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = if (position == index) 0.95f else 0.4f))
                    )
                }
            }
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(ZolieSpacing.md)
                .clip(RoundedCornerShape(ZolieRadius.lg))
                .background(Color.Black.copy(alpha = 0.62f))
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Text(
                text = card.nameAndAge(),
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = Color.White
            )
            val place = listOfNotNull(
                card.city?.takeIf { it.isNotBlank() },
                distanceBandKm(card.distanceBand)?.let { stringResource(R.string.sneh_card_distance, it) }
            ).joinToString(" · ")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (place.isNotEmpty()) HeroFact(ZolieIcons.LocationOn, place)
                card.occupation?.takeIf { it.isNotBlank() }?.let { HeroFact(Icons.Outlined.WorkOutline, it) }
            }
        }
    }
}

@Composable
private fun HeroFact(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.85f),
            modifier = Modifier.size(14.dp)
        )
        Spacer(modifier = Modifier.width(3.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.9f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun SnehCardDetails(
    card: DatingCardDto,
    modifier: Modifier = Modifier,
    onReplyToPrompt: ((PromptAnswerDto) -> Unit)? = null
) {
    val colors = ZolieTheme.colors
    val isKhmer = isKhmerLocale()
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(ZolieSpacing.md)) {
        val goal = goalLabelRes(card.lookingFor)?.let { stringResource(it) }
        val education = card.education?.takeIf { it.isNotBlank() }
        val bio = card.bio?.takeIf { it.isNotBlank() }
        if (bio != null || goal != null || education != null) {
            SnehPanel {
                if (bio != null) {
                    Text(text = bio, style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
                }
                if (goal != null) {
                    if (bio != null) Spacer(modifier = Modifier.height(ZolieSpacing.sm))
                    Text(
                        text = stringResource(R.string.sneh_card_looking_for, goal),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                }
                if (education != null) {
                    Spacer(modifier = Modifier.height(ZolieSpacing.sm))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.School,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = education, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                    }
                }
            }
        }
        card.promptAnswers.forEach { answer ->
            SnehPanel {
                Text(
                    text = answer.promptLabel(isKhmer),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.brandAccent
                )
                Spacer(modifier = Modifier.height(ZolieSpacing.xs))
                Text(text = answer.answer, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                if (onReplyToPrompt != null) {
                    Spacer(modifier = Modifier.height(ZolieSpacing.md))
                    Text(
                        text = stringResource(R.string.sneh_card_reply),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.brandAccent,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.brandAccentContainer)
                            .clickable { onReplyToPrompt(answer) }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }
        }
        if (card.sharedInterests.isNotEmpty()) {
            SnehPanel {
                Text(
                    text = stringResource(R.string.sneh_card_shared),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(ZolieSpacing.sm))
                SnehTagFlow(card.sharedInterests.map { it.label(isKhmer) }, highlighted = true)
            }
        }
        val sharedIds = card.sharedInterests.map { it.id }.toSet()
        val others = card.interests.filterNot { it.id in sharedIds }
        if (others.isNotEmpty()) {
            SnehPanel {
                Text(
                    text = stringResource(R.string.sneh_card_interests),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(ZolieSpacing.sm))
                SnehTagFlow(others.map { it.label(isKhmer) })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SnehCardSheet(
    card: DatingCardDto,
    onDismiss: () -> Unit,
    actions: (@Composable () -> Unit)? = null
) {
    val colors = ZolieTheme.colors
    ZolieModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (colors.isDark) colors.surfaceBackground else colors.surfaceContainerTint
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = ZolieSpacing.lg)
                .padding(bottom = ZolieSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(ZolieSpacing.md)
        ) {
            SnehHeroPhoto(
                card = card,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(360.dp)
                    .clip(RoundedCornerShape(ZolieRadius.xl))
            )
            SnehCardDetails(card = card)
            actions?.invoke()
        }
    }
}
