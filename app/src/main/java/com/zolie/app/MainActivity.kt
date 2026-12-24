package com.zolie.app

import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.preferences.ThemeMode
import com.zolie.app.core.push.PushIntents

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as ZolieApp).container
        container.pushNotifier.ensureChannels(this)
        lastHandledPush = savedInstanceState?.getString(KEY_HANDLED_PUSH)
        handlePushIntent(intent)

        setContent {
            val themeMode by container.preferences.themeMode.collectAsStateWithLifecycle(ThemeMode.SYSTEM)
            ZolieTheme(themeMode = themeMode) {
                ZolieRoot(container = container)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        (application as ZolieApp).container.realtime.setForeground(true)
    }

    override fun onStop() {
        if (!isChangingConfigurations) {
            (application as ZolieApp).container.realtime.setForeground(false)
        }
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handlePushIntent(intent)
    }

    private var lastHandledPush: String? = null

    private fun handlePushIntent(intent: Intent?) {
        val payload = PushIntents.read(intent) ?: return
        val key = PushIntents.keyOf(intent)
        intent?.let(PushIntents::clear)
        if (key != null && key == lastHandledPush) return
        lastHandledPush = key
        (application as ZolieApp).container.pushRouter.open(payload)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        lastHandledPush?.let { outState.putString(KEY_HANDLED_PUSH, it) }
    }

    private companion object {
        const val KEY_HANDLED_PUSH = "zolie.handled_push"
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            window?.decorView?.dispatchConfigurationChanged(newConfig)
        }
    }
}