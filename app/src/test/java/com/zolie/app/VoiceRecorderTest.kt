package com.zolie.app

import com.zolie.app.feature.chat.LocalMedia
import com.zolie.app.feature.chat.VoiceHint
import com.zolie.app.feature.chat.VoicePhase
import com.zolie.app.feature.chat.VoiceRecorder
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class VoiceRecorderTest {
    private val engine = FakeVoiceEngine()
    private val ready = mutableListOf<LocalMedia>()
    private val forgotten = mutableListOf<String>()

    private fun TestScope.recorder() = VoiceRecorder(
        engine = engine,
        scope = backgroundScope,
        forget = { forgotten += it },
        clock = { testScheduler.currentTime },
        onReady = { ready += it }
    )

    private fun TestScope.wait(ms: Long) {
        advanceTimeBy(ms)
        runCurrent()
    }

    private fun TestScope.holding(ms: Long = 2_000) = recorder().also {
        it.press()
        wait(ms)
    }

    private fun assertIdle(recorder: VoiceRecorder) {
        assertEquals(VoicePhase.IDLE, recorder.phase)
        assertNull(recorder.review)
    }

    @Test
    fun holdingAndReleasingSends() = runTest {
        val recorder = holding()
        assertEquals(VoicePhase.HOLDING, recorder.phase)
        assertTrue(recorder.isRecording)
        assertTrue(recorder.levels.isNotEmpty())

        recorder.release()
        runCurrent()

        assertIdle(recorder)
        assertEquals(listOf("start", "stop"), engine.calls)
        val sent = ready.single()
        assertEquals("file:///voice.m4a", sent.uri)
        assertEquals(2_000, sent.durationMs)
        assertEquals(VoiceRecorder.BARS, sent.waveform.size)
        assertNull(recorder.hint)
    }

    @Test
    fun releasingTooSoonSendsNothingAndSaysToHold() = runTest {
        val recorder = holding(699)

        recorder.release()
        runCurrent()

        assertIdle(recorder)
        assertEquals(listOf("start", "cancel"), engine.calls)
        assertEquals(VoiceHint.HOLD_TO_RECORD, recorder.hint)
        assertTrue(ready.isEmpty())
        recorder.consumeHint()
        assertNull(recorder.hint)
    }

    @Test
    fun sevenHundredMillisecondsIsLongEnough() = runTest {
        val recorder = holding(700)

        recorder.release()
        runCurrent()

        assertEquals(1, ready.size)
    }

    @Test
    fun slidingLeftCancelsAndTheLaterReleaseDoesNothing() = runTest {
        val recorder = holding()
        recorder.drag(-60f, 0f)
        assertEquals(0.5f, recorder.cancelProgress, 0.0001f)

        recorder.drag(-120f, 0f)
        recorder.release()
        runCurrent()

        assertIdle(recorder)
        assertEquals(listOf("start", "cancel"), engine.calls)
        assertEquals(0f, recorder.cancelProgress, 0f)
        assertNull(recorder.hint)
        assertTrue(ready.isEmpty())
    }

    @Test
    fun slidingUpLocksAndStopLeadsToReviewThenSend() = runTest {
        val recorder = holding()
        recorder.drag(0f, -45f)
        assertEquals(0.5f, recorder.lockProgress, 0.0001f)
        recorder.drag(0f, -90f)
        assertEquals(VoicePhase.LOCKED, recorder.phase)
        assertEquals(0f, recorder.lockProgress, 0f)

        recorder.release()
        recorder.drag(-500f, 0f)
        assertEquals(VoicePhase.LOCKED, recorder.phase)

        recorder.stop()
        assertEquals(VoicePhase.REVIEW, recorder.phase)
        assertNull(recorder.review)
        runCurrent()
        assertNotNull(recorder.review)
        assertTrue(ready.isEmpty())

        recorder.send()

        assertIdle(recorder)
        assertEquals(1, ready.size)
        assertTrue(forgotten.isEmpty())
    }

    @Test
    fun aLockedRecordingCanBeSentAtOnce() = runTest {
        val recorder = holding()
        recorder.lock()

        recorder.send()
        runCurrent()

        assertIdle(recorder)
        assertEquals(1, ready.size)
    }

    @Test
    fun cancellingTheReviewDeletesTheFile() = runTest {
        val recorder = holding()
        recorder.lock()
        recorder.stop()
        runCurrent()

        recorder.cancel()

        assertIdle(recorder)
        assertEquals(listOf("file:///voice.m4a"), forgotten)
        assertTrue(ready.isEmpty())
        assertEquals(listOf("start", "stop"), engine.calls)
    }

    @Test
    fun aSlantedSlideOnlyCountsInItsMainDirection() = runTest {
        val recorder = holding()

        recorder.drag(-100f, -60f)
        assertEquals(100f / 120f, recorder.cancelProgress, 0.0001f)
        assertEquals(0f, recorder.lockProgress, 0f)

        recorder.drag(-100f, -80f)
        assertEquals(0f, recorder.cancelProgress, 0f)
        assertEquals(80f / 90f, recorder.lockProgress, 0.0001f)
        assertEquals(VoicePhase.HOLDING, recorder.phase)

        // Past both thresholds: cancelling wins the tie.
        recorder.drag(-200f, -150f)
        assertIdle(recorder)
    }

    @Test
    fun aSlantedSlideThatIsMostlyUpLocks() = runTest {
        val recorder = holding()

        recorder.drag(-90f, -100f)

        assertEquals(VoicePhase.LOCKED, recorder.phase)
    }

    @Test
    fun atFiveMinutesItStopsIntoReviewAndSendsNothing() = runTest {
        val recorder = holding(299_999)
        assertEquals(VoicePhase.HOLDING, recorder.phase)

        wait(1)

        assertEquals(VoicePhase.REVIEW, recorder.phase)
        assertEquals(VoiceHint.MAX_LENGTH, recorder.hint)
        assertEquals(300_000L, recorder.elapsedMs)
        assertNotNull(recorder.review)
        recorder.release()
        wait(10_000)
        assertTrue(ready.isEmpty())
        assertEquals(listOf("start", "stop"), engine.calls)
    }

    @Test
    fun goingToTheBackgroundKeepsTheRecordingForReview() = runTest {
        listOf(false, true).forEach { locked ->
            val recorder = holding()
            if (locked) recorder.lock()

            recorder.interrupt()
            runCurrent()

            assertEquals(VoicePhase.REVIEW, recorder.phase)
            assertNotNull(recorder.review)
            recorder.interrupt()
            assertEquals(VoicePhase.REVIEW, recorder.phase)
        }
        assertTrue(ready.isEmpty())
        assertTrue(forgotten.isEmpty())
    }

    @Test
    fun goingToTheBackgroundTooSoonDropsTheRecording() = runTest {
        val recorder = holding(500)

        recorder.interrupt()
        runCurrent()

        assertIdle(recorder)
        assertNull(recorder.hint)
        assertEquals(listOf("start", "cancel"), engine.calls)
    }

    @Test
    fun aFailingMicrophoneEndsTheTake() = runTest {
        val recorder = holding(100)

        engine.onFailed()

        assertIdle(recorder)
        assertEquals(VoiceHint.FAILED, recorder.hint)
        recorder.release()
        wait(1_000)
        assertTrue(ready.isEmpty())
    }

    @Test
    fun nothingRecordedIsAFailureWhetherSentOrReviewed() = runTest {
        engine.result = null
        listOf(true, false).forEach { send ->
            val recorder = holding()
            if (send) {
                recorder.release()
            } else {
                recorder.lock()
                recorder.stop()
            }
            runCurrent()

            assertIdle(recorder)
            assertEquals(VoiceHint.FAILED, recorder.hint)
        }
        assertTrue(ready.isEmpty())
    }

    @Test
    fun cancellingWhileTheFileIsStillClosingForgetsIt() = runTest {
        val recorder = holding()
        recorder.lock()
        recorder.stop()

        recorder.cancel()
        runCurrent()

        assertIdle(recorder)
        assertEquals(listOf("file:///voice.m4a"), forgotten)
        assertTrue(ready.isEmpty())
    }

    @Test
    fun aLateFailureFromAnEarlierTakeIsIgnored() = runTest {
        val recorder = holding()
        val earlier = engine.onFailed
        recorder.cancel()
        recorder.press()

        earlier()

        assertEquals(VoicePhase.HOLDING, recorder.phase)
        assertNull(recorder.hint)
    }

    @Test
    fun aNewPressRightAfterSendingKeepsBothTakes() = runTest {
        val recorder = holding()
        recorder.release()

        recorder.press()

        assertEquals(VoicePhase.HOLDING, recorder.phase)
        assertEquals(0L, recorder.elapsedMs)
        wait(1_000)
        assertEquals(1, ready.size)
        assertEquals(VoicePhase.HOLDING, recorder.phase)
        recorder.release()
        runCurrent()
        assertEquals(2, ready.size)
    }

    @Test
    fun closingDropsTheRecordingAndReleasesTheMicrophone() = runTest {
        val recorder = holding()

        recorder.close()

        assertIdle(recorder)
        assertEquals(listOf("start", "cancel", "close"), engine.calls)
    }

    @Test
    fun waveformBarsKeepTheLoudestMomentOfEachPart() {
        assertEquals(emptyList<Float>(), VoiceRecorder.waveformBars(emptyList()))
        assertEquals(listOf(0.4f, 0.9f), VoiceRecorder.waveformBars(listOf(0.1f, 0.4f, 0.9f, 0.2f), count = 2))
        assertEquals(listOf(0.1f, 0.1f, 0.5f, 0.5f), VoiceRecorder.waveformBars(listOf(0.1f, 0.5f), count = 4))
        val long = VoiceRecorder.waveformBars(List(1_000) { it / 1_000f })
        assertEquals(VoiceRecorder.BARS, long.size)
        assertEquals(long.sorted(), long)
        assertEquals(0.999f, long.last(), 0.0001f)
    }
}
