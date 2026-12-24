package com.zolie.app.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.zolie.app.ZolieApp
import com.zolie.app.core.push.PushPayload

/** Debug builds only: posts a local notification exactly like a real push, for testing taps. */
class DebugPushReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val data = intent.extras?.keySet().orEmpty()
            .mapNotNull { key -> intent.getStringExtra(key)?.let { key to it } }
            .toMap()
        val payload = PushPayload.fromData(data) ?: return
        val pending = goAsync()
        Thread {
            try {
                (context.applicationContext as ZolieApp).container.pushNotifier.show(payload)
            } finally {
                pending.finish()
            }
        }.start()
    }
}
