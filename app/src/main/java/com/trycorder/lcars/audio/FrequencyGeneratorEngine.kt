package com.trycorder.lcars.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.trycorder.lcars.model.WaveformType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sin

/**
 * Phase-continuous real-time PCM Frequency Generator (20 Hz - 20,000 Hz)
 * supporting SINE, SQUARE, TRIANGLE, SAWTOOTH waveforms and logarithmic frequency sweeps.
 */
class FrequencyGeneratorEngine(
    private val onSweepTick: (currentHz: Float, progress: Float, finished: Boolean) -> Unit
) {
    private val sampleRate = 44100
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var targetFrequencyHz: Float = 440f

    @Volatile
    private var targetAmplitude: Float = 0.65f

    @Volatile
    private var waveform: WaveformType = WaveformType.SINE

    @Volatile
    private var sweepActive: Boolean = false

    @Volatile
    private var sweepStartHz: Float = 200f

    @Volatile
    private var sweepEndHz: Float = 2000f

    @Volatile
    private var sweepDurationSec: Int = 8

    @Volatile
    private var sweepElapsedSamples: Long = 0L

    private var playbackJob: Job? = null

    fun setFrequency(hz: Float) {
        targetFrequencyHz = hz.coerceIn(20f, 20000f)
    }

    fun setAmplitude(amp: Float) {
        targetAmplitude = amp.coerceIn(0f, 1f)
    }

    fun setWaveform(type: WaveformType) {
        waveform = type
    }

    fun start() {
        if (playbackJob?.isActive == true) return
        sweepActive = false
        launchAudioLoop()
    }

    fun startSweep(startHz: Float, endHz: Float, durationSec: Int) {
        sweepStartHz = startHz.coerceIn(20f, 20000f)
        sweepEndHz = endHz.coerceIn(20f, 20000f)
        sweepDurationSec = durationSec.coerceIn(2, 30)
        sweepElapsedSamples = 0L
        sweepActive = true
        if (playbackJob?.isActive != true) {
            launchAudioLoop()
        }
    }

    fun stop() {
        sweepActive = false
        playbackJob?.cancel()
        playbackJob = null
    }

    fun release() {
        stop()
        scope.cancel()
    }

    private fun launchAudioLoop() {
        playbackJob?.cancel()
        playbackJob = scope.launch {
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(2048)

            var track: AudioTrack? = null
            try {
                track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .setBufferSizeInBytes(minBuf * 2)
                    .build()

                track.play()

                val chunkSamples = 1024
                val pcm = ShortArray(chunkSamples)
                var phase = 0.0
                var smoothFreq = targetFrequencyHz.toDouble()
                var smoothAmp = targetAmplitude.toDouble()
                var uiCounter = 0

                while (isActive) {
                    val isSw = sweepActive
                    val totalSweepSamples = (sweepDurationSec.toLong() * sampleRate).coerceAtLeast(1L)

                    for (i in 0 until chunkSamples) {
                        val desiredFreq = if (isSw) {
                            val frac = (sweepElapsedSamples.toDouble() / totalSweepSamples).coerceIn(0.0, 1.0)
                            sweepElapsedSamples++
                            val s0 = sweepStartHz.toDouble().coerceAtLeast(20.0)
                            val s1 = sweepEndHz.toDouble().coerceAtLeast(20.0)
                            s0 * exp(ln(s1 / s0) * frac)
                        } else {
                            targetFrequencyHz.toDouble()
                        }

                        // Smooth interpolation prevents clicks/pops when dragging frequency or gain
                        smoothFreq += (desiredFreq - smoothFreq) * 0.015
                        smoothAmp += (targetAmplitude.toDouble() - smoothAmp) * 0.015

                        phase += (2.0 * PI * smoothFreq) / sampleRate
                        if (phase >= 2.0 * PI) phase -= 2.0 * PI

                        val normPhase = phase / (2.0 * PI) // 0.0..1.0
                        val sampleDouble = when (waveform) {
                            WaveformType.SINE -> sin(phase)
                            WaveformType.SQUARE -> if (normPhase < 0.5) 0.85 else -0.85
                            WaveformType.TRIANGLE -> 1.0 - 4.0 * abs(normPhase - 0.5)
                            WaveformType.SAWTOOTH -> 2.0 * normPhase - 1.0
                        }

                        val scaled = (sampleDouble * smoothAmp * 0.75 * Short.MAX_VALUE)
                            .toInt()
                            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        pcm[i] = scaled.toShort()
                    }

                    track.write(pcm, 0, pcm.size)

                    if (isSw) {
                        uiCounter++
                        val progress = (sweepElapsedSamples.toFloat() / totalSweepSamples.toFloat()).coerceIn(0f, 1f)
                        val done = sweepElapsedSamples >= totalSweepSamples
                        if (done || uiCounter % 3 == 0) {
                            targetFrequencyHz = smoothFreq.toFloat()
                            onSweepTick(smoothFreq.toFloat(), progress, done)
                        }
                        if (done) {
                            sweepActive = false
                        }
                    }
                }
            } catch (_: Throwable) {
            } finally {
                try {
                    track?.pause()
                    track?.flush()
                    track?.stop()
                    track?.release()
                } catch (_: Throwable) {
                }
            }
        }
    }
}
