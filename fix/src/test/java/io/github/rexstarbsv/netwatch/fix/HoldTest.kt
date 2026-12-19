package io.github.rexstarbsv.netwatch.fix

import org.junit.Assert.assertEquals
import org.junit.Test

class HoldTest {
    @Test fun missingIsThree() = assertEquals(3, Hold.clampSeconds(null))
    @Test fun inRangeIsKept() { assertEquals(2, Hold.clampSeconds(2)); assertEquals(7, Hold.clampSeconds(7)); assertEquals(10, Hold.clampSeconds(10)) }
    @Test fun tooSmallOrNegativeBecomesTwo() { assertEquals(2, Hold.clampSeconds(0)); assertEquals(2, Hold.clampSeconds(-5)); assertEquals(2, Hold.clampSeconds(Int.MIN_VALUE)) }
    @Test fun tooBigBecomesTen() { assertEquals(10, Hold.clampSeconds(11)); assertEquals(10, Hold.clampSeconds(Int.MAX_VALUE)) }
}
