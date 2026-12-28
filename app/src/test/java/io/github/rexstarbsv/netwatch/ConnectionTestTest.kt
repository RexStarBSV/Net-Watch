package io.github.rexstarbsv.netwatch

import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import org.junit.Assert.*
import org.junit.Test

class ConnectionTestTest {
    @Test fun addresses() {
        assertEquals(listOf(TestAddress("example.org", 443)), TestAddress.parse(" example.org "))
        assertEquals(listOf(TestAddress("a.b", 80), TestAddress("1.2.3.4", 443)), TestAddress.parse("a.b:80, 1.2.3.4,"))
        assertEquals(listOf(TestAddress("::1", 53)), TestAddress.parse("[::1]:53"))
        assertEquals(2, TestAddress.parse(TestAddress.DEFAULT)!!.size)
        for (bad in listOf("", " , ", "https://a.b", "a.b/c", "a b", "a.b:0", "a.b:70000", "-a", "a,b,c,d,e", "::1")) assertNull(bad, TestAddress.parse(bad))
    }

    @Test fun threeFailuresInARowAreALoss() {
        val j = TestJudge(true)
        assertEquals(TestJudge.EVERY_MS, j.nextDelayMs())
        j.failed(); j.failed()
        assertFalse(j.down); assertEquals(TestJudge.CONFIRM_MS, j.nextDelayMs())
        j.ok(); j.failed(); j.failed()
        assertFalse(j.down)
        j.failed()
        assertTrue(j.down)
        repeat(TestJudge.FAST_RETRIES) { j.failed() }
        assertTrue(j.down); assertEquals(TestJudge.EVERY_MS, j.nextDelayMs())
        j.linkBack()
        assertTrue(j.down); assertEquals(TestJudge.AGAIN_MS, j.nextDelayMs())
        j.ok()
        assertFalse(j.down); assertEquals(0, j.fails)
    }

    @Test fun twoFailedRoundsAreEnoughWithASecondAddress() {
        assertEquals(3, TestJudge.neededFor(1)); assertEquals(2, TestJudge.neededFor(2)); assertEquals(2, TestJudge.neededFor(4))
        val j = TestJudge(true); j.needed = TestJudge.neededFor(2)
        j.failed(); assertFalse(j.down)
        j.ok(); j.failed(); assertFalse(j.down)
        j.failed(); assertTrue(j.down)
    }

    @Test fun confirmingRoundsStartFiveSecondsApart() {
        val j = TestJudge(true); j.failed()
        assertEquals(5_000L, j.nextDelayMs(0))
        assertEquals(4_000L, j.nextDelayMs(1_000))
        assertEquals(2_000L, j.nextDelayMs(5_000))
        assertEquals(2_000L, j.nextDelayMs(60_000))
    }

    @Test fun theChosenTimeIsUsedAndAFailureIsStillConfirmedSoon() {
        for (sec in TestJudge.CHOICES_SEC) {
            val j = TestJudge(true); j.everyMs = sec * 1000L
            assertEquals(sec * 1000L, j.nextDelayMs())
            j.failed()
            assertEquals(TestJudge.CONFIRM_MS, j.nextDelayMs())
        }
        assertEquals("Every 30 seconds", TestJudge.everyText(30))
        assertEquals("Every minute", TestJudge.everyText(60))
        assertEquals("Every 5 minutes", TestJudge.everyText(300))
    }

    @Test fun anAddressThatNeverAnsweredIsNeverALoss() {
        val j = TestJudge(false)
        repeat(20) { j.failed() }
        assertFalse(j.down); assertEquals(TestJudge.EVERY_MS, j.nextDelayMs())
        j.ok(); repeat(3) { j.failed() }
        assertTrue(j.down)
        j.reset(false)
        assertFalse(j.down); assertFalse(j.proven)
    }

    @Test fun noTestWhileThePhoneSleeps() {
        assertTrue(TestJudge.mayTest(true, false, null))
        assertTrue(TestJudge.mayTest(false, false, false))
        assertFalse(TestJudge.mayTest(false, false, null))
        assertFalse(TestJudge.mayTest(false, true, false))
        assertFalse(TestJudge.mayTest(false, false, true))
    }

    @Test fun knocking() {
        val here = InetAddress.getLoopbackAddress()
        val closed = ServerSocket(0, 1, here).use { it.localPort }
        ServerSocket(0, 5, here).use { s ->
            val dead = TestAddress(here.hostAddress!!, closed)
            assertFalse(Knock.any(listOf(dead), 2000))
            val good = TestAddress(here.hostAddress!!, s.localPort)
            assertTrue(Knock.any(listOf(dead, good), 2000))
            assertTrue(Knock.any(listOf(dead, dead, good), 2000, 60_000))      // a failure does not wait for the head start
            assertFalse(Knock.any(listOf(dead, dead), 2000))
        }
    }

    /** A listener whose queue is full does not answer, like a dead tunnel. */
    private fun silent(use: (TestAddress) -> Unit) {
        val here = InetAddress.getLoopbackAddress()
        ServerSocket(0, 1, here).use { s ->
            val fill = List(8) { Socket() }
            try {
                for (f in fill) try { f.connect(InetSocketAddress(here, s.localPort), 200) } catch (e: IOException) { break }
                use(TestAddress(here.hostAddress!!, s.localPort))
            } finally { fill.forEach { it.close() } }
        }
    }

    private fun ms(work: () -> Unit): Long { val t = System.nanoTime(); work(); return (System.nanoTime() - t) / 1_000_000 }

    @Test fun silentAddressesDoNotAddUp() = silent { quiet ->
        val t = ms { assertFalse(Knock.any(listOf(quiet, quiet), 1500, 300)) }
        assertTrue("took $t ms", t in 1400..2600)                // one after the other would take 3000
    }

    @Test fun aSilentFirstAddressDoesNotHoldUpTheNext() = silent { quiet ->
        val here = InetAddress.getLoopbackAddress()
        ServerSocket(0, 5, here).use { s ->
            val t = ms { assertTrue(Knock.any(listOf(quiet, TestAddress(here.hostAddress!!, s.localPort)), 5000, 300)) }
            assertTrue("took $t ms", t in 250..2500)
        }
    }

    @Test fun theNextAddressIsLeftAloneWhenTheFirstAnswers() {
        val here = InetAddress.getLoopbackAddress()
        ServerSocket(0, 5, here).use { first -> ServerSocket(0, 5, here).use { second ->
            assertTrue(Knock.any(listOf(first, second).map { TestAddress(here.hostAddress!!, it.localPort) }))
            second.soTimeout = 300
            assertThrows(java.net.SocketTimeoutException::class.java) { second.accept() }
        } }
    }
}
