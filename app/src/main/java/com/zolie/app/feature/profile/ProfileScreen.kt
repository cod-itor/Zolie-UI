package com.zolie.app.feature.profile

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.zolie.app.R
import com.zolie.app.core.auth.AuthRepository
import com.zolie.app.core.auth.SessionManager
import com.zolie.app.core.demo.DemoContentStore
import com.zolie.app.core.designsystem.components.DeletionPendingCard
import com.zolie.app.core.designsystem.components.UserAvatarCircle
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonSize
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.components.ZolieEmptyState
import com.zolie.app.core.designsystem.theme.KantumruyProFontFamily
import com.zolie.app.core.designsystem.theme.Purple200
import com.zolie.app.core.designsystem.theme.Purple900
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.dto.MeDto
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.network.resolveMessage
import com.zolie.app.core.preferences.AppLocale
import com.zolie.app.core.preferences.LocaleController
import com.zolie.app.feature.home.CommentsSheet
import com.zolie.app.feature.home.FeedRepository
import com.zolie.app.feature.home.HomePostCard
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    me: MeDto?,
    authRepository: AuthRepository,
    feedRepository: FeedRepository,
    // DEMO: replaced by People+Clips+Explore
    demoStore: DemoContentStore,
    sessionManager: SessionManager,
    postsRefreshKey: Int,
    onRequireAuth: () -> Unit,
    onEditProfile: () -> Unit,
    onOpenSettings: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isKhmer = LocaleController.current() == AppLocale.KHMER

    if (me == null) {
        ZolieEmptyState(
            icon = Icons.Outlined.PersonOutline,
            title = stringResource(R.string.me_guest_title),
            subtitle = stringResource(R.string.me_guest_body),
            actionLabel = stringResource(R.string.welcome_log_in),
            onAction = onRequireAuth,
            modifier = modifier
                .background(colors.surfaceBackground)
                .padding(bottom = 110.dp)
        )
        return
    }

    val demoState by demoStore.state.collectAsStateWithLifecycle()
    var cancellingDeletion by rememberSaveable { mutableStateOf(false) }
    var myPosts by remember(me.id) { mutableStateOf<List<PostDto>>(emptyList()) }
    var savedApiPosts by remember(me.id) { mutableStateOf<List<PostDto>>(emptyList()) }
    var showSavedSheet by rememberSaveable { mutableStateOf(false) }
    var commentTargetId by rememberSaveable { mutableStateOf<String?>(null) }

    val shareTemplate = stringResource(R.string.profile_share_text, me.username)
    val deletionCancelledMsg = stringResource(R.string.profile_deletion_cancelled)
    val postDeletedMsg = stringResource(R.string.post_deleted_toast)

    LaunchedEffect(me.id, postsRefreshKey) {
        when (val res = feedRepository.listUserPosts(me.id)) {
            is ApiResult.Success -> myPosts = res.data.items
            is ApiResult.Failure -> onShowMessage(res.error.resolveMessage(context))
        }
    }

    LaunchedEffect(showSavedSheet) {
        if (showSavedSheet) {
            when (val res = feedRepository.listSaved()) {
                is ApiResult.Success -> savedApiPosts = res.data.items.mapNotNull { it.post }
                is ApiResult.Failure -> onShowMessage(res.error.resolveMessage(context))
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceBackground)
            .statusBarsPadding()
    ) {
        // Profile Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = me.username,
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { showSavedSheet = true }) {
                Icon(
                    imageVector = Icons.Outlined.BookmarkBorder,
                    contentDescription = stringResource(R.string.a11y_saved_posts),
                    tint = colors.iconDefault
                )
            }
            IconButton(onClick = onOpenSettings) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = stringResource(R.string.settings_title),
                    tint = colors.iconDefault
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 120.dp)
        ) {
            // Cover Banner + Overlapping Avatar & Actions
            Box(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(132.dp)
                        .background(if (colors.isDark) Purple900 else Purple200)
                ) {
                    if (!me.coverUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = me.coverUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = ZolieSpacing.lg)
                        .padding(top = 88.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    Box(
                        modifier = Modifier
                            .size(92.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceBackground)
                            .padding(4.dp)
                    ) {
                        UserAvatarCircle(
                            avatarUrl = me.avatarUrl,
                            displayName = me.displayName,
                            size = 84.dp
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    ZolieButton(
                        text = stringResource(R.string.profile_edit),
                        onClick = onEditProfile,
                        style = ZolieButtonStyle.Tonal,
                        size = ZolieButtonSize.Small,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    )
                    Spacer(modifier = Modifier.width(ZolieSpacing.sm))
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceContainer)
                            .clickable {
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, shareTemplate)
                                }
                                context.startActivity(Intent.createChooser(intent, null))
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = stringResource(R.string.profile_share),
                            tint = colors.iconDefault,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Identity, Bio, Meta
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.md)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = me.displayName,
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.textPrimary
                    )
                    if (!me.khmerName.isNullOrBlank()) {
                        Spacer(modifier = Modifier.width(ZolieSpacing.sm))
                        Text(
                            text = me.khmerName,
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = KantumruyProFontFamily),
                            color = colors.textSecondary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                val handleAndCity = listOfNotNull(
                    "@${me.username}",
                    me.city?.takeIf { it.isNotBlank() }
                ).joinToString(" · ")
                Text(
                    text = handleAndCity,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )

                if (!me.bio.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(ZolieSpacing.md))
                    Text(
                        text = me.bio,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary
                    )
                }

                if (!me.websiteUrl.isNullOrBlank()) {
                    val rawUrl = me.websiteUrl.trim()
                    val targetUrl = if (rawUrl.startsWith("http://", ignoreCase = true) ||
                        rawUrl.startsWith("https://", ignoreCase = true)
                    ) {
                        rawUrl
                    } else {
                        "https://$rawUrl"
                    }
                    Spacer(modifier = Modifier.height(ZolieSpacing.sm))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(ZolieRadius.xs))
                            .clickable {
                                try {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)))
                                } catch (_: ActivityNotFoundException) {
                                    onShowMessage(context.getString(R.string.profile_website_open_failed))
                                }
                            }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Link,
                            contentDescription = null,
                            tint = colors.textLink,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(ZolieSpacing.xs))
                        Text(
                            text = me.websiteUrl,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textLink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Scheduled Deletion Banner
                if (!me.deleteAfter.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(ZolieSpacing.lg))
                    DeletionPendingCard(
                        deleteAfter = me.deleteAfter.substringBefore("T"),
                        loading = cancellingDeletion,
                        onCancelDeletion = {
                            if (cancellingDeletion) return@DeletionPendingCard
                            scope.launch {
                                cancellingDeletion = true
                                when (val result = authRepository.cancelAccountDeletion()) {
                                    is ApiResult.Success -> {
                                        sessionManager.refreshSession()
                                        onShowMessage(deletionCancelledMsg)
                                    }
                                    is ApiResult.Failure -> onShowMessage(result.error.resolveMessage(context))
                                }
                                cancellingDeletion = false
                            }
                        }
                    )
                }

                Spacer(modifier = Modifier.height(ZolieSpacing.lg))

                // Stats Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(ZolieRadius.lg))
                        .background(colors.surfaceContainer)
                        .padding(vertical = ZolieSpacing.md),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    ProfileStat(count = me.followerCount, label = stringResource(R.string.profile_followers))
                    ProfileStat(count = me.followingCount, label = stringResource(R.string.profile_following))
                    ProfileStat(count = maxOf(me.postCount, myPosts.size), label = stringResource(R.string.profile_posts))
                }

                // Places I Love
                if (me.favoritePlaces.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(ZolieSpacing.xl))
                    Text(
                        text = stringResource(R.string.profile_places_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(ZolieSpacing.sm))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)
                    ) {
                        me.favoritePlaces.forEach { place ->
                            Surface(
                                shape = CircleShape,
                                color = colors.brandPrimaryContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.LocationOn,
                                        contentDescription = null,
                                        tint = colors.brandPrimary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (isKhmer) place.nameKm else place.nameEn,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.brandOnPrimaryContainer
                                    )
                                }
                            }
                        }
                    }
                }

                // User's Real Posts or Onboarding Checklist
                if (myPosts.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(ZolieSpacing.xl))
                    Text(
                        text = stringResource(R.string.profile_posts_section),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(ZolieSpacing.md))
                    Column(verticalArrangement = Arrangement.spacedBy(ZolieSpacing.md)) {
                        myPosts.forEach { post ->
                            HomePostCard(
                                post = post,
                                isKhmer = isKhmer,
                                onLikeClick = {
                                    scope.launch {
                                        when (val res = feedRepository.toggleLike(post.id, post.likedByMe)) {
                                            is ApiResult.Success -> {
                                                myPosts = myPosts.map {
                                                    if (it.id == post.id) it.copy(
                                                        likedByMe = res.data.liked,
                                                        myReaction = res.data.reaction,
                                                        likeCount = res.data.likeCount
                                                    ) else it
                                                }
                                            }
                                            is ApiResult.Failure -> onShowMessage(res.error.resolveMessage(context))
                                        }
                                    }
                                },
                                onSelectReaction = { emoji ->
                                    scope.launch {
                                        val removing = post.likedByMe && post.myReaction == emoji
                                        val res = if (removing) {
                                            feedRepository.unlikePost(post.id)
                                        } else {
                                            feedRepository.reactToPost(post.id, emoji)
                                        }
                                        when (res) {
                                            is ApiResult.Success -> {
                                                myPosts = myPosts.map {
                                                    if (it.id == post.id) it.copy(
                                                        likedByMe = res.data.liked,
                                                        myReaction = res.data.reaction,
                                                        likeCount = res.data.likeCount
                                                    ) else it
                                                }
                                            }
                                            is ApiResult.Failure -> onShowMessage(res.error.resolveMessage(context))
                                        }
                                    }
                                },
                                onCommentClick = { commentTargetId = post.id },
                                onShareClick = {
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(
                                            Intent.EXTRA_TEXT,
                                            context.getString(R.string.post_share_text, post.author.username, post.caption.orEmpty())
                                        )
                                    }
                                    context.startActivity(Intent.createChooser(intent, null))
                                },
                                onBookmarkClick = {
                                    scope.launch {
                                        when (val res = feedRepository.toggleSave(post.id, post.savedByMe)) {
                                            is ApiResult.Success -> {
                                                myPosts = myPosts.map {
                                                    if (it.id == post.id) it.copy(savedByMe = res.data.saved) else it
                                                }
                                            }
                                            is ApiResult.Failure -> onShowMessage(res.error.resolveMessage(context))
                                        }
                                    }
                                },
                                onVotePollOption = { optId ->
                                    scope.launch {
                                        when (val res = feedRepository.votePoll(post.id, optId)) {
                                            is ApiResult.Success -> {
                                                myPosts = myPosts.map {
                                                    if (it.id == post.id) it.copy(poll = res.data) else it
                                                }
                                            }
                                            is ApiResult.Failure -> onShowMessage(res.error.resolveMessage(context))
                                        }
                                    }
                                },
                                onDeleteClick = {
                                    scope.launch {
                                        when (val res = feedRepository.deletePost(post.id)) {
                                            is ApiResult.Success -> {
                                                myPosts = myPosts.filterNot { it.id == post.id }
                                                sessionManager.refreshSession()
                                                onShowMessage(postDeletedMsg)
                                            }
                                            is ApiResult.Failure -> onShowMessage(res.error.resolveMessage(context))
                                        }
                                    }
                                }
                            )
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.height(ZolieSpacing.xl))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(ZolieRadius.lg))
                            .background(colors.surfaceContainer)
                            .border(1.dp, colors.borderSubtle, RoundedCornerShape(ZolieRadius.lg))
                            .padding(ZolieSpacing.lg)
                    ) {
                        Text(
                            text = stringResource(R.string.profile_checklist_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(ZolieSpacing.md))
                        ChecklistRow(
                            label = stringResource(R.string.profile_checklist_photo),
                            done = !me.avatarUrl.isNullOrBlank(),
                            onClick = onEditProfile
                        )
                        ChecklistRow(
                            label = stringResource(R.string.profile_checklist_bio),
                            done = !me.bio.isNullOrBlank(),
                            onClick = onEditProfile
                        )
                        ChecklistRow(
                            label = stringResource(R.string.profile_checklist_places),
                            done = me.favoritePlaces.isNotEmpty(),
                            onClick = onEditProfile
                        )
                    }

                    Spacer(modifier = Modifier.height(ZolieSpacing.lg))

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(ZolieRadius.lg))
                            .background(colors.surfaceDefault)
                            .border(1.dp, colors.borderSubtle, RoundedCornerShape(ZolieRadius.lg))
                            .padding(ZolieSpacing.xl),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = stringResource(R.string.profile_new_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(ZolieSpacing.xs))
                        Text(
                            text = stringResource(R.string.profile_new_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }
            }
        }
    }

    if (showSavedSheet) {
        val mergedSaved = (savedApiPosts + demoState.posts.filter { it.savedByMe }).distinctBy { it.id }
        ModalBottomSheet(
            onDismissRequest = { showSavedSheet = false },
            containerColor = colors.surfaceDefault
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = ZolieSpacing.lg)
                    .padding(bottom = ZolieSpacing.xxl)
            ) {
                Text(
                    text = stringResource(R.string.profile_saved_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(ZolieSpacing.md))
                if (mergedSaved.isEmpty()) {
                    Text(
                        text = stringResource(R.string.profile_saved_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(vertical = ZolieSpacing.xl)
                    )
                } else {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)
                    ) {
                        mergedSaved.forEach { savedPost ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(ZolieRadius.lg))
                                    .background(colors.surfaceContainer)
                                    .padding(ZolieSpacing.md)
                            ) {
                                Text(
                                    text = "${savedPost.author.displayName} · @${savedPost.author.username}",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.textPrimary
                                )
                                if (!savedPost.caption.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = savedPost.caption,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val activeCommentId = commentTargetId
    if (activeCommentId != null) {
        CommentsSheet(
            targetId = activeCommentId,
            me = me,
            feedRepository = feedRepository,
            demoStore = demoStore,
            onRequireAuth = onRequireAuth,
            onCommentAdded = {
                myPosts = myPosts.map {
                    if (it.id == activeCommentId) it.copy(commentCount = it.commentCount + 1) else it
                }
            },
            onDismiss = { commentTargetId = null }
        )
    }
}

@Composable
private fun ProfileStat(count: Int, label: String) {
    val colors = ZolieTheme.colors
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = colors.textPrimary
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
    }
}

@Composable
private fun ChecklistRow(
    label: String,
    done: Boolean,
    onClick: () -> Unit
) {
    val colors = ZolieTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ZolieRadius.sm))
            .clickable(onClick = onClick)
            .padding(vertical = ZolieSpacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (done) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (done) colors.statusSuccess else colors.textTertiary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(ZolieSpacing.md))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (done) colors.textSecondary else colors.textPrimary
        )
    }
}