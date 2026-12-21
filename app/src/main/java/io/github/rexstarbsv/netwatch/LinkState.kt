package io.github.rexstarbsv.netwatch

/**
 * What the phone knows about its links. With a VPN as the default network, Android can keep calling
 * the VPN present and even validated after the cell link underneath it is gone or stuck (a kill
 * switch makes that worse), so a VPN default counts as connected only while a non-VPN network
 * underneath is validated too.
 */
class LinkState {
    var defaultValidated = false
    var defaultIsVpn = false
    /** The default network is waiting for a Wi-Fi sign-in page (captive portal). */
    var defaultCaptive = false
    /** Non-VPN networks that offer internet, by an opaque key, and whether each is validated. */
    val underlying = mutableMapOf<Any, Boolean>()

    companion object {
        const val STARTUP_WAIT_MS = 3_000L
        const val CAPTIVE_SKIP_TEXT = "Wi-Fi sign-in page, automatic fix skipped"
    }

    fun underlyingValidated() = underlying.values.any { it }

    var defaultSeen = false
    var underlyingSeen = false

    /**
     * At start the default (often VPN) network is reported before the underlying one, so the first
     * look can see "VPN up, nothing underneath". Nothing is judged until both callbacks have
     * delivered their first state, or STARTUP_WAIT_MS has passed (no network at all never reports).
     */
    fun known(sinceStartMs: Long) = (defaultSeen && underlyingSeen) || sinceStartMs >= STARTUP_WAIT_MS

    /** Why the automatic fix must not run for this loss, or null. A sign-in page is alerted but not fixed. */
    fun autoFixSkipReason(): String? = if (defaultCaptive) CAPTIVE_SKIP_TEXT else null

    fun connected(): Boolean = defaultValidated && (!defaultIsVpn || underlyingValidated())
}
