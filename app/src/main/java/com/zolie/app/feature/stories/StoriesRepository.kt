package com.zolie.app.feature.stories

import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.api.StoriesApi
import com.zolie.app.core.network.dto.CreateStoryRequestDto
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.HighlightDetailDto
import com.zolie.app.core.network.dto.HighlightDto
import com.zolie.app.core.network.dto.HighlightRequestDto
import com.zolie.app.core.network.dto.MessageDto
import com.zolie.app.core.network.dto.ReactionRequestDto
import com.zolie.app.core.network.dto.StickerAnswerRequestDto
import com.zolie.app.core.network.dto.StickerAnswersPageDto
import com.zolie.app.core.network.dto.StickerDto
import com.zolie.app.core.network.dto.StickerVoteRequestDto
import com.zolie.app.core.network.dto.StoryDto
import com.zolie.app.core.network.dto.StoryReplyRequestDto
import com.zolie.app.core.network.dto.StoryRingDto
import com.zolie.app.core.network.dto.UserSummaryDto
import com.zolie.app.core.network.safeApiCall
import com.zolie.app.core.network.safeEmptyApiCall
import kotlinx.serialization.json.Json

class StoriesRepository(private val api: StoriesApi, private val json: Json) {
    suspend fun rings(): ApiResult<List<StoryRingDto>> = safeApiCall(json) { api.listRings() }

    suspend fun userStories(userId: String): ApiResult<List<StoryDto>> = safeApiCall(json) { api.listUserStories(userId) }

    suspend fun create(request: CreateStoryRequestDto, idempotencyKey: String): ApiResult<StoryDto> =
        safeApiCall(json) { api.createStory(request, idempotencyKey) }

    suspend fun delete(storyId: String): ApiResult<Unit> = safeEmptyApiCall(json) { api.deleteStory(storyId) }

    suspend fun markSeen(storyId: String): ApiResult<Unit> = safeEmptyApiCall(json) { api.markSeen(storyId) }

    suspend fun viewers(storyId: String, cursor: String?): ApiResult<CursorPageDto<UserSummaryDto>> =
        safeApiCall(json) { api.listViewers(storyId, cursor, 30) }

    suspend fun reply(storyId: String, text: String): ApiResult<MessageDto> =
        safeApiCall(json) { api.reply(storyId, StoryReplyRequestDto(text)) }

    suspend fun setReaction(storyId: String, emoji: String?): ApiResult<Any> =
        if (emoji == null) safeEmptyApiCall(json) { api.removeReaction(storyId) }
        else safeApiCall(json) { api.react(storyId, ReactionRequestDto(emoji)) }

    suspend fun vote(storyId: String, stickerId: String, option: Int): ApiResult<StickerDto> =
        safeApiCall(json) { api.voteSticker(storyId, stickerId, StickerVoteRequestDto(option)) }

    suspend fun answer(storyId: String, stickerId: String, text: String?, value: Int?): ApiResult<MessageDto> =
        safeApiCall(json) { api.answerSticker(storyId, stickerId, StickerAnswerRequestDto(text, value)) }

    suspend fun setReminder(storyId: String, stickerId: String, on: Boolean): ApiResult<Unit> =
        safeEmptyApiCall(json) { if (on) api.setReminder(storyId, stickerId) else api.removeReminder(storyId, stickerId) }

    suspend fun stickerAnswers(storyId: String, stickerId: String, cursor: String?): ApiResult<StickerAnswersPageDto> =
        safeApiCall(json) { api.listStickerAnswers(storyId, stickerId, cursor, 30) }

    suspend fun archive(cursor: String?): ApiResult<CursorPageDto<StoryDto>> =
        safeApiCall(json) { api.listArchive(cursor, 30) }

    suspend fun highlights(userId: String): ApiResult<List<HighlightDto>> = safeApiCall(json) { api.listUserHighlights(userId) }

    suspend fun highlight(id: String): ApiResult<HighlightDetailDto> = safeApiCall(json) { api.getHighlight(id) }

    suspend fun createHighlight(title: String, storyIds: List<String>): ApiResult<HighlightDto> =
        safeApiCall(json) { api.createHighlight(HighlightRequestDto(title = title.trim(), coverStoryId = storyIds.firstOrNull(), storyIds = storyIds)) }

    suspend fun renameHighlight(id: String, title: String): ApiResult<HighlightDto> =
        safeApiCall(json) { api.updateHighlight(id, HighlightRequestDto(title = title.trim())) }

    suspend fun deleteHighlight(id: String): ApiResult<Unit> = safeEmptyApiCall(json) { api.deleteHighlight(id) }

    suspend fun addToHighlight(id: String, storyId: String): ApiResult<Unit> = safeEmptyApiCall(json) { api.addHighlightStory(id, storyId) }

    suspend fun removeFromHighlight(id: String, storyId: String): ApiResult<Unit> = safeEmptyApiCall(json) { api.removeHighlightStory(id, storyId) }

    suspend fun setHighlightCover(id: String, storyId: String): ApiResult<HighlightDto> =
        safeApiCall(json) { api.updateHighlight(id, HighlightRequestDto(coverStoryId = storyId)) }
}
