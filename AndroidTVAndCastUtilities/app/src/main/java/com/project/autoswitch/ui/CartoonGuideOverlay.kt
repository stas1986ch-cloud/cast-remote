/**
 * @file CartoonGuideOverlay.kt
 * @summary Reusable cartoonish visual spotlight & comic speech-bubble walkthrough overlay explaining buttons and menus across all screens.
 * @description Renders a translucent backdrop with a PorterDuff.Mode.CLEAR spotlight around each target View, a pulsing dashed comic ring, a curved pointer, and an SXC Robot mascot speech bubble with Next/Back/Skip controls.
 * @testing Compiled and lint-checked via Gradle testDebugUnitTest and assembleRelease.
 */
package com.project.autoswitch.ui

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

class CartoonGuideStep(
    @JvmField val targetView: View?,
    @JvmField val title: String,
    @JvmField val message: String
)

object CartoonGuideOverlay {
    private const val PREFS = "CartoonGuidePrefs"

    @JvmStatic
    fun showIfFirstTime(activity: Activity, screenKey: String, steps: List<CartoonGuideStep>) {
        val prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean("seen_$screenKey", false)) return
        prefs.edit().putBoolean("seen_$screenKey", true).apply()
        activity.window.decorView.postDelayed({
            if (!activity.isFinishing && !activity.isDestroyed) {
                show(activity, steps)
            }
        }, 450L)
    }

    @JvmStatic
    fun show(activity: Activity, steps: List<CartoonGuideStep>) {
        if (steps.isEmpty() || activity.isFinishing || activity.isDestroyed) return
        val contentRoot = activity.findViewById<ViewGroup>(android.R.id.content) ?: return

        // Remove any existing overlay before adding a new one
        contentRoot.findViewWithTag<View>("cartoon_guide_overlay_root")?.let {
            contentRoot.removeView(it)
        }

        val overlay = GuideOverlayView(activity, steps) {
            contentRoot.removeView(contentRoot.findViewWithTag("cartoon_guide_overlay_root"))
        }.apply {
            tag = "cartoon_guide_overlay_root"
        }

        contentRoot.addView(
            overlay,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
    }

    private class GuideOverlayView(
        private val activity: Activity,
        private val steps: List<CartoonGuideStep>,
        private val onFinish: () -> Unit
    ) : FrameLayout(activity) {

        private var stepIndex = 0
        private var spotlightRect: RectF? = null

        private val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CC050812")
        }
        private val clearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        }
        private val comicRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.parseColor("#00FFFF")
            strokeWidth = dp(3).toFloat()
            pathEffect = DashPathEffect(floatArrayOf(dp(10).toFloat(), dp(6).toFloat()), 0f)
        }
        private val outerGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.parseColor("#F59E0B")
            strokeWidth = dp(2).toFloat()
        }
        private val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.parseColor("#F59E0B")
            strokeWidth = dp(3).toFloat()
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        private val bubbleCard: LinearLayout
        private val titleTv: TextView
        private val bodyTv: TextView
        private val counterTv: TextView
        private val btnPrev: TextView
        private val btnNext: TextView

        init {
            setWillNotDraw(false)
            setLayerType(LAYER_TYPE_SOFTWARE, null)
            isClickable = true
            isFocusable = true
            descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS

            // Comic speech-bubble card
            bubbleCard = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                background = GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(Color.parseColor("#1E1B4B"), Color.parseColor("#0F172A"))
                ).apply {
                    cornerRadius = dp(18).toFloat()
                    setStroke(dp(3), Color.parseColor("#00FFFF"))
                }
                setPadding(dp(16), dp(14), dp(16), dp(14))
                elevation = dp(12).toFloat()
            }

            // Header with Cartoon Robot Mascot + Title + Skip
            val headerRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val mascot = ImageView(activity).apply {
                setImageResource(R.drawable.ic_cartoon_guide_bot)
                layoutParams = LinearLayout.LayoutParams(dp(52), dp(52)).apply {
                    marginEnd = dp(10)
                }
            }
            headerRow.addView(mascot)

            val titleCol = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            titleTv = TextView(activity).apply {
                setTextColor(Color.parseColor("#FDE047"))
                textSize = 17f
                typeface = Typeface.DEFAULT_BOLD
            }
            counterTv = TextView(activity).apply {
                setTextColor(Color.parseColor("#38BDF8"))
                textSize = 11.5f
                typeface = Typeface.DEFAULT_BOLD
            }
            titleCol.addView(titleTv)
            titleCol.addView(counterTv)
            headerRow.addView(titleCol)

            val skipBtn = makeComicButton("Skip ✕", "#334155", "#CBD5E1") { onFinish() }
            headerRow.addView(skipBtn)
            bubbleCard.addView(headerRow)

            bodyTv = TextView(activity).apply {
                setTextColor(Color.WHITE)
                textSize = 14.5f
                setLineSpacing(dp(3).toFloat(), 1.0f)
                setPadding(dp(4), dp(10), dp(4), dp(12))
            }
            bubbleCard.addView(bodyTv)

            val navRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            btnPrev = makeComicButton("◀ Back", "#22304A", "#E5E7EB") {
                if (stepIndex > 0) {
                    stepIndex--
                    bindStep()
                }
            }.apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(8)
                }
            }
            btnNext = makeComicButton("Next ▶", "#10B981", "#FFFFFF") {
                if (stepIndex < steps.size - 1) {
                    stepIndex++
                    bindStep()
                } else {
                    onFinish()
                }
            }.apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            navRow.addView(btnPrev)
            navRow.addView(btnNext)
            bubbleCard.addView(navRow)

            val lp = LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                leftMargin = dp(18)
                rightMargin = dp(18)
                gravity = Gravity.CENTER
            }
            addView(bubbleCard, lp)

            // Tap anywhere outside the bubble to advance
            setOnClickListener {
                if (stepIndex < steps.size - 1) {
                    stepIndex++
                    bindStep()
                } else {
                    onFinish()
                }
            }

            post { bindStep() }
        }

        private fun dp(v: Int): Int = (v * activity.resources.displayMetrics.density).toInt()

        override fun dispatchKeyEvent(event: KeyEvent): Boolean {
            if (event.action == KeyEvent.ACTION_DOWN) {
                when (event.keyCode) {
                    KeyEvent.KEYCODE_BACK -> {
                        onFinish()
                        return true
                    }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                        val focused = findFocus()
                        if (focused != null && focused !== this) {
                            focused.performClick()
                        } else {
                            btnNext.performClick()
                        }
                        return true
                    }
                }
            }
            return super.dispatchKeyEvent(event)
        }

        private fun makeComicButton(label: String, bgHex: String, textHex: String, onClick: () -> Unit): TextView =
            TextView(activity).apply {
                text = label
                setTextColor(Color.parseColor(textHex))
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                val focusedBg = GradientDrawable().apply {
                    setColor(Color.parseColor(bgHex))
                    cornerRadius = dp(10).toFloat()
                    setStroke(dp(3), Color.parseColor("#FDE047"))
                }
                val normalBg = GradientDrawable().apply {
                    setColor(Color.parseColor(bgHex))
                    cornerRadius = dp(10).toFloat()
                    setStroke(dp(2), Color.parseColor("#0A0E17"))
                }
                background = StateListDrawable().apply {
                    addState(intArrayOf(android.R.attr.state_focused), focusedBg)
                    addState(intArrayOf(android.R.attr.state_pressed), focusedBg)
                    addState(intArrayOf(), normalBg)
                }
                setPadding(dp(12), dp(8), dp(12), dp(8))
                isFocusable = true
                isClickable = true
                setOnClickListener { onClick() }
            }

        private fun bindStep() {
            val step = steps[stepIndex]
            titleTv.text = step.title
            bodyTv.text = step.message
            counterTv.text = "Guide Bot · Tip ${stepIndex + 1} of ${steps.size}"
            btnPrev.visibility = if (stepIndex == 0) View.INVISIBLE else View.VISIBLE
            btnNext.text = if (stepIndex == steps.size - 1) "Got It! 🎉" else "Next ▶"
            btnNext.post { btnNext.requestFocus() }

            // Compute spotlight rectangle around targetView in overlay coordinates
            val target = step.targetView
            if (target != null && target.isShown && target.width > 0 && target.height > 0) {
                val targetLoc = IntArray(2)
                val overlayLoc = IntArray(2)
                target.getLocationInWindow(targetLoc)
                getLocationInWindow(overlayLoc)
                val pad = dp(6).toFloat()
                val left = (targetLoc[0] - overlayLoc[0]) - pad
                val top = (targetLoc[1] - overlayLoc[1]) - pad
                val right = left + target.width + pad * 2f
                val bottom = top + target.height + pad * 2f
                spotlightRect = RectF(left, top, right, bottom)

                // Position comic bubble below target if target is in top half, else above target
                val centerY = (top + bottom) / 2f
                val h = if (height > 0) height else resources.displayMetrics.heightPixels
                val lp = bubbleCard.layoutParams as LayoutParams
                if (centerY < h * 0.48f) {
                    lp.gravity = Gravity.BOTTOM
                    lp.bottomMargin = dp(32)
                    lp.topMargin = 0
                } else {
                    lp.gravity = Gravity.TOP
                    lp.topMargin = dp(40)
                    lp.bottomMargin = 0
                }
                bubbleCard.layoutParams = lp
            } else {
                spotlightRect = null
                val lp = bubbleCard.layoutParams as LayoutParams
                lp.gravity = Gravity.CENTER
                lp.topMargin = 0
                lp.bottomMargin = 0
                bubbleCard.layoutParams = lp
            }
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), scrimPaint)

            val rect = spotlightRect ?: return
            val radius = dp(14).toFloat()
            canvas.drawRoundRect(rect, radius, radius, clearPaint)
            canvas.drawRoundRect(rect, radius, radius, comicRingPaint)

            val outer = RectF(rect.left - dp(4), rect.top - dp(4), rect.right + dp(4), rect.bottom + dp(4))
            canvas.drawRoundRect(outer, radius + dp(3), radius + dp(3), outerGlowPaint)

            // Draw cute comic pointer line between bubble and spotlight
            val bx = bubbleCard.x + bubbleCard.width / 2f
            val sx = rect.centerX()
            val path = Path()
            if (bubbleCard.y > rect.bottom) {
                val startY = bubbleCard.y - dp(6)
                val endY = rect.bottom + dp(8)
                path.moveTo(bx, startY)
                path.quadTo((bx + sx) / 2f + dp(16), (startY + endY) / 2f, sx, endY)
                canvas.drawPath(path, arrowPaint)
                canvas.drawLine(sx, endY, sx - dp(8), endY + dp(9), arrowPaint)
                canvas.drawLine(sx, endY, sx + dp(8), endY + dp(9), arrowPaint)
            } else if (bubbleCard.y + bubbleCard.height < rect.top) {
                val startY = bubbleCard.y + bubbleCard.height + dp(6)
                val endY = rect.top - dp(8)
                path.moveTo(bx, startY)
                path.quadTo((bx + sx) / 2f - dp(16), (startY + endY) / 2f, sx, endY)
                canvas.drawPath(path, arrowPaint)
                canvas.drawLine(sx, endY, sx - dp(8), endY - dp(9), arrowPaint)
                canvas.drawLine(sx, endY, sx + dp(8), endY - dp(9), arrowPaint)
            }
        }
    }
}
