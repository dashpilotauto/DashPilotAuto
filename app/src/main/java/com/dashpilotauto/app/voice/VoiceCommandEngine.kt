package com.dashpilotauto.app.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.text.Normalizer
import java.util.Locale

enum class AutomationDecisionMode {
    FILTERS,
    VOICE_COMMANDS
}

enum class VoiceIntentAction {
    ACCEPT_ORDER,
    REJECT_ORDER,
    SEND_QUICK_TEXT_1,
    SEND_QUICK_TEXT_2,
    SEND_QUICK_TEXT_3,
    SEND_QUICK_TEXT_ARRIVING,
    SEND_QUICK_TEXT_DELIVERED,
    READ_CURRENT_OFFER,
    EXPAND_BUBBLE,
    HIDE_BUBBLE,
    PAUSE_PILOT,
    RESUME_PILOT,
    SWITCH_TO_VOICE_MODE,
    SWITCH_TO_FILTER_MODE,
    UNRECOGNIZED
}

data class VoiceExecutionEvent(
    val id: Long = System.currentTimeMillis(),
    val spokenText: String,
    val action: VoiceIntentAction,
    val executed: Boolean,
    val guardReason: String,
    val resolvedQuickMessage: String? = null
)

object VoiceCommandEngine {
    private const val PREFS_NAME = "dashpilot_voice_prefs_v046"
    private const val KEY_MODE = "decision_mode"
    private const val KEY_VOICE_FEEDBACK = "voice_tts_feedback"
    private const val KEY_AUTO_LISTEN_ON_OFFER = "auto_listen_on_offer"

    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var keepListening = false

    private val _decisionMode = MutableStateFlow(AutomationDecisionMode.FILTERS)
    val decisionMode: StateFlow<AutomationDecisionMode> = _decisionMode

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening

    private val _lastTranscript = MutableStateFlow("")
    val lastTranscript: StateFlow<String> = _lastTranscript

    private val _lastExecution = MutableStateFlow<VoiceExecutionEvent?>(null)
    val lastExecution: StateFlow<VoiceExecutionEvent?> = _lastExecution

    private val _voiceFeedbackEnabled = MutableStateFlow(true)
    val voiceFeedbackEnabled: StateFlow<Boolean> = _voiceFeedbackEnabled

    private val _autoListenOnOffer = MutableStateFlow(true)
    val autoListenOnOffer: StateFlow<Boolean> = _autoListenOnOffer

    // Callbacks conectables al servicio de accesibilidad, burbuja y simulador
    var onExecuteAcceptOrder: (() -> Boolean)? = null
    var onExecuteRejectOrder: (() -> Boolean)? = null
    var onExecuteSendCustomerText: ((slotIndex: Int, resolvedText: String) -> Boolean)? = null
    var onReadCurrentOfferSummary: (() -> String?)? = null
    var onBubbleControlCommand: ((VoiceIntentAction) -> Boolean)? = null
    var hasActiveOrderOnScreen: (() -> Boolean)? = null

    fun init(context: Context) {
        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedMode = prefs.getString(KEY_MODE, AutomationDecisionMode.FILTERS.name)
        _decisionMode.value = runCatching {
            AutomationDecisionMode.valueOf(savedMode ?: AutomationDecisionMode.FILTERS.name)
        }.getOrDefault(AutomationDecisionMode.FILTERS)

        _voiceFeedbackEnabled.value = prefs.getBoolean(KEY_VOICE_FEEDBACK, true)
        _autoListenOnOffer.value = prefs.getBoolean(KEY_AUTO_LISTEN_ON_OFFER, true)

        if (tts == null) {
            tts = TextToSpeech(appCtx) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    tts?.language = Locale("es", "US")
                    ttsReady = true
                }
            }
        }
    }

    fun setDecisionMode(context: Context, mode: AutomationDecisionMode) {
        _decisionMode.value = mode
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_MODE, mode.name)
            .apply()
    }

    fun setVoiceFeedbackEnabled(context: Context, enabled: Boolean) {
        _voiceFeedbackEnabled.value = enabled
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_VOICE_FEEDBACK, enabled)
            .apply()
    }

    fun setAutoListenOnOffer(context: Context, enabled: Boolean) {
        _autoListenOnOffer.value = enabled
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTO_LISTEN_ON_OFFER, enabled)
            .apply()
    }

    fun hasMicrophonePermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun speakIfEnabled(text: String) {
        if (!_voiceFeedbackEnabled.value || !ttsReady) return
        mainHandler.post {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "dp_voice_${System.currentTimeMillis()}")
        }
    }

    fun startListening(context: Context) {
        val appCtx = context.applicationContext
        init(appCtx)
        if (!hasMicrophonePermission(appCtx)) {
            _lastExecution.value = VoiceExecutionEvent(
                spokenText = "",
                action = VoiceIntentAction.UNRECOGNIZED,
                executed = false,
                guardReason = "Permiso de micrófono no concedido. Actívalo en la pestaña Permisos."
            )
            return
        }
        keepListening = true
        mainHandler.post { startRecognizerInternal(appCtx) }
    }

    fun stopListening() {
        keepListening = false
        _isListening.value = false
        mainHandler.post {
            runCatching {
                speechRecognizer?.stopListening()
                speechRecognizer?.cancel()
                speechRecognizer?.destroy()
            }
            speechRecognizer = null
        }
    }

    private fun startRecognizerInternal(appCtx: Context) {
        if (!keepListening) return
        if (!SpeechRecognizer.isRecognitionAvailable(appCtx)) {
            _isListening.value = false
            _lastExecution.value = VoiceExecutionEvent(
                spokenText = "",
                action = VoiceIntentAction.UNRECOGNIZED,
                executed = false,
                guardReason = "Reconocimiento de voz del sistema no disponible en este dispositivo."
            )
            return
        }

        runCatching { speechRecognizer?.destroy() }
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(appCtx).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _isListening.value = true
                }

                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}

                override fun onError(error: Int) {
                    _isListening.value = false
                    if (keepListening) {
                        mainHandler.postDelayed({ startRecognizerInternal(appCtx) }, 450L)
                    }
                }

                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                    val best = matches.firstOrNull().orEmpty()
                    if (best.isNotBlank()) {
                        _lastTranscript.value = best
                        processSpokenCommand(appCtx, best, isSimulation = false)
                    }
                    if (keepListening) {
                        mainHandler.postDelayed({ startRecognizerInternal(appCtx) }, 300L)
                    } else {
                        _isListening.value = false
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    if (partial.isNotBlank()) {
                        _lastTranscript.value = partial
                        val quickAction = classifyIntent(partial)
                        if (quickAction == VoiceIntentAction.ACCEPT_ORDER || quickAction == VoiceIntentAction.REJECT_ORDER) {
                            processSpokenCommand(appCtx, partial, isSimulation = false)
                        }
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-US")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }
        runCatching { speechRecognizer?.startListening(intent) }
    }

    private fun normalize(raw: String): String {
        val decomposed = Normalizer.normalize(raw.lowercase(Locale.US), Normalizer.Form.NFD)
        return decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "").trim()
    }

    fun classifyIntent(rawSpoken: String): VoiceIntentAction {
        val text = normalize(rawSpoken)
        if (text.isBlank()) return VoiceIntentAction.UNRECOGNIZED

        // Cambio de modo
        if (text.contains("modo voz") || text.contains("usar voz") || text.contains("comando de voz")) {
            return VoiceIntentAction.SWITCH_TO_VOICE_MODE
        }
        if (text.contains("modo filtro") || text.contains("usar filtro") || text.contains("por parametros")) {
            return VoiceIntentAction.SWITCH_TO_FILTER_MODE
        }

        // Textos rápidos al cliente (Mensaje 1, 2, 3, Llegando, Entregado)
        if (
            text.contains("mensaje 2") || text.contains("segundo mensaje") ||
            text.contains("texto 2") || text.contains("segundo texto") ||
            text.contains("mensaje dos") || text.contains("texto dos")
        ) {
            return VoiceIntentAction.SEND_QUICK_TEXT_2
        }
        if (
            text.contains("mensaje 3") || text.contains("tercer mensaje") ||
            text.contains("texto 3") || text.contains("tercer texto") ||
            text.contains("mensaje tres") || text.contains("texto tres")
        ) {
            return VoiceIntentAction.SEND_QUICK_TEXT_3
        }
        if (
            text.contains("mensaje 1") || text.contains("primer mensaje") ||
            text.contains("texto 1") || text.contains("primer texto") ||
            text.contains("mensaje uno") || text.contains("texto uno") ||
            text.contains("enviar mensaje") || text.contains("mensaje al cliente")
        ) {
            return VoiceIntentAction.SEND_QUICK_TEXT_1
        }
        if (text.contains("llegando") || text.contains("en camino") || text.contains("ya llegue")) {
            return VoiceIntentAction.SEND_QUICK_TEXT_ARRIVING
        }
        if (text.contains("entregado") || text.contains("listo afuera") || text.contains("en la puerta")) {
            return VoiceIntentAction.SEND_QUICK_TEXT_DELIVERED
        }

        // Lectura de oferta actual
        if (text.contains("leer oferta") || text.contains("cuanto paga") || text.contains("que orden es")) {
            return VoiceIntentAction.READ_CURRENT_OFFER
        }

        // Controles de burbuja / piloto
        if (text.contains("expandir burbuja") || text.contains("abrir burbuja")) return VoiceIntentAction.EXPAND_BUBBLE
        if (text.contains("ocultar burbuja") || text.contains("cerrar burbuja")) return VoiceIntentAction.HIDE_BUBBLE
        if (text.contains("pausar") || text.contains("detener")) return VoiceIntentAction.PAUSE_PILOT
        if (text.contains("reanudar") || text.contains("continuar")) return VoiceIntentAction.RESUME_PILOT

        // Rechazar oferta
        val rejectTokens = listOf("rechaz", "declin", "quitar", "pasala", "no la quiero", "no aceptar", "skip", "reject", "decline")
        if (rejectTokens.any { text.contains(it) } || text == "no" || text == "pasa") {
            return VoiceIntentAction.REJECT_ORDER
        }

        // Aceptar oferta
        val acceptTokens = listOf("acept", "agarra", "tomar", "tomala", "cogela", "dale", "accept", "take")
        if (acceptTokens.any { text.contains(it) } || text == "si") {
            return VoiceIntentAction.ACCEPT_ORDER
        }

        return VoiceIntentAction.UNRECOGNIZED
    }

    fun resolveEditedQuickText(context: Context, slotIndex: Int): String {
        val candidateFiles = listOf(
            "dashpilot_quick_texts",
            "dashpilot_messages_prefs",
            "dashfilter2_prefs",
            "dashpilot_prefs"
        )
        val defaultTemplates = mapOf(
            1 to "Hola, ya recogí tu pedido y voy en camino. ¡Muchas bendiciones!",
            2 to "Hola, estoy llegando a tu ubicación. ¿Podrías confirmarme el código de acceso o edificio si aplica?",
            3 to "Tu pedido ya fue entregado en la puerta. ¡Que lo disfrutes y muchas bendiciones!",
            4 to "Voy en camino hacia tu dirección con tu orden.",
            5 to "Pedido entregado en la puerta. ¡Gracias!"
        )

        for (prefName in candidateFiles) {
            val prefs = context.getSharedPreferences(prefName, Context.MODE_PRIVATE)
            val keysToTry = listOf(
                "quick_text_$slotIndex",
                "mensaje_$slotIndex",
                "texto_$slotIndex",
                "quick_message_$slotIndex"
            )
            for (k in keysToTry) {
                val found = prefs.getString(k, null)
                if (!found.isNullOrBlank()) return found
            }
        }
        return defaultTemplates[slotIndex] ?: defaultTemplates.getValue(1)
    }

    fun processSpokenCommand(
        context: Context,
        spokenText: String,
        isSimulation: Boolean = false,
        simulatedHasOrder: Boolean = false,
        onSimulatedAccept: (() -> Unit)? = null,
        onSimulatedReject: (() -> Unit)? = null,
        onSimulatedQuickText: ((Int, String) -> Unit)? = null
    ): VoiceExecutionEvent {
        _lastTranscript.value = spokenText
        val action = classifyIntent(spokenText)

        if (action == VoiceIntentAction.UNRECOGNIZED) {
            val ev = VoiceExecutionEvent(
                spokenText = spokenText,
                action = action,
                executed = false,
                guardReason = "Patrón no reconocido: no se realizó ninguna pulsación en pantalla."
            )
            _lastExecution.value = ev
            return ev
        }

        if (action == VoiceIntentAction.SWITCH_TO_VOICE_MODE) {
            setDecisionMode(context, AutomationDecisionMode.VOICE_COMMANDS)
            speakIfEnabled("Modo comandos de voz activado")
            val ev = VoiceExecutionEvent(spokenText = spokenText, action = action, executed = true, guardReason = "Modo cambiado a Comandos de Voz.")
            _lastExecution.value = ev
            return ev
        }

        if (action == VoiceIntentAction.SWITCH_TO_FILTER_MODE) {
            setDecisionMode(context, AutomationDecisionMode.FILTERS)
            speakIfEnabled("Modo filtros activado")
            val ev = VoiceExecutionEvent(spokenText = spokenText, action = action, executed = true, guardReason = "Modo cambiado a Filtros y Parámetros.")
            _lastExecution.value = ev
            return ev
        }

        when (action) {
            VoiceIntentAction.ACCEPT_ORDER -> {
                if (isSimulation) {
                    if (!simulatedHasOrder) {
                        val ev = VoiceExecutionEvent(spokenText = spokenText, action = action, executed = false, guardReason = "Guardia activa: no hay orden simulada en pantalla.")
                        _lastExecution.value = ev
                        return ev
                    }
                    onSimulatedAccept?.invoke()
                    speakIfEnabled("Orden simulada aceptada")
                    val ev = VoiceExecutionEvent(spokenText = spokenText, action = action, executed = true, guardReason = "Orden simulada aceptada por comando de voz.")
                    _lastExecution.value = ev
                    return ev
                }

                val orderVisible = hasActiveOrderOnScreen?.invoke() ?: false
                if (!orderVisible) {
                    val ev = VoiceExecutionEvent(
                        spokenText = spokenText,
                        action = action,
                        executed = false,
                        guardReason = "Guardia anti-error: no se detectó oferta activa en pantalla, pulsación cancelada."
                    )
                    _lastExecution.value = ev
                    return ev
                }

                val ok = onExecuteAcceptOrder?.invoke() ?: false
                if (ok) speakIfEnabled("Orden aceptada")
                val ev = VoiceExecutionEvent(
                    spokenText = spokenText,
                    action = action,
                    executed = ok,
                    guardReason = if (ok) "Oferta aceptada mediante comando de voz." else "No se localizó el botón Aceptar de forma segura."
                )
                _lastExecution.value = ev
                return ev
            }

            VoiceIntentAction.REJECT_ORDER -> {
                if (isSimulation) {
                    if (!simulatedHasOrder) {
                        val ev = VoiceExecutionEvent(spokenText = spokenText, action = action, executed = false, guardReason = "Guardia activa: no hay orden simulada en pantalla.")
                        _lastExecution.value = ev
                        return ev
                    }
                    onSimulatedReject?.invoke()
                    speakIfEnabled("Orden simulada rechazada")
                    val ev = VoiceExecutionEvent(spokenText = spokenText, action = action, executed = true, guardReason = "Orden simulada rechazada por comando de voz.")
                    _lastExecution.value = ev
                    return ev
                }

                val orderVisible = hasActiveOrderOnScreen?.invoke() ?: false
                if (!orderVisible) {
                    val ev = VoiceExecutionEvent(
                        spokenText = spokenText,
                        action = action,
                        executed = false,
                        guardReason = "Guardia anti-error: no se detectó oferta activa en pantalla, pulsación cancelada."
                    )
                    _lastExecution.value = ev
                    return ev
                }

                val ok = onExecuteRejectOrder?.invoke() ?: false
                if (ok) speakIfEnabled("Orden rechazada")
                val ev = VoiceExecutionEvent(
                    spokenText = spokenText,
                    action = action,
                    executed = ok,
                    guardReason = if (ok) "Oferta rechazada mediante comando de voz." else "No se localizó el botón Rechazar de forma segura."
                )
                _lastExecution.value = ev
                return ev
            }

            VoiceIntentAction.SEND_QUICK_TEXT_1,
            VoiceIntentAction.SEND_QUICK_TEXT_2,
            VoiceIntentAction.SEND_QUICK_TEXT_3,
            VoiceIntentAction.SEND_QUICK_TEXT_ARRIVING,
            VoiceIntentAction.SEND_QUICK_TEXT_DELIVERED -> {
                val slot = when (action) {
                    VoiceIntentAction.SEND_QUICK_TEXT_1 -> 1
                    VoiceIntentAction.SEND_QUICK_TEXT_2 -> 2
                    VoiceIntentAction.SEND_QUICK_TEXT_3 -> 3
                    VoiceIntentAction.SEND_QUICK_TEXT_ARRIVING -> 4
                    else -> 5
                }
                val resolvedMsg = resolveEditedQuickText(context, slot)
                if (isSimulation) {
                    onSimulatedQuickText?.invoke(slot, resolvedMsg)
                    speakIfEnabled("Mensaje $slot preparado")
                    val ev = VoiceExecutionEvent(
                        spokenText = spokenText,
                        action = action,
                        executed = true,
                        guardReason = "Simulación de texto rápido #$slot ejecutada.",
                        resolvedQuickMessage = resolvedMsg
                    )
                    _lastExecution.value = ev
                    return ev
                }

                val sent = onExecuteSendCustomerText?.invoke(slot, resolvedMsg) ?: false
                if (sent) speakIfEnabled("Mensaje $slot enviado")
                val ev = VoiceExecutionEvent(
                    spokenText = spokenText,
                    action = action,
                    executed = sent,
                    guardReason = if (sent) "Texto rápido #$slot enviado al cliente." else "Texto #$slot listo (abre el chat del cliente para enviarlo).",
                    resolvedQuickMessage = resolvedMsg
                )
                _lastExecution.value = ev
                return ev
            }

            VoiceIntentAction.READ_CURRENT_OFFER -> {
                val summary = onReadCurrentOfferSummary?.invoke() ?: "No hay oferta activa en pantalla."
                speakIfEnabled(summary)
                val ev = VoiceExecutionEvent(spokenText = spokenText, action = action, executed = true, guardReason = summary)
                _lastExecution.value = ev
                return ev
            }

            VoiceIntentAction.EXPAND_BUBBLE,
            VoiceIntentAction.HIDE_BUBBLE,
            VoiceIntentAction.PAUSE_PILOT,
            VoiceIntentAction.RESUME_PILOT -> {
                val ok = onBubbleControlCommand?.invoke(action) ?: false
                val ev = VoiceExecutionEvent(
                    spokenText = spokenText,
                    action = action,
                    executed = ok,
                    guardReason = if (ok) "Comando de control ejecutado: ${action.name}" else "Control no disponible en este momento."
                )
                _lastExecution.value = ev
                return ev
            }

            else -> {
                val ev = VoiceExecutionEvent(
    spokenText = spokenText,
    action = action,
    executed = false,
    guardReason = "Sin acción."
)
                _lastExecution.value = ev
                return ev
            }
        }
    }
}
