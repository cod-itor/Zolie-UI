package com.zolie.app.feature.stories

import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zolie.app.R
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.dto.StickerDto
import com.zolie.app.core.network.dto.StoryDto
import com.zolie.app.core.realtime.RealtimeEvent
import com.zolie.app.core.ui.OptimisticToggles
import com.zolie.app.core.ui.UiState
import com.zolie.app.core.ui.dataOrNull
import com.zolie.app.feature.feed.FeedChange
import com.zolie.app.feature.feed.FeedMessage
import com.zolie.app.feature.feed.FeedRealtime
import com.zolie.app.feature.feed.FeedSync
import com.zolie.app.feature.feed.hasCode
import kotlinx.coroutines.launch

/**
 * One group of stories played in a row: a person's current stories, a highlight or the archive.
 * [tracksSeen] is off for highlights and the archive.
 */
data class StoryGroup(
    val key: String,
    val userId: String? = null,
    val tracksSeen: Boolean = true,
    val highlightId: String? = null,
    val load: suspend () -> ApiResult<List<StoryDto>>
)

class StoryViewerViewModel(
    private val groups: List<StoryGroup>,
    startGroup: Int,
    private val startStoryId: String? = null,
    private val repository: StoriesRepository,
    realtime: FeedRealtime = FeedRealtime.None,
    private val sync: FeedSync = FeedSync.shared
) : ViewModel() {
    var groupIndex by mutableIntStateOf(startGroup.coerceIn(0, groups.lastIndex.coerceAtLeast(0)))
        private set
    var storyIndex by mutableIntStateOf(0)
        private set
    var finished by mutableStateOf(groups.isEmpty())
        private set
    var isReplying by mutableStateOf(false)
        private set
    var replyDraft by mutableStateOf("")

    private val states = mutableStateMapOf<String, UiState<List<StoryDto>>>()
    private val loading = mutableSetOf<String>()
    private val seen = mutableSetOf<String>()
    private val toggles = OptimisticToggles<String>(sync.scope)

    val group: StoryGroup? get() = groups.getOrNull(groupIndex)
    val state: UiState<List<StoryDto>> get() = group?.let { states[it.key] } ?: UiState.Loading
    val stories: List<StoryDto> get() = state.dataOrNull().orEmpty()
    val story: StoryDto? get() = stories.getOrNull(storyIndex)
    val nextStory: StoryDto? get() = stories.getOrNull(storyIndex + 1)
        ?: groups.getOrNull(groupIndex + 1)?.let { states[it.key]?.dataOrNull()?.firstOrNull() }
    val hasPreviousGroup: Boolean get() = groupIndex > 0
    val hasNextGroup: Boolean get() = groupIndex < groups.lastIndex

    init {
        if (groups.isNotEmpty()) openGroup(groupIndex, fromEnd = false)
        viewModelScope.launch {
            realtime.events.collect { if (it is RealtimeEvent.StoryRemoved) dropStory(it.storyId) }
        }
    }

    private fun openGroup(index: Int, fromEnd: Boolean) {
        groupIndex = index
        storyIndex = 0
        replyDraft = ""
        val current = groups[index]
        val loaded = states[current.key]?.dataOrNull()
        if (loaded != null) place(loaded, fromEnd) else load(index, fromEnd)
        if (index < groups.lastIndex && states[groups[index + 1].key] == null) load(index + 1, false)
    }

    private fun load(index: Int, fromEnd: Boolean) {
        val target = groups[index]
        if (!loading.add(target.key)) return
        states[target.key] = UiState.Loading
        viewModelScope.launch {
            val result = target.load()
            loading -= target.key
            when (result) {
                is ApiResult.Success -> {
                    states[target.key] = if (result.data.isEmpty()) UiState.Empty else UiState.Content(result.data)
                    if (groupIndex == index) {
                        if (result.data.isEmpty()) nextGroup() else place(result.data, fromEnd)
                    }
                }
                is ApiResult.Failure -> states[target.key] = UiState.Error(result.error)
            }
        }
    }

    private fun place(list: List<StoryDto>, fromEnd: Boolean) {
        val requested = startStoryId?.let { id -> list.indexOfFirst { it.id == id } } ?: -1
        storyIndex = when {
            fromEnd -> list.lastIndex
            requested >= 0 -> requested
            group?.tracksSeen == true -> firstUnseenIndex(list)
            else -> 0
        }
        markSeen()
    }

    fun retry() = load(groupIndex, fromEnd = false)

    fun next() {
        if (storyIndex < stories.lastIndex) {
            storyIndex++
            markSeen()
        } else {
            nextGroup()
        }
    }

    fun previous() {
        if (storyIndex > 0) {
            storyIndex--
            markSeen()
        } else if (hasPreviousGroup) {
            openGroup(groupIndex - 1, fromEnd = true)
        }
    }

    fun nextGroup() {
        if (hasNextGroup) openGroup(groupIndex + 1, fromEnd = false) else finished = true
    }

    fun previousGroup() {
        if (hasPreviousGroup) openGroup(groupIndex - 1, fromEnd = false)
    }

    private fun markSeen() {
        val current = story ?: return
        val owner = group ?: return
        if (!owner.tracksSeen || current.isMine || current.seen || !seen.add(current.id)) return
        updateStory(current.id) { it.copy(seen = true) }
        owner.userId?.let { sync.publish(FeedChange.StorySeen(it, stories.any { s -> !s.seen })) }
        sync.scope.launch {
            // Not worth interrupting the story for: it is sent again the next time it is opened.
            if (repository.markSeen(current.id) is ApiResult.Failure) {
                seen -= current.id
                updateStory(current.id) { it.copy(seen = false) }
                owner.userId?.let { sync.publish(FeedChange.StorySeen(it, hasUnseen = true)) }
            }
        }
    }

    fun react(emoji: String) {
        val current = story ?: return
        val before = current.myReaction
        val next = emoji.takeIf { it != before }
        toggles.toggle(
            key = "react:${current.id}",
            current = before,
            optimistic = next,
            apply = { value -> updateStory(current.id) { it.copy(myReaction = value) } },
            request = { repository.setReaction(current.id, next) },
            onError = ::showError
        )
    }

    fun sendReply(onSent: () -> Unit) {
        val current = story ?: return
        val text = replyDraft.trim()
        if (text.isEmpty() || isReplying) return
        isReplying = true
        viewModelScope.launch {
            when (val result = repository.reply(current.id, text)) {
                is ApiResult.Success -> {
                    replyDraft = ""
                    sync.show(FeedMessage.Text(R.string.story_reply_sent))
                    onSent()
                }
                is ApiResult.Failure -> showError(result.error)
            }
            isReplying = false
        }
    }

    fun vote(sticker: StickerDto, option: Int) {
        val current = story ?: return
        if (current.isMine || sticker.myOption != null || sticker.answered) return
        toggles.toggle(
            key = "sticker:${sticker.id}",
            current = sticker,
            optimistic = sticker.copy(myOption = option, answered = true),
            apply = { value -> updateSticker(current.id, value) },
            request = {
                val result = repository.vote(current.id, sticker.id, option)
                if (result is ApiResult.Success) updateSticker(current.id, result.data)
                result
            },
            onError = { onAnswerError(current.id, sticker, it) }
        )
    }

    fun answer(sticker: StickerDto, text: String? = null, value: Int? = null) {
        val current = story ?: return
        if (current.isMine || sticker.answered) return
        toggles.toggle(
            key = "sticker:${sticker.id}",
            current = sticker,
            optimistic = sticker.copy(answered = true),
            apply = { updateSticker(current.id, it) },
            request = { repository.answer(current.id, sticker.id, text?.trim(), value) },
            onError = { onAnswerError(current.id, sticker, it) }
        )
    }

    private fun onAnswerError(storyId: String, sticker: StickerDto, error: AppError) {
        if (error.hasCode("ALREADY_ANSWERED")) updateSticker(storyId, sticker.copy(answered = true))
        showError(error)
    }

    fun toggleReminder(sticker: StickerDto) {
        val current = story ?: return
        val set = sticker.reminderSet
        toggles.toggle(
            key = "sticker:${sticker.id}",
            current = set,
            optimistic = !set,
            apply = { updateSticker(current.id, sticker.copy(reminderSet = it)) },
            request = {
                val result = repository.setReminder(current.id, sticker.id, !set)
                if (result is ApiResult.Success && !set) sync.show(FeedMessage.Text(R.string.feed_story_reminder_set))
                result
            },
            onError = ::showError
        )
    }

    fun delete(storyId: String) {
        if (toggles.isBusy("delete:$storyId")) return
        toggles.toggle(
            key = "delete:$storyId",
            current = Unit,
            optimistic = Unit,
            apply = {},
            request = {
                val result = repository.delete(storyId)
                if (result is ApiResult.Success) {
                    sync.show(FeedMessage.Text(R.string.feed_story_deleted))
                    dropStory(storyId)
                    sync.publish(FeedChange.StoriesChanged)
                }
                result
            },
            onError = ::showError
        )
    }

    private fun dropStory(storyId: String) {
        val (key, list) = states.entries
            .firstNotNullOfOrNull { (key, value) -> value.dataOrNull()?.takeIf { l -> l.any { it.id == storyId } }?.let { key to it } }
            ?: return
        val rest = list.filterNot { it.id == storyId }
        val removedIndex = list.indexOfFirst { it.id == storyId }
        states[key] = if (rest.isEmpty()) UiState.Empty else UiState.Content(rest)
        if (group?.key != key) return
        when {
            removedIndex < storyIndex -> storyIndex--
            rest.isEmpty() || storyIndex > rest.lastIndex -> nextGroup()
            else -> markSeen()
        }
    }

    private fun updateStory(storyId: String, transform: (StoryDto) -> StoryDto) {
        states.entries.toList().forEach { (key, value) ->
            val list = value.dataOrNull() ?: return@forEach
            if (list.any { it.id == storyId }) {
                states[key] = UiState.Content(list.map { if (it.id == storyId) transform(it) else it })
            }
        }
    }

    private fun updateSticker(storyId: String, sticker: StickerDto) = updateStory(storyId) { story ->
        story.copy(stickers = story.stickers.map { if (it.id == sticker.id) sticker else it })
    }

    private fun showError(error: AppError) = sync.show(FeedMessage.Error(error))

    var highlightBusy by mutableStateOf(false)
        private set

    private fun highlightAction(request: suspend () -> ApiResult<*>, @StringRes done: Int, onSuccess: () -> Unit = {}) {
        if (highlightBusy) return
        highlightBusy = true
        viewModelScope.launch {
            when (val result = request()) {
                is ApiResult.Success -> {
                    onSuccess()
                    sync.show(FeedMessage.Text(done))
                    sync.publish(FeedChange.StoriesChanged)
                }
                is ApiResult.Failure -> showError(result.error)
            }
            highlightBusy = false
        }
    }

    fun removeFromHighlight(storyId: String) {
        val highlightId = group?.highlightId ?: return
        highlightAction({ repository.removeFromHighlight(highlightId, storyId) }, R.string.highlight_removed) { dropStory(storyId) }
    }

    fun makeCover(storyId: String) {
        val highlightId = group?.highlightId ?: return
        highlightAction({ repository.setHighlightCover(highlightId, storyId) }, R.string.highlight_cover_changed)
    }

    fun addStoriesToCurrent(storyIds: List<String>) {
        val current = group ?: return
        val highlightId = current.highlightId ?: return
        highlightAction({ addAll(highlightId, storyIds) }, R.string.highlight_added) {
            states.remove(current.key)
            load(groupIndex, fromEnd = false)
        }
    }

    fun addToHighlight(highlightId: String, storyId: String, onDone: () -> Unit) =
        highlightAction({ repository.addToHighlight(highlightId, storyId) }, R.string.highlight_added, onDone)

    fun createHighlightWith(title: String, storyId: String, onDone: () -> Unit) =
        highlightAction({ repository.createHighlight(title, listOf(storyId)) }, R.string.highlight_added, onDone)

    private suspend fun addAll(highlightId: String, storyIds: List<String>): ApiResult<Unit> {
        storyIds.forEach { id ->
            val result = repository.addToHighlight(highlightId, id)
            if (result is ApiResult.Failure) return result
        }
        return ApiResult.Success(Unit)
    }
}
