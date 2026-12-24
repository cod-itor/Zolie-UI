package com.zolie.app.feature.notifications

import com.zolie.app.feature.people.FollowButton
import com.zolie.app.core.ui.ZoliePullRefresh
import androidx.compose.foundation.LocalIndication
import com.zolie.app.core.ui.pressScale
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.UserAvatarCircle
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonSize
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.components.ZolieTopBar
import com.zolie.app.core.designsystem.theme.ZolieMotion
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.di.AppContainer
import com.zolie.app.core.navigation.ZolieRoute
import com.zolie.app.core.network.dto.NotificationDto
import com.zolie.app.core.network.dto.NotificationTypeValues
import com.zolie.app.core.network.dto.UserSummaryDto
import com.zolie.app.core.network.resolveMessage
import com.zolie.app.core.ui.EmptySpec
import com.zolie.app.core.ui.ZolieStateContent
import com.zolie.app.feature.home.RelativeTimeFormatter
import kotlinx.coroutines.delay

private const val LOAD_MORE_THRESHOLD = 6
private const val CLOCK_TICK_MS = 60_000L
private const val SKELETON_ROWS = 8
private val AvatarSlot = 56.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenRoute: (ZolieRoute) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val viewModel: NotificationsViewModel = viewModel {
        NotificationsViewModel(
            repository = NotificationsRepository(container.notificationsApi, container.profilesApi, container.json),
            events = container.realtime.events,
            connection = container.realtime.state,
            onReadChanged = NotificationReadEvents::notifyChanged
        )
    }
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    val pager = viewModel.pager
    val actionError = viewModel.actionError
    val loadMoreError = pager.loadMoreError
    var loadMoreFailed by remember { mutableStateOf(false) }

    LaunchedEffect(actionError) {
        if (actionError != null) {
            onShowMessage(actionError.resolveMessage(context))
            viewModel.consumeActionError()
        }
    }
    LaunchedEffect(loadMoreError) {
        if (loadMoreError != null) {
            loadMoreFailed = true
            onShowMessage(loadMoreError.resolveMessage(context))
            pager.consumeLoadMoreError()
        }
    }

    fun refresh() {
        loadMoreFailed = false
        viewModel.refresh()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        ZolieTopBar(
            title = stringResource(R.string.notif_title),
            onBack = onBack,
            actions = {
                val canMarkAll = viewModel.hasUnread
                IconButton(onClick = viewModel::markAllRead, enabled = canMarkAll) {
                    Icon(
                        imageVector = Icons.Rounded.DoneAll,
                        contentDescription = stringResource(R.string.notif_mark_all_read),
                        tint = if (canMarkAll) colors.brandPrimary else colors.textTertiary.copy(alpha = 0.5f)
                    )
                }
            }
        )
        ZoliePullRefresh(
            isRefreshing = pager.isRefreshing,
            failed = pager.refreshFailed,
            onRefresh = ::refresh,
            modifier = Modifier.weight(1f)
        ) {
            ZolieStateContent(
                state = pager.state,
                onRetry = ::refresh,
                modifier = Modifier.fillMaxSize(),
                empty = EmptySpec(
                    icon = Icons.Outlined.NotificationsNone,
                    title = stringResource(R.string.notif_empty_title),
                    subtitle = stringResource(R.string.notif_empty_body),
                    actionLabel = stringResource(R.string.notif_refresh),
                    onAction = ::refresh
                ),
                loading = { NotificationsSkeleton() }
            ) { notifications ->
                NotificationList(
                    notifications = notifications,
                    isLoadingMore = pager.isLoadingMore,
                    canLoadMore = !pager.endReached && !pager.isRefreshing,
                    loadMoreFailed = loadMoreFailed,
                    requestStateOf = viewModel::followRequestState,
                    onLoadMore = {
                        if (pager.loadMoreError == null) {
                            loadMoreFailed = false
                            pager.loadMore()
                        }
                    },
                    onOpen = { notification ->
                        val route = viewModel.open(notification)
                        if (route != ZolieRoute.Notifications) onOpenRoute(route)
                    },
                    onRespond = viewModel::respondToFollowRequest
                )
            }
        }
    }
}

@Composable
private fun NotificationList(
    notifications: List<NotificationDto>,
    isLoadingMore: Boolean,
    canLoadMore: Boolean,
    loadMoreFailed: Boolean,
    requestStateOf: (NotificationDto) -> FollowRequestState?,
    onLoadMore: () -> Unit,
    onOpen: (NotificationDto) -> Unit,
    onRespond: (userId: String, accept: Boolean) -> Unit
) {
    val listState = rememberLazyListState()
    val newestId = notifications.firstOrNull()?.id
    val nowMillis by produceState(System.currentTimeMillis(), newestId) {
        while (true) {
            value = System.currentTimeMillis()
            delay(CLOCK_TICK_MS)
        }
    }
    val sections = remember(notifications, nowMillis) {
        notifications.groupBy { notificationSection(it.createdAtMillis(), nowMillis) }.toSortedMap()
    }
    val nearEnd by remember(listState) {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            lastVisible >= listState.layoutInfo.totalItemsCount - LOAD_MORE_THRESHOLD
        }
    }

    LaunchedEffect(nearEnd, canLoadMore, isLoadingMore, loadMoreFailed, notifications.size) {
        if (nearEnd && canLoadMore && !isLoadingMore && !loadMoreFailed) onLoadMore()
    }
    LaunchedEffect(newestId) {
        if (listState.firstVisibleItemIndex in 1..2) listState.animateScrollToItem(0)
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = ZolieSpacing.sm, vertical = ZolieSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(ZolieSpacing.xs)
    ) {
        sections.forEach { (section, sectionItems) ->
            item(key = section.name, contentType = "header") {
                SectionHeader(section = section, modifier = Modifier.animateItem())
            }
            items(items = sectionItems, key = { it.id }, contentType = { "notification" }) { notification ->
                NotificationRow(
                    notification = notification,
                    nowMillis = nowMillis,
                    requestState = requestStateOf(notification),
                    onClick = { onOpen(notification) },
                    onRespond = onRespond,
                    modifier = Modifier.animateItem()
                )
            }
        }
        if (isLoadingMore) {
            item(key = "loading-more", contentType = "footer") { SkeletonRow() }
        } else if (loadMoreFailed && canLoadMore) {
            item(key = "load-more-failed", contentType = "footer") { LoadMoreFailed(onRetry = onLoadMore) }
        }
    }
}

@Composable
private fun SectionHeader(section: NotificationSection, modifier: Modifier = Modifier) {
    val title = when (section) {
        NotificationSection.TODAY -> R.string.notif_section_today
        NotificationSection.THIS_WEEK -> R.string.notif_section_this_week
        NotificationSection.EARLIER -> R.string.notif_section_earlier
    }
    Text(
        text = stringResource(title),
        style = MaterialTheme.typography.titleSmall,
        color = ZolieTheme.colors.textSecondary,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = ZolieSpacing.md, vertical = ZolieSpacing.sm)
            .semantics { heading() }
    )
}

@Composable
private fun NotificationRow(
    notification: NotificationDto,
    nowMillis: Long,
    requestState: FollowRequestState?,
    onClick: () -> Unit,
    onRespond: (userId: String, accept: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    val unreadLabel = stringResource(R.string.notif_unread)
    val container by animateColorAsState(
        targetValue = if (notification.read) colors.surfaceBackground else colors.surfaceContainerTint,
        animationSpec = tween(ZolieMotion.STANDARD_MS),
        label = "notificationContainer"
    )
    val dotAlpha by animateFloatAsState(
        targetValue = if (notification.read) 0f else 1f,
        animationSpec = tween(ZolieMotion.STANDARD_MS),
        label = "notificationDot"
    )

    val pressSource = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .pressScale(pressSource, 0.98f)
            .fillMaxWidth()
            .clip(RoundedCornerShape(ZolieRadius.lg))
            .background(container)
            .clickable(interactionSource = pressSource, indication = LocalIndication.current, role = Role.Button, onClick = onClick)
            .semantics { if (!notification.read) stateDescription = unreadLabel }
            .padding(ZolieSpacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        NotificationAvatars(notification = notification, ringColor = container)
        Spacer(modifier = Modifier.width(ZolieSpacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = notificationText(notification),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary
            )
            Text(
                text = RelativeTimeFormatter.format(context, notification.createdAt, nowMillis),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textTertiary
            )
            val requester = notification.actor
            if (requestState != null && requester != null) {
                Spacer(modifier = Modifier.height(ZolieSpacing.sm))
                FollowRequestActions(
                    state = requestState,
                    onAccept = { onRespond(requester.id, true) },
                    onDecline = { onRespond(requester.id, false) }
                )
            }
        }
        val follower = notification.actor
        if (notification.type == NotificationTypeValues.FOLLOW && follower != null && follower.isMe != true) {
            Spacer(modifier = Modifier.width(ZolieSpacing.sm))
            FollowButton(follower, followsMe = true)
        }
        Spacer(modifier = Modifier.width(ZolieSpacing.sm))
        Box(
            modifier = Modifier
                .size(8.dp)
                .alpha(dotAlpha)
                .background(colors.brandPrimary, CircleShape)
        )
    }
}

@Composable
private fun FollowRequestActions(
    state: FollowRequestState,
    onAccept: () -> Unit,
    onDecline: () -> Unit
) {
    when (state) {
        FollowRequestState.PENDING -> Row(horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
            ZolieButton(
                text = stringResource(R.string.notif_request_accept),
                onClick = onAccept,
                size = ZolieButtonSize.Small
            )
            ZolieButton(
                text = stringResource(R.string.notif_request_decline),
                onClick = onDecline,
                style = ZolieButtonStyle.Outline,
                size = ZolieButtonSize.Small
            )
        }
        FollowRequestState.ACCEPTED -> RequestOutcome(stringResource(R.string.notif_request_accepted))
        FollowRequestState.DECLINED -> RequestOutcome(stringResource(R.string.notif_request_declined))
    }
}

@Composable
private fun RequestOutcome(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = ZolieTheme.colors.textSecondary
    )
}

@Composable
private fun notificationText(notification: NotificationDto): AnnotatedString {
    val sentence = notificationSentence(notification.type, notification.targetType)
    if (!sentence.namesActor) return AnnotatedString(stringResource(sentence.textRes))
    val who = when (val who = notificationWho(notification)) {
        NotificationWho.Someone -> stringResource(R.string.notif_someone)
        is NotificationWho.One -> who.name
        is NotificationWho.Two -> stringResource(R.string.notif_who_two, who.first, who.second)
        is NotificationWho.Many -> pluralStringResource(R.plurals.notif_who_others, who.others, who.first, who.others)
    }
    val text = stringResource(sentence.textRes, who)
    val start = text.indexOf(who)
    return buildAnnotatedString {
        append(text)
        if (start >= 0) addStyle(SpanStyle(fontWeight = FontWeight.SemiBold), start, start + who.length)
    }
}

@Composable
private fun NotificationAvatars(notification: NotificationDto, ringColor: Color) {
    val colors = ZolieTheme.colors
    val people = notification.people()
    val visual = notificationVisual(notification.type)
    val accent = if (visual.isSneh) colors.brandAccent else colors.brandPrimary
    Box(
        modifier = Modifier
            .size(AvatarSlot)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.CenterStart
    ) {
        if (people.isEmpty()) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(
                        if (visual.isSneh) colors.brandAccentContainer else colors.brandPrimaryContainer,
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = visual.icon,
                    contentDescription = null,
                    tint = if (visual.isSneh) accent else colors.brandOnPrimaryContainer,
                    modifier = Modifier.size(24.dp)
                )
            }
            return@Box
        }
        AvatarStack(people = people, ringColor = ringColor)
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .zIndex(people.size + 1f)
                .size(22.dp)
                .background(ringColor, CircleShape)
                .padding(2.dp)
                .background(accent, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = visual.icon,
                contentDescription = null,
                tint = colors.brandOnPrimary,
                modifier = Modifier.size(11.dp)
            )
        }
    }
}

@Composable
private fun AvatarStack(people: List<UserSummaryDto>, ringColor: Color) {
    if (people.size == 1) {
        val person = people.first()
        UserAvatarCircle(avatarUrl = person.avatarUrl, displayName = person.displayName, size = 48.dp)
        return
    }
    val avatarSize = if (people.size == 2) 38.dp else 34.dp
    val step = (AvatarSlot - avatarSize) / (people.size - 1)
    people.forEachIndexed { index, person ->
        Box(
            modifier = Modifier
                .offset(x = step * index)
                .zIndex((people.size - index).toFloat())
                .size(avatarSize)
                .background(ringColor, CircleShape)
                .padding(2.dp)
        ) {
            UserAvatarCircle(
                avatarUrl = person.avatarUrl,
                displayName = person.displayName,
                size = avatarSize - 4.dp
            )
        }
    }
}

private data class NotificationVisual(val icon: ImageVector, val isSneh: Boolean = false)

private fun notificationVisual(type: String): NotificationVisual = when (type) {
    NotificationTypeValues.POST_LIKE,
    NotificationTypeValues.REEL_LIKE,
    NotificationTypeValues.COMMENT_LIKE -> NotificationVisual(Icons.Rounded.Favorite)
    NotificationTypeValues.COMMENT,
    NotificationTypeValues.STORY_REPLY,
    NotificationTypeValues.STICKER_RESPONSE,
    NotificationTypeValues.MESSAGE -> NotificationVisual(Icons.Rounded.ChatBubble)
    NotificationTypeValues.FOLLOW,
    NotificationTypeValues.FOLLOW_REQUEST,
    NotificationTypeValues.FOLLOW_ACCEPTED -> NotificationVisual(Icons.Rounded.PersonAdd)
    NotificationTypeValues.MENTION -> NotificationVisual(Icons.Rounded.AlternateEmail)
    NotificationTypeValues.MATCH,
    NotificationTypeValues.DATING_INTRO -> NotificationVisual(Icons.Rounded.AutoAwesome, isSneh = true)
    NotificationTypeValues.EVENT_REMINDER -> NotificationVisual(Icons.Rounded.Event)
    NotificationTypeValues.COUNTDOWN_ENDED -> NotificationVisual(Icons.Rounded.Timer)
    NotificationTypeValues.REPORT_RESOLVED -> NotificationVisual(Icons.Rounded.Flag)
    NotificationTypeValues.MODERATION_NOTICE -> NotificationVisual(Icons.Rounded.Shield)
    NotificationTypeValues.LOGIN_ALERT -> NotificationVisual(Icons.Rounded.Lock)
    NotificationTypeValues.DATA_EXPORT_READY -> NotificationVisual(Icons.Rounded.Download)
    NotificationTypeValues.ACCOUNT_VERIFIED -> NotificationVisual(Icons.Rounded.Verified)
    NotificationTypeValues.ACCOUNT_RESTORED -> NotificationVisual(Icons.Rounded.CheckCircle)
    else -> NotificationVisual(Icons.Rounded.Notifications)
}

@Composable
private fun LoadMoreFailed(onRetry: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(ZolieSpacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.notif_load_more_failed),
            style = MaterialTheme.typography.bodyMedium,
            color = ZolieTheme.colors.textSecondary,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(ZolieSpacing.md))
        ZolieButton(
            text = stringResource(R.string.action_retry),
            onClick = onRetry,
            style = ZolieButtonStyle.Tonal,
            size = ZolieButtonSize.Small
        )
    }
}

@Composable
private fun NotificationsSkeleton() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(ZolieSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(ZolieSpacing.xs)
    ) {
        repeat(SKELETON_ROWS) { SkeletonRow() }
    }
}

@Composable
private fun SkeletonRow() {
    val color = ZolieTheme.colors.surfaceContainer
    val pulse by rememberInfiniteTransition(label = "notificationSkeleton").animateFloat(
        initialValue = 0.45f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850),
            repeatMode = RepeatMode.Reverse
        ),
        label = "notificationSkeletonAlpha"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(pulse)
            .padding(ZolieSpacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(AvatarSlot), contentAlignment = Alignment.CenterStart) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(color, CircleShape)
            )
        }
        Spacer(modifier = Modifier.width(ZolieSpacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.85f)
                    .height(14.dp)
                    .background(color, CircleShape)
            )
            Spacer(modifier = Modifier.height(ZolieSpacing.sm))
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.25f)
                    .height(12.dp)
                    .background(color, CircleShape)
            )
        }
    }
}
