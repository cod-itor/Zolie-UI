package com.zolie.app.core.ui

import kotlin.math.exp

enum class PullPhase { IDLE, PULLING, ARMED, REFRESHING, DONE, FAILED }

/** Distances in px. Feel tuned to Instagram/X: content follows the finger with growing resistance. */
class PullRefreshMath(
    val triggerPx: Float,
    val restPx: Float,
    val maxPx: Float
) {
    fun offsetFor(drag: Float): Float {
        if (drag <= 0f) return 0f
        return maxPx * (1f - exp(-drag / maxPx))
    }

    fun dragFor(offset: Float): Float {
        if (offset <= 0f) return 0f
        val clamped = offset.coerceAtMost(maxPx * 0.999f)
        return -maxPx * kotlin.math.ln(1f - clamped / maxPx)
    }

    fun progress(offset: Float): Float = (offset / triggerPx).coerceIn(0f, 1f)

    fun phaseWhileDragging(offset: Float): PullPhase = when {
        offset <= 0f -> PullPhase.IDLE
        offset >= triggerPx -> PullPhase.ARMED
        else -> PullPhase.PULLING
    }

    fun shouldRefreshOnRelease(offset: Float, refreshing: Boolean): Boolean = !refreshing && offset >= triggerPx

    fun settleTarget(refreshing: Boolean, willRefresh: Boolean): Float = if (refreshing || willRefresh) restPx else 0f

    companion object {
        const val MIN_VISIBLE_MS = 600L
        const val RESULT_BEAT_MS = 650L
    }
}
