package com.zolie.app.core.ui

import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

class OptimisticToggles<K>(private val scope: CoroutineScope) {
    private val inFlight = mutableSetOf<K>()

    fun <S> toggle(
        key: K,
        current: S,
        optimistic: S,
        apply: (S) -> Unit,
        request: suspend () -> ApiResult<*>,
        onError: (AppError) -> Unit
    ): Boolean {
        if (!inFlight.add(key)) return false
        apply(optimistic)
        scope.launch {
            try {
                val result = request()
                if (result is ApiResult.Failure) {
                    apply(current)
                    onError(result.error)
                }
            } finally {
                inFlight.remove(key)
            }
        }
        return true
    }

    fun isBusy(key: K): Boolean = key in inFlight
}
