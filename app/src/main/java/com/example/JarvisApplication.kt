package com.example

import android.app.Application
import com.example.ai.ensureFirebaseAppInitialized
import com.example.core.AppContainer
import com.example.notifications.JarvisNotificationManager

class JarvisApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        ensureFirebaseAppInitialized(this)
        JarvisNotificationManager.ensureChannels(this)
    }
}
