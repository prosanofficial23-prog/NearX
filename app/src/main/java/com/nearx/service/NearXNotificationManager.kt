package com.nearx.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import com.nearx.R
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NearXNotificationManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    fun createChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val messages = NotificationChannel(
                CHANNEL_MESSAGES,
                context.getString(R.string.notification_channel_messages),
                NotificationManager.IMPORTANCE_HIGH
            )
            val transfers = NotificationChannel(
                CHANNEL_TRANSFERS,
                context.getString(R.string.notification_channel_transfers),
                NotificationManager.IMPORTANCE_LOW
            )
            val connection = NotificationChannel(
                CHANNEL_CONNECTION,
                context.getString(R.string.notification_channel_connection),
                NotificationManager.IMPORTANCE_MIN
            )
            manager.createNotificationChannels(listOf(messages, transfers, connection))
        }
    }

    fun buildServiceNotification(title: String, text: String): Notification =
        NotificationCompat.Builder(context, CHANNEL_CONNECTION)
            .setSmallIcon(R.drawable.ic_nearx_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setSilent(true)
            .build()

    fun notifyMessage(id: Int, senderName: String, preview: String) {
        val notification = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_nearx_notification)
            .setContentTitle(senderName)
            .setContentText(preview)
            .setAutoCancel(true)
            .build()
        manager.notify(id, notification)
    }

    companion object {
        const val CHANNEL_MESSAGES = "nearx_messages"
        const val CHANNEL_TRANSFERS = "nearx_transfers"
        const val CHANNEL_CONNECTION = "nearx_connection"
    }
}
