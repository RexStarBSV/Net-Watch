package io.github.rexstarbsv.netwatch

/** What the notification layer should do next. */
enum class Action { NONE, SCHEDULE_ALERT, CANCEL_ALERT, SHOW_LOST, SHOW_RESTORED }

/**
 * Pure outage logic: one notice per outage, and nothing if the connection returns within the
 * grace period. The caller schedules a timer when told SCHEDULE_ALERT and calls graceElapsed()
 * when it fires.
 */
class GraceLogic(var graceMs: Long) {
    var lost = false
        private set
    var lostSinceMs = 0L
        private set
    var alertShown = false
        private set

    fun onState(connected: Boolean, nowMs: Long): Action {
        if (connected) {
            if (!lost) return Action.NONE
            val wasShown = alertShown
            lost = false; alertShown = false
            return if (wasShown) Action.SHOW_RESTORED else Action.CANCEL_ALERT
        }
        if (lost) return Action.NONE
        lost = true; lostSinceMs = nowMs; alertShown = false
        if (graceMs <= 0L) { alertShown = true; return Action.SHOW_LOST }
        return Action.SCHEDULE_ALERT
    }

    /** Drops an outage whose alert has not been shown yet (airplane mode came on). True if one was dropped. */
    fun cancelPending(): Boolean {
        if (!lost || alertShown) return false
        lost = false
        return true
    }

    fun graceElapsed(): Action {
        if (!lost || alertShown) return Action.NONE
        alertShown = true
        return Action.SHOW_LOST
    }
}
