package com.trycorder.lcars.viewmodel

import android.app.Application
import android.net.Uri
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.trycorder.lcars.audio.AudioSpectrumAnalyzer
import com.trycorder.lcars.audio.FrequencyGeneratorEngine
import com.trycorder.lcars.audio.LcarsAudioEngine
import com.trycorder.lcars.audio.LocalAudioPlayerEngine
import com.trycorder.lcars.data.LocalPersistenceRepository
import com.trycorder.lcars.model.AlertLevel
import com.trycorder.lcars.model.CommMessage
import com.trycorder.lcars.model.EqPreset
import com.trycorder.lcars.model.LcarsMapMode
import com.trycorder.lcars.model.ModuleCategory
import com.trycorder.lcars.model.RadarContact
import com.trycorder.lcars.model.SavedWardriveSession
import com.trycorder.lcars.model.ServerNode
import com.trycorder.lcars.model.ServerStatus
import com.trycorder.lcars.model.ShieldSector
import com.trycorder.lcars.model.SoundEffect
import com.trycorder.lcars.model.SystemLogEntry
import com.trycorder.lcars.model.TerminalLine
import com.trycorder.lcars.model.TerminalState
import com.trycorder.lcars.model.TrycorderModule
import com.trycorder.lcars.model.TrycorderUiState
import com.trycorder.lcars.model.VoiceCommand
import com.trycorder.lcars.model.VoiceCommandResult
import com.trycorder.lcars.model.WardriveFilter
import com.trycorder.lcars.model.WaveformType
import com.trycorder.lcars.model.WifiBand
import com.trycorder.lcars.network.LanCommService
import com.trycorder.lcars.network.LanIncomingMessage
import com.trycorder.lcars.network.NetworkMonitorRepository
import com.trycorder.lcars.rf.LoraConsoleManager
import com.trycorder.lcars.rf.RfScannerRepository
import com.trycorder.lcars.rf.WardrivingRepository
import com.trycorder.lcars.sensors.DeviceSensorRepository
import com.trycorder.lcars.terminal.LcarsTerminalEngine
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

    private val networkMonitorRepository = NetworkMonitorRepository(application.applicationContext)
    private val terminalEngine = LcarsTerminalEngine(application.applicationContext)

    private val rfScannerRepository = RfScannerRepository(
        context = application.applicationContext,
        onDevicesUpdated = { devices ->
            _uiState.update { it.copy(rfScan = it.rfScan.copy(bluetoothDevices = devices)) }
        },
        onUsbLoraUpdated = { usbDevices ->
            _uiState.update { it.copy(rfScan = it.rfScan.copy(usbLoraDevices = usbDevices)) }
        },
        onStatusChanged = { scanning, enabled, message ->
            _uiState.update {
                it.copy(
                    rfScan = it.rfScan.copy(
                        isBtScanning = scanning,
                        btAdapterEnabled = enabled,
                        btStatusMessage = message
                    )
                )
            }
        }
    )

    private val wardrivingRepository = WardrivingRepository(
        context = application.applicationContext,
        onApsUpdated = { aps, scans ->
            _uiState.update {
                it.copy(
                    wardrive = it.wardrive.copy(
                        accessPoints = aps,
                        scanCount = scans
                    )
                )
            }
        },
        onGpsUpdated = { gps ->
            _uiState.update { it.copy(wardrive = it.wardrive.copy(gps = gps)) }
        },
        onStatusNote = { note ->
            _uiState.update { it.copy(wardrive = it.wardrive.copy(statusNote = note)) }
        }
    )

    private val frequencyGeneratorEngine = FrequencyGeneratorEngine(
        onSweepTick = { currentHz, progress, finished ->
            _uiState.update { state ->
                state.copy(
                    freqGen = state.freqGen.copy(
                        frequencyHz = currentHz,
                        sweepProgress = if (finished) 0f else progress,
                        isSweeping = !finished
                    )
                )
            }
        }
    )

    private val localPersistence = LocalPersistenceRepository(application.applicationContext)

    private val loraConsoleManager = LoraConsoleManager(
        context = application.applicationContext,
        onConnectionChanged = { mode, connecting, name, id, status ->
            _uiState.update { state ->
                state.copy(
                    loraConsole = state.loraConsole.copy(
                        mode = mode,
                        isConnecting = connecting,
                        connectedName = name,
                        connectedId = id,
                        statusText = status
                    )
                )
            }
        },
        onLineLogged = { line, isRx, isTx ->
            _uiState.update { state ->
                val c = state.loraConsole
                state.copy(
                    loraConsole = c.copy(
                        rxPackets = c.rxPackets + if (isRx) 1 else 0,
                        txPackets = c.txPackets + if (isTx) 1 else 0,
                        lines = (c.lines + line).takeLast(160)
                    )
                )
            }
        }
    )

    private val audioSpectrumAnalyzer = AudioSpectrumAnalyzer(
        onFrame = { frame ->
            _uiState.update { state ->
                val prev = state.spectrum
                val nextWaterfall = (listOf(frame.bands) + prev.waterfall).take(36)
                state.copy(
                    spectrum = prev.copy(
                        isActive = true,
                        rmsDbfs = frame.rmsDbfs,
                        estimatedDbSpl = frame.estimatedDbSpl,
                        peakDbSpl = maxOf(prev.peakDbSpl, frame.estimatedDbSpl),
                        dominantHz = frame.dominantHz,
                        musicalNote = frame.musicalNote,
                        bands = frame.bands,
                        peakHoldBands = frame.peakHoldBands,
                        waterfall = nextWaterfall,
                        oscilloscope = frame.oscilloscope,
                        statusNote = "LIVE 2048-PT HANN FFT • 44.1 kHz • 48 LOG BANDS"
                    )
                )
            }
        },
        onError = { err ->
            _uiState.update { state ->
                state.copy(spectrum = state.spectrum.copy(isActive = false, statusNote = err))
            }
            showBanner(err)
            appendLog("SPECTRUM", err)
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
        TrycorderUiState(
            lanCallsign = defaultCallsign,
            terminal = TerminalState(workingDir = terminalEngine.defaultDir)
        )
    )
    val uiState: StateFlow<TrycorderUiState> = _uiState.asStateFlow()

    private var sensorJob: Job? = null
    private var recordJob: Job? = null
    private var transportJob: Job? = null
    private var netMonJob: Job? = null
    private var terminalJob: Job? = null

    init {
        restorePersistedData()
        startSensorStream()
        startNetworkMonitorLoop()
        startStardateClock()
        observeLocalAudioState()
        rfScannerRepository.scanUsbLoraHardware()
        lanCommService.updateIdentity(defaultCallsign, _uiState.value.commFrequency)
        lanCommService.start()
    }

    private fun restorePersistedData() {
        val savedSessions = localPersistence.loadWardriveSessions()
        val savedServers = localPersistence.loadServers()
        val savedLogs = localPersistence.loadLogs()
        val savedFavs = localPersistence.loadFavoriteModuleIds()
        _uiState.update { state ->
            state.copy(
                wardrive = state.wardrive.copy(savedSessions = savedSessions),
                servers = savedServers ?: state.servers,
                selectedServerId = (savedServers ?: state.servers).firstOrNull()?.id,
                systemLogs = savedLogs ?: state.systemLogs,
                favoriteModuleIds = savedFavs ?: state.favoriteModuleIds
            )
        }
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
            val updated = (listOf(entry) + state.systemLogs).take(60)
            localPersistence.saveLogs(updated)
            state.copy(systemLogs = updated)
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
        localPersistence.saveLogs(emptyList())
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
            val updated = it.servers + node
            localPersistence.saveServers(updated)
            it.copy(
                servers = updated,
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

    // ---- NETWORK MONITOR MODULE ----
    private fun startNetworkMonitorLoop() {
        netMonJob?.cancel()
        netMonJob = viewModelScope.launch {
            var prevRx = -1L
            var prevTx = -1L
            var prevTs = System.currentTimeMillis()
            while (isActive) {
                val snap = networkMonitorRepository.captureSnapshot()
                val now = System.currentTimeMillis()
                val dtSec = ((now - prevTs) / 1000f).coerceAtLeast(0.5f)
                val rxRate = if (prevRx >= 0L && snap.totalRxBytes >= prevRx) {
                    (snap.totalRxBytes - prevRx) / 1024f / dtSec
                } else 0f
                val txRate = if (prevTx >= 0L && snap.totalTxBytes >= prevTx) {
                    (snap.totalTxBytes - prevTx) / 1024f / dtSec
                } else 0f
                prevRx = snap.totalRxBytes
                prevTx = snap.totalTxBytes
                prevTs = now

                _uiState.update { state ->
                    val nm = state.netMon
                    state.copy(
                        netMon = nm.copy(
                            transportType = snap.transportType,
                            isConnected = snap.isConnected,
                            isValidated = snap.isValidated,
                            isUnmetered = snap.isUnmetered,
                            linkDownMbps = snap.linkDownMbps,
                            linkUpMbps = snap.linkUpMbps,
                            rxRateKbps = rxRate,
                            txRateKbps = txRate,
                            totalRxMb = snap.totalRxBytes / (1024f * 1024f),
                            totalTxMb = snap.totalTxBytes / (1024f * 1024f),
                            rxHistory = (nm.rxHistory.drop(1) + rxRate),
                            txHistory = (nm.txHistory.drop(1) + txRate),
                            dnsServers = snap.dnsServers,
                            interfaces = snap.interfaces
                        )
                    )
                }
                delay(1000L)
            }
        }
    }

    fun updateNetMonProbeTarget(target: String) {
        _uiState.update { it.copy(netMon = it.netMon.copy(probeTarget = target)) }
    }

    fun runNetworkProbe() {
        val target = _uiState.value.netMon.probeTarget.trim()
        if (target.isBlank() || _uiState.value.netMon.isProbing) return
        audioEngine.play(SoundEffect.SCAN)
        _uiState.update {
            it.copy(netMon = it.netMon.copy(isProbing = true, probeResult = "PROBING $target..."))
        }
        viewModelScope.launch {
            val result = networkMonitorRepository.probeHost(target)
            _uiState.update {
                it.copy(netMon = it.netMon.copy(isProbing = false, probeResult = result))
            }
            appendLog("NETMON", "$target -> $result")
        }
    }

    fun sweepLanSubnet() {
        if (_uiState.value.netMon.isSweepingLan) return
        val ip = _uiState.value.localIpAddress.takeIf { it != "0.0.0.0" }
            ?: _uiState.value.netMon.interfaces.firstOrNull { it.ipv4 != "--" }?.ipv4
        if (ip == null) {
            audioEngine.play(SoundEffect.ERROR)
            showBanner("NO ACTIVE IPV4 INTERFACE FOR LAN SWEEP")
            return
        }
        audioEngine.play(SoundEffect.SCAN)
        _uiState.update { it.copy(netMon = it.netMon.copy(isSweepingLan = true)) }
        showBanner("SWEEPING ${ip.substringBeforeLast('.')}.0/24...")
        viewModelScope.launch {
            val hosts = networkMonitorRepository.sweepLocalSubnet(ip)
            _uiState.update {
                it.copy(netMon = it.netMon.copy(isSweepingLan = false, lanHosts = hosts))
            }
            audioEngine.play(SoundEffect.SUCCESS)
            appendLog("NETMON", "LAN /24 SWEEP FOUND ${hosts.size} REACHABLE HOSTS")
            showBanner("LAN SWEEP: ${hosts.size} HOSTS ONLINE")
        }
    }

    // ---- TERMINAL EMULATOR MODULE ----
    fun executeTerminalCommand(rawCommand: String) {
        val cmd = rawCommand.trim()
        if (cmd.isEmpty()) return
        if (cmd.equals("clear", ignoreCase = true)) {
            clearTerminal()
            return
        }
        audioEngine.play(SoundEffect.BEEP)
        val promptLine = TerminalLine(
            id = "cmd-${System.currentTimeMillis()}-${Random.nextInt(100, 999)}",
            text = "${_uiState.value.terminal.workingDir} $ $cmd",
            isCommand = true
        )
        _uiState.update { state ->
            state.copy(
                terminal = state.terminal.copy(
                    isRunning = true,
                    lines = (state.terminal.lines + promptLine).takeLast(240),
                    history = (listOf(cmd) + state.terminal.history.filterNot { it == cmd }).take(25)
                )
            )
        }
        terminalJob?.cancel()
        terminalJob = viewModelScope.launch {
            val res = terminalEngine.execute(
                rawCommand = cmd,
                currentDir = _uiState.value.terminal.workingDir,
                stardate = _uiState.value.stardate
            )
            val outLines = res.lines.mapIndexed { i, text ->
                TerminalLine(
                    id = "out-${System.currentTimeMillis()}-$i-${Random.nextInt(100, 999)}",
                    text = text,
                    isError = res.isError
                )
            }
            _uiState.update { state ->
                state.copy(
                    terminal = state.terminal.copy(
                        workingDir = res.newWorkingDir ?: state.terminal.workingDir,
                        isRunning = false,
                        lines = (state.terminal.lines + outLines).takeLast(240)
                    )
                )
            }
            appendLog("TERM", "$ $cmd")
        }
    }

    fun cancelTerminalCommand() {
        terminalEngine.cancelRunningProcess()
        terminalJob?.cancel()
        _uiState.update { state ->
            state.copy(
                terminal = state.terminal.copy(
                    isRunning = false,
                    lines = (state.terminal.lines + TerminalLine(
                        id = "sigint-${System.currentTimeMillis()}",
                        text = "^C [PROCESS TERMINATED]",
                        isError = true
                    )).takeLast(240)
                )
            )
        }
    }

    fun clearTerminal() {
        audioEngine.play(SoundEffect.BEEP)
        _uiState.update { state ->
            state.copy(terminal = state.terminal.copy(lines = emptyList()))
        }
    }

    // ---- BLUETOOTH & LORA RF SCANNER MODULE ----
    fun startRfScan() {
        audioEngine.play(SoundEffect.SCAN)
        rfScannerRepository.startBluetoothAndLoraScan()
        appendLog("RFSCAN", "BLUETOOTH + LORA RF DISCOVERY ENGAGED")
    }

    fun stopRfScan() {
        audioEngine.play(SoundEffect.BEEP)
        rfScannerRepository.stopScan()
        appendLog("RFSCAN", "RF DISCOVERY STANDBY")
    }

    fun refreshUsbLora() {
        audioEngine.play(SoundEffect.BEEP)
        rfScannerRepository.scanUsbLoraHardware()
        val count = _uiState.value.rfScan.usbLoraDevices.size
        showBanner("USB-OTG SCAN: $count DEVICE(S) DETECTED")
    }

    fun selectLoraBand(band: String) {
        audioEngine.play(SoundEffect.BEEP)
        _uiState.update { it.copy(rfScan = it.rfScan.copy(loraBandRegion = band)) }
        appendLog("RFSCAN", "LORA REGION BAND SET: $band")
    }

    fun clearRfDevices() {
        audioEngine.play(SoundEffect.BEEP)
        rfScannerRepository.clearResults()
    }

    // ---- WARDRIVING (WiGLE.net v1.4) & GPS MODULE ----
    fun startGpsTracking() {
        wardrivingRepository.startLocationTracking()
    }

    fun startWardrive() {
        audioEngine.play(SoundEffect.SCAN)
        _uiState.update { it.copy(wardrive = it.wardrive.copy(isActive = true)) }
        wardrivingRepository.startWardrive()
        appendLog("WARDRIVE", "WI-FI + GPS WARDRIVING SESSION ACTIVE (WIGLE v1.4)")
        showBanner("WARDRIVING ACTIVE — LOGGING WI-FI & GPS")
    }

    fun stopWardrive() {
        audioEngine.play(SoundEffect.BEEP)
        _uiState.update { it.copy(wardrive = it.wardrive.copy(isActive = false)) }
        wardrivingRepository.stopWardrive()
        appendLog("WARDRIVE", "WARDRIVING PAUSED (${_uiState.value.wardrive.accessPoints.size} APS)")
        showBanner("WARDRIVING PAUSED")
    }

    fun clearWardriveSession() {
        audioEngine.play(SoundEffect.BEEP)
        wardrivingRepository.clearSession()
        appendLog("WARDRIVE", "WARDRIVE AP LOG CLEARED")
    }

    fun setWardriveFilter(filter: WardriveFilter) {
        audioEngine.play(SoundEffect.BEEP)
        _uiState.update { it.copy(wardrive = it.wardrive.copy(activeFilter = filter)) }
    }

    fun setWardriveSearch(query: String) {
        _uiState.update { it.copy(wardrive = it.wardrive.copy(searchQuery = query)) }
    }

    fun buildWigleCsv(): String = wardrivingRepository.buildWigleCsv()

    fun notifyExportResult(message: String, success: Boolean) {
        audioEngine.play(if (success) SoundEffect.SUCCESS else SoundEffect.ERROR)
        showBanner(message)
        appendLog("WARDRIVE", message)
    }

    fun notifyPermissionNotice(message: String) {
        audioEngine.play(SoundEffect.ERROR)
        showBanner(message)
        appendLog("SYSTEM", message)
    }

    // ---- EMBEDDED GOOGLE MAPS MODULE ----
    fun selectMapMode(mode: LcarsMapMode) {
        audioEngine.play(SoundEffect.BEEP)
        _uiState.update { it.copy(maps = it.maps.copy(mapMode = mode)) }
    }

    fun toggleMapWardrivePins() {
        audioEngine.play(SoundEffect.BEEP)
        _uiState.update { it.copy(maps = it.maps.copy(showWardrivePins = !it.maps.showWardrivePins)) }
    }

    // ---- PRECISION FREQUENCY GENERATOR MODULE ----
    fun toggleFreqGenOutput() {
        val next = !_uiState.value.freqGen.isPlaying
        if (next) {
            val fg = _uiState.value.freqGen
            frequencyGeneratorEngine.setFrequency(fg.frequencyHz)
            frequencyGeneratorEngine.setWaveform(fg.waveform)
            frequencyGeneratorEngine.setAmplitude(fg.amplitude)
            frequencyGeneratorEngine.start()
            _uiState.update { it.copy(freqGen = it.freqGen.copy(isPlaying = true, isSweeping = false)) }
            appendLog("FREQGEN", "SIGNAL OUTPUT ON: ${String.format(Locale.US, "%.1f", fg.frequencyHz)} Hz (${fg.waveform.label})")
        } else {
            frequencyGeneratorEngine.stop()
            _uiState.update { it.copy(freqGen = it.freqGen.copy(isPlaying = false, isSweeping = false, sweepProgress = 0f)) }
            appendLog("FREQGEN", "SIGNAL OUTPUT MUTED")
        }
    }

    fun setFreqGenFrequency(hz: Float) {
        val clamped = hz.coerceIn(20f, 20000f)
        frequencyGeneratorEngine.setFrequency(clamped)
        _uiState.update { it.copy(freqGen = it.freqGen.copy(frequencyHz = clamped)) }
    }

    fun setFreqGenWaveform(waveform: WaveformType) {
        audioEngine.play(SoundEffect.BEEP)
        frequencyGeneratorEngine.setWaveform(waveform)
        _uiState.update { it.copy(freqGen = it.freqGen.copy(waveform = waveform)) }
    }

    fun setFreqGenAmplitude(amplitude: Float) {
        val clamped = amplitude.coerceIn(0f, 1f)
        frequencyGeneratorEngine.setAmplitude(clamped)
        _uiState.update { it.copy(freqGen = it.freqGen.copy(amplitude = clamped)) }
    }

    fun startFreqGenSweep() {
        val fg = _uiState.value.freqGen
        frequencyGeneratorEngine.setWaveform(fg.waveform)
        frequencyGeneratorEngine.setAmplitude(fg.amplitude)
        frequencyGeneratorEngine.startSweep(fg.sweepStartHz, fg.sweepEndHz, fg.sweepDurationSec)
        _uiState.update {
            it.copy(freqGen = it.freqGen.copy(isPlaying = true, isSweeping = true, sweepProgress = 0f))
        }
        appendLog("FREQGEN", "LOG SWEEP ${fg.sweepStartHz.toInt()} Hz -> ${fg.sweepEndHz.toInt()} Hz (${fg.sweepDurationSec}s)")
    }

    fun setFreqGenSweepStart(hz: Float) {
        val clamped = hz.coerceIn(20f, 19500f)
        _uiState.update {
            it.copy(
                freqGen = it.freqGen.copy(
                    sweepStartHz = clamped,
                    sweepEndHz = maxOf(it.freqGen.sweepEndHz, clamped + 50f).coerceAtMost(20000f)
                )
            )
        }
    }

    fun setFreqGenSweepEnd(hz: Float) {
        val clamped = hz.coerceIn(50f, 20000f)
        _uiState.update {
            it.copy(
                freqGen = it.freqGen.copy(
                    sweepEndHz = clamped,
                    sweepStartHz = minOf(it.freqGen.sweepStartHz, clamped - 30f).coerceAtLeast(20f)
                )
            )
        }
    }

    // ---- RAIL CATEGORY GROUPING & QUICK FAVORITES ----
    fun selectModuleCategory(category: ModuleCategory) {
        audioEngine.play(SoundEffect.BEEP)
        _uiState.update { it.copy(selectedCategory = category) }
    }

    fun toggleFavoriteModule(module: TrycorderModule) {
        audioEngine.play(SoundEffect.BEEP)
        _uiState.update { state ->
            val next = if (module.id in state.favoriteModuleIds) {
                state.favoriteModuleIds - module.id
            } else {
                state.favoriteModuleIds + module.id
            }
            localPersistence.saveFavoriteModuleIds(next)
            state.copy(favoriteModuleIds = next)
        }
        val pinned = module.id in _uiState.value.favoriteModuleIds
        showBanner(if (pinned) "${module.label} PINNED TO FAVORITES" else "${module.label} REMOVED FROM FAVORITES")
    }

    // ---- LIVE LORA / MESHTASTIC BLE GATT & USB-OTG SERIAL CONSOLE ----
    fun connectBleLoraNode(address: String, displayName: String) {
        audioEngine.play(SoundEffect.SCAN)
        loraConsoleManager.connectBleDevice(address, displayName)
        appendLog("RFSCAN", "OPENING BLE GATT CONSOLE -> $displayName ($address)")
    }

    fun connectUsbLoraDevice(deviceName: String) {
        audioEngine.play(SoundEffect.SCAN)
        loraConsoleManager.connectUsbDevice(deviceName)
        appendLog("RFSCAN", "OPENING USB-OTG SERIAL CONSOLE -> $deviceName")
    }

    fun disconnectLoraConsole() {
        audioEngine.play(SoundEffect.BEEP)
        loraConsoleManager.disconnect()
        appendLog("RFSCAN", "LORA SERIAL CONSOLE DISCONNECTED")
    }

    fun sendLoraPayload(payload: String) {
        audioEngine.play(SoundEffect.BEEP)
        loraConsoleManager.sendPayload(payload)
    }

    fun clearLoraConsole() {
        audioEngine.play(SoundEffect.BEEP)
        _uiState.update { it.copy(loraConsole = it.loraConsole.copy(lines = emptyList())) }
    }

    // ---- WI-FI CHANNEL ANALYZER & SAVED WARDRIVE SESSIONS ----
    fun setWardriveBand(band: WifiBand) {
        audioEngine.play(SoundEffect.BEEP)
        _uiState.update { it.copy(wardrive = it.wardrive.copy(selectedBand = band)) }
    }

    fun saveCurrentWardriveSession() {
        val aps = _uiState.value.wardrive.accessPoints
        if (aps.isEmpty()) {
            audioEngine.play(SoundEffect.ERROR)
            showBanner("NO APS TO SAVE YET")
            return
        }
        val stamp = SimpleDateFormat("MM-dd HH:mm", Locale.US).format(Date())
        val geoAps = aps.filter { it.latitude != null && it.longitude != null }
        val centerLat = geoAps.mapNotNull { it.latitude }.takeIf { it.isNotEmpty() }?.average()
        val centerLon = geoAps.mapNotNull { it.longitude }.takeIf { it.isNotEmpty() }?.average()
        val session = SavedWardriveSession(
            id = "wd-${System.currentTimeMillis()}",
            name = "SWEEP $stamp (${aps.size} AP)",
            savedAt = currentDateTimeString(),
            apCount = aps.size,
            openCount = aps.count { it.authSummary == "OPEN" },
            wpa3Count = aps.count { it.authSummary == "WPA3" },
            centerLat = centerLat,
            centerLon = centerLon,
            accessPoints = aps
        )
        val updated = (listOf(session) + _uiState.value.wardrive.savedSessions).take(30)
        localPersistence.saveWardriveSessions(updated)
        _uiState.update {
            it.copy(
                wardrive = it.wardrive.copy(
                    savedSessions = updated,
                    loadedSessionName = session.name
                )
            )
        }
        audioEngine.play(SoundEffect.SUCCESS)
        appendLog("WARDRIVE", "SAVED LOCAL SESSION: ${session.name}")
        showBanner("WARDRIVE SESSION SAVED (${aps.size} APS)")
    }

    fun loadWardriveSessionToMap(session: SavedWardriveSession) {
        audioEngine.play(SoundEffect.SUCCESS)
        wardrivingRepository.loadAccessPoints(session.accessPoints, session.name)
        _uiState.update { state ->
            val nextGps = if (session.centerLat != null && session.centerLon != null) {
                state.wardrive.gps.copy(
                    hasFix = true,
                    latitude = session.centerLat,
                    longitude = session.centerLon,
                    provider = "ARCHIVE"
                )
            } else {
                state.wardrive.gps
            }
            state.copy(
                currentModule = TrycorderModule.MAPS,
                wardrive = state.wardrive.copy(
                    accessPoints = session.accessPoints,
                    gps = nextGps,
                    loadedSessionName = session.name
                )
            )
        }
        appendLog("WARDRIVE", "LOADED ARCHIVED SESSION ONTO MAPS: ${session.name}")
        showBanner("LOADED ${session.apCount} APS ONTO MAPS")
    }

    fun deleteWardriveSession(sessionId: String) {
        audioEngine.play(SoundEffect.BEEP)
        val updated = _uiState.value.wardrive.savedSessions.filterNot { it.id == sessionId }
        localPersistence.saveWardriveSessions(updated)
        _uiState.update { it.copy(wardrive = it.wardrive.copy(savedSessions = updated)) }
        appendLog("WARDRIVE", "DELETED SAVED SESSION")
        showBanner("SAVED SESSION REMOVED")
    }

    // ---- REAL-TIME AUDIO FFT SPECTRAL ANALYZER & dB SPL METER ----
    fun startSpectrumAnalyzer() {
        audioEngine.play(SoundEffect.SCAN)
        _uiState.update {
            it.copy(
                spectrum = it.spectrum.copy(
                    isActive = true,
                    isFrozen = false,
                    statusNote = "INITIALIZING 44.1 kHz MICROPHONE FFT ENGINE..."
                )
            )
        }
        audioSpectrumAnalyzer.start()
        appendLog("SPECTRUM", "REAL-TIME 2048-PT FFT SPECTRAL ANALYZER ENGAGED")
    }

    fun stopSpectrumAnalyzer() {
        audioSpectrumAnalyzer.stop()
        audioEngine.play(SoundEffect.BEEP)
        _uiState.update {
            it.copy(
                spectrum = it.spectrum.copy(
                    isActive = false,
                    isFrozen = false,
                    statusNote = "STANDBY — TAP START ANALYZER FOR LIVE 2048-PT FFT & WATERFALL"
                )
            )
        }
        appendLog("SPECTRUM", "SPECTRAL ANALYZER STANDBY")
    }

    fun toggleSpectrumFreeze() {
        val next = !_uiState.value.spectrum.isFrozen
        audioSpectrumAnalyzer.setFrozen(next)
        audioEngine.play(SoundEffect.BEEP)
        _uiState.update { it.copy(spectrum = it.spectrum.copy(isFrozen = next)) }
    }

    fun resetSpectrumPeak() {
        audioSpectrumAnalyzer.resetPeakHold()
        audioEngine.play(SoundEffect.BEEP)
        _uiState.update {
            it.copy(
                spectrum = it.spectrum.copy(
                    peakDbSpl = it.spectrum.estimatedDbSpl,
                    peakHoldBands = List(48) { 0f }
                )
            )
        }
    }

    fun setSpectrumGainBoostDb(db: Float) {
        val clamped = db.coerceIn(-12f, 24f)
        audioSpectrumAnalyzer.setGainBoostDb(clamped)
        _uiState.update { it.copy(spectrum = it.spectrum.copy(gainBoostDb = clamped)) }
    }

    override fun onCleared() {
        super.onCleared()
        netMonJob?.cancel()
        terminalEngine.cancelRunningProcess()
        audioSpectrumAnalyzer.release()
        loraConsoleManager.release()
        rfScannerRepository.stopScan()
        wardrivingRepository.release()
        frequencyGeneratorEngine.release()
        lanCommService.release()
        localAudioPlayer.release()
        audioEngine.release()
    }
}
