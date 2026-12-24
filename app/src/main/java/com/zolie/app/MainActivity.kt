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
        if (savedInstanceState == null) {
            handlePushIntent(intent)
        }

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

    private fun handlePushIntent(intent: Intent?) {
        val payload = PushIntents.read(intent) ?: return
        (application as ZolieApp).container.pushRouter.open(payload)
        intent?.let(PushIntents::clear)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            window?.decorView?.dispatchConfigurationChanged(newConfig)
        }
    }
}