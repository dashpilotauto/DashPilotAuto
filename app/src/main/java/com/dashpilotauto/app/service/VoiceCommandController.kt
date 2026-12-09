package com.dashpilotauto.app.service

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.text.Normalizer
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
    var lastStatusMessage: String = "Listo"
        private set

    @Volatile
    var hasActiveOfferDetected: Boolean = false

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
    private var appContext: Context? = null

    private fun normalizeSpokenPhrase(raw: String): String {
        val decomposed = Normalizer.normalize(raw.trim().lowercase(Locale.ROOT), Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("\\p{Mn}+"), "")
            .replace(Regex("\\p{Mn}+"), "")
            .replace(Regex("\\p{Mn}+"), "")
            .trim()
    }

    fun parseCommand(spokenText: String): HandsFreeVoiceCommand? {
        val clean = normalizeSpokenPhrase(spokenText)
        if (clean.isBlank()) return null

        val tokens = clean.split(" ").toSet()
        return when {
            tokens.any { it in setOf("aceptar", "acepta", "aceptala", "tomar", "toma", "agarra", "accept", "take") } ||
                clean.contains("aceptar orden") || clean.contains("tomar orden") || clean.contains("accept offer") ->
                HandsFreeVoiceCommand.ACCEPT_OFFER
            tokens.any { it in setOf("rechazar", "rechaza", "rechazala", "pasa", "pasar", "saltar", "decline", "reject", "skip") } ||
                clean.contains("rechazar orden") || clean.contains("decline offer") ->
                HandsFreeVoiceCommand.REJECT_OFFER
            tokens.any { it in setOf("llegada", "llegue", "camino", "arrived", "arrive") } ||
                clean.contains("en camino") || clean.contains("ya llegue") ->
                HandsFreeVoiceCommand.SEND_ARRIVAL
            tokens.any { it in setOf("pausar", "pausa", "detener", "deten", "silencio", "pause", "stop") } ->
                HandsFreeVoiceCommand.PAUSE_AUTOCLICK
            tokens.any { it in setOf("escanear", "escanea", "actualizar", "scan", "refresh") } ->
                HandsFreeVoiceCommand.SCAN_SCREEN
            else -> null
        }
    }

    fun executeTranscript(transcript: String): HandsFreeVoiceCommand? {
        lastRecognizedText = transcript
        if (!com.dashpilotauto.app.data.AppPrefs.voiceCommandsEnabled) {
            lastStatusMessage = "Voz desactivada"
            return null
        }
        val cmd = parseCommand(transcript)
        if (cmd == null) {
            lastStatusMessage = "Comando no reconocido"
            return null
        }
        val allowed = when (cmd) {
            HandsFreeVoiceCommand.ACCEPT_OFFER -> com.dashpilotauto.app.data.AppPrefs.voiceCmdAcceptEnabled
            HandsFreeVoiceCommand.REJECT_OFFER -> com.dashpilotauto.app.data.AppPrefs.voiceCmdRejectEnabled
            HandsFreeVoiceCommand.SEND_ARRIVAL -> com.dashpilotauto.app.data.AppPrefs.voiceCmdArrivalEnabled
            HandsFreeVoiceCommand.PAUSE_AUTOCLICK -> com.dashpilotauto.app.data.AppPrefs.voiceCmdPauseEnabled
            HandsFreeVoiceCommand.SCAN_SCREEN -> com.dashpilotauto.app.data.AppPrefs.voiceCmdScanEnabled
        }
        if (!allowed) {
            lastStatusMessage = "Comando bloqueado por interruptor"
            return null
        }
        if ((cmd == HandsFreeVoiceCommand.ACCEPT_OFFER || cmd == HandsFreeVoiceCommand.REJECT_OFFER) && !hasActiveOfferDetected) {
            lastStatusMessage = "Sin oferta activa en pantalla"
            return null
        }
        lastTriggeredCommand = cmd
        lastStatusMessage = "Ejecutado: ${cmd.name}"
        when (cmd) {
            HandsFreeVoiceCommand.ACCEPT_OFFER -> {
                onAcceptOffer?.invoke()
                appContext?.let { com.dashpilotauto.app.voice.VoiceCommandEngine.speakConfirmation(it, "Oferta aceptada", "Offer accepted") }
            }
            HandsFreeVoiceCommand.REJECT_OFFER -> {
                onRejectOffer?.invoke()
                appContext?.let { com.dashpilotauto.app.voice.VoiceCommandEngine.speakConfirmation(it, "Oferta rechazada", "Offer declined") }
            }
            HandsFreeVoiceCommand.SEND_ARRIVAL -> {
                onSendArrivalMessage?.invoke()
                appContext?.let { com.dashpilotauto.app.voice.VoiceCommandEngine.speakConfirmation(it, "Mensaje de llegada enviado", "Arrival message sent") }
            }
            HandsFreeVoiceCommand.PAUSE_AUTOCLICK -> {
                onPauseAutoclick?.invoke()
                appContext?.let { com.dashpilotauto.app.voice.VoiceCommandEngine.speakConfirmation(it, "Autoclick pausado", "Autoclick paused") }
            }
            HandsFreeVoiceCommand.SCAN_SCREEN -> {
                onScanScreen?.invoke() ?: com.dashpilotauto.app.data.AppPrefs.requestImmediateScan()
                appContext?.let { com.dashpilotauto.app.voice.VoiceCommandEngine.speakConfirmation(it, "Escaneando pantalla", "Scanning screen") }
            }
        }
        return cmd
    }

    fun startListening(context: Context, localeTag: String = "es-US") {
        appContext = context.applicationContext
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
