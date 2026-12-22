package io.github.rexstarbsv.netwatch

/**
 * Decides when the main screen hands over to the log ("Always open with the log"): each time the app is opened, but not
 * on the way back from the log or a settings page, after a rotation, or when the phone was only locked meanwhile.
 */
class LogFirst(var stay: Boolean = false) {
    private var pending = false

    fun leavingForOwnPage() { stay = true }
    fun started(wanted: Boolean) { pending = wanted && !stay }
    /** Opened again from a notice while the app was already there. */
    fun reopened(wanted: Boolean) { pending = wanted }
    fun resumed(): Boolean { stay = false; return pending.also { pending = false } }
    fun stopped(rotating: Boolean, screenOn: Boolean) { stay = stay || rotating || !screenOn }
}
