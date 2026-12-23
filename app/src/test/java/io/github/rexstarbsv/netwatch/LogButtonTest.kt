package io.github.rexstarbsv.netwatch

import org.junit.Assert.assertEquals
import org.junit.Test

class LogButtonTest {
    @Test fun samsungWithTheFixAppRunsIt() = assertEquals(LogButton.RUN, FixMethod.logButton(true, true, false))
    @Test fun aRunningFixCannotBeStartedAgain() = assertEquals(LogButton.RUNNING, FixMethod.logButton(true, true, true))
    @Test fun withoutTheFixAppItOpensTheGuide() {
        assertEquals(LogButton.SETUP, FixMethod.logButton(true, false, false))
        assertEquals(LogButton.SETUP, FixMethod.logButton(true, false, true))
    }
    @Test fun otherPhonesGetNetworkSettings() {
        for (installed in listOf(true, false)) assertEquals(LogButton.SETTINGS, FixMethod.logButton(false, installed, false))
    }
}
