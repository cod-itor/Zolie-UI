package com.zolie.app.feature.sneh

import com.zolie.app.core.ui.ZoliePullRefresh
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.HeartBroken
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zolie.app.R
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.dto.DatingMatchDto
import com.zolie.app.core.ui.EmptySpec
import com.zolie.app.core.ui.ZolieStateContent
import com.zolie.app.feature.home.RelativeTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SnehMatchesContent(
    viewModel: SnehViewModel,
    onOpenChat: (String?) -> Unit,
    onOpenPicks: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val pager = viewModel.matches
    val listState = rememberLazyListState()
    var opened by remember { mutableStateOf<DatingMatchDto?>(null) }
    var confirming by remember { mutableStateOf<DatingMatchDto?>(null) }

    SnehPagerEffects(pager, listState, onShowMessage)
    ZolieStateContent(
        state = pager.state,
        onRetry = { pager.refresh() },
        modifier = modifier,
        empty = EmptySpec(
            icon = Icons.Outlined.FavoriteBorder,
            title = stringResource(R.string.sneh_matches_none_title),
            subtitle = stringResource(R.string.sneh_matches_none_body),
            actionLabel = stringResource(R.string.sneh_matches_see_picks),
            onAction = onOpenPicks
        ),
        loading = { SnehListSkeleton() }
    ) { matches ->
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
                    top = ZolieSpacing.sm,
                    bottom = SnehDockSpace
                ),
                verticalArrangement = Arrangement.spacedBy(ZolieSpacing.md)
            ) {
                items(matches, key = { it.id }) { match ->
                    MatchRow(
                        match = match,
                        onOpenChat = { onOpenChat(match.conversationId) },
                        onOpenProfile = { opened = match },
                        onUnmatch = { confirming = match },
                        modifier = Modifier.animateItem()
                    )
                }
                item(key = "footer") { SnehLoadMoreFooter(pager.isLoadingMore) }
                item(key = "safety") { SafetyTip() }
            }
        }
    }

    opened?.let { match -> SnehCardSheet(card = match.profile, onDismiss = { opened = null }) }

    confirming?.let { match ->
        UnmatchDialog(
            name = match.profile.displayName,
            onConfirm = {
                confirming = null
                viewModel.unmatch(match)
            },
            onDismiss = { confirming = null }
        )
    }
}

@Composable
private fun MatchRow(
    match: DatingMatchDto,
    onOpenChat: () -> Unit,
    onOpenProfile: () -> Unit,
    onUnmatch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    val isKhmer = isKhmerLocale()
    val card = match.profile
    var menuOpen by remember { mutableStateOf(false) }
    val matchedAt = RelativeTimeFormatter.format(context, match.createdAt)
    val shared = card.sharedInterests.joinToString(", ") { it.label(isKhmer) }

    SnehPanel(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(ZolieRadius.md))
                    .clickable(
                        onClickLabel = stringResource(R.string.sneh_matches_chat_with, card.displayName),
                        onClick = onOpenChat
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SnehPhoto(
                    url = card.photos.firstOrNull()?.url,
                    contentDescription = null,
                    modifier = Modifier
                        .size(60.dp)
                        .border(2.dp, colors.brandAccent, CircleShape)
                        .padding(4.dp)
                        .clip(CircleShape),
                    iconSize = 26.dp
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
                    if (matchedAt.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.sneh_matches_matched, matchedAt),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                    if (shared.isNotEmpty()) {
                        Text(
                            text = shared,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.brandAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Outlined.ChatBubbleOutline,
                    contentDescription = null,
                    tint = colors.brandPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(
                        imageVector = Icons.Outlined.MoreVert,
                        contentDescription = stringResource(R.string.sneh_matches_more, card.displayName),
                        tint = colors.iconInactive
                    )
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    containerColor = colors.surfaceDefault
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.sneh_received_open_profile), color = colors.textPrimary) },
                        leadingIcon = { Icon(Icons.Outlined.Person, contentDescription = null, tint = colors.iconDefault) },
                        onClick = {
                            menuOpen = false
                            onOpenProfile()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.sneh_matches_unmatch), color = colors.statusError) },
                        leadingIcon = { Icon(Icons.Outlined.HeartBroken, contentDescription = null, tint = colors.statusError) },
                        onClick = {
                            menuOpen = false
                            onUnmatch()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun UnmatchDialog(name: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val colors = ZolieTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceDefault,
        title = {
            Text(
                text = stringResource(R.string.sneh_matches_unmatch_title, name),
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary
            )
        },
        text = {
            Text(
                text = stringResource(R.string.sneh_matches_unmatch_body),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(text = stringResource(R.string.sneh_matches_unmatch), color = colors.statusError)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.sneh_matches_keep), color = colors.textPrimary)
            }
        }
    )
}

@Composable
private fun SafetyTip() {
    val colors = ZolieTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(ZolieSpacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Outlined.Shield,
            contentDescription = null,
            tint = colors.brandPrimary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(ZolieSpacing.sm))
        Text(
            text = stringResource(R.string.sneh_matches_safety),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
    }
}
