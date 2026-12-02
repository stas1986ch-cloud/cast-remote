/**
 * @file AdCooldownTest.kt
 * @summary JUnit 4 unit tests validating 15-minute warm-reopen AdMob trigger rules in ScreenControlApp.
 * @description Verifies background return, screen-off pause return, 15-minute cooldown enforcement, suppression windows, and SplashActivity/third-party activity exclusion.
 * @testing Executed via gradlew testDebugUnitTest.
 */
package com.project.autoswitch.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdCooldownTest {

    private val appActivity = "com.project.autoswitch.ui.MainActivity"
    private val cooldown = ScreenControlApp.AD_COOLDOWN_MS

    @Test
    fun triggersAdWhenReturningFromBackgroundAfter15Minutes() {
        val lastAd = 1_000_000L
        val now = lastAd + cooldown + 1_000L
        assertTrue(
            ScreenControlApp.shouldTriggerWarmReopenAd(
                activityClassName = appActivity,
                isSplash = false,
                wasInBackground = true,
                lastPausedAtMs = now - 60_000L,
                nowMs = now,
                suppressUntilMs = 0L,
                lastAdShownMs = lastAd
            )
        )
    }

    @Test
    fun triggersAdWhenResumingAfterScreenOffPauseBeyond15Minutes() {
        val lastAd = 1_000_000L
        val now = lastAd + cooldown + 5_000L
        assertTrue(
            ScreenControlApp.shouldTriggerWarmReopenAd(
                activityClassName = appActivity,
                isSplash = false,
                wasInBackground = false,
                lastPausedAtMs = now - 30_000L,
                nowMs = now,
                suppressUntilMs = 0L,
                lastAdShownMs = lastAd
            )
        )
    }

    @Test
    fun blocksAdWithin15MinuteCooldown() {
        val lastAd = 1_000_000L
        val now = lastAd + cooldown - 10_000L
        assertFalse(
            ScreenControlApp.shouldTriggerWarmReopenAd(
                activityClassName = appActivity,
                isSplash = false,
                wasInBackground = true,
                lastPausedAtMs = now - 60_000L,
                nowMs = now,
                suppressUntilMs = 0L,
                lastAdShownMs = lastAd
            )
        )
    }

    @Test
    fun blocksAdDuringSuppressWindowOrOnNonAppActivity() {
        val lastAd = 1_000_000L
        val now = lastAd + cooldown + 60_000L
        assertFalse(
            ScreenControlApp.shouldTriggerWarmReopenAd(
                activityClassName = appActivity,
                isSplash = false,
                wasInBackground = true,
                lastPausedAtMs = now - 60_000L,
                nowMs = now,
                suppressUntilMs = now + 5_000L,
                lastAdShownMs = lastAd
            )
        )
        assertFalse(
            ScreenControlApp.shouldTriggerWarmReopenAd(
                activityClassName = "com.google.android.gms.ads.AdActivity",
                isSplash = false,
                wasInBackground = true,
                lastPausedAtMs = now - 60_000L,
                nowMs = now,
                suppressUntilMs = 0L,
                lastAdShownMs = lastAd
            )
        )
        assertFalse(
            ScreenControlApp.shouldTriggerWarmReopenAd(
                activityClassName = "com.project.autoswitch.ui.SplashActivity",
                isSplash = true,
                wasInBackground = true,
                lastPausedAtMs = now - 60_000L,
                nowMs = now,
                suppressUntilMs = 0L,
                lastAdShownMs = lastAd
            )
        )
    }
}
