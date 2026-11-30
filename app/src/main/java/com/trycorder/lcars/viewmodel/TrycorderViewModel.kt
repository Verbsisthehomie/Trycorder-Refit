package com.trycorder.lcars.viewmodel

import android.app.Application
import android.net.Uri
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.trycorder.lcars.audio.LcarsAudioEngine
import com.trycorder.lcars.audio.LocalAudioPlayerEngine
import com.trycorder.lcars.model.AlertLevel
import com.trycorder.lcars.model.CommMessage
import com.trycorder.lcars.model.EqPreset
import com.trycorder.lcars.model.RadarContact
import com.trycorder.lcars.model.ServerNode
import com.trycorder.lcars.model.ServerStatus
import com.trycorder.lcars.model.ShieldSector
import com.trycorder.lcars.model.SoundEffect
import com.trycorder.lcars.model.SystemLogEntry
import com.trycorder.lcars.model.TrycorderModule
import com.trycorder.lcars.model.TrycorderUiState
import com.trycorder.lcars.model.VoiceCommand
import com.trycorder.lcars.model.VoiceCommandResult
import com.trycorder.lcars.network.LanCommService
import com.trycorder.lcars.network.LanIncomingMessage
import com.trycorder.lcars.sensors.DeviceSensorRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class TrycorderViewModel(application: Application) : AndroidViewModel(application) {

    private val audioEngine = LcarsAudioEngine()
    private val sensorRepository = DeviceSensorRepository(application.applicationContext)

    private val localAudioPlayer = LocalAudioPlayerEngine(
        context = application.applicationContext,
        onStatusEvent = { msg ->
            showBanner(msg)
            appendLog("AUDIO", msg)
        }
    )

    private val lanCommService = LanCommService(
        context = application.applicationContext,
        onPeersChanged = { peers ->
            _uiState.update { it.copy(lanPeers = peers) }
        },
        onMessageReceived = { incoming ->
            handleIncomingLanMessage(incoming)
        },
        onLocalIpResolved = { ip ->
            _uiState.update { it.copy(localIpAddress = ip) }
        }
    )

    private val defaultCallsign: String = buildString {
        val model = (Build.MODEL ?: "UNIT")
            .uppercase(Locale.US)
            .replace(Regex("[^A-Z0-9]"), "")
            .take(6)
            .ifBlank { "UNIT" }
        append("TC-$model-${lanCommService.deviceId.take(2).uppercase(Locale.US)}")
    }

    private val _uiState = MutableStateFlow(
        TrycorderUiState(lanCallsign = defaultCallsign)
    )
    val uiState: StateFlow<TrycorderUiState> = _uiState.asStateFlow()

    private var sensorJob: Job? = null
    private var recordJob: Job? = null
    private var transportJob: Job? = null

    init {
        startSensorStream()
        startStardateClock()
        observeLocalAudioState()
        lanCommService.updateIdentity(defaultCallsign, _uiState.value.commFrequency)
        lanCommService.start()
    }

    private fun currentTimeString(): String =
        SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())

    private fun currentDateTimeString(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())

    private fun observeLocalAudioState() {
        viewModelScope.launch {
            localAudioPlayer.state.collect { audio ->
                _uiState.update { it.copy(audioState = audio) }
            }
        }
    }

    private fun startStardateClock() {
        viewModelScope.launch {
            while (isActive) {
                val baseStardate = 78234.5 + ((System.currentTimeMillis() / 60000L) % 10000L) * 0.01
                _uiState.update {
                    it.copy(stardate = String.format(Locale.US, "%.1f", baseStardate))
                }
                delay(15_000L)
            }
        }
    }

    private fun startSensorStream() {
        sensorJob?.cancel()
        sensorJob = viewModelScope.launch {
            launch {
                sensorRepository.observeSensors().collect { hw ->
                    if (!_uiState.value.isScanning) return@collect
                    _uiState.update { state ->
                        val prev = state.sensors
                        state.copy(
                            sensors = prev.copy(
                                temperature = if (hw.tempLive) hw.temperature else prev.temperature,
                                pressure = if (hw.pressureLive) hw.pressure else prev.pressure,
                                light = if (hw.lightLive) hw.light else prev.light,
                                magnetic = if (hw.magneticLive) hw.magnetic else prev.magnetic,
                                gravity = if (hw.gravityLive) hw.gravity else prev.gravity,
                                orientation = if (hw.orientationLive) hw.orientation else prev.orientation,
                                tempLive = hw.tempLive,
                                pressureLive = hw.pressureLive,
                                lightLive = hw.lightLive,
                                magneticLive = hw.magneticLive,
                                gravityLive = hw.gravityLive,
                                orientationLive = hw.orientationLive
                            )
                        )
                    }
                }
            }

            var tick = 0
            while (isActive) {
                delay(1000L)
                if (_uiState.value.isScanning) {
                    tick++
                    _uiState.update { state ->
                        val s = state.sensors
                        state.copy(
                            sensors = s.copy(
                                temperature = if (s.tempLive) s.temperature else (22.4f + sin(tick * 0.25f) * 0.6f),
                                pressure = if (s.pressureLive) s.pressure else (101.32f + cos(tick * 0.2f) * 0.14f),
                                light = if (s.lightLive) s.light else (460f + sin(tick * 0.35f) * 32f).coerceAtLeast(10f),
                                magnetic = if (s.magneticLive) s.magnetic else (45.2f + cos(tick * 0.3f) * 2.1f),
                                gravity = if (s.gravityLive) s.gravity else (9.81f + sin(tick * 0.15f) * 0.04f)
                            )
                        )
                    }
                }
            }
        }
    }

    private fun appendLog(category: String, message: String) {
        val entry = SystemLogEntry(
            id = "${System.currentTimeMillis()}-${Random.nextInt(1000, 9999)}",
            timestamp = currentTimeString(),
            category = category,
            message = message
        )
        _uiState.update { state ->
            state.copy(systemLogs = (listOf(entry) + state.systemLogs).take(60))
        }
    }

    private fun showBanner(message: String) {
        _uiState.update { it.copy(statusBanner = message) }
        viewModelScope.launch {
            delay(3200L)
            _uiState.update { state ->
                if (state.statusBanner == message) state.copy(statusBanner = null) else state
            }
        }
    }

    fun playSound(effect: SoundEffect) {
        audioEngine.play(effect)
    }

    fun selectModule(module: TrycorderModule) {
        audioEngine.play(SoundEffect.BEEP)
        _uiState.update { it.copy(currentModule = module) }
    }

    fun toggleSound() {
        val next = !_uiState.value.soundEnabled
        audioEngine.enabled = next
        _uiState.update { it.copy(soundEnabled = next) }
        if (next) {
            audioEngine.play(SoundEffect.SUCCESS)
        }
        appendLog("SYSTEM", if (next) "AUDIO SYNTHESIS ENABLED" else "AUDIO SYNTHESIS MUTED")
    }

    fun startScan() {
        if (!_uiState.value.isScanning) {
            _uiState.update { it.copy(isScanning = true) }
            audioEngine.play(SoundEffect.SCAN)
            appendLog("SENSORS", "ACTIVE ENVIRONMENTAL SCANNING ENGAGED")
            showBanner("SCANNER ARRAY ENGAGED")
        } else {
            audioEngine.play(SoundEffect.SCAN)
            showBanner("SENSOR SWEEP COMPLETE")
        }
    }

    fun stopScan() {
        if (_uiState.value.isScanning) {
            _uiState.update { it.copy(isScanning = false) }
            audioEngine.play(SoundEffect.BEEP)
            appendLog("SENSORS", "ENVIRONMENTAL SCANNER STANDBY")
            showBanner("SCANNER ARRAY STANDBY")
        }
    }

    fun toggleSetupDialog(show: Boolean) {
        audioEngine.play(SoundEffect.BEEP)
        _uiState.update { it.copy(showSetupDialog = show) }
    }

    fun setAlertLevel(level: AlertLevel) {
        _uiState.update { it.copy(alertLevel = level) }
        when (level) {
            AlertLevel.NORMAL -> audioEngine.play(SoundEffect.SUCCESS)
            AlertLevel.YELLOW -> audioEngine.play(SoundEffect.ALERT)
            AlertLevel.RED -> audioEngine.play(SoundEffect.ALERT)
        }
        appendLog("SYSTEM", "ALERT CONDITION SET: ${level.label}")
        showBanner(level.label)
    }

    fun captureTelemetrySnapshot() {
        val s = _uiState.value.sensors
        audioEngine.play(SoundEffect.SUCCESS)
        val summary = String.format(
            Locale.US,
            "SNAP: %.1f°C | %.1f kPa | %.0f lux | %.1f μT | α%.0f°",
            s.temperature, s.pressure, s.light, s.magnetic, s.orientation.alpha
        )
        appendLog("SNAPSHOT", summary)
        showBanner("TELEMETRY SNAPSHOT LOGGED")
    }

    fun toggleRecording() {
        val next = !_uiState.value.isRecording
        _uiState.update { it.copy(isRecording = next) }
        if (next) {
            audioEngine.play(SoundEffect.SCAN)
            appendLog("RECORDER", "CONTINUOUS TELEMETRY LOGGING STARTED")
            showBanner("TELEMETRY RECORDING ACTIVE")
            recordJob?.cancel()
            recordJob = viewModelScope.launch {
                while (isActive && _uiState.value.isRecording) {
                    delay(5000L)
                    if (_uiState.value.isRecording) {
                        val s = _uiState.value.sensors
                        appendLog(
                            "REC",
                            String.format(
                                Locale.US,
                                "T:%.1f°C P:%.1fkPa L:%.0flux M:%.1fμT",
                                s.temperature, s.pressure, s.light, s.magnetic
                            )
                        )
                    }
                }
            }
        } else {
            recordJob?.cancel()
            audioEngine.play(SoundEffect.BEEP)
            appendLog("RECORDER", "CONTINUOUS TELEMETRY LOGGING STOPPED")
            showBanner("RECORDING STOPPED")
        }
    }

    fun setVoiceListening(listening: Boolean) {
        _uiState.update { it.copy(isVoiceListening = listening) }
        if (listening) {
            audioEngine.play(SoundEffect.BEEP)
        }
    }

    fun onVoiceError(message: String) {
        audioEngine.play(SoundEffect.ERROR)
        showBanner(message)
        appendLog("VOICE", message)
    }

    fun handleVoiceCommand(result: VoiceCommandResult) {
        _uiState.update { it.copy(lastVoiceTranscript = result.transcript) }
        appendLog("VOICE", "\"${result.transcript.uppercase(Locale.US)}\" -> ${result.command.name}")

        when (result.command) {
            VoiceCommand.FIRE -> {
                selectModule(TrycorderModule.FIRE)
                firePhasers()
            }
            VoiceCommand.BEAM -> {
                selectModule(TrycorderModule.TRANSP)
                energizeTransporter()
            }
            VoiceCommand.SHIELDS -> {
                selectModule(TrycorderModule.SHIELD)
                toggleShields()
            }
            VoiceCommand.WARP -> {
                selectModule(TrycorderModule.MOTOR)
                setWarpFactor(5.0f)
                engageWarp()
            }
            VoiceCommand.SCAN -> {
                selectModule(TrycorderModule.SENSORS)
                startScan()
            }
            VoiceCommand.HAIL -> {
                selectModule(TrycorderModule.COMM)
                sendLanHail()
            }
            VoiceCommand.YELLOW_ALERT -> setAlertLevel(AlertLevel.YELLOW)
            VoiceCommand.RED_ALERT -> setAlertLevel(AlertLevel.RED)
            VoiceCommand.CLOAK -> {
                val nextCloak = !_uiState.value.cloaked
                _uiState.update { it.copy(cloaked = nextCloak) }
                audioEngine.play(SoundEffect.SHIELD)
                showBanner(if (nextCloak) "CLOAKING DEVICE ENGAGED" else "CLOAKING DEVICE DISENGAGED")
                appendLog("TACTICAL", if (nextCloak) "CLOAK ENGAGED" else "CLOAK DISENGAGED")
            }
            VoiceCommand.UNKNOWN -> {
                audioEngine.play(SoundEffect.ERROR)
                showBanner("UNRECOGNIZED: ${result.transcript.uppercase(Locale.US)}")
            }
        }
    }

    // ---- COMM + SAME-WI-FI LAN MODULE ----
    fun updateCommFrequency(freq: Float) {
        val clamped = freq.coerceIn(100f, 300f)
        _uiState.update { it.copy(commFrequency = clamped) }
        lanCommService.updateIdentity(_uiState.value.lanCallsign, clamped)
    }

    fun updateLanCallsign(callsign: String) {
        val cleaned = callsign.uppercase(Locale.US).take(16)
        _uiState.update { it.copy(lanCallsign = cleaned) }
        lanCommService.updateIdentity(cleaned, _uiState.value.commFrequency)
    }

    fun toggleLanComm() {
        val next = !_uiState.value.lanEnabled
        _uiState.update { it.copy(lanEnabled = next) }
        if (next) {
            lanCommService.updateIdentity(_uiState.value.lanCallsign, _uiState.value.commFrequency)
            lanCommService.start()
            audioEngine.play(SoundEffect.SUCCESS)
            appendLog("COMM", "WI-FI LAN SUBSPACE LINK ACTIVATED (PORT ${LanCommService.LAN_PORT})")
            showBanner("WI-FI LAN COMM ONLINE")
        } else {
            lanCommService.stop()
            audioEngine.play(SoundEffect.BEEP)
            appendLog("COMM", "WI-FI LAN SUBSPACE LINK DISABLED")
            showBanner("WI-FI LAN COMM OFFLINE")
        }
    }

    fun toggleLanMatchFrequency() {
        audioEngine.play(SoundEffect.BEEP)
        _uiState.update { it.copy(lanMatchFrequencyOnly = !it.lanMatchFrequencyOnly) }
    }

    fun transmitCommMessage(messageText: String) {
        if (_uiState.value.isTransmitting) return
        val state = _uiState.value
        val freq = state.commFrequency
        val text = messageText.trim().ifBlank { "SUBSPACE CARRIER PULSE" }

        audioEngine.play(SoundEffect.SUCCESS)
        if (state.lanEnabled) {
            lanCommService.sendChatMessage(text)
        }

        val entry = CommMessage(
            id = "tx-${System.currentTimeMillis()}",
            timestamp = currentTimeString(),
            sender = state.lanCallsign.ifBlank { "LOCAL" },
            frequency = freq,
            text = text,
            isOutgoing = true,
            isLan = state.lanEnabled
        )
        _uiState.update {
            it.copy(
                isTransmitting = true,
                commMessages = (it.commMessages + entry).takeLast(40)
            )
        }
        appendLog("COMM", "TX ${String.format(Locale.US, "%.1f", freq)} MHz: $text")
        viewModelScope.launch {
            delay(850L)
            _uiState.update { it.copy(isTransmitting = false) }
        }
    }

    fun sendLanHail() {
        val state = _uiState.value
        val freq = state.commFrequency
        audioEngine.play(SoundEffect.ALERT)
        val hailText = "HAILING FREQUENCIES OPEN"
        if (state.lanEnabled) {
            lanCommService.sendHail(hailText)
        }
        val entry = CommMessage(
            id = "hail-${System.currentTimeMillis()}",
            timestamp = currentTimeString(),
            sender = state.lanCallsign.ifBlank { "LOCAL" },
            frequency = freq,
            text = "★ $hailText ★",
            isOutgoing = true,
            isLan = state.lanEnabled
        )
        _uiState.update {
            it.copy(
                isTransmitting = true,
                commMessages = (it.commMessages + entry).takeLast(40)
            )
        }
        appendLog("COMM", "LAN HAIL BROADCAST ON ${String.format(Locale.US, "%.1f", freq)} MHz")
        showBanner(if (state.lanEnabled) "HAIL SENT TO WI-FI UNITS" else "LOCAL HAIL LOGGED (LAN OFF)")
        viewModelScope.launch {
            delay(900L)
            _uiState.update { it.copy(isTransmitting = false) }
        }
    }

    private fun handleIncomingLanMessage(incoming: LanIncomingMessage) {
        val state = _uiState.value
        if (state.lanMatchFrequencyOnly && abs(incoming.frequency - state.commFrequency) > 0.55f) {
            return
        }
        val isHail = incoming.type == "HAIL"
        audioEngine.play(if (isHail) SoundEffect.ALERT else SoundEffect.SUCCESS)

        val msg = CommMessage(
            id = "rx-${System.currentTimeMillis()}-${Random.nextInt(100, 999)}",
            timestamp = currentTimeString(),
            sender = "${incoming.callsign} (${incoming.ipAddress})",
            frequency = incoming.frequency,
            text = if (isHail) "★ ${incoming.body.ifBlank { "INCOMING HAIL" }} ★" else incoming.body,
            isOutgoing = false,
            isLan = true
        )
        _uiState.update {
            it.copy(commMessages = (it.commMessages + msg).takeLast(40))
        }
        appendLog(
            "COMM",
            "WI-FI RX [${incoming.callsign} @ ${String.format(Locale.US, "%.1f", incoming.frequency)} MHz]: ${incoming.body}"
        )
        showBanner(
            if (isHail) "INCOMING HAIL FROM ${incoming.callsign}" else "WI-FI MSG FROM ${incoming.callsign}"
        )
    }

    // ---- LOCAL AUDIO POWERAMP-STYLE MODULE ----
    fun addLocalAudioTracks(uris: List<Uri>) {
        audioEngine.play(SoundEffect.SUCCESS)
        localAudioPlayer.addTracks(uris)
    }

    fun playAudioTrackAt(index: Int) {
        localAudioPlayer.playTrackAt(index)
    }

    fun toggleAudioPlayPause() {
        localAudioPlayer.togglePlayPause()
    }

    fun nextAudioTrack() {
        localAudioPlayer.nextTrack()
    }

    fun previousAudioTrack() {
        localAudioPlayer.previousTrack()
    }

    fun seekAudioTo(positionMs: Long) {
        localAudioPlayer.seekTo(positionMs)
    }

    fun toggleAudioShuffle() {
        audioEngine.play(SoundEffect.BEEP)
        localAudioPlayer.toggleShuffle()
    }

    fun cycleAudioRepeat() {
        audioEngine.play(SoundEffect.BEEP)
        localAudioPlayer.cycleRepeatMode()
    }

    fun removeAudioTrack(index: Int) {
        audioEngine.play(SoundEffect.BEEP)
        localAudioPlayer.removeTrack(index)
    }

    fun clearAudioQueue() {
        audioEngine.play(SoundEffect.BEEP)
        localAudioPlayer.clearQueue()
    }

    fun toggleAudioEq() {
        audioEngine.play(SoundEffect.BEEP)
        localAudioPlayer.toggleEqEnabled()
    }

    fun applyAudioPreset(preset: EqPreset) {
        audioEngine.play(SoundEffect.BEEP)
        localAudioPlayer.applyPreset(preset)
    }

    fun setAudioEqBand(bandIndex: Int, levelDb: Float) {
        localAudioPlayer.setEqBandLevel(bandIndex, levelDb)
    }

    fun setAudioBassBoost(amount: Float) {
        localAudioPlayer.setBassBoost(amount)
    }

    fun setAudioVirtualizer(amount: Float) {
        localAudioPlayer.setVirtualizer(amount)
    }

    fun setAudioPreampDb(db: Float) {
        localAudioPlayer.setPreampDb(db)
    }

    fun setAudioPlaybackSpeed(speed: Float) {
        localAudioPlayer.setPlaybackSpeed(speed)
    }

    // ---- SHIELD MODULE ----
    fun toggleShields() {
        val next = !_uiState.value.shieldsActive
        audioEngine.play(SoundEffect.SHIELD)
        _uiState.update { state ->
            state.copy(
                shieldsActive = next,
                shieldStrength = if (next) maxOf(state.shieldStrength, 75) else 0,
                shieldPowerDraw = if (next) 42.7f else 4.2f,
                shieldSectors = state.shieldSectors.map {
                    it.copy(strength = if (next) Random.nextInt(72, 98) else 0)
                }
            )
        }
        appendLog("SHIELD", if (next) "DEFLECTOR SHIELDS RAISED" else "DEFLECTOR SHIELDS LOWERED")
    }

    fun modulateShields() {
        audioEngine.play(SoundEffect.SHIELD)
        val newFreq = (Random.nextFloat() * 180f + 160f)
        val newSectors = listOf("FORE", "AFT", "PORT", "STARBOARD", "VENTRAL", "DORSAL").map { name ->
            ShieldSector(name, Random.nextInt(68, 100))
        }
        val avg = newSectors.map { it.strength }.average().toInt()
        _uiState.update {
            it.copy(
                shieldsActive = true,
                shieldFrequency = newFreq,
                shieldStrength = avg,
                shieldPowerDraw = 38f + Random.nextFloat() * 16f,
                shieldSectors = newSectors
            )
        }
        appendLog("SHIELD", "NUTATION MODULATED TO ${String.format(Locale.US, "%.1f", newFreq)} MHz")
        showBanner("SHIELD HARMONICS MODULATED")
    }

    // ---- FIRE / WEAPONS MODULE ----
    fun toggleTargetLock() {
        val next = !_uiState.value.targetLocked
        audioEngine.play(if (next) SoundEffect.ALERT else SoundEffect.BEEP)
        _uiState.update {
            it.copy(
                targetLocked = next,
                targetRangeKm = if (next) Random.nextInt(12000, 68000) else 45000,
                targetBearing = if (next) "${Random.nextInt(10, 355)} mark ${Random.nextInt(0, 9)}" else "127 mark 4"
            )
        }
        appendLog("TACTICAL", if (next) "TARGET LOCK ACQUIRED" else "TARGET LOCK RELEASED")
    }

    fun firePhasers() {
        val current = _uiState.value.phaserCharge
        if (current < 20) {
            audioEngine.play(SoundEffect.ERROR)
            showBanner("PHASER CAPACITORS DEPLETED")
            return
        }
        audioEngine.play(SoundEffect.PHASER)
        _uiState.update {
            it.copy(
                phaserCharge = (it.phaserCharge - 25).coerceAtLeast(0),
                targetLocked = false
            )
        }
        appendLog("TACTICAL", "PHASER ARRAY DISCHARGED - CHARGE ${(current - 25).coerceAtLeast(0)}%")
    }

    fun launchTorpedo() {
        val count = _uiState.value.torpedoCount
        if (count <= 0) {
            audioEngine.play(SoundEffect.ERROR)
            showBanner("TORPEDO BAY EMPTY")
            return
        }
        audioEngine.play(SoundEffect.PHASER)
        _uiState.update { it.copy(torpedoCount = it.torpedoCount - 1) }
        appendLog("TACTICAL", "PHOTON TORPEDO LAUNCHED - ${count - 1} REMAINING")
    }

    fun rechargeWeapons() {
        audioEngine.play(SoundEffect.SUCCESS)
        _uiState.update { it.copy(phaserCharge = 100, torpedoCount = maxOf(it.torpedoCount, 12)) }
        appendLog("TACTICAL", "PHASER BANKS RECHARGED & TORPEDO TUBES LOADED")
        showBanner("WEAPONS BANKS AT 100%")
    }

    // ---- TRANSPORTER MODULE ----
    fun toggleTransporterLock() {
        audioEngine.play(SoundEffect.BEEP)
        _uiState.update { it.copy(transporterLocked = !it.transporterLocked) }
    }

    fun energizeTransporter() {
        if (_uiState.value.transporterActive) return
        audioEngine.play(SoundEffect.TRANSPORTER)
        appendLog("TRANSP", "MOLECULAR TRANSPORT CYCLE INITIATED")
        transportJob?.cancel()
        transportJob = viewModelScope.launch {
            _uiState.update { it.copy(transporterActive = true, transporterProgress = 0f) }
            for (step in 1..20) {
                delay(75L)
                _uiState.update { it.copy(transporterProgress = step / 20f) }
            }
            _uiState.update {
                it.copy(
                    transporterActive = false,
                    transporterProgress = 0f,
                    patternBufferIntegrity = Random.nextInt(96, 100)
                )
            }
            audioEngine.play(SoundEffect.SUCCESS)
            appendLog("TRANSP", "TRANSPORT COMPLETE - PATTERN BUFFER CLEAR")
            showBanner("TRANSPORT COMPLETE")
        }
    }

    // ---- TRACTOR BEAM MODULE ----
    fun toggleTractorBeam() {
        val next = !_uiState.value.tractorEngaged
        audioEngine.play(if (next) SoundEffect.SHIELD else SoundEffect.BEEP)
        _uiState.update { it.copy(tractorEngaged = next) }
        appendLog("TRACTOR", if (next) "GRAVITON TRACTOR BEAM ENGAGED" else "TRACTOR BEAM DISENGAGED")
    }

    fun setTractorOutput(output: Float) {
        _uiState.update { it.copy(tractorOutput = output.coerceIn(10f, 100f)) }
    }

    // ---- MOTOR / WARP MODULE ----
    fun setWarpFactor(factor: Float) {
        audioEngine.play(SoundEffect.BEEP)
        _uiState.update {
            it.copy(
                warpFactor = factor.coerceIn(0f, 9.9f),
                warpEngaged = factor > 0f && it.warpEngaged
            )
        }
    }

    fun engageWarp() {
        val target = if (_uiState.value.warpFactor <= 0f) 4.0f else _uiState.value.warpFactor
        audioEngine.play(SoundEffect.WARP)
        _uiState.update { it.copy(warpFactor = target, warpEngaged = true) }
        appendLog("MOTOR", "WARP DRIVE ENGAGED - FACTOR ${String.format(Locale.US, "%.1f", target)}")
        showBanner("WARP ${String.format(Locale.US, "%.1f", target)} ENGAGED")
    }

    fun allStop() {
        audioEngine.play(SoundEffect.BEEP)
        _uiState.update { it.copy(warpFactor = 0f, warpEngaged = false) }
        appendLog("MOTOR", "ALL STOP - IMPULSE STANDBY")
    }

    // ---- VIEWSCREEN MODULE ----
    fun sweepViewscreen() {
        audioEngine.play(SoundEffect.SCAN)
        val refreshed = listOf(
            RadarContact("C-01", "USS DEFIANT", Random.nextFloat() * 360f, 0.25f + Random.nextFloat() * 0.55f, "FEDERATION"),
            RadarContact("C-02", "OUTPOST DELTA", Random.nextFloat() * 360f, 0.35f + Random.nextFloat() * 0.5f, "RELAY"),
            RadarContact("C-03", "ANOMALY 04", Random.nextFloat() * 360f, 0.2f + Random.nextFloat() * 0.65f, "SUBSPACE")
        )
        _uiState.update { it.copy(radarContacts = refreshed) }
        appendLog("VIEWER", "LONG-RANGE ASTROMETRICS SWEEP UPDATED (${refreshed.size} CONTACTS)")
    }

    // ---- LOGS MODULE ----
    fun clearLogs() {
        audioEngine.play(SoundEffect.BEEP)
        _uiState.update { it.copy(systemLogs = emptyList()) }
    }

    // ---- SERVER MANAGEMENT (MODE) MODULE ----
    fun selectServer(serverId: String) {
        audioEngine.play(SoundEffect.BEEP)
        _uiState.update { it.copy(selectedServerId = serverId) }
    }

    fun addServer(name: String, host: String, port: Int, username: String) {
        if (name.isBlank() || host.isBlank() || username.isBlank()) {
            audioEngine.play(SoundEffect.ERROR)
            return
        }
        val node = ServerNode(
            id = System.currentTimeMillis().toString(),
            name = name.trim().uppercase(Locale.US),
            host = host.trim(),
            port = port.coerceIn(1, 65535),
            username = username.trim(),
            status = ServerStatus.DISCONNECTED
        )
        audioEngine.play(SoundEffect.SUCCESS)
        _uiState.update {
            it.copy(
                servers = it.servers + node,
                selectedServerId = node.id
            )
        }
        appendLog("SERVER", "REGISTERED NODE ${node.name} (${node.host}:${node.port})")
    }

    fun connectServer(serverId: String) {
        audioEngine.play(SoundEffect.SCAN)
        _uiState.update { state ->
            state.copy(
                servers = state.servers.map {
                    if (it.id == serverId) it.copy(status = ServerStatus.CONNECTING) else it
                }
            )
        }
        viewModelScope.launch {
            delay(1400L)
            _uiState.update { state ->
                state.copy(
                    servers = state.servers.map {
                        if (it.id == serverId) {
                            it.copy(
                                status = ServerStatus.CONNECTED,
                                uptime = "${Random.nextInt(1, 30)}d ${Random.nextInt(1, 23)}h ${Random.nextInt(10, 59)}m",
                                cpu = Random.nextInt(18, 78),
                                memory = Random.nextInt(32, 86),
                                disk = Random.nextInt(40, 92),
                                lastConnected = currentDateTimeString()
                            )
                        } else it
                    },
                    selectedServerId = serverId
                )
            }
            audioEngine.play(SoundEffect.SUCCESS)
            val name = _uiState.value.servers.find { it.id == serverId }?.name ?: serverId
            appendLog("SERVER", "LINK ESTABLISHED: $name")
        }
    }

    fun disconnectServer(serverId: String) {
        audioEngine.play(SoundEffect.BEEP)
        val name = _uiState.value.servers.find { it.id == serverId }?.name ?: serverId
        _uiState.update { state ->
            state.copy(
                servers = state.servers.map {
                    if (it.id == serverId) it.copy(status = ServerStatus.DISCONNECTED) else it
                }
            )
        }
        appendLog("SERVER", "LINK TERMINATED: $name")
    }

    fun executeServerAction(serverId: String, action: String) {
        val server = _uiState.value.servers.find { it.id == serverId } ?: return
        when (action) {
            "RESTART" -> {
                audioEngine.play(SoundEffect.SUCCESS)
                _uiState.update { state ->
                    state.copy(
                        servers = state.servers.map {
                            if (it.id == serverId) it.copy(
                                cpu = Random.nextInt(12, 45),
                                memory = Random.nextInt(25, 60)
                            ) else it
                        }
                    )
                }
                appendLog("SERVER", "${server.name}: DAEMONS RESTARTED")
                showBanner("${server.name} RESTARTED")
            }
            "REBOOT" -> {
                audioEngine.play(SoundEffect.ALERT)
                appendLog("SERVER", "${server.name}: REBOOT SEQUENCE INITIATED")
                showBanner("${server.name} REBOOTING")
                connectServer(serverId)
            }
            "SHUTDOWN" -> {
                audioEngine.play(SoundEffect.ERROR)
                disconnectServer(serverId)
                appendLog("SERVER", "${server.name}: SHUTDOWN COMPLETE")
                showBanner("${server.name} OFFLINE")
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        lanCommService.release()
        localAudioPlayer.release()
        audioEngine.release()
    }
}
