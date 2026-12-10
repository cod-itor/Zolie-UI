package com.zolie.app

import android.app.Application
import com.zolie.app.core.di.AppContainer

class ZolieApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}