package io.github.rexstarbsv.netwatch

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class CaptivePortalTest {
    @Test fun signInPageSkipsTheAutomaticFix() {
        val s = LinkState().apply { defaultCaptive = true }
        assertEquals("Wi-Fi sign-in page, automatic fix skipped", s.autoFixSkipReason())
    }
    @Test fun ordinaryLossStillAllowsTheAutomaticFix() = assertNull(LinkState().autoFixSkipReason())
    @Test fun aSignInPageIsStillALoss() = assertFalse(LinkState().apply { defaultCaptive = true; defaultValidated = false }.connected())
}

class RestartTest {
    @Test fun openOutageGivesAnUnknownEndNotARestore() {
        val e = RestartRules.unknownEnd(1234L)!!
        assertEquals("Outage end unknown (Net Watch was not watching)", e.first)
        assertNotEquals(Ev.RESTORED, e.first)
    }
    @Test fun noOpenOutageSaysNothing() = assertNull(RestartRules.unknownEnd(null))
    @Test fun stoppedTextIsPlain() = assertEquals("Net Watch was stopped by Android; open it to resume", RestartRules.STOPPED_TEXT)
}

class DataEnabledTest {
    @Test fun readsTheTelephonyValue() = assertEquals(true, RadioRules.dataEnabled(true, { true }, { false }))
    @Test fun unsupportedOperationFallsBack() =
        assertEquals(false, RadioRules.dataEnabled(true, { throw UnsupportedOperationException() }, { false }))
    @Test fun securityExceptionFallsBack() =
        assertEquals(true, RadioRules.dataEnabled(true, { throw SecurityException() }, { true }))
    @Test fun noTelephonyDataNeverCallsTheRead() =
        assertNull(RadioRules.dataEnabled(false, { throw IllegalStateException("called") }, { null }))
}

class WakeWindowTest {
    @Test fun firstWindowGetsALock() = assertEquals(10_000L, WakeWindow().extend(0, 10_000))
    @Test fun coveredWindowNeedsNoNewLock() {
        val w = WakeWindow(); w.extend(0, 10_000)
        assertNull(w.extend(1_000, 5_000))
    }
    @Test fun longerWindowExtends() {
        val w = WakeWindow(); w.extend(0, 10_000)
        assertEquals(20_000L, w.extend(1_000, 20_000))
    }
    @Test fun expiredWindowNeedsANewLock() {
        val w = WakeWindow(); w.extend(0, 1_000)
        assertEquals(500L, w.extend(5_000, 500))
    }
}

class EventLogFailureTest {
    @Test fun aFailedWriteKeepsTheEventInMemoryAndDoesNotThrow() {
        val log = EventLog(File("/nonexistent-netwatch-dir/connectivity.log")) { 1_000L }
        log.add(Ev.LOST, "first")
        log.add(Ev.RESTORED, "second")
        assertEquals(listOf("first", "second"), log.entries().map { it.detail })
        assertTrue(log.saveFailed)
    }
    @Test fun aGoodWriteDoesNotFlagAFailure() {
        val dir = kotlin.io.path.createTempDirectory("nwlog").toFile()
        try {
            val log = EventLog(File(dir, "c.log")) { 1_000L }
            log.add(Ev.WATCH, "started")
            assertFalse(log.saveFailed)
            assertEquals(1, File(dir, "c.log").readLines().size)
        } finally { dir.deleteRecursively() }
    }
}
