package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R

class NotificationHelper(private val context: Context) {
    companion object {
        const val CHANNEL_CHAT = "basar_malik_chat"
        const val CHANNEL_NOTICES = "basar_malik_notices"
        const val CHANNEL_RENT = "basar_malik_rent"
    }

    init {
        createChannels()
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channels = listOf(
                NotificationChannel(
                    CHANNEL_CHAT,
                    "Chat Messages",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply { description = "Building group and private 1-to-1 chat alerts" },
                NotificationChannel(
                    CHANNEL_NOTICES,
                    "Building Notices",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply { description = "Water, electricity, and maintenance announcements" },
                NotificationChannel(
                    CHANNEL_RENT,
                    "Rent & Overdue Reminders",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply { description = "Monthly invoice generation and 5th/10th overdue reminders" }
            )
            channels.forEach { manager.createNotificationChannel(it) }
        }
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun notifyNewMessage(title: String, message: String, notificationId: Int) {
        post(CHANNEL_CHAT, title, message, notificationId)
    }

    fun notifyNewNotice(title: String, body: String, notificationId: Int) {
        post(CHANNEL_NOTICES, title, body, notificationId)
    }

    fun notifyRentEvent(title: String, body: String, notificationId: Int) {
        post(CHANNEL_RENT, title, body, notificationId)
    }

    private fun post(channelId: String, title: String, body: String, notificationId: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (_: SecurityException) {
            // Ignored if notification permission is revoked at runtime
        }
    }
}
