package com.zolie.app

import com.zolie.app.core.navigation.ZolieRoute
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.dto.ConversationDto
import com.zolie.app.core.network.dto.MessageDto
import com.zolie.app.core.network.dto.MessageTypeValues
import com.zolie.app.core.network.dto.NotificationDto
import com.zolie.app.core.network.dto.NotificationPreferencesDto
import com.zolie.app.core.realtime.RealtimeEvent
import com.zolie.app.core.ui.BannerGroup
import com.zolie.app.core.ui.InAppBanner
import com.zolie.app.core.ui.InAppBannerQueue
import com.zolie.app.feature.notifications.BannerScreen
import com.zolie.app.feature.notifications.BannerTarget
import com.zolie.app.feature.notifications.InAppNotificationRules
import com.zolie.app.feature.notifications.InAppNotificationSource
import com.zolie.app.feature.notifications.InAppNotificationText
import com.zolie.app.feature.notifications.InAppNotifications
import com.zolie.app.feature.notifications.splitActivityText
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class InAppNotificationsTest {
    private val now = 1_800_000_000_000L
    private val prefs = NotificationPreferencesDto(
        follows = true, likes = true, comments = true, mentions = true,
        matches = true, messages = true, storyInteractions = true, events = true
    )

    private fun showsMessage(
        message: MessageDto = chatMessage("m1"),
        chat: ConversationDto = conversation("c1"),
        preferences: NotificationPreferencesDto = prefs,
        screen: BannerScreen = BannerScreen()
    ) = InAppNotificationRules.showsMessage(message, chat, "me", preferences, screen, now)

    private fun showsActivity(
        type: String = "post_like",
        preferences: NotificationPreferencesDto = prefs,
        screen: BannerScreen = BannerScreen()
    ) = InAppNotificationRules.showsActivity(notification("n1", type = type), preferences, screen, now)

    @Test
    fun eachSwitchTurnsOffOnlyItsOwnTypes() {
        val switches = listOf(
            prefs.copy(follows = false) to setOf("follow", "follow_request", "follow_accepted"),
            prefs.copy(likes = false) to setOf("post_like", "reel_like", "comment_like"),
            prefs.copy(comments = false) to setOf("comment"),
            prefs.copy(mentions = false) to setOf("mention"),
            prefs.copy(matches = false) to setOf("match", "dating_intro"),
            prefs.copy(storyInteractions = false) to setOf("story_reply", "sticker_response", "countdown_ended"),
            prefs.copy(events = false) to setOf("event_reminder"),
            prefs.copy(messages = false) to emptySet()
        )
        val types = switches.flatMap { it.second } + listOf("login_alert", "moderation_notice")
        for ((preferences, off) in switches) {
            for (type in types) assertEquals("$type with $preferences", type !in off, showsActivity(type, preferences))
        }
        assertFalse(showsMessage(preferences = prefs.copy(messages = false)))
    }

    @Test
    fun aPauseHidesEverythingUntilItEnds() {
        val later = prefs.copy(pausedUntil = "2100-01-01T00:00:00Z")
        val over = prefs.copy(pausedUntil = "2000-01-01T00:00:00Z")
        assertFalse(showsMessage(preferences = later))
        assertFalse(showsActivity(preferences = later))
        assertTrue(showsMessage(preferences = over))
        assertTrue(showsActivity(preferences = over))
    }

    @Test
    fun mutedAndOpenChatsStayQuiet() {
        assertTrue(showsMessage())
        assertFalse(showsMessage(chat = conversation("c1").copy(muted = true)))
        assertFalse(showsMessage(screen = BannerScreen(openConversationId = "c1")))
        assertTrue(showsMessage(screen = BannerScreen(openConversationId = "c2")))
    }

    @Test
    fun activityAboutTheOpenChatStaysQuiet() {
        val reply = notification("n1", type = "story_reply", targetType = "conversation", targetId = "c1")
        assertFalse(InAppNotificationRules.showsActivity(reply, prefs, BannerScreen(openConversationId = "c1"), now))
        assertTrue(InAppNotificationRules.showsActivity(reply, prefs, BannerScreen(openConversationId = "c2"), now))
    }

    @Test
    fun theNotificationsScreenHidesActivityButNotMessages() {
        val screen = BannerScreen(notificationsOpen = true)
        assertFalse(showsActivity(screen = screen))
        assertTrue(showsMessage(screen = screen))
    }

    @Test
    fun myOwnSystemAndRemovedMessagesAndTheMessageActivityAreIgnored() {
        assertFalse(showsMessage(chatMessage("m1", senderId = "me")))
        assertFalse(showsMessage(chatMessage("m1", type = MessageTypeValues.SYSTEM)))
        assertFalse(showsMessage(chatMessage("m1", removed = true)))
        assertFalse(showsActivity(type = "message"))
    }

    @Test
    fun aTapGoesToTheOneThingTheInboxOrTheNotificationList() {
        fun banner(chat: String?) = InAppBanner(
            key = chat ?: "activity", isMessage = chat != null, title = "t", body = "b",
            target = BannerTarget(chat?.let { ZolieRoute.Conversation(it) } ?: ZolieRoute.PostDetail("p1"), chat)
        )
        fun route(vararg banners: InAppBanner<BannerTarget>) = InAppNotificationRules.route(BannerGroup(banners.toList(), 0, 0))

        assertEquals(ZolieRoute.Conversation("c1"), route(banner("c1")))
        assertEquals(ZolieRoute.PostDetail("p1"), route(banner(null)))
        assertEquals(ZolieRoute.Inbox, route(banner("c1"), banner("c2")))
        assertEquals(ZolieRoute.Notifications, route(banner("c1"), banner(null)))
    }

    private inner class Source : InAppNotificationSource {
        var preferencesResult: ApiResult<NotificationPreferencesDto> = ApiResult.Success(prefs)
        var preferenceLoads = 0
        var chat = com.zolie.app.conversation("c1")

        override suspend fun preferences(): ApiResult<NotificationPreferencesDto> {
            preferenceLoads++
            return preferencesResult
        }

        override suspend fun conversation(id: String): ApiResult<ConversationDto> = ApiResult.Success(chat.copy(id = id))
        override suspend fun thumbnail(notification: NotificationDto): String? = null
    }

    private class Text : InAppNotificationText {
        override fun messageTitle(message: MessageDto, conversation: ConversationDto) = "title ${message.senderId}"
        override fun messageBody(message: MessageDto, conversation: ConversationDto) = message.text.orEmpty()
        override fun messageAvatar(message: MessageDto, conversation: ConversationDto): String? = null
        override fun requestBody() = "wants to message you"
        override fun activity(notification: NotificationDto) = "name" to notification.type
    }

    private val source = Source()
    private val shown = mutableListOf<InAppBanner<BannerTarget>>()

    private fun TestScope.deliver(vararg events: RealtimeEvent) {
        val flow = MutableSharedFlow<RealtimeEvent>(extraBufferCapacity = 16)
        InAppNotifications(
            myId = "me", source = source, text = Text(), screen = { BannerScreen() },
            show = { banner, _ -> shown += banner }, clock = { 0L }, wallClock = { now }
        ).start(backgroundScope, flow)
        runCurrent()
        events.forEach { assertTrue(flow.tryEmit(it)) }
        runCurrent()
    }

    private fun message(id: String, type: String = MessageTypeValues.TEXT) =
        RealtimeEvent.NewMessage(chatMessage(id, type = type, text = "secret words"))

    @Test
    fun aNormalMessageShows() = runTest {
        deliver(message("m1"))
        val banner = shown.single()
        assertEquals("secret words", banner.body)
        assertTrue(banner.isMessage)
        assertEquals(ZolieRoute.Conversation("c1"), banner.target.route)
    }

    @Test
    fun aMessageRequestNeverShowsTheText() = runTest {
        source.chat = conversation("c1", isRequest = true)
        deliver(message("m1"))
        val banner = shown.single()
        assertEquals("wants to message you", banner.body)
        assertFalse("secret" in banner.title + banner.body)
    }

    @Test
    fun theSameEventTwiceShowsOnce() = runTest {
        val like = RealtimeEvent.Notification(notification("n1"), 1)
        deliver(message("m1"), message("m1"), like, like)
        assertEquals(2, shown.size)
    }

    @Test
    fun nothingShowsWhenTheSettingsCannotBeLoaded() = runTest {
        source.preferencesResult = ApiResult.Failure(AppError.Unexpected())
        deliver(message("m1"), RealtimeEvent.Notification(notification("n1"), 1))
        assertTrue(shown.isEmpty())
    }

    @Test
    fun aBurstLoadsTheSettingsOnce() = runTest {
        deliver(message("m1"), message("m2"), message("m3"), RealtimeEvent.Notification(notification("n1"), 1))
        assertEquals(4, shown.size)
        assertEquals(1, source.preferenceLoads)
    }

    private fun storyReply() = message("m1", type = MessageTypeValues.STORY_REPLY) to RealtimeEvent.Notification(
        notification("n1", type = "story_reply", actors = listOf(notificationUser("u2")), targetType = "conversation", targetId = "c1"),
        1
    )

    @Test
    fun aStoryReplyHasOneKeyAsAMessageAndAsANotification() = runTest {
        val (asMessage, asNotification) = storyReply()
        deliver(asMessage, asNotification)
        assertEquals(2, shown.size)
        assertEquals(1, shown.map { it.key }.distinct().size)
    }

    @Test
    fun aStoryReplyCountsOnceWhicheverArrivesFirst() = runTest {
        val (asMessage, asNotification) = storyReply()
        deliver(asMessage, asNotification)
        for (order in listOf(shown.toList(), shown.reversed())) {
            val queue = InAppBannerQueue<BannerTarget>()
            order.forEach { queue.add(it, 0) }
            queue.showNext(0, blocked = false)
            assertEquals("first was message=${order.first().isMessage}", 1, queue.current?.count)
        }
    }

    @Test
    fun theNameMovesToTheTitleOnlyWhenTheSentenceStartsWithIt() {
        assertEquals("Dara" to "liked your post", splitActivityText("Dara", "Dara liked your post"))
        assertEquals("Dara" to "Your post was liked by Dara", splitActivityText("Dara", "Your post was liked by Dara"))
    }
}
