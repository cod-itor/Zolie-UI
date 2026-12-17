package com.zolie.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.zolie.app.core.di.AppContainer
import com.zolie.app.core.image.StableCacheKeyInterceptor

class ZolieApp : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .components { add(StableCacheKeyInterceptor()) }
        .respectCacheHeaders(false)
        .build()
}
