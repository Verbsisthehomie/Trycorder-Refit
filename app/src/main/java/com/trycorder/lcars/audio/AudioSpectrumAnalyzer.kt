package com.trycorder.lcars.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class SpectrumFrame(
    val rmsDbfs: Float,
    val estimatedDbSpl: Float,
    val dominantHz: Float,
    val musicalNote: String,
    val bands: List<Float>,
    val peakHoldBands: List<Float>,
    val oscilloscope: List<Float>
)

/**
 * Real-time microphone Audio FFT Spectral Analyzer & Relative dB SPL Meter.
 * Performs a 2048-point Hann-windowed Radix-2 Cooley-Tukey FFT at 44.1 kHz
 * (~21.5 Hz bin resolution) and maps energy into 48 logarithmic bands (40 Hz - 18 kHz).
 */
class AudioSpectrumAnalyzer(
    private val onFrame: (SpectrumFrame) -> Unit,
    private val onError: (String) -> Unit
) {
    private val sampleRate = 44100
    private val fftSize = 2048
    private val bandCount = 48
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private var captureJob: Job? = null

    @Volatile
    private var frozen: Boolean = false

    @Volatile
    private var gainBoostDb: Float = 0f

    private val peakHold = FloatArray(bandCount) { 0f }
    private val smoothBands = FloatArray(bandCount) { 0f }

    // Precompute Hann window & logarithmic band bin edges
    private val hannWindow = DoubleArray(fftSize) { i ->
        0.5 * (1.0 - cos(2.0 * PI * i / (fftSize - 1)))
    }

    private val bandStartBins = IntArray(bandCount)
    private val bandEndBins = IntArray(bandCount)

    init {
        val minFreq = 40.0
        val maxFreq = 18000.0
        val binHz = sampleRate.toDouble() / fftSize.toDouble()
        for (b in 0 until bandCount) {
            val f0 = minFreq * exp(ln(maxFreq / minFreq) * (b.toDouble() / bandCount))
            val f1 = minFreq * exp(ln(maxFreq / minFreq) * ((b + 1).toDouble() / bandCount))
            val start = (f0 / binHz).toInt().coerceIn(1, fftSize / 2 - 2)
            val end = (f1 / binHz).toInt().coerceIn(start, fftSize / 2 - 1)
            bandStartBins[b] = start
            bandEndBins[b] = end
        }
    }

    fun setFrozen(isFrozen: Boolean) {
        frozen = isFrozen
    }

    fun setGainBoostDb(db: Float) {
        gainBoostDb = db.coerceIn(-12f, 24f)
    }

    fun resetPeakHold() {
        peakHold.fill(0f)
    }

    @SuppressLint("MissingPermission")
    fun start() {
        if (captureJob?.isActive == true) return
        frozen = false
        captureJob = scope.launch {
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuf <= 0) {
                onError("AUDIO INPUT BUFFER UNAVAILABLE ON THIS DEVICE")
                return@launch
            }

            var recorder: AudioRecord? = null
            try {
                recorder = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    maxOf(minBuf * 2, fftSize * 2)
                )
                if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                    onError("MICROPHONE INITIALIZATION FAILED")
                    return@launch
                }
                recorder.startRecording()

                val pcm = ShortArray(fftSize)
                val real = DoubleArray(fftSize)
                val imag = DoubleArray(fftSize)
                val mag = DoubleArray(fftSize / 2)

                while (isActive) {
                    var readTotal = 0
                    while (readTotal < fftSize && isActive) {
                        val r = recorder.read(pcm, readTotal, fftSize - readTotal)
                        if (r <= 0) break
                        readTotal += r
                    }
                    if (readTotal < fftSize || frozen) continue

                    // RMS & Oscilloscope downsampling (96 samples)
                    var sumSq = 0.0
                    for (i in 0 until fftSize) {
                        val norm = pcm[i] / 32768.0
                        sumSq += norm * norm
                        real[i] = norm * hannWindow[i]
                        imag[i] = 0.0
                    }
                    val rms = sqrt(sumSq / fftSize).coerceAtLeast(1e-6)
                    val rmsDbfs = (20.0 * log10(rms)).toFloat().coerceIn(-96f, 0f)
                    // Calibrated relative SPL estimate (~94 dB SPL reference near 0 dBFS for MEMS mics)
                    val estSpl = (rmsDbfs + 104f + gainBoostDb * 0.25f).coerceIn(20f, 120f)

                    val osc = List(96) { idx ->
                        val src = (idx * fftSize) / 96
                        (pcm[src] / 32768f).coerceIn(-1f, 1f)
                    }

                    // In-place Radix-2 FFT
                    fftRadix2(real, imag)

                    var peakBin = 1
                    var peakMag = 0.0
                    val half = fftSize / 2
                    for (k in 1 until half) {
                        val m = sqrt(real[k] * real[k] + imag[k] * imag[k]) / (fftSize / 2.0)
                        mag[k] = m
                        if (k >= 2 && m > peakMag) {
                            peakMag = m
                            peakBin = k
                        }
                    }

                    // Parabolic interpolation around peak bin for crisp pitch estimation
                    val dominantHz = if (peakMag > 0.0008 && peakBin in 2 until (half - 1)) {
                        val y0 = mag[peakBin - 1]
                        val y1 = mag[peakBin]
                        val y2 = mag[peakBin + 1]
                        val denom = (y0 - 2.0 * y1 + y2)
                        val delta = if (kotlin.math.abs(denom) > 1e-12) 0.5 * (y0 - y2) / denom else 0.0
                        ((peakBin + delta.coerceIn(-0.5, 0.5)) * sampleRate / fftSize).toFloat()
                    } else {
                        0f
                    }

                    val note = if (dominantHz in 30f..8000f) frequencyToNote(dominantHz) else "--"

                    // Map into 48 log bands normalized to 0f..1f (-84 dBFS .. -6 dBFS + gainBoost)
                    val floorDb = -84f - gainBoostDb
                    val ceilDb = -6f - gainBoostDb * 0.35f
                    val spanDb = (ceilDb - floorDb).coerceAtLeast(30f)

                    val bandsOut = ArrayList<Float>(bandCount)
                    val peaksOut = ArrayList<Float>(bandCount)
                    for (b in 0 until bandCount) {
                        var maxBinVal = 1e-7
                        for (k in bandStartBins[b]..bandEndBins[b]) {
                            if (mag[k] > maxBinVal) maxBinVal = mag[k]
                        }
                        val db = (20.0 * log10(maxBinVal)).toFloat()
                        val rawNorm = ((db - floorDb) / spanDb).coerceIn(0f, 1f)
                        // Fast attack, smooth exponential decay
                        val smoothed = if (rawNorm > smoothBands[b]) {
                            smoothBands[b] * 0.25f + rawNorm * 0.75f
                        } else {
                            smoothBands[b] * 0.68f + rawNorm * 0.32f
                        }
                        smoothBands[b] = smoothed
                        if (smoothed >= peakHold[b]) {
                            peakHold[b] = smoothed
                        } else {
                            peakHold[b] = (peakHold[b] - 0.012f).coerceAtLeast(smoothed)
                        }
                        bandsOut.add(smoothed)
                        peaksOut.add(peakHold[b])
                    }

                    onFrame(
                        SpectrumFrame(
                            rmsDbfs = rmsDbfs,
                            estimatedDbSpl = estSpl,
                            dominantHz = dominantHz,
                            musicalNote = note,
                            bands = bandsOut,
                            peakHoldBands = peaksOut,
                            oscilloscope = osc
                        )
                    )
                }
            } catch (e: SecurityException) {
                onError("MICROPHONE PERMISSION REQUIRED FOR SPECTRAL ANALYZER")
            } catch (e: Throwable) {
                onError("SPECTRAL ANALYZER ERROR: ${e.message ?: "STOPPED"}")
            } finally {
                try {
                    recorder?.stop()
                } catch (_: Throwable) {
                }
                try {
                    recorder?.release()
                } catch (_: Throwable) {
                }
            }
        }
    }

    fun stop() {
        captureJob?.cancel()
        captureJob = null
    }

    fun release() {
        stop()
        scope.cancel()
    }

    private fun fftRadix2(real: DoubleArray, imag: DoubleArray) {
        val n = real.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = real[i]; real[i] = real[j]; real[j] = tr
                val ti = imag[i]; imag[i] = imag[j]; imag[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val ang = -2.0 * PI / len
            val wLenR = cos(ang)
            val wLenI = sin(ang)
            var i = 0
            while (i < n) {
                var wR = 1.0
                var wI = 0.0
                val halfLen = len shr 1
                for (k in 0 until halfLen) {
                    val uR = real[i + k]
                    val uI = imag[i + k]
                    val vR = real[i + k + halfLen] * wR - imag[i + k + halfLen] * wI
                    val vI = real[i + k + halfLen] * wI + imag[i + k + halfLen] * wR
                    real[i + k] = uR + vR
                    imag[i + k] = uI + vI
                    real[i + k + halfLen] = uR - vR
                    imag[i + k + halfLen] = uI - vI
                    val nextWR = wR * wLenR - wI * wLenI
                    wI = wR * wLenI + wI * wLenR
                    wR = nextWR
                }
                i += len
            }
            len = len shl 1
        }
    }

    private fun frequencyToNote(freqHz: Float): String {
        val noteNames = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
        val midiFloat = 69.0 + 12.0 * (ln(freqHz / 440.0) / ln(2.0))
        val midiNearest = midiFloat.roundToInt()
        val cents = ((midiFloat - midiNearest) * 100.0).roundToInt()
        val noteIdx = ((midiNearest % 12) + 12) % 12
        val octave = (midiNearest / 12) - 1
        val sign = if (cents >= 0) "+" else ""
        return "${noteNames[noteIdx]}$octave ${sign}${cents}¢"
    }
}
