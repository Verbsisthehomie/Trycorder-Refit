package com.trycorder.lcars.model

// ---- Network Monitor Models ----
data class NetInterfaceInfo(
    val name: String,
    val ipv4: String,
    val ipv6: String?,
    val mtu: Int,
    val isUp: Boolean
)

data class DiscoveredLanHost(
    val ip: String,
    val hostname: String,
    val latencyMs: Long
)

data class NetMonState(
    val transportType: String = "CHECKING",
    val isConnected: Boolean = false,
    val isValidated: Boolean = false,
    val isUnmetered: Boolean = false,
    val linkDownMbps: Int = 0,
    val linkUpMbps: Int = 0,
    val rxRateKbps: Float = 0f,
    val txRateKbps: Float = 0f,
    val totalRxMb: Float = 0f,
    val totalTxMb: Float = 0f,
    val rxHistory: List<Float> = List(24) { 0f },
    val txHistory: List<Float> = List(24) { 0f },
    val dnsServers: List<String> = emptyList(),
    val interfaces: List<NetInterfaceInfo> = emptyList(),
    val probeTarget: String = "8.8.8.8",
    val probeResult: String = "READY",
    val isProbing: Boolean = false,
    val isSweepingLan: Boolean = false,
    val lanHosts: List<DiscoveredLanHost> = emptyList()
)

// ---- Terminal Emulator Models ----
data class TerminalLine(
    val id: String,
    val text: String,
    val isCommand: Boolean = false,
    val isError: Boolean = false
)

data class TerminalState(
    val workingDir: String = "/",
    val isRunning: Boolean = false,
    val lines: List<TerminalLine> = listOf(
        TerminalLine(
            "t-0",
            "LCARS SHELL v2.4 // ANDROID POSIX SH + NETWORK DIAGNOSTICS"
        ),
        TerminalLine(
            "t-1",
            "Type 'help' for built-in commands or run Android shell utilities (ls, ip, ping, getprop, uname, df, ps)."
        )
    ),
    val history: List<String> = emptyList()
)

// ---- Bluetooth Discovery & LoRa Scanning Models ----
data class BluetoothDeviceEntry(
    val address: String,
    val name: String,
    val rssi: Int,
    val type: String, // "BLE", "CLASSIC", "BONDED"
    val serviceUuids: List<String> = emptyList(),
    val isLoraCandidate: Boolean = false,
    val lastSeenMs: Long = System.currentTimeMillis()
)

data class UsbLoraDevice(
    val deviceName: String,
    val productName: String,
    val vendorIdHex: String,
    val productIdHex: String,
    val chipset: String
)

data class RfScanState(
    val isBtScanning: Boolean = false,
    val btAdapterEnabled: Boolean = false,
    val bluetoothDevices: List<BluetoothDeviceEntry> = emptyList(),
    val usbLoraDevices: List<UsbLoraDevice> = emptyList(),
    val loraBandRegion: String = "US 915 MHz",
    val btStatusMessage: String = "READY — TAP SCAN TO DISCOVER BLE, CLASSIC BT & LORA BRIDGES"
) {
    val loraBleNodes: List<BluetoothDeviceEntry>
        get() = bluetoothDevices.filter { it.isLoraCandidate }
}

// ---- Live LoRa / Meshtastic BLE GATT & USB-OTG Serial Console Models ----
enum class LoraConnectionMode(val label: String) {
    NONE("DISCONNECTED"),
    BLE_GATT("BLE GATT"),
    USB_SERIAL("USB-OTG SERIAL")
}

data class LoraConsoleLine(
    val id: String,
    val timestamp: String,
    val direction: String, // "RX", "TX", "SYS", "ERR"
    val text: String
)

data class LoraConsoleState(
    val mode: LoraConnectionMode = LoraConnectionMode.NONE,
    val isConnecting: Boolean = false,
    val connectedName: String = "",
    val connectedId: String = "",
    val statusText: String = "NO ACTIVE LINK — SELECT A BLE LORA NODE OR USB-OTG DEVICE",
    val rxPackets: Int = 0,
    val txPackets: Int = 0,
    val lines: List<LoraConsoleLine> = emptyList()
)

// ---- Wardriving (WiGLE.net Compatible) + Channel Analyzer + Saved Sessions ----
enum class WifiBand(val label: String) {
    BAND_24("2.4 GHz"),
    BAND_5("5 GHz"),
    BAND_6("6 GHz")
}

data class WardriveApEntry(
    val bssid: String,
    val ssid: String,
    val capabilities: String,
    val authSummary: String, // "OPEN", "WEP", "WPA", "WPA2", "WPA3"
    val frequencyMhz: Int,
    val channel: Int,
    val rssi: Int,
    val latitude: Double?,
    val longitude: Double?,
    val altitudeMeters: Double?,
    val accuracyMeters: Float?,
    val firstSeen: String,
    val lastSeen: String,
    val seenCount: Int = 1
)

data class SavedWardriveSession(
    val id: String,
    val name: String,
    val savedAt: String,
    val apCount: Int,
    val openCount: Int,
    val wpa3Count: Int,
    val centerLat: Double?,
    val centerLon: Double?,
    val accessPoints: List<WardriveApEntry>
)

enum class WardriveFilter(val label: String) {
    ALL("ALL"),
    OPEN("OPEN"),
    WPA2("WPA2"),
    WPA3("WPA3"),
    HIGH_BAND("5G/6G")
}

data class GpsTelemetry(
    val hasFix: Boolean = false,
    val latitude: Double = 37.7749,
    val longitude: Double = -122.4194,
    val altitudeMeters: Double = 0.0,
    val accuracyMeters: Float = 0f,
    val speedKmh: Float = 0f,
    val provider: String = "NO FIX"
)

data class WardriveState(
    val isActive: Boolean = false,
    val scanCount: Int = 0,
    val accessPoints: List<WardriveApEntry> = emptyList(),
    val activeFilter: WardriveFilter = WardriveFilter.ALL,
    val selectedBand: WifiBand = WifiBand.BAND_24,
    val searchQuery: String = "",
    val gps: GpsTelemetry = GpsTelemetry(),
    val savedSessions: List<SavedWardriveSession> = emptyList(),
    val loadedSessionName: String? = null,
    val statusNote: String = "TAP START WARDRIVE TO LOG WI-FI APS + GPS IN WIGLE v1.4 FORMAT"
)

// ---- Embedded Google Maps Models ----
enum class LcarsMapMode(val label: String) {
    NORMAL("DARK"),
    SATELLITE("SAT"),
    HYBRID("HYBRID"),
    TERRAIN("TERRAIN")
}

data class MapsState(
    val mapMode: LcarsMapMode = LcarsMapMode.NORMAL,
    val showWardrivePins: Boolean = true,
    val followLocation: Boolean = true
)

// ---- Precision Frequency Generator Models ----
enum class WaveformType(val label: String) {
    SINE("SINE"),
    SQUARE("SQUARE"),
    TRIANGLE("TRIANGLE"),
    SAWTOOTH("SAW")
}

data class FreqGenState(
    val isPlaying: Boolean = false,
    val frequencyHz: Float = 440f,
    val waveform: WaveformType = WaveformType.SINE,
    val amplitude: Float = 0.65f,
    val isSweeping: Boolean = false,
    val sweepStartHz: Float = 200f,
    val sweepEndHz: Float = 2000f,
    val sweepDurationSec: Int = 8,
    val sweepProgress: Float = 0f
)

// ---- Real-Time Audio FFT Spectral Analyzer & dB SPL Meter ----
data class SpectrumState(
    val isActive: Boolean = false,
    val isFrozen: Boolean = false,
    val gainBoostDb: Float = 0f, // -12..+24 dB visual floor offset
    val rmsDbfs: Float = -96f,
    val estimatedDbSpl: Float = 24f,
    val peakDbSpl: Float = 24f,
    val dominantHz: Float = 0f,
    val musicalNote: String = "--",
    val bands: List<Float> = List(48) { 0f },
    val peakHoldBands: List<Float> = List(48) { 0f },
    val waterfall: List<List<Float>> = emptyList(),
    val oscilloscope: List<Float> = List(96) { 0f },
    val statusNote: String = "STANDBY — TAP START ANALYZER FOR LIVE 2048-PT FFT & WATERFALL"
)
