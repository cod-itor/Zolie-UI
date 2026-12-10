package com.zolie.app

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

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as ZolieApp).container

        setContent {
            val themeMode by container.preferences.themeMode.collectAsStateWithLifecycle(ThemeMode.SYSTEM)
            ZolieTheme(themeMode = themeMode) {
                ZolieRoot(container = container)
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            window?.decorView?.dispatchConfigurationChanged(newConfig)
        }
    }
}