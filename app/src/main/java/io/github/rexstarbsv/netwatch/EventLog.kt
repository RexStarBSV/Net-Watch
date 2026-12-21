package io.github.rexstarbsv.netwatch

import android.content.Context
import android.util.Log
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** One line of the connectivity log. No locations, network names, cell ids or addresses are ever put in one. */
data class LogEntry(val timeMs: Long, val event: String, val detail: String, val durMs: Long = 0)

object Ev {
    const val LOST = "Connection lost"
    const val RESTORED = "Connection restored"
    const val BRIEF = "Brief drop"
    const val FIX = "Fix"
    const val WATCH = "Watching"
    const val AIRPLANE = "Airplane mode"
    const val MOBILE_DATA = "Mobile data"
    const val WIFI = "Wi-Fi"
    const val MOBILE_NET = "Mobile data network"
    const val END_UNKNOWN = "Outage end unknown (Net Watch was not watching)"
}

data class DaySummary(val day: LocalDate, val outages: Int, val offlineMs: Long, val entries: List<LogEntry>)

object LogRules {
    const val MAX_AGE_MS = 30L * 24 * 3_600_000
    const val MAX_ENTRIES = 2000

    /** Both caps: nothing older than 30 days, and at most 2,000 entries; the oldest go first. */
    fun trim(entries: List<LogEntry>, nowMs: Long, maxAgeMs: Long = MAX_AGE_MS, maxEntries: Int = MAX_ENTRIES): List<LogEntry> =
        entries.filter { nowMs - it.timeMs <= maxAgeMs }.takeLast(maxEntries)

    private fun clean(s: String) = s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ')

    fun encode(e: LogEntry) = "${e.timeMs}\t${clean(e.event)}\t${e.durMs}\t${clean(e.detail)}"

    fun decode(line: String): LogEntry? {
        val p = line.split('\t', limit = 4)
        if (p.size < 4) return null
        val t = p[0].toLongOrNull() ?: return null
        val d = p[2].toLongOrNull() ?: return null
        return LogEntry(t, p[1], p[3], d)
    }

    /** Newest day first, newest entry first inside a day. Outages = losses that day; offline time = lengths of outages that ended that day. */
    fun byDay(entries: List<LogEntry>, zone: ZoneId): List<DaySummary> =
        entries.sortedByDescending { it.timeMs }
            .groupBy { Instant.ofEpochMilli(it.timeMs).atZone(zone).toLocalDate() }
            .map { (day, es) ->
                DaySummary(day, es.count { it.event == Ev.LOST }, es.filter { it.event == Ev.RESTORED }.sumOf { it.durMs }, es)
            }
            .sortedByDescending { it.day }

    fun duration(ms: Long): String {
        val s = ms / 1000
        return when {
            s < 60 -> "$s s"
            s < 3600 -> "${s / 60} min ${s % 60} s"
            else -> "${s / 3600} h ${(s % 3600) / 60} min"
        }
    }

    fun header(d: DaySummary) = d.day.toString() + ": " + d.outages + (if (d.outages == 1) " outage, " else " outages, ") +
        duration(d.offlineMs) + " offline"

    fun timeText(e: LogEntry, zone: ZoneId): String = DateTimeFormatter.ofPattern("HH:mm:ss").withZone(zone).format(Instant.ofEpochMilli(e.timeMs))

    fun message(e: LogEntry) = e.event + if (e.detail.isNotEmpty()) ": " + e.detail else ""

    fun render(entries: List<LogEntry>, zone: ZoneId): String {
        if (entries.isEmpty()) return "Nothing logged yet."
        val sb = StringBuilder()
        for (d in byDay(entries, zone)) {
            sb.append(header(d)).append('\n')
            for (e in d.entries) sb.append("  ").append(timeText(e, zone)).append("  ").append(message(e)).append('\n')
            sb.append('\n')
        }
        return sb.toString().trimEnd()
    }
}

/** The log file in the app's private folder. Events only; kept to 30 days and 2,000 entries. */
class EventLog internal constructor(private val file: File, private val clock: () -> Long) {
    private var cache: List<LogEntry>? = null

    @Synchronized fun entries(): List<LogEntry> {
        cache?.let { return it }
        val loaded = if (!file.isFile) emptyList() else file.readLines().mapNotNull {
            LogRules.decode(it).also { e -> if (e == null) Log.w("NetWatch", "skipped an unreadable log line") }
        }
        return LogRules.trim(loaded, clock()).also { cache = it }
    }

    @Synchronized fun add(event: String, detail: String = "", durMs: Long = 0, atMs: Long? = null) {
        val now = clock()
        val next = LogRules.trim(entries() + LogEntry(atMs ?: now, event, detail, durMs), now)
        cache = next
        try {
            val tmp = File(file.path + ".tmp")
            tmp.writeText(next.joinToString("\n", postfix = "\n") { LogRules.encode(it) })
            if (!tmp.renameTo(file)) failedSave("could not save the log")
        } catch (ex: IOException) {
            failedSave("could not write the log: " + ex.message)
        }
    }

    /** True once a save has failed; the events stay in memory and the failure is logged once. */
    @Volatile var saveFailed = false
        private set

    private fun failedSave(why: String) {
        if (!saveFailed) Log.w("NetWatch", why)
        saveFailed = true
    }

    @Synchronized fun clear() {
        cache = emptyList()
        if (file.exists() && !file.delete()) Log.w("NetWatch", "could not delete the log")
    }

    fun text(zone: ZoneId = ZoneId.systemDefault()) = LogRules.render(entries(), zone)

    companion object {
        @Volatile private var inst: EventLog? = null
        fun get(c: Context): EventLog = inst ?: synchronized(this) {
            inst ?: EventLog(File(c.applicationContext.filesDir, "connectivity.log")) { System.currentTimeMillis() }.also { inst = it }
        }
    }
}

/**
 * Writes an outage to the log only when it is real: the "lost" line appears once the grace period
 * has passed (stamped with when the outage began); a drop that comes back inside the wait is one
 * "Brief drop" line, which the day summary does not count as an outage.
 */
class OutageLogger(private val sink: (event: String, detail: String, durMs: Long, atMs: Long) -> Unit) {
    private var detail = ""
    fun began(detail: String) { this.detail = detail }
    fun qualified(sinceMs: Long) = sink(Ev.LOST, detail, 0, sinceMs)
    fun ended(action: Action, sinceMs: Long, nowMs: Long) {
        val d = nowMs - sinceMs
        when (action) {
            Action.SHOW_RESTORED -> sink(Ev.RESTORED, "", d, nowMs)
            Action.CANCEL_ALERT -> sink(Ev.BRIEF, "back in " + LogRules.duration(d), d, nowMs)
            else -> {}
        }
    }
}
