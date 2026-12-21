package io.github.rexstarbsv.netwatch

object RadioRules {
    /** Mobile data was switched off (by the user or another app) and no other network is connected, working or not: nothing to alert or fix. */
    fun userSwitchedOff(dataEnabled: Boolean, otherNetworkUp: Boolean) = !dataEnabled && !otherNetworkUp

    /** The "(during airplane mode or a Net Watch fix)" note: only while airplane mode is on or a fix is running, not in the settle time after. */
    /** Mobile data was switched off shortly before or during this loss, and no Wi-Fi or Ethernet is connected: the loss is the user's own, even if data is back on now. */
    fun switchedOffDuring(dataOffAtMs: Long?, lossSinceMs: Long?, otherNetworkUp: Boolean) =
        dataOffAtMs != null && lossSinceMs != null && !otherNetworkUp && dataOffAtMs >= lossSinceMs - SWITCH_WINDOW_MS

    const val SWITCH_WINDOW_MS = 5_000L

    fun duringFix(airplaneOn: Boolean, fixActive: Boolean) = airplaneOn || fixActive

    /**
     * Reads the mobile data setting without ever crashing the service. Android 15 can throw
     * UnsupportedOperationException (and other builds SecurityException) from isDataEnabled; any
     * RuntimeException falls back to the system setting, and a phone with no mobile data skips the call.
     */
    fun dataEnabled(hasTelephonyData: Boolean, read: () -> Boolean, fallback: () -> Boolean?): Boolean? {
        if (!hasTelephonyData) return fallback()
        return try { read() } catch (e: RuntimeException) { fallback() }
    }
}

/** What the restart of the service says about an outage that was open when it last stopped. */
object RestartRules {
    const val STOPPED_TEXT = "Net Watch was stopped by Android; open it to resume"

    /** The log line for an open outage whose end was not seen: no false "Connection restored". Null when none was open. */
    fun unknownEnd(openOutageSinceMs: Long?): Pair<String, String>? =
        if (openOutageSinceMs == null) null else Pair(Ev.END_UNKNOWN, "")
}

/**
 * Tracks how long the partial wake lock already covers, so a timer set with the screen off is
 * only given a lock when the existing one would run out first.
 */
class WakeWindow {
    private var untilMs = 0L

    /** The timeout to acquire for a window of [ms] starting at [nowMs], or null if the current hold already covers it. */
    fun extend(nowMs: Long, ms: Long): Long? {
        val end = nowMs + ms
        if (end <= untilMs) return null
        untilMs = end
        return ms
    }

    companion object { const val MARGIN_MS = 2_000L }
}

/**
 * With no wait set, an alert would fire on the first callback, before a mobile data switch has
 * been noticed. A new loss is held for [deferMs] first so the settings can be read again.
 */
class LossDeferral(private val deferMs: Long) {
    private var since: Long? = null

    /** Wall time the loss began once it may be judged, or null while it is still being held. */
    fun judge(connected: Boolean, graceMs: Long, nowMs: Long): Long? {
        if (connected) { since = null; return nowMs }
        if (graceMs > 0) return nowMs
        val s = since ?: nowMs.also { since = it }
        return if (nowMs - s >= deferMs) s else null
    }

    fun reset() { since = null }
}
