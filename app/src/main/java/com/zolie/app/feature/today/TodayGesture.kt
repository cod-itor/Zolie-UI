package com.zolie.app.feature.today

import kotlin.math.abs
import kotlin.math.exp

enum class DragClaim { WAIT, CLAIM, REJECT }

/** The numbers behind the swipe. Distances in px, speeds in dp per second, progress 0 (Home) to 1 (panel). */
object TodayGesture {
    const val COMMIT = 0.42f
    private const val REACH = 0.9f
    private const val STIFFNESS = 1.6f
    private const val FLICK_OPEN = 900f
    private const val FLICK_BACK = 500f
    private const val FLICK_MIN_PROGRESS = 0.06f
    private const val CLOSE_DISTANCE = 0.25f
    private const val FLICK_CLOSE = 600f
    private const val BULGE_FULL = 0.12f

    /** The screen edges belong to the system Back gesture. */
    fun canStart(x: Float, width: Float, edge: Float): Boolean = x > edge && x < width - edge

    /** Takes the drag only when it is clearly sideways and in the useful direction, so the feed keeps every other one. */
    fun claim(dx: Float, dy: Float, slop: Float, opening: Boolean): DragClaim {
        val useful = if (opening) dx else -dx
        return when {
            useful < -slop -> DragClaim.REJECT
            abs(dy) > slop && abs(dy) * 1.5f >= useful -> DragClaim.REJECT
            useful > slop && useful > abs(dy) * 1.5f -> DragClaim.CLAIM
            else -> DragClaim.WAIT
        }
    }

    /** The further the pull, the less it moves. */
    fun resisted(drag: Float, width: Float): Float =
        if (width <= 0f) 0f else REACH * (1f - exp(-STIFFNESS * drag.coerceAtLeast(0f) / width))

    fun openProgress(drag: Float, width: Float, start: Float, linear: Boolean): Float {
        if (width <= 0f) return start
        val moved = if (linear) drag / width else resisted(drag, width)
        return (start + moved).coerceIn(0f, 1f)
    }

    fun closeProgress(drag: Float, width: Float): Float =
        if (width <= 0f) 1f else (1f + drag.coerceAtMost(0f) / width).coerceIn(0f, 1f)

    fun isArmed(progress: Float): Boolean = progress >= COMMIT

    fun opensOnRelease(progress: Float, velocity: Float): Boolean = when {
        velocity >= FLICK_OPEN && progress >= FLICK_MIN_PROGRESS -> true
        velocity <= -FLICK_BACK -> false
        else -> isArmed(progress)
    }

    fun closesOnRelease(progress: Float, velocity: Float): Boolean = when {
        velocity <= -FLICK_CLOSE -> true
        velocity >= FLICK_CLOSE -> false
        else -> 1f - progress > CLOSE_DISTANCE
    }

    /** Left side of the hint: centred on the finger, but [margin] away from the screen's sides. */
    fun hintX(finger: Float, hint: Float, width: Float, margin: Float): Float =
        (finger - hint / 2).coerceIn(margin, (width - hint - margin).coerceAtLeast(margin))

    /**
     * Top of the hint: just above the finger, which would cover it otherwise, or below when there is no room above.
     * [top] and [bottom] are kept free for the system bars and the dock.
     */
    fun hintY(finger: Float, hint: Float, height: Float, top: Float, bottom: Float, gap: Float): Float {
        val above = finger - gap - hint
        return (if (above >= top) above else finger + gap).coerceIn(top, (height - bottom - hint).coerceAtLeast(top))
    }

    /** Middle of the bulge: at the finger, but the whole bulge stays on the straight part of the panel's edge. */
    fun bulgeY(finger: Float, half: Float, height: Float, corner: Float): Float =
        if (height <= 2 * (half + corner)) height / 2 else finger.coerceIn(half + corner, height - half - corner)

    /** How far the edge bulges, 0..1: it grows with the first pull and flattens as the panel fills the screen. */
    fun bulge(progress: Float): Float = (progress / BULGE_FULL).coerceIn(0f, 1f) * (1f - progress.coerceIn(0f, 1f))

    // Where things are drawn at a given progress, shared with the little demo in the intro.
    fun homeShift(progress: Float, width: Float, linear: Boolean): Float = progress * width * if (linear) 1f else 0.92f
    fun homeScale(progress: Float, linear: Boolean): Float = if (linear) 1f else 1f - progress * 0.04f
    fun panelShift(progress: Float, width: Float): Float = (progress - 1f) * width
    fun panelParallax(progress: Float, width: Float, linear: Boolean): Float = if (linear) 0f else (1f - progress) * width * 0.35f
}

/** While the panel is open, a tap on Home in the dock closes it instead of scrolling the feed to the top. */
class HomeTapFilter(initial: Int) {
    private var last = initial
    private var swallowed = 0

    fun keyFor(taps: Int, panelOpen: Boolean): Int {
        if (taps != last) {
            if (panelOpen) swallowed += taps - last
            last = taps
        }
        return taps - swallowed
    }
}
