package com.zolie.app.feature.home

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zolie.app.R
import com.zolie.app.core.demo.DemoContentStore
import com.zolie.app.core.designsystem.components.ZolieTextField
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.dto.MeDto
import com.zolie.app.feature.feed.FeedRealtime
import com.zolie.app.feature.feed.FeedSheet
import com.zolie.app.feature.feed.PersonRow
import com.zolie.app.feature.feed.PostCommentsSheet
import com.zolie.app.feature.feed.SheetTitle

/** Comments for screens that keep their own post list (profile and clips). Demo clips keep a simple local list. */
@Composable
fun CommentsSheet(
    targetId: String,
    me: MeDto?,
    feedRepository: FeedRepository,
    // DEMO: replaced by People+Clips+Explore (demo clips are the only demo targets left)
    demoStore: DemoContentStore,
    onRequireAuth: () -> Unit,
    onCommentAdded: () -> Unit,
    onDismiss: () -> Unit
) {
    if (demoStore.isDemoId(targetId)) {
        DemoCommentsSheet(targetId, me, demoStore, onRequireAuth, onCommentAdded, onDismiss)
    } else {
        PostCommentsSheet(
            postId = targetId,
            me = me,
            ownsPost = false,
            commentsEnabled = true,
            repository = feedRepository,
            realtime = FeedRealtime.None,
            snackbar = null,
            env = null,
            onRequireAuth = { onDismiss(); onRequireAuth() },
            onSent = onCommentAdded,
            onDismiss = onDismiss
        )
    }
}

@Composable
private fun DemoCommentsSheet(
    targetId: String,
    me: MeDto?,
    demoStore: DemoContentStore,
    onRequireAuth: () -> Unit,
    onCommentAdded: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = ZolieTheme.colors
    val demoState by demoStore.state.collectAsStateWithLifecycle()
    var draft by rememberSaveable(targetId) { mutableStateOf("") }
    val comments = demoState.commentsByTarget[targetId].orEmpty()
    FeedSheet(snackbar = null, onDismiss = onDismiss) {
        SheetTitle(stringResource(R.string.comments_title))
        if (comments.isEmpty()) {
            Text(
                text = stringResource(R.string.comments_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
                modifier = Modifier.padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.xxl)
            )
        }
        LazyColumn(Modifier.weight(1f, fill = false)) {
            items(comments, key = { it.id }) { comment -> PersonRow(comment.author, subtitle = comment.text) }
        }
        Row(Modifier.padding(ZolieSpacing.md), verticalAlignment = Alignment.CenterVertically) {
            ZolieTextField(
                value = draft,
                onValueChange = { draft = it },
                placeholder = stringResource(R.string.comments_hint),
                modifier = Modifier.weight(1f)
            )
            IconButton(
                enabled = draft.isNotBlank(),
                onClick = {
                    if (me == null) {
                        onDismiss()
                        onRequireAuth()
                    } else {
                        demoStore.addDemoComment(targetId, me, draft.trim())
                        draft = ""
                        onCommentAdded()
                    }
                }
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = stringResource(R.string.comments_send),
                    tint = if (draft.isNotBlank()) colors.brandPrimary else colors.textTertiary
                )
            }
        }
    }
}
