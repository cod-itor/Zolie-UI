package com.zolie.app.feature.main

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import kotlin.math.sign

class DockAutoHide(private val thresholdPx: Float) : NestedScrollConnection {
    var hidden by mutableStateOf(false)
        private set
    var enabled: Boolean = true
        set(value) {
            field = value
            if (!value) show()
        }

    private var accumulated = 0f

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        onScrollDelta(available.y)
        return Offset.Zero
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (available.y > 0f) show()
        return Offset.Zero
    }

    fun onScrollDelta(dy: Float) {
        if (!enabled || dy == 0f) return
        if (accumulated != 0f && sign(dy) != sign(accumulated)) accumulated = 0f
        accumulated += dy
        when {
            accumulated <= -thresholdPx -> {
                hidden = true
                accumulated = 0f
            }
            accumulated >= thresholdPx -> show()
        }
    }

    fun show() {
        hidden = false
        accumulated = 0f
    }
}
