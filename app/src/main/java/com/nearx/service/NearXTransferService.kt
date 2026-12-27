package com.nearx.service

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Foreground service keeping Bluetooth Classic RFCOMM sockets and chunked file transfers alive
 * reliably while the user switches apps or turns off the screen.
 */
@AndroidEntryPoint
class NearXTransferService : Service() {

    @Inject
    lateinit var notificationManager: NearXNotificationManager

    override fun onCreate() {
        super.onCreate()
        notificationManager.createChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val label = intent?.getStringExtra(EXTRA_STATUS_TEXT)
            ?: "Bluetooth link ready (offline mode)"
        val notification = notificationManager.buildServiceNotification("NearX", label)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE or
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            }
            startForeground(NOTIFICATION_ID, notification, type)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val NOTIFICATION_ID = 4101
        const val EXTRA_STATUS_TEXT = "extra_status_text"
    }
}
