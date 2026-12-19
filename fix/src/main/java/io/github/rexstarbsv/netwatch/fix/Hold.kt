package io.github.rexstarbsv.netwatch.fix

object Hold {
    const val EXTRA = "hold_sec"
    const val DEFAULT_SEC = 3
    const val MIN_SEC = 2
    const val MAX_SEC = 10

    /** Missing gives 3 seconds; anything outside 2 to 10 is pulled to the nearest bound. */
    fun clampSeconds(raw: Int?): Int = if (raw == null) DEFAULT_SEC else raw.coerceIn(MIN_SEC, MAX_SEC)
}
