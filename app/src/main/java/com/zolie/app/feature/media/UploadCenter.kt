package com.zolie.app.feature.media

import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class PublishKind { CLIP, POST, STORY }

sealed interface PublishStage {
    data class Uploading(val progress: Float) : PublishStage

    /** Everything is sent; the server is creating or preparing it. */
    data object Finishing : PublishStage
    data class Failed(val error: AppError) : PublishStage
}

data class PublishJob(val id: String, val kind: PublishKind, val stage: PublishStage, val hidden: Boolean = false)

/** Something that is now live, for the "Posted" message with its "View" button. */
data class Published(val kind: PublishKind, val contentId: String)

interface PublishProgress {
    /** 0..1, from any thread. */
    fun uploading(progress: Float)
    fun finishing()
}

/**
 * Finishes sharing a clip, post or story after its screen is closed, so people can keep browsing.
 * The work keeps its own state: running it again after a failure goes on where it stopped.
 */
class UploadCenter(val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)) {
    private class Running(val work: suspend PublishProgress.() -> ApiResult<String>) {
        var job: Job? = null
    }

    private val running = HashMap<String, Running>()
    private val _jobs = MutableStateFlow<List<PublishJob>>(emptyList())
    val jobs: StateFlow<List<PublishJob>> = _jobs.asStateFlow()
    private val _published = Channel<Published>(Channel.BUFFERED)
    val published: Flow<Published> = _published.receiveAsFlow()

    /** [work] returns the id of what was shared. */
    fun start(kind: PublishKind, work: suspend PublishProgress.() -> ApiResult<String>) {
        val id = UUID.randomUUID().toString()
        running[id] = Running(work)
        _jobs.update { it + PublishJob(id, kind, PublishStage.Uploading(0f)) }
        run(id, kind)
    }

    fun retry(id: String) {
        val job = _jobs.value.firstOrNull { it.id == id && it.stage is PublishStage.Failed } ?: return
        change(id) { it.copy(stage = PublishStage.Uploading(0f)) }
        run(id, job.kind)
    }

    /** Stops an upload, forgets a failure, or only hides what the server is already working on. */
    fun dismiss(id: String) {
        when (_jobs.value.firstOrNull { it.id == id }?.stage) {
            null -> Unit
            PublishStage.Finishing -> change(id) { it.copy(hidden = true) }
            else -> {
                running.remove(id)?.job?.cancel()
                remove(id)
            }
        }
    }

    fun announce(published: Published) {
        _published.trySend(published)
    }

    /** Signing out must not leave one person's upload to finish as another. */
    fun clear() {
        running.values.forEach { it.job?.cancel() }
        running.clear()
        _jobs.value = emptyList()
    }

    private fun run(id: String, kind: PublishKind) {
        val entry = running[id] ?: return
        val progress = object : PublishProgress {
            override fun uploading(progress: Float) = change(id) {
                if (it.stage is PublishStage.Uploading) it.copy(stage = PublishStage.Uploading(progress)) else it
            }

            override fun finishing() = change(id) { it.copy(stage = PublishStage.Finishing) }
        }
        entry.job = scope.launch {
            val result = try {
                entry.work(progress)
            } catch (e: CancellationException) {
                running.remove(id)
                remove(id)
                throw e
            }
            when (result) {
                is ApiResult.Success -> {
                    running.remove(id)
                    remove(id)
                    announce(Published(kind, result.data))
                }
                is ApiResult.Failure -> change(id) { it.copy(stage = PublishStage.Failed(result.error), hidden = false) }
            }
        }
    }

    private fun change(id: String, transform: (PublishJob) -> PublishJob) =
        _jobs.update { jobs -> jobs.map { if (it.id == id) transform(it) else it } }

    private fun remove(id: String) = _jobs.update { jobs -> jobs.filterNot { it.id == id } }
}
