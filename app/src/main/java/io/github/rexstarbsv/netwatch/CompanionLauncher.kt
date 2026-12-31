package io.github.rexstarbsv.netwatch

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log

/** The separate "Net Watch Fix" app, which a Samsung routine watches. */
object FixApp {
    const val PKG = "io.github.rexstarbsv.netwatch.fix"
    const val GATED_ENTRY = "$PKG.FromNetWatch"
    const val EXTRA_HOLD = "hold_sec"
    const val EXTRA_DARK = "dark"

    fun installed(c: Context): Boolean = try {
        c.packageManager.getPackageInfo(PKG, 0); true
    } catch (e: PackageManager.NameNotFoundException) { false }

    /** Explicit component: no other app can answer it. */
    fun intent(holdSec: Int, dark: Boolean = false): Intent = Intent().setClassName(PKG, GATED_ENTRY)
        .putExtra(EXTRA_HOLD, holdSec).putExtra(EXTRA_DARK, dark).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Starts the companion and tells a running Net Watch service so it follows the outcome. False when it is not installed. */
    fun launch(c: Context, from: String = "Go", dark: Boolean = false): Boolean {
        if (!installed(c)) return false
        val hold = AutoPrefs.holdSec(c)
        return try {
            c.startActivity(intent(hold, dark))
            if (WatchService.running) RoutineBus.onOpened?.invoke(hold * 1000L, from)
            else EventLog.get(c).add(Ev.FIX, "Routine fix: Net Watch Fix opened (not watching, so the outcome is not followed)")
            true
        } catch (e: ActivityNotFoundException) {
            Log.w("NetWatch", "Net Watch Fix could not be started: " + e.message)
            false
        } catch (e: SecurityException) {
            Log.w("NetWatch", "Net Watch Fix refused: " + e.message)
            false
        }
    }
}

/** The Go button's trampoline for the routine method: a notification action may start an activity, a background service may not. */
class GoActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (!FixApp.launch(this)) WatchService.openSettings(this)
        finish()
    }
}
