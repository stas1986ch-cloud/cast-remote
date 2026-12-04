/**
 * @file WifiGuardOverlay.kt
 * @summary Global Wi-Fi connectivity guard that locks any active G-Utils screen with a "Please activate Wi-Fi" overlay whenever Wi-Fi is off or disconnected.
 * @description Monitors active network capabilities via ConnectivityManager.NetworkCallback, attaches a full-screen touch- and D-Pad-blocking overlay to the resumed Activity, and unlocks automatically as soon as Wi-Fi connects (allowing wired Ethernet on Android TV).
 * @testing Verified via JUnit tests in WifiGuardTest and Gradle testDebugUnitTest + lint + assembleDebug.
 */
package com.project.autoswitch.ui

import android.app.Activity
import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

object WifiGuardOverlay {
    private const val OVERLAY_TAG = "wifi_guard_lock_overlay"

    private var activeCallback: ConnectivityManager.NetworkCallback? = null
    private var attachedActivityHash: Int = 0

    /**
     * Pure testable predicate: returns true when the screen should be locked with "Please activate Wi-Fi".
     */
    @JvmStatic
    fun shouldLockForWifi(
        hasWifiTransport: Boolean,
        hasEthernetTransport: Boolean,
        isTelevision: Boolean
    ): Boolean {
        if (hasWifiTransport) return false
        if (isTelevision && hasEthernetTransport) return false
        return true
    }

    @JvmStatic
    fun isTelevisionDevice(context: Context): Boolean {
        val um = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
        if (um != null && um.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION) {
            return true
        }
        return context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
    }

    @JvmStatic
    fun isWifiReady(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val active = cm.activeNetwork
        val caps = active?.let { cm.getNetworkCapabilities(it) }
        val hasWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val hasEth = caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true
        return !shouldLockForWifi(
            hasWifiTransport = hasWifi,
            hasEthernetTransport = hasEth,
            isTelevision = isTelevisionDevice(context)
        )
    }

    fun attach(activity: Activity) {
        if (activity is SplashActivity || !activity.javaClass.name.startsWith("com.project.autoswitch.")) {
            return
        }
        detach(activity)
        updateOverlay(activity)

        val cm = activity.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                activity.runOnUiThread { updateOverlay(activity) }
            }

            override fun onLost(network: Network) {
                activity.runOnUiThread { updateOverlay(activity) }
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                activity.runOnUiThread { updateOverlay(activity) }
            }
        }
        try {
            cm.registerDefaultNetworkCallback(cb)
            activeCallback = cb
            attachedActivityHash = System.identityHashCode(activity)
        } catch (_: Exception) {
        }
    }

    fun detach(activity: Activity) {
        if (attachedActivityHash != System.identityHashCode(activity)) return
        val cb = activeCallback
        activeCallback = null
        attachedActivityHash = 0
        if (cb != null) {
            try {
                val cm = activity.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                cm?.unregisterNetworkCallback(cb)
            } catch (_: Exception) {
            }
        }
    }

    fun updateOverlay(activity: Activity) {
        if (activity.isFinishing || activity.isDestroyed) return
        val contentRoot = activity.findViewById<ViewGroup>(android.R.id.content) ?: return
        val existing = contentRoot.findViewWithTag<View>(OVERLAY_TAG)

        if (isWifiReady(activity)) {
            if (existing != null) {
                contentRoot.removeView(existing)
            }
            return
        }

        if (existing != null) {
            existing.bringToFront()
            return
        }

        val lockView = buildLockView(activity)
        lockView.tag = OVERLAY_TAG
        contentRoot.addView(
            lockView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
    }

    private fun buildLockView(activity: Activity): FrameLayout {
        val density = activity.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()

        lateinit var settingsBtn: TextView

        val root = object : FrameLayout(activity) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                // Keep Back and D-Pad trapped inside the Wi-Fi lock screen until Wi-Fi is activated
                if (event.action == KeyEvent.ACTION_DOWN && event.keyCode == KeyEvent.KEYCODE_BACK) {
                    return true
                }
                return super.dispatchKeyEvent(event)
            }
        }.apply {
            setBackgroundColor(Color.parseColor("#F0050812"))
            isClickable = true
            isFocusable = true
            descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
            elevation = dp(24).toFloat()
        }

        val card = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#1F1224"), Color.parseColor("#0F172A"))
            ).apply {
                cornerRadius = dp(18).toFloat()
                setStroke(dp(2), Color.parseColor("#EF4444"))
            }
            setPadding(dp(22), dp(22), dp(22), dp(22))
        }

        card.addView(TextView(activity).apply {
            text = "⚠"
            setTextColor(Color.parseColor("#F59E0B"))
            textSize = 42f
            gravity = Gravity.CENTER
        })

        card.addView(TextView(activity).apply {
            text = "WI-FI REQUIRED"
            setTextColor(Color.parseColor("#FCA5A5"))
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, dp(6))
        })

        card.addView(TextView(activity).apply {
            text = "Please activate Wi-Fi"
            setTextColor(Color.WHITE)
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(6))
        })

        card.addView(TextView(activity).apply {
            text = "G-Utils requires an active Wi-Fi connection to discover and control your TVs, Cast devices, and smart home."
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 13f
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(18))
        })

        fun makeActionBtn(label: String, bgHex: String, textHex: String, onClick: () -> Unit): TextView =
            TextView(activity).apply {
                text = label
                setTextColor(Color.parseColor(textHex))
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                val focused = GradientDrawable().apply {
                    setColor(Color.parseColor(bgHex))
                    cornerRadius = dp(10).toFloat()
                    setStroke(dp(3), Color.parseColor("#FDE047"))
                }
                val normal = GradientDrawable().apply {
                    setColor(Color.parseColor(bgHex))
                    cornerRadius = dp(10).toFloat()
                }
                background = StateListDrawable().apply {
                    addState(intArrayOf(android.R.attr.state_focused), focused)
                    addState(intArrayOf(android.R.attr.state_pressed), focused)
                    addState(intArrayOf(), normal)
                }
                setPadding(dp(16), dp(12), dp(16), dp(12))
                isFocusable = true
                isClickable = true
                setOnClickListener { onClick() }
            }

        settingsBtn = makeActionBtn("Open Wi-Fi Settings", "#0E7490", "#FFFFFF") {
            openWifiSettings(activity)
        }.apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
        card.addView(settingsBtn)

        val retryBtn = makeActionBtn("Retry", "#334155", "#FFFFFF") {
            updateOverlay(activity)
            if (!isWifiReady(activity)) {
                Toast.makeText(activity, "Please activate Wi-Fi", Toast.LENGTH_SHORT).show()
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        card.addView(retryBtn)

        val lp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER
        ).apply {
            leftMargin = dp(24)
            rightMargin = dp(24)
        }
        root.addView(card, lp)
        settingsBtn.post { settingsBtn.requestFocus() }
        return root
    }

    private fun openWifiSettings(activity: Activity) {
        try {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !isTelevisionDevice(activity)) {
                Intent(Settings.Panel.ACTION_WIFI)
            } else {
                Intent(Settings.ACTION_WIFI_SETTINGS)
            }
            activity.startActivity(intent)
        } catch (_: Exception) {
            try {
                activity.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
            } catch (_: Exception) {
                Toast.makeText(activity, "Please activate Wi-Fi in Android Settings", Toast.LENGTH_LONG).show()
            }
        }
    }
}
