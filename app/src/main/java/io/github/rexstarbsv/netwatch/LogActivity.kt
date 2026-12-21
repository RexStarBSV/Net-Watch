package io.github.rexstarbsv.netwatch

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.view.ViewGroup
import android.widget.*

class LogActivity : Activity() {
    private lateinit var body: TextView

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
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(Button(this).apply {
            text = "Share log"
            setOnClickListener {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_SUBJECT, "Net Watch connection log")
                    .putExtra(Intent.EXTRA_TEXT, EventLog.get(this@LogActivity).text())
                startActivity(Intent.createChooser(send, "Share log"))
            }
        })
        row.addView(Button(this).apply {
            text = "Clear log"
            setOnClickListener {
                AlertDialog.Builder(this@LogActivity).setTitle("Clear the log?")
                    .setMessage("This deletes every entry and cannot be undone.")
                    .setPositiveButton("Clear") { _, _ -> EventLog.get(this@LogActivity).clear(); show() }
                    .setNegativeButton("Cancel", null).show()
            }
        })
        root.addView(row)
        body = TextView(this).apply { typeface = android.graphics.Typeface.MONOSPACE; textSize = 13f; setTextIsSelectable(true) }
        root.addView(body, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val scroll = ScrollView(this).apply { addView(root) }
        setContentView(scroll)
        Ui.fitSystemBars(scroll, root, pad)
    }

    override fun onResume() { super.onResume(); show() }

    /** Time column fixed width; a long message wraps with its continuation lined up under the message. */
    private fun show() {
        val zone = java.time.ZoneId.systemDefault()
        val entries = EventLog.get(this).entries()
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
