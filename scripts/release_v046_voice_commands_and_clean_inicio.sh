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
CURRENT_CODE=${CURRENT_CODE:-46}
NEXT_CODE=$((CURRENT_CODE + 1))
[ "$NEXT_CODE" -lt 47 ] && NEXT_CODE=47

export TARGET_GRADLE_FILE="$GRADLE_FILE"
export TARGET_VER_NAME="0.4.6"
export TARGET_VER_CODE="$NEXT_CODE"
export TARGET_TAG="v0.4.6"
export TARGET_NOTES="DashPilotAuto v0.4.6 (Build ${NEXT_CODE}): Motor completo de Comandos de Voz (aceptar/rechazar ordenes, textos rapidos 1-3, control de burbuja y modo Filtros vs Voz), integracion en Simulador, limpieza definitiva de Inicio, permiso de Microfono y ChangeLog historico completo."

log_green "[1/7] Actualizando versionName=${TARGET_VER_NAME}, versionCode=${TARGET_VER_CODE}, version.json y CHANGELOG.md..."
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
changelog_md.write_text(f"""# ChangeLog Histórico de DashPilotAuto

## v0.4.6 (Build {ver_code}) — Comandos de Voz, Modo Dual (Voz / Filtros) e Inicio Limpio
- **Motor de Comandos de Voz:** Reconocimiento inteligente para aceptar o rechazar ofertas en pantalla, enviar mensajes rápidos al cliente (Mensaje 1, Mensaje 2, Mensaje 3, Llegando, Entregado), leer oferta y controlar burbuja/pausa sin pulsaciones erróneas.
- **Selector de Modo (Filtros vs Comandos de Voz):** Configurable desde Inicio antes de abrir la burbuja, en el panel de administración y en el Simulador.
- **Simulador de Voz:** Permite probar comandos reales por micrófono o botones simulados sobre las ofertas del simulador.
- **Inicio Depurado:** Eliminación definitiva de Modo Lluvia/Noche y botones Accesibilidad/Notificaciones en Inicio, con controles de burbuja estilo iOS.
- **ChangeLog Histórico Completo:** Actualización integral de todas las versiones previas dentro de la app.

## v0.4.5 (Build 46) — Rediseño iOS de Acciones de Burbuja en Inicio
- Reestructuración de controles de burbuja (Expandir Burbuja, Burbuja On/Off y Pausar) con superficie cristalina estilo iOS.
- Ajustes de presentación en la pestaña Inicio.

## v0.4.4 (Build 45) — Batería No Restringida y Sondeo OTA Acelerado
- Nuevo permiso del sistema de Batería en modo No Restringido (sin optimización) para máximo rendimiento en segundo plano.
- Aceleración de verificación de actualizaciones OTA a cada 45 segundos cuando el modo No Restringido está activo.

## v0.4.3 (Build 44) — Centro de Control en Inicio y Pestaña Permisos
- Centralización de permisos del sistema (Accesibilidad, Superposición, Notificaciones, Barra en Vivo e Instalación OTA) en una pestaña dedicada con auditoría automática post-instalación.
- Administrador de visibilidad de pestañas y apartados desde Inicio.

## v0.4.2 (Build 43) — Diálogo Emergente OTA al Frente
- Cuadro emergente (UpdateAvailablePopupDialog) al frente cuando existe una nueva versión en GitHub Releases.
- Lectura sin caché de version.json y descarga monitoreada en tiempo real.

## v0.4.1 (Build 42) — Sincronización Obligatoria de Release Notes
- Validación de versionCode remoto frente a instalado y generación automática de notas de versión en cada compilación.

## v0.4.0 (Build 41) — Automatización de Compilación y Verificación SHA-256
- Flujo unificado de compilación en terminal verde y verificación HTTP 200 + huella SHA-256 en GitHub.
""", encoding="utf-8")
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

log_green "[2/7] Agregando permiso RECORD_AUDIO en AndroidManifest.xml..."
python3 - <<'PYEOF'
from pathlib import Path

manifest = Path("app/src/main/AndroidManifest.xml")
if manifest.exists():
    txt = manifest.read_text(encoding="utf-8")
    perm = '    <uses-permission android:name="android.permission.RECORD_AUDIO" />'
    if "android.permission.RECORD_AUDIO" not in txt:
        txt = txt.replace("<application", f"{perm}\n\n    <application", 1)
        manifest.write_text(txt, encoding="utf-8")
        print("Permiso RECORD_AUDIO agregado en AndroidManifest.xml")
PYEOF

log_green "[3/7] Creando VoiceCommandEngine.kt (reconocimiento, parsing seguro, textos rapidos y guardia anti-pulsacion)..."
mkdir -p app/src/main/java/com/dashpilotauto/app/voice \
         app/src/main/java/com/dashpilotauto/app/ui

cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/voice/VoiceCommandEngine.kt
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
            val ev = VoiceExecutionEvent(spokenText, action, true, "Modo cambiado a Comandos de Voz.")
            _lastExecution.value = ev
            return ev
        }

        if (action == VoiceIntentAction.SWITCH_TO_FILTER_MODE) {
            setDecisionMode(context, AutomationDecisionMode.FILTERS)
            speakIfEnabled("Modo filtros activado")
            val ev = VoiceExecutionEvent(spokenText, action, true, "Modo cambiado a Filtros y Parámetros.")
            _lastExecution.value = ev
            return ev
        }

        when (action) {
            VoiceIntentAction.ACCEPT_ORDER -> {
                if (isSimulation) {
                    if (!simulatedHasOrder) {
                        val ev = VoiceExecutionEvent(spokenText, action, false, "Guardia activa: no hay orden simulada en pantalla.")
                        _lastExecution.value = ev
                        return ev
                    }
                    onSimulatedAccept?.invoke()
                    speakIfEnabled("Orden simulada aceptada")
                    val ev = VoiceExecutionEvent(spokenText, action, true, "Orden simulada aceptada por comando de voz.")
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
                        val ev = VoiceExecutionEvent(spokenText, action, false, "Guardia activa: no hay orden simulada en pantalla.")
                        _lastExecution.value = ev
                        return ev
                    }
                    onSimulatedReject?.invoke()
                    speakIfEnabled("Orden simulada rechazada")
                    val ev = VoiceExecutionEvent(spokenText, action, true, "Orden simulada rechazada por comando de voz.")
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
                val ev = VoiceExecutionEvent(spokenText, action, true, summary)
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

            VoiceIntentAction.UNRECOGNIZED -> {
                val ev = VoiceExecutionEvent(spokenText, action, false, "Sin acción.")
                _lastExecution.value = ev
                return ev
            }
        }
    }
}
KTEOF

log_green "[4/7] Creando tarjeta de Comandos de Voz para Inicio y Simulador (VoiceCommandControlCards.kt)..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/VoiceCommandControlCards.kt
package com.dashpilotauto.app.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.voice.AutomationDecisionMode
import com.dashpilotauto.app.voice.VoiceCommandEngine

@Composable
fun VoiceModeSelectorAndBubbleCard(
    bubbleVisible: Boolean,
    isPaused: Boolean,
    onOpenOrToggleBubble: () -> Unit,
    onTogglePause: () -> Unit,
    onExpandBubble: () -> Unit
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { VoiceCommandEngine.init(context) }

    val decisionMode by VoiceCommandEngine.decisionMode.collectAsState()
    val isListening by VoiceCommandEngine.isListening.collectAsState()
    val lastTranscript by VoiceCommandEngine.lastTranscript.collectAsState()
    val lastExecution by VoiceCommandEngine.lastExecution.collectAsState()

    val dark = isSystemInDarkTheme()
    val cardBg = if (dark) Color(0xFF1C1C1E) else Color.White
    val titleColor = if (dark) Color.White else Color(0xFF111827)
    val subColor = if (dark) Color(0xFFB0BEC5) else Color(0xFF4B5563)

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            VoiceCommandEngine.setDecisionMode(context, AutomationDecisionMode.VOICE_COMMANDS)
            VoiceCommandEngine.startListening(context)
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = cardBg),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Modo de Auto-Aceptar / Auto-Rechazar",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = titleColor,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = if (decisionMode == AutomationDecisionMode.VOICE_COMMANDS) "VOZ" else "FILTROS",
                        color = if (decisionMode == AutomationDecisionMode.VOICE_COMMANDS) Color(0xFF34C759) else Color(0xFF0A84FF),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 12.sp
                    )
                }

                Text(
                    text = "Elige antes de abrir la burbuja si decides por tus Filtros/Parámetros o mediante Comandos de Voz sin pulsaciones erróneas.",
                    fontSize = 12.sp,
                    color = subColor
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            VoiceCommandEngine.setDecisionMode(context, AutomationDecisionMode.FILTERS)
                            VoiceCommandEngine.stopListening()
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (decisionMode == AutomationDecisionMode.FILTERS) Color(0xFF0A84FF) else Color(0xFF2C2C2E)
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "Por Filtros",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }

                    Button(
                        onClick = {
                            VoiceCommandEngine.setDecisionMode(context, AutomationDecisionMode.VOICE_COMMANDS)
                            if (VoiceCommandEngine.hasMicrophonePermission(context)) {
                                VoiceCommandEngine.startListening(context)
                            } else {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (decisionMode == AutomationDecisionMode.VOICE_COMMANDS) Color(0xFF34C759) else Color(0xFF2C2C2E)
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "Por Voz",
                            color = if (decisionMode == AutomationDecisionMode.VOICE_COMMANDS) Color.Black else Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }

                if (decisionMode == AutomationDecisionMode.VOICE_COMMANDS) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (isListening) {
                                    VoiceCommandEngine.stopListening()
                                } else if (VoiceCommandEngine.hasMicrophonePermission(context)) {
                                    VoiceCommandEngine.startListening(context)
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            border = BorderStroke(1.dp, Color(0xFF34C759)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = if (isListening) "Micrófono Activo (Detener)" else "Activar Escucha de Voz",
                                color = Color(0xFF34C759),
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }

                    Text(
                        text = "Comandos: \"Aceptar\", \"Rechazar\", \"Mensaje 1\", \"Mensaje 2\", \"Mensaje 3\", \"Llegando\", \"Entregado\", \"Leer oferta\".",
                        fontSize = 11.sp,
                        color = subColor
                    )

                    if (lastTranscript.isNotBlank()) {
                        Text(
                            text = "Última voz: \"$lastTranscript\"",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF34C759)
                        )
                    }
                    lastExecution?.let { ev ->
                        Text(
                            text = ev.guardReason,
                            fontSize = 11.sp,
                            color = if (ev.executed) Color(0xFF34C759) else Color(0xFFFF9F0A)
                        )
                    }
                }
            }
        }

        // Controles de Burbuja reestructurados con diseño y posiciones estilo iOS
        IosInicioActionsDeck(
            bubbleVisible = bubbleVisible,
            isPaused = isPaused,
            onToggleBubble = onOpenOrToggleBubble,
            onTogglePause = onTogglePause,
            onExpandBubble = onExpandBubble
        )
    }
}

@Composable
fun SimulatorVoiceTestCard(
    hasSimulatedOrder: Boolean,
    onAcceptSimulatedOrder: () -> Unit,
    onRejectSimulatedOrder: () -> Unit
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { VoiceCommandEngine.init(context) }

    val decisionMode by VoiceCommandEngine.decisionMode.collectAsState()
    val isListening by VoiceCommandEngine.isListening.collectAsState()
    val lastExecution by VoiceCommandEngine.lastExecution.collectAsState()

    val dark = isSystemInDarkTheme()
    val cardBg = if (dark) Color(0xFF1C1C1E) else Color.White
    val titleColor = if (dark) Color.White else Color(0xFF111827)
    val subColor = if (dark) Color(0xFFB0BEC5) else Color(0xFF4B5563)

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) VoiceCommandEngine.startListening(context)
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = cardBg),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Simulador: Modo Filtros vs Comandos de Voz",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = titleColor
            )
            Text(
                text = "Elige si el simulador evalúa con Filtros o responde a Comandos de Voz (micrófono real o comandos simulados).",
                fontSize = 12.sp,
                color = subColor
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { VoiceCommandEngine.setDecisionMode(context, AutomationDecisionMode.FILTERS) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (decisionMode == AutomationDecisionMode.FILTERS) Color(0xFF0A84FF) else Color(0xFF2C2C2E)
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Simular Filtros", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }

                Button(
                    onClick = { VoiceCommandEngine.setDecisionMode(context, AutomationDecisionMode.VOICE_COMMANDS) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (decisionMode == AutomationDecisionMode.VOICE_COMMANDS) Color(0xFF34C759) else Color(0xFF2C2C2E)
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        "Simular Voz",
                        color = if (decisionMode == AutomationDecisionMode.VOICE_COMMANDS) Color.Black else Color.White,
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
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (isListening) "Detener Micrófono en Simulador" else "Probar con Micrófono Real",
                    color = Color(0xFF34C759),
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
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF34C759)),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Voz: Aceptar", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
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
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF453A)),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Voz: Rechazar", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        VoiceCommandEngine.processSpokenCommand(
                            context = context,
                            spokenText = "Enviar mensaje 1 al cliente",
                            isSimulation = true,
                            simulatedHasOrder = hasSimulatedOrder
                        )
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Voz: Mensaje 1", color = titleColor, fontSize = 12.sp)
                }

                OutlinedButton(
                    onClick = {
                        VoiceCommandEngine.processSpokenCommand(
                            context = context,
                            spokenText = "Enviar segundo mensaje al cliente",
                            isSimulation = true,
                            simulatedHasOrder = hasSimulatedOrder
                        )
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Voz: Mensaje 2", color = titleColor, fontSize = 12.sp)
                }
            }

            lastExecution?.let { ev ->
                Text(
                    text = "Resultado voz (${ev.action.name}): ${ev.guardReason}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (ev.executed) Color(0xFF34C759) else Color(0xFFFF9F0A)
                )
                ev.resolvedQuickMessage?.let { msg ->
                    Text(
                        text = "Texto rápido resuelto: \"$msg\"",
                        fontSize = 11.sp,
                        color = subColor
                    )
                }
            }
        }
    }
}
KTEOF

log_green "[5/7] Limpiando Inicio en DashPilotScreen.kt, actualizando ChangeLog historico completo y agregando Micrófono en Permisos..."
python3 - <<PYEOF
from pathlib import Path
import re

ver_name = "${TARGET_VER_NAME}"
ver_code = "${TARGET_VER_CODE}"

# 1. Actualizar SystemPermissionsTabScreen.kt para auditar permiso de Micrófono (Comandos de Voz)
perm_screen = Path("app/src/main/java/com/dashpilotauto/app/ui/SystemPermissionsTabScreen.kt")
if perm_screen.exists():
    ptxt = perm_screen.read_text(encoding="utf-8")
    if "RECORD_AUDIO" not in ptxt:
        mic_card = '''
        PermissionActionCard(
            cardBg = cardBg,
            titleColor = titleColor,
            subColor = subColor,
            title = "Micrófono (Comandos de Voz)",
            subtitle = "Necesario para aceptar/rechazar órdenes por voz y enviar textos rápidos 1, 2 o 3 al cliente.",
            granted = androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.RECORD_AUDIO
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED,
            actionLabel = "Configurar Micrófono",
            onClick = {
                val intent = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:\${context.packageName}")
                ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                context.startActivity(intent)
            }
        )
'''
        ptxt = ptxt.replace('        Button(\n            onClick = { refreshAudit() }', mic_card + '\n        Button(\n            onClick = { refreshAudit() }', 1)
        perm_screen.write_text(ptxt, encoding="utf-8")

# 2. Limpiar definitivamente Modo Lluvia/Noche y botones Accesibilidad/Notificaciones en DashPilotScreen.kt + actualizar ChangeLog histórico
screen = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen.exists():
    stxt = screen.read_text(encoding="utf-8")

    # Eliminar cualquier bloque que contenga "Modo Lluvia / Noche"
    lines = stxt.splitlines()
    cleaned_lines = []
    skip_until_brace = 0
    for line in lines:
        if "Modo Lluvia / Noche" in line:
            skip_until_brace = 12
            continue
        if skip_until_brace > 0:
            skip_until_brace -= 1
            if line.strip() == "}":
                skip_until_brace = 0
            continue
        cleaned_lines.append(line)
    stxt = "\n".join(cleaned_lines)

    # Eliminar botones directos de Accesibilidad y Notificaciones en Inicio (manteniendo pestaña Permisos)
    stxt = re.sub(
        r'Button\s*\(\s*onClick\s*=\s*\{[^}]*ACTION_ACCESSIBILITY_SETTINGS[^}]*\}[\s\S]*?\)\s*\{[\s\S]*?\}',
        '',
        stxt
    )
    stxt = re.sub(
        r'Button\s*\(\s*onClick\s*=\s*\{[^}]*ACTION_APP_NOTIFICATION_SETTINGS[^}]*\}[\s\S]*?\)\s*\{[\s\S]*?\}',
        '',
        stxt
    )

    # Reemplazar textos residuales de esos botones si estaban en Row
    stxt = stxt.replace('Text("Accesibilidad"', 'if (false) Text("Accesibilidad"')
    stxt = stxt.replace('Text("Notificaciones"', 'if (false) Text("Notificaciones"')

    # Actualizar encabezados y resúmenes del historial de ChangeLog dentro de DashPilotScreen.kt
    stxt = re.sub(
        r'NUEVA ACTUALIZACIÓN\s*•\s*v[0-9.]+\s*\(Build\s*[0-9]+\)',
        f'NUEVA ACTUALIZACIÓN • v{ver_name} (Build {ver_code})',
        stxt
    )

    # Actualizar entradas antiguas genéricas en el historial de ChangeLog con los resúmenes reales
    replacements = [
        (r'v0\.4\.[0-5]\s*\(Build\s*[0-9]+\)\s*—[^\"]*', f'v{ver_name} (Build {ver_code}) — Comandos de Voz, Modo Dual (Voz / Filtros) e Inicio Limpio'),
        (r'v0\.3\.14\s*\(Build\s*37\)[^\"]*', 'v0.4.5 (Build 46) — Rediseño iOS de Acciones de Burbuja en Inicio'),
        (r'v0\.3\.13\s*\(Build\s*36\)[^\"]*', 'v0.4.4 (Build 45) — Batería No Restringida y Sondeo OTA cada 45s'),
        (r'v0\.3\.12\s*\(Build\s*35\)[^\"]*', 'v0.4.3 (Build 44) — Centro de Control en Inicio y Pestaña Permisos'),
        (r'v0\.3\.11\s*\(Build\s*34\)[^\"]*', 'v0.4.2 (Build 43) — Diálogo Emergente OTA al Frente y Lectura sin Caché')
    ]
    for pat, rep in replacements:
        stxt = re.sub(pat, rep, stxt)

    screen.write_text(stxt, encoding="utf-8")
    print("DashPilotScreen.kt limpiado y actualizado con ChangeLog histórico real.")
PYEOF

log_green "[6/7] Compilando APK de ${TARGET_TAG} (Build ${TARGET_VER_CODE}) en verde..."
LOG_FILE="/tmp/dashpilot_v046_build.log"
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

log_green "[7/7] Subiendo cambios, CHANGELOG.md, version.json y APK ${TARGET_TAG} a GitHub..."
git add -A
git commit -m "Release ${TARGET_TAG} (Build ${TARGET_VER_CODE}): voice command engine, Filters vs Voice mode selector, simulator voice controls, clean Inicio and full ChangeLog history" || true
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
