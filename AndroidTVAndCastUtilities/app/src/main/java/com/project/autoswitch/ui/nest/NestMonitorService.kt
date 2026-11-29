/**
 * @file NestMonitorService.kt
 * @summary Foreground Android service that periodically polls Nest thermostats via Google Home SDK and fires alerts.
 * @description Runs a coroutine loop at the user-configured interval, evaluates temperature delta and low-temperature thresholds, and keeps an unobtrusive status notification while armed.
 * @testing Verified via Gradle assembleRelease compilation and Android 14+ dataSync foreground service manifest registration.
 */
package com.project.autoswitch.ui.nest

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class NestMonitorService : Service() {
    companion object {
        private const val CHANNEL_STATUS = "nest_monitor_service"
        private const val NOTIF_ID = 4102

        fun start(context: Context) {
            val appCtx = context.applicationContext
            // Always arm Doze-safe AlarmManager + WorkManager so Nest Watch survives swipe-away, Doze, and 6h FGS timeout.
            NestMonitorScheduler.scheduleAll(appCtx)
            val intent = Intent(appCtx, NestMonitorService::class.java)
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    appCtx.startForegroundService(intent)
                } else {
                    appCtx.startService(intent)
                }
            } catch (_: Exception) {
                // On Android 12+, background starts may block FGS; AlarmManager + WorkManager above still guarantee polling.
            }
        }

        fun stop(context: Context) {
            val appCtx = context.applicationContext
            NestMonitorScheduler.cancelAll(appCtx)
            appCtx.stopService(Intent(appCtx, NestMonitorService::class.java))
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pollJob: Job? = null

    private fun startDataSyncForeground(message: String) {
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIF_ID, buildStatusNotification(message), fgsType)
    }

    override fun onCreate() {
        super.onCreate()
        ensureStatusChannel()
        startDataSyncForeground("Monitoring Nest thermostats...")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val rules = NestThermostatBridge.loadRules(this)
        if (!rules.enabled) {
            stopSelf()
            return START_NOT_STICKY
        }
        startDataSyncForeground("Watching ±${rules.deltaDegreesF}°F or ≤${rules.minTempF}°F (every ${rules.pollIntervalMin}m)")
        startPollingLoop()
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // User swiped the app away from Recents: ensure AlarmManager + WorkManager continue polling in background.
        NestMonitorScheduler.scheduleAll(this)
        super.onTaskRemoved(rootIntent)
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        // Android 15/16 enforces a 6-hour timeout on dataSync foreground services; hand off to AlarmManager + WorkManager.
        NestMonitorScheduler.scheduleAll(this)
        pollJob?.cancel()
        stopSelf(startId)
    }

    private fun startPollingLoop() {
        pollJob?.cancel()
        pollJob = scope.launch {
            while (isActive) {
                val rules = NestThermostatBridge.loadRules(this@NestMonitorService)
                if (!rules.enabled) {
                    NestMonitorScheduler.cancelAll(this@NestMonitorService)
                    stopSelf()
                    break
                }
                NestMonitorScheduler.runSingleBackgroundPoll(this@NestMonitorService, "ForegroundService")
                NestMonitorScheduler.scheduleNextAlarm(this@NestMonitorService, rules.pollIntervalMin)
                delay(NestMonitorScheduler.computeNextPollDelayMs(rules.pollIntervalMin))
            }
        }
    }

    private fun ensureStatusChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_STATUS) == null) {
                val ch = NotificationChannel(
                    CHANNEL_STATUS,
                    "Nest Monitor Background Service",
                    NotificationManager.IMPORTANCE_LOW
                )
                nm.createNotificationChannel(ch)
            }
        }
    }

    private fun buildStatusNotification(text: String) =
        NotificationCompat.Builder(this, CHANNEL_STATUS)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentTitle("Nest Thermostat Monitor")
            .setContentText(text)
            .setOngoing(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    this,
                    0,
                    Intent(this, NestMonitorActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            .build()

    override fun onDestroy() {
        pollJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
