package com.zolie.app.feature.feed

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import com.zolie.app.R
import com.zolie.app.core.network.ApiErrorCode
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.resolveMessage
import kotlinx.coroutines.flow.Flow

sealed interface FeedMessage {
    data class Text(@param:StringRes val resId: Int) : FeedMessage
    data class Error(val error: AppError) : FeedMessage

    fun resolve(context: Context): String = when (this) {
        is Text -> context.getString(resId)
        is Error -> error.feedMessage(context)
    }
}

/** Codes only this area uses get their own words; validation errors never show the raw server text. */
fun AppError.feedMessage(context: Context): String {
    if (this is AppError.Api && messageResId == null) {
        return context.getString(
            when (code) {
                "POLL_ENDED" -> R.string.feed_error_poll_ended
                "ALREADY_VOTED" -> R.string.feed_error_already_voted
                "ALREADY_ANSWERED" -> R.string.feed_error_already_answered
                "UNSUPPORTED_MEDIA_TYPE" -> R.string.feed_error_media_type
                ApiErrorCode.FORBIDDEN -> R.string.feed_error_not_allowed
                ApiErrorCode.VALIDATION_FAILED -> R.string.feed_error_check_details
                ApiErrorCode.RULE_VIOLATION -> R.string.feed_error_rule
                else -> R.string.state_error_generic
            }
        )
    }
    return resolveMessage(context)
}

fun AppError.hasCode(code: String): Boolean = this is AppError.Api && this.code == code

@Composable
fun CollectMessages(messages: Flow<FeedMessage>, onShowMessage: (String) -> Unit) {
    val context = LocalContext.current
    val show by rememberUpdatedState(onShowMessage)
    LaunchedEffect(messages) {
        messages.collect { show(it.resolve(context)) }
    }
}
