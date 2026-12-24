package com.zolie.app.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zolie.app.R
import com.zolie.app.core.demo.DemoContentStore
import com.zolie.app.core.designsystem.components.UserAvatarCircle
import com.zolie.app.core.designsystem.components.ZolieTextField
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.dto.CommentDto
import com.zolie.app.core.network.dto.MeDto
import com.zolie.app.core.network.resolveMessage
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommentsSheet(
    targetId: String,
    me: MeDto?,
    feedRepository: FeedRepository,
    // DEMO: replaced by Feed+Stories+Events
    demoStore: DemoContentStore,
    onRequireAuth: () -> Unit,
    onCommentAdded: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val demoState by demoStore.state.collectAsStateWithLifecycle()
    val isDemo = demoStore.isDemoId(targetId)

    var apiComments by remember(targetId) { mutableStateOf<List<CommentDto>>(emptyList()) }
    var isLoading by remember(targetId) { mutableStateOf(!isDemo) }
    var errorMessage by remember(targetId) { mutableStateOf<String?>(null) }
    var draft by rememberSaveable(targetId) { mutableStateOf("") }
    var isSending by rememberSaveable(targetId) { mutableStateOf(false) }

    LaunchedEffect(targetId) {
        if (!isDemo) {
            isLoading = true
            errorMessage = null
            when (val res = feedRepository.listComments(targetId)) {
                is ApiResult.Success -> apiComments = res.data.items
                is ApiResult.Failure -> errorMessage = res.error.resolveMessage(context)
            }
            isLoading = false
        }
    }

    val comments = if (isDemo) demoState.commentsByTarget[targetId].orEmpty() else apiComments

    fun sendComment() {
        val clean = draft.trim()
        if (clean.isEmpty() || isSending) return
        if (me == null) {
            onDismiss()
            onRequireAuth()
            return
        }
        if (isDemo) {
            demoStore.addDemoComment(targetId, me, clean)
            draft = ""
            onCommentAdded()
            return
        }
        scope.launch {
            isSending = true
            errorMessage = null
            when (val res = feedRepository.addComment(targetId, clean)) {
                is ApiResult.Success -> {
                    apiComments = apiComments + res.data
                    draft = ""
                    onCommentAdded()
                }
                is ApiResult.Failure -> errorMessage = res.error.resolveMessage(context)
            }
            isSending = false
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surfaceDefault
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = ZolieSpacing.lg)
        ) {
            Text(
                text = "${stringResource(R.string.comments_title)} (${comments.size})",
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                modifier = Modifier.padding(bottom = ZolieSpacing.md)
            )
            HorizontalDivider(color = colors.borderSubtle)

            if (isLoading) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = ZolieSpacing.xxl),
                    horizontalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.dp,
                        color = colors.brandPrimary
                    )
                }
            } else if (comments.isEmpty()) {
                Text(
                    text = stringResource(R.string.comments_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(vertical = ZolieSpacing.xxl)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(ZolieSpacing.md)
                ) {
                    item { Spacer(modifier = Modifier.height(ZolieSpacing.xs)) }
                    items(comments, key = { it.id }) { comment ->
                        val timeLabel = RelativeTimeFormatter.format(context, comment.createdAt)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top
                        ) {
                            UserAvatarCircle(
                                avatarUrl = comment.author.avatarUrl,
                                displayName = comment.author.displayName,
                                size = 32.dp
                            )
                            Spacer(modifier = Modifier.width(ZolieSpacing.md))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = comment.author.displayName,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = colors.textPrimary
                                    )
                                    if (timeLabel.isNotEmpty()) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = timeLabel,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textTertiary
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = comment.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textPrimary
                                )
                            }
                        }
                    }
                    item { Spacer(modifier = Modifier.height(ZolieSpacing.sm)) }
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.statusError,
                    modifier = Modifier.padding(vertical = ZolieSpacing.xs)
                )
            }

            HorizontalDivider(color = colors.borderSubtle)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surfaceDefault)
                    .padding(vertical = ZolieSpacing.md),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ZolieTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = stringResource(R.string.comments_hint),
                    modifier = Modifier.weight(1f),
                    enabled = !isSending
                )
                Spacer(modifier = Modifier.width(ZolieSpacing.sm))
                IconButton(
                    onClick = ::sendComment,
                    enabled = draft.isNotBlank() && !isSending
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
}