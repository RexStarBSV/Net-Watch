package io.github.rexstarbsv.netwatch

import org.junit.Assert.*
import org.junit.Test

class AutoFixTest {
    private val ctx = Ctx(airplaneOn = false)

    @Test fun firstRunIsAllowedAndRecorded() {
        val f = AutoFix()
        assertNull(f.begin(0, ctx)); assertEquals(listOf(0L), f.history.runs)
    }

    @Test fun fixesThatWorkMayRunEveryMinute() {
        val f = AutoFix()
        for (i in 0L..20L) { assertNull(f.begin(i * 60_000, ctx)); f.finish(true) }
        assertEquals(AutoFix.COOL_DOWN, f.begin(20 * 60_000 + 59_999, ctx))
        assertEquals(1L, f.waitMs(20 * 60_000 + 59_999))
    }

    @Test fun coolDownDoublesAfterEachFailure() {
        val f = AutoFix()
        f.begin(0, ctx); f.finish(false)
        assertEquals(120_000L, f.cooldownMs())
        assertFalse(f.canRun(119_999)); assertTrue(f.canRun(120_000))
        f.begin(120_000, ctx); f.finish(false)
        assertEquals(240_000L, f.cooldownMs())
        repeat(50) { f.finish(false) }
        assertEquals(900_000L, f.cooldownMs())
    }

    @Test fun successResetsBackoff() {
        val f = AutoFix(history = FixHistory(mutableListOf(0L), 3))
        f.finish(true)
        assertEquals(0, f.history.failures)
    }

    @Test fun clockGoingBackwardsCountsAsCanRun() {
        assertTrue(AutoFix(history = FixHistory(mutableListOf(5_000_000L), 2)).canRun(1_000))
    }

    @Test fun callAndAirplaneAreSkippedWithoutRecordingARun() {
        val f = AutoFix()
        assertEquals("a call is active", f.begin(0, ctx.copy(callActive = true)))
        assertEquals("airplane mode is on", f.begin(0, ctx.copy(airplaneOn = true)))
        assertTrue(f.history.runs.isEmpty())
    }

    @Test fun contextReadsInjectedValues() {
        assertTrue(Ctx.read({ true }, 0).airplaneOn)
        assertFalse(Ctx.read({ false }, 0).callActive)
        assertTrue(Ctx.read({ false }, Ctx.MODE_IN_CALL).callActive)
        assertTrue(Ctx.read({ false }, Ctx.MODE_IN_COMMUNICATION).callActive)
        assertTrue(Ctx.read({ false }, Ctx.MODE_RINGTONE).callActive)
        assertTrue(Ctx.read({ false }, Ctx.MODE_CALL_SCREENING).callActive)
        assertFalse(Ctx.read({ false }, 0).callActive)
    }

    @Test fun historyIsReportedToTheStore() {
        var saved: FixHistory? = null
        val f = AutoFix(onHistory = { saved = it })
        f.begin(5, ctx); f.finish(false)
        assertEquals(1, saved!!.failures); assertEquals(listOf(5L), saved!!.runs)
    }
}

class FixMethodTest {
    @Test fun routineWhenSamsungAndInstalled() {
        assertEquals(Method.ROUTINE, FixMethod.resolve(FixMethod.DEFAULT, true, true))
        assertEquals(Method.ROUTINE, FixMethod.resolve(null, true, true))
    }

    @Test fun panelWhenTheCompanionIsMissing() {
        assertEquals(Method.PANEL, FixMethod.resolve(FixMethod.DEFAULT, true, false))
    }

    @Test fun panelOnOtherMakers() {
        assertEquals(Method.PANEL, FixMethod.resolve(FixMethod.DEFAULT, false, true))
    }

    @Test fun panelChoiceIsHonoured() = assertEquals(Method.PANEL, FixMethod.resolve(FixMethod.PANEL, true, true))

    @Test fun unknownSavedValuesCountAsDefault() {
        assertEquals(Method.ROUTINE, FixMethod.resolve("an-old-saved-value", true, true))
        assertEquals(Method.PANEL, FixMethod.resolve("an-old-saved-value", true, false))
    }

    @Test fun onlyTheRoutineCanAutomate() {
        assertTrue(FixMethod.canAutomate(Method.ROUTINE)); assertFalse(FixMethod.canAutomate(Method.PANEL))
    }

    @Test fun samsungIsRecognised() {
        assertTrue(FixMethod.isSamsung("samsung")); assertTrue(FixMethod.isSamsung("Samsung "))
        assertFalse(FixMethod.isSamsung("Google")); assertFalse(FixMethod.isSamsung(null))
    }

    @Test fun componentIsExplicit() = assertEquals("io.github.rexstarbsv.netwatch.fix.FromNetWatch", FixApp.GATED_ENTRY)
}

class RoutineWindowTest {
    private val hold = 3_000L

    @Test fun backWithoutAirplaneWhenAlreadyLost() {
        val t = RoutineTracker(hold); t.begin(1000, true, lostAtOpen = true)
        val o = t.onConnected(9000)!!
        assertTrue(o.backIn); assertTrue(o.counted); assertEquals("Routine fix: airplane mode did not switch, back in 8 s", o.text())
        assertFalse(t.active)
    }

    @Test fun connectedAtOpenWaitsForTheAirplaneCycle() {
        val t = RoutineTracker(hold); t.begin(0, false, lostAtOpen = false)
        assertNull(t.onConnected(500))          // still connected before airplane turns on: not done
        assertTrue(t.active)
        t.airplane(true, 1500); assertNull(t.onConnected(2000))
        t.airplane(false, 5000)
        val o = t.onConnected(9000)!!
        assertEquals("Routine fix: airplane mode on for 3 s, back in 4 s", o.text())
    }

    @Test fun noConnectionAfterTheFixIsReported() {
        val t = RoutineTracker(hold); t.begin(0, true, false)
        t.airplane(true, 1000); t.airplane(false, 4000)
        assertNull(t.onTimeout(42_999))
        val o = t.onTimeout(43_000)!!
        assertFalse(o.backIn)
        assertEquals("Routine fix: airplane mode on for 3 s, no connection after the fix", o.text())
    }

    @Test fun airplaneThatNeverTurnsOnMeansNoRoutine() {
        val t = RoutineTracker(hold); t.begin(0, false, false)
        val o = t.onTimeout(43_000)!!
        assertEquals("Routine fix: no change, is the routine set up?", o.text())
    }

    @Test fun anAirplaneOnLongAfterTheOpenIsNotTheRoutines() {
        val t = RoutineTracker(hold); t.begin(0, false, false)
        t.airplane(true, 20_000)                // beyond hold + 5 s: the user's own
        assertEquals("Routine fix: no change, is the routine set up?", t.onTimeout(43_000)!!.text())
    }
}

class LossGateTest {
    @Test fun airplaneOnSuppressesLosses() {
        val g = LossGate(); g.airplane(true, 0)
        assertTrue(g.suppressed(1000, false)); assertTrue(g.suppressed(10_000_000, false))
    }

    @Test fun settleTimeAfterAirplaneOff() {
        val g = LossGate(); g.airplane(true, 0); g.airplane(false, 10_000)
        assertTrue(g.suppressed(24_999, false)); assertFalse(g.suppressed(25_000, false))
    }

    @Test fun routineWindowSuppressesWithoutAirplane() {
        val g = LossGate()
        assertFalse(g.suppressed(0, false)); assertTrue(g.suppressed(0, true))
    }

    @Test fun nothingSuppressedByDefault() = assertFalse(LossGate().suppressed(123, false))

    @Test fun suppressedLossIsNeverAnOutageInTheLogic() {
        // The service skips onState for a suppressed loss, so the grace logic and the day summary never see it.
        val g = LossGate(); g.airplane(true, 0)
        val logic = GraceLogic(10_000)
        val connected = false
        if (!(g.suppressed(1000, false) && !connected)) logic.onState(connected, 1000)
        assertFalse(logic.lost)
        val entries = listOf(LogEntry(1000, Ev.AIRPLANE, "on"), LogEntry(4000, Ev.AIRPLANE, "off"))
        val d = LogRules.byDay(entries, java.time.ZoneOffset.UTC)[0]
        assertEquals(0, d.outages); assertEquals(0L, d.offlineMs)
    }
}

class RoundNineTest {
    @Test fun expireAlwaysEndsTheWindow() {
        val t = RoutineTracker(3000); t.begin(1000, false, false)
        assertTrue(t.active)
        val o = t.expire(1500)!!          // even "too early" by the clock
        assertFalse(t.active); assertFalse(o.backIn)
        assertNull(t.expire(2000))
    }

    @Test fun anUnalertedLossIsDroppedWhenAirplaneComesOn() {
        val g = GraceLogic(10_000)
        g.onState(false, 0)
        assertTrue(g.lost); assertTrue(g.cancelPending()); assertFalse(g.lost)
        assertEquals(Action.NONE, g.graceElapsed())
    }

    @Test fun anAlertedOutageIsKept() {
        val g = GraceLogic(10_000)
        g.onState(false, 0); g.graceElapsed()
        assertFalse(g.cancelPending()); assertTrue(g.lost)
    }

    @Test fun gateSaysWhyForTheScreen() {
        val g = LossGate()
        assertNull(g.reason(0, false))
        assertEquals("Fix in progress", g.reason(0, true))
        g.airplane(true, 0); assertEquals("Airplane mode", g.reason(1, true))
        g.airplane(false, 100); assertEquals("Reconnecting", g.reason(200, false))
        assertNull(g.reason(100 + LossGate.SETTLE_MS, false))
    }
}
