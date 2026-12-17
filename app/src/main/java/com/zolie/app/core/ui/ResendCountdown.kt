package com.zolie.app.core.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class ResendCountdown(private val scope: CoroutineScope) {
    var seconds by mutableIntStateOf(0)
        private set

    private var job: Job? = null

    fun start(value: Int) {
        job?.cancel()
        seconds = value.coerceAtLeast(0)
        if (seconds > 0) {
            job = scope.launch {
                while (seconds > 0) {
                    delay(1_000L)
                    seconds -= 1
                }
            }
        }
    }

    fun reset() {
        job?.cancel()
        seconds = 0
    }
}
