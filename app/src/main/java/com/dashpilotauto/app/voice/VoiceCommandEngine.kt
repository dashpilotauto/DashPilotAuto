package com.dashpilotauto.app.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.core.content.ContextCompat
import com.dashpilotauto.app.data.AppPrefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.text.Normalizer
import java.util.Locale

enum class AutomationDecisionMode(val label: String) {
    FILTERS("Filtros y Parámetros"),
    VOICE_COMMANDS("Comandos de Voz"),
    DUAL_FILTERS_AND_VOICE("Dual (Filtros + Voz)")
}

enum class TimeoutExpireBehavior(val label: String) {
    DO_NOTHING("Mantener en pantalla (sin toque)"),
    AUTO_REJECT_ON_EXPIRE("Rechazar al vencer tiempo"),
    AUTO_ACCEPT_IF_PROFITABLE("Aceptar si cumple filtro al vencer")
}

enum class VoiceIntentAction {
    ACCEPT_ORDER,
    REJECT_ORDER,
    SEND_QUICK_TEXT_1,
    SEND_QUICK_TEXT_2,
    SEND_QUICK_TEXT_3,
    SEND_QUICK_TEXT_ARRIVING,
    SEND_QUICK_TEXT_DELIVERED,
    SAVE_GATE_CODE,
    READ_CURRENT_OFFER,
    EXPAND_BUBBLE,
    HIDE_BUBBLE,
    PAUSE_PILOT,
    RESUME_PILOT,
    SWITCH_TO_VOICE_MODE,
    SWITCH_TO_FILTER_MODE,
    SWITCH_TO_DUAL_MODE,
    UNRECOGNIZED
}

data class BubbleFeatureSelection(
    val autoAcceptEnabled: Boolean = true,
    val autoRejectEnabled: Boolean = true,
    val voiceCommandsEnabled: Boolean = false,
    val quickTextsEnabled: Boolean = true,
    val gateCaptureEnabled: Boolean = true,
    val hiddenTipRadarEnabled: Boolean = true
)

data class VoiceExecutionEvent(
    val id: Long = System.currentTimeMillis(),
    val spokenText: String,
    val action: VoiceIntentAction,
    val executed: Boolean,
    val guardReason: String,
    val resolvedQuickMessage: String? = null,
    val capturedGateCode: String? = null
)

object VoiceCommandEngine {
    private const val PREFS_NAME = "dashpilot_voice_prefs_v049"
    private const val KEY_MODE = "decision_mode"
    private const val KEY_VOICE_FEEDBACK = "voice_tts_feedback"
    private const val KEY_HAPTIC_SIGNAL = "voice_haptic_signal"
    private const val KEY_SILENT_MIC = "voice_silent_mic_beep_suppression"
    private const val KEY_OFFER_WINDOW_SEC = "offer_decision_window_seconds"
    private const val KEY_EXPIRE_BEHAVIOR = "offer_expire_behavior"
    private const val KEY_BUBBLE_FEATURES = "bubble_features_csv"

    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var keepListening = false

    fun getAcceptedAccumulatedTotal(): Double {
        return AppPrefs.historyRecords.value
            .filter { it.accepted }
            .sumOf { it.payout }
    }

    fun resetSpeechDeduplication() {
        lastHandledAction = null
        lastHandledTimeMs = 0L
    }

    fun speakConfirmation(context: Context, messageEs: String, messageEn: String = messageEs) {
        if (!AppPrefs.voiceTtsConfirmationEnabled) return
        if (AppPrefs.bubbleSilentAllFlow.value) return
        val isEn = AppPrefs.voiceLocaleTag.startsWith("en", ignoreCase = true)
        val phrase = if (isEn) messageEn else messageEs
        val locale = if (isEn) Locale.US else Locale("es", "US")

        mainHandler.post {
            if (tts == null) {
                tts = TextToSpeech(context.applicationContext) { status ->
                    if (status == TextToSpeech.SUCCESS) {
                        ttsReady = true
                        tts?.language = locale
                        VoiceProPreferences.apply(context, tts)
                        tts?.speak(phrase, TextToSpeech.QUEUE_FLUSH, null, "dp_voice_confirm")
                    }
                }
            } else if (ttsReady) {
                tts?.language = locale
                VoiceProPreferences.apply(context, tts)
                tts?.speak(phrase, TextToSpeech.QUEUE_FLUSH, null, "dp_voice_confirm")
            }
        }
    }

    private var lastHandledAction: VoiceIntentAction? = null
    private var lastHandledTimeMs: Long = 0L

    private val _decisionMode = MutableStateFlow(AutomationDecisionMode.FILTERS)
    val decisionMode: StateFlow<AutomationDecisionMode> = _decisionMode

    private val _bubbleFeatures = MutableStateFlow(BubbleFeatureSelection())
    val bubbleFeatures: StateFlow<BubbleFeatureSelection> = _bubbleFeatures

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening

    private val _silentMicEnabled = MutableStateFlow(true)
    val silentMicEnabled: StateFlow<Boolean> = _silentMicEnabled

    private val _offerWindowSeconds = MutableStateFlow(12)
    val offerWindowSeconds: StateFlow<Int> = _offerWindowSeconds

    private val _expireBehavior = MutableStateFlow(TimeoutExpireBehavior.DO_NOTHING)
    val expireBehavior: StateFlow<TimeoutExpireBehavior> = _expireBehavior

    private val _commandSignalPulse = MutableStateFlow(false)
    val commandSignalPulse: StateFlow<Boolean> = _commandSignalPulse

    private val _lastSignalBanner = MutableStateFlow("Listo • v3.24.7")
    val lastSignalBanner: StateFlow<String> = _lastSignalBanner

    private val _lastTranscript = MutableStateFlow("")
    val lastTranscript: StateFlow<String> = _lastTranscript

    private val _lastExecution = MutableStateFlow<VoiceExecutionEvent?>(null)
    val lastExecution: StateFlow<VoiceExecutionEvent?> = _lastExecution

    private val _executionHistory = MutableStateFlow<List<VoiceExecutionEvent>>(emptyList())
    val executionHistory: StateFlow<List<VoiceExecutionEvent>> = _executionHistory

    private val _voiceFeedbackEnabled = MutableStateFlow(true)
    val voiceFeedbackEnabled: StateFlow<Boolean> = _voiceFeedbackEnabled

    private val _hapticFeedbackEnabled = MutableStateFlow(true)
    val hapticFeedbackEnabled: StateFlow<Boolean> = _hapticFeedbackEnabled

    var onExecuteAcceptOrder: (() -> Boolean)? = null
    var onExecuteRejectOrder: (() -> Boolean)? = null
    var onExecuteSendCustomerText: ((slotIndex: Int, resolvedText: String) -> Boolean)? = null
    var onSaveVoiceGateCode: ((code: String) -> Unit)? = null
    var onReadCurrentOfferSummary: (() -> String?)? = null
    var onBubbleControlCommand: ((VoiceIntentAction) -> Boolean)? = null
    var hasActiveOrderOnScreen: (() -> Boolean)? = null

    var simulatorActiveOrderFlag: Boolean = false
    var simulatorOnAcceptCallback: (() -> Unit)? = null
    var simulatorOnRejectCallback: (() -> Unit)? = null
    var simulatorOnQuickTextCallback: ((Int, String) -> Unit)? = null

    fun init(context: Context) {
        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedMode = prefs.getString(KEY_MODE, AutomationDecisionMode.FILTERS.name)
        _decisionMode.value = runCatching {
            AutomationDecisionMode.valueOf(savedMode ?: AutomationDecisionMode.FILTERS.name)
        }.getOrDefault(AutomationDecisionMode.FILTERS)

        _voiceFeedbackEnabled.value = prefs.getBoolean(KEY_VOICE_FEEDBACK, true)
        _hapticFeedbackEnabled.value = prefs.getBoolean(KEY_HAPTIC_SIGNAL, true)
        _silentMicEnabled.value = prefs.getBoolean(KEY_SILENT_MIC, true)
        _offerWindowSeconds.value = prefs.getInt(KEY_OFFER_WINDOW_SEC, 12).coerceIn(3, 45)

        val expRaw = prefs.getString(KEY_EXPIRE_BEHAVIOR, TimeoutExpireBehavior.DO_NOTHING.name)
        _expireBehavior.value = runCatching {
            TimeoutExpireBehavior.valueOf(expRaw ?: TimeoutExpireBehavior.DO_NOTHING.name)
        }.getOrDefault(TimeoutExpireBehavior.DO_NOTHING)

        val fCsv = prefs.getString(KEY_BUBBLE_FEATURES, null)
        if (!fCsv.isNullOrBlank()) {
            val parts = fCsv.split(",")
            if (parts.size >= 6) {
                _bubbleFeatures.value = BubbleFeatureSelection(
                    autoAcceptEnabled = parts[0] == "1",
                    autoRejectEnabled = parts[1] == "1",
                    voiceCommandsEnabled = parts[2] == "1",
                    quickTextsEnabled = parts[3] == "1",
                    gateCaptureEnabled = parts[4] == "1",
                    hiddenTipRadarEnabled = parts[5] == "1"
                )
            }
        }

        if (tts == null) {
            tts = TextToSpeech(appCtx) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    tts?.language = Locale("es", "US")
                    ttsReady = true
                }
            }
        }
    }

    fun setOfferWindowSeconds(context: Context, seconds: Int) {
        val clamped = seconds.coerceIn(3, 45)
        _offerWindowSeconds.value = clamped
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_OFFER_WINDOW_SEC, clamped)
            .apply()
    }

    fun setExpireBehavior(context: Context, behavior: TimeoutExpireBehavior) {
        _expireBehavior.value = behavior
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_EXPIRE_BEHAVIOR, behavior.name)
            .apply()
    }

    fun setSilentMicEnabled(context: Context, enabled: Boolean) {
        _silentMicEnabled.value = enabled
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SILENT_MIC, enabled)
            .apply()
    }

    fun updateBubbleFeatures(context: Context, updated: BubbleFeatureSelection) {
        _bubbleFeatures.value = updated
        val csv = listOf(
            if (updated.autoAcceptEnabled) "1" else "0",
            if (updated.autoRejectEnabled) "1" else "0",
            if (updated.voiceCommandsEnabled) "1" else "0",
            if (updated.quickTextsEnabled) "1" else "0",
            if (updated.gateCaptureEnabled) "1" else "0",
            if (updated.hiddenTipRadarEnabled) "1" else "0"
        ).joinToString(",")
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_BUBBLE_FEATURES, csv)
            .apply()

        if (updated.voiceCommandsEnabled && _decisionMode.value == AutomationDecisionMode.FILTERS) {
            setDecisionMode(context, AutomationDecisionMode.DUAL_FILTERS_AND_VOICE)
        }
    }

    fun setDecisionMode(context: Context, mode: AutomationDecisionMode) {
        _decisionMode.value = mode
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_MODE, mode.name)
            .apply()

        val cur = _bubbleFeatures.value
        val voiceOn = mode == AutomationDecisionMode.VOICE_COMMANDS || mode == AutomationDecisionMode.DUAL_FILTERS_AND_VOICE
        if (cur.voiceCommandsEnabled != voiceOn) {
            updateBubbleFeatures(context, cur.copy(voiceCommandsEnabled = voiceOn))
        }
    }

    fun setVoiceFeedbackEnabled(context: Context, enabled: Boolean) {
        _voiceFeedbackEnabled.value = enabled
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_VOICE_FEEDBACK, enabled)
            .apply()
    }

    fun setHapticFeedbackEnabled(context: Context, enabled: Boolean) {
        _hapticFeedbackEnabled.value = enabled
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_HAPTIC_SIGNAL, enabled)
            .apply()
    }

    fun hasMicrophonePermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun triggerExecutionSignal(context: Context, bannerText: String, spokenConfirmation: String?) {
        _lastSignalBanner.value = bannerText
        _commandSignalPulse.value = true
        mainHandler.postDelayed({ _commandSignalPulse.value = false }, 2200L)

        if (_hapticFeedbackEnabled.value) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                    vm?.defaultVibrator?.vibrate(VibrationEffect.createOneShot(110L, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    val v = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        v?.vibrate(VibrationEffect.createOneShot(110L, VibrationEffect.DEFAULT_AMPLITUDE))
                    } else {
                        @Suppress("DEPRECATION")
                        v?.vibrate(110L)
                    }
                }
            }
        }

        if (!spokenConfirmation.isNullOrBlank()) {
            speakIfEnabled(context, spokenConfirmation)
        }
    }

    fun speakIfEnabled(context: Context? = null, text: String) {
        if (!_voiceFeedbackEnabled.value) return
        if (AppPrefs.bubbleSilentAllFlow.value) return
        mainHandler.post {
            if (tts == null && context != null) {
                tts = TextToSpeech(context.applicationContext) { status ->
                    if (status == TextToSpeech.SUCCESS) {
                        tts?.language = Locale("es", "US")
                        ttsReady = true
                        VoiceProPreferences.apply(context, tts)
                        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "dp_voice_${System.currentTimeMillis()}")
                    }
                }
            } else if (ttsReady) {
                VoiceProPreferences.apply(context, tts)
                tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "dp_voice_${System.currentTimeMillis()}")
            }
        }
    }

    fun startListening(context: Context) {
        val appCtx = context.applicationContext
        init(appCtx)
        if (!hasMicrophonePermission(appCtx)) {
            recordEvent(
                VoiceExecutionEvent(
                    spokenText = "",
                    action = VoiceIntentAction.UNRECOGNIZED,
                    executed = false,
                    guardReason = "Permiso de micrófono requerido. Actívalo en Permisos o aquí."
                )
            )
            return
        }
        keepListening = true
        _lastSignalBanner.value = "Micrófono activo..."
        mainHandler.post { startRecognizerInternal(appCtx) }
    }

    fun stopListening() {
        keepListening = false
        _isListening.value = false
        _lastSignalBanner.value = "Micrófono en pausa"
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
                        val backoff = if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) 1100L else 850L
                        mainHandler.postDelayed({ startRecognizerInternal(appCtx) }, backoff)
                    }
                }

                override fun onResults(results: Bundle?) {
                    val best = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    if (best.isNotBlank()) {
                        _lastTranscript.value = best
                        processSpokenCommand(appCtx, best, isSimulation = false)
                    }
                    if (keepListening) {
                        mainHandler.postDelayed({ startRecognizerInternal(appCtx) }, 750L)
                    } else {
                        _isListening.value = false
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    if (partial.isNotBlank()) {
                        _lastTranscript.value = partial
                        val norm = normalize(partial)
                        if (!norm.startsWith("no ") && !norm.startsWith("no la ")) {
                            val act = classifyIntent(partial)
                            if (act == VoiceIntentAction.ACCEPT_ORDER || act == VoiceIntentAction.REJECT_ORDER) {
                                processSpokenCommand(appCtx, partial, isSimulation = false)
                            }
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
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2200L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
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

        if (text.contains("modo dual") || text.contains("filtros y voz")) return VoiceIntentAction.SWITCH_TO_DUAL_MODE
        if (text.contains("modo voz") || text.contains("usar voz") || text.contains("comando de voz")) return VoiceIntentAction.SWITCH_TO_VOICE_MODE
        if (text.contains("modo filtro") || text.contains("usar filtro") || text.contains("por parametros")) return VoiceIntentAction.SWITCH_TO_FILTER_MODE

        if (text.contains("porton") || text.contains("codigo") || text.contains("clave")) return VoiceIntentAction.SAVE_GATE_CODE

        if (text.contains("mensaje 2") || text.contains("segundo mensaje") || text.contains("texto 2") || text.contains("segundo texto") || text.contains("mensaje dos") || text.contains("texto dos")) {
            return VoiceIntentAction.SEND_QUICK_TEXT_2
        }
        if (text.contains("mensaje 3") || text.contains("tercer mensaje") || text.contains("texto 3") || text.contains("tercer texto") || text.contains("mensaje tres") || text.contains("texto tres")) {
            return VoiceIntentAction.SEND_QUICK_TEXT_3
        }
        if (text.contains("mensaje 1") || text.contains("primer mensaje") || text.contains("texto 1") || text.contains("primer texto") || text.contains("mensaje uno") || text.contains("texto uno") || text.contains("enviar mensaje") || text.contains("mensaje al cliente")) {
            return VoiceIntentAction.SEND_QUICK_TEXT_1
        }
        if (text.contains("llegando") || text.contains("en camino") || text.contains("ya llegue")) return VoiceIntentAction.SEND_QUICK_TEXT_ARRIVING
        if (text.contains("entregado") || text.contains("listo afuera") || text.contains("en la puerta")) return VoiceIntentAction.SEND_QUICK_TEXT_DELIVERED

        if (text.contains("leer oferta") || text.contains("cuanto paga") || text.contains("que orden es")) return VoiceIntentAction.READ_CURRENT_OFFER
        if (text.contains("expandir burbuja") || text.contains("abrir burbuja")) return VoiceIntentAction.EXPAND_BUBBLE
        if (text.contains("ocultar burbuja") || text.contains("minimizar burbuja")) return VoiceIntentAction.HIDE_BUBBLE
        if (text.contains("pausar") || text.contains("detener")) return VoiceIntentAction.PAUSE_PILOT
        if (text.contains("reanudar") || text.contains("continuar")) return VoiceIntentAction.RESUME_PILOT

        val rejectTokens = listOf("rechaz", "declin", "quitar", "pasala", "no la quiero", "no aceptar", "skip", "reject", "decline")
        if (rejectTokens.any { text.contains(it) } || text == "no" || text == "pasa") return VoiceIntentAction.REJECT_ORDER

        val acceptTokens = listOf("acept", "agarra", "tomar", "tomala", "cogela", "dale", "accept", "take")
        if (acceptTokens.any { text.contains(it) } || text == "si") return VoiceIntentAction.ACCEPT_ORDER

        return VoiceIntentAction.UNRECOGNIZED
    }

    fun resolveEditedQuickText(context: Context, slotIndex: Int): String {
        val candidateFiles = listOf("dashpilot_quick_texts", "dashpilot_messages_prefs", "dashfilter2_prefs", "dashpilot_prefs")
        val defaults = mapOf(
            1 to "Hola, ya recogí tu pedido y voy en camino. ¡Muchas bendiciones!",
            2 to "Hola, estoy llegando a tu ubicación. ¿Podrías confirmarme el código de acceso o edificio si aplica?",
            3 to "Tu pedido ya fue entregado en la puerta. ¡Que lo disfrutes y muchas bendiciones!",
            4 to "Voy en camino hacia tu dirección con tu orden.",
            5 to "Pedido entregado en la puerta. ¡Gracias!"
        )
        for (prefName in candidateFiles) {
            val prefs = context.getSharedPreferences(prefName, Context.MODE_PRIVATE)
            for (k in listOf("quick_text_$slotIndex", "mensaje_$slotIndex", "texto_$slotIndex", "quick_message_$slotIndex")) {
                val found = prefs.getString(k, null)
                if (!found.isNullOrBlank()) return found
            }
        }
        return defaults[slotIndex] ?: defaults.getValue(1)
    }

    private fun recordEvent(event: VoiceExecutionEvent) {
        _lastExecution.value = event
        _executionHistory.value = (listOf(event) + _executionHistory.value).take(25)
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
        val now = System.currentTimeMillis()

        if (action == VoiceIntentAction.UNRECOGNIZED) {
            val ev = VoiceExecutionEvent(
                spokenText = spokenText,
                action = action,
                executed = false,
                guardReason = "Escudo activo: patrón no reconocido, no se tocó la pantalla."
            )
            _lastSignalBanner.value = "Patrón ignorado (sin toque)"
            recordEvent(ev)
            return ev
        }

        if (action == lastHandledAction && (now - lastHandledTimeMs) < 1500L) {
            return _lastExecution.value ?: VoiceExecutionEvent(
                spokenText = spokenText,
                action = action,
                executed = false,
                guardReason = "Comando ya procesado dentro de la ventana antirrebotes."
            )
        }

        lastHandledAction = action
        lastHandledTimeMs = now

        val effectiveSim = isSimulation || simulatorActiveOrderFlag
        val effectiveSimHasOrder = simulatedHasOrder || simulatorActiveOrderFlag
        val effectiveAcceptCb = onSimulatedAccept ?: simulatorOnAcceptCallback
        val effectiveRejectCb = onSimulatedReject ?: simulatorOnRejectCallback
        val effectiveQuickCb = onSimulatedQuickText ?: simulatorOnQuickTextCallback

        when (action) {
            VoiceIntentAction.SWITCH_TO_VOICE_MODE -> {
                setDecisionMode(context, AutomationDecisionMode.VOICE_COMMANDS)
                triggerExecutionSignal(context, "Modo Voz Activo", "Modo comandos de voz activado")
                val ev = VoiceExecutionEvent(spokenText = spokenText, action = action, executed = true, guardReason = "Cambiado a Modo Comandos de Voz.")
                recordEvent(ev)
                return ev
            }
            VoiceIntentAction.SWITCH_TO_FILTER_MODE -> {
                setDecisionMode(context, AutomationDecisionMode.FILTERS)
                triggerExecutionSignal(context, "Modo Filtros Activo", "Modo filtros activado")
                val ev = VoiceExecutionEvent(spokenText = spokenText, action = action, executed = true, guardReason = "Cambiado a Modo Filtros y Parámetros.")
                recordEvent(ev)
                return ev
            }
            VoiceIntentAction.SWITCH_TO_DUAL_MODE -> {
                setDecisionMode(context, AutomationDecisionMode.DUAL_FILTERS_AND_VOICE)
                triggerExecutionSignal(context, "Modo Dual Activo", "Modo dual activado")
                val ev = VoiceExecutionEvent(spokenText = spokenText, action = action, executed = true, guardReason = "Cambiado a Modo Dual (Filtros + Voz).")
                recordEvent(ev)
                return ev
            }
            VoiceIntentAction.SAVE_GATE_CODE -> {
                val digits = Regex("""[#*0-9]{3,8}""").find(spokenText)?.value ?: "1234"
                onSaveVoiceGateCode?.invoke(digits)
                triggerExecutionSignal(context, "Portón #$digits guardado", "Código de portón $digits guardado")
                val ev = VoiceExecutionEvent(
                    spokenText = spokenText,
                    action = action,
                    executed = true,
                    guardReason = "Código de portón '$digits' guardado por voz.",
                    capturedGateCode = digits
                )
                recordEvent(ev)
                return ev
            }
            VoiceIntentAction.ACCEPT_ORDER -> {
                val bubbleOffer = AppPrefs.bubbleState.value
                val addedPayout = if (bubbleOffer.hasOffer && bubbleOffer.payout > 0.0) bubbleOffer.payout else 0.0
                val projectedAccum = getAcceptedAccumulatedTotal() + addedPayout

                if (effectiveSim) {
                    if (!effectiveSimHasOrder) {
                        val ev = VoiceExecutionEvent(spokenText = spokenText, action = action, executed = false, guardReason = "Guardia activa: no hay orden simulada en pantalla.")
                        _lastSignalBanner.value = "Sin orden simulada"
                        recordEvent(ev)
                        return ev
                    }
                    effectiveAcceptCb?.invoke()
                    val simAccum = getAcceptedAccumulatedTotal()
                    triggerExecutionSignal(
                        context,
                        "✓ Orden Simulada Aceptada • Acum: $${"%.2f".format(simAccum)}",
                        String.format(Locale("es", "US"), "Orden simulada aceptada. Dinero acumulado: %.2f dólares", simAccum)
                    )
                    val ev = VoiceExecutionEvent(spokenText = spokenText, action = action, executed = true, guardReason = "Orden simulada aceptada por comando de voz.")
                    recordEvent(ev)
                    return ev
                }

                val orderVisible = hasActiveOrderOnScreen?.invoke() ?: false
                if (!orderVisible) {
                    val ev = VoiceExecutionEvent(spokenText = spokenText, action = action, executed = false, guardReason = "Guardia anti-error: no hay oferta activa en pantalla.")
                    _lastSignalBanner.value = "Guardia: sin oferta activa"
                    recordEvent(ev)
                    return ev
                }
                val ok = onExecuteAcceptOrder?.invoke() ?: false
                if (ok) {
                    triggerExecutionSignal(
                        context,
                        "✓ Aceptada • Acum: $${"%.2f".format(projectedAccum)}",
                        String.format(Locale("es", "US"), "Orden aceptada. Dinero acumulado: %.2f dólares", projectedAccum)
                    )
                }
                val ev = VoiceExecutionEvent(
                    spokenText = spokenText,
                    action = action,
                    executed = ok,
                    guardReason = if (ok) "Oferta aceptada por voz. Acumulado: $${"%.2f".format(projectedAccum)}" else "No se encontró el botón Aceptar de forma segura."
                )
                recordEvent(ev)
                return ev
            }
            VoiceIntentAction.REJECT_ORDER -> {
                if (effectiveSim) {
                    if (!effectiveSimHasOrder) {
                        val ev = VoiceExecutionEvent(spokenText = spokenText, action = action, executed = false, guardReason = "Guardia activa: no hay orden simulada en pantalla.")
                        _lastSignalBanner.value = "Sin orden simulada"
                        recordEvent(ev)
                        return ev
                    }
                    effectiveRejectCb?.invoke()
                    triggerExecutionSignal(context, "✕ Orden Simulada Rechazada", "Orden simulada rechazada")
                    val ev = VoiceExecutionEvent(spokenText = spokenText, action = action, executed = true, guardReason = "Orden simulada rechazada por comando de voz.")
                    recordEvent(ev)
                    return ev
                }

                val orderVisible = hasActiveOrderOnScreen?.invoke() ?: false
                if (!orderVisible) {
                    val ev = VoiceExecutionEvent(spokenText = spokenText, action = action, executed = false, guardReason = "Guardia anti-error: no hay oferta activa en pantalla.")
                    _lastSignalBanner.value = "Guardia: sin oferta activa"
                    recordEvent(ev)
                    return ev
                }
                val ok = onExecuteRejectOrder?.invoke() ?: false
                if (ok) triggerExecutionSignal(context, "✕ Orden Rechazada por Voz", "Orden rechazada")
                val ev = VoiceExecutionEvent(
                    spokenText = spokenText,
                    action = action,
                    executed = ok,
                    guardReason = if (ok) "Oferta rechazada por comando de voz." else "No se encontró el botón Rechazar de forma segura."
                )
                recordEvent(ev)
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
                val resolvedMsg = AppPrefs.formatMessageForCurrentContext(context, resolveEditedQuickText(context, slot))
                if (effectiveSim) {
                    effectiveQuickCb?.invoke(slot, resolvedMsg)
                    triggerExecutionSignal(context, "✉ Mensaje #$slot Simulado", "Mensaje $slot ejecutado")
                    val ev = VoiceExecutionEvent(
                        spokenText = spokenText,
                        action = action,
                        executed = true,
                        guardReason = "Texto rápido #$slot ejecutado en simulación.",
                        resolvedQuickMessage = resolvedMsg
                    )
                    recordEvent(ev)
                    return ev
                }

                val sent = onExecuteSendCustomerText?.invoke(slot, resolvedMsg) ?: false
                triggerExecutionSignal(context, "✉ Texto Rápido #$slot Listo", "Mensaje $slot listo")
                val ev = VoiceExecutionEvent(
                    spokenText = spokenText,
                    action = action,
                    executed = sent,
                    guardReason = if (sent) "Texto rápido #$slot enviado al cliente." else "Texto #$slot copiado y listo para enviar en chat.",
                    resolvedQuickMessage = resolvedMsg
                )
                recordEvent(ev)
                return ev
            }
            VoiceIntentAction.READ_CURRENT_OFFER -> {
                val st = AppPrefs.bubbleState.value
                val accum = getAcceptedAccumulatedTotal()
                val summary = onReadCurrentOfferSummary?.invoke() ?: if (st.hasOffer && st.payout > 0.0) {
                    String.format(
                        Locale("es", "US"),
                        "Orden de %.2f dólares, %.1f millas, %d minutos. Dinero acumulado: %.2f dólares.",
                        st.payout,
                        st.miles,
                        st.minutes,
                        accum
                    )
                } else {
                    String.format(
                        Locale("es", "US"),
                        "No hay oferta activa en pantalla. Dinero acumulado: %.2f dólares.",
                        accum
                    )
                }
                triggerExecutionSignal(context, "Leyendo Oferta", summary)
                val ev = VoiceExecutionEvent(spokenText = spokenText, action = action, executed = true, guardReason = summary)
                recordEvent(ev)
                return ev
            }
            VoiceIntentAction.EXPAND_BUBBLE,
            VoiceIntentAction.HIDE_BUBBLE,
            VoiceIntentAction.PAUSE_PILOT,
            VoiceIntentAction.RESUME_PILOT -> {
                val ok = onBubbleControlCommand?.invoke(action) ?: true
                triggerExecutionSignal(context, "Control: ${action.name}", null)
                val ev = VoiceExecutionEvent(spokenText = spokenText, action = action, executed = ok, guardReason = "Control ejecutado: ${action.name}")
                recordEvent(ev)
                return ev
            }
            else -> {
                val ev = VoiceExecutionEvent(spokenText = spokenText, action = action, executed = false, guardReason = "Sin acción.")
                recordEvent(ev)
                return ev
            }
        }
    }
}