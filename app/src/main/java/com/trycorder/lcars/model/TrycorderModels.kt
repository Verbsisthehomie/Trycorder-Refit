package com.trycorder.lcars.model

enum class LcarsColorVariant {
    BUTTERSCOTCH,
    BLUEY,
    VIOLET,
    GOLD,
    MARS,
    BLUE,
    GRAY
}

enum class ModuleCategory(val label: String) {
    ALL("ALL"),
    FAV("★ FAV"),
    RF_NET("RF/NET"),
    AUDIO("SONIC"),
    TACTICAL("TAC")
}

enum class TrycorderModule(
    val id: String,
    val label: String,
    val colorVariant: LcarsColorVariant,
    val category: ModuleCategory
) {
    SENSORS("sensors", "SENSORS", LcarsColorVariant.GOLD, ModuleCategory.TACTICAL),
    SPECTRUM("spectrum", "SPECTRUM", LcarsColorVariant.BLUEY, ModuleCategory.AUDIO),
    NETMON("netmon", "NETMON", LcarsColorVariant.BLUEY, ModuleCategory.RF_NET),
    TERM("term", "TERM", LcarsColorVariant.BLUE, ModuleCategory.RF_NET),
    RFSCAN("rfscan", "BT/LORA", LcarsColorVariant.VIOLET, ModuleCategory.RF_NET),
    WARDRIVE("wardrive", "WARDRV", LcarsColorVariant.MARS, ModuleCategory.RF_NET),
    MAPS("maps", "MAPS", LcarsColorVariant.GOLD, ModuleCategory.RF_NET),
    FREQGEN("freqgen", "FREQGEN", LcarsColorVariant.BUTTERSCOTCH, ModuleCategory.AUDIO),
    COMM("comm", "COMM", LcarsColorVariant.BLUEY, ModuleCategory.RF_NET),
    AUDIO("audio", "AUDIO", LcarsColorVariant.BUTTERSCOTCH, ModuleCategory.AUDIO),
    SHIELD("shield", "SHIELD", LcarsColorVariant.MARS, ModuleCategory.TACTICAL),
    FIRE("fire", "FIRE", LcarsColorVariant.MARS, ModuleCategory.TACTICAL),
    TRANSP("transp", "TRANSP", LcarsColorVariant.VIOLET, ModuleCategory.TACTICAL),
    TRACTOR("tractor", "TRACTOR", LcarsColorVariant.BLUE, ModuleCategory.TACTICAL),
    MOTOR("motor", "MOTOR", LcarsColorVariant.BLUEY, ModuleCategory.TACTICAL),
    VIEWER("viewer", "VIEWER", LcarsColorVariant.VIOLET, ModuleCategory.TACTICAL),
    LOGS("logs", "LOGS", LcarsColorVariant.BUTTERSCOTCH, ModuleCategory.TACTICAL),
    MODE("mode", "MODE", LcarsColorVariant.GRAY, ModuleCategory.TACTICAL)
}

enum class AlertLevel(val label: String) {
    NORMAL("CONDITION GREEN"),
    YELLOW("YELLOW ALERT"),
    RED("RED ALERT")
}

enum class SoundEffect {
    BEEP,
    ALERT,
    PHASER,
    TRANSPORTER,
    SHIELD,
    WARP,
    SCAN,
    ERROR,
    SUCCESS
}

enum class VoiceCommand {
    FIRE,
    BEAM,
    SHIELDS,
    WARP,
    SCAN,
    HAIL,
    YELLOW_ALERT,
    RED_ALERT,
    CLOAK,
    UNKNOWN
}

data class VoiceCommandResult(
    val command: VoiceCommand,
    val transcript: String
)

data class OrientationData(
    val alpha: Float = 0f,
    val beta: Float = 0f,
    val gamma: Float = 0f
)

data class SensorReadings(
    val temperature: Float = 22.4f,
    val pressure: Float = 101.32f,
    val light: Float = 480f,
    val magnetic: Float = 45.2f,
    val gravity: Float = 9.81f,
    val orientation: OrientationData = OrientationData(),
    val tempLive: Boolean = false,
    val pressureLive: Boolean = false,
    val lightLive: Boolean = false,
    val magneticLive: Boolean = false,
    val gravityLive: Boolean = false,
    val orientationLive: Boolean = false
)

enum class ServerStatus {
    CONNECTED,
    DISCONNECTED,
    CONNECTING,
    ERROR
}

data class ServerNode(
    val id: String,
    val name: String,
    val host: String,
    val port: Int = 22,
    val username: String,
    val status: ServerStatus = ServerStatus.DISCONNECTED,
    val uptime: String? = null,
    val cpu: Int = 0,
    val memory: Int = 0,
    val disk: Int = 0,
    val lastConnected: String? = null
)

data class ShieldSector(
    val name: String,
    val strength: Int
)

data class RadarContact(
    val id: String,
    val label: String,
    val angleDeg: Float,
    val distanceRatio: Float,
    val classification: String
)

data class SystemLogEntry(
    val id: String,
    val timestamp: String,
    val category: String,
    val message: String
)

// ---- Same-Wi-Fi LAN Comm Models ----
data class LanPeer(
    val id: String,
    val callsign: String,
    val ipAddress: String,
    val frequency: Float,
    val lastSeenMs: Long
)

data class CommMessage(
    val id: String,
    val timestamp: String,
    val sender: String,
    val frequency: Float,
    val text: String,
    val isOutgoing: Boolean,
    val isLan: Boolean = false
)

// ---- Poweramp-Style Local Audio Deck Models ----
enum class AudioRepeatMode(val label: String) {
    OFF("RPT OFF"),
    ALL("RPT ALL"),
    ONE("RPT ONE")
}

enum class EqPreset(val label: String, val bandFactors: List<Float>) {
    FLAT("FLAT", listOf(0f, 0f, 0f, 0f, 0f)),
    BASS_BOOST("BASS+", listOf(0.8f, 0.5f, 0.05f, -0.1f, 0.1f)),
    TREBLE("TREBLE", listOf(-0.15f, 0f, 0.2f, 0.55f, 0.8f)),
    ROCK("ROCK", listOf(0.55f, 0.25f, -0.15f, 0.35f, 0.6f)),
    ELECTRONIC("SYNTH", listOf(0.65f, 0.3f, 0.0f, 0.45f, 0.7f)),
    VOCAL("VOCAL", listOf(-0.25f, 0.15f, 0.6f, 0.45f, 0.1f)),
    STARFLEET("LCARS", listOf(0.45f, 0.15f, 0.25f, 0.4f, 0.65f))
}

data class AudioTrackItem(
    val uriString: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val formatInfo: String
)

data class EqBandState(
    val index: Int,
    val label: String,
    val centerFreqHz: Int,
    val levelDb: Float, // -12f..+12f normalized for UI
    val minDb: Float = -12f,
    val maxDb: Float = 12f
)

data class LocalAudioState(
    val queue: List<AudioTrackItem> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: AudioRepeatMode = AudioRepeatMode.OFF,
    val eqEnabled: Boolean = true,
    val activePreset: EqPreset? = EqPreset.FLAT,
    val eqBands: List<EqBandState> = listOf(
        EqBandState(0, "60Hz", 60, 0f),
        EqBandState(1, "230Hz", 230, 0f),
        EqBandState(2, "910Hz", 910, 0f),
        EqBandState(3, "3.6kHz", 3600, 0f),
        EqBandState(4, "14kHz", 14000, 0f)
    ),
    val bassBoost: Float = 0.25f, // 0f..1f
    val virtualizer: Float = 0.20f, // 0f..1f
    val preampDb: Float = 0f, // 0f..12f
    val playbackSpeed: Float = 1.0f // 0.5f..2.0f
) {
    val currentTrack: AudioTrackItem?
        get() = queue.getOrNull(currentIndex)
}

data class TrycorderUiState(
    val currentModule: TrycorderModule = TrycorderModule.SENSORS,
    val selectedCategory: ModuleCategory = ModuleCategory.ALL,
    val favoriteModuleIds: Set<String> = setOf("sensors", "spectrum", "wardrive", "maps", "netmon", "term"),
    val soundEnabled: Boolean = true,
    val isScanning: Boolean = true,
    val isRecording: Boolean = false,
    val isVoiceListening: Boolean = false,
    val lastVoiceTranscript: String? = null,
    val alertLevel: AlertLevel = AlertLevel.NORMAL,
    val cloaked: Boolean = false,
    val showSetupDialog: Boolean = false,
    val stardate: String = "78234.5",
    val statusBanner: String? = null,

    // Sensors
    val sensors: SensorReadings = SensorReadings(),

    // Comm + Same-Wi-Fi LAN
    val commFrequency: Float = 121.5f,
    val isTransmitting: Boolean = false,
    val lanEnabled: Boolean = true,
    val lanCallsign: String = "TRYCORDER-47",
    val localIpAddress: String = "0.0.0.0",
    val lanMatchFrequencyOnly: Boolean = false,
    val lanPeers: List<LanPeer> = emptyList(),
    val commMessages: List<CommMessage> = listOf(
        CommMessage(
            id = "comm-init",
            timestamp = "00:00:00",
            sender = "LCARS",
            frequency = 121.5f,
            text = "SUBSPACE & WI-FI LAN ARRAY ONLINE (UDP 47921)",
            isOutgoing = false,
            isLan = true
        )
    ),

    // Local Audio Poweramp-style Deck
    val audioState: LocalAudioState = LocalAudioState(),

    // Advanced Diagnostics, RF, Wardriving, Maps, Frequency Generator & Spectral Analyzer
    val netMon: NetMonState = NetMonState(),
    val terminal: TerminalState = TerminalState(),
    val rfScan: RfScanState = RfScanState(),
    val loraConsole: LoraConsoleState = LoraConsoleState(),
    val wardrive: WardriveState = WardriveState(),
    val maps: MapsState = MapsState(),
    val freqGen: FreqGenState = FreqGenState(),
    val spectrum: SpectrumState = SpectrumState(),

    // Shields
    val shieldStrength: Int = 75,
    val shieldsActive: Boolean = true,
    val shieldFrequency: Float = 275.3f,
    val shieldPowerDraw: Float = 42.7f,
    val shieldSectors: List<ShieldSector> = listOf(
        ShieldSector("FORE", 88),
        ShieldSector("AFT", 76),
        ShieldSector("PORT", 81),
        ShieldSector("STARBOARD", 79),
        ShieldSector("VENTRAL", 72),
        ShieldSector("DORSAL", 84)
    ),

    // Weapons (Fire)
    val phaserCharge: Int = 85,
    val torpedoCount: Int = 12,
    val targetLocked: Boolean = false,
    val targetRangeKm: Int = 45000,
    val targetBearing: String = "127 mark 4",

    // Transporter
    val transporterLocked: Boolean = true,
    val transporterProgress: Float = 0f,
    val transporterActive: Boolean = false,
    val patternBufferIntegrity: Int = 99,

    // Tractor Beam
    val tractorEngaged: Boolean = false,
    val tractorOutput: Float = 64f,

    // Motor / Warp Drive
    val warpFactor: Float = 0f,
    val warpEngaged: Boolean = false,

    // Viewscreen
    val radarContacts: List<RadarContact> = listOf(
        RadarContact("C-01", "USS DEFIANT", 42f, 0.45f, "FEDERATION"),
        RadarContact("C-02", "OUTPOST DELTA", 155f, 0.72f, "RELAY"),
        RadarContact("C-03", "ANOMALY 04", 285f, 0.58f, "SUBSPACE")
    ),

    // Server Management (MODE)
    val servers: List<ServerNode> = listOf(
        ServerNode(
            id = "1",
            name = "STARBASE-1",
            host = "192.168.1.100",
            port = 22,
            username = "admin",
            status = ServerStatus.CONNECTED,
            uptime = "45d 12h 33m",
            cpu = 42,
            memory = 68,
            disk = 85,
            lastConnected = "2026-01-24 05:00:00"
        ),
        ServerNode(
            id = "2",
            name = "OUTPOST-DELTA",
            host = "192.168.1.101",
            port = 22,
            username = "user",
            status = ServerStatus.DISCONNECTED,
            lastConnected = "2026-01-23 14:30:00"
        )
    ),
    val selectedServerId: String? = "1",

    // System Logs
    val systemLogs: List<SystemLogEntry> = listOf(
        SystemLogEntry("init-1", "00:00:00", "SYSTEM", "TRYCORDER LCARS INITIALIZED - SECTOR 001G"),
        SystemLogEntry("init-2", "00:00:01", "SENSORS", "ENVIRONMENTAL SENSOR ARRAY ONLINE")
    )
)
