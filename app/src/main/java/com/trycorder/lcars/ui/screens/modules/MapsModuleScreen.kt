package com.trycorder.lcars.ui.screens.modules

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MapStyleOptions
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapType
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.rememberCameraPositionState
import com.trycorder.lcars.BuildConfig
import com.trycorder.lcars.R
import com.trycorder.lcars.model.GpsTelemetry
import com.trycorder.lcars.model.LcarsColorVariant
import com.trycorder.lcars.model.LcarsMapMode
import com.trycorder.lcars.model.MapsState
import com.trycorder.lcars.model.WardriveApEntry
import com.trycorder.lcars.ui.components.LcarsButton
import com.trycorder.lcars.ui.components.LcarsCard
import com.trycorder.lcars.ui.components.LcarsStatusChip
import com.trycorder.lcars.ui.theme.LcarsButterscotch
import com.trycorder.lcars.ui.theme.LcarsCyan
import com.trycorder.lcars.ui.theme.LcarsGold
import com.trycorder.lcars.ui.theme.LcarsMars
import com.trycorder.lcars.ui.theme.LcarsMutedText
import com.trycorder.lcars.ui.theme.LcarsStatusGreen
import java.util.Locale

private const val LCARS_DARK_MAP_STYLE_JSON = """
[
  {"elementType":"geometry","stylers":[{"color":"#080e1a"}]},
  {"elementType":"labels.text.fill","stylers":[{"color":"#8ea4c8"}]},
  {"elementType":"labels.text.stroke","stylers":[{"color":"#04070e"}]},
  {"featureType":"road","elementType":"geometry","stylers":[{"color":"#1c2842"}]},
  {"featureType":"road.highway","elementType":"geometry","stylers":[{"color":"#ff9b42"}]},
  {"featureType":"water","elementType":"geometry","stylers":[{"color":"#04182e"}]}
]
"""

@Composable
fun MapsModuleScreen(
    mapsState: MapsState,
    gps: GpsTelemetry,
    wardriveAps: List<WardriveApEntry>,
    hasLocationPermission: Boolean,
    onRequestLocation: () -> Unit,
    onSelectMapMode: (LcarsMapMode) -> Unit,
    onToggleWardrivePins: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasValidKey = remember {
        val key = BuildConfig.MAPS_API_KEY
        key.isNotBlank() && !key.contains("YOUR_GOOGLE_MAPS_API_KEY")
    }

    val targetLatLng = LatLng(gps.latitude, gps.longitude)
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(targetLatLng, if (gps.hasFix) 16f else 12f)
    }

    LaunchedEffect(gps.hasFix, gps.latitude, gps.longitude, mapsState.followLocation) {
        if (gps.hasFix && mapsState.followLocation) {
            cameraPositionState.animate(
                CameraUpdateFactory.newLatLngZoom(LatLng(gps.latitude, gps.longitude), 16f),
                600
            )
        }
    }

    val darkMapStyle = remember { MapStyleOptions(LCARS_DARK_MAP_STYLE_JSON) }

    val mapType = when (mapsState.mapMode) {
        LcarsMapMode.NORMAL -> MapType.NORMAL
        LcarsMapMode.SATELLITE -> MapType.SATELLITE
        LcarsMapMode.HYBRID -> MapType.HYBRID
        LcarsMapMode.TERRAIN -> MapType.TERRAIN
    }

    val geotaggedAps = wardriveAps.filter { it.latitude != null && it.longitude != null }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.maps_header),
                style = MaterialTheme.typography.labelMedium,
                color = LcarsCyan
            )
            LcarsStatusChip(
                label = if (gps.hasFix) "GPS LOCKED" else "DEFAULT SECTOR",
                color = if (gps.hasFix) LcarsStatusGreen else LcarsGold
            )
        }

        if (!hasValidKey) {
            LcarsCard(
                title = "MAPS API KEY REQUIRED",
                accentColor = LcarsGold
            ) {
                Text(
                    text = "Add MAPS_API_KEY in the AI Studio Secrets panel to render live Google Maps tiles. GPS telemetry and Wardrive markers are already wired.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LcarsButterscotch
                )
            }
        }

        // Map Mode Switcher
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            LcarsMapMode.entries.forEach { mode ->
                LcarsButton(
                    text = mode.label,
                    onClick = { onSelectMapMode(mode) },
                    colorVariant = LcarsColorVariant.BLUEY,
                    compact = true,
                    selected = mapsState.mapMode == mode,
                    modifier = Modifier.weight(1f),
                    testTag = "maps_mode_${mode.name.lowercase()}"
                )
            }
        }

        // Embedded Google Maps Container
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(320.dp)
                .clip(RoundedCornerShape(12.dp))
                .border(1.5.dp, LcarsCyan.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
        ) {
            GoogleMap(
                modifier = Modifier.fillMaxSize(),
                cameraPositionState = cameraPositionState,
                properties = MapProperties(
                    mapType = mapType,
                    isMyLocationEnabled = hasLocationPermission,
                    mapStyleOptions = if (mapsState.mapMode == LcarsMapMode.NORMAL) darkMapStyle else null
                ),
                uiSettings = MapUiSettings(
                    zoomControlsEnabled = true,
                    compassEnabled = true,
                    myLocationButtonEnabled = hasLocationPermission,
                    mapToolbarEnabled = true
                )
            ) {
                if (gps.hasFix) {
                    Marker(
                        state = MarkerState(position = targetLatLng),
                        title = "TRYCORDER UNIT",
                        snippet = String.format(Locale.US, "ALT %.1fm • ±%.0fm", gps.altitudeMeters, gps.accuracyMeters),
                        icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE)
                    )
                }

                if (mapsState.showWardrivePins) {
                    geotaggedAps.take(80).forEach { ap ->
                        val pos = LatLng(ap.latitude!!, ap.longitude!!)
                        val hue = when (ap.authSummary) {
                            "OPEN" -> BitmapDescriptorFactory.HUE_RED
                            "WPA3" -> BitmapDescriptorFactory.HUE_GREEN
                            else -> BitmapDescriptorFactory.HUE_ORANGE
                        }
                        Marker(
                            state = MarkerState(position = pos),
                            title = ap.ssid,
                            snippet = "${ap.authSummary} • ${ap.bssid} • ${ap.rssi} dBm (CH ${ap.channel})",
                            icon = BitmapDescriptorFactory.defaultMarker(hue)
                        )
                    }
                }
            }
        }

        // Action Controls & Coordinates Readout
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LcarsButton(
                text = if (hasLocationPermission) "LOCK GPS" else "ENABLE GPS",
                onClick = onRequestLocation,
                colorVariant = LcarsColorVariant.GOLD,
                compact = true,
                modifier = Modifier.weight(1f),
                testTag = "maps_gps_button"
            )
            LcarsButton(
                text = if (mapsState.showWardrivePins) "AP PINS: ON (${geotaggedAps.size})" else "AP PINS: OFF",
                onClick = onToggleWardrivePins,
                colorVariant = if (mapsState.showWardrivePins) LcarsColorVariant.BUTTERSCOTCH else LcarsColorVariant.GRAY,
                compact = true,
                selected = mapsState.showWardrivePins,
                modifier = Modifier.weight(1.3f),
                testTag = "maps_wardrive_pins_button"
            )
        }

        LcarsCard(
            title = "NAVIGATIONAL COORDINATES",
            accentColor = LcarsButterscotch
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("LATITUDE", style = MaterialTheme.typography.labelSmall, color = LcarsMutedText)
                    Text(
                        String.format(Locale.US, "%.6f°", gps.latitude),
                        style = MaterialTheme.typography.titleMedium,
                        color = LcarsButterscotch
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("LONGITUDE", style = MaterialTheme.typography.labelSmall, color = LcarsMutedText)
                    Text(
                        String.format(Locale.US, "%.6f°", gps.longitude),
                        style = MaterialTheme.typography.titleMedium,
                        color = LcarsCyan
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = String.format(
                    Locale.US,
                    "ALT: %.1f m  |  SPEED: %.1f km/h  |  GEOTAGGED APS: %d",
                    gps.altitudeMeters,
                    gps.speedKmh,
                    geotaggedAps.size
                ),
                style = MaterialTheme.typography.bodySmall,
                color = LcarsMutedText
            )
        }
    }
}
