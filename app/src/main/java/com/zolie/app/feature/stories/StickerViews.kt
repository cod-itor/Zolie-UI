package com.zolie.app.feature.stories

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zolie.app.R
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.network.dto.StickerDto
import com.zolie.app.core.network.dto.StickerOptionDto
import com.zolie.app.core.network.dto.StickerTypeValues
import com.zolie.app.feature.feed.FeedMessage
import com.zolie.app.feature.feed.FeedSync
import com.zolie.app.feature.feed.isoUtc
import com.zolie.app.feature.feed.rememberNow
import kotlin.math.roundToInt

private val Ink = Color(0xFF1C1430)
private val InkSoft = Color(0xFF5B5470)
private val Brand = Color(0xFF7B2FF2)
private val Right = Color(0xFF15803D)
private val Wrong = Color(0xFFDC2626)

/** Centres a sticker on ([x], [y]) (0..1) and keeps it inside the story. Needs to fill its parent. */
fun Modifier.stickerPosition(x: Float, y: Float): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    layout(constraints.maxWidth, constraints.maxHeight) {
        val left = (constraints.maxWidth * x - placeable.width / 2f).roundToInt()
        val top = (constraints.maxHeight * y - placeable.height / 2f).roundToInt()
        placeable.place(
            left.coerceIn(0, (constraints.maxWidth - placeable.width).coerceAtLeast(0)),
            top.coerceIn(0, (constraints.maxHeight - placeable.height).coerceAtLeast(0))
        )
    }
}

fun StickerDraft.toPreview(nowMillis: Long): StickerDto = StickerDto(
    id = type,
    type = type,
    prompt = prompt.ifBlank { null },
    emoji = emoji,
    endsAt = isoUtc(nowMillis + countdownHours * 3_600_000L),
    x = x,
    y = y,
    options = options.filter { it.isNotBlank() }.mapIndexed { index, text -> StickerOptionDto(index, text) },
    url = normalizedUrl
)

class StickerCallbacks(
    val onVote: (Int) -> Unit = {},
    val onSlide: (Int) -> Unit = {},
    val onAsk: () -> Unit = {},
    val onReminder: () -> Unit = {},
    val onMention: (() -> Unit)? = null,
    /** Set on own stories: opens the answers. */
    val onSeeAnswers: (() -> Unit)? = null
)

@Composable
fun StickerCard(sticker: StickerDto, interactive: Boolean, callbacks: StickerCallbacks) {
    val answers = callbacks.onSeeAnswers
    Column(
        modifier = Modifier
            .widthIn(max = 260.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.95f))
            .then(
                if (answers != null) Modifier.clickable(
                    onClickLabel = stringResource(R.string.feed_story_see_answers),
                    role = Role.Button,
                    onClick = answers
                ) else Modifier
            )
            .padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)
    ) {
        if (!sticker.prompt.isNullOrBlank() && sticker.type != StickerTypeValues.LINK) {
            Text(
                text = sticker.prompt,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = Ink,
                textAlign = TextAlign.Center
            )
        }
        when (sticker.type) {
            StickerTypeValues.POLL, StickerTypeValues.QUIZ -> ChoiceSticker(sticker, interactive, callbacks.onVote)
            StickerTypeValues.EMOJI_SLIDER -> SliderSticker(sticker, interactive, callbacks.onSlide)
            StickerTypeValues.QUESTION -> StickerButton(
                label = stringResource(if (sticker.answered) R.string.feed_sticker_answered else R.string.feed_sticker_answer),
                enabled = interactive && !sticker.answered,
                onClick = callbacks.onAsk
            )
            StickerTypeValues.COUNTDOWN -> CountdownSticker(sticker, interactive, callbacks.onReminder)
            StickerTypeValues.LINK -> LinkSticker(sticker, interactive || answers != null)
            StickerTypeValues.MENTION -> {
                val mention = callbacks.onMention
                Text(
                    text = "@${sticker.mentionedUser?.username.orEmpty()}",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = Brand,
                    modifier = if (mention != null) Modifier.clickable(onClick = mention) else Modifier
                )
            }
        }
        if (answers != null && (sticker.responseCount ?: 0) > 0) {
            Text(
                text = pluralStringResource(R.plurals.feed_story_answer_count, sticker.responseCount ?: 0, sticker.responseCount ?: 0),
                style = MaterialTheme.typography.labelSmall,
                color = InkSoft
            )
        }
    }
}

@Composable
private fun StickerButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(if (enabled) Brand else Color(0xFFECE8F6))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = ZolieSpacing.lg),
        contentAlignment = Alignment.Center
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = if (enabled) Color.White else InkSoft, textAlign = TextAlign.Center)
    }
}

@Composable
private fun ChoiceSticker(sticker: StickerDto, interactive: Boolean, onVote: (Int) -> Unit) {
    val canVote = interactive && sticker.myOption == null && !sticker.answered
    val isQuiz = sticker.type == StickerTypeValues.QUIZ
    sticker.options.forEach { option ->
        val mine = option.index == sticker.myOption
        val fraction by animateFloatAsState((option.percent ?: 0) / 100f, label = "stickerBar")
        val accent = when {
            isQuiz && sticker.correctOption == option.index -> Right
            isQuiz && mine && sticker.correctOption != null -> Wrong
            mine -> Brand
            else -> null
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFFF1EDFA))
                .drawBehind { drawRect((accent ?: Brand).copy(alpha = 0.18f), size = Size(size.width * fraction, size.height)) }
                .border(1.5.dp, accent ?: Color.Transparent, RoundedCornerShape(12.dp))
                .clickable(enabled = canVote, role = Role.Button) { onVote(option.index) }
                .heightIn(min = 48.dp)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(option.text, style = MaterialTheme.typography.bodyMedium, color = Ink, modifier = Modifier.weight(1f))
            if (accent == Right) Icon(Icons.Rounded.CheckCircle, stringResource(R.string.feed_sticker_correct), tint = Right, modifier = Modifier.size(18.dp))
            option.percent?.let { Text(" $it%", style = MaterialTheme.typography.labelMedium, color = Ink) }
        }
    }
    val isCorrect = sticker.isCorrect
    if (isQuiz && isCorrect != null) {
        Text(
            text = stringResource(if (isCorrect) R.string.feed_quiz_right else R.string.feed_quiz_wrong),
            style = MaterialTheme.typography.labelMedium,
            color = if (isCorrect) Right else Wrong
        )
    }
}

@Composable
private fun SliderSticker(sticker: StickerDto, interactive: Boolean, onSlide: (Int) -> Unit) {
    var value by remember(sticker.id) { mutableFloatStateOf(50f) }
    val label = stringResource(R.string.feed_a11y_slider)
    Text(sticker.emoji ?: "😍", fontSize = (24 + value / 5).sp)
    Slider(
        value = value,
        onValueChange = { value = it },
        onValueChangeFinished = { onSlide(value.roundToInt()) },
        valueRange = 0f..100f,
        enabled = interactive && !sticker.answered,
        colors = SliderDefaults.colors(thumbColor = Brand, activeTrackColor = Brand, inactiveTrackColor = Color(0xFFE2DBF5)),
        modifier = Modifier.width(210.dp).semantics { contentDescription = label }
    )
    if (sticker.answered) {
        Text(stringResource(R.string.feed_sticker_answered), style = MaterialTheme.typography.labelMedium, color = InkSoft)
    }
}

@Composable
private fun CountdownSticker(sticker: StickerDto, interactive: Boolean, onReminder: () -> Unit) {
    val parts = countdownParts(sticker.endsAt, rememberNow(1_000L))
    if (parts.ended) {
        Text(stringResource(R.string.feed_countdown_ended), style = MaterialTheme.typography.titleMedium, color = Ink)
        return
    }
    Text(
        text = "%02d : %02d : %02d".format(parts.hours, parts.minutes, parts.seconds),
        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
        color = Ink
    )
    if (interactive) {
        StickerButton(
            label = stringResource(if (sticker.reminderSet) R.string.feed_reminder_on else R.string.feed_reminder_set),
            enabled = true,
            onClick = onReminder
        )
    }
}

@Composable
private fun LinkSticker(sticker: StickerDto, enabled: Boolean) {
    val context = LocalContext.current
    val url = sticker.url.orEmpty()
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .clickable(enabled = enabled && StickerDraft.isHttpUrl(url), role = Role.Button) {
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                } catch (_: ActivityNotFoundException) {
                    FeedSync.shared.show(FeedMessage.Text(R.string.feed_no_app))
                }
            }
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(ZolieIcons.Link, contentDescription = null, tint = Brand, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Column {
            val host = Uri.parse(url).host.orEmpty().removePrefix("www.")
            Text(
                text = sticker.prompt?.takeIf { it.isNotBlank() } ?: host,
                style = MaterialTheme.typography.titleSmall,
                color = Brand,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!sticker.prompt.isNullOrBlank()) Text(host, style = MaterialTheme.typography.labelSmall, color = InkSoft, maxLines = 1)
        }
    }
}
