package com.zolie.app.feature.feed

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieTextField
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.dto.CreateReportRequestDto
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.network.dto.ReactionCountDto
import com.zolie.app.core.network.dto.ReactorDto
import com.zolie.app.core.network.dto.ReportReasonValues
import com.zolie.app.core.network.dto.ReportTargetTypeValues
import com.zolie.app.core.network.dto.UpdatePostRequestDto
import com.zolie.app.core.network.dto.VisibilityValues
import com.zolie.app.core.network.safeApiCall
import com.zolie.app.core.ui.CursorPager
import com.zolie.app.core.ui.UiState
import kotlinx.coroutines.launch

private const val WEB_ORIGIN = "https://zolie.ditarector.tech"

fun postLink(postId: String): String = "$WEB_ORIGIN/post/$postId"

enum class PostSheetKind { MENU, EDIT, REPORT, REACTIONS, COMMENTS, DELETE, SHARE }

/** Connects post cards to [PostActions] and remembers which post sheet is open. */
@Stable
class PostUi(
    val env: FeedEnv,
    val actions: PostActions,
    private val context: Context,
    private val open: MutableState<String?>
) {
    val sheet: Pair<PostSheetKind, String>?
        get() = open.value?.let { PostSheetKind.valueOf(it.substringBefore(':')) to it.substringAfter(':') }

    fun show(kind: PostSheetKind, postId: String) {
        open.value = "$kind:$postId"
    }

    fun dismiss() {
        open.value = null
    }

    fun callbacks(post: PostDto, canOpen: Boolean = true, onComment: (() -> Unit)? = null) = PostCardCallbacks(
        onQuickReact = { env.member { actions.react(post.id) } },
        onReact = { emoji -> env.member { actions.react(post.id, emoji) } },
        onComment = onComment ?: { show(PostSheetKind.COMMENTS, post.id) },
        onViewAllComments = if (canOpen) ({ env.open(FeedRoute.Post(post.id, focusComments = true)) })
        else (onComment ?: { show(PostSheetKind.COMMENTS, post.id) }),
        onShare = { show(PostSheetKind.SHARE, post.id) },
        onSave = { env.member { actions.toggleSave(post.id) } },
        onVote = { option -> env.member { actions.vote(post.id, option) } },
        onMenu = { show(PostSheetKind.MENU, post.id) },
        onOpen = if (canOpen) ({ env.open(FeedRoute.Post(post.id)) }) else null,
        onAuthor = env.profileClick(post.author),
        onPlace = post.place?.let { place -> { env.open(FeedRoute.Place(place.id)) } },
        onReactors = if (env.isGuest) null else ({ show(PostSheetKind.REACTIONS, post.id) })
    )

    fun shareExternally(post: PostDto) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, context.getString(R.string.post_share_text, post.author.username, postLink(post.id)))
        }
        try {
            context.startActivity(Intent.createChooser(intent, null))
            if (!env.isGuest) actions.recordShare(post.id)
        } catch (_: ActivityNotFoundException) {
            actions.show(FeedMessage.Text(R.string.feed_no_app))
        }
    }

    fun copyLink(postId: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Zolie", postLink(postId)))
        actions.show(FeedMessage.Text(R.string.feed_link_copied))
    }
}

@Composable
fun rememberPostUi(env: FeedEnv, actions: PostActions): PostUi {
    val context = LocalContext.current
    val open = rememberSaveable { mutableStateOf<String?>(null) }
    return remember(env, actions, context, open) { PostUi(env, actions, context, open) }
}

@Composable
fun FeedPostCard(post: PostDto, ui: PostUi, modifier: Modifier = Modifier) {
    if (post.id in ui.actions.hiddenIds) {
        HiddenPostCard(onUndo = { ui.actions.setHidden(post.id, false) }, modifier = modifier)
    } else {
        PostCard(post = post, callbacks = ui.callbacks(post), modifier = modifier)
    }
}

/** The one place that draws whichever post sheet is open. */
@Composable
fun PostSheets(ui: PostUi, find: (String) -> PostDto?) {
    val (kind, postId) = ui.sheet ?: return
    val post = find(postId)
    if (post == null) {
        LaunchedEffect(postId) { ui.dismiss() }
        return
    }
    when (kind) {
        PostSheetKind.MENU -> PostMenuSheet(post, ui)
        PostSheetKind.SHARE -> ShareSheet(post, ui)
        PostSheetKind.EDIT -> EditPostSheet(post, ui)
        PostSheetKind.REPORT -> ReportSheet(ui.env, ReportTargetTypeValues.POST, postId, ui::dismiss)
        PostSheetKind.REACTIONS -> ReactionsSheet(postId, ui.env, ui::dismiss)
        PostSheetKind.COMMENTS -> PostCommentsSheet(
            postId = postId,
            me = ui.env.me,
            ownsPost = post.isMine,
            commentsEnabled = post.commentsEnabled,
            repository = ui.env.feed,
            realtime = ui.env.realtime,
            snackbar = ui.env.snackbar,
            env = ui.env,
            onRequireAuth = { ui.dismiss(); ui.env.onRequireAuth() },
            onDismiss = ui::dismiss
        )
        PostSheetKind.DELETE -> ConfirmDialog(
            title = stringResource(R.string.feed_delete_post_title),
            body = stringResource(R.string.feed_delete_post_body),
            confirmLabel = stringResource(R.string.feed_delete),
            onConfirm = { ui.actions.delete(postId) },
            onDismiss = ui::dismiss
        )
    }
}

@Composable
fun MenuRow(icon: ImageVector, label: String, danger: Boolean = false, onClick: () -> Unit) {
    val colors = ZolieTheme.colors
    val tint = if (danger) colors.statusError else colors.textPrimary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 52.dp)
            .padding(horizontal = ZolieSpacing.xl),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(ZolieSpacing.lg))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = tint)
    }
}

@Composable
private fun PostMenuSheet(post: PostDto, ui: PostUi) {
    FeedSheet(ui.env.snackbar, ui::dismiss) {
        if (post.isMine) {
            MenuRow(ZolieIcons.Edit, stringResource(R.string.feed_menu_edit)) { ui.show(PostSheetKind.EDIT, post.id) }
            MenuRow(
                Icons.Outlined.PushPin,
                stringResource(if (post.isPinned) R.string.feed_menu_unpin else R.string.feed_menu_pin)
            ) { ui.dismiss(); ui.actions.togglePin(post.id) }
        } else if (!ui.env.isGuest) {
            MenuRow(Icons.Outlined.VisibilityOff, stringResource(R.string.feed_menu_not_interested)) {
                ui.dismiss()
                ui.actions.setHidden(post.id, true)
            }
        }
        if (!ui.env.isGuest && post.likeCount > 0 && (!post.hideLikeCount || post.isMine)) {
            MenuRow(Icons.Outlined.EmojiEmotions, stringResource(R.string.feed_menu_reactions)) {
                ui.show(PostSheetKind.REACTIONS, post.id)
            }
        }
        MenuRow(ZolieIcons.Link, stringResource(R.string.feed_menu_copy_link)) { ui.dismiss(); ui.copyLink(post.id) }
        if (post.isMine) {
            MenuRow(Icons.Outlined.DeleteOutline, stringResource(R.string.feed_delete), danger = true) {
                ui.show(PostSheetKind.DELETE, post.id)
            }
        } else {
            MenuRow(Icons.Outlined.Flag, stringResource(R.string.feed_report), danger = true) {
                if (ui.env.isGuest) {
                    ui.dismiss()
                    ui.env.onRequireAuth()
                } else {
                    ui.show(PostSheetKind.REPORT, post.id)
                }
            }
        }
        Spacer(Modifier.height(ZolieSpacing.md))
    }
}

val VISIBILITY_LABELS = listOf(
    VisibilityValues.PUBLIC to R.string.feed_visibility_public,
    VisibilityValues.FOLLOWERS to R.string.feed_visibility_followers,
    VisibilityValues.CLOSE_FRIENDS to R.string.feed_visibility_close_friends,
    VisibilityValues.PRIVATE to R.string.feed_visibility_private
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VisibilityPicker(selected: String, enabled: Boolean, onSelect: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
        VISIBILITY_LABELS.forEach { (value, label) ->
            FeedChip(stringResource(label), selected == value, { onSelect(value) }, enabled = enabled)
        }
    }
}

@Composable
private fun EditPostSheet(post: PostDto, ui: PostUi) {
    var caption by rememberSaveable { mutableStateOf(post.caption.orEmpty()) }
    var visibility by rememberSaveable { mutableStateOf(post.visibility) }
    var comments by rememberSaveable { mutableStateOf(post.commentsEnabled) }
    var hideLikes by rememberSaveable { mutableStateOf(post.hideLikeCount) }
    var altTexts by rememberSaveable { mutableStateOf(post.media.map { it.altText.orEmpty() }) }
    var saving by remember { mutableStateOf(false) }
    val photos = post.media.filter { it.kind != "video" }
    val needsText = post.media.isEmpty() && post.sound == null

    FeedSheet(ui.env.snackbar, { if (!saving) ui.dismiss() }) {
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = ZolieSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(ZolieSpacing.md)
        ) {
            Text(
                stringResource(R.string.feed_menu_edit),
                style = MaterialTheme.typography.titleMedium,
                color = ZolieTheme.colors.textPrimary
            )
            ZolieTextField(
                value = caption,
                onValueChange = { caption = it.take(MAX_CAPTION) },
                placeholder = stringResource(R.string.composer_caption_hint),
                singleLine = false,
                maxLines = 8,
                enabled = !saving
            )
            photos.forEach { item ->
                val index = post.media.indexOf(item)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AsyncImage(
                        model = item.url,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(56.dp).clip(RoundedCornerShape(ZolieRadius.md))
                    )
                    Spacer(Modifier.width(ZolieSpacing.md))
                    ZolieTextField(
                        value = altTexts.getOrElse(index) { "" },
                        onValueChange = { value ->
                            altTexts = altTexts.toMutableList().also { it[index] = value.take(MAX_ALT_TEXT) }
                        },
                        placeholder = stringResource(R.string.feed_alt_hint),
                        singleLine = false,
                        enabled = !saving,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Column {
                FieldLabel(stringResource(R.string.feed_audience))
                VisibilityPicker(visibility, !saving) { visibility = it }
            }
            SwitchRow(stringResource(R.string.feed_allow_comments), comments, { comments = it }, enabled = !saving)
            SwitchRow(stringResource(R.string.feed_hide_likes), hideLikes, { hideLikes = it }, enabled = !saving)
        }
        ZolieButton(
            text = stringResource(R.string.action_save),
            loading = saving,
            enabled = !needsText || caption.isNotBlank(),
            onClick = {
                saving = true
                val changedAlt = photos.mapNotNull { item ->
                    val value = altTexts.getOrElse(post.media.indexOf(item)) { "" }.trim()
                    if (value != item.altText.orEmpty()) item.id to value else null
                }.toMap()
                ui.actions.edit(
                    post.id,
                    UpdatePostRequestDto(
                        caption = caption.trim(),
                        visibility = visibility,
                        commentsEnabled = comments,
                        hideLikeCount = hideLikes,
                        altTexts = changedAlt.ifEmpty { null }
                    )
                ) { ok ->
                    saving = false
                    if (ok) ui.dismiss()
                }
            },
            modifier = Modifier.fillMaxWidth().padding(ZolieSpacing.lg)
        )
    }
}

private val REPORT_REASONS = listOf(
    ReportReasonValues.SPAM to R.string.feed_report_spam,
    ReportReasonValues.HARASSMENT to R.string.feed_report_harassment,
    ReportReasonValues.HATE to R.string.feed_report_hate,
    ReportReasonValues.NUDITY to R.string.feed_report_nudity,
    ReportReasonValues.VIOLENCE to R.string.feed_report_violence,
    ReportReasonValues.SCAM to R.string.feed_report_scam,
    ReportReasonValues.FALSE_INFO to R.string.feed_report_false_info,
    ReportReasonValues.ILLEGAL_GOODS to R.string.feed_report_illegal_goods,
    ReportReasonValues.UNDERAGE to R.string.feed_report_underage,
    ReportReasonValues.OTHER to R.string.feed_report_other
)

private const val REPORT_DETAILS_MAX = 500

@Composable
fun ReportSheet(env: FeedEnv, targetType: String, targetId: String, onDismiss: () -> Unit) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var reason by rememberSaveable { mutableStateOf<String?>(null) }
    var details by rememberSaveable { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<AppError?>(null) }
    FeedSheet(env.snackbar, { if (!sending) onDismiss() }) {
        SheetTitle(stringResource(R.string.feed_report)) {
            Text(stringResource(R.string.feed_report_body), style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        }
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            REPORT_REASONS.forEach { (value, label) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(selected = reason == value, enabled = !sending, role = Role.RadioButton) { reason = value }
                        .heightIn(min = 48.dp)
                        .padding(horizontal = ZolieSpacing.lg),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = reason == value, onClick = null)
                    Spacer(Modifier.width(ZolieSpacing.md))
                    Text(stringResource(label), style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                }
            }
            ZolieTextField(
                value = details,
                onValueChange = { details = it.take(REPORT_DETAILS_MAX) },
                placeholder = stringResource(R.string.feed_report_details),
                singleLine = false,
                enabled = !sending,
                modifier = Modifier.padding(ZolieSpacing.lg)
            )
            error?.let { ErrorNote(it.feedMessage(context), Modifier.padding(horizontal = ZolieSpacing.lg)) }
        }
        ZolieButton(
            text = stringResource(R.string.feed_report_send),
            enabled = reason != null,
            loading = sending,
            modifier = Modifier.fillMaxWidth().padding(ZolieSpacing.lg),
            onClick = {
                val picked = reason
                if (picked != null) {
                    sending = true
                    error = null
                    scope.launch {
                        val request = CreateReportRequestDto(targetType, targetId, picked, details.trim().ifEmpty { null })
                        when (val result = safeApiCall(env.container.json) { env.container.reportsApi.createReport(request) }) {
                            is ApiResult.Success -> {
                                FeedSync.shared.show(FeedMessage.Text(R.string.feed_report_sent))
                                onDismiss()
                            }
                            is ApiResult.Failure -> error = result.error
                        }
                        sending = false
                    }
                }
            }
        )
    }
}

@Composable
private fun ReactionsSheet(postId: String, env: FeedEnv, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    var counts by remember { mutableStateOf<List<ReactionCountDto>>(emptyList()) }
    val pager = remember(filter) {
        val reaction = filter
        CursorPager<ReactorDto, String>(scope, key = { it.user.id }) { cursor ->
            when (val result = env.feed.listReactions(postId, reaction, cursor)) {
                is ApiResult.Success -> {
                    if (result.data.counts.isNotEmpty()) counts = result.data.counts
                    ApiResult.Success(CursorPageDto(result.data.items, result.data.nextCursor))
                }
                is ApiResult.Failure -> result
            }
        }.also { it.refresh() }
    }
    PagedSheet(
        title = stringResource(R.string.feed_menu_reactions),
        emptyText = stringResource(R.string.feed_reactions_empty),
        pager = pager,
        key = { it.user.id },
        snackbar = env.snackbar,
        onDismiss = onDismiss,
        header = {
            if (counts.size > 1) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = ZolieSpacing.lg),
                    horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)
                ) {
                    FeedChip(stringResource(R.string.feed_all), filter == null, { filter = null })
                    counts.forEach { item ->
                        FeedChip("${item.reaction} ${compactCount(item.count)}", filter == item.reaction, { filter = item.reaction })
                    }
                }
            }
        }
    ) { reactor ->
        PersonRow(reactor.user, onClick = env.profileClick(reactor.user)) {
            Text(reactor.reaction ?: DEFAULT_REACTION, fontSize = 22.sp)
        }
    }
}

/** A paged list of people or answers in a sheet, with its own loading, empty and error states. */
@Composable
fun <T : Any> PagedSheet(
    title: String,
    emptyText: String,
    pager: CursorPager<T, String>,
    key: (T) -> String,
    snackbar: SnackbarHostState?,
    onDismiss: () -> Unit,
    header: @Composable () -> Unit = {},
    row: @Composable (T) -> Unit
) {
    FeedSheet(snackbar, onDismiss) {
        SheetTitle(title)
        header()
        PagedColumn(pager, key, emptyText, Modifier.fillMaxWidth().heightIn(min = 240.dp, max = 520.dp), row)
    }
}

@Composable
fun <T : Any> PagedColumn(
    pager: CursorPager<T, String>,
    key: (T) -> String,
    emptyText: String,
    modifier: Modifier,
    row: @Composable (T) -> Unit
) {
    when (val state = pager.state) {
        UiState.Loading -> PersonRowsSkeleton()
        is UiState.Error -> InlineRetry(state.error, { pager.refresh() }, Modifier.padding(ZolieSpacing.lg))
        UiState.Empty -> Text(
            text = emptyText,
            style = MaterialTheme.typography.bodyMedium,
            color = ZolieTheme.colors.textSecondary,
            modifier = Modifier.padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.xxxl)
        )
        is UiState.Content -> {
            val listState = rememberLazyListState()
            LoadMoreEffect(listState, enabled = pager.loadMoreError == null, onLoadMore = pager::loadMore)
            LazyColumn(state = listState, modifier = modifier) {
                items(pager.items, key = key) { row(it) }
                item(key = "footer") {
                    val error = pager.loadMoreError
                    if (error != null) InlineRetry(error, pager::loadMore, Modifier.padding(horizontal = ZolieSpacing.lg))
                    else ListFooter(pager.isLoadingMore)
                }
            }
        }
    }
}
