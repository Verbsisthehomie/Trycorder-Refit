package com.trycorder.lcars.rf

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.Location
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Looper
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.trycorder.lcars.model.GpsTelemetry
import com.trycorder.lcars.model.WardriveApEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Real foreground Android Wi-Fi Wardriving + GPS Geotagging & WiGLE.net v1.4 CSV Exporter.
 * Uses Android WifiManager scan results + FusedLocationProviderClient foreground GPS.
 */
class WardrivingRepository(
    private val context: Context,
    private val onApsUpdated: (List<WardriveApEntry>, Int) -> Unit,
    private val onGpsUpdated: (GpsTelemetry) -> Unit,
    private val onStatusNote: (String) -> Unit
) {
    private val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private val fusedLocationClient = LocationServices.getFusedLocationProviderClient(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val apMap = LinkedHashMap<String, WardriveApEntry>()
    private var scanCount = 0
    private var latestGps = GpsTelemetry()
    private var scanLoopJob: Job? = null
    private var wifiReceiverRegistered = false
    private var gpsActive = false

    private val wigleDateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            result.lastLocation?.let { updateLocation(it) }
        }
    }

    private val wifiScanReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action == WifiManager.SCAN_RESULTS_AVAILABLE_ACTION) {
                ingestWifiScanResults()
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun startLocationTracking() {
        if (gpsActive) return
        try {
            fusedLocationClient.lastLocation.addOnSuccessListener { loc ->
                loc?.let { updateLocation(it) }
            }
            val req = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 2500L)
                .setMinUpdateIntervalMillis(1500L)
                .build()
            fusedLocationClient.requestLocationUpdates(req, locationCallback, Looper.getMainLooper())
            gpsActive = true
        } catch (_: SecurityException) {
            onStatusNote("LOCATION PERMISSION REQUIRED FOR GPS GEOTAGGING")
        } catch (_: Throwable) {
        }
    }

    fun stopLocationTracking() {
        if (!gpsActive) return
        try {
            fusedLocationClient.removeLocationUpdates(locationCallback)
        } catch (_: Throwable) {
        }
        gpsActive = false
    }

    @SuppressLint("MissingPermission")
    fun startWardrive() {
        startLocationTracking()

        if (wifiManager == null) {
            onStatusNote("WI-FI HARDWARE UNAVAILABLE")
            return
        }

        if (!wifiReceiverRegistered) {
            val filter = IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(wifiScanReceiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                context.registerReceiver(wifiScanReceiver, filter)
            }
            wifiReceiverRegistered = true
        }

        // Ingest cached scan results immediately
        ingestWifiScanResults()

        scanLoopJob?.cancel()
        scanLoopJob = scope.launch {
            while (isActive) {
                try {
                    @Suppress("DEPRECATION")
                    val started = wifiManager.startScan()
                    if (!started) {
                        // Android throttles Wi-Fi scans to 4 per 2 min; still refresh cached results
                        ingestWifiScanResults()
                        onStatusNote("WI-FI SCAN THROTTLED BY OS — REFRESHING CACHED AP TABLE")
                    } else {
                        onStatusNote("ACTIVE WARDRIVE SWEEP #${scanCount + 1} IN PROGRESS")
                    }
                } catch (_: SecurityException) {
                    onStatusNote("LOCATION PERMISSION REQUIRED FOR WI-FI WARDRIVING")
                    break
                } catch (_: Throwable) {
                }
                delay(15_000L)
            }
        }
    }

    fun stopWardrive() {
        scanLoopJob?.cancel()
        scanLoopJob = null
        if (wifiReceiverRegistered) {
            try {
                context.unregisterReceiver(wifiScanReceiver)
            } catch (_: Throwable) {
            }
            wifiReceiverRegistered = false
        }
        onStatusNote("WARDRIVE PAUSED — ${apMap.size} UNIQUE APS LOGGED")
    }

    fun clearSession() {
        synchronized(apMap) {
            apMap.clear()
            scanCount = 0
        }
        onApsUpdated(emptyList(), 0)
        onStatusNote("WARDRIVE SESSION CLEARED")
    }

    @SuppressLint("MissingPermission")
    private fun ingestWifiScanResults() {
        val results: List<ScanResult> = try {
            wifiManager?.scanResults.orEmpty()
        } catch (_: SecurityException) {
            onStatusNote("GRANT FINE LOCATION PERMISSION TO READ WI-FI APS")
            return
        } catch (_: Throwable) {
            return
        }

        val nowStr = wigleDateFormat.format(Date())
        scanCount++

        val sorted = synchronized(apMap) {
            for (sr in results) {
                val bssid = sr.BSSID?.uppercase(Locale.US) ?: continue
                val ssid = extractSsid(sr)
                val caps = sr.capabilities ?: ""
                val existing = apMap[bssid]
                val lat = if (latestGps.hasFix) latestGps.latitude else existing?.latitude
                val lon = if (latestGps.hasFix) latestGps.longitude else existing?.longitude
                val alt = if (latestGps.hasFix) latestGps.altitudeMeters else existing?.altitudeMeters
                val acc = if (latestGps.hasFix) latestGps.accuracyMeters else existing?.accuracyMeters

                apMap[bssid] = WardriveApEntry(
                    bssid = bssid,
                    ssid = ssid.ifBlank { "<HIDDEN SSID>" },
                    capabilities = caps,
                    authSummary = parseAuthSummary(caps),
                    frequencyMhz = sr.frequency,
                    channel = frequencyToChannel(sr.frequency),
                    rssi = sr.level,
                    latitude = lat,
                    longitude = lon,
                    altitudeMeters = alt,
                    accuracyMeters = acc,
                    firstSeen = existing?.firstSeen ?: nowStr,
                    lastSeen = nowStr,
                    seenCount = (existing?.seenCount ?: 0) + 1
                )
            }
            apMap.values.sortedByDescending { it.rssi }
        }
        onApsUpdated(sorted, scanCount)
    }

    private fun extractSsid(sr: ScanResult): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            sr.wifiSsid?.toString()?.trim('"') ?: ""
        } else {
            @Suppress("DEPRECATION")
            sr.SSID ?: ""
        }
    }

    private fun updateLocation(loc: Location) {
        latestGps = GpsTelemetry(
            hasFix = true,
            latitude = loc.latitude,
            longitude = loc.longitude,
            altitudeMeters = loc.altitude,
            accuracyMeters = loc.accuracy,
            speedKmh = loc.speed * 3.6f,
            provider = (loc.provider ?: "GPS").uppercase(Locale.US)
        )
        onGpsUpdated(latestGps)
    }

    fun loadAccessPoints(entries: List<WardriveApEntry>, sessionName: String) {
        synchronized(apMap) {
            apMap.clear()
            entries.forEach { apMap[it.bssid] = it }
        }
        onApsUpdated(entries.sortedByDescending { it.rssi }, scanCount)
        onStatusNote("LOADED SAVED SESSION: $sessionName (${entries.size} APS)")
    }

    /**
     * Generates an official WiGLE.net v1.4 compatible CSV file from captured Wi-Fi Access Points.
     */
    fun buildWigleCsv(): String {
        val snapshot = synchronized(apMap) { apMap.values.toList() }
        return buildWigleCsvFromEntries(snapshot)
    }

    fun buildWigleCsvFromEntries(entries: List<WardriveApEntry>): String {
        val sb = StringBuilder()
        sb.appendLine(
            "WigleWifi-1.4,appRelease=1.0,model=${Build.MODEL.replace(',', ' ')},release=${Build.VERSION.RELEASE},device=${Build.DEVICE},display=TrycorderLCARS,board=${Build.BOARD},brand=${Build.BRAND}"
        )
        sb.appendLine(
            "MAC,SSID,AuthMode,FirstSeen,Channel,RSSI,CurrentLatitude,CurrentLongitude,AltitudeMeters,AccuracyMeters,Type"
        )
        for (ap in entries) {
            val safeSsid = ap.ssid.replace(",", " ").replace("\"", "")
            val safeAuth = ap.capabilities.replace(",", " ")
            sb.appendLine(
                listOf(
                    ap.bssid,
                    safeSsid,
                    safeAuth,
                    ap.firstSeen,
                    ap.channel.toString(),
                    ap.rssi.toString(),
                    String.format(Locale.US, "%.6f", ap.latitude ?: 0.0),
                    String.format(Locale.US, "%.6f", ap.longitude ?: 0.0),
                    String.format(Locale.US, "%.1f", ap.altitudeMeters ?: 0.0),
                    String.format(Locale.US, "%.1f", ap.accuracyMeters ?: 0f),
                    "WIFI"
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    private fun parseAuthSummary(caps: String): String {
        val upper = caps.uppercase(Locale.US)
        return when {
            upper.contains("SAE") || upper.contains("WPA3") -> "WPA3"
            upper.contains("WPA2") || upper.contains("RSN") -> "WPA2"
            upper.contains("WPA") -> "WPA"
            upper.contains("WEP") -> "WEP"
            else -> "OPEN"
        }
    }

    private fun frequencyToChannel(freqMhz: Int): Int = when {
        freqMhz == 2484 -> 14
        freqMhz in 2412..2472 -> (freqMhz - 2407) / 5
        freqMhz in 5170..5825 -> (freqMhz - 5000) / 5
        freqMhz in 5955..7115 -> (freqMhz - 5950) / 5
        else -> 0
    }

    fun release() {
        stopWardrive()
        stopLocationTracking()
        scope.cancel()
    }
}
