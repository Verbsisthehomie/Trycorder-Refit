package com.trycorder.lcars

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.trycorder.lcars.ui.screens.TrycorderScreen
import com.trycorder.lcars.ui.theme.TrycorderTheme
import com.trycorder.lcars.voice.AndroidVoiceController
import com.trycorder.lcars.viewmodel.TrycorderViewModel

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

            val permissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { granted ->
                if (granted) {
                    voiceController.startListening()
                } else {
                    viewModel.onVoiceError(context.getString(R.string.voice_permission_denied))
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

            TrycorderTheme(alertLevel = state.alertLevel) {
                TrycorderScreen(
                    state = state,
                    viewModel = viewModel,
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
                                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    },
                    onPickAudioFiles = {
                        audioPickerLauncher.launch(arrayOf("audio/*"))
                    }
                )
            }
        }
    }
}
