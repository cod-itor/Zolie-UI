package com.zolie.app.feature.clips

import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.dto.CreateReelRequestDto
import com.zolie.app.core.realtime.RealtimeEvent
import com.zolie.app.feature.media.PickedVideo
import com.zolie.app.feature.media.PublishProgress
import com.zolie.app.feature.media.VideoProblem
import com.zolie.app.feature.media.VideoPurpose
import com.zolie.app.feature.media.VideoRefused
import com.zolie.app.feature.media.VideoUploads
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** Uploads and creates one clip, then waits until people can watch it. */
class ClipPublisher(
    private val video: PickedVideo,
    /** The clip without its video id, which is only known after the upload. */
    private val request: (videoMediaId: String) -> CreateReelRequestDto,
    private val uploads: VideoUploads,
    private val repository: ClipsRepository,
    private val events: Flow<RealtimeEvent>
) {
    // Kept across retries, so trying again never uploads or creates the clip twice.
    private var mediaId: String? = null
    private var idempotencyKey = UUID.randomUUID().toString()

    suspend fun publish(progress: PublishProgress): ApiResult<String> {
        val media = mediaId ?: when (val sent = uploads.upload(video, VideoPurpose.CLIP, progress::uploading)) {
            is ApiResult.Success -> sent.data.also { mediaId = it }
            is ApiResult.Failure -> return sent
        }
        progress.finishing()
        return when (val created = repository.create(request(media), idempotencyKey)) {
            is ApiResult.Success -> waitUntilReady(created.data.id, created.data.status)
            is ApiResult.Failure -> {
                // The server answered "no"; asking again is a new request.
                if (created.error is AppError.Api) idempotencyKey = UUID.randomUUID().toString()
                created
            }
        }
    }

    /** Waits for the live "ready" event and also asks every few seconds, in case the event is missed. */
    private suspend fun waitUntilReady(id: String, initial: String?): ApiResult<String> {
        var status = initial
        var wait = 2_000L
        while (status != "ready" && status != "failed") {
            val live = withTimeoutOrNull(wait) {
                events.filterIsInstance<RealtimeEvent.ReelStatus>()
                    .first { it.reelId == id && (it.status == "ready" || it.status == "failed") }.status
            }
            status = live ?: when (val asked = repository.clip(id)) {
                is ApiResult.Success -> asked.data.status
                is ApiResult.Failure -> {
                    if ((asked.error as? AppError.Api)?.status == 404) throw CancellationException("The clip was deleted.")
                    status
                }
            }
            wait = (wait + 1_000L).coerceAtMost(6_000L)
        }
        return if (status == "ready") ApiResult.Success(id) else ApiResult.Failure(VideoRefused(VideoProblem.PROCESSING).toError())
    }
}
