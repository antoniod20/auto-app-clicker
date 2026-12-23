package com.windclicker

import org.junit.Assert.assertEquals
import org.junit.Test

class SecretSequenceTest {
    private fun run(taps: String, gapMs: Long = 300): Int {
        val sequence = SecretSequence()
        var now = 100_000L
        return taps.count { tap ->
            now += gapMs
            if (tap == 'T') { sequence.onTitleTap(now); false } else sequence.onContinuousTap(now)
        }
    }

    @Test fun `four and four completes once`() = assertEquals(1, run("TTTTCCCC"))
    @Test fun `can be repeated to switch off`() = assertEquals(2, run("TTTTCCCCTTTTCCCC"))
    @Test fun `too few title taps`() = assertEquals(0, run("TTTCCCC"))
    @Test fun `too many title taps`() = assertEquals(0, run("TTTTTCCCC"))
    @Test fun `continuous alone does nothing`() = assertEquals(0, run("CCCCCCCC"))
    @Test fun `mixed order does nothing`() = assertEquals(0, run("TTTTCCTCC"))
    @Test fun `slow taps expire`() = assertEquals(0, run("TTTTCCCC", gapMs = 6_000))
}
