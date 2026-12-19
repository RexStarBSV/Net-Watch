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
    val coolDownMs: Long = 5 * 60_000L,
    val maxRunsPerHour: Int = 3,
    val maxDoublings: Int = 6,
)

/** Recent automatic runs and how many in a row failed; kept in settings. */
class FixHistory(val runs: MutableList<Long> = mutableListOf(), var failures: Int = 0)

/**
 * Rules for the automatic fix (opening Net Watch Fix so the user's Samsung routine does the work):
 * at most 3 runs an hour, a cool-down that doubles after each failed run, and no run during a call
 * or while airplane mode is already on.
 */
class AutoFix(
    private val cfg: AutoFixConfig = AutoFixConfig(),
    val history: FixHistory = FixHistory(),
    private val onHistory: (FixHistory) -> Unit = {},
) {
    /** A clock that went backwards counts as can-run. */
    fun canRun(nowMs: Long): Boolean {
        val recent = history.runs.count { nowMs - it in 0 until HOUR_MS }
        if (recent >= cfg.maxRunsPerHour) return false
        val last = history.runs.lastOrNull() ?: return true
        val diff = nowMs - last
        if (diff < 0) return true
        return diff >= cooldownMs()
    }

    fun cooldownMs(): Long = cfg.coolDownMs shl minOf(history.failures, cfg.maxDoublings)

    /** Null means go ahead (and the run is recorded); otherwise the reason to skip. */
    fun begin(nowMs: Long, ctx: Ctx): String? {
        if (!canRun(nowMs)) return "cool-down"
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

    companion object { const val HOUR_MS = 3_600_000L }
}
