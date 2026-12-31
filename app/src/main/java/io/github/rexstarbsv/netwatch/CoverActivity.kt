package io.github.rexstarbsv.netwatch

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsetsController
import android.view.WindowManager

/**
 * A black screen for a fix that starts while the screen is off. Android opens an app only on a screen that is on, so
 * this turns it on, black and at the lowest brightness, over the lock screen and without unlocking. Net Watch Fix opens
 * on top of it and closes again; the black stays until the phone turns the screen off by itself, or until a touch.
 */
class CoverActivity : Activity() {
    private val ends = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) { finishAndRemoveTask() }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.attributes = window.attributes.apply {
            screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_OFF
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        setContentView(View(this).apply { setBackgroundColor(Color.BLACK) })
        darkBars()
        registerReceiver(ends, IntentFilter(Intent.ACTION_SCREEN_OFF).apply { addAction(Intent.ACTION_USER_PRESENT) })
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

    override fun onResume() { super.onResume(); WatchService.coverIsUp() }

    override fun dispatchTouchEvent(e: MotionEvent): Boolean { finishAndRemoveTask(); return true }

    override fun onDestroy() { unregisterReceiver(ends); super.onDestroy() }
}
