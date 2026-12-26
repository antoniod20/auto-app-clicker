package com.windclicker

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** Vibrates at the strength chosen in the app. */
class Vibration(context: Context) {
    private val vibrator: Vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(VibratorManager::class.java).defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Vibrator::class.java)
    }

    fun once(percent: Int, durationMs: Long) = play(
        if (vibrator.hasAmplitudeControl()) {
            VibrationEffect.createOneShot(durationMs, amplitude(percent))
        } else {
            val pulses = (durationMs / PULSE_MS).toInt().coerceAtLeast(1)
            VibrationEffect.createWaveform(LongArray(pulses * 2) { pulse(percent)[it % 2] }, -1)
        },
    )

    /** Goes on until [stop]. */
    fun start(percent: Int) = play(
        if (vibrator.hasAmplitudeControl()) {
            VibrationEffect.createWaveform(longArrayOf(1_000), intArrayOf(amplitude(percent)), 0)
        } else {
            VibrationEffect.createWaveform(pulse(percent), 0)
        },
    )

    fun stop() = vibrator.cancel()

    private fun amplitude(percent: Int) = (percent * 255 / 100).coerceIn(1, 255)

    // Motors that only know on and off: a lower strength becomes shorter pulses. Pause first, then vibration.
    private fun pulse(percent: Int): LongArray {
        val on = (PULSE_MS * percent / 100).coerceIn(50, PULSE_MS)
        return longArrayOf(PULSE_MS - on, on)
    }

    private fun play(effect: VibrationEffect) {
        // Alarm usage so the vibration isn't dropped as background haptics.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
        }
    }

    private companion object {
        const val PULSE_MS = 500L
    }
}
