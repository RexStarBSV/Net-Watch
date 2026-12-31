package io.github.rexstarbsv.netwatch

enum class Method { ROUTINE, PANEL }

enum class LogButton(val label: String) {
    RUN("Run fix"),
    RUNNING("Fixing..."),
    SETUP("Set up fix"),
    SETTINGS("Network"),
}

object FixMethod {
    const val DEFAULT = "default"
    const val PANEL = "panel"

    fun isSamsung(manufacturer: String?) = manufacturer?.trim().equals("samsung", ignoreCase = true)

    /**
     * The routine method needs a Samsung phone and the separate Net Watch Fix app; otherwise Go opens
     * the Network settings panel. Default: the routine if it can work, else the panel. Any other saved
     * value counts as the default.
     */
    fun resolve(setting: String?, samsung: Boolean, companionInstalled: Boolean): Method {
        val can = samsung && companionInstalled
        return when (setting) {
            PANEL -> Method.PANEL
            else -> if (can) Method.ROUTINE else Method.PANEL
        }
    }

    /** What the button on the log screen does. It ignores the saved method: pressing it is the choice. */
    fun logButton(samsung: Boolean, companionInstalled: Boolean, fixRunning: Boolean): LogButton = when {
        !samsung -> LogButton.SETTINGS
        !companionInstalled -> LogButton.SETUP
        fixRunning -> LogButton.RUNNING
        else -> LogButton.RUN
    }

    /** Only the routine acts without a tap. */
    fun canAutomate(m: Method) = m == Method.ROUTINE
}

class RoutineOutcome(
    val backIn: Boolean,
    /** Seconds-of-record: from the open when no airplane cycle was seen, else how long airplane mode was on. */
    val ms: Long,
    val counted: Boolean,
    val airplaneOnMs: Long? = null,
    val backAfterMs: Long = 0,
) {
    fun text(): String = when {
        airplaneOnMs != null && backIn -> "Routine fix: airplane mode on for " + LogRules.duration(airplaneOnMs) + ", back in " + LogRules.duration(backAfterMs)
        airplaneOnMs != null -> "Routine fix: airplane mode on for " + LogRules.duration(airplaneOnMs) + ", no connection after the fix"
        backIn -> "Routine fix: airplane mode did not switch, back in " + LogRules.duration(ms)
        else -> "Routine fix: no change, is the routine set up?"
    }
}

/**
 * Follows one run of "Net Watch Fix", from the moment Net Watch opened it until the connection is
 * back or the window (hold time + 40 s) ends. It never assumes the routine worked. While it is
 * active the airplane-mode loss it causes is not an outage.
 */
class RoutineTracker(private val holdMs: Long) {
    private val windowMs = holdMs + 40_000L
    private var openedAt: Long? = null
    private var counted = false
    private var lostAtOpen = false
    private var airOnAt: Long? = null
    private var airOffAt: Long? = null
    val active get() = openedAt != null
    fun windowMs() = windowMs

    fun begin(nowMs: Long, counted: Boolean, lostAtOpen: Boolean) {
        openedAt = nowMs; this.counted = counted; this.lostAtOpen = lostAtOpen; airOnAt = null; airOffAt = null
    }

    /** The first airplane-on within hold time + 5 s of the open is the routine's; later ones are the user's own. */
    fun airplane(on: Boolean, nowMs: Long) {
        val o = openedAt ?: return
        if (on) { if (airOnAt == null && nowMs - o <= holdMs + 5_000L) airOnAt = nowMs }
        else if (airOnAt != null && airOffAt == null) airOffAt = nowMs
    }

    fun onConnected(nowMs: Long): RoutineOutcome? {
        val o = openedAt ?: return null
        val on = airOnAt; val off = airOffAt
        return when {
            on != null && off != null -> finish(RoutineOutcome(true, nowMs - o, counted, off - on, nowMs - off))
            on == null && lostAtOpen -> finish(RoutineOutcome(true, nowMs - o, counted))
            else -> null
        }
    }

    fun onTimeout(nowMs: Long): RoutineOutcome? {
        val o = openedAt ?: return null
        if (nowMs - o < windowMs) return null
        return expire(nowMs)
    }

    /** Ends the run whatever the clock says, so the window can never stay open. */
    fun expire(nowMs: Long): RoutineOutcome? {
        val o = openedAt ?: return null
        val on = airOnAt
        return finish(if (on != null) RoutineOutcome(false, nowMs - o, counted, (airOffAt ?: nowMs) - on)
            else RoutineOutcome(false, nowMs - o, counted))
    }

    private fun finish(r: RoutineOutcome): RoutineOutcome { openedAt = null; return r }
}

/**
 * Decides when a loss is NOT an outage: while airplane mode is on (the routine's doing, or the
 * user's), for a short settle time after it goes off while the radios register again, and while a
 * routine fix is in progress.
 */
class LossGate(private val settleMs: Long = SETTLE_MS) {
    var airplaneOn = false
        private set
    private var offAt: Long? = null

    fun airplane(on: Boolean, nowMs: Long) {
        if (airplaneOn && !on) offAt = nowMs
        airplaneOn = on
    }

    fun suppressed(nowMs: Long, routineActive: Boolean): Boolean = reason(nowMs, routineActive) != null

    /** What to show on the screen while a loss is being ignored, or null when nothing is. */
    fun reason(nowMs: Long, routineActive: Boolean): String? {
        val off = offAt
        return when {
            airplaneOn -> "Airplane mode"
            routineActive -> "Fix in progress"
            off != null && nowMs - off in 0 until settleMs -> "Reconnecting"
            else -> null
        }
    }

    companion object { const val SETTLE_MS = 15_000L }
}

/** The launcher of the separate Net Watch Fix app tells the running service when it starts it. */
object RoutineBus {
    @Volatile var onOpened: ((holdMs: Long, from: String) -> Unit)? = null
}
