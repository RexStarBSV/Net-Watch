package io.github.rexstarbsv.netwatch.fix

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView

/**
 * "Net Watch Fix", an app of its own so a Samsung routine ("If: App opened = Net Watch Fix") fires
 * for this package only, never for Net Watch. It stays open a few seconds, then closes; Samsung
 * undoes the routine's action when it closes. Needs no permissions. Harmless with no routine.
 */
class FixActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        // The manifest lets it run over the lock screen, without unlocking, and turn the screen on: a routine
        // sees an app as opened only on a screen that is on.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val pad = (24 * resources.displayMetrics.density).toInt()
        if (intent.getBooleanExtra(EXTRA_DARK, false)) {
            window.attributes = window.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_OFF }
            setContentView(View(this))
            darkBars()
        } else setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(pad, pad, pad, pad)
            addView(ProgressBar(this@FixActivity))
            addView(TextView(this@FixActivity).apply {
                text = "Fixing the connection..."; textSize = 22f; setTextColor(Color.WHITE); gravity = Gravity.CENTER; setPadding(0, pad, 0, 0)
            })
        })
        val raw = if (intent.hasExtra(Hold.EXTRA)) intent.getIntExtra(Hold.EXTRA, Hold.DEFAULT_SEC) else null
        handler.postDelayed({ finishAndRemoveTask() }, Hold.clampSeconds(raw) * 1000L)
    }

    /** Dark icons on black. Hiding the bars would bring up Android's bright "Viewing full screen" tip. */
    @Suppress("DEPRECATION")
    private fun darkBars() {
        window.isNavigationBarContrastEnforced = false
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            val dark = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(dark, dark)
        } else window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
    }

    private companion object { const val EXTRA_DARK = "dark" }

    // Only when the user leaves (Home, Recents) close early; a screen lock must not cut the hold time short.
    override fun onUserLeaveHint() { super.onUserLeaveHint(); finishAndRemoveTask() }
    override fun onDestroy() { handler.removeCallbacksAndMessages(null); super.onDestroy() }
}
