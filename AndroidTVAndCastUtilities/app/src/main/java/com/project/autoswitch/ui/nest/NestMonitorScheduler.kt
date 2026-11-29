/**
 * @file NestMonitorScheduler.kt
 * @summary Doze-resilient background scheduler (AlarmManager + WorkManager) and single-poll runner for Nest Thermostat Watch.
 * @description Coordinates setAndAllowWhileIdle alarms (NestPollAlarmReceiver) and a 15-minute WorkManager safety net (NestWatchWorker) with a short PARTIAL_WAKE_LOCK so Nest temperature alerts keep firing even when the app is swiped away, dozing, rebooted, or after Android 15/16 foreground service timeouts.
 * @testing Verified via JUnit tests in NestThermostatAlertTest and Gradle clean lint assembleDebug bundleRelease.
 */
package com.project.autoswitch.ui.nest

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

object NestMonitorScheduler {
    private const val TAG = "NestMonitorScheduler"
    private const val ACTION_POLL_NEST = "com.project.autoswitch.ui.nest.ACTION_POLL_NEST"
    private const val ALARM_REQ_CODE = 4201
    private const val WORK_NAME = "nest_watch_periodic"
    private const val PREFS_BG = "nest_bg_poll_prefs"
    private const val KEY_LAST_POLL_MS = "last_poll_ms"
    private const val KEY_LAST_POLL_STATUS = "last_poll_status"
    private const val DEDUP_WINDOW_MS = 25_000L

    private val lastPollStartedAtMs = AtomicLong(0L)

    fun computeNextPollDelayMs(pollIntervalMin: Int): Long =
        pollIntervalMin.coerceIn(1, 60) * 60_000L

    fun scheduleAll(context: Context) {
        val appCtx = context.applicationContext
        val rules = NestThermostatBridge.loadRules(appCtx)
        if (!rules.enabled) {
            cancelAll(appCtx)
            return
        }
        scheduleNextAlarm(appCtx, rules.pollIntervalMin)
        schedulePeriodicWorker(appCtx)
    }

    fun cancelAll(context: Context) {
        val appCtx = context.applicationContext
        try {
            val am = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            am?.cancel(buildAlarmPendingIntent(appCtx))
        } catch (e: Exception) {
            Log.w(TAG, "Failed to cancel Nest poll alarm: ${e.message}")
        }
        try {
            WorkManager.getInstance(appCtx).cancelUniqueWork(WORK_NAME)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to cancel Nest Watch worker: ${e.message}")
        }
    }

    fun scheduleNextAlarm(context: Context, pollIntervalMin: Int) {
        val appCtx = context.applicationContext
        val am = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val triggerAtMs = System.currentTimeMillis() + computeNextPollDelayMs(pollIntervalMin)
        val pi = buildAlarmPendingIntent(appCtx)
        try {
            // setAndAllowWhileIdle wakes the device during Android Doze without requiring SCHEDULE_EXACT_ALARM.
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
        } catch (e: Exception) {
            Log.w(TAG, "setAndAllowWhileIdle failed, falling back to set(): ${e.message}")
            try {
                am.set(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
            } catch (_: Exception) {}
        }
    }

    private fun schedulePeriodicWorker(context: Context) {
        try {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val work = PeriodicWorkRequestBuilder<NestWatchWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                work
            )
        } catch (e: Exception) {
            Log.w(TAG, "Failed to enqueue WorkManager NestWatchWorker: ${e.message}")
        }
    }

    private fun buildAlarmPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, NestPollAlarmReceiver::class.java).apply {
            action = ACTION_POLL_NEST
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(context, ALARM_REQ_CODE, intent, flags)
    }

    fun getLastBgPollSummary(context: Context): String? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_BG, Context.MODE_PRIVATE)
        val status = prefs.getString(KEY_LAST_POLL_STATUS, null)
        return status?.takeIf { it.isNotBlank() }
    }

    private fun recordBgPoll(context: Context, status: String) {
        context.applicationContext.getSharedPreferences(PREFS_BG, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_LAST_POLL_MS, System.currentTimeMillis())
            .putString(KEY_LAST_POLL_STATUS, status)
            .apply()
    }

    /**
     * Executes a single wake-locked background poll and evaluates Nest alert rules.
     * Deduplicates overlapping ForegroundService / AlarmManager / WorkManager triggers within 25s.
     */
    suspend fun runSingleBackgroundPoll(context: Context, sourceTag: String): Boolean {
        val appCtx = context.applicationContext
        val rules = NestThermostatBridge.loadRules(appCtx)
        if (!rules.enabled) {
            cancelAll(appCtx)
            return false
        }

        val now = System.currentTimeMillis()
        val prev = lastPollStartedAtMs.get()
        if (now - prev < DEDUP_WINDOW_MS) {
            return true
        }
        if (!lastPollStartedAtMs.compareAndSet(prev, now)) {
            return true
        }

        val pm = appCtx.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = try {
            pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "gutils:nest_bg_poll")?.apply {
                setReferenceCounted(false)
                acquire(45_000L)
            }
        } catch (_: Exception) {
            null
        }

        return try {
            val (snaps, err) = NestThermostatBridge.fetchThermostats(appCtx)
            if (snaps.isNotEmpty()) {
                val alerts = NestThermostatBridge.evaluateAlerts(appCtx, snaps, fireNotifications = true)
                val summary = "$sourceTag: ${snaps.size} thermostat(s), ${alerts.size} alert(s)"
                recordBgPoll(appCtx, summary)
                Log.d(TAG, "Background poll OK: $summary")
                true
            } else {
                val reason = err ?: "No thermostats returned"
                recordBgPoll(appCtx, "$sourceTag failed: $reason")
                Log.w(TAG, "Background poll returned empty ($sourceTag): $reason")
                false
            }
        } catch (t: Throwable) {
            val msg = t.message ?: t.javaClass.simpleName
            recordBgPoll(appCtx, "$sourceTag error: $msg")
            Log.e(TAG, "Background poll exception ($sourceTag): $msg")
            false
        } finally {
            try {
                if (wakeLock != null && wakeLock.isHeld) {
                    wakeLock.release()
                }
            } catch (_: Exception) {}
        }
    }
}

class NestPollAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val appCtx = context.applicationContext
        val rules = NestThermostatBridge.loadRules(appCtx)
        if (!rules.enabled) {
            NestMonitorScheduler.cancelAll(appCtx)
            return
        }

        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                NestMonitorScheduler.runSingleBackgroundPoll(appCtx, "Alarm")
            } finally {
                // Always re-arm the next Doze-friendly wakeup while Watch is enabled.
                val latestRules = NestThermostatBridge.loadRules(appCtx)
                if (latestRules.enabled) {
                    NestMonitorScheduler.scheduleNextAlarm(appCtx, latestRules.pollIntervalMin)
                }
                pending.finish()
            }
        }
    }
}

class NestWatchWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val rules = NestThermostatBridge.loadRules(applicationContext)
        if (!rules.enabled) {
            NestMonitorScheduler.cancelAll(applicationContext)
            return Result.success()
        }
        NestMonitorScheduler.runSingleBackgroundPoll(applicationContext, "WorkManager")
        // Keep the faster AlarmManager chain alive if the OS previously cleared alarms or killed the FGS.
        NestMonitorScheduler.scheduleNextAlarm(applicationContext, rules.pollIntervalMin)
        return Result.success()
    }
}
