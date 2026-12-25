package com.zolie.app.feature.feed

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.UserAvatarCircle
import com.zolie.app.core.designsystem.components.ZolieDropdownMenu
import com.zolie.app.core.designsystem.components.ZolieTextField
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.dto.CommentDto
import com.zolie.app.core.network.dto.CommentSortValues
import com.zolie.app.core.network.dto.MeDto
import com.zolie.app.core.network.dto.ReportTargetTypeValues
import com.zolie.app.core.ui.ScopedViewModelOwner
import com.zolie.app.core.ui.UiState
import com.zolie.app.feature.home.FeedRepository
import com.zolie.app.feature.home.RelativeTimeFormatter
import kotlinx.coroutines.delay

/** Delete confirmation, report and the "held for review" switch for one list of comments. */
@Stable
class CommentsUi(
    val viewModel: CommentsViewModel,
    val me: MeDto?,
    val ownsPost: Boolean,
    val env: FeedEnv?,
    val onRequireAuth: () -> Unit
) {
    var deleting by mutableStateOf<CommentDto?>(null)
    var reporting by mutableStateOf<CommentDto?>(null)
    var showHidden by mutableStateOf(false)
    var composerRequests by mutableIntStateOf(0)
        private set

    fun requestComposer() {
        member { composerRequests++ }
    }

    /** Adds [text] to the draft from a quick-reply chip and opens the keyboard. */
    fun prefill(text: String) {
        member {
            viewModel.onDraftChange(viewModel.draft + text)
            composerRequests++
        }
    }

    fun member(action: () -> Unit) {
        if (me == null) onRequireAuth() else action()
    }
}

@Composable
fun CommentsDialogs(ui: CommentsUi) {
    ui.deleting?.let { comment ->
        ConfirmDialog(
            title = stringResource(R.string.feed_delete_comment_title),
            body = stringResource(R.string.feed_delete_comment_body),
            confirmLabel = stringResource(R.string.feed_delete),
            onConfirm = {
                if (comment.reviewStatus != null && ui.showHidden) ui.viewModel.deleteHidden(comment) else ui.viewModel.delete(comment)
            },
            onDismiss = { ui.deleting = null }
        )
    }
    val env = ui.env
    val reported = ui.reporting
    if (env != null && reported != null) {
        ReportSheet(env, ReportTargetTypeValues.COMMENT, reported.id) { ui.reporting = null }
    }
}

val QUICK_COMMENT_EMOJI = listOf("🔥", "😂", "😍", "👏", "🙏", "💜")

/** @param count shows a "Comments · N" heading when given. */
fun LazyListScope.commentItems(ui: CommentsUi, count: Int? = null, commentsEnabled: Boolean = true) {
    val vm = ui.viewModel
    item(key = "comments_bar") { CommentsBar(ui, count) }
    if (ui.showHidden && vm.hiddenPager.items.isNotEmpty()) {
        items(vm.hiddenPager.items, key = { "hidden:${it.id}" }) { comment ->
            HiddenCommentRow(comment, ui, Modifier.animateItem())
        }
        if (!vm.hiddenPager.endReached) {
            item(key = "hidden_more") {
                TextLink(stringResource(R.string.feed_load_more_comments), vm.hiddenPager.isLoadingMore) { vm.hiddenPager.loadMore() }
            }
        }
        return
    }
    when (val state = vm.pager.state) {
        UiState.Loading -> item(key = "comments_loading") { PersonRowsSkeleton(4) }
        is UiState.Error -> item(key = "comments_error") {
            InlineRetry(state.error, { vm.pager.refresh() }, Modifier.padding(horizontal = ZolieSpacing.lg))
        }
        UiState.Empty -> item(key = "comments_empty") { CommentsEmpty(ui, commentsEnabled) }
        is UiState.Content -> {
            items(vm.pager.items, key = { it.id }) { comment -> CommentThread(comment, ui, Modifier.animateItem()) }
            item(key = "comments_footer") {
                val error = vm.pager.loadMoreError
                if (error != null) InlineRetry(error, vm.pager::loadMore, Modifier.padding(horizontal = ZolieSpacing.lg))
                else ListFooter(vm.pager.isLoadingMore)
            }
        }
    }
}

@Composable
private fun CommentsEmpty(ui: CommentsUi, commentsEnabled: Boolean) {
    val colors = ZolieTheme.colors
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("💬", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(ZolieSpacing.sm))
        Text(
            text = stringResource(R.string.comments_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            textAlign = TextAlign.Center
        )
        if (commentsEnabled && ui.me != null) {
            Spacer(Modifier.height(ZolieSpacing.md))
            QuickEmojiRow(onPick = ui::prefill)
        }
    }
}

@Composable
private fun QuickEmojiRow(onPick: (String) -> Unit, modifier: Modifier = Modifier) {
    val colors = ZolieTheme.colors
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.xs)) {
        QUICK_COMMENT_EMOJI.forEach { emoji ->
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceContainer)
                    .clickable(role = Role.Button, onClickLabel = emoji) { onPick(emoji) },
                contentAlignment = Alignment.Center
            ) { Text(emoji, style = MaterialTheme.typography.titleMedium) }
        }
    }
}

@Composable
private fun CommentsBar(ui: CommentsUi, count: Int?) {
    val vm = ui.viewModel
    val hidden = vm.hiddenPager.items.size
    Column(Modifier.padding(horizontal = ZolieSpacing.lg).padding(top = if (count != null) ZolieSpacing.md else 0.dp)) {
        if (count != null) {
            Text(
                text = stringResource(R.string.comments_title_count, count),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = ZolieTheme.colors.textPrimary,
                modifier = Modifier.padding(bottom = ZolieSpacing.sm)
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
            FeedChip(
                stringResource(R.string.feed_sort_newest),
                vm.sort == CommentSortValues.NEWEST && !ui.showHidden,
                { ui.showHidden = false; vm.changeSort(CommentSortValues.NEWEST) }
            )
            FeedChip(
                stringResource(R.string.feed_sort_top),
                vm.sort == CommentSortValues.TOP && !ui.showHidden,
                { ui.showHidden = false; vm.changeSort(CommentSortValues.TOP) }
            )
            if (hidden > 0) {
                FeedChip(stringResource(R.string.feed_comments_review, hidden), ui.showHidden, { ui.showHidden = !ui.showHidden })
            }
        }
        val hiddenState = vm.hiddenPager.state
        if (ui.ownsPost && hiddenState is UiState.Error) InlineRetry(hiddenState.error, { vm.hiddenPager.refresh() })
    }
}

@Composable
private fun HiddenCommentRow(comment: CommentDto, ui: CommentsUi, modifier: Modifier) {
    val colors = ZolieTheme.colors
    Row(modifier.fillMaxWidth().padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.sm)) {
        UserAvatarCircle(avatarUrl = comment.author.avatarUrl, displayName = comment.author.displayName, size = 34.dp)
        Spacer(Modifier.width(ZolieSpacing.md))
        Column(Modifier.weight(1f)) {
            DisplayName(comment.author)
            Text(linkedText(comment.text), style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
            Row {
                TextButton(onClick = { ui.viewModel.approve(comment) }) {
                    Text(stringResource(R.string.feed_approve), color = colors.brandPrimary)
                }
                TextButton(onClick = { ui.deleting = comment }) {
                    Text(stringResource(R.string.feed_delete), color = colors.statusError)
                }
            }
        }
    }
}

@Composable
private fun CommentThread(comment: CommentDto, ui: CommentsUi, modifier: Modifier) {
    val vm = ui.viewModel
    val thread = vm.threads[comment.id]
    Column(modifier.fillMaxWidth()) {
        CommentRow(comment, ui)
        Column(Modifier.padding(start = 46.dp)) {
            thread?.items?.forEach { reply -> key(reply.id) { CommentRow(reply, ui) } }
            val shown = thread?.items?.size ?: 0
            val left = (comment.replyCount - shown).coerceAtLeast(0)
            when {
                thread?.error != null -> InlineRetry(thread.error, { vm.loadReplies(comment.id) }, Modifier.padding(horizontal = ZolieSpacing.lg))
                thread?.loading == true -> TextLink("", loading = true) {}
                thread == null && comment.replyCount > 0 -> TextLink(
                    pluralStringResource(R.plurals.feed_view_replies, comment.replyCount, comment.replyCount)
                ) { vm.loadReplies(comment.id) }
                thread != null && thread.nextCursor != null -> TextLink(
                    if (left > 0) pluralStringResource(R.plurals.feed_view_replies, left, left)
                    else stringResource(R.string.feed_load_more_comments)
                ) { vm.loadReplies(comment.id) }
                thread != null && shown > 0 -> TextLink(stringResource(R.string.feed_hide_replies)) { vm.collapseReplies(comment.id) }
            }
        }
    }
}

@Composable
private fun TextLink(label: String, loading: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(ZolieRadius.sm))
            .clickable(enabled = !loading, role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = ZolieSpacing.lg),
        contentAlignment = Alignment.CenterStart
    ) {
        if (loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = ZolieTheme.colors.brandPrimary)
        else Text(label, style = MaterialTheme.typography.labelLarge, color = ZolieTheme.colors.brandPrimary)
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun CommentRow(comment: CommentDto, ui: CommentsUi) {
    val colors = ZolieTheme.colors
    val vm = ui.viewModel
    val time = RelativeTimeFormatter.format(LocalContext.current, comment.createdAt)
    var menuOpen by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val hasMenu = commentHasMenu(comment, ui)
    val flash = remember { Animatable(0f) }
    val highlighted = comment.id == vm.focusedId
    LaunchedEffect(highlighted) {
        if (!highlighted) return@LaunchedEffect
        flash.snapTo(0.9f)
        delay(700)
        flash.animateTo(0f, tween(900))
        vm.consumeFocus()
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.brandPrimaryContainer.copy(alpha = flash.value))
            .then(
                if (hasMenu && !comment.isSending) {
                    Modifier.combinedClickable(
                        onClick = {},
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            menuOpen = true
                        }
                    )
                } else {
                    Modifier
                }
            )
            .alpha(if (comment.isSending) 0.55f else 1f)
            .padding(start = ZolieSpacing.lg, end = ZolieSpacing.xs, top = ZolieSpacing.sm)
    ) {
        UserAvatarCircle(
            avatarUrl = comment.author.avatarUrl,
            displayName = comment.author.displayName,
            size = if (comment.parentId == null) 36.dp else 28.dp
        )
        Spacer(Modifier.width(ZolieSpacing.md))
        Column(Modifier.weight(1f)) {
            if (comment.isPinned) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.PushPin, null, tint = colors.brandPrimary, modifier = Modifier.size(12.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.feed_pinned), style = MaterialTheme.typography.labelSmall, color = colors.brandPrimary)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                DisplayName(comment.author, Modifier.weight(1f, fill = false))
                if (comment.isAuthor) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.feed_author),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.brandPrimary,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.brandPrimaryContainer)
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
            Text(linkedText(comment.text), style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (comment.isSending) stringResource(R.string.feed_sending)
                    else listOfNotNull(time, if (comment.edited) stringResource(R.string.feed_edited) else null).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                if (!comment.isSending) {
                    TextButton(onClick = { ui.member { vm.startReply(comment) } }) {
                        Text(stringResource(R.string.feed_reply), style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                    }
                    CommentMenu(comment, ui, menuOpen) { menuOpen = it }
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val likeLabel = stringResource(if (comment.likedByMe) R.string.feed_a11y_unlike_comment else R.string.feed_a11y_like_comment)
            IconButton(onClick = { ui.member { vm.toggleLike(comment) } }, enabled = !comment.isSending) {
                Icon(
                    imageVector = if (comment.likedByMe) ZolieIcons.FavoriteFilled else ZolieIcons.Favorite,
                    contentDescription = likeLabel,
                    tint = if (comment.likedByMe) colors.brandAccent else colors.iconInactive,
                    modifier = Modifier.size(18.dp)
                )
            }
            if (comment.likeCount > 0) {
                Text(compactCount(comment.likeCount.toLong()), style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
            }
        }
    }
}

@Composable
private fun commentHasMenu(comment: CommentDto, ui: CommentsUi): Boolean {
    val canPin = ui.ownsPost && comment.parentId == null
    val canDelete = comment.isMine || ui.ownsPost
    val canReport = !comment.isMine && ui.me != null && ui.env != null
    return canPin || canDelete || canReport || comment.isMine
}

@Composable
private fun CommentMenu(comment: CommentDto, ui: CommentsUi, open: Boolean, onOpenChange: (Boolean) -> Unit) {
    val colors = ZolieTheme.colors
    val canPin = ui.ownsPost && comment.parentId == null
    val canDelete = comment.isMine || ui.ownsPost
    val canReport = !comment.isMine && ui.me != null && ui.env != null
    if (!commentHasMenu(comment, ui)) return
    @Composable
    fun entry(label: Int, danger: Boolean = false, action: () -> Unit) = DropdownMenuItem(
        text = { Text(stringResource(label), color = if (danger) colors.statusError else colors.textPrimary) },
        onClick = { onOpenChange(false); action() }
    )
    Box {
        IconButton(onClick = { onOpenChange(true) }) {
            Icon(
                ZolieIcons.MoreHoriz,
                contentDescription = stringResource(R.string.feed_a11y_more),
                tint = colors.iconInactive,
                modifier = Modifier.size(18.dp)
            )
        }
        ZolieDropdownMenu(expanded = open, onDismissRequest = { onOpenChange(false) }, containerColor = colors.surfaceDefault) {
            if (comment.isMine) entry(R.string.feed_edit) { ui.viewModel.startEdit(comment) }
            if (canPin) {
                entry(if (comment.isPinned) R.string.feed_unpin_comment else R.string.feed_pin_comment) { ui.viewModel.togglePin(comment) }
            }
            if (canReport) entry(R.string.feed_report) { ui.reporting = comment }
            if (canDelete) entry(R.string.feed_delete, danger = true) { ui.deleting = comment }
        }
    }
}

@Composable
fun CommentComposer(
    ui: CommentsUi,
    modifier: Modifier = Modifier,
    requestFocus: Boolean = false,
    placeholder: String? = null,
    onSent: () -> Unit = {}
) {
    val colors = ZolieTheme.colors
    val vm = ui.viewModel
    Column(modifier.fillMaxWidth().background(colors.surfaceDefault)) {
        HorizontalDivider(color = colors.borderSubtle)
        if (ui.me == null) {
            TextButton(onClick = ui.onRequireAuth, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Text(stringResource(R.string.feed_comment_sign_in), color = colors.brandPrimary)
            }
            return@Column
        }
        val focus = remember { FocusRequester() }
        val editing = vm.editing
        val replyTo = vm.replyTo
        var focused by remember { mutableStateOf(false) }
        LaunchedEffect(editing?.id, replyTo?.id, requestFocus, ui.composerRequests) {
            if (editing != null || replyTo != null || requestFocus || ui.composerRequests > 0) focus.requestFocus()
        }
        AnimatedVisibility(visible = focused && editing == null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            QuickEmojiRow(
                onPick = { vm.onDraftChange(vm.draft + it) },
                modifier = Modifier.padding(start = ZolieSpacing.lg, end = ZolieSpacing.lg, top = ZolieSpacing.sm)
            )
        }
        AnimatedVisibility(
            visible = editing != null || replyTo != null,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Row(Modifier.padding(start = ZolieSpacing.lg), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (replyTo != null) stringResource(R.string.feed_replying_to, replyTo.author.username)
                    else stringResource(R.string.feed_editing_comment),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = vm::cancelMode) {
                    Icon(ZolieIcons.Close, stringResource(R.string.action_cancel), tint = colors.iconInactive, modifier = Modifier.size(18.dp))
                }
            }
        }
        Row(
            Modifier.padding(horizontal = ZolieSpacing.md, vertical = ZolieSpacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            UserAvatarCircle(avatarUrl = ui.me.avatarUrl, displayName = ui.me.displayName, size = 32.dp)
            Spacer(Modifier.width(ZolieSpacing.sm))
            ZolieTextField(
                value = vm.draft,
                onValueChange = vm::onDraftChange,
                placeholder = placeholder ?: stringResource(R.string.comments_hint),
                singleLine = false,
                maxLines = 4,
                enabled = !vm.isSavingEdit,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.weight(1f).focusRequester(focus).onFocusChanged { focused = it.isFocused }
            )
            val canSend = vm.draft.isNotBlank() && !vm.isSavingEdit
            val sendLabel = stringResource(R.string.comments_send)
            IconButton(
                onClick = {
                    val isNew = vm.editing == null
                    vm.submit()
                    if (isNew) onSent()
                },
                enabled = canSend,
                modifier = Modifier.semantics { contentDescription = sendLabel }
            ) {
                if (vm.isSavingEdit) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = colors.brandPrimary)
                } else {
                    Icon(
                        Icons.AutoMirrored.Rounded.Send,
                        contentDescription = null,
                        tint = if (canSend) colors.brandPrimary else colors.textTertiary
                    )
                }
            }
        }
    }
}

@Composable
fun PostCommentsSheet(
    postId: String,
    me: MeDto?,
    ownsPost: Boolean,
    commentsEnabled: Boolean,
    repository: FeedRepository,
    realtime: FeedRealtime,
    snackbar: SnackbarHostState?,
    env: FeedEnv?,
    onRequireAuth: () -> Unit,
    onSent: () -> Unit = {},
    onDismiss: () -> Unit
) {
    ScopedViewModelOwner {
        val vm = viewModel(key = "comments:$postId") { CommentsViewModel(postId, me, ownsPost, repository, realtime) }
        val ui = remember(vm, me, env) { CommentsUi(vm, me, ownsPost, env, onRequireAuth) }
        val listState = rememberLazyListState()
        LoadMoreEffect(listState, enabled = vm.pager.loadMoreError == null, onLoadMore = vm.pager::loadMore)
        FeedSheet(snackbar, onDismiss) {
            SheetTitle(stringResource(R.string.comments_title))
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(min = 260.dp)
            ) { commentItems(ui) }
            if (commentsEnabled) CommentComposer(ui, onSent = onSent) else CommentsOff()
        }
        CommentsDialogs(ui)
    }
}

@Composable
fun CommentsOff(modifier: Modifier = Modifier) {
    Text(
        text = stringResource(R.string.feed_comments_off),
        style = MaterialTheme.typography.bodyMedium,
        color = ZolieTheme.colors.textSecondary,
        modifier = modifier.padding(ZolieSpacing.lg)
    )
}
