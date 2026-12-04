/**
 * @file BootReceiver.java
 * @summary Boot and package-update receiver that restores background Nest Watch scheduling and armed HDMI Auto-Boot switching.
 * @description Re-arms NestMonitorScheduler whenever Nest Watch rules are enabled, and launches HDMI Auto-Boot only when an HDMI input is armed.
 * @testing Verified via Gradle lint, assembleDebug, and bundleRelease.
 */
package com.project.autoswitch.ui;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.Log;

import com.project.autoswitch.ui.nest.NestMonitorScheduler;
import com.project.autoswitch.ui.nest.NestThermostatBridge;

public class BootReceiver extends BroadcastReceiver {
    private static final String TAG = "BootReceiver";

    @Override
    public void onReceive(final Context context, Intent intent) {
        String action = intent != null ? intent.getAction() : "";
        Log.d(TAG, "OS Signal Received: " + action);

        // 1. Re-arm Nest Thermostat Watch background polling after reboot or app update (not during direct-boot locked state)
        if (!Intent.ACTION_LOCKED_BOOT_COMPLETED.equals(action)) {
            try {
                if (NestThermostatBridge.INSTANCE.loadRules(context).getEnabled()) {
                    NestMonitorScheduler.INSTANCE.scheduleAll(context);
                    Log.d(TAG, "Nest Watch background scheduler re-armed after " + action);
                }
            } catch (Exception e) {
                Log.w(TAG, "Failed to re-arm Nest Watch scheduler: " + e.getMessage());
            }
        }

        // 2. HDMI Auto-Boot only runs on boot signals when actually configured/armed
        if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
            return;
        }
        try {
            SharedPreferences prefs = context.getSharedPreferences("ProjectPrefs", Context.MODE_PRIVATE);
            boolean isConfigured = prefs.getBoolean("is_configured", false);
            String targetHdmi = prefs.getString("target_hdmi", "");
            if (!isConfigured || targetHdmi.isEmpty() || "OFF".equals(targetHdmi)) {
                return;
            }
        } catch (Exception ignored) {
            return;
        }

        try {
            Intent splashIntent = new Intent(context, SplashActivity.class);
            splashIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
            splashIntent.putExtra("from_boot", true);
            context.startActivity(splashIntent);
            // SplashActivity owns the boot ad -> HDMI switch sequence; do not race it with AutoSwitchService.
            return;
        } catch (Exception e) {
            Log.w(TAG, "Boot splash launch failed, falling back to AutoSwitchService: " + e.getMessage());
        }

        try {
            Intent serviceIntent = new Intent(context, AutoSwitchService.class);
            context.startService(serviceIntent);
        } catch (Exception e) {
            Log.w(TAG, "AutoSwitchService start skipped: " + e.getMessage());
        }
    }
}
