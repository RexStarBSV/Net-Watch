package io.github.rexstarbsv.netwatch

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context

object Channels {
    const val WATCH = "watch"
    const val ALERT = "alert"
    const val INFO = "info"

    fun ensure(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        // LOW, not MIN: MIN hides the status bar icon, and the icon is the one thing the user wants to see.
        nm.createNotificationChannel(NotificationChannel(WATCH, "Watching", NotificationManager.IMPORTANCE_LOW).apply {
            setShowBadge(false); enableVibration(false); setSound(null, null)
            lockscreenVisibility = Notification.VISIBILITY_SECRET
        })
        nm.createNotificationChannel(NotificationChannel(ALERT, "Connection lost", NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(INFO, "Restored and fix results", NotificationManager.IMPORTANCE_LOW).apply {
            setShowBadge(false); enableVibration(false); setSound(null, null)
        })
    }
}
