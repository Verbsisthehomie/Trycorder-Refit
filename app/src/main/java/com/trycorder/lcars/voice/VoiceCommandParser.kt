package com.trycorder.lcars.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.trycorder.lcars.model.VoiceCommand
import com.trycorder.lcars.model.VoiceCommandResult
import java.util.Locale

/**
 * Parses Star Trek voice commands (ported from client/src/services/voiceCommandService.ts)
 * and wraps Android's on-device SpeechRecognizer.
 */
object VoiceCommandParser {
    fun parse(transcript: String): VoiceCommand {
        val cleaned = transcript
            .lowercase(Locale.US)
            .trim()
            .removePrefix("computer")
            .removePrefix("trycorder")
            .removePrefix("tricorder")
            .trim()

        return when {
            cleaned.contains("fire") || cleaned.contains("phaser") || cleaned.contains("phasor") -> VoiceCommand.FIRE
            cleaned.contains("beam") || cleaned.contains("transport") || cleaned.contains("energize") -> VoiceCommand.BEAM
            cleaned.contains("shield") -> VoiceCommand.SHIELDS
            cleaned.contains("warp") -> VoiceCommand.WARP
            cleaned.contains("scan") -> VoiceCommand.SCAN
            cleaned.contains("hail") || cleaned.contains("call") -> VoiceCommand.HAIL
            cleaned.contains("yellow alert") -> VoiceCommand.YELLOW_ALERT
            cleaned.contains("red alert") -> VoiceCommand.RED_ALERT
            cleaned.contains("cloak") -> VoiceCommand.CLOAK
            else -> VoiceCommand.UNKNOWN
        }
    }
}

class AndroidVoiceController(
    private val context: Context,
    private val onResult: (VoiceCommandResult) -> Unit,
    private val onListeningChanged: (Boolean) -> Unit,
    private val onError: (String) -> Unit
) {
    private var recognizer: SpeechRecognizer? = null

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun startListening() {
        if (!isAvailable()) {
            onError("SPEECH RECOGNITION UNAVAILABLE ON DEVICE")
            onListeningChanged(false)
            return
        }

        stopListening()

        val sr = SpeechRecognizer.createSpeechRecognizer(context)
        recognizer = sr
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                onListeningChanged(true)
            }

            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                onListeningChanged(false)
            }

            override fun onError(error: Int) {
                onListeningChanged(false)
                val msg = when (error) {
                    SpeechRecognizer.ERROR_AUDIO -> "AUDIO RECORDING ERROR"
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "MICROPHONE PERMISSION DENIED"
                    SpeechRecognizer.ERROR_NO_MATCH -> "NO COMMAND RECOGNIZED"
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "VOICE INPUT TIMED OUT"
                    else -> "VOICE RECOGNITION STANDBY"
                }
                onError(msg)
            }

            override fun onResults(results: Bundle?) {
                onListeningChanged(false)
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val top = matches?.firstOrNull().orEmpty()
                if (top.isNotBlank()) {
                    onResult(
                        VoiceCommandResult(
                            command = VoiceCommandParser.parse(top),
                            transcript = top
                        )
                    )
                }
            }

            override fun onPartialResults(partialResults: Bundle?) = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.US.toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        }
        sr.startListening(intent)
    }

    fun stopListening() {
        try {
            recognizer?.stopListening()
            recognizer?.destroy()
        } catch (_: Throwable) {
        }
        recognizer = null
        onListeningChanged(false)
    }
}
