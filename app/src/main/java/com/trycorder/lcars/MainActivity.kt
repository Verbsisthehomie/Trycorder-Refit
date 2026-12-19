package com.trycorder.lcars

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.trycorder.lcars.ui.screens.TrycorderScreen
import com.trycorder.lcars.ui.theme.TrycorderTheme
import com.trycorder.lcars.voice.AndroidVoiceController
import com.trycorder.lcars.viewmodel.TrycorderViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        setContent {
            val viewModel: TrycorderViewModel = viewModel()
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val context = LocalContext.current

            var hasLocationPermission by remember {
                mutableStateOf(
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.ACCESS_FINE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED
                )
            }
            var pendingWardriveAfterLocation by remember { mutableStateOf(false) }
            var pendingBleConnectTarget by remember { mutableStateOf<Pair<String, String>?>(null) }

            LaunchedEffect(hasLocationPermission) {
                if (hasLocationPermission) {
                    viewModel.startGpsTracking()
                }
            }

            val voiceController = remember(context, viewModel) {
                AndroidVoiceController(
                    context = context,
                    onResult = { result -> viewModel.handleVoiceCommand(result) },
                    onListeningChanged = { listening -> viewModel.setVoiceListening(listening) },
                    onError = { error -> viewModel.onVoiceError(error) }
                )
            }

            DisposableEffect(voiceController) {
                onDispose { voiceController.stopListening() }
            }

            val voicePermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { granted ->
                if (granted) {
                    voiceController.startListening()
                } else {
                    viewModel.onVoiceError(context.getString(R.string.voice_permission_denied))
                }
            }

            val spectrumMicPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { granted ->
                if (granted) {
                    viewModel.startSpectrumAnalyzer()
                } else {
                    viewModel.notifyPermissionNotice(context.getString(R.string.perm_spectrum_mic_denied))
                }
            }

            val btScanPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions()
            ) { results ->
                val allGranted = results.values.all { it }
                if (allGranted) {
                    val pending = pendingBleConnectTarget
                    if (pending != null) {
                        pendingBleConnectTarget = null
                        viewModel.connectBleLoraNode(pending.first, pending.second)
                    } else {
                        viewModel.startRfScan()
                    }
                } else {
                    pendingBleConnectTarget = null
                    viewModel.notifyPermissionNotice(context.getString(R.string.perm_bt_denied))
                }
            }

            val locationPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions()
            ) { results ->
                val granted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                    results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
                hasLocationPermission = granted
                if (granted) {
                    viewModel.startGpsTracking()
                    if (pendingWardriveAfterLocation) {
                        pendingWardriveAfterLocation = false
                        viewModel.startWardrive()
                    }
                } else {
                    pendingWardriveAfterLocation = false
                    viewModel.notifyPermissionNotice(context.getString(R.string.perm_location_denied))
                }
            }

            // Zero-permission SAF multi-file audio picker for Poweramp-style Local Audio Deck
            val audioPickerLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenMultipleDocuments()
            ) { uris ->
                if (uris.isNotEmpty()) {
                    uris.forEach { uri ->
                        try {
                            context.contentResolver.takePersistableUriPermission(
                                uri,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION
                            )
                        } catch (_: Throwable) {
                        }
                    }
                    viewModel.addLocalAudioTracks(uris)
                }
            }

            // Zero-permission SAF document creator for WiGLE.net v1.4 CSV export
            val wigleExportLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("text/csv")
            ) { uri ->
                if (uri != null) {
                    try {
                        val csv = viewModel.buildWigleCsv()
                        context.contentResolver.openOutputStream(uri)?.use { stream ->
                            stream.write(csv.toByteArray(Charsets.UTF_8))
                            stream.flush()
                        }
                        viewModel.notifyExportResult(
                            context.getString(R.string.wigle_export_success),
                            success = true
                        )
                    } catch (_: Throwable) {
                        viewModel.notifyExportResult(
                            context.getString(R.string.wigle_export_failed),
                            success = false
                        )
                    }
                }
            }

            val requiredBtPermissions = remember {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    arrayOf(
                        Manifest.permission.BLUETOOTH_SCAN,
                        Manifest.permission.BLUETOOTH_CONNECT,
                        Manifest.permission.ACCESS_FINE_LOCATION
                    )
                } else {
                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
                }
            }

            TrycorderTheme(alertLevel = state.alertLevel) {
                TrycorderScreen(
                    state = state,
                    viewModel = viewModel,
                    hasLocationPermission = hasLocationPermission,
                    onVoiceTrigger = {
                        if (state.isVoiceListening) {
                            voiceController.stopListening()
                        } else {
                            val hasPerm = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (hasPerm) {
                                voiceController.startListening()
                            } else {
                                voicePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    },
                    onPickAudioFiles = {
                        audioPickerLauncher.launch(arrayOf("audio/*"))
                    },
                    onRequestBluetoothScan = {
                        pendingBleConnectTarget = null
                        val allGranted = requiredBtPermissions.all { perm ->
                            ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
                        }
                        if (allGranted) {
                            viewModel.startRfScan()
                        } else {
                            btScanPermissionLauncher.launch(requiredBtPermissions)
                        }
                    },
                    onConnectBleLora = { address, name ->
                        val allGranted = requiredBtPermissions.all { perm ->
                            ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
                        }
                        if (allGranted) {
                            viewModel.connectBleLoraNode(address, name)
                        } else {
                            pendingBleConnectTarget = address to name
                            btScanPermissionLauncher.launch(requiredBtPermissions)
                        }
                    },
                    onRequestWardriveToggle = {
                        if (state.wardrive.isActive) {
                            viewModel.stopWardrive()
                        } else if (hasLocationPermission) {
                            viewModel.startWardrive()
                        } else {
                            pendingWardriveAfterLocation = true
                            locationPermissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        }
                    },
                    onRequestLocationPermission = {
                        if (hasLocationPermission) {
                            viewModel.startGpsTracking()
                        } else {
                            pendingWardriveAfterLocation = false
                            locationPermissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        }
                    },
                    onExportWigleCsv = {
                        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                        wigleExportLauncher.launch("trycorder_wigle_$stamp.csv")
                    },
                    onToggleSpectrumAnalyzer = {
                        if (state.spectrum.isActive) {
                            viewModel.stopSpectrumAnalyzer()
                        } else {
                            val hasMic = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (hasMic) {
                                viewModel.startSpectrumAnalyzer()
                            } else {
                                spectrumMicPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    }
                )
            }
        }
    }
}
