package com.zolie.app

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.MutableState
import androidx.lifecycle.viewModelScope
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.api.ReelsApi
import com.zolie.app.core.network.api.SoundsApi
import com.zolie.app.core.network.dto.MediaResponseDto
import com.zolie.app.core.realtime.RealtimeEvent
import com.zolie.app.feature.clips.ClipTrim
import com.zolie.app.feature.clips.ClipUploadStep
import com.zolie.app.feature.clips.ClipUploadViewModel
import com.zolie.app.feature.clips.ClipUploads
import com.zolie.app.feature.clips.ClipsRepository
import com.zolie.app.feature.clips.PickedClip
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ClipUploadViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val fake = FakeApi()
    private val events = MutableSharedFlow<RealtimeEvent>(extraBufferCapacity = 8)
    private val uploads = FakeUploads()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /**
     * A ViewModel that already has a picked video. android.net.Uri cannot be created in a JVM test,
     * so the state that pick() would set is put in place directly.
     */
    private fun editing(): ClipUploadViewModel {
        val repository = ClipsRepository(fake.api<ReelsApi>(), fake.api<SoundsApi>(), testJson)
        val vm = ClipUploadViewModel(null, uploads, repository, events)
        vm.setState("clip", pickedWithoutUri(durationMs = 10_000))
        vm.setState("trim", ClipTrim(0, 10_000, 0))
        vm.setState("step", ClipUploadStep.Edit)
        return vm
    }

    @Suppress("UNCHECKED_CAST")
    private fun ClipUploadViewModel.setState(name: String, value: Any) {
        val field = ClipUploadViewModel::class.java.getDeclaredField("$name\$delegate").apply { isAccessible = true }
        (field.get(this) as MutableState<Any>).value = value
    }

    private fun pickedWithoutUri(durationMs: Int): PickedClip {
        val unsafeClass = Class.forName("sun.misc.Unsafe")
        val unsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
        val clip = unsafeClass.getMethod("allocateInstance", Class::class.java).invoke(unsafe, PickedClip::class.java) as PickedClip
        PickedClip::class.java.getDeclaredField("durationMs").apply { isAccessible = true }.setInt(clip, durationMs)
        return clip
    }

    private fun keys() = fake.callsTo("createReel").map { it.args[1] as String }

    @Test
    fun retryAfterALostConnectionDoesNotUploadAgainAndKeepsTheKey() = runTest(dispatcher) {
        fake.on("createReel") {
            if (keys().size == 1) throw IOException("offline")
            testReel("r1", status = "ready")
        }
        val vm = editing()

        vm.publish()
        runCurrent()
        assertEquals(ClipUploadStep.Edit, vm.step)
        assertNotNull(vm.error)
        vm.publish()
        runCurrent()

        assertEquals(ClipUploadStep.Ready("r1"), vm.step)
        assertEquals(1, uploads.uploadCalls)
        assertEquals(keys()[0], keys()[1])
        vm.viewModelScope.cancel()
    }

    @Test
    fun aRefusedRequestIsSentAgainWithANewKey() = runTest(dispatcher) {
        fake.on("createReel") {
            if (keys().size == 1) throw testHttpError(400, "VALIDATION_FAILED", "bad")
            testReel("r1", status = "ready")
        }
        val vm = editing()

        vm.publish()
        runCurrent()
        vm.publish()
        runCurrent()

        assertEquals(1, uploads.uploadCalls)
        assertEquals(2, keys().distinct().size)
        vm.viewModelScope.cancel()
    }

    @Test
    fun processingBecomesReadyFromTheLiveEvent() = runTest(dispatcher) {
        fake.on("createReel") { testReel("r1", status = "processing") }
        val vm = editing()

        vm.publish()
        runCurrent()
        events.emit(RealtimeEvent.ReelStatus("other", "ready"))
        runCurrent()
        assertEquals(ClipUploadStep.Processing("r1"), vm.step)
        events.emit(RealtimeEvent.ReelStatus("r1", "ready"))
        runCurrent()

        assertEquals(ClipUploadStep.Ready("r1"), vm.step)
        assertEquals(0, fake.callsTo("getReel").size)
        vm.viewModelScope.cancel()
    }

    @Test
    fun processingIsPolledWhenNoEventArrives() = runTest(dispatcher) {
        fake.on("createReel") { testReel("r1", status = "processing") }
        fake.on("getReel") {
            testReel("r1", status = if (fake.callsTo("getReel").size == 1) "processing" else "ready")
        }
        val vm = editing()

        vm.publish()
        runCurrent()
        advanceTimeBy(2_001)
        runCurrent()
        assertEquals(ClipUploadStep.Processing("r1"), vm.step)
        advanceTimeBy(3_000)
        runCurrent()

        assertEquals(ClipUploadStep.Ready("r1"), vm.step)
        vm.viewModelScope.cancel()
    }
}

private class FakeUploads : ClipUploads {
    var uploadCalls = 0

    override suspend fun read(uri: Uri): PickedClip? = null
    override suspend fun frame(uri: Uri, atMs: Int): Bitmap? = null
    override suspend fun upload(clip: PickedClip, onProgress: (Float) -> Unit): ApiResult<MediaResponseDto> {
        uploadCalls++
        return ApiResult.Success(MediaResponseDto("media-1", "video", "reel", "ready"))
    }
}
