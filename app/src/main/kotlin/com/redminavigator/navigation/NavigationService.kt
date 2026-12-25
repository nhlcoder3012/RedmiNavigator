package com.redminavigator.navigation

import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.redminavigator.MainActivity
import com.redminavigator.container
import com.redminavigator.core.navigation.SessionEvent
import com.redminavigator.core.navigation.SessionState
import com.redminavigator.core.navigation.SessionStatus
import com.redminavigator.core.navigation.ViText
import com.redminavigator.core.notification.NavNotifier
import com.redminavigator.core.smartwatch.WatchProtocol
import com.redminavigator.core.smartwatch.WatchStateThrottler
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

/**
 * Foreground Service (type location): keeps navigating when the screen is off, the phone is locked,
 * or the user switches to another app.
 */
class NavigationService : LifecycleService() {

    private val c by lazy { container }
    private var locationJob: Job? = null
    private var started = false
    private var lastOngoingText: String? = null
    private val throttler = WatchStateThrottler()
    private var watchSeq = 0L

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_STOP -> {
                c.navigation.stop()
                shutdown()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                if (!goForeground()) return START_NOT_STICKY
                begin()
            }
            else -> {
                // The system restarted the service after killing the process (START_STICKY).
                if (!goForeground()) return START_NOT_STICKY
                lifecycleScope.launch {
                    val err = c.navigation.resumeSavedTrip()
                    if (err != null) {
                        Log.w(TAG, "Cannot resume trip: $err")
                        shutdown()
                    }
                    // If it succeeded, start() sent ACTION_START again -> begin().
                }
            }
        }
        return START_STICKY
    }

    private fun goForeground(): Boolean = try {
        val n = c.notifier.buildOngoing("Redmi Navigator", "Đang chuẩn bị dẫn đường…", contentIntent(), stopIntent())
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0
        ServiceCompat.startForeground(this, NavNotifier.ID_ONGOING, n, type)
        true
    } catch (e: Exception) {
        // Android 12+/14+ may refuse to start a location FGS from the background.
        Log.e(TAG, "startForeground failed", e)
        stopSelf()
        false
    }

    private fun begin() {
        if (started) {
            restartLocation()
            return
        }
        started = true
        restartLocation()

        lifecycleScope.launch {
            c.navigation.state.collect { s -> onState(s) }
        }
        lifecycleScope.launch {
            c.navigation.events.collect { e -> onEvent(e) }
        }
    }

    private fun restartLocation() {
        locationJob?.cancel()
        locationJob = lifecycleScope.launch {
            c.navigation.locationSource().updates()
                .catch { e -> Log.e(TAG, "location error", e) }
                .collect { fix -> c.navigation.onLocation(fix) }
        }
    }

    private suspend fun onState(s: SessionState) {
        if (!s.active) {
            shutdown()
            return
        }
        val nav = s.nav
        val title: String
        val text: String
        when (s.status) {
            SessionStatus.WAITING_GPS -> { title = "Đang chờ tín hiệu GPS"; text = "Redmi Navigator" }
            SessionStatus.ARRIVED -> { title = ViText.ARRIVED; text = c.navigation.destination?.name ?: "" }
            else -> {
                val m = nav?.nextManeuver
                title = when {
                    s.status == SessionStatus.REROUTING -> ViText.REROUTING
                    s.status == SessionStatus.OFF_ROUTE -> ViText.OFF_ROUTE
                    s.status == SessionStatus.GPS_LOST -> ViText.GPS_LOST
                    m != null && nav != null -> "${ViText.verb(m)} · ${ViText.distance(nav.distanceToManeuverMeters)}"
                    else -> "Đang dẫn đường"
                }
                text = nav?.let { "Còn ${ViText.distance(it.remainingMeters)} · ${ViText.duration(it.remainingSeconds)}" } ?: ""
            }
        }
        val key = "$title|$text"
        if (key != lastOngoingText) {
            lastOngoingText = key
            c.notifier.updateOngoing(c.notifier.buildOngoing(title, text, contentIntent(), stopIntent()))
        }

        // Send to the watch (when a channel exists). The engine does not depend on this step.
        if (nav != null) {
            val code = when (s.status) {
                SessionStatus.REROUTING -> "RR"; SessionStatus.OFF_ROUTE -> "OFF"
                SessionStatus.GPS_LOST -> "GPS"; SessionStatus.ARRIVED -> "ARR"; else -> "N"
            }
            if (throttler.shouldSend(nav, code, System.currentTimeMillis())) {
                c.watchBridge.send(WatchProtocol.state(++watchSeq, nav, code))
            }
        }
    }

    private fun onEvent(e: SessionEvent) {
        if (!c.prefs.alertsEnabled) return
        when (e) {
            is SessionEvent.Alert -> c.notifier.postAlert(e.text)
            SessionEvent.OffRoute -> c.notifier.postAlert(ViText.OFF_ROUTE)
            SessionEvent.RerouteStarted -> c.notifier.postAlert(ViText.REROUTING)
            is SessionEvent.Rerouted -> Unit
            is SessionEvent.RerouteFailed -> c.notifier.postAlert(ViText.REROUTE_FAILED)
            SessionEvent.GpsLost -> c.notifier.postAlert(ViText.GPS_LOST)
            SessionEvent.GpsRecovered -> Unit
            SessionEvent.Arrived -> {
                c.notifier.postAlert(ViText.ARRIVED)
                locationJob?.cancel()
                c.navigation.discardSavedTrip()
                lifecycleScope.launch {
                    delay(15_000)
                    // Arrived: keep showing the result for a while, then stop the service (the UI still shows "Đã đến").
                    ServiceCompat.stopForeground(this@NavigationService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
        }
    }

    private fun shutdown() {
        locationJob?.cancel()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        c.notifier.cancelAll()
        stopSelf()
    }

    private fun contentIntent(): PendingIntent = PendingIntent.getActivity(
        this, 0,
        Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun stopIntent(): PendingIntent = PendingIntent.getService(
        this, 1,
        Intent(this, NavigationService::class.java).setAction(ACTION_STOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    companion object {
        const val ACTION_START = "com.redminavigator.action.START"
        const val ACTION_STOP = "com.redminavigator.action.STOP"
        private const val TAG = "NavigationService"
    }
}
