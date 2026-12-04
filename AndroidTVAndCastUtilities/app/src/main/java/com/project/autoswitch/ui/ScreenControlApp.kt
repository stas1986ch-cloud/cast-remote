/**
 * @file ScreenControlApp.kt
 * @summary Application lifecycle tracker enforcing a 15-minute maximum AdMob frequency across both cold starts and warm reopens.
 * @description Tracks active started activities by identity hash, detects background returns and screen-off/on pauses, and launches SplashActivity reliably from onActivityResumed() when at least 15 minutes have elapsed since the last ad.
 * @testing Verified via JUnit tests in AdCooldownTest and Gradle testDebugUnitTest + lint + assembleDebug.
 */
package com.project.autoswitch.ui

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Bundle

class ScreenControlApp : Application(), Application.ActivityLifecycleCallbacks {
    companion object {
        private const val AD_PREFS = "AdCooldownPrefs"
        private const val KEY_LAST_AD_MS = "last_ad_shown_ms"
        const val AD_COOLDOWN_MS = 15L * 60_000L
        const val MIN_PAUSE_FOR_REOPEN_MS = 5_000L

        @Volatile
        private var suppressNextAdUntilMs: Long = 0L

        @JvmStatic
        fun suppressNextAdBriefly(durationMs: Long = 15_000L) {
            suppressNextAdUntilMs = System.currentTimeMillis() + durationMs
        }

        @JvmStatic
        fun canShowAdNow(context: Context): Boolean {
            val lastMs = context.getSharedPreferences(AD_PREFS, Context.MODE_PRIVATE)
                .getLong(KEY_LAST_AD_MS, 0L)
            return (System.currentTimeMillis() - lastMs) >= AD_COOLDOWN_MS
        }

        @JvmStatic
        fun markAdShownNow(context: Context) {
            context.getSharedPreferences(AD_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putLong(KEY_LAST_AD_MS, System.currentTimeMillis())
                .apply()
        }

        /**
         * Pure testable predicate deciding whether a warm resume should launch SplashActivity for an ad.
         */
        @JvmStatic
        fun shouldTriggerWarmReopenAd(
            activityClassName: String,
            isSplash: Boolean,
            wasInBackground: Boolean,
            lastPausedAtMs: Long,
            nowMs: Long,
            suppressUntilMs: Long,
            lastAdShownMs: Long
        ): Boolean {
            if (isSplash) return false
            if (!activityClassName.startsWith("com.project.autoswitch.")) return false
            if (nowMs <= suppressUntilMs) return false
            val returnedFromBgOrLock = wasInBackground ||
                (lastPausedAtMs > 0L && (nowMs - lastPausedAtMs) >= MIN_PAUSE_FOR_REOPEN_MS)
            if (!returnedFromBgOrLock) return false
            return (nowMs - lastAdShownMs) >= AD_COOLDOWN_MS
        }
    }

    private val startedActivities = HashSet<Int>()
    private var wasInBackground = false
    private var lastPausedAtMs = 0L
    private var isChangingConfig = false

    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(this)
    }

    override fun onActivityStarted(activity: Activity) {
        startedActivities.add(System.identityHashCode(activity))
    }

    override fun onActivityResumed(activity: Activity) {
        WifiGuardOverlay.attach(activity)
        val now = System.currentTimeMillis()
        val lastAdMs = getSharedPreferences(AD_PREFS, Context.MODE_PRIVATE)
            .getLong(KEY_LAST_AD_MS, 0L)
        val shouldShow = !isChangingConfig && shouldTriggerWarmReopenAd(
            activityClassName = activity.javaClass.name,
            isSplash = activity is SplashActivity,
            wasInBackground = wasInBackground,
            lastPausedAtMs = lastPausedAtMs,
            nowMs = now,
            suppressUntilMs = suppressNextAdUntilMs,
            lastAdShownMs = lastAdMs
        )
        wasInBackground = false
        lastPausedAtMs = 0L
        isChangingConfig = false

        if (shouldShow) {
            // Prevent duplicate launches while SplashActivity is coming up
            suppressNextAdBriefly(10_000L)
            activity.window?.decorView?.post {
                if (!activity.isFinishing && !activity.isDestroyed) {
                    val adIntent = Intent(activity, SplashActivity::class.java).apply {
                        putExtra("return_to_caller", true)
                        addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)
                    }
                    activity.startActivity(adIntent)
                }
            }
        }
    }

    override fun onActivityPaused(activity: Activity) {
        WifiGuardOverlay.detach(activity)
        if (!activity.isChangingConfigurations && activity !is SplashActivity &&
            activity.javaClass.name.startsWith("com.project.autoswitch.")
        ) {
            lastPausedAtMs = System.currentTimeMillis()
        }
    }

    override fun onActivityStopped(activity: Activity) {
        isChangingConfig = activity.isChangingConfigurations
        startedActivities.remove(System.identityHashCode(activity))
        if (startedActivities.isEmpty() && !isChangingConfig) {
            wasInBackground = true
        }
    }

    override fun onActivityDestroyed(activity: Activity) {
        startedActivities.remove(System.identityHashCode(activity))
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
}
