package com.windclicker

/** Four taps on the title, then four on "Continuo", with no more than [maxGapMs] between two taps. */
class SecretSequence(private val maxGapMs: Long = 5_000) {
    private var titleTaps = 0
    private var modeTaps = 0
    private var lastTap = 0L

    fun onTitleTap(now: Long) {
        if (expired(now) || modeTaps > 0) reset()
        titleTaps++
        lastTap = now
    }

    /** Returns true on the tap that completes the sequence. */
    fun onContinuousTap(now: Long): Boolean {
        if (expired(now) || titleTaps != TAPS) {
            reset()
            return false
        }
        modeTaps++
        lastTap = now
        return (modeTaps == TAPS).also { if (it) reset() }
    }

    fun reset() {
        titleTaps = 0
        modeTaps = 0
    }

    private fun expired(now: Long) = now - lastTap > maxGapMs

    private companion object {
        const val TAPS = 4
    }
}
