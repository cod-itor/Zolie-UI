package com.zolie.app.core.designsystem.components

import kotlin.math.hypot

/**
 * Where the tray sits, in the picker overlay's own pixels. The overlay is as wide as the screen and starts
 * [overlayTop] pixels down the window, so window x and overlay x are the same.
 */
data class ReactionTrayLayout(
    val left: Float,
    val top: Float,
    val height: Float,
    val slot: Float,
    val padding: Float,
    val count: Int,
    val overlayTop: Float,
    val overlayWidth: Float,
    val overlayHeight: Float,
    /** Centre of the button's emoji: where a chosen emoji lands. */
    val targetX: Float,
    val targetY: Float
) {
    val width: Float get() = slot * count + padding * 2
    val centerY: Float get() = top + height / 2

    /** The hovered slot takes [HOVER_SCALE] of a slot; the others share what is left, so the tray keeps its width. */
    fun scaleOf(index: Int, hovered: Int): Float = when {
        hovered !in 0 until count -> 1f
        index == hovered -> HOVER_SCALE
        else -> (count - HOVER_SCALE) / (count - 1)
    }

    fun centerOf(index: Int, hovered: Int): Float {
        var x = left + padding
        for (i in 0 until index) x += slot * scaleOf(i, hovered)
        return x + slot * scaleOf(index, hovered) / 2
    }

    /**
     * The emoji under the finger with the sizes now on screen, or [NONE] outside the tray. [slop] is how far
     * outside still counts, because a finger hides what it touches.
     */
    fun indexAt(x: Float, y: Float, hovered: Int, slop: Float): Int {
        if (y < top - slop || y > top + height + slop) return NONE
        if (x < left - slop || x > left + width + slop) return NONE
        var edge = left + padding
        for (i in 0 until count - 1) {
            edge += slot * scaleOf(i, hovered)
            if (x < edge) return i
        }
        return count - 1
    }

    companion object {
        const val NONE = -1
        const val HOVER_SCALE = 1.7f

        /** Above the button and centred on it, kept on screen; below it when there is no room above. */
        fun place(
            anchorLeft: Float,
            anchorTop: Float,
            anchorWidth: Float,
            anchorHeight: Float,
            screenWidth: Float,
            topInset: Float,
            count: Int,
            maxSlot: Float,
            height: Float,
            padding: Float,
            margin: Float,
            gap: Float,
            headroom: Float,
            targetInset: Float
        ): ReactionTrayLayout {
            val slot = minOf(maxSlot, (screenWidth - margin * 2 - padding * 2) / count)
            val width = slot * count + padding * 2
            val left = (anchorLeft + anchorWidth / 2 - width / 2).coerceIn(margin, maxOf(margin, screenWidth - margin - width))
            val above = anchorTop - gap - height
            val top = if (above - headroom >= topInset) above else anchorTop + anchorHeight + gap
            val overlayTop = minOf(top - headroom, anchorTop)
            return ReactionTrayLayout(
                left = left,
                top = top - overlayTop,
                height = height,
                slot = slot,
                padding = padding,
                count = count,
                overlayTop = overlayTop,
                overlayWidth = screenWidth,
                overlayHeight = maxOf(top + height, anchorTop + anchorHeight) - overlayTop,
                targetX = anchorLeft + targetInset,
                targetY = anchorTop + anchorHeight / 2 - overlayTop
            )
        }
    }
}

sealed interface ReactionRelease {
    /** A short press: like, or take the reaction back. */
    data object Tap : ReactionRelease

    /** Held and lifted in place: the tray waits for a tap. */
    data object KeepOpen : ReactionRelease

    data class Select(val index: Int) : ReactionRelease
    data object Cancel : ReactionRelease
}

/** One finger on the react button (or on the open tray), without any Compose in it so it can be tested. */
class ReactionGesture(private val touchSlop: Float, private val hoverSlop: Float) {
    var hovered: Int = ReactionTrayLayout.NONE
        private set
    private var layout: ReactionTrayLayout? = null
    private var startX = 0f
    private var startY = 0f
    private var dragged = false

    /** The press became a long press at ([x], [y]). Nothing is hovered until the finger really moves. */
    fun longPress(layout: ReactionTrayLayout, x: Float, y: Float) {
        this.layout = layout
        startX = x
        startY = y
    }

    /** The finger went down on a tray that was already open: what it touches is hovered at once. */
    fun pressTray(layout: ReactionTrayLayout, x: Float, y: Float) {
        this.layout = layout
        dragged = true
        hovered = layout.indexAt(x, y, ReactionTrayLayout.NONE, slop = 0f)
    }

    /** True when another emoji (or none) is hovered now. */
    fun moveTo(x: Float, y: Float): Boolean {
        val tray = layout ?: return false
        if (!dragged) {
            if (hypot(x - startX, y - startY) < touchSlop) return false
            dragged = true
        }
        val next = tray.indexAt(x, y, hovered, hoverSlop)
        if (next == hovered) return false
        hovered = next
        return true
    }

    fun release(): ReactionRelease = when {
        layout == null -> ReactionRelease.Tap
        !dragged -> ReactionRelease.KeepOpen
        hovered != ReactionTrayLayout.NONE -> ReactionRelease.Select(hovered)
        else -> ReactionRelease.Cancel
    }
}
