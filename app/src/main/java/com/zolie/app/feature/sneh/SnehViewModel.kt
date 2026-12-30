package com.zolie.app.feature.sneh

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zolie.app.R
import com.zolie.app.core.network.ApiErrorCode
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.DatingCardDto
import com.zolie.app.core.network.dto.DatingLikeDto
import com.zolie.app.core.network.dto.DatingMatchDto
import com.zolie.app.core.network.dto.NotificationTypeValues
import com.zolie.app.core.network.dto.ReceivedLikeDto
import com.zolie.app.core.realtime.RealtimeEvent
import com.zolie.app.core.ui.CursorPager
import com.zolie.app.core.ui.UiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

enum class SnehSection {
    PICKS,
    LIKES,
    MATCHES
}

class SnehViewModel(
    private val repository: SnehRepository,
    private val events: Flow<RealtimeEvent>,
    private val locationRefresher: SnehLocationRefresher? = null,
    private val now: () -> Long = System::currentTimeMillis
) : ViewModel() {
    var gate by mutableStateOf<UiState<SnehGate>>(UiState.Loading)
        private set
    var isTurningOn by mutableStateOf(false)
        private set
    var deck by mutableStateOf<UiState<SnehDeck>>(UiState.Loading)
        private set
    var likesCount by mutableStateOf<Long?>(null)
        private set

    /** Picks per day: the server can allow more than the usual 5, so this is the most picks seen left so far. */
    var dailyPicks by mutableStateOf(SnehLimits.DAILY_PICKS)
        private set
    var likesCountFailed by mutableStateOf(false)
        private set
    var celebration by mutableStateOf<SnehCelebration?>(null)
        private set
    var introTarget by mutableStateOf<SnehIntroTarget?>(null)
        private set
    var isSendingIntro by mutableStateOf(false)
        private set
    var introError by mutableStateOf<AppError?>(null)
        private set

    private val hiddenUserIds = mutableSetOf<String>()
    private val hiddenMatchIds = mutableSetOf<String>()
    private val inFlightUserIds = mutableSetOf<String>()

    val likes = CursorPager<ReceivedLikeDto, String>(viewModelScope, key = { it.profile.userId }) { cursor ->
        repository.receivedLikes(cursor).withoutHidden { it.profile.userId in hiddenUserIds }
    }
    val intros = CursorPager<ReceivedLikeDto, String>(viewModelScope, key = { it.profile.userId }) { cursor ->
        repository.receivedIntros(cursor).withoutHidden { it.profile.userId in hiddenUserIds }
    }
    val matches = CursorPager<DatingMatchDto, String>(viewModelScope, key = { it.id }) { cursor ->
        repository.matches(cursor).withoutHidden { it.id in hiddenMatchIds }
    }

    private val noticeChannel = Channel<SnehNotice>(Channel.BUFFERED)
    val notices: Flow<SnehNotice> = noticeChannel.receiveAsFlow()

    private var stack: SnehDeck? = null
    private var refreshedAt = 0L
    private var locationRefreshedAt: Long? = null
    private var locationJob: Job? = null
    private var isStale = false
    private var gateJob: Job? = null
    private var deckJob: Job? = null
    private var countJob: Job? = null

    init {
        viewModelScope.launch { events.collect(::onRealtimeEvent) }
    }

    fun enter() {
        if (isStale) {
            isStale = false
            stack = null
            deck = UiState.Loading
            gate = UiState.Loading
            loadGate()
            return
        }
        if (gateJob?.isActive == true) return
        if (gate !is UiState.Content || now() - refreshedAt >= REFRESH_AFTER_MS) loadGate()
    }

    fun loadGate() {
        gateJob?.cancel()
        if (gate !is UiState.Content) gate = UiState.Loading
        gateJob = viewModelScope.launch {
            when (val result = repository.eligibility()) {
                is ApiResult.Success -> applyGate(result.data.toGate())
                is ApiResult.Failure ->
                    if (gate is UiState.Content) notify(SnehNotice.Failure(result.error)) else gate = UiState.Error(result.error)
            }
        }
    }

    fun onProfileChanged() {
        isStale = true
    }

    fun show(section: SnehSection) {
        when (section) {
            SnehSection.PICKS -> Unit
            SnehSection.LIKES -> if (isActive()) refreshReceived()
            SnehSection.MATCHES -> matches.refreshQuietly()
        }
    }

    fun turnOn() {
        if (isTurningOn) return
        isTurningOn = true
        viewModelScope.launch {
            when (val result = repository.setStatus(SnehStatus.ON)) {
                is ApiResult.Success -> {
                    notify(SnehNotice.Text(R.string.sneh_notice_turned_on))
                    applyGate(SnehGate.ACTIVE)
                }
                is ApiResult.Failure -> notify(SnehNotice.Failure(result.error))
            }
            isTurningOn = false
        }
    }

    fun loadDeck(showLoading: Boolean = deck !is UiState.Content, refreshLocation: Boolean = false) {
        deckJob?.cancel()
        if (showLoading) deck = UiState.Loading
        deckJob = viewModelScope.launch { fetchDeck() }
        refreshLocationInBackground(force = refreshLocation)
    }

    private suspend fun fetchDeck() {
        when (val result = repository.discovery(DISCOVERY_LIMIT)) {
            is ApiResult.Success -> {
                dailyPicks = maxOf(dailyPicks, result.data.picksLeft)
                stack = result.data.toDeck(hiddenUserIds, inFlightUserIds)
                publishDeck()
            }
            is ApiResult.Failure ->
                if (deck is UiState.Content) notify(SnehNotice.Failure(result.error)) else deck = UiState.Error(result.error)
        }
    }

    /**
     * Saves the phone's current location without holding up the cards (a location fix can take many seconds).
     * When a new location was saved and nobody was showing, the cards are loaded again for the new place.
     */
    private fun refreshLocationInBackground(force: Boolean) {
        val refresher = locationRefresher ?: return
        if (locationJob?.isActive == true) return
        val last = locationRefreshedAt
        if (!force && last != null && now() - last < LOCATION_REFRESH_MS) return
        locationRefreshedAt = now()
        locationJob = viewModelScope.launch {
            val saved = withTimeoutOrNull(LOCATION_TIMEOUT_MS) { refresher.refresh() } == true
            if (!saved) return@launch
            deckJob?.join()
            if (stack?.stage != SnehDeckStage.CARDS) {
                deckJob = viewModelScope.launch { fetchDeck() }
            }
        }
    }

    fun loadLikesCount() {
        countJob?.cancel()
        countJob = viewModelScope.launch {
            when (val result = repository.receivedLikeCount()) {
                is ApiResult.Success -> {
                    likesCount = result.data.count
                    likesCountFailed = false
                }
                is ApiResult.Failure -> likesCountFailed = true
            }
        }
    }

    fun decide(card: DatingCardDto, like: Boolean): Boolean {
        if (stack?.cards?.any { it.userId == card.userId } != true) return false
        return act(card, like)
    }

    fun answer(received: ReceivedLikeDto, accept: Boolean): Boolean = act(received.profile, accept)

    fun openIntro(card: DatingCardDto, promptAnswerId: String? = null) {
        introError = null
        introTarget = SnehIntroTarget(card, promptAnswerId)
    }

    fun closeIntro() {
        if (isSendingIntro) return
        introTarget = null
        introError = null
    }

    fun sendIntro(message: String, promptAnswerId: String?) {
        val card = introTarget?.card ?: return
        val text = message.trim()
        if (isSendingIntro || text.isEmpty() || text.length > SnehLimits.INTRO) return
        if (!inFlightUserIds.add(card.userId)) return
        isSendingIntro = true
        introError = null
        viewModelScope.launch {
            val result = repository.sendIntro(card.userId, text, promptAnswerId)
            inFlightUserIds -= card.userId
            isSendingIntro = false
            when (result) {
                is ApiResult.Success -> {
                    introTarget = null
                    val removed = hide(card.userId)
                    if (result.data.matched) {
                        if (removed.deckCard != null) changePicksLeft(1)
                        celebrate(card, result.data)
                    } else {
                        notify(SnehNotice.Text(R.string.sneh_notice_intro_sent, listOf(card.displayName)))
                    }
                    afterDecision()
                }
                is ApiResult.Failure -> onIntroFailed(card, result.error)
            }
        }
    }

    fun unmatch(match: DatingMatchDto) {
        if (!hiddenMatchIds.add(match.id)) return
        val removed = matches.takeOut { it.id == match.id }
        viewModelScope.launch {
            val result = repository.unmatch(match.id)
            val error = (result as? ApiResult.Failure)?.error
            if (error == null || error.apiCode == ApiErrorCode.NOT_FOUND) {
                notify(SnehNotice.Text(R.string.sneh_notice_unmatched, listOf(match.profile.displayName)))
                matches.refillIfDrained()
            } else {
                hiddenMatchIds -= match.id
                matches.putBack(removed)
                notify(SnehNotice.Failure(error))
            }
        }
    }

    fun dismissCelebration() {
        celebration = null
    }

    private fun applyGate(next: SnehGate) {
        gate = UiState.Content(next)
        refreshedAt = now()
        if (next == SnehGate.ACTIVE) {
            loadDeck()
            loadLikesCount()
        }
    }

    private fun isActive(): Boolean = (gate as? UiState.Content)?.data == SnehGate.ACTIVE

    private fun publishDeck() {
        val current = stack ?: return
        deck = if (current.stage == SnehDeckStage.CARDS && current.cards.isEmpty()) {
            UiState.Loading
        } else {
            UiState.Content(current)
        }
    }

    private fun act(card: DatingCardDto, like: Boolean): Boolean {
        val userId = card.userId
        if (!inFlightUserIds.add(userId)) return false
        val removed = hide(userId)
        viewModelScope.launch {
            val result = respond(userId, like)
            inFlightUserIds -= userId
            when (result) {
                is ApiResult.Success -> {
                    if (result.data.matched) {
                        if (removed.deckCard != null) changePicksLeft(1)
                        celebrate(card, result.data)
                    } else if (like && removed.wasReceived) {
                        notify(SnehNotice.Text(R.string.sneh_notice_liked, listOf(card.displayName)))
                    }
                    afterDecision()
                }
                is ApiResult.Failure -> onDecisionFailed(card, result.error, removed)
            }
        }
        return true
    }

    private suspend fun respond(userId: String, like: Boolean): ApiResult<DatingLikeDto> =
        if (like) {
            repository.like(userId)
        } else {
            when (val result = repository.pass(userId)) {
                is ApiResult.Success -> ApiResult.Success(DatingLikeDto())
                is ApiResult.Failure -> result
            }
        }

    private fun onDecisionFailed(card: DatingCardDto, error: AppError, removed: RemovedPerson) {
        when (error.apiCode) {
            SnehErrorCode.ALREADY_ACTED -> {
                notify(SnehNotice.Text(R.string.sneh_notice_already_decided, listOf(card.displayName)))
                afterDecision()
            }
            ApiErrorCode.NOT_FOUND -> {
                notify(SnehNotice.Text(R.string.sneh_notice_gone, listOf(card.displayName)))
                afterDecision()
            }
            SnehErrorCode.DAILY_PICKS_USED -> {
                hiddenUserIds -= card.userId
                notify(SnehNotice.Failure(error))
                loadDeck(showLoading = true)
            }
            else -> {
                restore(card.userId, removed)
                notify(SnehNotice.Failure(error))
                if (error.closesGate()) loadGate()
            }
        }
    }

    private fun onIntroFailed(card: DatingCardDto, error: AppError) {
        when {
            error.apiCode == SnehErrorCode.INTRO_ALREADY_SENT -> {
                introTarget = null
                hide(card.userId)
                notify(SnehNotice.Text(R.string.sneh_notice_intro_already, listOf(card.displayName)))
                afterDecision()
            }
            error.apiCode == SnehErrorCode.ALREADY_ACTED -> {
                introTarget = null
                hide(card.userId)
                notify(SnehNotice.Text(R.string.sneh_notice_already_decided, listOf(card.displayName)))
                afterDecision()
            }
            error.apiCode == ApiErrorCode.NOT_FOUND -> {
                introTarget = null
                hide(card.userId)
                notify(SnehNotice.Text(R.string.sneh_notice_gone, listOf(card.displayName)))
                afterDecision()
            }
            error.apiCode == SnehErrorCode.DAILY_PICKS_USED -> {
                introTarget = null
                notify(SnehNotice.Failure(error))
                loadDeck(showLoading = true)
            }
            error.closesGate() -> {
                introTarget = null
                notify(SnehNotice.Failure(error))
                loadGate()
            }
            else -> introError = error
        }
    }

    private fun afterDecision() {
        loadLikesCount()
        likes.refillIfDrained()
        intros.refillIfDrained()
        val current = stack
        if (current != null && current.stage == SnehDeckStage.CARDS && current.cards.isEmpty() && inFlightUserIds.isEmpty()) {
            loadDeck(showLoading = true)
        }
    }

    private fun celebrate(card: DatingCardDto, like: DatingLikeDto) {
        celebration = SnehCelebration(card, like.conversationId)
        matches.refreshQuietly()
    }

    private fun hide(userId: String): RemovedPerson {
        hiddenUserIds += userId
        val current = stack
        val index = current?.cards?.indexOfFirst { it.userId == userId } ?: -1
        val deckCard = if (current != null && index >= 0) IndexedValue(index, current.cards[index]) else null
        if (current != null && deckCard != null) {
            stack = current.copy(
                cards = current.cards.filterNot { it.userId == userId },
                picksLeft = (current.picksLeft - 1).coerceAtLeast(0)
            )
            publishDeck()
        }
        return RemovedPerson(
            deckCard = deckCard,
            like = likes.takeOut { it.profile.userId == userId },
            intro = intros.takeOut { it.profile.userId == userId }
        )
    }

    private fun restore(userId: String, removed: RemovedPerson) {
        hiddenUserIds -= userId
        val current = stack
        val entry = removed.deckCard
        if (current != null && entry != null && current.cards.none { it.userId == userId }) {
            val cards = current.cards.toMutableList().apply { add(entry.index.coerceAtMost(size), entry.value) }
            stack = current.copy(
                cards = cards,
                stage = SnehDeckStage.CARDS,
                picksLeft = (current.picksLeft + 1).coerceAtMost(dailyPicks),
                restoredCount = current.restoredCount + 1
            )
            publishDeck()
        }
        likes.putBack(removed.like)
        intros.putBack(removed.intro)
    }

    private fun changePicksLeft(delta: Int) {
        val current = stack ?: return
        stack = current.copy(picksLeft = (current.picksLeft + delta).coerceIn(0, dailyPicks))
        publishDeck()
    }

    private fun refreshReceived() {
        likes.refreshQuietly()
        intros.refreshQuietly()
        loadLikesCount()
    }

    private fun onRealtimeEvent(event: RealtimeEvent) {
        when (event) {
            is RealtimeEvent.Notification -> when (event.notification.type) {
                NotificationTypeValues.MATCH -> {
                    if (isActive()) refreshReceived()
                    if (gate is UiState.Content) matches.refreshQuietly()
                }
                NotificationTypeValues.DATING_INTRO -> if (isActive()) refreshReceived()
            }
            is RealtimeEvent.ConversationChanged ->
                if (event.change == CONVERSATION_REMOVED) matches.takeOut { it.conversationId == event.conversationId }
            else -> Unit
        }
    }

    private fun notify(notice: SnehNotice) {
        noticeChannel.trySend(notice)
    }

    private fun AppError.closesGate(): Boolean =
        apiCode == SnehErrorCode.DATING_PROFILE_REQUIRED || apiCode == ApiErrorCode.UNDER_18

    private class RemovedPerson(
        val deckCard: IndexedValue<DatingCardDto>?,
        val like: IndexedValue<ReceivedLikeDto>?,
        val intro: IndexedValue<ReceivedLikeDto>?
    ) {
        val wasReceived: Boolean get() = like != null || intro != null
    }

    private companion object {
        const val DISCOVERY_LIMIT = 10
        const val LOCATION_REFRESH_MS = 30 * 60_000L
        const val LOCATION_TIMEOUT_MS = 35_000L
        const val REFRESH_AFTER_MS = 60_000L
        const val CONVERSATION_REMOVED = "removed"
    }
}

private fun <T> ApiResult<CursorPageDto<T>>.withoutHidden(isHidden: (T) -> Boolean): ApiResult<CursorPageDto<T>> =
    when (this) {
        is ApiResult.Success -> ApiResult.Success(data.copy(items = data.items.filterNot(isHidden)))
        is ApiResult.Failure -> this
    }

private fun <T, K> CursorPager<T, K>.refreshQuietly() {
    refresh(showLoading = items.isEmpty() && state !is UiState.Empty)
}

private fun <T, K> CursorPager<T, K>.refillIfDrained() {
    if (state is UiState.Empty && !endReached) refresh()
}

private fun <T, K> CursorPager<T, K>.takeOut(matching: (T) -> Boolean): IndexedValue<T>? {
    val index = items.indexOfFirst(matching)
    if (index < 0) return null
    val item = items[index]
    update { list -> list.filterNot(matching) }
    return IndexedValue(index, item)
}

private fun <T, K> CursorPager<T, K>.putBack(entry: IndexedValue<T>?) {
    if (entry == null) return
    update { list ->
        if (entry.value in list) list else list.toMutableList().apply { add(entry.index.coerceAtMost(size), entry.value) }
    }
}
