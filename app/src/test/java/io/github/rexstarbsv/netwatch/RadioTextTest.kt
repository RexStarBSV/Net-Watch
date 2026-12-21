package io.github.rexstarbsv.netwatch

import org.junit.Assert.*
import org.junit.Test

class RadioTextTest {
    @Test fun mobileDataWording() {
        assertEquals(Ev.MOBILE_DATA, RadioText.settingEvent(RadioText.MOBILE_DATA))
        assertEquals("Mobile data: off", LogRules.message(LogEntry(0, Ev.MOBILE_DATA, RadioText.detail(false, false))))
        assertEquals("Mobile data: on", LogRules.message(LogEntry(0, Ev.MOBILE_DATA, RadioText.detail(true, false))))
    }

    @Test fun wifiWording() {
        assertEquals("Wi-Fi: off", LogRules.message(LogEntry(0, RadioText.settingEvent(RadioText.WIFI_ON), RadioText.detail(false, false))))
    }

    @Test fun fixIsDistinguishedFromAToggle() {
        assertEquals("off (during airplane mode or a Net Watch fix)", RadioText.detail(false, true))
        assertEquals("off", RadioText.detail(false, false))
    }

    @Test fun networkWording() {
        assertEquals("Mobile data network: gone", LogRules.message(LogEntry(0, Ev.MOBILE_NET, RadioText.networkDetail(false))))
        assertEquals("Mobile data network: back", LogRules.message(LogEntry(0, Ev.MOBILE_NET, RadioText.networkDetail(true))))
    }

    @Test fun changeGateLogsOnlyRealChanges() {
        val g = ChangeGate()
        assertNull(g.changed("mobile_data", true))
        assertNull(g.changed("mobile_data", true))
        assertEquals(false, g.changed("mobile_data", false))
        assertEquals(true, g.changed("mobile_data", true))
        assertNull(g.changed("wifi_on", false))
    }
}
