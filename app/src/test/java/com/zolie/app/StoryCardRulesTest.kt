package com.zolie.app

import com.zolie.app.core.network.dto.StoryPreviewDto
import com.zolie.app.core.network.dto.StoryRingDto
import com.zolie.app.core.network.dto.UserSummaryDto
import com.zolie.app.feature.stories.StoryCardLook
import com.zolie.app.feature.stories.StoryCardRules
import org.junit.Assert.assertEquals
import org.junit.Test

class StoryCardRulesTest {
    private val user = UserSummaryDto(id = "u1", username = "u", displayName = "U")
    private fun ring(preview: StoryPreviewDto? = null, unseen: Boolean = false, close: Boolean = false) =
        StoryRingDto(user = user, hasUnseen = unseen, isCloseFriends = close, preview = preview)

    @Test
    fun nullPreviewIsAvatar() = assertEquals(StoryCardLook.AVATAR, StoryCardRules.look(ring()))

    @Test
    fun thumbnailIsPicture() =
        assertEquals(StoryCardLook.PICTURE, StoryCardRules.look(ring(StoryPreviewDto(thumbnailUrl = "https://x/t.jpg"))))

    @Test
    fun thumbnailWinsOverText() =
        assertEquals(StoryCardLook.PICTURE, StoryCardRules.look(ring(StoryPreviewDto(kind = "text", text = "hi", thumbnailUrl = "https://x/t.jpg"))))

    @Test
    fun blankThumbnailFallsThrough() =
        assertEquals(StoryCardLook.TEXT, StoryCardRules.look(ring(StoryPreviewDto(kind = "text", text = "hi", thumbnailUrl = "  "))))

    @Test
    fun textKindWithTextIsText() =
        assertEquals(StoryCardLook.TEXT, StoryCardRules.look(ring(StoryPreviewDto(kind = "text", text = "hello"))))

    @Test
    fun textKindWithoutTextIsAvatar() {
        assertEquals(StoryCardLook.AVATAR, StoryCardRules.look(ring(StoryPreviewDto(kind = "text", text = null))))
        assertEquals(StoryCardLook.AVATAR, StoryCardRules.look(ring(StoryPreviewDto(kind = "text", text = " "))))
    }

    @Test
    fun otherKindWithoutThumbnailIsAvatar() =
        assertEquals(StoryCardLook.AVATAR, StoryCardRules.look(ring(StoryPreviewDto(kind = "image", text = "hi"))))

    @Test
    fun seenRing() {
        assertEquals(StoryCardRules.Ring.SEEN, StoryCardRules.ring(ring(unseen = false)))
        assertEquals(StoryCardRules.Ring.SEEN, StoryCardRules.ring(ring(unseen = false, close = true)))
    }

    @Test
    fun closeFriendsRing() = assertEquals(StoryCardRules.Ring.CLOSE_FRIENDS, StoryCardRules.ring(ring(unseen = true, close = true)))

    @Test
    fun unseenRing() = assertEquals(StoryCardRules.Ring.UNSEEN, StoryCardRules.ring(ring(unseen = true)))
}
