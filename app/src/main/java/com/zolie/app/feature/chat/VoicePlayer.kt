package com.zolie.app.feature.chat

import android.content.Context
import androidx.annotation.OptIn
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.zolie.app.core.media.videoCache
import com.zolie.app.core.network.dto.MessageTypeValues
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** [key] stays the same while a message goes from "sending" to "sent"; [messageId] is the server's. */
data class VoiceNote(val key: String, val messageId: String, val url: String, val durationMs: Int, val mine: Boolean)

/** The voice note of a message, or null when it has none that can be played. */
fun ChatMessage.voiceNote(myId: String?): VoiceNote? {
    if (dto.type != MessageTypeValues.VOICE || dto.removed) return null
    val url = local?.uri ?: dto.media?.url ?: return null
    return VoiceNote(dto.clientMessageId ?: id, id, url, dto.media?.durationMs ?: local?.durationMs ?: 0, mine = dto.senderId == myId)
}

interface VoiceOutput {
    interface Listener {
        fun onBuffering(buffering: Boolean)
        fun onEnded()

        /** Stopped by the phone: a call, another app, or headphones pulled out. */
        fun onInterrupted()
        fun onFailed()
    }

    var listener: Listener?
    val positionMs: Long

    /** 0 until known. */
    val durationMs: Long
    fun load(url: String, positionMs: Long, speed: Float)
    fun play()
    fun pause()
    fun seekTo(positionMs: Long)
    fun setSpeed(speed: Float)
    fun release()
}

/** Remembers which voice notes were played and how the ones sent from here sound. */
interface VoiceNoteStore {
    fun played(): Set<String>
    fun markPlayed(messageId: String)
    fun waveform(messageId: String): List<Float>
    fun saveWaveform(messageId: String, waveform: List<Float>)
}

/** Plays one voice note at a time and goes on with the next one that hasn't been heard. */
@Stable
class VoicePlayer(newOutput: () -> VoiceOutput, private val store: VoiceNoteStore, private val scope: CoroutineScope) : VoiceOutput.Listener {
    var currentKey by mutableStateOf<String?>(null)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var isBuffering by mutableStateOf(false)
        private set
    var positionMs by mutableLongStateOf(0L)
        private set
    var durationMs by mutableLongStateOf(0L)
        private set
    var speed by mutableFloatStateOf(SPEEDS.first())
        private set
    var failed by mutableStateOf(false)
        private set
    private var played by mutableStateOf(store.played())

    private val outputDelegate = lazy { newOutput().also { it.listener = this } }
    private val output by outputDelegate
    private var queue: List<VoiceNote> = emptyList()
    private var ticker: Job? = null

    /** The voice notes of this chat, oldest first. */
    fun setQueue(notes: List<VoiceNote>) {
        val removed = currentKey != null && queue.any { it.key == currentKey } && notes.none { it.key == currentKey }
        queue = notes
        if (removed) stop()
    }

    fun isUnplayed(note: VoiceNote): Boolean = !note.mine && note.messageId !in played

    fun waveform(note: VoiceNote): List<Float> = store.waveform(note.messageId)

    fun toggle(note: VoiceNote) {
        when {
            currentKey != note.key -> start(note, 0L)
            isPlaying -> pause()
            else -> resume()
        }
    }

    /** Moves within [note], and picks it when another one was playing. [fraction] is 0..1. */
    fun seek(note: VoiceNote, fraction: Float) {
        val length = if (currentKey == note.key) durationMs else note.durationMs.toLong()
        val target = (length * fraction.coerceIn(0f, 1f)).toLong()
        if (currentKey == note.key) {
            positionMs = target
            output.seekTo(target)
        } else {
            start(note, target)
        }
    }

    fun nextSpeed() {
        speed = SPEEDS[(SPEEDS.indexOf(speed) + 1) % SPEEDS.size]
        if (currentKey != null) output.setSpeed(speed)
    }

    fun pause() {
        if (!isPlaying) return
        output.pause()
        halt()
    }

    fun stop() {
        if (currentKey == null) return
        output.pause()
        halt()
        currentKey = null
        positionMs = 0
    }

    fun consumeFailure() {
        failed = false
    }

    fun release() {
        halt()
        currentKey = null
        if (outputDelegate.isInitialized()) output.release()
    }

    private fun start(note: VoiceNote, from: Long) {
        currentKey = note.key
        positionMs = from
        durationMs = note.durationMs.toLong()
        failed = false
        if (isUnplayed(note)) {
            store.markPlayed(note.messageId)
            played = played + note.messageId
        }
        output.load(note.url, from, speed)
        resume()
    }

    private fun resume() {
        output.play()
        isPlaying = true
        ticker?.cancel()
        ticker = scope.launch {
            while (true) {
                delay(TICK_MS)
                positionMs = output.positionMs
                output.durationMs.takeIf { it > 0 }?.let { durationMs = it }
            }
        }
    }

    private fun halt() {
        ticker?.cancel()
        isPlaying = false
        isBuffering = false
    }

    override fun onBuffering(buffering: Boolean) {
        isBuffering = buffering && isPlaying
    }

    override fun onEnded() {
        val index = queue.indexOfFirst { it.key == currentKey }
        halt()
        currentKey = null
        positionMs = 0
        if (index >= 0) queue.drop(index + 1).firstOrNull(::isUnplayed)?.let { start(it, 0L) }
    }

    override fun onInterrupted() = halt()

    override fun onFailed() {
        halt()
        currentKey = null
        failed = true
    }

    companion object {
        val SPEEDS = listOf(1f, 1.5f, 2f)
        private const val TICK_MS = 50L
    }
}

/** Plays through the shared cache, so a voice note is downloaded once. */
@OptIn(UnstableApi::class)
class ExoVoiceOutput(context: Context) : VoiceOutput, Player.Listener {
    override var listener: VoiceOutput.Listener? = null
    private val cache = context.videoCache
    private var url = ""
    private val player = cache.player().also {
        it.setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(), true
        )
        it.setHandleAudioBecomingNoisy(true)
        it.addListener(this)
    }

    override val positionMs: Long get() = player.currentPosition
    override val durationMs: Long get() = player.duration.takeIf { it != C.TIME_UNSET } ?: 0L

    override fun load(url: String, positionMs: Long, speed: Float) {
        this.url = url
        player.setMediaItem(MediaItem.fromUri(url), positionMs)
        player.setPlaybackSpeed(speed)
        player.prepare()
    }

    override fun play() {
        player.playWhenReady = true
    }

    override fun pause() {
        player.playWhenReady = false
    }

    override fun seekTo(positionMs: Long) = player.seekTo(positionMs)

    override fun setSpeed(speed: Float) = player.setPlaybackSpeed(speed)

    override fun release() {
        player.removeListener(this)
        player.release()
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        listener?.onBuffering(playbackState == Player.STATE_BUFFERING)
        if (playbackState == Player.STATE_ENDED && player.playWhenReady) {
            player.playWhenReady = false
            listener?.onEnded()
        }
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        val byPhone = reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS ||
            reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY
        if (!playWhenReady && byPhone) listener?.onInterrupted()
    }

    override fun onPlayerError(error: PlaybackException) {
        cache.onPlaybackError(url, error)
        listener?.onFailed()
    }
}

class PrefsVoiceNoteStore(context: Context) : VoiceNoteStore {
    private val prefs by lazy { context.getSharedPreferences("chat_voice", Context.MODE_PRIVATE) }

    override fun played(): Set<String> = playedIds().toSet()

    override fun markPlayed(messageId: String) =
        prefs.edit { putString(PLAYED, (playedIds() - messageId + messageId).takeLast(MAX_PLAYED).joinToString(",")) }

    override fun waveform(messageId: String): List<Float> =
        prefs.getString(WAVE + messageId, null)?.map { Character.digit(it, 16).coerceAtLeast(0) / 15f }.orEmpty()

    override fun saveWaveform(messageId: String, waveform: List<Float>) {
        if (waveform.isEmpty()) return
        val saved = prefs.getString(WAVES, "").orEmpty().split(',').filter { it.isNotEmpty() } + messageId
        prefs.edit {
            putString(WAVE + messageId, waveform.joinToString("") { Character.forDigit((it.coerceIn(0f, 1f) * 15).toInt(), 16).toString() })
            putString(WAVES, saved.takeLast(MAX_WAVES).joinToString(","))
            saved.dropLast(MAX_WAVES).forEach { remove(WAVE + it) }
        }
    }

    private fun playedIds() = prefs.getString(PLAYED, "").orEmpty().split(',').filter { it.isNotEmpty() }

    private companion object {
        const val PLAYED = "played"
        const val WAVES = "waves"
        const val WAVE = "wave:"
        const val MAX_PLAYED = 1_000
        const val MAX_WAVES = 200
    }
}
