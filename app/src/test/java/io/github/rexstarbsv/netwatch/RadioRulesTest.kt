package io.github.rexstarbsv.netwatch

import org.junit.Assert.*
import org.junit.Test

class RadioRulesTest {
    @Test fun dataOffAndNothingElseUpIsNotAnOutage() {
        assertTrue(RadioRules.userSwitchedOff(dataEnabled = false, otherNetworkUp = false))
    }

    @Test fun realLossWithDataOnStillCounts() {
        assertFalse(RadioRules.userSwitchedOff(dataEnabled = true, otherNetworkUp = false))
    }

    @Test fun dataOffWithWifiUpIsNotTheUserCase() {
        assertFalse(RadioRules.userSwitchedOff(dataEnabled = false, otherNetworkUp = true))
    }

    @Test fun noteOnlyWhileAirplaneOrFixIsActive() {
        assertTrue(RadioRules.duringFix(airplaneOn = true, fixActive = false))
        assertTrue(RadioRules.duringFix(airplaneOn = false, fixActive = true))
        assertFalse(RadioRules.duringFix(airplaneOn = false, fixActive = false))
    }

    @Test fun noNoteInTheSettleTimeAfterAirplaneMode() {
        val gate = LossGate()
        gate.airplane(true, 1_000); gate.airplane(false, 3_000)
        assertEquals("Reconnecting", gate.reason(5_000, false))
        assertFalse(RadioRules.duringFix(gate.airplaneOn, false))
        assertEquals("on", RadioText.detail(true, RadioRules.duringFix(gate.airplaneOn, false)))
    }

    @Test fun lossIsHeldBrieflyWhenThereIsNoWait() {
        val d = LossDeferral(1_500)
        assertNull(d.judge(false, 0, 10_000))
        assertNull(d.judge(false, 0, 11_000))
        assertEquals(10_000L, d.judge(false, 0, 11_500))
    }

    @Test fun lossIsNotHeldWhenThereIsAWait() {
        assertEquals(10_000L, LossDeferral(1_500).judge(false, 10_000, 10_000))
    }

    @Test fun aLossThatEndsInsideTheHoldStartsOver() {
        val d = LossDeferral(1_500)
        assertNull(d.judge(false, 0, 10_000))
        assertEquals(10_500L, d.judge(true, 0, 10_500))
        assertNull(d.judge(false, 0, 12_000))
    }

    // Airplane mode toggled twice before the service looks: reading the setting twice sees "off" both
    // times and the "on" is never logged. Applying each broadcast's own state logs both.
    @Test fun airplaneOnOffBothLoggedWhenEachBroadcastStateIsUsed() {
        val seen = mutableListOf<Boolean>()
        val gate = LossGate()
        for (st in listOf(true, false)) if (st != gate.airplaneOn) { gate.airplane(st, 0); seen.add(st) }
        assertEquals(listOf(true, false), seen)

        val stale = LossGate(); val lost = mutableListOf<Boolean>()
        for (st in listOf(false, false)) if (st != stale.airplaneOn) { stale.airplane(st, 0); lost.add(st) }
        assertTrue(lost.isEmpty())
    }

    @Test fun dataSwitchedOffDuringLossIsTheUsersOwnEvenIfBackOn() {
        assertTrue(RadioRules.switchedOffDuring(dataOffAtMs = 10_000, lossSinceMs = 10_200, otherNetworkUp = false))
        assertTrue(RadioRules.switchedOffDuring(dataOffAtMs = 12_000, lossSinceMs = 10_000, otherNetworkUp = false))
    }

    @Test fun oldDataSwitchOrWifiUpIsStillAnOutage() {
        assertFalse(RadioRules.switchedOffDuring(dataOffAtMs = 1_000, lossSinceMs = 60_000, otherNetworkUp = false))
        assertFalse(RadioRules.switchedOffDuring(dataOffAtMs = 10_000, lossSinceMs = 10_200, otherNetworkUp = true))
        assertFalse(RadioRules.switchedOffDuring(dataOffAtMs = null, lossSinceMs = 10_200, otherNetworkUp = false))
    }
}
