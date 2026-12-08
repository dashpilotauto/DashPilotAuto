package com.dashpilotauto.app.service

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.Locale

enum class HandsFreeVoiceCommand {
    ACCEPT_OFFER,
    REJECT_OFFER,
    SEND_ARRIVAL,
    PAUSE_AUTOCLICK,
    SCAN_SCREEN
}

object VoiceCommandController {
    @Volatile
    var lastRecognizedText: String = ""
        private set

    @Volatile
    var lastTriggeredCommand: HandsFreeVoiceCommand? = null
        private set

    @Volatile
    var isListening: Boolean = false
        private set

    @Volatile
    var onAcceptOffer: (() -> Unit)? = null

    @Volatile
    var onRejectOffer: (() -> Unit)? = null

    @Volatile
    var onSendArrivalMessage: (() -> Unit)? = null

    @Volatile
    var onPauseAutoclick: (() -> Unit)? = null

    @Volatile
    var onScanScreen: (() -> Unit)? = null

    private var recognizer: SpeechRecognizer? = null

    fun parseCommand(spokenText: String): HandsFreeVoiceCommand? {
        val clean = spokenText.trim().lowercase(Locale.ROOT)
        if (clean.isBlank()) return null

        return when {
            clean.contains("aceptar") || clean.contains("accept") -> HandsFreeVoiceCommand.ACCEPT_OFFER
            clean.contains("rechazar") || clean.contains("decline") || clean.contains("reject") -> HandsFreeVoiceCommand.REJECT_OFFER
            clean.contains("llegada") || clean.contains("llegue") || clean.contains("llegué") ||
                clean.contains("camino") || clean.contains("arrived") -> HandsFreeVoiceCommand.SEND_ARRIVAL
            clean.contains("pausar") || clean.contains("pausa") || clean.contains("silencio") ||
                clean.contains("detener") || clean.contains("pause") -> HandsFreeVoiceCommand.PAUSE_AUTOCLICK
            clean.contains("escanear") || clean.contains("scan") || clean.contains("actualizar") -> HandsFreeVoiceCommand.SCAN_SCREEN
            else -> null
        }
    }

    fun executeTranscript(transcript: String): HandsFreeVoiceCommand? {
        lastRecognizedText = transcript
        if (!com.dashpilotauto.app.data.AppPrefs.voiceCommandsEnabled) return null
        val cmd = parseCommand(transcript) ?: return null
        val allowed = when (cmd) {
            HandsFreeVoiceCommand.ACCEPT_OFFER -> com.dashpilotauto.app.data.AppPrefs.voiceCmdAcceptEnabled
            HandsFreeVoiceCommand.REJECT_OFFER -> com.dashpilotauto.app.data.AppPrefs.voiceCmdRejectEnabled
            HandsFreeVoiceCommand.SEND_ARRIVAL -> com.dashpilotauto.app.data.AppPrefs.voiceCmdArrivalEnabled
            HandsFreeVoiceCommand.PAUSE_AUTOCLICK -> com.dashpilotauto.app.data.AppPrefs.voiceCmdPauseEnabled
            HandsFreeVoiceCommand.SCAN_SCREEN -> com.dashpilotauto.app.data.AppPrefs.voiceCmdScanEnabled
        }
        if (!allowed) return null
        lastTriggeredCommand = cmd
        when (cmd) {
            HandsFreeVoiceCommand.ACCEPT_OFFER -> onAcceptOffer?.invoke()
            HandsFreeVoiceCommand.REJECT_OFFER -> onRejectOffer?.invoke()
            HandsFreeVoiceCommand.SEND_ARRIVAL -> onSendArrivalMessage?.invoke()
            HandsFreeVoiceCommand.PAUSE_AUTOCLICK -> onPauseAutoclick?.invoke()
            HandsFreeVoiceCommand.SCAN_SCREEN -> {
                onScanScreen?.invoke() ?: com.dashpilotauto.app.data.AppPrefs.requestImmediateScan()
            }
        }
        return cmd
    }

    fun startListening(context: Context, localeTag: String = "es-US") {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) return
        stopListening()

        val sr = SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                isListening = true
            }

            override fun onBeginningOfSpeech() {
                isListening = true
            }

            override fun onRmsChanged(rmsdB: Float) {}

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                isListening = false
            }

            override fun onError(error: Int) {
                isListening = false
            }

            override fun onResults(results: Bundle?) {
                isListening = false
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val topMatch = matches?.firstOrNull().orEmpty()
                if (topMatch.isNotBlank()) {
                    executeTranscript(topMatch)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val partial = matches?.firstOrNull().orEmpty()
                if (partial.isNotBlank()) {
                    lastRecognizedText = partial
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }

        recognizer = sr
        isListening = true
        sr.startListening(intent)
    }

    fun stopListening() {
        isListening = false
        try {
            recognizer?.stopListening()
            recognizer?.destroy()
        } catch (_: Throwable) {
        } finally {
            recognizer = null
        }
    }
}
