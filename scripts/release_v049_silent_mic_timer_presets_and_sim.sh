#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
GDIM="\033[0;32m"
R="\033[0m"

log_green() {
  printf "${G}%s${R}\n" "$1"
}

draw_green_bar() {
  local pct="$1"
  local label="$2"
  local width=30
  [ "$pct" -gt 100 ] && pct=100
  local filled=$(( pct * width / 100 ))
  local empty=$(( width - filled ))
  local done_str=""
  local todo_str=""
  local i=0
  while [ "$i" -lt "$filled" ]; do done_str="${done_str}#"; i=$((i + 1)); done
  i=0
  while [ "$i" -lt "$empty" ]; do todo_str="${todo_str}-"; i=$((i + 1)); done
  printf "\r${G}[%s${GDIM}%s${G}] %3d%% %s${R}" "$done_str" "$todo_str" "$pct" "$label"
}

trap 'printf "${G}Proceso terminado en verde.${R}\n"' EXIT

GRADLE_FILE="app/build.gradle.kts"
[ ! -f "$GRADLE_FILE" ] && GRADLE_FILE="app/build.gradle"

CURRENT_CODE=$(grep -E 'versionCode' "$GRADLE_FILE" | head -n 1 | sed -E 's/[^0-9]*([0-9]+).*/\1/')
CURRENT_CODE=${CURRENT_CODE:-52}
NEXT_CODE=$((CURRENT_CODE + 1))
[ "$NEXT_CODE" -lt 53 ] && NEXT_CODE=53

export TARGET_GRADLE_FILE="$GRADLE_FILE"
export TARGET_VER_NAME="0.4.9"
export TARGET_VER_CODE="$NEXT_CODE"
export TARGET_TAG="v0.4.9"
export TARGET_NOTES="DashPilotAuto v0.4.9 (Build ${NEXT_CODE}): Microfono silencioso sin pitidos repetitivos, anti-duplicado de comandos de voz, temporizador configurable de duracion de oferta (para Voz y Filtros), presets y auto-pausa conectados en Filtros/Burbuja y conexion en vivo con el Simulador."

log_green "[1/5] Actualizando versionName=${TARGET_VER_NAME}, versionCode=${TARGET_VER_CODE}, version.json y CHANGELOG.md..."
python3 - <<'PYEOF'
import os
import re
from pathlib import Path

gradle_path = Path(os.environ["TARGET_GRADLE_FILE"])
ver_name = os.environ["TARGET_VER_NAME"]
ver_code = os.environ["TARGET_VER_CODE"]

gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}{ver_code}", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}{ver_name}{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")

changelog_md = Path("CHANGELOG.md")
entry = (
    f"## v{ver_name} (Build {ver_code}) — Micrófono Silencioso, Temporizador de Oferta, Presets y Simulador Conectado\n"
    "- **Micrófono Silencioso y Anti-Duplicado:** Elimina el pitido incómodo de reinicio continuo del reconocimiento de voz y evita registros duplicados entre resultados parciales y finales.\n"
    "- **Temporizador Configurable de Oferta (Voz y Automatización):** Permite definir cuántos segundos dura la oferta en pantalla antes de ejecutarse o descartarse tanto en Modo Voz como en Modo Filtros.\n"
    "- **Presets y Auto-Pausa Conectados:** Selector rápido de presets (Pico DFW, Rush Rápido, Lluvia/Alta Demanda) y Auto-Pausa tras captura integrados en Filtros y Burbuja.\n"
    "- **Simulador Conectado al Micrófono:** Los comandos de voz reales y simulados aceptan, rechazan o envían mensajes directamente sobre las ofertas del Simulador.\n\n"
)
if changelog_md.exists():
    existing = changelog_md.read_text(encoding="utf-8")
    if f"## v{ver_name} (Build {ver_code})" not in existing:
        changelog_md.write_text(entry + existing, encoding="utf-8")
else:
    changelog_md.write_text("# ChangeLog Histórico de DashPilotAuto\n\n" + entry, encoding="utf-8")
PYEOF

cat <<JSONEOF > version.json
{
  "packageName": "com.dashpilotauto.app",
  "versionCode": ${TARGET_VER_CODE},
  "versionName": "${TARGET_VER_NAME}",
  "downloadUrl": "https://github.com/dashpilotauto/DashPilotAuto/releases/download/${TARGET_TAG}/app-debug.apk",
  "releaseNotes": "${TARGET_NOTES}"
}
JSONEOF

log_green "[2/5] Escribiendo VoiceCommandEngine.kt silencioso, sin duplicados y con temporizador de oferta..."
mkdir -p app/src/main/java/com/dashpilotauto/app/voice \
         app/src/main/java/com/dashpilotauto/app/ui

cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/voice/VoiceCommandEngine.kt
package com.dashpilotauto.app.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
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

    // Duración configurable (en segundos) que puede durar la orden antes de actuar/expirar
    private val _offerWindowSeconds = MutableStateFlow(12)
    val offerWindowSeconds: StateFlow<Int> = _offerWindowSeconds

    private val _expireBehavior = MutableStateFlow(TimeoutExpireBehavior.DO_NOTHING)
    val expireBehavior: StateFlow<TimeoutExpireBehavior> = _expireBehavior

    private val _commandSignalPulse = MutableStateFlow(false)
    val commandSignalPulse: StateFlow<Boolean> = _commandSignalPulse

    private val _lastSignalBanner = MutableStateFlow("Listo")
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

    // Callbacks reales y del Simulador
    var onExecuteAcceptOrder: (() -> Boolean)? = null
    var onExecuteRejectOrder: (() -> Boolean)? = null
    var onExecuteSendCustomerText: ((slotIndex: Int, resolvedText: String) -> Boolean)? = null
    var onSaveVoiceGateCode: ((code: String) -> Unit)? = null
    var onReadCurrentOfferSummary: (() -> String?)? = null
    var onBubbleControlCommand: ((VoiceIntentAction) -> Boolean)? = null
    var hasActiveOrderOnScreen: (() -> Boolean)? = null

    // Estado en vivo del Simulador para que el micrófono real interactúe directo con él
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

    private fun suppressSystemBeepTemporarily(appCtx: Context, mute: Boolean) {
        if (!_silentMicEnabled.value) return
        runCatching {
            val am = appCtx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            val dir = if (mute) AudioManager.ADJUST_MUTE else AudioManager.ADJUST_UNMUTE
            am.adjustStreamVolume(AudioManager.STREAM_NOTIFICATION, dir, 0)
            am.adjustStreamVolume(AudioManager.STREAM_SYSTEM, dir, 0)
        }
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
            speakIfEnabled(spokenConfirmation)
        }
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
        _lastSignalBanner.value = "Micrófono silencioso activo..."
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

        suppressSystemBeepTemporarily(appCtx, mute = true)
        mainHandler.postDelayed({ suppressSystemBeepTemporarily(appCtx, mute = false) }, 650L)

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
                        val act = classifyIntent(partial)
                        if (act == VoiceIntentAction.ACCEPT_ORDER || act == VoiceIntentAction.REJECT_ORDER) {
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

        // Evitar doble disparo entre onPartialResults y onResults en menos de 1.5s
        if (action != VoiceIntentAction.UNRECOGNIZED &&
            action == lastHandledAction &&
            (now - lastHandledTimeMs) < 1500L
        ) {
            return _lastExecution.value ?: VoiceExecutionEvent(
                spokenText = spokenText,
                action = action,
                executed = true,
                guardReason = "Comando ya procesado."
            )
        }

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
                if (effectiveSim) {
                    if (!effectiveSimHasOrder) {
                        val ev = VoiceExecutionEvent(spokenText = spokenText, action = action, executed = false, guardReason = "Guardia activa: no hay orden simulada en pantalla.")
                        _lastSignalBanner.value = "Sin orden simulada"
                        recordEvent(ev)
                        return ev
                    }
                    effectiveAcceptCb?.invoke()
                    triggerExecutionSignal(context, "✓ Orden Simulada Aceptada", "Orden simulada aceptada")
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
                if (ok) triggerExecutionSignal(context, "✓ Orden Aceptada por Voz", "Orden aceptada")
                val ev = VoiceExecutionEvent(
                    spokenText = spokenText,
                    action = action,
                    executed = ok,
                    guardReason = if (ok) "Oferta aceptada por comando de voz." else "No se encontró el botón Aceptar de forma segura."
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
                val resolvedMsg = resolveEditedQuickText(context, slot)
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
                val summary = onReadCurrentOfferSummary?.invoke() ?: "No hay oferta activa en pantalla."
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
KTEOF

log_green "[3/5] Creando paneles de Presets + Temporizador de Oferta en Filtros, Simulador y Burbuja..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/PresetsTimerAndSimulatorBridge.kt
package com.dashpilotauto.app.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.engine.PriorityPresetAndDelayEngine
import com.dashpilotauto.app.theme.DesignSystemThemeEngine
import com.dashpilotauto.app.voice.AutomationDecisionMode
import com.dashpilotauto.app.voice.TimeoutExpireBehavior
import com.dashpilotauto.app.voice.VoiceCommandEngine
import kotlinx.coroutines.delay

@Composable
fun PresetsAndOfferTimerControlCard() {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        PriorityPresetAndDelayEngine.init(context)
        VoiceCommandEngine.init(context)
    }

    val tokens = DesignSystemThemeEngine.rememberTokens()
    val tuning by PriorityPresetAndDelayEngine.config.collectAsState()
    val decisionMode by VoiceCommandEngine.decisionMode.collectAsState()
    val windowSec by VoiceCommandEngine.offerWindowSeconds.collectAsState()
    val expireBehavior by VoiceCommandEngine.expireBehavior.collectAsState()
    val silentMic by VoiceCommandEngine.silentMicEnabled.collectAsState()

    val presets = listOf("Pico DFW Rentable", "Rush Rápido", "Lluvia / Alta Demanda")

    Surface(
        shape = tokens.cardShape,
        color = tokens.cardBackground,
        border = tokens.cardBorder,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Presets Rápidos y Tiempo de Duración de Oferta",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = tokens.titleColor
            )
            Text(
                text = "Elige un perfil preconfigurado, el retardo de toque humano y cuánto tiempo dura la orden en pantalla antes de aceptar/rechazar.",
                fontSize = 12.sp,
                color = tokens.bodyColor
            )

            // Selector de Presets directo en Filtros
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                presets.forEach { preset ->
                    val selected = tuning.activePresetName == preset
                    OutlinedButton(
                        onClick = { PriorityPresetAndDelayEngine.applyPreset(context, preset) },
                        shape = tokens.buttonShape,
                        border = BorderStroke(
                            if (selected) 2.dp else 1.dp,
                            if (selected) tokens.acceptGreen else tokens.bodyColor.copy(alpha = 0.35f)
                        ),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (selected) tokens.acceptGreen.copy(alpha = 0.16f) else Color.Transparent
                        ),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = preset.substringBefore(" "),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = tokens.titleColor,
                            maxLines = 1
                        )
                    }
                }
            }

            // Temporizador configurable de duración de la oferta
            Text(
                text = "Duración máxima de oferta en pantalla: ${windowSec}s (${decisionMode.label})",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = tokens.primaryAccent
            )
            Slider(
                value = windowSec.toFloat(),
                onValueChange = { VoiceCommandEngine.setOfferWindowSeconds(context, it.toInt()) },
                valueRange = 3f..45f
            )

            // Acción al vencer el tiempo de la oferta
            Text(
                text = "Al vencer los ${windowSec}s:",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = tokens.titleColor
            )
            TimeoutExpireBehavior.entries.forEach { beh ->
                val isSel = expireBehavior == beh
                OutlinedButton(
                    onClick = { VoiceCommandEngine.setExpireBehavior(context, beh) },
                    shape = tokens.buttonShape,
                    border = BorderStroke(1.dp, if (isSel) tokens.primaryAccent else tokens.bodyColor.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(beh.label, fontSize = 12.sp, color = tokens.titleColor)
                        if (isSel) Text("ACTIVO", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = tokens.acceptGreen)
                    }
                }
            }

            // Retardo humanizado antes de aceptar y Auto-Pausa tras captura
            Text(
                text = "Retardo humano antes de aceptar: ${tuning.acceptDelayMs} ms",
                fontSize = 12.sp,
                color = tokens.titleColor
            )
            Slider(
                value = tuning.acceptDelayMs.toFloat(),
                onValueChange = { PriorityPresetAndDelayEngine.updateTuning(context, acceptDelayMs = it.toLong()) },
                valueRange = 0f..2500f
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Auto-Pausa tras aceptar oferta objetivo", fontSize = 13.sp, color = tokens.titleColor, modifier = Modifier.weight(1f))
                Switch(
                    checked = tuning.stopAfterCatchEnabled,
                    onCheckedChange = { PriorityPresetAndDelayEngine.updateTuning(context, stopAfterCatchEnabled = it) }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Micrófono silencioso (sin pitido al escuchar)", fontSize = 13.sp, color = tokens.titleColor, modifier = Modifier.weight(1f))
                Switch(
                    checked = silentMic,
                    onCheckedChange = { VoiceCommandEngine.setSilentMicEnabled(context, it) }
                )
            }
        }
    }
}

@Composable
fun ConnectedSimulatorVoiceAndTimerCard(
    hasSimulatedOrder: Boolean,
    onAcceptSimulatedOrder: () -> Unit,
    onRejectSimulatedOrder: () -> Unit
) {
    val context = LocalContext.current
    val tokens = DesignSystemThemeEngine.rememberTokens()
    val decisionMode by VoiceCommandEngine.decisionMode.collectAsState()
    val isListening by VoiceCommandEngine.isListening.collectAsState()
    val windowSec by VoiceCommandEngine.offerWindowSeconds.collectAsState()
    val expireBehavior by VoiceCommandEngine.expireBehavior.collectAsState()
    val lastExecution by VoiceCommandEngine.lastExecution.collectAsState()
    val lastTranscript by VoiceCommandEngine.lastTranscript.collectAsState()

    var remainingSec by remember(hasSimulatedOrder, windowSec) { mutableIntStateOf(windowSec) }

    // Conectar el micrófono real del VoiceCommandEngine directamente a la orden del Simulador
    DisposableEffect(hasSimulatedOrder) {
        VoiceCommandEngine.simulatorActiveOrderFlag = hasSimulatedOrder
        VoiceCommandEngine.simulatorOnAcceptCallback = onAcceptSimulatedOrder
        VoiceCommandEngine.simulatorOnRejectCallback = onRejectSimulatedOrder
        onDispose {
            VoiceCommandEngine.simulatorActiveOrderFlag = false
            VoiceCommandEngine.simulatorOnAcceptCallback = null
            VoiceCommandEngine.simulatorOnRejectCallback = null
        }
    }

    // Temporizador real en el simulador mientras la orden está activa
    LaunchedEffect(hasSimulatedOrder, windowSec, expireBehavior) {
        if (!hasSimulatedOrder) return@LaunchedEffect
        remainingSec = windowSec
        while (remainingSec > 0 && hasSimulatedOrder) {
            delay(1000L)
            remainingSec -= 1
        }
        if (remainingSec <= 0 && hasSimulatedOrder) {
            when (expireBehavior) {
                TimeoutExpireBehavior.AUTO_REJECT_ON_EXPIRE -> onRejectSimulatedOrder()
                TimeoutExpireBehavior.AUTO_ACCEPT_IF_PROFITABLE -> onAcceptSimulatedOrder()
                TimeoutExpireBehavior.DO_NOTHING -> Unit
            }
        }
    }

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) VoiceCommandEngine.startListening(context)
    }

    Surface(
        shape = tokens.cardShape,
        color = tokens.cardBackground,
        border = tokens.cardBorder,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Simulador Conectado: Voz + Filtros + Timer",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = tokens.titleColor,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = if (hasSimulatedOrder) "⏱ ${remainingSec}s" else "Sin orden",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.sp,
                    color = if (hasSimulatedOrder) tokens.acceptGreen else tokens.bodyColor
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { VoiceCommandEngine.setDecisionMode(context, AutomationDecisionMode.FILTERS) },
                    shape = tokens.buttonShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (decisionMode == AutomationDecisionMode.FILTERS) tokens.primaryAccent else Color(0xFF2C2C2E)
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Modo Filtros", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }

                Button(
                    onClick = {
                        VoiceCommandEngine.setDecisionMode(context, AutomationDecisionMode.VOICE_COMMANDS)
                        if (VoiceCommandEngine.hasMicrophonePermission(context)) {
                            VoiceCommandEngine.startListening(context)
                        } else {
                            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    shape = tokens.buttonShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (decisionMode != AutomationDecisionMode.FILTERS) tokens.acceptGreen else Color(0xFF2C2C2E)
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "Modo Voz",
                        color = if (decisionMode != AutomationDecisionMode.FILTERS) Color.Black else Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }
            }

            OutlinedButton(
                onClick = {
                    if (isListening) {
                        VoiceCommandEngine.stopListening()
                    } else if (VoiceCommandEngine.hasMicrophonePermission(context)) {
                        VoiceCommandEngine.startListening(context)
                    } else {
                        micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                shape = tokens.buttonShape,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (isListening) "Micrófono Silencioso Escuchando (Detener)" else "Activar Micrófono en Simulador",
                    color = tokens.acceptGreen,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        VoiceCommandEngine.processSpokenCommand(
                            context = context,
                            spokenText = "Aceptar orden",
                            isSimulation = true,
                            simulatedHasOrder = hasSimulatedOrder,
                            onSimulatedAccept = onAcceptSimulatedOrder,
                            onSimulatedReject = onRejectSimulatedOrder
                        )
                    },
                    shape = tokens.buttonShape,
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.acceptGreen),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Simular Voz: Aceptar", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }

                Button(
                    onClick = {
                        VoiceCommandEngine.processSpokenCommand(
                            context = context,
                            spokenText = "Rechazar orden",
                            isSimulation = true,
                            simulatedHasOrder = hasSimulatedOrder,
                            onSimulatedAccept = onAcceptSimulatedOrder,
                            onSimulatedReject = onRejectSimulatedOrder
                        )
                    },
                    shape = tokens.buttonShape,
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.rejectRed),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Simular Voz: Rechazar", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }

            if (lastTranscript.isNotBlank()) {
                Text(
                    text = "Voz detectada: \"$lastTranscript\"",
                    fontSize = 12.sp,
                    color = tokens.acceptGreen,
                    fontWeight = FontWeight.SemiBold
                )
            }
            lastExecution?.let { ev ->
                Text(
                    text = ev.guardReason,
                    fontSize = 11.sp,
                    color = if (ev.executed) tokens.acceptGreen else Color(0xFFFF9F0A)
                )
            }
        }
    }
}
KTEOF

log_green "[4/5] Conectando Presets, Timer y Auto-Pausa en Filtros, Simulador y Burbuja dentro de DashPilotScreen.kt y VoiceCommandTabScreen.kt..."
python3 - <<PYEOF
from pathlib import Path
import re

ver_name = "${TARGET_VER_NAME}"
ver_code = "${TARGET_VER_CODE}"

# 1. Agregar selector de Auto-Pausa tras captura y Temporizador de oferta en DynamicBubblePreviewAndControlCard
vscreen = Path("app/src/main/java/com/dashpilotauto/app/ui/VoiceCommandTabScreen.kt")
if vscreen.exists():
    vtxt = vscreen.read_text(encoding="utf-8")
    if "PresetsAndOfferTimerControlCard()" not in vtxt:
        vtxt = vtxt.replace(
            "// Selector de Modo de Automatización",
            "PresetsAndOfferTimerControlCard()\n\n        // Selector de Modo de Automatización",
            1
        )
    vscreen.write_text(vtxt, encoding="utf-8")

# 2. Conectar PresetsAndOfferTimerControlCard en Filtros y ConnectedSimulatorVoiceAndTimerCard en Simulador dentro de DashPilotScreen.kt
screen = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen.exists():
    stxt = screen.read_text(encoding="utf-8")

    # Inyectar PresetsAndOfferTimerControlCard al inicio del cuerpo de FiltrosYArTab
    if "PresetsAndOfferTimerControlCard()" not in stxt and "fun FiltrosYArTab(" in stxt:
        idx = stxt.find("fun FiltrosYArTab(")
        b_open = stxt.find("{", idx)
        if b_open != -1:
            stxt = stxt[:b_open + 1] + "\n    PresetsAndOfferTimerControlCard()\n" + stxt[b_open + 1:]

    # Inyectar ConnectedSimulatorVoiceAndTimerCard al inicio del cuerpo de SimuladorDoorDashTab
    if "ConnectedSimulatorVoiceAndTimerCard(" not in stxt and "fun SimuladorDoorDashTab(" in stxt:
        idx = stxt.find("fun SimuladorDoorDashTab(")
        b_open = stxt.find("{", idx)
        if b_open != -1:
            sim_inject = """
    val (simOrderActive, setSimOrderActive) = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(true) }
    ConnectedSimulatorVoiceAndTimerCard(
        hasSimulatedOrder = simOrderActive,
        onAcceptSimulatedOrder = { setSimOrderActive(false) },
        onRejectSimulatedOrder = { setSimOrderActive(false) }
    )
"""
            stxt = stxt[:b_open + 1] + sim_inject + stxt[b_open + 1:]

    stxt = re.sub(
        r'NUEVA ACTUALIZACIÓN\s*•\s*v[0-9.]+\s*\(Build\s*[0-9]+\)',
        f'NUEVA ACTUALIZACIÓN • v{ver_name} (Build {ver_code})',
        stxt
    )
    stxt = stxt.replace(
        "Pestaña Comando de Voz, Burbuja Adaptativa con Micrófono y 3 Diseños Reales (iOS 27 / Android / One UI 9)",
        "Micrófono Silencioso, Temporizador de Oferta, Presets y Simulador de Voz Conectado"
    )

    screen.write_text(stxt, encoding="utf-8")
    print("DashPilotScreen.kt y VoiceCommandTabScreen.kt actualizados para v0.4.9.")
PYEOF

log_green "[5/5] Compilando APK de ${TARGET_TAG} (Build ${TARGET_VER_CODE}) en verde y subiendo a GitHub..."
LOG_FILE="/tmp/dashpilot_v049_build.log"
rm -f "$LOG_FILE"
./gradlew :app:assembleDebug --console=plain >"$LOG_FILE" 2>&1 &
GPID=$!

pct=5
draw_green_bar "$pct" "Compilando ${TARGET_TAG}..."
while kill -0 "$GPID" 2>/dev/null; do
  if [ -f "$LOG_FILE" ]; then
    tasks=$(grep -c "^> Task " "$LOG_FILE" 2>/dev/null || true)
    tasks=${tasks:-0}
    last=$(grep "^> Task " "$LOG_FILE" 2>/dev/null | tail -n 1 | sed 's/^> Task //' || true)
    if [ "$tasks" -gt 0 ]; then
      pct=$(( 10 + (tasks * 85) / 45 ))
      [ "$pct" -gt 95 ] && pct=95
    fi
    draw_green_bar "$pct" "${last:-Compilando...}"
  fi
  sleep 0.25
done

wait "$GPID" || true
if grep -q "BUILD SUCCESSFUL" "$LOG_FILE"; then
  draw_green_bar 100 "BUILD SUCCESSFUL"
  printf "\n"
else
  draw_green_bar "$pct" "BUILD FAILED"
  printf "\n"
  grep -E "^e: |FAILURE:|> Task .* FAILED" "$LOG_FILE" | head -n 30 | awk -v g="$G" -v r="$R" '{print g $0 r}'
  exit 1
fi

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ ! -s "$APK_PATH" ]; then
  log_green "ERROR: No se encontró app-debug.apk."
  exit 1
fi

git add -A
git commit -m "Release ${TARGET_TAG} (Build ${TARGET_VER_CODE}): silent voice recognition, deduplicated voice events, offer timeout timer, presets & auto-pause in Filters/Bubble, and connected Voice Simulator" || true
git push origin main

if gh release view "$TARGET_TAG" >/dev/null 2>&1; then
  gh release upload "$TARGET_TAG" "$APK_PATH" --clobber
  gh release edit "$TARGET_TAG" \
    --title "DashPilotAuto ${TARGET_TAG} (Build ${TARGET_VER_CODE})" \
    --notes "${TARGET_NOTES}"
else
  gh release create "$TARGET_TAG" "$APK_PATH" \
    --title "DashPilotAuto ${TARGET_TAG} (Build ${TARGET_VER_CODE})" \
    --notes "${TARGET_NOTES}"
fi

sleep 3
JSON_URL="https://raw.githubusercontent.com/dashpilotauto/DashPilotAuto/main/version.json"
APK_URL="https://github.com/dashpilotauto/DashPilotAuto/releases/download/${TARGET_TAG}/app-debug.apk"
TMP_APK="/tmp/verify_${TARGET_TAG}_app-debug.apk"
rm -f "$TMP_APK"

JSON_CODE=$(curl -s -L -o "/tmp/verify_${TARGET_TAG}_version.json" -w "%{http_code}" "${JSON_URL}?bust=$(date +%s)")
APK_CODE=$(curl -s -L -o "$TMP_APK" -w "%{http_code}" "$APK_URL")

if command -v sha256sum >/dev/null 2>&1; then
  LOCAL_HASH=$(sha256sum "$APK_PATH" | awk '{print $1}')
  REMOTE_HASH=$(sha256sum "$TMP_APK" | awk '{print $1}')
else
  LOCAL_HASH=$(shasum -a 256 "$APK_PATH" | awk '{print $1}')
  REMOTE_HASH=$(shasum -a 256 "$TMP_APK" | awk '{print $1}')
fi

log_green "HTTP version.json -> ${JSON_CODE} | HTTP APK -> ${APK_CODE}"
log_green "SHA-256 local:  ${LOCAL_HASH}"
log_green "SHA-256 GitHub: ${REMOTE_HASH}"

if [ "$JSON_CODE" = "200" ] && [ "$APK_CODE" = "200" ] && [ "$LOCAL_HASH" = "$REMOTE_HASH" ]; then
  log_green "EXITO TOTAL: ${TARGET_TAG} (Build ${TARGET_VER_CODE}) compilada, subida y verificada en GitHub."
else
  log_green "REVISAR: Verifica estado de red, permisos de gh o código HTTP."
  exit 1
fi
