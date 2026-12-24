package com.zolie.app.feature.people

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.resolveMessage
import com.zolie.app.core.ui.CursorPager
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

sealed interface PeopleMessage {
    data class Error(val error: AppError) : PeopleMessage
    data class Text(@param:StringRes val res: Int, val args: List<Any> = emptyList()) : PeopleMessage
}

fun PeopleMessage.resolve(context: Context): String = when (this) {
    is PeopleMessage.Error -> error.resolveMessage(context)
    is PeopleMessage.Text -> context.getString(res, *args.toTypedArray())
}

/** Base for this area's ViewModels: one-off messages (errors and confirmations) shown as a snackbar. */
abstract class PeopleViewModel : ViewModel() {
    private val channel = Channel<PeopleMessage>(Channel.BUFFERED)
    val messages: Flow<PeopleMessage> = channel.receiveAsFlow()

    protected fun showError(error: AppError) {
        channel.trySend(PeopleMessage.Error(error))
    }

    protected fun showText(@StringRes res: Int, vararg args: Any) {
        channel.trySend(PeopleMessage.Text(res, args.toList()))
    }
}

@Composable
fun MessageEffect(viewModel: PeopleViewModel) {
    val context = LocalContext.current
    val host = LocalPeopleHost.current
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { host.showMessage(it.resolve(context)) }
    }
}

@Composable
fun PagerErrorEffect(pager: CursorPager<*, *>) {
    val context = LocalContext.current
    val host = LocalPeopleHost.current
    val current by rememberUpdatedState(pager)
    LaunchedEffect(pager.loadMoreError) {
        val error = current.loadMoreError ?: return@LaunchedEffect
        host.showMessage(error.resolveMessage(context))
        current.consumeLoadMoreError()
    }
}
