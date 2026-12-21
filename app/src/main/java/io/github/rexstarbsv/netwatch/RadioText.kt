package io.github.rexstarbsv.netwatch

/** Wording of the radio lines in the log. Events only: no network names, addresses or places. */
object RadioText {
    const val MOBILE_DATA = "mobile_data"
    const val WIFI_ON = "wifi_on"

    /** "off" or "on", with a note when airplane mode or a Net Watch fix was under way, otherwise it was a toggle by the user or another app. */
    fun detail(on: Boolean, duringFix: Boolean) = (if (on) "on" else "off") + if (duringFix) " (during airplane mode or a Net Watch fix)" else ""

    fun settingEvent(key: String) = if (key == MOBILE_DATA) Ev.MOBILE_DATA else Ev.WIFI
    fun networkDetail(present: Boolean) = if (present) "back" else "gone"
}

/** Remembers the last value of a setting so only real changes are logged. */
class ChangeGate {
    private val last = mutableMapOf<String, Boolean>()
    /** Returns the new value if it differs from the last one seen (the first read only records it). */
    fun changed(key: String, now: Boolean): Boolean? {
        val prev = last.put(key, now)
        return if (prev != null && prev != now) now else null
    }
}
