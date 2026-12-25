package com.zolie.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.zolie.app.core.di.AppContainer
import com.zolie.app.core.image.StableCacheKeyInterceptor
import com.zolie.app.core.perf.LiteImageInterceptor
import com.zolie.app.core.perf.LiteMode

class ZolieApp : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        LiteMode.init(this)
        container = AppContainer(this)
    }

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .components {
            add(StableCacheKeyInterceptor())
            add(LiteImageInterceptor())
        }
        .respectCacheHeaders(false)
        .crossfade(if (animationsOff() || LiteMode.enabled) 0 else IMAGE_FADE_MS)
        .build()

    private fun animationsOff(): Boolean =
        android.provider.Settings.Global.getFloat(contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

    private companion object {
        const val IMAGE_FADE_MS = 220
    }
}
