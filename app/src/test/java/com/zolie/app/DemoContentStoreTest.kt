package com.zolie.app

import com.zolie.app.core.demo.DemoContentStore
import com.zolie.app.core.network.dto.DatingSummaryDto
import com.zolie.app.core.network.dto.MeDto
import com.zolie.app.core.network.dto.SettingsDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DemoContentStoreTest {

    private val sampleMe = MeDto(
        id = "u_me",
        username = "demo_tester",
        displayName = "Demo Tester",
        email = "demo@example.com",
        accountType = "public",
        role = "user",
        status = "active",
        ageGroup = "adult",
        settings = SettingsDto(
            isPrivate = false,
            showOnlineStatus = true,
            readReceipts = true,
            dataSaver = false,
            hideDatingFromFollowing = false,
            whoCanMessage = "everyone",
            whoCanMention = "everyone",
            storyRepliesFrom = "everyone",
            theme = "system",
            locale = "en"
        ),
        dating = DatingSummaryDto(eligible = true, status = null),
        createdAt = "2026-12-01T00:00:00Z"
    )

    @Test
    fun togglesDemoPostLikeAndSave() {
        val store = DemoContentStore()
        val first = store.state.value.posts.first()
        val initialLikes = first.likeCount

        store.toggleDemoPostLike(first.id)
        val liked = store.state.value.posts.first { it.id == first.id }
        assertTrue(liked.likedByMe)
        assertEquals(initialLikes + 1, liked.likeCount)

        store.toggleDemoPostSave(first.id)
        assertTrue(store.state.value.posts.first { it.id == first.id }.savedByMe)
    }

    @Test
    fun votesOnDemoPollAndUpdatesCounts() {
        val store = DemoContentStore()
        val pollPost = store.state.value.posts.first { it.poll != null }
        val initialVotes = pollPost.poll!!.totalVotes
        val optionId = pollPost.poll!!.options.first().id

        store.voteDemoPoll(pollPost.id, optionId)
        val updated = store.state.value.posts.first { it.id == pollPost.id }.poll!!
        assertEquals(initialVotes + 1, updated.totalVotes)
        assertEquals(listOf(optionId), updated.votedOptionIds)
    }

    @Test
    fun addsDemoCommentAndIncrementsCount() {
        val store = DemoContentStore()
        val first = store.state.value.posts.first()
        val initialCount = first.commentCount

        store.addDemoComment(first.id, sampleMe, "Awesome photo!")
        val comments = store.state.value.commentsByTarget[first.id].orEmpty()
        assertEquals("Awesome photo!", comments.last().text)
        assertEquals(initialCount + 1, store.state.value.posts.first { it.id == first.id }.commentCount)
    }

    @Test
    fun mutualSnehLikeCreatesMatchAndConversation() {
        val store = DemoContentStore()
        val mutualProfile = store.state.value.snehProfiles.first { it.likesYouBack }
        val nonMutualProfile = store.state.value.snehProfiles.first { !it.likesYouBack }

        assertNull(store.likeSnehProfile(nonMutualProfile.id))

        val matched = store.likeSnehProfile(mutualProfile.id, introMessage = "Hi from Zolie!")
        assertNotNull(matched)
        assertTrue(store.state.value.snehMatches.any { it.id == mutualProfile.id })
        val conv = store.state.value.conversations.firstOrNull { it.id == "sneh_chat_${mutualProfile.id}" }
        assertNotNull(conv)
        assertTrue(conv!!.messages.any { it.text == "Hi from Zolie!" })

        store.sendChatMessage(conv.id, "How is your week?")
        val updatedConv = store.state.value.conversations.first { it.id == conv.id }
        assertEquals("How is your week?", updatedConv.messages.last().text)
        assertFalse(store.state.value.snehProfiles.any { it.id == mutualProfile.id })
    }

    @Test
    fun switchesAndRemovesDemoPostReactionWithoutDoubleCounting() {
        val store = DemoContentStore()
        val first = store.state.value.posts.first()
        val baseCount = first.likeCount

        store.reactToDemoPost(first.id, "🔥")
        val afterFire = store.state.value.posts.first { it.id == first.id }
        assertTrue(afterFire.likedByMe)
        assertEquals("🔥", afterFire.myReaction)
        assertEquals(baseCount + 1, afterFire.likeCount)

        store.reactToDemoPost(first.id, "😂")
        val afterLaugh = store.state.value.posts.first { it.id == first.id }
        assertTrue(afterLaugh.likedByMe)
        assertEquals("😂", afterLaugh.myReaction)
        assertEquals(baseCount + 1, afterLaugh.likeCount)

        store.reactToDemoPost(first.id, "😂")
        val afterToggleOff = store.state.value.posts.first { it.id == first.id }
        assertFalse(afterToggleOff.likedByMe)
        assertNull(afterToggleOff.myReaction)
        assertEquals(baseCount, afterToggleOff.likeCount)
    }
}