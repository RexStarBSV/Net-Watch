package io.github.rexstarbsv.netwatch

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LogFirstTest {
    private fun LogFirst.open(on: Boolean = true): Boolean { started(on); return resumed() }

    @Test fun offNeverOpensTheLog() = assertFalse(LogFirst().open(on = false))

    @Test fun backFromTheLogShowsTheMainScreenAndTheNextOpeningShowsTheLogAgain() {
        val f = LogFirst()
        assertTrue(f.open())
        f.leavingForOwnPage(); f.stopped(rotating = false, screenOn = true)
        assertFalse(f.open())
        f.stopped(rotating = false, screenOn = true)
        assertTrue(f.open())
    }

    @Test fun rotationAndScreenLockStayOnTheMainScreen() {
        val f = LogFirst()
        f.stopped(rotating = true, screenOn = true)
        assertFalse(LogFirst(f.stay).open())
        val g = LogFirst()
        g.stopped(rotating = false, screenOn = false)
        assertFalse(g.open())
    }

    @Test fun aPageOrPanelThatOnlyPausedDoesNotCountLater() {
        val f = LogFirst()
        f.open(); f.leavingForOwnPage()
        assertFalse(f.resumed())
        f.stopped(rotating = false, screenOn = true)
        assertTrue(f.open())
    }

    @Test fun aNoticeOpensTheLogEvenWhenTheLogWasOnTop() {
        val f = LogFirst()
        f.open(); f.leavingForOwnPage(); f.stopped(rotating = false, screenOn = true)
        f.started(true); f.reopened(true)
        assertTrue(f.resumed())
    }
}
