package com.zolie.app.core.designsystem.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.sqrt

/** Several springs with one stiffness, stepped together and without allocating. */
internal class SpringSet(size: Int, private val stiffness: Float, dampingRatio: Float) {
    private val values = FloatArray(size)
    private val velocities = FloatArray(size)
    private val targets = FloatArray(size)
    private val damping = 2f * dampingRatio * sqrt(stiffness)

    operator fun get(index: Int): Float = values[index]

    fun aim(index: Int, target: Float) {
        targets[index] = target
    }

    fun snap(index: Int, value: Float) {
        values[index] = value
        targets[index] = value
        velocities[index] = 0f
    }

    fun snapToTargets() {
        for (i in values.indices) snap(i, targets[i])
    }

    /** Moves every spring by [seconds]. False once all of them rest on their targets. */
    fun step(seconds: Float): Boolean {
        val steps = ceil(seconds.coerceAtMost(MAX_FRAME_S) / STEP_S).toInt().coerceAtLeast(1)
        val dt = seconds.coerceAtMost(MAX_FRAME_S) / steps
        var moving = false
        for (i in values.indices) {
            repeat(steps) {
                velocities[i] += (stiffness * (targets[i] - values[i]) - damping * velocities[i]) * dt
                values[i] += velocities[i] * dt
            }
            if (abs(targets[i] - values[i]) < REST && abs(velocities[i]) < REST * 10) snap(i, targets[i]) else moving = true
        }
        return moving
    }

    private companion object {
        const val STEP_S = 0.004f

        /** After a dropped frame the tray carries on from where it was instead of jumping. */
        const val MAX_FRAME_S = 0.05f
        const val REST = 0.002f
    }
}

/**
 * Everything that moves while a finger is on the tray, run by one frame loop. Positions are in slots, so one
 * rest threshold fits all. Layers read a value after [frame], which redraws them without recomposing anything.
 */
internal class ReactionTrayMotion(private val layout: ReactionTrayLayout, private val animationsOff: Boolean) {
    private val count = layout.count
    private val follow = SpringSet(count * 3, stiffness = 650f, dampingRatio = 0.72f)
    private val entrance = SpringSet(count, stiffness = 500f, dampingRatio = 0.6f)
    private val label = SpringSet(2, stiffness = 1_500f, dampingRatio = 0.85f)
    private var frame by mutableIntStateOf(0)

    /** The emoji the label names; it stays while the label fades out. */
    var labelled by mutableIntStateOf(ReactionTrayLayout.NONE)
        private set

    init {
        for (i in 0 until count) {
            follow.snap(i, slots(i, ReactionTrayLayout.NONE))
            follow.snap(count + i, 1f)
            if (animationsOff) entrance.snap(i, 1f)
        }
    }

    fun centerX(index: Int): Float = read { layout.left + follow[index] * layout.slot }
    fun scale(index: Int): Float = read { follow[count + index] }
    fun lift(index: Int): Float = read { follow[count * 2 + index] }
    fun entrance(index: Int): Float = read { entrance[index] }
    fun labelX(): Float = read { layout.left + label[0] * layout.slot }
    fun labelShown(): Float = read { label[1] }

    /** The emojis come in one after the other. */
    suspend fun enter() {
        if (animationsOff) return
        run(entrance) { elapsed ->
            var waiting = false
            for (i in 0 until count) if (elapsed >= i * STAGGER_S) entrance.aim(i, 1f) else waiting = true
            waiting
        }
    }

    /** Call again when another emoji is hovered; the springs keep their speed, so changes stay smooth. */
    suspend fun follow(hovered: Int) {
        for (i in 0 until count) {
            follow.aim(i, slots(i, hovered))
            follow.aim(count + i, layout.scaleOf(i, hovered))
            follow.aim(count * 2 + i, if (i == hovered) 1f else 0f)
        }
        if (hovered != ReactionTrayLayout.NONE) {
            val x = slots(hovered, hovered)
            if (labelled == ReactionTrayLayout.NONE) label.snap(0, x) else label.aim(0, x)
            labelled = hovered
        }
        label.aim(1, if (hovered != ReactionTrayLayout.NONE) 1f else 0f)
        if (animationsOff) {
            follow.snapToTargets()
            label.snapToTargets()
            frame++
        } else {
            run(follow, label) { false }
        }
    }

    private suspend fun run(vararg springs: SpringSet, onFrame: (elapsedSeconds: Float) -> Boolean) {
        val start = withFrameNanos { it }
        var last = start
        var moving = true
        while (moving) {
            withFrameNanos { now ->
                moving = onFrame((now - start) / 1e9f)
                val seconds = (now - last) / 1e9f
                last = now
                for (set in springs) if (set.step(seconds)) moving = true
                frame++
            }
        }
    }

    private fun slots(index: Int, hovered: Int) = (layout.centerOf(index, hovered) - layout.left) / layout.slot

    private inline fun read(value: () -> Float): Float {
        frame
        return value()
    }

    private companion object {
        const val STAGGER_S = 0.025f
    }
}

/**
 * Emojis drawn once at their largest size. Resizing emoji text makes the renderer build the glyph again for
 * every size it passes through; resizing a picture doesn't.
 */
internal object ReactionEmojiImages {
    private var sizePx = 0
    private val images = HashMap<String, ImageBitmap>()

    /** [emojiPx] is the largest font size the emoji is shown at. The picture is a square of [sideFor] that size. */
    @Synchronized
    fun get(emoji: String, emojiPx: Float): ImageBitmap {
        val side = ceil(sideFor(emojiPx)).toInt().coerceAtLeast(1)
        if (side != sizePx) {
            images.clear()
            sizePx = side
        }
        return images.getOrPut(emoji) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = emojiPx
                textAlign = Paint.Align.CENTER
            }
            val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
            Canvas(bitmap).drawText(emoji, side / 2f, side / 2f - (paint.ascent() + paint.descent()) / 2f, paint)
            // Keeps the small sizes smooth, the end of the flight most of all.
            bitmap.setHasMipMap(true)
            bitmap.prepareToDraw()
            bitmap.asImageBitmap()
        }
    }

    fun warmUp(emojis: List<String>, emojiPx: Float) = emojis.forEach { get(it, emojiPx) }

    fun sideFor(emojiPx: Float): Float = emojiPx * 1.3f
}
