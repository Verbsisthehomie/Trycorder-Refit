package com.trycorder.lcars.data

import android.content.Context
import com.trycorder.lcars.model.SavedWardriveSession
import com.trycorder.lcars.model.ServerNode
import com.trycorder.lcars.model.ServerStatus
import com.trycorder.lcars.model.SystemLogEntry
import com.trycorder.lcars.model.WardriveApEntry
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Device-local JSON persistence inside Android's private app storage (context.filesDir).
 * Persists Saved Wardrive Sessions (for reload onto Maps & WiGLE export), custom servers,
 * system logs, and pinned LCARS favorite modules across app restarts without requiring storage permissions.
 */
class LocalPersistenceRepository(context: Context) {

    private val dir: File = context.filesDir
    private val sessionsFile = File(dir, "lcars_wardrive_sessions.json")
    private val serversFile = File(dir, "lcars_servers.json")
    private val logsFile = File(dir, "lcars_logs.json")
    private val favoritesFile = File(dir, "lcars_favorites.json")

    // ---- Saved Wardrive Sessions ----
    fun loadWardriveSessions(): List<SavedWardriveSession> {
        if (!sessionsFile.exists()) return emptyList()
        return try {
            val arr = JSONArray(sessionsFile.readText(Charsets.UTF_8))
            val out = mutableListOf<SavedWardriveSession>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val apsArr = obj.optJSONArray("accessPoints") ?: JSONArray()
                val aps = mutableListOf<WardriveApEntry>()
                for (j in 0 until apsArr.length()) {
                    val a = apsArr.getJSONObject(j)
                    aps.add(
                        WardriveApEntry(
                            bssid = a.optString("bssid"),
                            ssid = a.optString("ssid"),
                            capabilities = a.optString("capabilities"),
                            authSummary = a.optString("authSummary", "OPEN"),
                            frequencyMhz = a.optInt("frequencyMhz", 2412),
                            channel = a.optInt("channel", 1),
                            rssi = a.optInt("rssi", -75),
                            latitude = if (a.has("lat") && !a.isNull("lat")) a.getDouble("lat") else null,
                            longitude = if (a.has("lon") && !a.isNull("lon")) a.getDouble("lon") else null,
                            altitudeMeters = if (a.has("alt") && !a.isNull("alt")) a.getDouble("alt") else null,
                            accuracyMeters = if (a.has("acc") && !a.isNull("acc")) a.getDouble("acc").toFloat() else null,
                            firstSeen = a.optString("firstSeen"),
                            lastSeen = a.optString("lastSeen"),
                            seenCount = a.optInt("seenCount", 1)
                        )
                    )
                }
                out.add(
                    SavedWardriveSession(
                        id = obj.optString("id"),
                        name = obj.optString("name"),
                        savedAt = obj.optString("savedAt"),
                        apCount = obj.optInt("apCount", aps.size),
                        openCount = obj.optInt("openCount", 0),
                        wpa3Count = obj.optInt("wpa3Count", 0),
                        centerLat = if (obj.has("centerLat") && !obj.isNull("centerLat")) obj.getDouble("centerLat") else null,
                        centerLon = if (obj.has("centerLon") && !obj.isNull("centerLon")) obj.getDouble("centerLon") else null,
                        accessPoints = aps
                    )
                )
            }
            out
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun saveWardriveSessions(sessions: List<SavedWardriveSession>) {
        try {
            val arr = JSONArray()
            sessions.take(30).forEach { s ->
                val apsArr = JSONArray()
                s.accessPoints.forEach { ap ->
                    apsArr.put(
                        JSONObject().apply {
                            put("bssid", ap.bssid)
                            put("ssid", ap.ssid)
                            put("capabilities", ap.capabilities)
                            put("authSummary", ap.authSummary)
                            put("frequencyMhz", ap.frequencyMhz)
                            put("channel", ap.channel)
                            put("rssi", ap.rssi)
                            if (ap.latitude != null) put("lat", ap.latitude)
                            if (ap.longitude != null) put("lon", ap.longitude)
                            if (ap.altitudeMeters != null) put("alt", ap.altitudeMeters)
                            if (ap.accuracyMeters != null) put("acc", ap.accuracyMeters.toDouble())
                            put("firstSeen", ap.firstSeen)
                            put("lastSeen", ap.lastSeen)
                            put("seenCount", ap.seenCount)
                        }
                    )
                }
                arr.put(
                    JSONObject().apply {
                        put("id", s.id)
                        put("name", s.name)
                        put("savedAt", s.savedAt)
                        put("apCount", s.apCount)
                        put("openCount", s.openCount)
                        put("wpa3Count", s.wpa3Count)
                        if (s.centerLat != null) put("centerLat", s.centerLat)
                        if (s.centerLon != null) put("centerLon", s.centerLon)
                        put("accessPoints", apsArr)
                    }
                )
            }
            sessionsFile.writeText(arr.toString(), Charsets.UTF_8)
        } catch (_: Throwable) {
        }
    }

    // ---- Custom Servers ----
    fun loadServers(): List<ServerNode>? {
        if (!serversFile.exists()) return null
        return try {
            val arr = JSONArray(serversFile.readText(Charsets.UTF_8))
            val out = mutableListOf<ServerNode>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(
                    ServerNode(
                        id = o.optString("id"),
                        name = o.optString("name"),
                        host = o.optString("host"),
                        port = o.optInt("port", 22),
                        username = o.optString("username"),
                        status = ServerStatus.DISCONNECTED,
                        lastConnected = o.optString("lastConnected").ifBlank { null }
                    )
                )
            }
            out.takeIf { it.isNotEmpty() }
        } catch (_: Throwable) {
            null
        }
    }

    fun saveServers(servers: List<ServerNode>) {
        try {
            val arr = JSONArray()
            servers.forEach { s ->
                arr.put(
                    JSONObject().apply {
                        put("id", s.id)
                        put("name", s.name)
                        put("host", s.host)
                        put("port", s.port)
                        put("username", s.username)
                        put("lastConnected", s.lastConnected ?: "")
                    }
                )
            }
            serversFile.writeText(arr.toString(), Charsets.UTF_8)
        } catch (_: Throwable) {
        }
    }

    // ---- System Logs ----
    fun loadLogs(): List<SystemLogEntry>? {
        if (!logsFile.exists()) return null
        return try {
            val arr = JSONArray(logsFile.readText(Charsets.UTF_8))
            val out = mutableListOf<SystemLogEntry>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(
                    SystemLogEntry(
                        id = o.optString("id"),
                        timestamp = o.optString("timestamp"),
                        category = o.optString("category"),
                        message = o.optString("message")
                    )
                )
            }
            out.takeIf { it.isNotEmpty() }
        } catch (_: Throwable) {
            null
        }
    }

    fun saveLogs(logs: List<SystemLogEntry>) {
        try {
            val arr = JSONArray()
            logs.take(60).forEach { l ->
                arr.put(
                    JSONObject().apply {
                        put("id", l.id)
                        put("timestamp", l.timestamp)
                        put("category", l.category)
                        put("message", l.message)
                    }
                )
            }
            logsFile.writeText(arr.toString(), Charsets.UTF_8)
        } catch (_: Throwable) {
        }
    }

    // ---- Pinned Favorite Modules ----
    fun loadFavoriteModuleIds(): Set<String>? {
        if (!favoritesFile.exists()) return null
        return try {
            val arr = JSONArray(favoritesFile.readText(Charsets.UTF_8))
            val set = mutableSetOf<String>()
            for (i in 0 until arr.length()) {
                set.add(arr.getString(i))
            }
            set.takeIf { it.isNotEmpty() }
        } catch (_: Throwable) {
            null
        }
    }

    fun saveFavoriteModuleIds(ids: Set<String>) {
        try {
            val arr = JSONArray()
            ids.forEach { arr.put(it) }
            favoritesFile.writeText(arr.toString(), Charsets.UTF_8)
        } catch (_: Throwable) {
        }
    }
}
