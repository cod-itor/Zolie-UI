package com.zolie.app

import com.zolie.app.core.navigation.ZolieRoute
import com.zolie.app.core.push.PushDestination
import com.zolie.app.core.push.PushKind
import com.zolie.app.core.push.PushNotifierRules
import com.zolie.app.core.push.PushPayload
import com.zolie.app.core.push.PushRouter
import com.zolie.app.core.push.toRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PushRoutingTest {
    @Test fun messageRequestKind() = assertEquals(PushKind.MESSAGE_REQUEST, PushPayload("message_request").kind)
    @Test fun messagesSummaryKind() = assertEquals(PushKind.MESSAGE, PushPayload("zolie_messages_summary").kind)
    @Test fun unknownTypeIsActivity() = assertEquals(PushKind.ACTIVITY, PushPayload("something_new").kind)

    @Test fun newMessageWithConversation() =
        assertEquals(PushDestination.Conversation("c"), PushDestination.from(PushPayload("new_message", conversationId = "c")))
    @Test fun newMessageWithoutConversationIsInbox() =
        assertEquals(PushDestination.Inbox, PushDestination.from(PushPayload("new_message")))
    @Test fun requestWithConversation() =
        assertEquals(PushDestination.Conversation("c"), PushDestination.from(PushPayload("message_request", conversationId = "c")))
    @Test fun requestWithoutConversationIsRequests() =
        assertEquals(PushDestination.MessageRequests, PushDestination.from(PushPayload("message_request")))

    @Test fun inboxRoute() = assertEquals(ZolieRoute.Inbox, PushDestination.Inbox.toRoute())
    @Test fun requestsRoute() = assertEquals(ZolieRoute.MessageRequests, PushDestination.MessageRequests.toRoute())
    @Test fun activitySummaryRoutesToNotifications() = assertEquals(
        ZolieRoute.Notifications,
        PushDestination.from(PushPayload(PushPayload.TYPE_ACTIVITY_SUMMARY)).toRoute()
    )

    @Test fun openTwiceGivesDifferentIds() {
        val router = PushRouter()
        val p = PushPayload("new_message", conversationId = "c")
        router.open(p)
        val first = router.pending.value!!
        router.open(p)
        val second = router.pending.value!!
        assertNotEquals(first.id, second.id)
        assertEquals(first.destination, second.destination)
    }

    @Test fun consumeOnlyClearsMatchingId() {
        val router = PushRouter()
        router.open(PushPayload("new_message"))
        val id = router.pending.value!!.id
        router.consume(id + 1)
        assertNotNull(router.pending.value)
        router.consume(id)
        assertNull(router.pending.value)
    }

    @Test fun summaryActivity() =
        assertEquals(PushPayload.TYPE_ACTIVITY_SUMMARY, PushNotifierRules.summaryPayload(false, listOf("a")).type)
    @Test fun summarySingleConversation() {
        val p = PushNotifierRules.summaryPayload(true, listOf("a"))
        assertEquals(PushPayload.TYPE_MESSAGES_SUMMARY, p.type)
        assertEquals("a", p.conversationId)
    }
    @Test fun summaryManyOrNoneHasNoConversation() {
        assertNull(PushNotifierRules.summaryPayload(true, listOf("a", "b")).conversationId)
        assertNull(PushNotifierRules.summaryPayload(true, emptyList()).conversationId)
    }
}
