package com.zolie.app

import androidx.lifecycle.viewModelScope
import com.zolie.app.core.network.api.ReelsApi
import com.zolie.app.core.network.api.SoundsApi
import com.zolie.app.core.network.dto.CreateReelRequestDto
import com.zolie.app.core.realtime.RealtimeEvent
import com.zolie.app.feature.clips.ClipTrim
import com.zolie.app.feature.clips.ClipUploadStep
import com.zolie.app.feature.clips.ClipUploadViewModel
import com.zolie.app.feature.clips.ClipsRepository
import com.zolie.app.feature.media.PublishKind
import com.zolie.app.feature.media.VideoProblem
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ClipUploadViewModelTest : MainDispatcherTest() {
    private val fake = FakeApi()
    private val events = MutableSharedFlow<RealtimeEvent>(extraBufferCapacity = 8)
    private val uploads = FakeVideoUploads()

    private fun create(): ClipUploadViewModel {
        val repository = ClipsRepository(fake.api<ReelsApi>(), fake.api<SoundsApi>(), testJson)
        return ClipUploadViewModel(null, uploads, repository, events, center)
    }

    /** A ViewModel with a picked 10 second video. */
    private fun TestScope.trimming(): ClipUploadViewModel {
        val vm = create()
        vm.pick("first")
        runCurrent()
        assertEquals(ClipUploadStep.TRIM, vm.step)
        return vm
    }

    @Test
    fun theStepsGoPickTrimDetails() = test {
        val vm = create()
        var shared = 0
        vm.next()
        vm.backToTrim()
        vm.share { shared++ }
        assertEquals(ClipUploadStep.PICK, vm.step)

        vm.pick("first")
        runCurrent()
        vm.share { shared++ }
        assertEquals(ClipUploadStep.TRIM, vm.step)
        vm.next()
        assertEquals(ClipUploadStep.DETAILS, vm.step)
        vm.backToTrim()
        assertEquals(ClipUploadStep.TRIM, vm.step)

        assertEquals(0, shared)
        assertTrue(center.jobs.value.isEmpty())
        vm.viewModelScope.cancel()
    }

    @Test
    fun sharingHandsOverOnceWithWhatWasChosen() = test {
        fake.on("createReel") { testReel("r1", status = "ready") }
        val published = collectPublished()
        val vm = trimming()
        vm.onTrimChange(2_000, 8_000)
        vm.onCoverChange(4_000)
        vm.next()
        vm.onCaptionChange("  hello  ")
        vm.visibility = "followers"
        var shared = 0

        vm.share { shared++ }
        vm.share { shared++ }

        assertEquals(1, shared)
        assertEquals(PublishKind.CLIP, center.jobs.value.single().kind)
        runCurrent()
        assertEquals(listOf("first"), uploads.uploaded)
        val sent = fake.callsTo("createReel").single().args[0] as CreateReelRequestDto
        assertEquals(
            CreateReelRequestDto(
                "media-first", "hello", "followers", trimStartMs = 2_000, trimEndMs = 8_000, coverTimeMs = 4_000
            ),
            sent
        )
        assertEquals("r1", published.single().contentId)
        vm.viewModelScope.cancel()
    }

    @Test
    fun choosingAnotherVideoReturnsToTrim() = test {
        val vm = trimming()
        vm.onTrimChange(2_000, 8_000)
        vm.next()

        vm.pick("second")
        runCurrent()

        assertEquals(ClipUploadStep.TRIM, vm.step)
        assertEquals("second", vm.clip?.uri)
        assertEquals(ClipTrim(0, 10_000, 0), vm.trim)
        vm.viewModelScope.cancel()
    }

    @Test
    fun aBadPickStaysOnPickAndUploadsNothing() = test {
        val cases = listOf(
            null to VideoProblem.UNREADABLE,
            testVideo(mimeType = "video/quicktime") to VideoProblem.FORMAT,
            testVideo(durationMs = 999) to VideoProblem.TOO_SHORT,
            testVideo(durationMs = 600_001) to VideoProblem.TOO_LONG
        )
        val vm = create()
        for ((video, expected) in cases) {
            uploads.readHandler = { video }
            vm.pick("bad")
            runCurrent()

            assertEquals(ClipUploadStep.PICK, vm.step)
            assertEquals(expected, vm.problem)
            assertNull(vm.clip)
            assertFalse(vm.isReading)
        }
        assertTrue(uploads.uploaded.isEmpty())
        vm.viewModelScope.cancel()
    }

    @Test
    fun aBadReplacementKeepsTheFirstClipAndShowsTheProblem() = test {
        val vm = trimming()
        vm.onTrimChange(2_000, 8_000)
        val trim = vm.trim
        uploads.readHandler = { testVideo(it, sizeBytes = 100L * 1024 * 1024 + 1) }

        vm.pick("second")
        runCurrent()

        assertEquals(ClipUploadStep.TRIM, vm.step)
        assertEquals("first", vm.clip?.uri)
        assertEquals(trim, vm.trim)
        assertEquals(VideoProblem.TOO_LARGE, vm.problem)
        vm.viewModelScope.cancel()
    }
}
