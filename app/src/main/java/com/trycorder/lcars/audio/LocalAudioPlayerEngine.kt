package com.trycorder.lcars.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.net.Uri
import android.provider.OpenableColumns
import com.trycorder.lcars.model.AudioRepeatMode
import com.trycorder.lcars.model.AudioTrackItem
import com.trycorder.lcars.model.EqBandState
import com.trycorder.lcars.model.EqPreset
import com.trycorder.lcars.model.LocalAudioState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Poweramp-inspired local Android audio player & DSP engine.
 * Supports multi-track queue, zero-permission SAF audio loading, 5-band Equalizer,
 * Bass Boost, Stereo Virtualizer, Preamp Loudness Enhancer, and Tempo/Speed control.
 */
class LocalAudioPlayerEngine(
    private val context: Context,
    private val onStatusEvent: (String) -> Unit
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(LocalAudioState())
    val state: StateFlow<LocalAudioState> = _state.asStateFlow()

    private var mediaPlayer: MediaPlayer? = null
    private var equalizer: Equalizer? = null
    private var bassBoostEffect: BassBoost? = null
    private var virtualizerEffect: Virtualizer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var progressJob: Job? = null

    fun addTracks(uris: List<Uri>) {
        if (uris.isEmpty()) return
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                uris.mapNotNull { uri -> extractTrackMetadata(uri) }
            }
            if (loaded.isEmpty()) {
                onStatusEvent("UNABLE TO READ AUDIO TRACK METADATA")
                return@launch
            }
            val wasEmpty = _state.value.queue.isEmpty()
            val startIdx = _state.value.queue.size
            _state.update { s ->
                s.copy(queue = s.queue + loaded)
            }
            onStatusEvent("LOADED ${loaded.size} LOCAL AUDIO TRACK${if (loaded.size > 1) "S" else ""}")
            if (wasEmpty) {
                playTrackAt(startIdx)
            }
        }
    }

    private fun extractTrackMetadata(uri: Uri): AudioTrackItem? {
        return try {
            var displayName = "UNKNOWN TRACK"
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        displayName = cursor.getString(idx) ?: displayName
                    }
                }
            }
            val fallbackTitle = displayName.substringBeforeLast('.')

            val retriever = MediaMetadataRetriever()
            var title = fallbackTitle
            var artist = "LOCAL LIBRARY"
            var album = "DEVICE STORAGE"
            var durationMs = 0L
            var bitrateKbps: Int? = null
            var mime = ""

            try {
                retriever.setDataSource(context, uri)
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                    ?.takeIf { it.isNotBlank() }?.let { title = it }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                    ?.takeIf { it.isNotBlank() }?.let { artist = it }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                    ?.takeIf { it.isNotBlank() }?.let { album = it }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()?.let { durationMs = it }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                    ?.toIntOrNull()?.let { bitrateKbps = it / 1000 }
                mime = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE).orEmpty()
            } catch (_: Throwable) {
            } finally {
                try {
                    retriever.release()
                } catch (_: Throwable) {
                }
            }

            val ext = displayName.substringAfterLast('.', "").uppercase()
                .ifBlank { mime.substringAfter('/', "AUDIO").uppercase() }
            val fmt = if (bitrateKbps != null && bitrateKbps!! > 0) {
                "$ext • ${bitrateKbps} KBPS"
            } else {
                ext
            }

            AudioTrackItem(
                uriString = uri.toString(),
                title = title,
                artist = artist,
                album = album,
                durationMs = durationMs,
                formatInfo = fmt
            )
        } catch (_: Throwable) {
            null
        }
    }

    fun playTrackAt(index: Int) {
        val queue = _state.value.queue
        if (index !in queue.indices) return
        val track = queue[index]

        releasePlayerOnly()

        try {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                setDataSource(context, Uri.parse(track.uriString))
                setOnPreparedListener { player ->
                    val actualDuration = player.duration.toLong().coerceAtLeast(track.durationMs)
                    _state.update { s ->
                        s.copy(
                            currentIndex = index,
                            durationMs = actualDuration,
                            positionMs = 0L,
                            isPlaying = true
                        )
                    }
                    attachAudioEffects(player.audioSessionId)
                    applyPlaybackSpeed(player, _state.value.playbackSpeed)
                    player.start()
                    startProgressTicker()
                }
                setOnCompletionListener {
                    handleTrackCompleted()
                }
                setOnErrorListener { _, _, _ ->
                    _state.update { it.copy(isPlaying = false) }
                    onStatusEvent("AUDIO DECODER ERROR ON ${track.title.uppercase()}")
                    true
                }
                prepareAsync()
            }
            mediaPlayer = mp
            _state.update { it.copy(currentIndex = index, positionMs = 0L, durationMs = track.durationMs) }
        } catch (_: Throwable) {
            _state.update { it.copy(isPlaying = false) }
            onStatusEvent("UNABLE TO PLAY ${track.title.uppercase()}")
        }
    }

    fun togglePlayPause() {
        val mp = mediaPlayer
        val s = _state.value
        if (s.queue.isEmpty()) return

        if (mp == null) {
            playTrackAt(if (s.currentIndex in s.queue.indices) s.currentIndex else 0)
            return
        }

        try {
            if (mp.isPlaying) {
                mp.pause()
                _state.update { it.copy(isPlaying = false) }
            } else {
                applyPlaybackSpeed(mp, s.playbackSpeed)
                mp.start()
                _state.update { it.copy(isPlaying = true) }
                startProgressTicker()
            }
        } catch (_: Throwable) {
            playTrackAt(s.currentIndex.coerceAtLeast(0))
        }
    }

    fun nextTrack() {
        val s = _state.value
        if (s.queue.isEmpty()) return
        val nextIdx = if (s.shuffleEnabled && s.queue.size > 1) {
            val candidates = s.queue.indices.filter { it != s.currentIndex }
            candidates[Random.nextInt(candidates.size)]
        } else {
            (s.currentIndex + 1) % s.queue.size
        }
        playTrackAt(nextIdx)
    }

    fun previousTrack() {
        val s = _state.value
        if (s.queue.isEmpty()) return
        if (s.positionMs > 3000L && mediaPlayer != null) {
            seekTo(0L)
            return
        }
        val prevIdx = if (s.currentIndex <= 0) s.queue.lastIndex else s.currentIndex - 1
        playTrackAt(prevIdx)
    }

    fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceIn(0L, _state.value.durationMs.coerceAtLeast(1L))
        try {
            mediaPlayer?.seekTo(clamped.toInt())
        } catch (_: Throwable) {
        }
        _state.update { it.copy(positionMs = clamped) }
    }

    fun toggleShuffle() {
        _state.update { it.copy(shuffleEnabled = !it.shuffleEnabled) }
    }

    fun cycleRepeatMode() {
        _state.update { s ->
            val next = when (s.repeatMode) {
                AudioRepeatMode.OFF -> AudioRepeatMode.ALL
                AudioRepeatMode.ALL -> AudioRepeatMode.ONE
                AudioRepeatMode.ONE -> AudioRepeatMode.OFF
            }
            s.copy(repeatMode = next)
        }
    }

    fun removeTrack(index: Int) {
        val s = _state.value
        if (index !in s.queue.indices) return
        val newQueue = s.queue.toMutableList().apply { removeAt(index) }
        if (newQueue.isEmpty()) {
            clearQueue()
            return
        }
        when {
            index == s.currentIndex -> {
                val nextIdx = index.coerceAtMost(newQueue.lastIndex)
                _state.update { it.copy(queue = newQueue, currentIndex = nextIdx) }
                if (s.isPlaying) playTrackAt(nextIdx) else releasePlayerOnly()
            }
            index < s.currentIndex -> {
                _state.update { it.copy(queue = newQueue, currentIndex = s.currentIndex - 1) }
            }
            else -> {
                _state.update { it.copy(queue = newQueue) }
            }
        }
    }

    fun clearQueue() {
        releasePlayerOnly()
        _state.update {
            it.copy(
                queue = emptyList(),
                currentIndex = -1,
                isPlaying = false,
                positionMs = 0L,
                durationMs = 0L
            )
        }
    }

    // ---- Poweramp-Style DSP Controls ----

    fun toggleEqEnabled() {
        val next = !_state.value.eqEnabled
        _state.update { it.copy(eqEnabled = next) }
        try {
            equalizer?.enabled = next
        } catch (_: Throwable) {
        }
    }

    fun applyPreset(preset: EqPreset) {
        val currentBands = _state.value.eqBands
        val updatedBands = currentBands.mapIndexed { idx, band ->
            val factor = preset.bandFactors.getOrElse(idx) { preset.bandFactors.lastOrNull() ?: 0f }
            val targetDb = (factor * band.maxDb).coerceIn(band.minDb, band.maxDb)
            band.copy(levelDb = targetDb)
        }
        _state.update {
            it.copy(
                eqEnabled = true,
                activePreset = preset,
                eqBands = updatedBands
            )
        }
        applyAllEqBandsToDsp()
    }

    fun setEqBandLevel(bandIndex: Int, levelDb: Float) {
        _state.update { s ->
            val updated = s.eqBands.map { band ->
                if (band.index == bandIndex) {
                    band.copy(levelDb = levelDb.coerceIn(band.minDb, band.maxDb))
                } else {
                    band
                }
            }
            s.copy(eqEnabled = true, activePreset = null, eqBands = updated)
        }
        try {
            equalizer?.let { eq ->
                eq.enabled = true
                if (bandIndex < eq.numberOfBands) {
                    val mb = (levelDb * 100f).roundToInt()
                        .coerceIn(eq.bandLevelRange[0].toInt(), eq.bandLevelRange[1].toInt())
                        .toShort()
                    eq.setBandLevel(bandIndex.toShort(), mb)
                }
            }
        } catch (_: Throwable) {
        }
    }

    fun setBassBoost(amount: Float) {
        val clamped = amount.coerceIn(0f, 1f)
        _state.update { it.copy(bassBoost = clamped) }
        try {
            bassBoostEffect?.let { bb ->
                bb.enabled = clamped > 0.01f
                if (bb.strengthSupported) {
                    bb.setStrength((clamped * 1000f).roundToInt().toShort())
                }
            }
        } catch (_: Throwable) {
        }
    }

    fun setVirtualizer(amount: Float) {
        val clamped = amount.coerceIn(0f, 1f)
        _state.update { it.copy(virtualizer = clamped) }
        try {
            virtualizerEffect?.let { virt ->
                virt.enabled = clamped > 0.01f
                if (virt.strengthSupported) {
                    virt.setStrength((clamped * 1000f).roundToInt().toShort())
                }
            }
        } catch (_: Throwable) {
        }
    }

    fun setPreampDb(db: Float) {
        val clamped = db.coerceIn(0f, 12f)
        _state.update { it.copy(preampDb = clamped) }
        try {
            loudnessEnhancer?.let { le ->
                le.enabled = clamped > 0.1f
                le.setTargetGain((clamped * 100f).roundToInt())
            }
        } catch (_: Throwable) {
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        _state.update { it.copy(playbackSpeed = clamped) }
        mediaPlayer?.let { mp ->
            if (mp.isPlaying) {
                applyPlaybackSpeed(mp, clamped)
            }
        }
    }

    private fun applyPlaybackSpeed(player: MediaPlayer, speed: Float) {
        try {
            val params = player.playbackParams
            params.speed = speed
            player.playbackParams = params
        } catch (_: Throwable) {
        }
    }

    private fun handleTrackCompleted() {
        val s = _state.value
        when (s.repeatMode) {
            AudioRepeatMode.ONE -> playTrackAt(s.currentIndex)
            AudioRepeatMode.ALL -> nextTrack()
            AudioRepeatMode.OFF -> {
                if (s.shuffleEnabled || s.currentIndex < s.queue.lastIndex) {
                    nextTrack()
                } else {
                    _state.update { it.copy(isPlaying = false, positionMs = it.durationMs) }
                }
            }
        }
    }

    private fun attachAudioEffects(sessionId: Int) {
        releaseEffectsOnly()
        try {
            val eq = Equalizer(0, sessionId)
            val bandsCount = eq.numberOfBands.toInt().coerceAtMost(8)
            val minDb = eq.bandLevelRange[0] / 100f
            val maxDb = eq.bandLevelRange[1] / 100f
            val existingBands = _state.value.eqBands

            val syncedBands = (0 until bandsCount).map { idx ->
                val centerHz = eq.getCenterFreq(idx.toShort()) / 1000
                val label = if (centerHz >= 1000) {
                    String.format(java.util.Locale.US, "%.1fk", centerHz / 1000f)
                } else {
                    "${centerHz}Hz"
                }
                val prevLevel = existingBands.getOrNull(idx)?.levelDb ?: 0f
                EqBandState(
                    index = idx,
                    label = label,
                    centerFreqHz = centerHz,
                    levelDb = prevLevel.coerceIn(minDb, maxDb),
                    minDb = minDb,
                    maxDb = maxDb
                )
            }
            equalizer = eq
            _state.update { it.copy(eqBands = syncedBands) }
            applyAllEqBandsToDsp()
        } catch (_: Throwable) {
        }

        try {
            bassBoostEffect = BassBoost(0, sessionId).apply {
                val strength = (_state.value.bassBoost * 1000f).roundToInt().toShort()
                enabled = strength > 10
                if (strengthSupported) setStrength(strength)
            }
        } catch (_: Throwable) {
        }

        try {
            virtualizerEffect = Virtualizer(0, sessionId).apply {
                val strength = (_state.value.virtualizer * 1000f).roundToInt().toShort()
                enabled = strength > 10
                if (strengthSupported) setStrength(strength)
            }
        } catch (_: Throwable) {
        }

        try {
            loudnessEnhancer = LoudnessEnhancer(sessionId).apply {
                val gainMb = (_state.value.preampDb * 100f).roundToInt()
                enabled = gainMb > 10
                setTargetGain(gainMb)
            }
        } catch (_: Throwable) {
        }
    }

    private fun applyAllEqBandsToDsp() {
        try {
            val eq = equalizer ?: return
            val s = _state.value
            eq.enabled = s.eqEnabled
            s.eqBands.forEach { band ->
                if (band.index < eq.numberOfBands) {
                    val mb = (band.levelDb * 100f).roundToInt()
                        .coerceIn(eq.bandLevelRange[0].toInt(), eq.bandLevelRange[1].toInt())
                        .toShort()
                    eq.setBandLevel(band.index.toShort(), mb)
                }
            }
        } catch (_: Throwable) {
        }
    }

    private fun startProgressTicker() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                val mp = mediaPlayer
                if (mp != null) {
                    try {
                        if (mp.isPlaying) {
                            _state.update {
                                it.copy(
                                    positionMs = mp.currentPosition.toLong().coerceAtLeast(0L),
                                    durationMs = mp.duration.toLong().coerceAtLeast(it.durationMs)
                                )
                            }
                        }
                    } catch (_: Throwable) {
                    }
                }
                delay(250L)
            }
        }
    }

    private fun releaseEffectsOnly() {
        try { equalizer?.release() } catch (_: Throwable) {}
        try { bassBoostEffect?.release() } catch (_: Throwable) {}
        try { virtualizerEffect?.release() } catch (_: Throwable) {}
        try { loudnessEnhancer?.release() } catch (_: Throwable) {}
        equalizer = null
        bassBoostEffect = null
        virtualizerEffect = null
        loudnessEnhancer = null
    }

    private fun releasePlayerOnly() {
        progressJob?.cancel()
        releaseEffectsOnly()
        try {
            mediaPlayer?.stop()
            mediaPlayer?.reset()
            mediaPlayer?.release()
        } catch (_: Throwable) {
        }
        mediaPlayer = null
    }

    fun release() {
        releasePlayerOnly()
        scope.cancel()
    }
}
