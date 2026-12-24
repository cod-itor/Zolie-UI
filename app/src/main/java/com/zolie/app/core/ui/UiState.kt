package com.zolie.app.core.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.LaunchedEffect
import com.zolie.app.core.network.NetworkStatus
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ZolieEmptyState
import com.zolie.app.core.designsystem.components.ZolieErrorState
import com.zolie.app.core.designsystem.theme.ZolieMotion
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.resolveMessage

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Content<T>(val data: T, val refreshing: Boolean = false) : UiState<T>
    data object Empty : UiState<Nothing>
    data class Error(val error: AppError) : UiState<Nothing> {
        val isOffline: Boolean get() = error is AppError.Network
    }
}

fun <T> UiState<T>.dataOrNull(): T? = (this as? UiState.Content<T>)?.data

fun <T> List<T>.toUiState(): UiState<List<T>> = if (isEmpty()) UiState.Empty else UiState.Content(this)

data class EmptySpec(
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null
)

@Composable
fun <T> ZolieStateContent(
    state: UiState<T>,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    empty: EmptySpec = EmptySpec(
        icon = Icons.Outlined.Inbox,
        title = stringResource(R.string.state_empty_title),
        subtitle = stringResource(R.string.state_empty_body)
    ),
    loading: @Composable () -> Unit,
    content: @Composable (T) -> Unit
) {
    AnimatedContent(
        targetState = state,
        transitionSpec = { fadeIn(tween(ZolieMotion.STANDARD_MS)) togetherWith fadeOut(tween(ZolieMotion.FAST_MS)) },
        contentKey = { it::class },
        modifier = modifier,
        label = "uiState"
    ) { current ->
        when (current) {
            UiState.Loading -> loading()
            UiState.Empty -> Box(modifier = Modifier.fillMaxSize()) {
                ZolieEmptyState(
                    icon = empty.icon,
                    title = empty.title,
                    subtitle = empty.subtitle,
                    actionLabel = empty.actionLabel,
                    onAction = empty.onAction
                )
            }
            is UiState.Error -> {
                val context = LocalContext.current
                if (current.isOffline) {
                    RetryWhenOnline(onRetry)
                    ZolieErrorState(onRetry = onRetry)
                } else {
                    ZolieErrorState(
                        onRetry = onRetry,
                        title = stringResource(R.string.state_error_generic),
                        message = current.error.resolveMessage(context)
                    )
                }
            }
            is UiState.Content -> content(current.data)
        }
    }
}

/** Retries an offline screen by itself as soon as the phone is back online. */
@Composable
fun RetryWhenOnline(onRetry: () -> Unit) {
    val retry by rememberUpdatedState(onRetry)
    LaunchedEffect(Unit) { NetworkStatus.restored.collect { retry() } }
}
