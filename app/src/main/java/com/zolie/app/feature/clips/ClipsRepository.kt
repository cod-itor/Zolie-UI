package com.zolie.app.feature.clips

import com.zolie.app.core.di.AppContainer
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.api.ReelsApi
import com.zolie.app.core.network.api.SoundsApi
import com.zolie.app.core.network.dto.CreateReelRequestDto
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.LikeResponseDto
import com.zolie.app.core.network.dto.ReactionRequestDto
import com.zolie.app.core.network.dto.ReelDto
import com.zolie.app.core.network.dto.ReelViewDto
import com.zolie.app.core.network.dto.ReelViewsRequestDto
import com.zolie.app.core.network.dto.SaveResponseDto
import com.zolie.app.core.network.dto.ShareResponseDto
import com.zolie.app.core.network.dto.SoundDto
import com.zolie.app.core.network.safeApiCall
import com.zolie.app.core.network.safeEmptyApiCall
import kotlinx.serialization.json.Json

class ClipsRepository(
    private val reelsApi: ReelsApi,
    private val soundsApi: SoundsApi,
    private val json: Json
) {
    suspend fun feed(tab: String, cursor: String?): ApiResult<CursorPageDto<ReelDto>> =
        safeApiCall(json) { reelsApi.feed(tab, cursor, PAGE) }

    suspend fun clip(id: String): ApiResult<ReelDto> = safeApiCall(json) { reelsApi.getReel(id) }

    suspend fun delete(id: String): ApiResult<Unit> = safeEmptyApiCall(json) { reelsApi.deleteReel(id) }

    suspend fun react(id: String, reaction: String?): ApiResult<LikeResponseDto> = safeApiCall(json) {
        if (reaction != null) reelsApi.likeReel(id, ReactionRequestDto(reaction)) else reelsApi.unlikeReel(id)
    }

    suspend fun setSaved(id: String, saved: Boolean): ApiResult<SaveResponseDto> =
        safeApiCall(json) { if (saved) reelsApi.saveReel(id) else reelsApi.unsaveReel(id) }

    suspend fun share(id: String): ApiResult<ShareResponseDto> = safeApiCall(json) { reelsApi.shareReel(id) }

    suspend fun recordViews(views: List<ReelViewDto>): ApiResult<Unit> =
        safeEmptyApiCall(json) { reelsApi.recordViews(ReelViewsRequestDto(views)) }

    suspend fun create(request: CreateReelRequestDto, idempotencyKey: String): ApiResult<ReelDto> =
        safeApiCall(json) { reelsApi.createReel(request, idempotencyKey) }

    suspend fun sound(id: String): ApiResult<SoundDto> = safeApiCall(json) { soundsApi.getSound(id) }

    suspend fun soundClips(id: String, cursor: String?): ApiResult<CursorPageDto<ReelDto>> =
        safeApiCall(json) { soundsApi.listReels(id, cursor, 24) }

    private companion object {
        const val PAGE = 10
    }
}

fun AppContainer.clipsRepository() = ClipsRepository(reelsApi, soundsApi, json)
