package io.github.rexstarbsv.netwatch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GraceLogicTest {
    @Test fun connectedAtStartDoesNothing() = assertEquals(Action.NONE, GraceLogic(10_000).onState(true, 0))

    @Test fun lossSchedulesThenShowsOnce() {
        val g = GraceLogic(10_000)
        assertEquals(Action.SCHEDULE_ALERT, g.onState(false, 100))
        assertEquals(Action.NONE, g.onState(false, 200))
        assertEquals(Action.SHOW_LOST, g.graceElapsed())
        assertEquals(Action.NONE, g.graceElapsed())
        assertEquals(Action.NONE, g.onState(false, 300))
    }

    @Test fun backWithinGraceShowsNothing() {
        val g = GraceLogic(10_000)
        g.onState(false, 0)
        assertEquals(Action.CANCEL_ALERT, g.onState(true, 1000))
        assertEquals(Action.NONE, g.graceElapsed())
    }

    @Test fun restoredAfterNotice() {
        val g = GraceLogic(5_000)
        g.onState(false, 0); g.graceElapsed()
        assertEquals(Action.SHOW_RESTORED, g.onState(true, 9000))
        assertEquals(Action.NONE, g.onState(true, 9100))
    }

    @Test fun zeroGraceShowsImmediately() {
        val g = GraceLogic(0)
        assertEquals(Action.SHOW_LOST, g.onState(false, 5))
        assertTrue(g.alertShown)
    }

    @Test fun secondOutageGetsItsOwnNotice() {
        val g = GraceLogic(1000)
        g.onState(false, 0); g.graceElapsed(); g.onState(true, 5000)
        assertEquals(Action.SCHEDULE_ALERT, g.onState(false, 6000))
        assertEquals(Action.SHOW_LOST, g.graceElapsed())
    }
}
