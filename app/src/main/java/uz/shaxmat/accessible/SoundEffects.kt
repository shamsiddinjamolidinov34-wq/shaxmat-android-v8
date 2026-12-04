package uz.shaxmat.accessible

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Clean 44.1 kHz Acoustic Sound Synthesizer (Zero harsh noise, zero clipping)
 * - playPiecesPour(): Gentle, natural wooden pieces settling on a board (6-8 clean taps)
 * - playWoodMove(): Warm, dry wooden chess piece "tok" (pitch-drop cavity + woody body)
 * - playWoodCapture(): Crisp double wooden "tok-tok" for captures
 * - playClockTick(): Car turn-signal relay ("povorotnik") crisp mechanical "shiq"
 */
object SoundEffects {
    private const val SAMPLE_RATE = 44100
    private var relayState = false

    private val pourSamples: ShortArray by lazy { generateGentlePiecesSettle() }
    private val moveSamples: ShortArray by lazy { generateCleanWoodTok(gain = 0.72, baseFreq = 165.0) }
    private val captureSamples: ShortArray by lazy { generateWoodCapture() }
    private val relayOnSamples: ShortArray by lazy { generateTurnSignalClick(isOn = true) }
    private val relayOffSamples: ShortArray by lazy { generateTurnSignalClick(isOn = false) }

    fun playPiecesPour() = playAsync(pourSamples)
    fun playWoodMove() = playAsync(moveSamples)
    fun playWoodCapture() = playAsync(captureSamples)

    fun playClockTick() {
        relayState = !relayState
        playAsync(if (relayState) relayOnSamples else relayOffSamples)
    }

    private fun playAsync(samples: ShortArray) {
        thread(isDaemon = true) {
            try {
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(SAMPLE_RATE)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(samples.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                track.write(samples, 0, samples.size)
                track.play()
                Thread.sleep((samples.size * 1000L / SAMPLE_RATE) + 45)
                track.stop()
                track.release()
            } catch (_: Exception) {
            }
        }
    }

    /**
     * Warm, dry wooden chess piece knock ("tok") without harsh static noise.
     * Real wood impact = fast pitch-drop fundamental + short woody overtone + smooth 1.5ms attack.
     */
    private fun generateCleanWoodTok(gain: Double, baseFreq: Double): ShortArray {
        val durationSec = 0.055
        val n = (SAMPLE_RATE * durationSec).toInt()
        val out = ShortArray(n)
        var phase1 = 0.0
        var phase2 = 0.0
        var phase3 = 0.0

        for (i in 0 until n) {
            val t = i.toDouble() / SAMPLE_RATE
            val attack = (t / 0.0012).coerceIn(0.0, 1.0)

            // Fast pitch drop in the first 12ms gives the unmistakable solid wood "tok"
            val f1 = baseFreq + 110.0 * exp(-t * 220.0)
            val f2 = f1 * 2.38
            val f3 = f1 * 4.15

            phase1 += 2.0 * PI * f1 / SAMPLE_RATE
            phase2 += 2.0 * PI * f2 / SAMPLE_RATE
            phase3 += 2.0 * PI * f3 / SAMPLE_RATE

            val body = sin(phase1) * exp(-t * 95.0) * 0.65
            val midWood = sin(phase2) * exp(-t * 175.0) * 0.28
            val tap = sin(phase3) * exp(-t * 360.0) * 0.16

            val sample = ((body + midWood + tap) * attack * gain).coerceIn(-0.95, 0.95)
            out[i] = (sample * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun generateWoodCapture(): ShortArray {
        val first = generateCleanWoodTok(gain = 0.75, baseFreq = 195.0)
        val second = generateCleanWoodTok(gain = 0.68, baseFreq = 150.0)
        val gap = (SAMPLE_RATE * 0.042).toInt()
        val out = ShortArray(gap + second.size)
        for (i in first.indices) {
            if (i < out.size) out[i] = first[i]
        }
        for (i in second.indices) {
            val idx = gap + i
            val mixed = (out[idx].toInt() + second[i].toInt()).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            out[idx] = mixed.toShort()
        }
        return out
    }

    /**
     * Car turn-signal relay ("povorotnik") crisp mechanical "shiq" click.
     * Very short (9ms), dry, zero electronic whistle, alternating relay-on / relay-off timbre.
     */
    private fun generateTurnSignalClick(isOn: Boolean): ShortArray {
        val n = (SAMPLE_RATE * 0.011).toInt()
        val out = ShortArray(n)
        val fHigh = if (isOn) 1550.0 else 1220.0
        val fLow = if (isOn) 440.0 else 360.0

        for (i in 0 until n) {
            val t = i.toDouble() / SAMPLE_RATE
            val attack = (t / 0.0004).coerceIn(0.0, 1.0)
            val snap = sin(2.0 * PI * fHigh * t) * exp(-t * 780.0) * 0.60
            val housing = sin(2.0 * PI * fLow * t) * exp(-t * 480.0) * 0.45
            val sample = ((snap + housing) * attack * 0.42).coerceIn(-0.9, 0.9)
            out[i] = (sample * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    /**
     * Gentle, pleasant sound of 7 wooden chess pieces placed onto the board (never harsh or loud).
     */
    private fun generateGentlePiecesSettle(): ShortArray {
        val totalSamples = (SAMPLE_RATE * 0.85).toInt()
        val mix = DoubleArray(totalSamples)
        val timings = doubleArrayOf(0.02, 0.12, 0.21, 0.31, 0.42, 0.55, 0.70)
        val freqs = doubleArrayOf(155.0, 185.0, 145.0, 200.0, 165.0, 175.0, 150.0)
        val gains = doubleArrayOf(0.55, 0.50, 0.52, 0.46, 0.44, 0.40, 0.36)

        for (k in timings.indices) {
            val startIdx = (timings[k] * SAMPLE_RATE).toInt()
            val tap = generateCleanWoodTok(gains[k], freqs[k])
            for (i in tap.indices) {
                val idx = startIdx + i
                if (idx < totalSamples) {
                    mix[idx] += tap[i].toDouble() / Short.MAX_VALUE
                }
            }
        }

        val out = ShortArray(totalSamples)
        for (i in 0 until totalSamples) {
            out[i] = (mix[i].coerceIn(-0.85, 0.85) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }
}
