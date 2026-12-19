package io.github.rexstarbsv.netwatch.fix

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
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
        // Runs over the lock screen without dismissing the keyguard and without turning the screen on.
        setShowWhenLocked(true)
        setTurnScreenOn(false)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val pad = (24 * resources.displayMetrics.density).toInt()
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(pad, pad, pad, pad)
            addView(ProgressBar(this@FixActivity))
            addView(TextView(this@FixActivity).apply {
                text = "Fixing the connection..."; textSize = 22f; gravity = Gravity.CENTER; setPadding(0, pad, 0, 0)
            })
        })
        val raw = if (intent.hasExtra(Hold.EXTRA)) intent.getIntExtra(Hold.EXTRA, Hold.DEFAULT_SEC) else null
        handler.postDelayed({ finishAndRemoveTask() }, Hold.clampSeconds(raw) * 1000L)
    }

    // Only when the user leaves (Home, Recents) close early; a screen lock must not cut the hold time short.
    override fun onUserLeaveHint() { super.onUserLeaveHint(); finishAndRemoveTask() }
    override fun onDestroy() { handler.removeCallbacksAndMessages(null); super.onDestroy() }
}
