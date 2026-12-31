package io.github.rexstarbsv.netwatch

/** The user's own state, read before an automatic routine fix. */
data class Ctx(val airplaneOn: Boolean, val callActive: Boolean = false) {
    companion object {
        const val MODE_RINGTONE = 1
        const val MODE_IN_CALL = 2
        const val MODE_IN_COMMUNICATION = 3
        const val MODE_CALL_SCREENING = 4
        private val CALL_MODES = setOf(MODE_RINGTONE, MODE_IN_CALL, MODE_IN_COMMUNICATION, MODE_CALL_SCREENING)

        /** The readings are injected, so the decision can be tested without a phone. */
        fun read(readAirplane: () -> Boolean, audioMode: Int) =
            Ctx(readAirplane(), audioMode in CALL_MODES)
    }
}

class AutoFixConfig(
    /** After a fix that worked. */
    val pauseMs: Long = 60_000L,
    /** After the first fix that failed; doubles with each further one. */
    val failPauseMs: Long = 2 * 60_000L,
    val maxPauseMs: Long = 15 * 60_000L,
)

/** Recent automatic runs and how many in a row failed; kept in settings. */
class FixHistory(val runs: MutableList<Long> = mutableListOf(), var failures: Int = 0)

/**
 * Rules for the automatic fix (opening Net Watch Fix so the user's Samsung routine does the work):
 * a short pause after each run, one that doubles up to 15 minutes while runs fail, and no run during a
 * call or while airplane mode is already on.
 */
class AutoFix(
    private val cfg: AutoFixConfig = AutoFixConfig(),
    val history: FixHistory = FixHistory(),
    private val onHistory: (FixHistory) -> Unit = {},
) {
    /** A clock that went backwards counts as can-run. */
    fun canRun(nowMs: Long): Boolean = waitMs(nowMs) == 0L

    /** How long until the next run is allowed. */
    fun waitMs(nowMs: Long): Long {
        val diff = nowMs - (history.runs.lastOrNull() ?: return 0)
        return if (diff < 0) 0 else maxOf(0L, cooldownMs() - diff)
    }

    fun cooldownMs(): Long = if (history.failures <= 0) cfg.pauseMs
        else minOf(cfg.failPauseMs shl minOf(history.failures - 1, 10), cfg.maxPauseMs)

    /** Null means go ahead (and the run is recorded); otherwise the reason to skip. */
    fun begin(nowMs: Long, ctx: Ctx): String? {
        if (!canRun(nowMs)) return COOL_DOWN
        if (ctx.airplaneOn) return "airplane mode is on"
        if (ctx.callActive) return "a call is active"
        history.runs += nowMs
        while (history.runs.size > 10) history.runs.removeAt(0)
        onHistory(history)
        return null
    }

    fun finish(fixed: Boolean) {
        history.failures = if (fixed) 0 else history.failures + 1
        onHistory(history)
    }

    companion object { const val COOL_DOWN = "pause after the last fix" }
}
