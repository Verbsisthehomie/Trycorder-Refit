package com.trycorder.lcars.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.trycorder.lcars.model.SoundEffect
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sin

/**
 * Pure Android AudioTrack PCM synthesizer porting all 9 LCARS Web Audio sound effects
 * from client/src/services/audioService.ts.
 */
class LcarsAudioEngine {
    private val sampleRate = 44100
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    var enabled: Boolean = true

    fun play(effect: SoundEffect) {
        if (!enabled) return
        scope.launch {
            val pcm = synthesize(effect)
            playPcm(pcm)
        }
    }

    fun release() {
        scope.cancel()
    }

    private fun synthesize(effect: SoundEffect): ShortArray {
        return when (effect) {
            SoundEffect.BEEP -> generateSweep(
                durationSec = 0.10,
                startFreq = 800.0,
                endFreq = 800.0,
                gain = 0.30
            )
            SoundEffect.ALERT -> generateSegmented(
                durationSec = 0.32,
                gain = 0.30
            ) { t ->
                when {
                    t < 0.10 -> 1000.0
                    t < 0.20 -> 800.0
                    else -> 1000.0
                }
            }
            SoundEffect.PHASER -> generateSweep(
                durationSec = 0.50,
                startFreq = 150.0,
                endFreq = 420.0,
                gain = 0.22,
                harmonic = 0.35
            )
            SoundEffect.TRANSPORTER -> generateSegmented(
                durationSec = 0.60,
                gain = 0.25
            ) { t ->
                val base = if (t < 0.30) {
                    expRamp(400.0, 200.0, t / 0.30)
                } else {
                    expRamp(200.0, 600.0, (t - 0.30) / 0.30)
                }
                base + sin(2.0 * PI * 28.0 * t) * 45.0
            }
            SoundEffect.SHIELD -> generateSweep(
                durationSec = 0.22,
                startFreq = 600.0,
                endFreq = 800.0,
                gain = 0.22
            )
            SoundEffect.WARP -> generateSweep(
                durationSec = 0.90,
                startFreq = 100.0,
                endFreq = 800.0,
                gain = 0.18,
                harmonic = 0.25
            )
            SoundEffect.SCAN -> generateSweep(
                durationSec = 0.40,
                startFreq = 300.0,
                endFreq = 800.0,
                gain = 0.20
            )
            SoundEffect.ERROR -> generateSegmented(
                durationSec = 0.22,
                gain = 0.30
            ) { t ->
                if (t < 0.11) 200.0 else 100.0
            }
            SoundEffect.SUCCESS -> generateSegmented(
                durationSec = 0.22,
                gain = 0.22
            ) { t ->
                if (t < 0.11) 600.0 else 800.0
            }
        }
    }

    private fun expRamp(start: Double, end: Double, fraction: Double): Double {
        val f = fraction.coerceIn(0.0, 1.0)
        return start * exp(ln(end / start) * f)
    }

    private fun generateSweep(
        durationSec: Double,
        startFreq: Double,
        endFreq: Double,
        gain: Double,
        harmonic: Double = 0.0
    ): ShortArray {
        val numSamples = (sampleRate * durationSec).toInt().coerceAtLeast(1)
        val buffer = ShortArray(numSamples)
        var phase = 0.0
        for (i in 0 until numSamples) {
            val fraction = i.toDouble() / numSamples
            val freq = expRamp(startFreq, endFreq, fraction)
            phase += 2.0 * PI * freq / sampleRate
            val env = exp(-3.5 * fraction) * (1.0 - exp(-40.0 * fraction))
            val wave = sin(phase) + harmonic * sin(phase * 2.0)
            val sample = (wave * env * gain * Short.MAX_VALUE).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            buffer[i] = sample.toShort()
        }
        return buffer
    }

    private fun generateSegmented(
        durationSec: Double,
        gain: Double,
        freqAtTime: (Double) -> Double
    ): ShortArray {
        val numSamples = (sampleRate * durationSec).toInt().coerceAtLeast(1)
        val buffer = ShortArray(numSamples)
        var phase = 0.0
        for (i in 0 until numSamples) {
            val t = i.toDouble() / sampleRate
            val fraction = i.toDouble() / numSamples
            val freq = freqAtTime(t).coerceAtLeast(40.0)
            phase += 2.0 * PI * freq / sampleRate
            val env = exp(-2.8 * fraction) * (1.0 - exp(-45.0 * fraction))
            val sample = (sin(phase) * env * gain * Short.MAX_VALUE).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            buffer[i] = sample.toShort()
        }
        return buffer
    }

    private suspend fun playPcm(samples: ShortArray) {
        val byteSize = samples.size * 2
        var track: AudioTrack? = null
        try {
            val minBuffer = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            val bufferSize = maxOf(byteSize, minBuffer)
            track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(bufferSize)
                .build()

            track.write(samples, 0, samples.size)
            track.play()
            val durationMs = ((samples.size * 1000L) / sampleRate) + 40L
            delay(durationMs)
        } catch (_: Throwable) {
            // Gracefully ignore audio hardware unavailability on headless/restricted devices
        } finally {
            try {
                track?.stop()
                track?.release()
            } catch (_: Throwable) {
            }
        }
    }
}
