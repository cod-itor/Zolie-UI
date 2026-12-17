package com.zolie.app.core.push

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.zolie.app.ZolieApp
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

class ZolieMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        val container = (application as? ZolieApp)?.container ?: return
        container.pushRegistrar.onNewToken(token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val container = (application as? ZolieApp)?.container ?: return
        if (container.authGateway.currentAccount() == null) return
        val payload = PushPayload.fromData(message.data) ?: return
        val locale = runBlocking {
            withTimeoutOrNull(LOCALE_TIMEOUT_MS) { container.preferences.locale.first() }
        }?.let { Locale.forLanguageTag(it.tag) }
        container.pushNotifier.show(payload, locale)
    }

    private companion object {
        const val LOCALE_TIMEOUT_MS = 1_000L
    }
}
