package io.github.rexstarbsv.netwatch

import org.junit.Assert.*
import org.junit.Test
import java.time.ZoneOffset

class EventLogTest {
    private val day = 86_400_000L
    private fun e(t: Long, ev: String = Ev.LOST, d: String = "x", dur: Long = 0) = LogEntry(t, ev, d, dur)

    @Test fun dropsEntriesOlderThanThirtyDays() {
        val now = 100 * day
        val r = LogRules.trim(listOf(e(now - 31 * day), e(now - 30 * day), e(now - day)), now)
        assertEquals(2, r.size); assertEquals(now - 30 * day, r.first().timeMs)
    }

    @Test fun keepsNewestTwoThousand() {
        val now = 10 * day
        val list = (1..2500).map { e(now - 2500 + it, d = "n$it") }
        val r = LogRules.trim(list, now)
        assertEquals(2000, r.size); assertEquals("n501", r.first().detail); assertEquals("n2500", r.last().detail)
    }

    @Test fun whicheverCapComesFirst() {
        val now = 100 * day
        val old = (1..10).map { e(now - 40 * day + it) }
        val fresh = (1..5).map { e(now - 1000 + it) }
        assertEquals(5, LogRules.trim(old + fresh, now).size)
        assertEquals(3, LogRules.trim(fresh, now, maxEntries = 3).size)
    }

    @Test fun encodeDecodeRoundTripAndSanitise() {
        val x = LogEntry(5, "Fix", "a\tb\nc", 77)
        val back = LogRules.decode(LogRules.encode(x))!!
        assertEquals("a b c", back.detail); assertEquals(77L, back.durMs); assertEquals("Fix", back.event)
        assertNull(LogRules.decode("garbage"))
    }

    @Test fun daySummaryCountsOutagesAndOfflineTime() {
        val d1 = 20_000 * day
        val es = listOf(
            e(d1 + 1000, Ev.LOST), e(d1 + 61_000, Ev.RESTORED, dur = 60_000),
            e(d1 + 5000, Ev.LOST), e(d1 + 9000, Ev.RESTORED, dur = 4000),
            e(d1 - day + 100, Ev.LOST), e(d1 - day + 200, Ev.RESTORED, dur = 100))
        val s = LogRules.byDay(es, ZoneOffset.UTC)
        assertEquals(2, s.size)
        assertEquals(2, s[0].outages); assertEquals(64_000L, s[0].offlineMs)
        assertEquals(1, s[1].outages); assertEquals(100L, s[1].offlineMs)
        assertTrue(s[0].day > s[1].day)
        assertTrue(s[0].entries.first().timeMs > s[0].entries.last().timeMs)
    }

    @Test fun ongoingOutageCountsAsOutageButNoTimeYet() {
        val s = LogRules.byDay(listOf(e(1000, Ev.LOST)), ZoneOffset.UTC)
        assertEquals(1, s[0].outages); assertEquals(0L, s[0].offlineMs)
    }

    @Test fun durationsAreReadable() {
        assertEquals("45 s", LogRules.duration(45_000)); assertEquals("4 min 10 s", LogRules.duration(250_000))
        assertEquals("1 h 2 min", LogRules.duration(3_720_000))
    }

    @Test fun renderGroupsByDayWithSummaryLine() {
        val t = LogRules.render(listOf(e(1000, Ev.LOST, "Wi-Fi lost"), e(61_000, Ev.RESTORED, "", 60_000)), ZoneOffset.UTC)
        assertTrue(t.startsWith("1970-01-01: 1 outage, 1 min 0 s offline"))
        assertTrue(t.indexOf("Connection restored") < t.indexOf("Connection lost"))
        assertEquals("Nothing logged yet.", LogRules.render(emptyList(), ZoneOffset.UTC))
    }
}
