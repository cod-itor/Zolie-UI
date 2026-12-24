package com.zolie.app.feature.events

import com.zolie.app.core.ui.ZoliePullRefresh
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.UserAvatarCircle
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.dto.EventCategoryValues
import com.zolie.app.core.network.dto.EventDto
import com.zolie.app.core.network.dto.EventVisibilityValues
import com.zolie.app.core.network.dto.RsvpStatusValues
import com.zolie.app.core.network.dto.UserSummaryDto
import com.zolie.app.core.ui.CursorPager
import com.zolie.app.core.ui.EmptySpec
import com.zolie.app.core.ui.UiState
import com.zolie.app.core.ui.ZolieStateContent
import com.zolie.app.core.ui.dataOrNull
import com.zolie.app.feature.feed.ConfirmDialog
import com.zolie.app.feature.feed.FeedBackgrounds
import com.zolie.app.feature.feed.FeedChip
import com.zolie.app.feature.feed.FeedEnv
import com.zolie.app.feature.feed.FeedRoute
import com.zolie.app.feature.feed.FeedTopBar
import com.zolie.app.feature.feed.InlineRetry
import com.zolie.app.feature.feed.ListFooter
import com.zolie.app.feature.feed.LoadMoreEffect
import com.zolie.app.feature.feed.PagedSheet
import com.zolie.app.feature.feed.PersonRow
import com.zolie.app.feature.feed.SkeletonBox
import com.zolie.app.feature.feed.feedLocale
import com.zolie.app.feature.feed.localName
import com.zolie.app.feature.feed.skeletonPulse
import com.zolie.app.feature.home.RelativeTimeFormatter

private const val HOME_EVENTS = 8

fun categoryLabel(category: String?): Int = when (category) {
    EventCategoryValues.FESTIVAL -> R.string.feed_event_festival
    EventCategoryValues.MUSIC -> R.string.feed_event_music
    EventCategoryValues.FOOD -> R.string.feed_event_food
    EventCategoryValues.SPORTS -> R.string.feed_event_sports
    EventCategoryValues.MARKET -> R.string.feed_event_market
    EventCategoryValues.COMMUNITY -> R.string.feed_event_community
    else -> R.string.feed_event_other
}

@Composable
fun eventTime(event: EventDto, withEnd: Boolean = false): String {
    val locale = feedLocale()
    val start = RelativeTimeFormatter.parseIsoMillis(event.startsAt) ?: return ""
    val from = formatPhnomPenh(start, "EEE d MMM · HH:mm", locale)
    val end = event.endsAt?.takeIf { withEnd }?.let(RelativeTimeFormatter::parseIsoMillis) ?: return from
    val sameDay = pickerDayMillis(start) == pickerDayMillis(end)
    return "$from – ${formatPhnomPenh(end, if (sameDay) "HH:mm" else "EEE d MMM · HH:mm", locale)}"
}

@Composable
private fun eventPlace(event: EventDto): String? =
    listOfNotNull(event.venueName?.takeIf { it.isNotBlank() }, event.place?.localName()).joinToString(", ").ifEmpty { null }

@Composable
fun EventCover(event: EventDto, modifier: Modifier = Modifier) {
    Box(modifier.background(FeedBackgrounds.brush(if (event.category == EventCategoryValues.FESTIVAL) "sunrise" else "mekong")), contentAlignment = Alignment.Center) {
        Text(categoryEmoji(event.category), fontSize = 44.sp)
        if (!event.coverUrl.isNullOrBlank()) {
            AsyncImage(event.coverUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
        }
    }
}

/** The "Happening near you" row on Home. It takes no space when there is nothing to show. */
@Composable
fun HomeEventsSection(viewModel: EventsViewModel, env: FeedEnv, showEmpty: Boolean = true) {
    val colors = ZolieTheme.colors
    val state = viewModel.pager.state
    if (!showEmpty && (state is UiState.Empty || state is UiState.Error)) return
    Column(verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.home_events_title),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = { env.open(FeedRoute.Events) }) {
                Text(stringResource(R.string.home_moments_see_all), color = colors.brandPrimary)
            }
        }
        when (state) {
            UiState.Loading -> Row(Modifier.horizontalScroll(rememberScrollState(), enabled = false).skeletonPulse(), horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.md)) {
                repeat(2) { SkeletonBox(Modifier.width(250.dp).height(220.dp), ZolieRadius.xl) }
            }
            is UiState.Error -> InlineRetry(state.error, { viewModel.pager.refresh() })
            UiState.Empty -> Text(
                stringResource(R.string.feed_events_home_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
            is UiState.Content -> LazyRow(horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.md)) {
                items(state.data.take(HOME_EVENTS), key = { it.id }) { event ->
                    EventCard(event, env, onRsvp = { env.member { viewModel.rsvp.tap(event, RsvpStatusValues.INTERESTED) } }, modifier = Modifier.width(250.dp))
                }
            }
        }
    }
}

@Composable
private fun EventCard(event: EventDto, env: FeedEnv, onRsvp: () -> Unit, modifier: Modifier = Modifier) {
    val colors = ZolieTheme.colors
    val shape = RoundedCornerShape(ZolieRadius.xl)
    Column(
        modifier
            .clip(shape)
            .background(colors.surfaceDefault)
            .border(1.dp, colors.borderSubtle, shape)
            .clickable { env.open(FeedRoute.Event(event.id)) }
    ) {
        EventCover(event, Modifier.fillMaxWidth().height(124.dp))
        Column(Modifier.padding(start = ZolieSpacing.md, end = ZolieSpacing.md, top = ZolieSpacing.md)) {
            Text(
                eventTime(event),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.brandPrimary,
                maxLines = 1
            )
            Text(event.title, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                eventPlace(event) ?: stringResource(categoryLabel(event.category)),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.feed_event_counts, event.goingCount, event.interestedCount),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                    modifier = Modifier.weight(1f)
                )
                if (!event.isMine) {
                    FeedChip(
                        label = stringResource(if (event.myRsvp == RsvpStatusValues.GOING) R.string.home_event_going else R.string.home_event_interested),
                        selected = event.myRsvp != null,
                        onClick = { if (event.myRsvp == RsvpStatusValues.GOING) env.open(FeedRoute.Event(event.id)) else onRsvp() }
                    )
                } else {
                    Spacer(Modifier.height(48.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventsScreen(env: FeedEnv, onBack: () -> Unit) {
    val colors = ZolieTheme.colors
    val vm = viewModel(key = "events") { EventsViewModel(env.events) }
    val pager = vm.pager
    val listState = rememberLazyListState()
    LoadMoreEffect(listState, enabled = pager.loadMoreError == null, onLoadMore = pager::loadMore)
    val create = { env.open(FeedRoute.EventForm()) }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        FeedTopBar(stringResource(R.string.feed_events_title), onBack) {
            IconButton(onClick = create) { Icon(Icons.Outlined.Add, stringResource(R.string.feed_event_create), tint = colors.brandPrimary) }
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = ZolieSpacing.lg),
            horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)
        ) {
            EventWhen.entries.forEach { option ->
                FeedChip(
                    label = stringResource(
                        when (option) {
                            EventWhen.UPCOMING -> R.string.feed_event_upcoming
                            EventWhen.TODAY -> R.string.feed_event_today
                            EventWhen.WEEKEND -> R.string.feed_event_weekend
                            EventWhen.WEEK -> R.string.feed_event_week
                            EventWhen.MONTH -> R.string.feed_event_month
                        }
                    ),
                    selected = vm.filter == option,
                    onClick = { vm.select(filter = option) }
                )
            }
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = ZolieSpacing.lg),
            horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)
        ) {
            EVENT_CATEGORIES.forEach { category ->
                val selected = vm.category == category
                FeedChip(
                    label = "${categoryEmoji(category)} ${stringResource(categoryLabel(category))}",
                    selected = selected,
                    onClick = { vm.select(category = if (selected) null else category) }
                )
            }
        }
        ZoliePullRefresh(isRefreshing = pager.isRefreshing, failed = pager.refreshFailed, onRefresh = { pager.refresh() }, modifier = Modifier.weight(1f)) {
            ZolieStateContent(
                state = pager.state,
                onRetry = { pager.refresh() },
                modifier = Modifier.fillMaxSize(),
                empty = EmptySpec(
                    icon = Icons.Outlined.CalendarMonth,
                    title = stringResource(R.string.feed_events_empty_title),
                    subtitle = stringResource(R.string.feed_events_empty_body),
                    actionLabel = stringResource(R.string.feed_event_create),
                    onAction = create
                ),
                loading = {
                    Column(Modifier.padding(ZolieSpacing.lg).skeletonPulse(), verticalArrangement = Arrangement.spacedBy(ZolieSpacing.lg)) {
                        repeat(3) { SkeletonBox(Modifier.fillMaxWidth().height(230.dp), ZolieRadius.xl) }
                    }
                }
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(ZolieSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(ZolieSpacing.lg)
                ) {
                    items(pager.items, key = { it.id }) { event ->
                        EventCard(
                            event,
                            env,
                            onRsvp = { env.member { vm.rsvp.tap(event, RsvpStatusValues.INTERESTED) } },
                            modifier = Modifier.fillMaxWidth().animateItem()
                        )
                    }
                    item(key = "footer") {
                        val error = pager.loadMoreError
                        Box(Modifier.navigationBarsPadding()) {
                            if (error != null) InlineRetry(error, { if (pager.endReached) pager.refresh() else pager.loadMore() })
                            else ListFooter(pager.isLoadingMore)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EventDetailScreen(eventId: String, env: FeedEnv, onBack: () -> Unit) {
    val colors = ZolieTheme.colors
    val vm = viewModel(key = "event") { EventDetailViewModel(eventId, env.events) }
    var confirmCancel by rememberSaveable { mutableStateOf(false) }
    var attendees by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(vm.cancelled) { if (vm.cancelled) onBack() }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        FeedTopBar(stringResource(R.string.feed_event_title), onBack) {
            if (vm.state.dataOrNull()?.isMine == true) {
                IconButton(onClick = { env.open(FeedRoute.EventForm(eventId)) }) {
                    Icon(Icons.Outlined.Edit, stringResource(R.string.feed_event_edit), tint = colors.iconDefault)
                }
                IconButton(onClick = { confirmCancel = true }, enabled = !vm.isCancelling) {
                    Icon(Icons.Outlined.DeleteOutline, stringResource(R.string.feed_event_cancel), tint = colors.statusError)
                }
            }
        }
        ZolieStateContent(
            state = vm.state,
            onRetry = vm::load,
            modifier = Modifier.weight(1f),
            loading = {
                Column(Modifier.padding(ZolieSpacing.lg).skeletonPulse(), verticalArrangement = Arrangement.spacedBy(ZolieSpacing.lg)) {
                    SkeletonBox(Modifier.fillMaxWidth().height(210.dp), ZolieRadius.xl)
                    SkeletonBox(Modifier.fillMaxWidth(0.7f).height(24.dp))
                    SkeletonBox(Modifier.fillMaxWidth(0.5f).height(16.dp))
                    SkeletonBox(Modifier.fillMaxWidth().height(48.dp), 24.dp)
                }
            }
        ) { event -> EventBody(event, env, vm) { attendees = it } }
    }
    if (confirmCancel) {
        ConfirmDialog(
            title = stringResource(R.string.feed_event_cancel),
            body = stringResource(R.string.feed_event_cancel_body),
            confirmLabel = stringResource(R.string.feed_event_cancel),
            onConfirm = vm::cancelEvent,
            onDismiss = { confirmCancel = false }
        )
    }
    attendees?.let { status -> AttendeesSheet(eventId, status, env, onSelect = { attendees = it }) { attendees = null } }
}

@Composable
private fun EventBody(event: EventDto, env: FeedEnv, vm: EventDetailViewModel, onAttendees: (String) -> Unit) {
    val colors = ZolieTheme.colors
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(ZolieSpacing.lg).navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(ZolieSpacing.md)
    ) {
        EventCover(event, Modifier.fillMaxWidth().height(210.dp).clip(RoundedCornerShape(ZolieRadius.xl)))
        Text(
            "${categoryEmoji(event.category)} ${stringResource(categoryLabel(event.category))}",
            style = MaterialTheme.typography.labelLarge,
            color = colors.brandPrimary
        )
        Text(event.title, style = MaterialTheme.typography.headlineSmall, color = colors.textPrimary)
        InfoRow(Icons.Outlined.CalendarMonth, eventTime(event, withEnd = true), stringResource(R.string.feed_event_timezone))
        eventPlace(event)?.let { label ->
            val place = event.place
            InfoRow(Icons.Outlined.LocationOn, label, onClick = if (place != null) ({ env.open(FeedRoute.Place(place.id)) }) else null)
        }
        InfoRow(
            Icons.Outlined.ConfirmationNumber,
            if (event.isFree) stringResource(R.string.feed_event_free)
            else event.priceNote?.takeIf { it.isNotBlank() } ?: stringResource(R.string.feed_event_paid)
        )
        if (event.visibility == EventVisibilityValues.FOLLOWERS) {
            InfoRow(Icons.Outlined.Group, stringResource(R.string.feed_event_followers_only))
        }
        if (!event.isMine) {
            Row(horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
                val going = event.myRsvp == RsvpStatusValues.GOING
                val interested = event.myRsvp == RsvpStatusValues.INTERESTED
                ZolieButton(
                    text = stringResource(if (going) R.string.home_event_going else R.string.feed_event_go),
                    onClick = { env.member { vm.rsvp(RsvpStatusValues.GOING) } },
                    style = if (going) ZolieButtonStyle.Primary else ZolieButtonStyle.Tonal,
                    modifier = Modifier.weight(1f)
                )
                ZolieButton(
                    text = stringResource(if (interested) R.string.feed_event_interested_on else R.string.home_event_interested),
                    onClick = { env.member { vm.rsvp(RsvpStatusValues.INTERESTED) } },
                    style = if (interested) ZolieButtonStyle.Primary else ZolieButtonStyle.Tonal,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        GuestSummary(event, env, onAttendees)
        if (!event.description.isNullOrBlank()) {
            Text(stringResource(R.string.feed_event_about), style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
            Text(event.description, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
        }
        Text(stringResource(R.string.feed_event_host), style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
        PersonRow(
            event.host,
            modifier = Modifier.clip(RoundedCornerShape(ZolieRadius.lg)).background(colors.surfaceContainer),
            onClick = env.profileClick(event.host)
        )
    }
}

@Composable
private fun InfoRow(icon: ImageVector, text: String, detail: String? = null, onClick: (() -> Unit)? = null) {
    val colors = ZolieTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ZolieRadius.md))
            .then(onClick?.let { Modifier.clickable(role = Role.Button, onClick = it).heightIn(min = 48.dp) } ?: Modifier),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = colors.brandPrimary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(ZolieSpacing.md))
        Column {
            Text(text, style = MaterialTheme.typography.bodyMedium, color = if (onClick != null) colors.brandPrimary else colors.textPrimary)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        }
    }
}

@Composable
private fun GuestSummary(event: EventDto, env: FeedEnv, onAttendees: (String) -> Unit) {
    val colors = ZolieTheme.colors
    val canSee = (event.showGuestList || event.isMine) && !env.isGuest
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ZolieRadius.lg))
            .background(colors.surfaceContainer)
            .clickable(enabled = canSee, role = Role.Button) { onAttendees(RsvpStatusValues.GOING) }
            .heightIn(min = 56.dp)
            .padding(ZolieSpacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        event.friendsGoing.take(3).forEachIndexed { index, friend ->
            UserAvatarCircle(
                avatarUrl = friend.avatarUrl,
                displayName = friend.displayName,
                size = 30.dp,
                modifier = Modifier.offset(x = (-8 * index).dp).border(2.dp, colors.surfaceContainer, CircleShape)
            )
        }
        if (event.friendsGoing.isNotEmpty()) Spacer(Modifier.width(ZolieSpacing.sm))
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.feed_event_counts, event.goingCount, event.interestedCount),
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary
            )
            if (event.friendsGoingCount > 0) {
                Text(
                    pluralStringResource(R.plurals.feed_event_friends_going, event.friendsGoingCount, event.friendsGoingCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        }
        if (canSee) Text(stringResource(R.string.home_moments_see_all), style = MaterialTheme.typography.labelLarge, color = colors.brandPrimary)
    }
}

@Composable
private fun AttendeesSheet(eventId: String, status: String, env: FeedEnv, onSelect: (String) -> Unit, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val pager = remember(eventId, status) {
        CursorPager<UserSummaryDto, String>(scope, key = { it.id }) { env.events.attendees(eventId, status, it) }.also { it.refresh() }
    }
    PagedSheet(
        title = stringResource(R.string.feed_event_attendees),
        emptyText = stringResource(R.string.feed_event_no_attendees),
        pager = pager,
        key = { it.id },
        snackbar = env.snackbar,
        onDismiss = onDismiss,
        header = {
            Row(Modifier.padding(horizontal = ZolieSpacing.lg), horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
                FeedChip(stringResource(R.string.feed_event_go), status == RsvpStatusValues.GOING, { onSelect(RsvpStatusValues.GOING) })
                FeedChip(stringResource(R.string.home_event_interested), status == RsvpStatusValues.INTERESTED, { onSelect(RsvpStatusValues.INTERESTED) })
            }
        }
    ) { PersonRow(it, onClick = env.profileClick(it)) }
}
