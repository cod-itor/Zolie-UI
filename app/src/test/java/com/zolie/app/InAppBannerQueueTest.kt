package com.zolie.app

import com.zolie.app.core.ui.InAppBanner
import com.zolie.app.core.ui.InAppBannerQueue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InAppBannerQueueTest {
    private val queue = InAppBannerQueue<Unit>()

    private fun banner(key: String, message: Boolean = false, body: String = key) =
        InAppBanner(key = key, isMessage = message, title = key, body = body, target = Unit)

    private fun add(key: String, at: Long, message: Boolean = false, body: String = key) =
        queue.add(banner(key, message, body), at)

    private fun next(at: Long, blocked: Boolean = false) = queue.showNext(at, blocked)

    private fun keys() = queue.current?.banners?.map { it.key }

    @Test
    fun aDifferentBannerJoinsTheShownOneWithinTwoSecondsAndWaitsAfterThat() {
        add("a", 0)
        next(0)
        add("b", 1_900)
        assertEquals(2, queue.current?.count)
        assertNull(queue.current?.single)

        add("c", 2_100)
        assertEquals(listOf("a", "b"), keys())
        queue.dismiss()
        next(2_200)
        assertEquals(listOf("c"), keys())
    }

    @Test
    fun aNewMessageInTheSameChatReplacesTheShownOneAndCountsAddUp() {
        add("chat:1", 0, message = true, body = "first")
        next(0)
        add("chat:1", 10_000, message = true, body = "second")
        assertEquals("second", queue.current?.single?.body)
        assertEquals(2, queue.current?.count)
        add("chat:1", 20_000, message = true, body = "third")
        assertEquals(3, queue.current?.count)
    }

    @Test
    fun theSameKeyThatIsNotAMessageReplacesWithoutAdding() {
        add("activity:1", 0, body = "old")
        next(0)
        add("activity:1", 10_000, body = "new")
        assertEquals("new", queue.current?.single?.body)
        assertEquals(1, queue.current?.count)
    }

    @Test
    fun waitingBannersThatArriveTogetherShareOneGroup() {
        add("a", 0)
        next(0)
        add("b", 5_000)
        add("c", 6_500)
        add("d", 9_000)
        queue.dismiss()
        next(9_000)
        assertEquals(listOf("b", "c"), keys())
        queue.dismiss()
        next(9_100)
        assertEquals(listOf("d"), keys())
    }

    @Test
    fun nothingNewIsShownWhileOneIsOnScreenOrWhileBlocked() {
        add("a", 0)
        next(0, blocked = true)
        assertNull(queue.current)
        next(100)
        add("b", 3_000)
        next(3_000)
        assertEquals(listOf("a"), keys())
    }

    @Test
    fun afterThreeInARowTheRestBecomesOneSummary() {
        (0..5).forEach { add("k$it", it * 3_000L) }
        repeat(3) {
            next(15_000)
            assertEquals(listOf("k$it"), keys())
            queue.dismiss()
        }
        next(15_000)
        assertEquals(listOf("k3", "k4", "k5"), keys())
        queue.dismiss()
        next(15_000)
        assertNull(queue.current)
    }

    @Test
    fun aPauseWithNothingWaitingStartsANewRow() {
        repeat(3) {
            add("k$it", it * 10_000L)
            next(it * 10_000L)
            queue.dismiss()
        }
        add("x", 40_000)
        add("y", 43_000)
        next(43_000)
        assertEquals(listOf("x"), keys())
    }

    @Test
    fun blockedBannersShowLaterUnlessTheyAreOlderThanThirtySeconds() {
        add("old", 0)
        add("fresh", 10_000)
        next(10_000, blocked = true)
        assertNull(queue.current)
        next(30_001)
        assertEquals(listOf("fresh"), keys())
        queue.dismiss()
        next(30_002)
        assertNull(queue.current)
    }

    @Test
    fun removeDropsMatchesFromTheShownAndTheWaitingBanners() {
        add("a", 0)
        add("chat:1", 500, message = true)
        next(500)
        add("chat:1-later", 5_000, message = true)
        add("b", 5_100)
        queue.remove { it.isMessage }
        assertEquals(listOf("a"), keys())
        queue.dismiss()
        next(5_200)
        assertEquals(listOf("b"), keys())

        queue.remove { true }
        assertNull(queue.current)
    }

    @Test
    fun theNewestMessageWinsEvenWhenItsLookupFinishedFirst() {
        val queue = InAppBannerQueue<Unit>()
        fun message(body: String, order: Long) =
            InAppBanner(key = "chat:1", isMessage = true, title = "Dara", body = body, target = Unit, order = order)
        listOf(message("first", 1), message("third", 3), message("second", 2)).forEach { queue.add(it, now = 0) }
        queue.showNext(0, blocked = false)
        assertEquals("third", queue.current?.single?.body)
        assertEquals(3, queue.current?.count)
    }
}
