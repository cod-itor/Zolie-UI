package com.zolie.app

import com.zolie.app.core.network.dto.StickerTypeValues
import com.zolie.app.core.network.dto.StoryRingDto
import com.zolie.app.feature.stories.StickerDraft
import com.zolie.app.feature.stories.StickerDraft.Problem
import com.zolie.app.feature.stories.firstUnseenIndex
import com.zolie.app.feature.stories.sortRings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StoryRulesTest {
    @Test
    fun playbackStartsAtTheFirstUnseenStory() {
        assertEquals(1, firstUnseenIndex(listOf(testStory("a", seen = true), testStory("b"), testStory("c"))))
        assertEquals(0, firstUnseenIndex(listOf(testStory("a", seen = true))))
        assertEquals(0, firstUnseenIndex(emptyList()))
    }

    @Test
    fun ringsPutMeFirstThenUnseen() {
        val rings = listOf(
            StoryRingDto(testUser("seen")),
            StoryRingDto(testUser("unseen"), hasUnseen = true),
            StoryRingDto(testUser("me"))
        )

        assertEquals(listOf("me", "unseen", "seen"), sortRings(rings, "me").map { it.user.id })
    }

    @Test
    fun quizCorrectOptionIsCountedAfterBlankOptionsAreDropped() {
        val draft = StickerDraft(
            type = StickerTypeValues.QUIZ,
            prompt = "Capital?",
            options = listOf("Siem Reap", " ", "Phnom Penh"),
            correctOption = 2
        )

        val request = draft.toRequest(0L)

        assertNull(draft.problem())
        assertEquals(listOf("Siem Reap", "Phnom Penh"), request.options)
        assertEquals(1, request.correctOption)
    }

    @Test
    fun stickerProblemsAreReported() {
        assertEquals(Problem.PROMPT, StickerDraft(StickerTypeValues.QUESTION).problem())
        assertEquals(Problem.OPTIONS, StickerDraft(StickerTypeValues.POLL, options = listOf("A", "")).problem())
        assertEquals(
            Problem.CORRECT,
            StickerDraft(StickerTypeValues.QUIZ, prompt = "?", options = listOf("A", "", "B"), correctOption = 1).problem()
        )
        assertEquals(Problem.URL, StickerDraft(StickerTypeValues.LINK, url = "not a link").problem())
        assertEquals("https://zolie.app", StickerDraft(StickerTypeValues.LINK, url = " zolie.app ").toRequest(0L).url)
    }
}
