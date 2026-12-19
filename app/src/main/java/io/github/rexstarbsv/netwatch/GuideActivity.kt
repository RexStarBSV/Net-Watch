package io.github.rexstarbsv.netwatch

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.widget.*

/** The Samsung routine setup guide. */
class GuideActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val pad = (16 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad, pad, pad) }
        root.addView(TextView(this).apply {
            text = "Samsung routine setup"; textSize = 24f; setTypeface(typeface, android.graphics.Typeface.BOLD)
        })
        root.addView(TextView(this).apply {
            text = assets.open("routine_setup.txt").bufferedReader().use { it.readText() }
            textSize = 16f; setLineSpacing(0f, 1.15f)
        }, lp(pad))
        root.addView(Button(this).apply {
            text = "Open Modes and routines"
            setOnClickListener {
                val i = packageManager.getLaunchIntentForPackage("com.samsung.android.app.routines") ?: Intent(Settings.ACTION_SETTINGS)
                open(i, "Could not open Settings")
            }
        }, lp(pad))
        root.addView(Button(this).apply {
            text = "Test: open Net Watch Fix"
            setOnClickListener {
                if (!FixApp.launch(this@GuideActivity)) Toast.makeText(this@GuideActivity,
                    "Net Watch Fix is not installed. Install the Net Watch Fix APK first.", Toast.LENGTH_LONG).show()
            }
        }, lp(pad / 2))
        val scroll = ScrollView(this).apply { addView(root) }
        setContentView(scroll)
        Ui.fitSystemBars(scroll, root, pad)
    }

    private fun lp(top: Int) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = top }

    private fun open(i: Intent, failure: String) {
        try { startActivity(i) } catch (e: ActivityNotFoundException) {
            Log.w("NetWatch", failure)
            Toast.makeText(this, failure, Toast.LENGTH_LONG).show()
        }
    }
}
