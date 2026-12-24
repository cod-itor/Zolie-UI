package com.zolie.app.feature.sneh

import com.zolie.app.core.ui.ZoliePullRefresh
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonSize
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.dto.ReceivedLikeDto
import com.zolie.app.core.ui.CursorPager
import com.zolie.app.core.ui.EmptySpec
import com.zolie.app.core.ui.ZolieStateContent
import com.zolie.app.feature.home.RelativeTimeFormatter

private enum class ReceivedTab {
    LIKES,
    INTROS
}

private const val TYPE_INTRO = "intro"

@Composable
internal fun SnehReceivedContent(
    viewModel: SnehViewModel,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var tab by rememberSaveable { mutableStateOf(ReceivedTab.LIKES) }
    var opened by remember { mutableStateOf<ReceivedLikeDto?>(null) }

    Column(modifier = modifier) {
        WeekCount(
            count = viewModel.likesCount,
            failed = viewModel.likesCountFailed,
            onRetry = viewModel::loadLikesCount
        )
        Row(
            modifier = Modifier.padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.sm),
            horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)
        ) {
            SnehChoiceChip(
                label = stringResource(R.string.sneh_received_tab_likes),
                selected = tab == ReceivedTab.LIKES,
                onClick = { tab = ReceivedTab.LIKES },
                singleChoice = true
            )
            SnehChoiceChip(
                label = stringResource(R.string.sneh_received_tab_intros),
                selected = tab == ReceivedTab.INTROS,
                onClick = { tab = ReceivedTab.INTROS },
                singleChoice = true
            )
        }
        when (tab) {
            ReceivedTab.LIKES -> ReceivedList(
                pager = viewModel.likes,
                empty = EmptySpec(
                    icon = Icons.Outlined.FavoriteBorder,
                    title = stringResource(R.string.sneh_received_likes_empty_title),
                    subtitle = stringResource(R.string.sneh_received_likes_empty_body),
                    actionLabel = stringResource(R.string.sneh_deck_check_again),
                    onAction = { viewModel.likes.refresh() }
                ),
                acceptLabel = stringResource(R.string.sneh_received_like_back),
                declineLabel = stringResource(R.string.sneh_deck_pass),
                onOpen = { opened = it },
                onAnswer = { item, accept -> viewModel.answer(item, accept) },
                onShowMessage = onShowMessage,
                modifier = Modifier.weight(1f)
            )
            ReceivedTab.INTROS -> ReceivedList(
                pager = viewModel.intros,
                empty = EmptySpec(
                    icon = Icons.Outlined.AutoAwesome,
                    title = stringResource(R.string.sneh_received_intros_empty_title),
                    subtitle = stringResource(R.string.sneh_received_intros_empty_body),
                    actionLabel = stringResource(R.string.sneh_deck_check_again),
                    onAction = { viewModel.intros.refresh() }
                ),
                acceptLabel = stringResource(R.string.sneh_received_accept),
                declineLabel = stringResource(R.string.sneh_received_decline),
                onOpen = { opened = it },
                onAnswer = { item, accept -> viewModel.answer(item, accept) },
                onShowMessage = onShowMessage,
                modifier = Modifier.weight(1f)
            )
        }
    }

    opened?.let { item ->
        SnehCardSheet(card = item.profile, onDismiss = { opened = null }) {
            AnswerButtons(
                acceptLabel = stringResource(R.string.sneh_received_like_back),
                declineLabel = stringResource(R.string.sneh_deck_pass),
                onAnswer = { accept ->
                    opened = null
                    viewModel.answer(item, accept)
                }
            )
        }
    }
}

@Composable
private fun WeekCount(count: Long?, failed: Boolean, onRetry: () -> Unit) {
    val colors = ZolieTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ZolieSpacing.lg),
        verticalAlignment = Alignment.CenterVertically
    ) {
        when {
            failed -> {
                Text(
                    text = stringResource(R.string.sneh_received_count_failed),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onRetry) {
                    Text(text = stringResource(R.string.action_retry), color = colors.brandPrimary)
                }
            }
            count != null -> Text(
                text = pluralStringResource(R.plurals.sneh_received_week_count, count.toInt(), count.toInt()),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReceivedList(
    pager: CursorPager<ReceivedLikeDto, String>,
    empty: EmptySpec,
    acceptLabel: String,
    declineLabel: String,
    onOpen: (ReceivedLikeDto) -> Unit,
    onAnswer: (ReceivedLikeDto, Boolean) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    SnehPagerEffects(pager, listState, onShowMessage)
    ZolieStateContent(
        state = pager.state,
        onRetry = { pager.refresh() },
        modifier = modifier,
        empty = empty,
        loading = { SnehListSkeleton(rowHeight = 132.dp) }
    ) { items ->
        ZoliePullRefresh(
            isRefreshing = pager.isRefreshing,
            failed = pager.refreshFailed,
            onRefresh = { pager.refresh(showLoading = false) },
            modifier = Modifier.fillMaxSize()
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = ZolieSpacing.lg,
                    end = ZolieSpacing.lg,
                    top = ZolieSpacing.xs,
                    bottom = SnehDockSpace
                ),
                verticalArrangement = Arrangement.spacedBy(ZolieSpacing.md)
            ) {
                items(items, key = { it.profile.userId }) { item ->
                    ReceivedRow(
                        item = item,
                        acceptLabel = acceptLabel,
                        declineLabel = declineLabel,
                        onOpen = { onOpen(item) },
                        onAnswer = { accept -> onAnswer(item, accept) },
                        modifier = Modifier.animateItem()
                    )
                }
                item(key = "footer") { SnehLoadMoreFooter(pager.isLoadingMore) }
            }
        }
    }
}

@Composable
private fun ReceivedRow(
    item: ReceivedLikeDto,
    acceptLabel: String,
    declineLabel: String,
    onOpen: () -> Unit,
    onAnswer: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    val isKhmer = isKhmerLocale()
    val card = item.profile
    val meta = listOfNotNull(
        card.occupation?.takeIf { it.isNotBlank() },
        card.city?.takeIf { it.isNotBlank() },
        RelativeTimeFormatter.format(context, item.createdAt).takeIf { it.isNotEmpty() }
    ).joinToString(" · ")

    SnehPanel(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(ZolieRadius.md))
                .clickable(onClickLabel = stringResource(R.string.sneh_received_open_profile), onClick = onOpen),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SnehPhoto(
                url = card.photos.firstOrNull()?.url,
                contentDescription = null,
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(ZolieRadius.md)),
                iconSize = 28.dp
            )
            Spacer(modifier = Modifier.width(ZolieSpacing.md))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = card.nameAndAge(),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (meta.isNotEmpty()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (item.type == TYPE_INTRO) {
                Spacer(modifier = Modifier.width(ZolieSpacing.sm))
                SnehTag(text = stringResource(R.string.sneh_received_intro_badge), highlighted = true)
            }
        }
        val message = item.introMessage?.takeIf { it.isNotBlank() }
        if (message != null) {
            Spacer(modifier = Modifier.height(ZolieSpacing.sm))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(ZolieRadius.md))
                    .background(colors.brandAccentContainer)
                    .padding(ZolieSpacing.md)
            ) {
                Column {
                    item.promptAnswer?.let {
                        Text(
                            text = stringResource(R.string.sneh_received_replied_to, it.promptLabel(isKhmer)),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                    }
                    Text(text = message, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                }
            }
        }
        Spacer(modifier = Modifier.height(ZolieSpacing.md))
        AnswerButtons(acceptLabel = acceptLabel, declineLabel = declineLabel, onAnswer = onAnswer)
    }
}

@Composable
private fun AnswerButtons(acceptLabel: String, declineLabel: String, onAnswer: (Boolean) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
        ZolieButton(
            text = declineLabel,
            onClick = { onAnswer(false) },
            style = ZolieButtonStyle.Tonal,
            size = ZolieButtonSize.Small,
            modifier = Modifier.weight(1f)
        )
        ZolieButton(
            text = acceptLabel,
            onClick = { onAnswer(true) },
            size = ZolieButtonSize.Small,
            modifier = Modifier.weight(1f)
        )
    }
}
