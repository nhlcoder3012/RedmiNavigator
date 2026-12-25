package com.redminavigator.core.notification

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/**
 * Navigation notifications in Vietnamese.
 * - "Đang dẫn đường" channel: silent, persistent (for the Foreground Service).
 * - "Cảnh báo rẽ" channel: high importance with vibration. Mi Fitness can forward
 *   these notifications to the watch if the app is enabled in Mi Fitness
 *   (to be verified on the real device).
 */
class NavNotifier(context: Context, private val smallIcon: Int) {

    private val ctx = context.applicationContext
    private val nm = NotificationManagerCompat.from(ctx)
    private var lastAlertText: String? = null
    private var lastAlertAt = 0L

    init {
        createChannels()
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = ctx.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ONGOING, "Đang dẫn đường", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Thông báo cố định khi đang dẫn đường"
                setShowBadge(false)
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ALERTS, "Cảnh báo rẽ", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Hướng dẫn rẽ, đi sai đường, đến nơi"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 250, 120, 250)
            }
        )
    }

    fun canPost(): Boolean =
        nm.areNotificationsEnabled() && (Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    fun buildOngoing(title: String, text: String, content: PendingIntent?, stop: PendingIntent?): Notification =
        NotificationCompat.Builder(ctx, CHANNEL_ONGOING)
            .setSmallIcon(smallIcon)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(content)
            .apply { if (stop != null) addAction(0, "Kết thúc", stop) }
            .build()

    fun updateOngoing(notification: Notification) {
        if (!canPost()) return
        try {
            nm.notify(ID_ONGOING, notification)
        } catch (e: SecurityException) {
            Log.w(TAG, "notify ongoing denied", e)
        }
    }

    /**
     * Post an alert. Deduplicated: the same text within [dedupMillis] is dropped.
     * @return true if posted.
     */
    fun postAlert(text: String, now: Long = System.currentTimeMillis(), dedupMillis: Long = 8_000): Boolean {
        if (!canPost()) return false
        if (text == lastAlertText && now - lastAlertAt < dedupMillis) return false
        lastAlertText = text
        lastAlertAt = now
        val n = NotificationCompat.Builder(ctx, CHANNEL_ALERTS)
            .setSmallIcon(smallIcon)
            .setContentTitle(text)
            .setContentText("Redmi Navigator")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setAutoCancel(true)
            .setTimeoutAfter(45_000)
            .setVibrate(longArrayOf(0, 250, 120, 250))
            .build()
        return try {
            nm.notify(ID_ALERT, n)
            true
        } catch (e: SecurityException) {
            Log.w(TAG, "notify alert denied", e)
            false
        }
    }

    fun cancelAll() {
        nm.cancel(ID_ALERT)
        nm.cancel(ID_ONGOING)
    }

    companion object {
        const val CHANNEL_ONGOING = "navigation_ongoing"
        const val CHANNEL_ALERTS = "navigation_alerts"
        const val ID_ONGOING = 1001
        const val ID_ALERT = 1002
        private const val TAG = "NavNotifier"
    }
}
