/**
 * @file WifiGuardTest.kt
 * @summary JUnit 4 unit tests validating the Wi-Fi screen-lock guard logic for phones and Android TV.
 * @description Verifies that phones lock whenever Wi-Fi is off (including cellular-only) and unlock when Wi-Fi is active, while wired Ethernet is permitted on Android TV devices.
 * @testing Executed via gradlew testDebugUnitTest.
 */
package com.project.autoswitch.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WifiGuardTest {

    @Test
    fun phoneLocksWhenWifiIsOff() {
        assertTrue(WifiGuardOverlay.shouldLockForWifi(hasWifiTransport = false, hasEthernetTransport = false, isTelevision = false))
    }

    @Test
    fun phoneUnlocksWhenWifiIsOn() {
        assertFalse(WifiGuardOverlay.shouldLockForWifi(hasWifiTransport = true, hasEthernetTransport = false, isTelevision = false))
    }

    @Test
    fun androidTvAllowsWiredEthernetWhenWifiIsOff() {
        assertFalse(WifiGuardOverlay.shouldLockForWifi(hasWifiTransport = false, hasEthernetTransport = true, isTelevision = true))
    }

    @Test
    fun androidTvLocksWhenBothWifiAndEthernetAreOff() {
        assertTrue(WifiGuardOverlay.shouldLockForWifi(hasWifiTransport = false, hasEthernetTransport = false, isTelevision = true))
    }
}
