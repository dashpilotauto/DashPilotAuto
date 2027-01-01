package com.dashpilotauto.app.service

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.voice.VoiceCommandEngine
import java.text.Normalizer
import java.util.Locale

enum class HandsFreeVoiceCommand {
    ACCEPT_OFFER,
    REJECT_OFFER,
    SEND_ARRIVAL,
    PAUSE_AUTOCLICK,
    SCAN_SCREEN,
    READ_OFFER,
    RESUME_AUTOCLICK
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
    var lastStatusMessage: String = "Listo • v3.24.5"
        private set

    @Volatile
    var hasActiveOfferDetected: Boolean = false

    @Volatile
    private var lastCommandExecutionMs: Long = 0L

    @Volatile
    private var isExecutingVoiceAction: Boolean = false

    @Volatile
    /** null = solicitud enviada; texto = motivo por el que no se puede ejecutar. */
    var onAcceptOffer: (() -> String?)? = null

    @Volatile
    var onRejectOffer: (() -> String?)? = null

    @Volatile
    var onSendArrivalMessage: (() -> Unit)? = null

    @Volatile
    var onPauseAutoclick: (() -> Unit)? = null

    @Volatile
    var onScanScreen: (() -> Unit)? = null

    @Volatile
    var onResumeAutoclick: (() -> Unit)? = null

    private var recognizer: SpeechRecognizer? = null
    private var appContext: Context? = null

    private fun currentAcceptedAccumulated(extraAmount: Double = 0.0): Double {
        val baseSum = AppPrefs.historyRecords.value
            .filter { it.accepted }
            .sumOf { it.payout }
        return (baseSum + extraAmount).coerceAtLeast(0.0)
    }

    private fun normalizeSpokenPhrase(raw: String): String {
        val decomposed = Normalizer.normalize(raw.trim().lowercase(Locale.ROOT), Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("\\p{Mn}+"), "")
            .trim()
    }

    private fun realOfferOnScreen(): Boolean = AppPrefs.bubbleState.value.let {
        it.hasOffer && it.phase == "ANTES" && it.verdict.startsWith("ANALISIS_REAL")
    }

    private fun decide(callback: (() -> String?)?, esRequested: String, enRequested: String) {
        // Solo se anuncia la solicitud: el resultado lo confirma la pantalla de DoorDash.
        val blocked = if (callback == null) "Servicio de accesibilidad no conectado" else callback()
        lastStatusMessage = blocked ?: esRequested
        appContext?.let {
            VoiceCommandEngine.speakConfirmation(it, blocked ?: esRequested,
                if (blocked == null) enRequested else "Not available: check DashPilot")
        }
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
            tokens.any { it in setOf("leer", "lee", "cuanto", "detalles", "read", "details") } ||
                    clean.contains("leer oferta") || clean.contains("read offer") ->
                HandsFreeVoiceCommand.READ_OFFER
            tokens.any { it in setOf("reanudar", "reanuda", "activar", "activa", "resume", "start") } ->
                HandsFreeVoiceCommand.RESUME_AUTOCLICK
            else -> null
        }
    }

    fun executeTranscript(transcript: String): HandsFreeVoiceCommand? {
        lastRecognizedText = transcript
        if (!AppPrefs.voiceCommandsEnabled) {
            lastStatusMessage = "Voz desactivada"
            return null
        }
        val cmd = parseCommand(transcript)
        if (cmd == null) {
            lastStatusMessage = "Comando no reconocido"
            return null
        }
        val allowed = when (cmd) {
            HandsFreeVoiceCommand.ACCEPT_OFFER -> AppPrefs.voiceCmdAcceptEnabled
            HandsFreeVoiceCommand.REJECT_OFFER -> AppPrefs.voiceCmdRejectEnabled
            HandsFreeVoiceCommand.SEND_ARRIVAL -> AppPrefs.voiceCmdArrivalEnabled
            HandsFreeVoiceCommand.PAUSE_AUTOCLICK -> AppPrefs.voiceCmdPauseEnabled
            HandsFreeVoiceCommand.SCAN_SCREEN -> AppPrefs.voiceCmdScanEnabled
            HandsFreeVoiceCommand.READ_OFFER -> AppPrefs.voiceCmdReadOfferEnabled
            HandsFreeVoiceCommand.RESUME_AUTOCLICK -> AppPrefs.voiceCmdResumeEnabled
        }
        if (!allowed) {
            lastStatusMessage = "Comando bloqueado por interruptor"
            return null
        }
        if ((cmd == HandsFreeVoiceCommand.ACCEPT_OFFER || cmd == HandsFreeVoiceCommand.REJECT_OFFER) &&
            !hasActiveOfferDetected && !realOfferOnScreen()) {
            lastStatusMessage = "Sin oferta activa en pantalla"
            return null
        }
        val nowMs = System.currentTimeMillis()
        if (isExecutingVoiceAction || (cmd == lastTriggeredCommand && (nowMs - lastCommandExecutionMs) < 1800L)) {
            lastStatusMessage = "Anti-choque activo: comando reciente en curso"
            return null
        }
        isExecutingVoiceAction = true
        lastCommandExecutionMs = nowMs
        try {
            lastTriggeredCommand = cmd
            lastStatusMessage = "Ejecutado: ${cmd.name}"
            when (cmd) {
                HandsFreeVoiceCommand.ACCEPT_OFFER -> decide(onAcceptOffer, "Solicitando aceptar la oferta", "Requesting to accept the offer")
                HandsFreeVoiceCommand.REJECT_OFFER -> decide(onRejectOffer, "Solicitando rechazar la oferta", "Requesting to decline the offer")
                HandsFreeVoiceCommand.SEND_ARRIVAL -> {
                    onSendArrivalMessage?.invoke()
                    appContext?.let { VoiceCommandEngine.speakConfirmation(it, "Solicitud de mensaje de llegada", "Arrival message requested") }
                }
                HandsFreeVoiceCommand.PAUSE_AUTOCLICK -> {
                    onPauseAutoclick?.invoke()
                    appContext?.let { VoiceCommandEngine.speakConfirmation(it, "Autoclick pausado", "Autoclick paused") }
                }
                HandsFreeVoiceCommand.SCAN_SCREEN -> {
                    onScanScreen?.invoke() ?: AppPrefs.requestImmediateScan()
                    appContext?.let { VoiceCommandEngine.speakConfirmation(it, "Escaneando pantalla", "Scanning screen") }
                }
                HandsFreeVoiceCommand.READ_OFFER -> {
                    val st = AppPrefs.bubbleState.value
                    val accum = currentAcceptedAccumulated(0.0)
                    if (st.hasOffer && st.payout > 0.0) {
                        val esMsg = String.format(
                            Locale("es", "US"),
                            "Oferta de %.2f dólares por %.1f millas y %d minutos. Dinero acumulado: %.2f dólares",
                            st.payout,
                            st.miles,
                            st.minutes,
                            accum
                        )
                        val enMsg = String.format(
                            Locale.US,
                            "Offer %.2f dollars for %.1f miles and %d minutes. Accumulated earnings: %.2f dollars",
                            st.payout,
                            st.miles,
                            st.minutes,
                            accum
                        )
                        appContext?.let { VoiceCommandEngine.speakConfirmation(it, esMsg, enMsg) }
                    } else {
                        val esMsg = String.format(
                            Locale("es", "US"),
                            "No hay oferta activa en pantalla. Dinero acumulado: %.2f dólares",
                            accum
                        )
                        val enMsg = String.format(
                            Locale.US,
                            "No active offer on screen. Accumulated earnings: %.2f dollars",
                            accum
                        )
                        appContext?.let { VoiceCommandEngine.speakConfirmation(it, esMsg, enMsg) }
                    }
                }
                HandsFreeVoiceCommand.RESUME_AUTOCLICK -> {
                    onResumeAutoclick?.invoke() ?: appContext?.let { ctx -> AppPrefs.setBotPaused(ctx, false) }
                    appContext?.let { VoiceCommandEngine.speakConfirmation(it, "Autoclick reanudado", "Autoclick resumed") }
                }
            }
            return cmd
        } finally {
            isExecutingVoiceAction = false
        }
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
