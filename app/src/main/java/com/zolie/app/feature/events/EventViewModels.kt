package com.zolie.app.feature.events

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zolie.app.R
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.dto.EventCategoryValues
import com.zolie.app.core.network.dto.EventDto
import com.zolie.app.core.network.dto.EventRequestDto
import com.zolie.app.core.network.dto.EventVisibilityValues
import com.zolie.app.core.network.dto.PlaceDto
import com.zolie.app.core.network.dto.RsvpStatusValues
import com.zolie.app.core.network.dto.UpdateEventRequestDto
import com.zolie.app.core.ui.CursorPager
import com.zolie.app.core.ui.OptimisticToggles
import com.zolie.app.core.ui.UiState
import com.zolie.app.core.ui.dataOrNull
import com.zolie.app.feature.feed.FeedChange
import com.zolie.app.feature.feed.FeedMessage
import com.zolie.app.feature.feed.FeedSync
import com.zolie.app.feature.feed.MediaUploader
import com.zolie.app.feature.feed.UploadPurpose
import com.zolie.app.feature.feed.isoUtc
import com.zolie.app.feature.home.RelativeTimeFormatter
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Going / interested with instant feedback, shared by Home, the list and the event page. */
class RsvpActions(private val repository: EventsRepository, private val sync: FeedSync) {
    private val toggles = OptimisticToggles<String>(sync.scope)

    fun tap(event: EventDto, status: String) {
        val next = nextRsvp(event.myRsvp, status)
        toggles.toggle(
            key = event.id,
            current = event,
            optimistic = event.withRsvp(next),
            apply = { sync.publish(FeedChange.EventSaved(it)) },
            request = {
                val result = repository.setRsvp(event.id, next)
                if (result is ApiResult.Success) {
                    sync.publish(FeedChange.EventSaved(result.data))
                    if (next == RsvpStatusValues.GOING) sync.show(FeedMessage.Text(R.string.feed_event_going_toast))
                }
                result
            },
            onError = { sync.show(FeedMessage.Error(it)) }
        )
    }
}

class EventsViewModel(
    private val repository: EventsRepository,
    private val sync: FeedSync = FeedSync.shared,
    private val now: () -> Long = System::currentTimeMillis
) : ViewModel() {
    var filter by mutableStateOf(EventWhen.UPCOMING)
        private set
    var category by mutableStateOf<String?>(null)
        private set
    val pager = CursorPager<EventDto, String>(viewModelScope, key = EventDto::id) { cursor ->
        repository.list(eventRange(filter, now()), category, cursor = cursor)
    }
    val rsvp = RsvpActions(repository, sync)
    private val unregister = sync.register { change ->
        when (change) {
            is FeedChange.EventSaved ->
                if (pager.items.any { it.id == change.event.id }) pager.replace(change.event.id) { change.event }
                else if (change.event.isMine) pager.refresh()
            is FeedChange.EventRemoved -> pager.remove(change.eventId)
            else -> Unit
        }
    }

    init {
        pager.refresh()
    }

    fun select(filter: EventWhen = this.filter, category: String? = this.category) {
        if (filter == this.filter && category == this.category) return
        this.filter = filter
        this.category = category
        pager.refresh(showLoading = true)
    }

    override fun onCleared() = unregister()
}

class EventDetailViewModel(
    private val eventId: String,
    private val repository: EventsRepository,
    private val sync: FeedSync = FeedSync.shared
) : ViewModel() {
    var state by mutableStateOf<UiState<EventDto>>(UiState.Loading)
        private set
    var cancelled by mutableStateOf(false)
        private set
    var isCancelling by mutableStateOf(false)
        private set
    private val rsvpActions = RsvpActions(repository, sync)
    private val unregister = sync.register { change ->
        if (change is FeedChange.EventSaved && change.event.id == eventId) state = UiState.Content(change.event)
    }

    init {
        load()
    }

    fun load() {
        if (state !is UiState.Content) state = UiState.Loading
        viewModelScope.launch {
            when (val result = repository.get(eventId)) {
                is ApiResult.Success -> state = UiState.Content(result.data)
                is ApiResult.Failure ->
                    if (state is UiState.Content) sync.show(FeedMessage.Error(result.error))
                    else state = UiState.Error(result.error)
            }
        }
    }

    fun rsvp(status: String) {
        state.dataOrNull()?.let { rsvpActions.tap(it, status) }
    }

    fun cancelEvent() {
        if (isCancelling) return
        isCancelling = true
        viewModelScope.launch {
            when (val result = repository.cancel(eventId)) {
                is ApiResult.Success -> {
                    sync.publish(FeedChange.EventRemoved(eventId))
                    sync.show(FeedMessage.Text(R.string.feed_event_cancelled))
                    cancelled = true
                }
                is ApiResult.Failure -> sync.show(FeedMessage.Error(result.error))
            }
            isCancelling = false
        }
    }

    override fun onCleared() = unregister()
}

data class EventDraft(
    val title: String = "",
    val description: String = "",
    val category: String = EventCategoryValues.COMMUNITY,
    val startsAt: Long? = null,
    val endsAt: Long? = null,
    val place: PlaceDto? = null,
    val venueName: String = "",
    val isFree: Boolean = true,
    val priceNote: String = "",
    val visibility: String = EventVisibilityValues.PUBLIC,
    val showGuestList: Boolean = true,
    val coverUrl: String? = null,
    val coverMediaId: String? = null
) {
    fun problem(nowMillis: Long, originalStart: Long?): Int? = when {
        title.trim().length < 3 -> R.string.feed_event_error_title
        startsAt == null -> R.string.feed_event_error_start
        startsAt < nowMillis && startsAt != originalStart -> R.string.feed_event_error_past
        endsAt != null && endsAt <= startsAt -> R.string.feed_event_error_end
        endsAt != null && endsAt - startsAt > 30L * 86_400_000L -> R.string.feed_event_error_long
        else -> null
    }
}

class EventFormViewModel(
    private val eventId: String?,
    private val repository: EventsRepository,
    private val uploader: MediaUploader,
    private val sync: FeedSync = FeedSync.shared,
    private val now: () -> Long = System::currentTimeMillis
) : ViewModel() {
    var state by mutableStateOf<UiState<Unit>>(if (eventId == null) UiState.Content(Unit) else UiState.Loading)
        private set
    var draft by mutableStateOf(EventDraft())
        private set
    var problem by mutableStateOf<Int?>(null)
        private set
    var error by mutableStateOf<AppError?>(null)
        private set
    var coverProgress by mutableStateOf<Float?>(null)
        private set
    var isSaving by mutableStateOf(false)
        private set
    private var original: EventDto? = null
    private var uploadJob: Job? = null

    val isEditing: Boolean get() = eventId != null
    val placeLocked: Boolean get() = original?.place != null

    init {
        load()
    }

    fun load() {
        val id = eventId ?: return
        state = UiState.Loading
        viewModelScope.launch {
            when (val result = repository.get(id)) {
                is ApiResult.Success -> {
                    val event = result.data
                    original = event
                    draft = EventDraft(
                        title = event.title,
                        description = event.description.orEmpty(),
                        category = event.category ?: EventCategoryValues.OTHER,
                        startsAt = RelativeTimeFormatter.parseIsoMillis(event.startsAt),
                        endsAt = event.endsAt?.let(RelativeTimeFormatter::parseIsoMillis),
                        place = event.place,
                        venueName = event.venueName.orEmpty(),
                        isFree = event.isFree,
                        priceNote = event.priceNote.orEmpty(),
                        visibility = event.visibility ?: EventVisibilityValues.PUBLIC,
                        showGuestList = event.showGuestList,
                        coverUrl = event.coverUrl
                    )
                    state = UiState.Content(Unit)
                }
                is ApiResult.Failure -> state = UiState.Error(result.error)
            }
        }
    }

    fun edit(transform: (EventDraft) -> EventDraft) {
        if (isSaving) return
        draft = transform(draft)
        problem = null
        error = null
    }

    fun pickCover(uri: String) {
        uploadJob?.cancel()
        val before = draft
        edit { it.copy(coverUrl = uri, coverMediaId = null) }
        coverProgress = 0f
        uploadJob = viewModelScope.launch {
            val result = uploader.uploadImage(uri, UploadPurpose.EVENT) { value ->
                viewModelScope.launch { coverProgress = coverProgress?.let { maxOf(it, value) } }
            }
            coverProgress = null
            when (result) {
                is ApiResult.Success -> draft = draft.copy(coverMediaId = result.data)
                is ApiResult.Failure -> {
                    draft = draft.copy(coverUrl = before.coverUrl, coverMediaId = before.coverMediaId)
                    error = result.error
                }
            }
        }
    }

    fun save(onSaved: (EventDto) -> Unit) {
        if (isSaving) return
        val d = draft
        problem = d.problem(now(), original?.startsAt?.let(RelativeTimeFormatter::parseIsoMillis))
            ?: if (coverProgress != null) R.string.feed_composer_error_uploading else null
        val startsAt = d.startsAt
        if (problem != null || startsAt == null) return
        error = null
        isSaving = true
        viewModelScope.launch {
            val result = if (eventId == null) {
                repository.create(
                    EventRequestDto(
                        title = d.title.trim(),
                        description = d.description.trim().ifEmpty { null },
                        category = d.category,
                        coverMediaId = d.coverMediaId,
                        startsAt = isoUtc(startsAt),
                        endsAt = d.endsAt?.let(::isoUtc),
                        placeId = d.place?.id,
                        venueName = d.venueName.trim().ifEmpty { null },
                        isFree = d.isFree,
                        priceNote = d.priceNote.trim().takeIf { !d.isFree && it.isNotEmpty() },
                        visibility = d.visibility,
                        showGuestList = d.showGuestList
                    )
                )
            } else {
                repository.update(
                    eventId,
                    UpdateEventRequestDto(
                        title = d.title.trim(),
                        description = d.description.trim(),
                        category = d.category,
                        coverMediaId = d.coverMediaId,
                        startsAt = isoUtc(startsAt),
                        endsAt = d.endsAt?.let(::isoUtc),
                        placeId = d.place?.id,
                        venueName = d.venueName.trim(),
                        isFree = d.isFree,
                        priceNote = if (d.isFree) "" else d.priceNote.trim(),
                        visibility = d.visibility,
                        showGuestList = d.showGuestList
                    )
                )
            }
            when (result) {
                is ApiResult.Success -> {
                    sync.publish(FeedChange.EventSaved(result.data))
                    sync.show(FeedMessage.Text(if (isEditing) R.string.feed_event_updated else R.string.feed_event_created))
                    onSaved(result.data)
                }
                is ApiResult.Failure -> error = result.error
            }
            isSaving = false
        }
    }
}
