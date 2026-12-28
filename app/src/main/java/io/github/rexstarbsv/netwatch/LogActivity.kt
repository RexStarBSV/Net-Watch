package io.github.rexstarbsv.netwatch

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.widget.*

class LogActivity : Activity() {
    private lateinit var body: TextView
    private lateinit var fix: Button
    private var shown: List<LogEntry>? = null
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() { refresh(); handler.postDelayed(this, 1000) }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val pad = (16 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad, pad, pad) }
        root.addView(TextView(this).apply {
            textSize = 20f
            text = "Connection log"
        })
        root.addView(Ui.versionView(this))
        root.addView(TextView(this).apply {
            text = "Events only, kept on this phone for 30 days or 2,000 entries. No locations, network names or addresses."
        })
        fix = Button(this).apply { setOnClickListener { runFix() } }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        // Equal shares of one row, so three buttons fit a narrow screen or a large font.
        val gap = pad / 4
        val third = { first: Boolean ->
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { if (!first) marginStart = gap }
        }
        row.addView(fix, third(true))
        row.addView(Button(this).apply {
            text = "Share log"
            setOnClickListener {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_SUBJECT, "Net Watch connection log")
                    .putExtra(Intent.EXTRA_TEXT, EventLog.get(this@LogActivity).text())
                startActivity(Intent.createChooser(send, "Share log"))
            }
        }, third(false))
        row.addView(Button(this).apply {
            text = "Clear log"
            setOnClickListener {
                AlertDialog.Builder(this@LogActivity).setTitle("Clear the log?")
                    .setMessage("This deletes every entry and cannot be undone.")
                    .setPositiveButton("Clear") { _, _ -> EventLog.get(this@LogActivity).clear(); refresh() }
                    .setNegativeButton("Cancel", null).show()
            }
        }, third(false))
        root.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { topMargin = gap; bottomMargin = gap })
        body = TextView(this).apply { typeface = android.graphics.Typeface.MONOSPACE; textSize = 13f; setTextIsSelectable(true) }
        root.addView(body, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val scroll = ScrollView(this).apply { addView(root) }
        setContentView(scroll)
        Ui.fitSystemBars(scroll, root, pad)
    }

    override fun onResume() { super.onResume(); shown = null; handler.post(tick) }
    override fun onPause() { super.onPause(); handler.removeCallbacks(tick) }

    private fun button() = FixMethod.logButton(FixMethod.isSamsung(Build.MANUFACTURER), FixApp.installed(this), WatchService.fixRunning)

    private fun runFix() {
        when (button()) {
            LogButton.RUN -> { fix.isEnabled = false; if (!FixApp.launch(this, "log screen")) WatchService.openSettings(this) }
            LogButton.SETUP -> startActivity(Intent(this, GuideActivity::class.java))
            LogButton.SETTINGS -> WatchService.openSettings(this)
            LogButton.RUNNING -> {}
        }
    }

    /** Redraws only when something changed, so reading or scrolling is not disturbed. */
    private fun refresh() {
        val b = button()
        if (fix.text.toString() != b.label) fix.text = b.label
        fix.isEnabled = b != LogButton.RUNNING
        val now = EventLog.get(this).entries()
        if (now != shown) { shown = now.toList(); show(now) }
    }

    /** Time column fixed width; a long message wraps with its continuation lined up under the message. */
    private fun show(entries: List<LogEntry>) {
        val zone = java.time.ZoneId.systemDefault()
        if (entries.isEmpty()) { body.text = "Nothing logged yet."; return }
        val indent = Math.ceil(body.paint.measureText("00:00:00  ").toDouble()).toInt()
        val sb = android.text.SpannableStringBuilder()
        for (d in LogRules.byDay(entries, zone)) {
            val h = sb.length
            sb.append(LogRules.header(d)).append('\n')
            sb.setSpan(android.text.style.StyleSpan(android.graphics.Typeface.BOLD), h, sb.length - 1, 0)
            for (e in d.entries) {
                val s0 = sb.length
                sb.append(LogRules.timeText(e, zone)).append("  ").append(LogRules.message(e)).append('\n')
                sb.setSpan(android.text.style.LeadingMarginSpan.Standard(0, indent), s0, sb.length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            sb.append('\n')
        }
        body.text = sb
    }
}
