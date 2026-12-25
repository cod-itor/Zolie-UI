package com.zolie.app.feature.chat

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.math.log10
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine

/** The microphone. Calls come from the main thread and are carried out in order. */
interface VoiceEngine {
    fun start(onFailed: () -> Unit)

    /** Null when nothing usable was recorded. */
    suspend fun stop(): RecordedVoice?
    fun cancel()

    /** Loudness since the last call, 0..1. */
    fun level(): Float
    fun close()
}

data class RecordedVoice(val uri: String, val durationMs: Int)

enum class VoicePhase {
    IDLE,

    /** Recording while the finger stays down. */
    HOLDING,

    /** Recording hands-free. */
    LOCKED,

    /** Recorded, waiting to be sent or deleted. */
    REVIEW
}

enum class VoiceHint { HOLD_TO_RECORD, MAX_LENGTH, FAILED }

/**
 * Hold to record and let go to send. Sliding left cancels, sliding up locks.
 * At the longest length nothing is sent by itself: the recording waits in [VoicePhase.REVIEW].
 */
@Stable
class VoiceRecorder(
    private val engine: VoiceEngine,
    private val scope: CoroutineScope,
    private val forget: (uri: String) -> Unit,
    private val clock: () -> Long = SystemClock::elapsedRealtime,
    private val onReady: (LocalMedia) -> Unit
) {
    var phase by mutableStateOf(VoicePhase.IDLE)
        private set
    var elapsedMs by mutableLongStateOf(0L)
        private set
    var cancelProgress by mutableFloatStateOf(0f)
        private set
    var lockProgress by mutableFloatStateOf(0f)
        private set
    var hint by mutableStateOf<VoiceHint?>(null)
        private set

    /** The finished recording in [VoicePhase.REVIEW]; null for the moment it takes to close the file. */
    var review by mutableStateOf<LocalMedia?>(null)
        private set
    private val _levels = mutableStateListOf<Float>()
    val levels: List<Float> get() = _levels
    val isRecording: Boolean get() = phase == VoicePhase.HOLDING || phase == VoicePhase.LOCKED

    private var startedAt = 0L
    private var take = 0
    private var ticker: Job? = null

    fun press() {
        if (phase != VoicePhase.IDLE) return
        val current = ++take
        startedAt = clock()
        elapsedMs = 0
        cancelProgress = 0f
        lockProgress = 0f
        hint = null
        _levels.clear()
        phase = VoicePhase.HOLDING
        engine.start(onFailed = {
            if (current == take && isRecording) {
                reset()
                hint = VoiceHint.FAILED
            }
        })
        ticker = scope.launch {
            while (true) {
                delay(TICK_MS)
                elapsedMs = clock() - startedAt
                _levels += engine.level()
                if (elapsedMs >= ChatMediaRules.VOICE_MAX_MS) {
                    hint = VoiceHint.MAX_LENGTH
                    finish(send = false)
                    break
                }
            }
        }
    }

    /** How far the finger moved from where it went down, in dp. */
    fun drag(x: Float, y: Float) {
        if (phase != VoicePhase.HOLDING) return
        val left = (-x / CANCEL_DP).coerceIn(0f, 1f)
        val up = (-y / LOCK_DP).coerceIn(0f, 1f)
        // Only the direction the finger mostly moves in counts, so a slanted slide can't do both.
        cancelProgress = if (left >= up) left else 0f
        lockProgress = if (up > left) up else 0f
        if (cancelProgress >= 1f) cancel() else if (lockProgress >= 1f) lock()
    }

    fun lock() {
        if (phase != VoicePhase.HOLDING) return
        cancelProgress = 0f
        lockProgress = 0f
        phase = VoicePhase.LOCKED
    }

    fun release() {
        if (phase == VoicePhase.HOLDING) finishOrHint(send = true)
    }

    fun stop() {
        if (phase == VoicePhase.LOCKED) finishOrHint(send = false)
    }

    fun send() {
        when (phase) {
            VoicePhase.LOCKED -> finishOrHint(send = true)
            VoicePhase.REVIEW -> review?.let {
                reset()
                onReady(it)
            }
            else -> Unit
        }
    }

    fun cancel() {
        if (isRecording) engine.cancel()
        review?.let { forget(it.uri) }
        reset()
    }

    /** The app went to the background: keep what was said, but don't send it unasked. */
    fun interrupt() {
        when {
            !isRecording -> Unit
            clock() - startedAt < ChatMediaRules.VOICE_MIN_MS -> cancel()
            else -> finish(send = false)
        }
    }

    fun consumeHint() {
        hint = null
    }

    fun close() {
        cancel()
        engine.close()
    }

    private fun finishOrHint(send: Boolean) {
        if (clock() - startedAt < ChatMediaRules.VOICE_MIN_MS) {
            cancel()
            hint = VoiceHint.HOLD_TO_RECORD
        } else {
            finish(send)
        }
    }

    private fun finish(send: Boolean) {
        val current = take
        val waveform = waveformBars(_levels)
        elapsedMs = (clock() - startedAt).coerceAtMost(ChatMediaRules.VOICE_MAX_MS)
        ticker?.cancel()
        if (send) reset(keepTake = true) else phase = VoicePhase.REVIEW
        scope.launch {
            val voice = engine.stop()
            val stillWanted = send || (current == take && phase == VoicePhase.REVIEW)
            when {
                voice == null -> if (stillWanted) {
                    if (!send) reset()
                    hint = VoiceHint.FAILED
                }
                !stillWanted -> forget(voice.uri)
                else -> {
                    val media = LocalMedia(voice.uri, voice.durationMs, waveform = waveform)
                    if (send) onReady(media) else review = media
                }
            }
        }
    }

    private fun reset(keepTake: Boolean = false) {
        ticker?.cancel()
        ticker = null
        if (!keepTake) take++
        review = null
        cancelProgress = 0f
        lockProgress = 0f
        phase = VoicePhase.IDLE
    }

    companion object {
        const val TICK_MS = 80L
        const val CANCEL_DP = 120f
        const val LOCK_DP = 90f
        const val BARS = 36

        /** The loudest moment of each of [count] equal parts. */
        fun waveformBars(levels: List<Float>, count: Int = BARS): List<Float> {
            if (levels.isEmpty()) return emptyList()
            return List(count) { index ->
                val from = index * levels.size / count
                val to = ((index + 1) * levels.size / count).coerceAtLeast(from + 1)
                levels.subList(from, to.coerceAtMost(levels.size)).max()
            }
        }
    }
}

/** Records AAC in an m4a file. Opening the microphone takes a moment, so all of it happens off the main thread. */
class DeviceVoiceEngine(private val context: Context) : VoiceEngine {
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "voice-recorder") }
    private val main = Handler(Looper.getMainLooper())
    private val focus = AudioFocus(context)
    @Volatile private var recorder: MediaRecorder? = null
    private var file: File? = null

    override fun start(onFailed: () -> Unit) = worker.execute {
        release(keepFile = false)
        val target = ChatFiles.create(context, "m4a")
        file = target
        val next = newRecorder()
        try {
            next.setAudioSource(MediaRecorder.AudioSource.MIC)
            next.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            next.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            next.setAudioChannels(1)
            next.setAudioSamplingRate(44_100)
            next.setAudioEncodingBitRate(64_000)
            next.setOutputFile(target.path)
            next.prepare()
            // Music and other videos fall silent instead of ending up in the recording.
            focus.request(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
            next.start()
            recorder = next
        } catch (e: Exception) {
            Log.w(TAG, "Could not start recording", e)
            next.release()
            release(keepFile = false)
            main.post(onFailed)
        }
    }

    override suspend fun stop(): RecordedVoice? = suspendCancellableCoroutine { continuation ->
        worker.execute {
            val done = file
            val stopped = recorder != null && try {
                recorder?.stop()
                true
            } catch (e: RuntimeException) {
                // Thrown when nothing was recorded.
                Log.w(TAG, "The recording is empty", e)
                false
            }
            release(keepFile = stopped)
            val voice = if (stopped && done != null) lengthOf(done)?.let { RecordedVoice(Uri.fromFile(done).toString(), it) } else null
            continuation.resume(voice)
        }
    }

    override fun cancel() = worker.execute { release(keepFile = false) }

    override fun level(): Float {
        val amplitude = try {
            recorder?.maxAmplitude ?: 0
        } catch (_: RuntimeException) {
            0 // It is just being stopped.
        }
        if (amplitude <= 0) return 0f
        return ((20 * log10(amplitude / 32_767f) + QUIET_DB) / QUIET_DB).coerceIn(0f, 1f)
    }

    override fun close() {
        worker.execute { release(keepFile = false) }
        worker.shutdown()
    }

    private fun release(keepFile: Boolean) {
        recorder?.release()
        recorder = null
        if (!keepFile) file?.delete()
        file = null
        focus.abandon()
    }

    private fun lengthOf(file: File): Int? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.path)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toIntOrNull()?.takeIf { it > 0 }
        } catch (e: RuntimeException) {
            Log.w(TAG, "The recording can't be read", e)
            null
        } finally {
            retriever.release()
        }
    }

    @Suppress("DEPRECATION")
    private fun newRecorder() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else MediaRecorder()

    private companion object {
        const val TAG = "VoiceRecorder"
        const val QUIET_DB = 48f
    }
}

/** Asks other apps to pause while this one records or plays a video. */
class AudioFocus(context: Context) {
    private val manager = context.getSystemService(AudioManager::class.java)
    private var request: AudioFocusRequest? = null
    private val ignore = AudioManager.OnAudioFocusChangeListener { }

    @Suppress("DEPRECATION")
    fun request(gain: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val next = AudioFocusRequest.Builder(gain)
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
                .build()
            manager?.requestAudioFocus(next)
            request = next
        } else {
            manager?.requestAudioFocus(ignore, AudioManager.STREAM_MUSIC, gain)
        }
    }

    @Suppress("DEPRECATION")
    fun abandon() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            request?.let { manager?.abandonAudioFocusRequest(it) }
            request = null
        } else {
            manager?.abandonAudioFocus(ignore)
        }
    }
}
