package com.zolie.app

import com.zolie.app.core.network.dto.MediaItemDto
import com.zolie.app.core.network.dto.MessageTypeValues
import com.zolie.app.feature.chat.ChatMessage
import com.zolie.app.feature.chat.LocalMedia
import com.zolie.app.feature.chat.VoiceNote
import com.zolie.app.feature.chat.VoicePlayer
import com.zolie.app.feature.chat.voiceNote
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class VoicePlayerTest {
    private val output = FakeVoiceOutput()
    private val store = FakeVoiceNoteStore()
    private var outputs = 0

    private fun note(id: String, mine: Boolean = false, durationMs: Int = 10_000) = VoiceNote(id, id, "https://v/$id", durationMs, mine)

    private val a = note("a")
    private val b = note("b")
    private val c = note("c", mine = true)
    private val d = note("d")

    private fun TestScope.player(vararg notes: VoiceNote) =
        VoicePlayer({ output.also { outputs++ } }, store, backgroundScope).also { it.setQueue(notes.toList()) }

    private fun TestScope.wait(ms: Long) {
        advanceTimeBy(ms)
        runCurrent()
    }

    private fun loads() = output.calls.filter { it.startsWith("load") }

    @Test
    fun onlyOneNotePlaysAtATime() = runTest {
        val player = player(a, b)
        assertEquals(0, outputs)

        player.toggle(a)
        player.toggle(b)

        assertEquals("b", player.currentKey)
        assertTrue(player.isPlaying)
        assertEquals(listOf("load https://v/a 0 1.0", "play", "load https://v/b 0 1.0", "play"), output.calls)
        assertEquals(1, outputs)
    }

    @Test
    fun theEndGoesOnToTheNextUnheardNoteFromSomeoneElse() = runTest {
        store.playedIds += "b"
        val player = player(a, b, c, d)
        player.toggle(a)

        output.listener!!.onEnded()

        assertEquals("d", player.currentKey)
        assertTrue(player.isPlaying)
        assertFalse(player.isUnplayed(d))

        output.listener!!.onEnded()

        assertNull(player.currentKey)
        assertFalse(player.isPlaying)
        assertEquals(0L, player.positionMs)
        assertEquals(2, loads().size)
    }

    @Test
    fun itNeverGoesBackToAnEarlierNote() = runTest {
        val player = player(a, b)
        player.toggle(b)

        output.listener!!.onEnded()

        assertNull(player.currentKey)
        assertTrue(player.isUnplayed(a))
    }

    @Test
    fun playingMarksOnlyIncomingNotes() = runTest {
        val player = player(a, c)
        assertTrue(player.isUnplayed(a))
        assertFalse(player.isUnplayed(c))

        player.toggle(c)
        player.toggle(a)

        assertEquals(setOf("a"), store.playedIds)
        assertFalse(player.isUnplayed(a))
    }

    @Test
    fun togglingTheSameNotePausesAndResumes() = runTest {
        val player = player(a)
        player.toggle(a)
        output.positionMs = 1_200
        output.durationMs = 9_800
        wait(50)
        assertEquals(1_200L, player.positionMs)
        assertEquals(9_800L, player.durationMs)

        player.toggle(a)
        output.positionMs = 5_000
        wait(500)

        assertFalse(player.isPlaying)
        assertEquals("a", player.currentKey)
        assertEquals(1_200L, player.positionMs)

        player.toggle(a)
        wait(50)

        assertTrue(player.isPlaying)
        assertEquals(5_000L, player.positionMs)
        assertEquals(1, loads().size)
    }

    @Test
    fun seekingMovesInTheCurrentNoteOrPicksAnother() = runTest {
        val player = player(a, b)
        player.toggle(a)

        player.seek(a, 0.5f)
        assertEquals(5_000L, player.positionMs)
        assertEquals("seek 5000", output.calls.last())
        player.seek(a, 4f)
        assertEquals(10_000L, player.positionMs)

        player.seek(b, 0.25f)

        assertEquals("b", player.currentKey)
        assertEquals(2_500L, player.positionMs)
        assertEquals("load https://v/b 2500 1.0", loads().last())
        assertTrue(player.isPlaying)
    }

    @Test
    fun speedCyclesAndStaysForTheNextNote() = runTest {
        val player = player(a, b)
        player.nextSpeed()
        assertEquals(1.5f, player.speed, 0f)
        assertEquals(0, outputs)

        player.toggle(a)
        assertEquals("load https://v/a 0 1.5", loads().last())
        player.nextSpeed()
        assertEquals("speed 2.0", output.calls.last())

        output.listener!!.onEnded()
        assertEquals("load https://v/b 0 2.0", loads().last())

        player.nextSpeed()
        assertEquals(1f, player.speed, 0f)
    }

    @Test
    fun removingTheCurrentNoteStopsIt() = runTest {
        val player = player(a, b)
        player.toggle(a)

        player.setQueue(listOf(a, b, d))
        assertTrue(player.isPlaying)
        player.setQueue(listOf(b, d))

        assertNull(player.currentKey)
        assertFalse(player.isPlaying)
        assertEquals("pause", output.calls.last())
    }

    @Test
    fun anInterruptionPausesAndKeepsTheNote() = runTest {
        val player = player(a)
        player.toggle(a)
        output.listener!!.onBuffering(true)
        assertTrue(player.isBuffering)

        output.listener!!.onInterrupted()

        assertEquals("a", player.currentKey)
        assertFalse(player.isPlaying)
        assertFalse(player.isBuffering)
        output.listener!!.onBuffering(true)
        assertFalse(player.isBuffering)
    }

    @Test
    fun aFailureStopsAndIsReportedOnce() = runTest {
        val player = player(a, b)
        player.toggle(a)

        output.listener!!.onFailed()

        assertNull(player.currentKey)
        assertFalse(player.isPlaying)
        assertTrue(player.failed)
        player.consumeFailure()
        assertFalse(player.failed)
    }

    @Test
    fun releasingFreesTheOutputOnlyIfItWasMade() = runTest {
        player(a).release()
        assertEquals(0, outputs)

        val player = player(a)
        player.toggle(a)
        player.release()

        assertEquals("release", output.calls.last())
        assertNull(player.currentKey)
    }

    @Test
    fun aMessageGivesAVoiceNoteOnlyWhenItCanBePlayed() {
        val dto = chatMessage("m1", senderId = "me", type = MessageTypeValues.VOICE, clientMessageId = "cid")
        val media = MediaItemDto("x", "audio", url = "https://v/x", durationMs = 4_000)

        assertEquals(VoiceNote("cid", "m1", "https://v/x", 4_000, mine = true), ChatMessage(dto.copy(media = media)).voiceNote("me"))
        assertEquals(
            VoiceNote("cid", "m1", "file:///r.m4a", 3_000, mine = false),
            ChatMessage(dto, local = LocalMedia("file:///r.m4a", 3_000)).voiceNote("someone")
        )
        assertNull(ChatMessage(dto).voiceNote("me"))
        assertNull(ChatMessage(dto.copy(media = media, removed = true)).voiceNote("me"))
        assertNull(ChatMessage(dto.copy(media = media, type = MessageTypeValues.VIDEO)).voiceNote("me"))
    }
}
