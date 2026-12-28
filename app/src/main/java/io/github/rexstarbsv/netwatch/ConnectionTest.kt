package io.github.rexstarbsv.netwatch

import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit.MILLISECONDS
import java.util.concurrent.TimeUnit.NANOSECONDS

/** Where the optional connection test knocks. */
data class TestAddress(val host: String, val port: Int) {
    companion object {
        /** Quad9, then Cloudflare. Numbers, so a test needs no name lookup. */
        const val DEFAULT = "9.9.9.9, 1.1.1.1"
        const val MAX = 4
        private val PLAIN = Regex("([A-Za-z0-9]([A-Za-z0-9.-]*[A-Za-z0-9])?)(?::([0-9]{1,5}))?")
        private val V6 = Regex("\\[([0-9A-Fa-f:.]*:[0-9A-Fa-f:.]*)](?::([0-9]{1,5}))?")

        /** "host" or "host:port", separated by commas; port 443 when none is given. Null when any part is not understood. */
        fun parse(text: String): List<TestAddress>? {
            val parts = text.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            if (parts.isEmpty() || parts.size > MAX) return null
            return parts.map { p ->
                val v6 = V6.matchEntire(p)
                val m = v6 ?: PLAIN.matchEntire(p) ?: return null
                val port = m.groupValues[if (v6 != null) 2 else 3].let { if (it.isEmpty()) 443 else it.toInt() }
                if (port !in 1..65535) return null
                TestAddress(m.groupValues[1], port)
            }
        }
    }
}

/**
 * Judges the results of the optional connection test. Only [needed] failed rounds in a row count as a
 * loss, and only for addresses that have answered at least once: a mistyped or blocked address must
 * never look like an outage.
 */
class TestJudge(var proven: Boolean) {
    var fails = 0
        private set
    var down = false
        private set
    private var retries = 0
    /** The chosen time between tests while all is well. */
    var everyMs = EVERY_MS
    /** Failed rounds in a row that make a loss, see [neededFor]. */
    var needed = NEEDED_ONE

    fun ok() { proven = true; fails = 0; down = false; retries = 0 }

    fun failed() {
        fails++
        if (proven && fails >= needed) { down = true; retries++ }
    }

    /** The link came back, by itself or by a fix: a loss is watched closely again. */
    fun linkBack() { retries = 0 }

    fun reset(proven: Boolean) { this.proven = proven; fails = 0; down = false; retries = 0 }

    /** The chosen time while all is well, sooner while a failure is being confirmed or a loss is being watched. [tookMs] is how long the last round took. */
    fun nextDelayMs(tookMs: Long = 0): Long = when {
        !proven -> everyMs
        down -> if (retries <= FAST_RETRIES) AGAIN_MS else maxOf(AGAIN_MS, everyMs)
        fails > 0 -> maxOf(CONFIRM_GAP_MS, CONFIRM_MS - tookMs)
        else -> everyMs
    }

    companion object {
        const val NEEDED_ONE = 3
        const val NEEDED_MORE = 2
        /** With two or more addresses a round fails only when none of them answers, so two rounds are proof enough. */
        fun neededFor(addresses: Int) = if (addresses > 1) NEEDED_MORE else NEEDED_ONE
        const val DEFAULT_SEC = 30
        const val EVERY_MS = DEFAULT_SEC * 1000L
        /** The choices on the main screen, in seconds. */
        val CHOICES_SEC = intArrayOf(15, 30, 60, 120, 300, 600, 900)
        fun everyText(sec: Int) = "Every " + if (sec < 60) "$sec seconds" else if (sec == 60) "minute" else "${sec / 60} minutes"
        /** From the start of one confirming round to the next: a hiccup of a moment, like a change of Wi-Fi point, is no loss. */
        const val CONFIRM_MS = 5_000L
        /** At least this long after the end of a round that took its whole time. */
        const val CONFIRM_GAP_MS = 2_000L
        /** Between the rounds that watch a loss. */
        const val AGAIN_MS = 5_000L
        const val FAST_RETRIES = 60
        const val LOST_TEXT = "Connection test failed, although Android reports a connection"

        /**
         * Android cuts apps off from the network while the phone sleeps, which would look like a loss.
         * [lightIdle] is null where Android cannot say (before Android 13): then only a lit screen counts.
         */
        fun mayTest(screenOn: Boolean, deepIdle: Boolean, lightIdle: Boolean?) =
            screenOn || (!deepIdle && lightIdle == false)
    }
}

/** Opens a connection to an address and closes it again. No data is sent. */
object Knock {
    /** Room for the first try and two repeats, which Android sends after about 1 and 3 seconds. */
    const val LIMIT_MS = 4_000L
    /** How long the first address has to itself. A healthy connection answers well within it, so the next one is not used. */
    const val HEAD_START_MS = 1_000L

    /**
     * True as soon as one address answers. The next one is tried when the one before failed or has not answered
     * within [headStartMs]; the earlier ones may still answer, each within its own [limitMs].
     */
    fun any(addresses: List<TestAddress>, limitMs: Long = LIMIT_MS, headStartMs: Long = HEAD_START_MS): Boolean {
        val answers = LinkedBlockingQueue<Boolean>()
        val end = System.nanoTime() + MILLISECONDS.toNanos(limitMs + headStartMs * (addresses.size - 1))
        var open = 0
        for (i in addresses.indices) {
            start(addresses[i], limitMs, answers)
            open++
            if (i == addresses.lastIndex) break
            // Until this one's head start is over; at once when nothing is left to wait for.
            val next = System.nanoTime() + MILLISECONDS.toNanos(headStartMs)
            while (open > 0) {
                val answer = answers.poll(next - System.nanoTime(), NANOSECONDS) ?: break
                if (answer) return true
                open--
            }
        }
        while (open > 0) {
            val answer = answers.poll(end - System.nanoTime(), NANOSECONDS) ?: return false
            if (answer) return true
            open--
        }
        return false
    }

    /** The name lookup has no time limit of its own, so each attempt runs in its own thread and is given up on. */
    private fun start(a: TestAddress, limitMs: Long, answers: LinkedBlockingQueue<Boolean>) {
        Thread({
            answers.add(try {
                Socket().use { it.connect(InetSocketAddress(InetAddress.getByName(a.host), a.port), limitMs.toInt()) }
                true
            } catch (e: IOException) { false } catch (e: SecurityException) { false })
        }, "NetWatch-test").apply { isDaemon = true }.start()
    }
}
