package io.github.rexstarbsv.netwatch

import org.junit.Assert.*
import org.junit.Test

class LinkStateTest {
    private fun s(dv: Boolean, vpn: Boolean, vararg under: Pair<String, Boolean>) =
        LinkState().apply { defaultValidated = dv; defaultIsVpn = vpn; under.forEach { underlying[it.first] = it.second } }

    @Test fun plainNetworkFollowsValidated() {
        assertTrue(s(true, false).connected())
        assertFalse(s(false, false).connected())
    }

    @Test fun vpnValidatedWithUnderlyingValidatedIsConnected() = assertTrue(s(true, true, "cell" to true).connected())

    @Test fun vpnValidatedButNoUnderlyingIsLost() = assertFalse(s(true, true).connected())

    @Test fun vpnValidatedButUnderlyingNotValidatedIsLost() = assertFalse(s(true, true, "cell" to false).connected())

    @Test fun anyValidatedUnderlyingIsEnough() = assertTrue(s(true, true, "cell" to false, "wifi" to true).connected())

    @Test fun vpnItselfNotValidatedIsLost() = assertFalse(s(false, true, "cell" to true).connected())

    @Test fun vpnUpUnderlyingLostBecomesLostAfterGrace() {
        val st = s(true, true, "cell" to true)
        val g = GraceLogic(10_000)
        assertEquals(Action.NONE, g.onState(st.connected(), 0))
        st.underlying.remove("cell")
        assertEquals(Action.SCHEDULE_ALERT, g.onState(st.connected(), 1000))
        assertEquals(Action.SHOW_LOST, g.graceElapsed())
        st.underlying["cell"] = true
        assertEquals(Action.SHOW_RESTORED, g.onState(st.connected(), 20_000))
    }
}

class StartupTest {
    @Test fun unknownUntilBothCallbacksReport() {
        val s = LinkState()
        assertFalse(s.known(0))
        s.defaultSeen = true
        assertFalse(s.known(1000))
        s.underlyingSeen = true
        assertTrue(s.known(1000))
    }

    @Test fun timeoutOpensTheGateWhenNoNetworkReports() {
        val s = LinkState()
        assertFalse(s.known(2_999)); assertTrue(s.known(3_000))
    }

    @Test fun vpnFirstThenUnderlyingMakesNoOutage() {
        // The default VPN reports first: with the gate shut nothing is judged, so no false loss is fed to the logic.
        val s = LinkState(); val g = GraceLogic(10_000)
        s.defaultSeen = true; s.defaultValidated = true; s.defaultIsVpn = true
        var fed = 0
        if (s.known(100)) { fed++; g.onState(s.connected(), 100) }
        assertEquals(0, fed)
        s.underlyingSeen = true; s.underlying["cell"] = true
        assertTrue(s.known(200)); assertEquals(Action.NONE, g.onState(s.connected(), 200))
    }
}

class OutageLoggerTest {
    private val out = mutableListOf<List<Any>>()
    private val l = OutageLogger { e, d, dur, at -> out += listOf(e, d, dur, at) }

    @Test fun briefDropIsOneLineAndNotAnOutage() {
        val g = GraceLogic(10_000)
        var a = g.onState(false, 1000); l.began("Wi-Fi lost"); assertEquals(Action.SCHEDULE_ALERT, a)
        a = g.onState(true, 4000); l.ended(a, g.lostSinceMs, 4000)
        assertEquals(1, out.size)
        assertEquals(Ev.BRIEF, out[0][0]); assertEquals("back in 3 s", out[0][1])
        val entries = out.map { LogEntry(it[3] as Long, it[0] as String, it[1] as String, it[2] as Long) }
        assertEquals(0, LogRules.byDay(entries, java.time.ZoneOffset.UTC)[0].outages)
        assertEquals(0L, LogRules.byDay(entries, java.time.ZoneOffset.UTC)[0].offlineMs)
    }

    @Test fun realOutageIsWrittenOnlyOnceItQualifiesStampedWithItsStart() {
        val g = GraceLogic(10_000)
        g.onState(false, 1000); l.began("mobile lost")
        assertTrue(out.isEmpty())
        g.graceElapsed(); l.qualified(g.lostSinceMs)
        assertEquals(listOf<Any>(Ev.LOST, "mobile lost", 0L, 1000L), out[0])
        val a = g.onState(true, 31_000); l.ended(a, g.lostSinceMs, 31_000)
        assertEquals(listOf<Any>(Ev.RESTORED, "", 30_000L, 31_000L), out[1])
    }
}
