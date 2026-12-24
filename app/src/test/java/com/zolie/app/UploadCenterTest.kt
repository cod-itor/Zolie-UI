package com.zolie.app

import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.feature.media.PublishKind
import com.zolie.app.feature.media.PublishProgress
import com.zolie.app.feature.media.PublishStage
import com.zolie.app.feature.media.Published
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class UploadCenterTest : MainDispatcherTest() {
    private val failure = ApiResult.Failure(AppError.Unexpected("no"))

    /** Work that waits until the test answers it. */
    private class Work {
        var runs = 0
        var cancelled = false
        var answer = CompletableDeferred<ApiResult<String>>()
        lateinit var progress: PublishProgress

        val block: suspend PublishProgress.() -> ApiResult<String> = {
            progress = this
            runs++
            try {
                answer.await()
            } catch (e: kotlinx.coroutines.CancellationException) {
                cancelled = true
                throw e
            }
        }
    }

    private fun job() = center.jobs.value.single()

    @Test
    fun progressIsShownUntilTheServerTakesOver() = test {
        val work = Work()
        center.start(PublishKind.CLIP, work.block)
        assertEquals(PublishStage.Uploading(0f), job().stage)
        runCurrent()

        work.progress.uploading(0.4f)
        assertEquals(PublishStage.Uploading(0.4f), job().stage)
        work.progress.finishing()
        work.progress.uploading(0.9f)

        assertEquals(PublishStage.Finishing, job().stage)
        center.clear()
    }

    @Test
    fun successRemovesTheJobAndSaysWhatWasPublished() = test {
        val published = collectPublished()
        val work = Work()
        center.start(PublishKind.STORY, work.block)
        runCurrent()

        work.answer.complete(ApiResult.Success("s1"))
        runCurrent()

        assertTrue(center.jobs.value.isEmpty())
        assertEquals(listOf(Published(PublishKind.STORY, "s1")), published)
    }

    @Test
    fun retryRunsTheSameWorkAgainAfterAFailure() = test {
        val published = collectPublished()
        val work = Work()
        center.start(PublishKind.POST, work.block)
        runCurrent()
        center.retry(job().id)
        runCurrent()
        assertEquals(1, work.runs)

        work.answer.complete(failure)
        runCurrent()
        assertEquals(PublishStage.Failed(failure.error), job().stage)
        work.answer = CompletableDeferred()
        center.retry(job().id)
        assertEquals(PublishStage.Uploading(0f), job().stage)
        runCurrent()
        work.answer.complete(ApiResult.Success("p1"))
        runCurrent()

        assertEquals(2, work.runs)
        assertEquals(listOf(Published(PublishKind.POST, "p1")), published)
        assertTrue(center.jobs.value.isEmpty())
    }

    @Test
    fun dismissingAnUploadCancelsIt() = test {
        val published = collectPublished()
        val work = Work()
        center.start(PublishKind.CLIP, work.block)
        runCurrent()

        center.dismiss(job().id)
        runCurrent()

        assertTrue(work.cancelled)
        assertTrue(center.jobs.value.isEmpty())
        assertTrue(published.isEmpty())
    }

    @Test
    fun dismissingWhileFinishingOnlyHidesTheJob() = test {
        val published = collectPublished()
        val work = Work()
        center.start(PublishKind.CLIP, work.block)
        runCurrent()
        work.progress.finishing()

        center.dismiss(job().id)
        runCurrent()
        assertTrue(job().hidden)
        assertFalse(work.cancelled)
        work.answer.complete(ApiResult.Success("r1"))
        runCurrent()

        assertEquals(listOf(Published(PublishKind.CLIP, "r1")), published)
        assertTrue(center.jobs.value.isEmpty())
    }

    @Test
    fun aHiddenJobThatFailsShowsAgainAndCanBeDismissed() = test {
        val work = Work()
        center.start(PublishKind.CLIP, work.block)
        runCurrent()
        work.progress.finishing()
        center.dismiss(job().id)

        work.answer.complete(failure)
        runCurrent()
        assertFalse(job().hidden)
        assertTrue(job().stage is PublishStage.Failed)
        center.dismiss(job().id)

        assertTrue(center.jobs.value.isEmpty())
    }

    @Test
    fun clearCancelsEverythingAndPublishesNothing() = test {
        val published = collectPublished()
        val uploading = Work()
        val finishing = Work()
        center.start(PublishKind.CLIP, uploading.block)
        center.start(PublishKind.POST, finishing.block)
        runCurrent()
        finishing.progress.finishing()

        center.clear()
        runCurrent()

        assertTrue(uploading.cancelled)
        assertTrue(finishing.cancelled)
        assertTrue(center.jobs.value.isEmpty())
        assertTrue(published.isEmpty())
    }

    @Test
    fun twoJobsStaySeparate() = test {
        val published = collectPublished()
        val first = Work()
        val second = Work()
        center.start(PublishKind.CLIP, first.block)
        center.start(PublishKind.STORY, second.block)
        runCurrent()

        second.progress.uploading(0.7f)
        assertEquals(
            listOf(PublishStage.Uploading(0f), PublishStage.Uploading(0.7f)),
            center.jobs.value.map { it.stage }
        )
        first.answer.complete(failure)
        second.answer.complete(ApiResult.Success("s1"))
        runCurrent()

        assertEquals(PublishKind.CLIP, job().kind)
        assertTrue(job().stage is PublishStage.Failed)
        assertEquals(listOf(Published(PublishKind.STORY, "s1")), published)
    }
}
