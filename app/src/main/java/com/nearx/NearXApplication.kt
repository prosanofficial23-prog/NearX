package com.nearx

import android.app.Application
import com.nearx.service.NearXNotificationManager
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class NearXApplication : Application() {
    @Inject
    lateinit var notificationManager: NearXNotificationManager

    override fun onCreate() {
        super.onCreate()
        notificationManager.createChannels()
    }
}
