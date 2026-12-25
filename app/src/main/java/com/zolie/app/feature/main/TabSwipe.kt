package com.zolie.app.feature.main

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.sign

/**
 * Swiping sideways in the middle of the screen moves between the tabs in the bar, in the bar's order.
 * Only real tab pages take part; bar items that open a screen on top (Messages, Notifications, Explore, Events)
 * are skipped. Cambodia Today sits left of Home and keeps its own swipe.
 */
object TabSwipeRules {
    const val COMMIT_FRACTION = 0.25f
    const val COMMIT_VELOCITY_DP = 900f
    const val DOMINANCE = 1.5f

    fun pages(dock: List<DockItem>): List<MainTab> = dock.mapNotNull { it.tab }.distinct()

    /** [direction] +1 is the next page (swipe left), -1 the previous one (swipe right). */
    fun neighbor(pages: List<MainTab>, current: MainTab, direction: Int): MainTab? {
        val index = pages.indexOf(current)
        if (index < 0) return null
        return pages.getOrNull(index + direction)
    }

    /** A swipe right on Home belongs to Cambodia Today, which opens to its left. */
    fun todayOwns(current: MainTab, dx: Float): Boolean = current == MainTab.HOME && dx > 0f

    fun claims(dx: Float, dy: Float, slop: Float): Boolean = abs(dx) > slop && abs(dx) > abs(dy) * DOMINANCE

    fun inSystemEdge(x: Float, width: Float, edge: Float): Boolean = x < edge || x > width - edge

    /** Far enough, or fast enough in the same direction. */
    fun commits(drag: Float, width: Float, velocity: Float, velocityThreshold: Float): Boolean {
        if (drag == 0f) return false
        val sameWay = velocity == 0f || sign(velocity) == sign(drag)
        return abs(drag) >= width * COMMIT_FRACTION || (sameWay && abs(velocity) >= velocityThreshold)
    }

    fun directionOf(drag: Float): Int = if (drag < 0f) 1 else -1
}

/**
 * Follows a sideways drag that nothing inside took (photo carousels, the story row and the Sneh deck win),
 * then reports where it settled: a neighbouring tab, or null to spring back.
 */
fun Modifier.tabSwipe(
    enabled: Boolean,
    pages: List<MainTab>,
    current: MainTab,
    onDrag: (Float) -> Unit,
    onSettle: (target: MainTab?, velocity: Float) -> Unit
): Modifier = if (!enabled) this else pointerInput(pages, current) {
    val edge = 24.dp.toPx()
    val velocityThreshold = TabSwipeRules.COMMIT_VELOCITY_DP * density
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val width = size.width.toFloat()
        if (TabSwipeRules.inSystemEdge(down.position.x, width, edge)) return@awaitEachGesture
        var start = down.position
        while (true) {
            val event = awaitPointerEvent()
            if (event.changes.size > 1) return@awaitEachGesture
            val change = event.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
            if (!change.pressed || change.isConsumed) return@awaitEachGesture
            val moved = change.position - down.position
            if (TabSwipeRules.claims(moved.x, moved.y, viewConfiguration.touchSlop)) {
                if (TabSwipeRules.todayOwns(current, moved.x)) return@awaitEachGesture
                if (TabSwipeRules.neighbor(pages, current, TabSwipeRules.directionOf(moved.x)) == null) return@awaitEachGesture
                start = change.position
                change.consume()
                break
            }
            if (abs(moved.y) > viewConfiguration.touchSlop) return@awaitEachGesture
        }
        val tracker = VelocityTracker()
        var drag = 0f
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            tracker.addPointerInputChange(change)
            if (!change.pressed) break
            drag = change.position.x - start.x
            change.consume()
            onDrag(drag)
        }
        val velocity = tracker.calculateVelocity().x
        val target = if (TabSwipeRules.commits(drag, width, velocity, velocityThreshold)) {
            TabSwipeRules.neighbor(pages, current, TabSwipeRules.directionOf(drag))
        } else null
        onSettle(target, velocity)
    }
}
