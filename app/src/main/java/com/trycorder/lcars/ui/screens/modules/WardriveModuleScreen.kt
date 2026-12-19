package com.trycorder.lcars.ui.screens.modules

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trycorder.lcars.R
import com.trycorder.lcars.model.LcarsColorVariant
import com.trycorder.lcars.model.SavedWardriveSession
import com.trycorder.lcars.model.WardriveFilter
import com.trycorder.lcars.model.WardriveState
import com.trycorder.lcars.model.WifiBand
import com.trycorder.lcars.ui.components.BlinkingIndicatorDot
import com.trycorder.lcars.ui.components.LcarsButton
import com.trycorder.lcars.ui.components.LcarsCard
import com.trycorder.lcars.ui.components.LcarsDividerBar
import com.trycorder.lcars.ui.components.LcarsSegmentedMeter
import com.trycorder.lcars.ui.components.LcarsStatusChip
import com.trycorder.lcars.ui.theme.LcarsBorderSubtle
import com.trycorder.lcars.ui.theme.LcarsButterscotch
import com.trycorder.lcars.ui.theme.LcarsCyan
import com.trycorder.lcars.ui.theme.LcarsGold
import com.trycorder.lcars.ui.theme.LcarsMars
import com.trycorder.lcars.ui.theme.LcarsMutedText
import com.trycorder.lcars.ui.theme.LcarsPanelBg
import com.trycorder.lcars.ui.theme.LcarsSpaceWhite
import com.trycorder.lcars.ui.theme.LcarsStatusGreen
import com.trycorder.lcars.ui.theme.LcarsViolet
import java.util.Locale

@Composable
fun WardriveModuleScreen(
    wardrive: WardriveState,
    btCount: Int,
    onToggleWardrive: () -> Unit,
    onSaveSession: () -> Unit,
    onLoadSessionToMap: (SavedWardriveSession) -> Unit,
    onDeleteSession: (String) -> Unit,
    onExportWigleCsv: () -> Unit,
    onOpenOnMap: () -> Unit,
    onClearSession: () -> Unit,
    onSelectBand: (WifiBand) -> Unit,
    onSelectFilter: (WardriveFilter) -> Unit,
    onSearchChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val openCount = wardrive.accessPoints.count { it.authSummary == "OPEN" }
    val wpa3Count = wardrive.accessPoints.count { it.authSummary == "WPA3" }
    val wpa2Count = wardrive.accessPoints.count { it.authSummary == "WPA2" }

    val filteredAps = wardrive.accessPoints.filter { ap ->
        val matchesFilter = when (wardrive.activeFilter) {
            WardriveFilter.ALL -> true
            WardriveFilter.OPEN -> ap.authSummary == "OPEN"
            WardriveFilter.WPA2 -> ap.authSummary == "WPA2"
            WardriveFilter.WPA3 -> ap.authSummary == "WPA3"
            WardriveFilter.HIGH_BAND -> ap.frequencyMhz >= 5000
        }
        val q = wardrive.searchQuery.trim()
        val matchesQuery = q.isEmpty() ||
            ap.ssid.contains(q, ignoreCase = true) ||
            ap.bssid.contains(q, ignoreCase = true)
        matchesFilter && matchesQuery
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.wardrive_header),
                style = MaterialTheme.typography.labelMedium,
                color = LcarsMars
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                BlinkingIndicatorDot(color = LcarsMars, active = wardrive.isActive, fast = true)
                Spacer(modifier = Modifier.width(6.dp))
                LcarsStatusChip(
                    label = if (wardrive.isActive) "LOGGING" else "IDLE",
                    color = if (wardrive.isActive) LcarsMars else LcarsMutedText
                )
            }
        }

        // Primary Wardriving Action Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            LcarsButton(
                text = if (wardrive.isActive) "STOP WARDRIVE" else "START WARDRIVE",
                onClick = onToggleWardrive,
                colorVariant = if (wardrive.isActive) LcarsColorVariant.MARS else LcarsColorVariant.GOLD,
                modifier = Modifier.weight(1.4f),
                testTag = "wardrive_toggle_button"
            )
            LcarsButton(
                text = "SAVE LOG",
                onClick = onSaveSession,
                enabled = wardrive.accessPoints.isNotEmpty(),
                colorVariant = LcarsColorVariant.BUTTERSCOTCH,
                modifier = Modifier.weight(0.95f),
                testTag = "wardrive_save_session_button"
            )
            LcarsButton(
                text = "CSV",
                onClick = onExportWigleCsv,
                enabled = wardrive.accessPoints.isNotEmpty(),
                colorVariant = LcarsColorVariant.BLUEY,
                modifier = Modifier.weight(0.75f),
                testTag = "wardrive_export_csv_button"
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LcarsButton(
                text = "PLOT ON GOOGLE MAP",
                onClick = onOpenOnMap,
                colorVariant = LcarsColorVariant.VIOLET,
                compact = true,
                modifier = Modifier.weight(1.6f),
                testTag = "wardrive_plot_map_button"
            )
            LcarsButton(
                text = "CLEAR",
                onClick = onClearSession,
                colorVariant = LcarsColorVariant.GRAY,
                compact = true,
                modifier = Modifier.weight(0.8f),
                testTag = "wardrive_clear_button"
            )
        }

        // GPS Fix + WiGLE Stats HUD
        LcarsCard(
            title = "WIGLE TELEMETRY & GPS LOCK",
            accentColor = if (wardrive.gps.hasFix) LcarsStatusGreen else LcarsGold,
            trailingBadge = {
                LcarsStatusChip(
                    label = if (wardrive.gps.hasFix) "${wardrive.gps.provider} ±${wardrive.gps.accuracyMeters.toInt()}m" else "NO GPS FIX",
                    color = if (wardrive.gps.hasFix) LcarsStatusGreen else LcarsGold
                )
            }
        ) {
            Text(
                text = if (wardrive.gps.hasFix) {
                    String.format(
                        Locale.US,
                        "LAT %.6f • LON %.6f • ALT %.1fm • %.1f km/h",
                        wardrive.gps.latitude,
                        wardrive.gps.longitude,
                        wardrive.gps.altitudeMeters,
                        wardrive.gps.speedKmh
                    )
                } else {
                    "Awaiting foreground GPS fix — APs will still be logged and tagged once GPS locks."
                },
                style = MaterialTheme.typography.bodySmall,
                color = LcarsCyan
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                StatPill("UNIQUE APS", wardrive.accessPoints.size.toString(), LcarsButterscotch)
                StatPill("OPEN", openCount.toString(), LcarsMars)
                StatPill("WPA2", wpa2Count.toString(), LcarsCyan)
                StatPill("WPA3", wpa3Count.toString(), LcarsStatusGreen)
                StatPill("BT", btCount.toString(), LcarsViolet)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "${wardrive.statusNote} (SWEEPS: ${wardrive.scanCount})",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = LcarsMutedText
            )
        }

        // Wi-Fi 2.4 / 5 / 6 GHz Channel Congestion Analyzer
        WifiChannelAnalyzerCard(
            accessPoints = wardrive.accessPoints,
            selectedBand = wardrive.selectedBand,
            onSelectBand = onSelectBand
        )

        // Saved Wardrive Sessions & Map History (Device-Local Persistent Storage)
        LcarsCard(
            title = "SAVED WARDRIVE SESSIONS (${wardrive.savedSessions.size})",
            accentColor = LcarsGold
        ) {
            if (wardrive.savedSessions.isEmpty()) {
                Text(
                    text = "No saved sessions yet. Capture Wi-Fi APs and tap SAVE LOG to archive sessions locally for map replay or WiGLE CSV export.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LcarsMutedText
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    wardrive.savedSessions.forEach { session ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(LcarsPanelBg)
                                .border(1.dp, LcarsGold.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                                .padding(8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = session.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = LcarsGold
                                )
                                Text(
                                    text = "${session.savedAt} • ${session.apCount} APs (${session.openCount} OPEN)",
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                    color = LcarsMutedText
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                LcarsButton(
                                    text = "LOAD MAP",
                                    onClick = { onLoadSessionToMap(session) },
                                    colorVariant = LcarsColorVariant.BLUEY,
                                    compact = true,
                                    testTag = "wardrive_load_${session.id}"
                                )
                                LcarsButton(
                                    text = "DEL",
                                    onClick = { onDeleteSession(session.id) },
                                    colorVariant = LcarsColorVariant.MARS,
                                    compact = true,
                                    testTag = "wardrive_del_${session.id}"
                                )
                            }
                        }
                    }
                }
            }
        }

        // Search & Filter Bar
        OutlinedTextField(
            value = wardrive.searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text("Filter by SSID or BSSID MAC…") },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = LcarsCyan,
                unfocusedBorderColor = LcarsBorderSubtle,
                focusedTextColor = LcarsButterscotch,
                unfocusedTextColor = LcarsSpaceWhite,
                cursorColor = LcarsButterscotch
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("wardrive_search_input")
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            WardriveFilter.entries.forEach { filter ->
                LcarsButton(
                    text = filter.label,
                    onClick = { onSelectFilter(filter) },
                    colorVariant = LcarsColorVariant.BLUEY,
                    compact = true,
                    selected = wardrive.activeFilter == filter,
                    testTag = "wardrive_filter_${filter.name.lowercase()}"
                )
            }
        }

        LcarsDividerBar(primaryColor = LcarsMars, secondaryColor = LcarsGold)

        // Discovered Access Points Table
        LcarsCard(
            title = "CAPTURED ACCESS POINTS (${filteredAps.size})",
            accentColor = LcarsButterscotch
        ) {
            if (filteredAps.isEmpty()) {
                Text(
                    text = "No matching Wi-Fi networks captured yet. Tap START WARDRIVE and grant foreground location permission.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LcarsMutedText
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    filteredAps.take(60).forEach { ap ->
                        val authColor = when (ap.authSummary) {
                            "OPEN" -> LcarsMars
                            "WEP" -> LcarsGold
                            "WPA3" -> LcarsStatusGreen
                            else -> LcarsCyan
                        }
                        val sigFrac = ((ap.rssi + 100f) / 65f).coerceIn(0.05f, 1f)

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(LcarsPanelBg)
                                .border(1.dp, authColor.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                                .padding(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = ap.ssid,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = LcarsButterscotch,
                                    modifier = Modifier.weight(1f)
                                )
                                LcarsStatusChip(
                                    label = "${ap.authSummary} • CH ${ap.channel}",
                                    color = authColor
                                )
                            }
                            Text(
                                text = "${ap.bssid} • ${ap.frequencyMhz} MHz • ${ap.rssi} dBm • Seen x${ap.seenCount}",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                color = LcarsMutedText
                            )
                            if (ap.latitude != null && ap.longitude != null) {
                                Text(
                                    text = String.format(Locale.US, "GPS: %.5f, %.5f", ap.latitude, ap.longitude),
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                    color = LcarsStatusGreen
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            LcarsSegmentedMeter(
                                fraction = sigFrac,
                                activeColor = authColor,
                                peakColor = LcarsStatusGreen,
                                segments = 14,
                                height = 6.dp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatPill(label: String, value: String, color: androidx.compose.ui.graphics.Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = color
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            color = LcarsMutedText
        )
    }
}
