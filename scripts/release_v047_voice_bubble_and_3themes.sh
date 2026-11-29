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
CURRENT_CODE=${CURRENT_CODE:-50}
NEXT_CODE=$((CURRENT_CODE + 1))
[ "$NEXT_CODE" -lt 51 ] && NEXT_CODE=51

export TARGET_GRADLE_FILE="$GRADLE_FILE"
export TARGET_VER_NAME="0.4.7"
export TARGET_VER_CODE="$NEXT_CODE"
export TARGET_TAG="v0.4.7"
export TARGET_NOTES="DashPilotAuto v0.4.7 (Build ${NEXT_CODE}): Nueva pestana Comando de Voz, burbuja dinamica con icono de microfono y senal visual/haptica de ejecucion, ajustes adaptativos en burbuja desplegada segun modo activo (Filtros vs Voz vs Dual), y 3 disenos reales diferenciados (iOS 27 Liquid Glass, Android Material 3 Expressive y Samsung One UI 9.0)."

log_green "[1/6] Actualizando versionName=${TARGET_VER_NAME}, versionCode=${TARGET_VER_CODE}, version.json y CHANGELOG.md..."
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
    f"## v{ver_name} (Build {ver_code}) — Pestaña Comando de Voz, Burbuja Adaptativa y 3 Sistemas de Diseño Reales\n"
    "- **Nueva pestaña Comando de Voz:** Administración dedicada para modo Filtros, Comandos de Voz o Dual, confirmación sonora/háptica, historial de comandos y captura de código de portón por voz.\n"
    "- **Burbuja Flotante Dinámica con Señal de Ejecución:** Ícono de micrófono activo dentro del círculo de la burbuja, destello visual de confirmación al reconocer y ejecutar comandos, estado de Auto-Aceptar / Auto-Rechazar y paneles desplegados distintos según la función activa.\n"
    "- **3 Diseños Reales Independientes:** iOS 27 (Liquid Glass con transparencia ajustable Ultra Clear a Fully Tinted), Android (Material 3 Expressive dinámico) y Samsung One UI 9.0 (cabecera ergonómica y bloques modulares 2x2).\n\n"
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

log_green "[2/6] Creando motor de los 3 diseños reales (DesignSystemThemeEngine.kt)..."
mkdir -p app/src/main/java/com/dashpilotauto/app/theme \
         app/src/main/java/com/dashpilotauto/app/voice \
         app/src/main/java/com/dashpilotauto/app/ui

cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/theme/DesignSystemThemeEngine.kt
package com.dashpilotauto.app.theme

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class AppDesignSystem(val displayName: String, val subtitle: String) {
    IOS_27_LIQUID_GLASS(
        displayName = "iOS 27 • Liquid Glass",
        subtitle = "Transparencias, refracción luminosa, profundidad 3D y bordes especulares"
    ),
    ANDROID_MATERIAL_EXPRESSIVE(
        displayName = "Android • Material 3 Expressive",
        subtitle = "Paleta dinámica orgánica Material You, formas píldora y tipografía expresiva"
    ),
    SAMSUNG_ONE_UI_9(
        displayName = "Samsung • One UI 9.0",
        subtitle = "Cabecera ergonómica amplia, tarjetas modulares 26dp y bloques 2x2"
    )
}

data class ResolvedDesignTokens(
    val system: AppDesignSystem,
    val dark: Boolean,
    val screenBackground: Color,
    val headerBrush: Brush,
    val headerTextColor: Color,
    val cardBackground: Color,
    val cardBrush: Brush,
    val cardBorder: BorderStroke?,
    val cardShape: Shape,
    val buttonShape: Shape,
    val pillShape: Shape,
    val primaryAccent: Color,
    val secondaryAccent: Color,
    val acceptGreen: Color,
    val rejectRed: Color,
    val titleColor: Color,
    val bodyColor: Color,
    val fontFamily: FontFamily,
    val titleWeight: FontWeight,
    val cardElevation: Dp
)

object DesignSystemThemeEngine {
    private const val PREFS_NAME = "dashpilot_design_system_v047"
    private const val KEY_DESIGN = "selected_design_system"
    private const val KEY_GLASS_INTENSITY = "ios27_glass_intensity"

    private val _selectedSystem = MutableStateFlow(AppDesignSystem.SAMSUNG_ONE_UI_9)
    val selectedSystem: StateFlow<AppDesignSystem> = _selectedSystem

    // 0.0f = Ultra Clear, 1.0f = Fully Tinted (iOS 27)
    private val _liquidGlassTint = MutableStateFlow(0.45f)
    val liquidGlassTint: StateFlow<Float> = _liquidGlassTint

    fun init(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_DESIGN, AppDesignSystem.SAMSUNG_ONE_UI_9.name)
        _selectedSystem.value = runCatching {
            AppDesignSystem.valueOf(raw ?: AppDesignSystem.SAMSUNG_ONE_UI_9.name)
        }.getOrDefault(AppDesignSystem.SAMSUNG_ONE_UI_9)
        _liquidGlassTint.value = prefs.getFloat(KEY_GLASS_INTENSITY, 0.45f).coerceIn(0.10f, 0.95f)
    }

    fun selectSystem(context: Context, system: AppDesignSystem) {
        _selectedSystem.value = system
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_DESIGN, system.name)
            .apply()
    }

    fun setLiquidGlassTint(context: Context, intensity: Float) {
        val clamped = intensity.coerceIn(0.10f, 0.95f)
        _liquidGlassTint.value = clamped
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat(KEY_GLASS_INTENSITY, clamped)
            .apply()
    }

    @Composable
    fun rememberTokens(): ResolvedDesignTokens {
        val system by selectedSystem.collectAsState()
        val glassTint by liquidGlassTint.collectAsState()
        val dark = isSystemInDarkTheme()

        return when (system) {
            AppDesignSystem.IOS_27_LIQUID_GLASS -> {
                val baseAlpha = (0.38f + glassTint * 0.56f).coerceIn(0.35f, 0.96f)
                val c1 = if (dark) Color(0xFF2A3142).copy(alpha = baseAlpha) else Color.White.copy(alpha = baseAlpha)
                val c2 = if (dark) Color(0xFF171B26).copy(alpha = baseAlpha) else Color(0xFFEAF2FF).copy(alpha = baseAlpha)
                ResolvedDesignTokens(
                    system = system,
                    dark = dark,
                    screenBackground = if (dark) Color(0xFF0A0D14) else Color(0xFFE9F0FA),
                    headerBrush = Brush.linearGradient(
                        listOf(Color(0xFF0A84FF).copy(alpha = 0.88f), Color(0xFF5E5CE6).copy(alpha = 0.86f))
                    ),
                    headerTextColor = Color.White,
                    cardBackground = c1,
                    cardBrush = Brush.verticalGradient(listOf(c1, c2)),
                    cardBorder = BorderStroke(
                        1.2.dp,
                        if (dark) Color.White.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.85f)
                    ),
                    cardShape = RoundedCornerShape(24.dp),
                    buttonShape = RoundedCornerShape(16.dp),
                    pillShape = CircleShape,
                    primaryAccent = Color(0xFF0A84FF),
                    secondaryAccent = Color(0xFF5E5CE6),
                    acceptGreen = Color(0xFF30D158),
                    rejectRed = Color(0xFFFF453A),
                    titleColor = if (dark) Color.White else Color(0xFF0F172A),
                    bodyColor = if (dark) Color(0xFFCBD5E1) else Color(0xFF334155),
                    fontFamily = FontFamily.SansSerif,
                    titleWeight = FontWeight.SemiBold,
                    cardElevation = 10.dp
                )
            }

            AppDesignSystem.ANDROID_MATERIAL_EXPRESSIVE -> {
                val bg = if (dark) Color(0xFF111418) else Color(0xFFF3F6FC)
                val surf = if (dark) Color(0xFF1D222B) else Color(0xFFFFFFFF)
                ResolvedDesignTokens(
                    system = system,
                    dark = dark,
                    screenBackground = bg,
                    headerBrush = Brush.horizontalGradient(
                        listOf(Color(0xFF1A73E8), Color(0xFF00897B))
                    ),
                    headerTextColor = Color.White,
                    cardBackground = surf,
                    cardBrush = Brush.verticalGradient(listOf(surf, surf)),
                    cardBorder = BorderStroke(
                        1.dp,
                        if (dark) Color(0xFF334155) else Color(0xFFD0E1FD)
                    ),
                    cardShape = RoundedCornerShape(28.dp),
                    buttonShape = CircleShape,
                    pillShape = CircleShape,
                    primaryAccent = Color(0xFF1A73E8),
                    secondaryAccent = Color(0xFF00897B),
                    acceptGreen = Color(0xFF1E8E3E),
                    rejectRed = Color(0xFFD93025),
                    titleColor = if (dark) Color(0xFFE2E8F0) else Color(0xFF111827),
                    bodyColor = if (dark) Color(0xFF94A3B8) else Color(0xFF475569),
                    fontFamily = FontFamily.SansSerif,
                    titleWeight = FontWeight.ExtraBold,
                    cardElevation = 3.dp
                )
            }

            AppDesignSystem.SAMSUNG_ONE_UI_9 -> {
                val bg = if (dark) Color(0xFF000000) else Color(0xFFF2F2F7)
                val surf = if (dark) Color(0xFF17171A) else Color(0xFFFFFFFF)
                ResolvedDesignTokens(
                    system = system,
                    dark = dark,
                    screenBackground = bg,
                    headerBrush = Brush.horizontalGradient(
                        listOf(Color(0xFFC8102E), Color(0xFFE63946))
                    ),
                    headerTextColor = Color.White,
                    cardBackground = surf,
                    cardBrush = Brush.verticalGradient(listOf(surf, surf)),
                    cardBorder = BorderStroke(
                        0.8.dp,
                        if (dark) Color(0xFF2C2C32) else Color(0xFFE5E5EA)
                    ),
                    cardShape = RoundedCornerShape(26.dp),
                    buttonShape = RoundedCornerShape(20.dp),
                    pillShape = RoundedCornerShape(50),
                    primaryAccent = Color(0xFF0381FE),
                    secondaryAccent = Color(0xFFC8102E),
                    acceptGreen = Color(0xFF28CD41),
                    rejectRed = Color(0xFFFF3B30),
                    titleColor = if (dark) Color.White else Color(0xFF000000),
                    bodyColor = if (dark) Color(0xFFA1A1AA) else Color(0xFF52525B),
                    fontFamily = FontFamily.Default,
                    titleWeight = FontWeight.Bold,
                    cardElevation = 2.dp
                )
            }
        }
    }
}
KTEOF

log_green "[3/6] Ampliando VoiceCommandEngine.kt con modo Dual, señal de confirmación háptica/sonora y funciones activables en burbuja..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/voice/VoiceCommandEngine.kt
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.text.Normalizer
import java.util.Locale

enum class AutomationDecisionMode(val label: String) {
    FILTERS("Filtros y Parámetros"),
    VOICE_COMMANDS("Comandos de Voz"),
    DUAL_FILTERS_AND_VOICE("Dual (Filtros + Voz)")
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
    private const val PREFS_NAME = "dashpilot_voice_prefs_v047"
    private const val KEY_MODE = "decision_mode"
    private const val KEY_VOICE_FEEDBACK = "voice_tts_feedback"
    private const val KEY_HAPTIC_SIGNAL = "voice_haptic_signal"
    private const val KEY_BUBBLE_FEATURES = "bubble_features_csv"

    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var keepListening = false

    private val _decisionMode = MutableStateFlow(AutomationDecisionMode.FILTERS)
    val decisionMode: StateFlow<AutomationDecisionMode> = _decisionMode

    private val _bubbleFeatures = MutableStateFlow(BubbleFeatureSelection())
    val bubbleFeatures: StateFlow<BubbleFeatureSelection> = _bubbleFeatures

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening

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

    var onExecuteAcceptOrder: (() -> Boolean)? = null
    var onExecuteRejectOrder: (() -> Boolean)? = null
    var onExecuteSendCustomerText: ((slotIndex: Int, resolvedText: String) -> Boolean)? = null
    var onSaveVoiceGateCode: ((code: String) -> Unit)? = null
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
        _hapticFeedbackEnabled.value = prefs.getBoolean(KEY_HAPTIC_SIGNAL, true)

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
        _lastSignalBanner.value = "Escuchando voz..."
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
                        mainHandler.postDelayed({ startRecognizerInternal(appCtx) }, 400L)
                    }
                }

                override fun onResults(results: Bundle?) {
                    val best = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    if (best.isNotBlank()) {
                        _lastTranscript.value = best
                        processSpokenCommand(appCtx, best, isSimulation = false)
                    }
                    if (keepListening) {
                        mainHandler.postDelayed({ startRecognizerInternal(appCtx) }, 260L)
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
                if (isSimulation) {
                    if (!simulatedHasOrder) {
                        val ev = VoiceExecutionEvent(spokenText = spokenText, action = action, executed = false, guardReason = "Guardia activa: no hay orden simulada en pantalla.")
                        _lastSignalBanner.value = "Sin orden simulada"
                        recordEvent(ev)
                        return ev
                    }
                    onSimulatedAccept?.invoke()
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
                if (isSimulation) {
                    if (!simulatedHasOrder) {
                        val ev = VoiceExecutionEvent(spokenText = spokenText, action = action, executed = false, guardReason = "Guardia activa: no hay orden simulada en pantalla.")
                        _lastSignalBanner.value = "Sin orden simulada"
                        recordEvent(ev)
                        return ev
                    }
                    onSimulatedReject?.invoke()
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
                if (isSimulation) {
                    onSimulatedQuickText?.invoke(slot, resolvedMsg)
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

log_green "[4/6] Creando nueva pestaña 'Comando de Voz', burbuja adaptativa (DynamicBubbleOverlayCard) y selector individual de los 3 diseños..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/VoiceCommandTabScreen.kt
package com.dashpilotauto.app.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.theme.AppDesignSystem
import com.dashpilotauto.app.theme.DesignSystemThemeEngine
import com.dashpilotauto.app.voice.AutomationDecisionMode
import com.dashpilotauto.app.voice.VoiceCommandEngine

@Composable
fun VoiceCommandTabScreen(
    isPaused: Boolean = false,
    onTogglePause: () -> Unit = {}
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        VoiceCommandEngine.init(context)
        DesignSystemThemeEngine.init(context)
    }

    val tokens = DesignSystemThemeEngine.rememberTokens()
    val decisionMode by VoiceCommandEngine.decisionMode.collectAsState()
    val features by VoiceCommandEngine.bubbleFeatures.collectAsState()
    val isListening by VoiceCommandEngine.isListening.collectAsState()
    val signalPulse by VoiceCommandEngine.commandSignalPulse.collectAsState()
    val signalBanner by VoiceCommandEngine.lastSignalBanner.collectAsState()
    val lastTranscript by VoiceCommandEngine.lastTranscript.collectAsState()
    val history by VoiceCommandEngine.executionHistory.collectAsState()
    val voiceTts by VoiceCommandEngine.voiceFeedbackEnabled.collectAsState()
    val hapticOn by VoiceCommandEngine.hapticFeedbackEnabled.collectAsState()

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) VoiceCommandEngine.startListening(context)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.screenBackground)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Comando de Voz y Control de Burbuja",
            fontSize = 21.sp,
            fontWeight = tokens.titleWeight,
            color = tokens.titleColor
        )
        Text(
            text = "Administra cómo decide la burbuja en DoorDash (Filtros, Voz o Dual), configura señales de ejecución y prueba comandos en vivo.",
            fontSize = 13.sp,
            color = tokens.bodyColor
        )

        // Vista previa en vivo de la Burbuja Circular + Burbuja Desplegada Adaptativa
        DynamicBubblePreviewAndControlCard(
            isPaused = isPaused,
            onTogglePause = onTogglePause
        )

        // Selector de Modo de Automatización
        Surface(
            shape = tokens.cardShape,
            color = tokens.cardBackground,
            border = tokens.cardBorder,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "1. Modo de Decisión para Órdenes DoorDash",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = tokens.titleColor
                )
                AutomationDecisionMode.entries.forEach { mode ->
                    val selected = decisionMode == mode
                    OutlinedButton(
                        onClick = {
                            VoiceCommandEngine.setDecisionMode(context, mode)
                            if (mode != AutomationDecisionMode.FILTERS && VoiceCommandEngine.hasMicrophonePermission(context)) {
                                VoiceCommandEngine.startListening(context)
                            }
                        },
                        shape = tokens.buttonShape,
                        border = BorderStroke(
                            if (selected) 2.dp else 1.dp,
                            if (selected) tokens.acceptGreen else tokens.bodyColor.copy(alpha = 0.35f)
                        ),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (selected) tokens.acceptGreen.copy(alpha = 0.16f) else Color.Transparent
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = mode.label,
                                fontWeight = FontWeight.Bold,
                                color = tokens.titleColor,
                                fontSize = 14.sp
                            )
                            Text(
                                text = if (selected) "ACTIVO" else "Elegir",
                                color = if (selected) tokens.acceptGreen else tokens.primaryAccent,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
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
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isListening) tokens.rejectRed else tokens.acceptGreen
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (isListening) Icons.Default.MicOff else Icons.Default.Mic,
                            contentDescription = null,
                            tint = if (isListening) Color.White else Color.Black
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isListening) "Detener Micrófono" else "Activar Micrófono",
                            color = if (isListening) Color.White else Color.Black,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Selector de Funciones Activas dentro de la Burbuja
        Surface(
            shape = tokens.cardShape,
            color = tokens.cardBackground,
            border = tokens.cardBorder,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "2. Funciones Activas en la Burbuja Flotante",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = tokens.titleColor
                )
                FeatureToggleRow("Auto-Aceptar Ofertas (✓)", features.autoAcceptEnabled, tokens.titleColor) {
                    VoiceCommandEngine.updateBubbleFeatures(context, features.copy(autoAcceptEnabled = it))
                }
                FeatureToggleRow("Auto-Rechazar Ofertas (✕)", features.autoRejectEnabled, tokens.titleColor) {
                    VoiceCommandEngine.updateBubbleFeatures(context, features.copy(autoRejectEnabled = it))
                }
                FeatureToggleRow("Comandos de Voz en Burbuja (🎙)", features.voiceCommandsEnabled, tokens.titleColor) {
                    VoiceCommandEngine.updateBubbleFeatures(context, features.copy(voiceCommandsEnabled = it))
                }
                FeatureToggleRow("Textos Rápidos al Cliente (1, 2, 3)", features.quickTextsEnabled, tokens.titleColor) {
                    VoiceCommandEngine.updateBubbleFeatures(context, features.copy(quickTextsEnabled = it))
                }
                FeatureToggleRow("Captura de Portones y Radar Propina", features.gateCaptureEnabled, tokens.titleColor) {
                    VoiceCommandEngine.updateBubbleFeatures(context, features.copy(gateCaptureEnabled = it, hiddenTipRadarEnabled = it))
                }
                FeatureToggleRow("Confirmación por Voz (TTS)", voiceTts, tokens.titleColor) {
                    VoiceCommandEngine.setVoiceFeedbackEnabled(context, it)
                }
                FeatureToggleRow("Señal Háptica / Vibración al Ejecutar", hapticOn, tokens.titleColor) {
                    VoiceCommandEngine.setHapticFeedbackEnabled(context, it)
                }
            }
        }

        // Prueba rápida y guía de comandos
        Surface(
            shape = tokens.cardShape,
            color = tokens.cardBackground,
            border = tokens.cardBorder,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "3. Comandos Soportados y Prueba Instantánea",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = tokens.titleColor
                )
                Text(
                    text = "• Órdenes: \"Aceptar\", \"Agarra\", \"Rechazar\", \"Declinar\", \"Leer oferta\"\n• Cliente: \"Mensaje 1\", \"Segundo mensaje\", \"Mensaje 3\", \"Llegando\", \"Entregado\"\n• Portón y Burbuja: \"Guardar portón 4580\", \"Expandir burbuja\", \"Pausar\", \"Modo voz\", \"Modo filtros\"",
                    fontSize = 12.sp,
                    color = tokens.bodyColor
                )

                val signalBg by animateColorAsState(
                    targetValue = if (signalPulse) tokens.acceptGreen.copy(alpha = 0.28f) else tokens.primaryAccent.copy(alpha = 0.14f),
                    label = "signal_bg"
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = signalBg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "Señal en vivo: $signalBanner",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp,
                            color = if (signalPulse) tokens.acceptGreen else tokens.titleColor
                        )
                        if (lastTranscript.isNotBlank()) {
                            Text(
                                text = "Último audio detectado: \"$lastTranscript\"",
                                fontSize = 12.sp,
                                color = tokens.bodyColor
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            VoiceCommandEngine.processSpokenCommand(
                                context = context,
                                spokenText = "Aceptar orden",
                                isSimulation = true,
                                simulatedHasOrder = true
                            )
                        },
                        shape = tokens.buttonShape,
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.acceptGreen),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Probar: Aceptar", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    Button(
                        onClick = {
                            VoiceCommandEngine.processSpokenCommand(
                                context = context,
                                spokenText = "Enviar segundo mensaje",
                                isSimulation = true,
                                simulatedHasOrder = true
                            )
                        },
                        shape = tokens.buttonShape,
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Probar: Mensaje 2", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }

                if (history.isNotEmpty()) {
                    Text(
                        text = "Historial reciente de comandos:",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = tokens.titleColor
                    )
                    history.take(5).forEach { item ->
                        Text(
                            text = "${if (item.executed) "✓" else "⚠"} [${item.action.name}] ${item.guardReason}",
                            fontSize = 11.sp,
                            color = if (item.executed) tokens.acceptGreen else Color(0xFFFF9F0A)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(104.dp).navigationBarsPadding())
    }
}

@Composable
private fun FeatureToggleRow(
    label: String,
    checked: Boolean,
    textColor: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, fontSize = 13.sp, color = textColor, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun DynamicBubblePreviewAndControlCard(
    isPaused: Boolean,
    onTogglePause: () -> Unit
) {
    val context = LocalContext.current
    val tokens = DesignSystemThemeEngine.rememberTokens()
    val decisionMode by VoiceCommandEngine.decisionMode.collectAsState()
    val features by VoiceCommandEngine.bubbleFeatures.collectAsState()
    val isListening by VoiceCommandEngine.isListening.collectAsState()
    val signalPulse by VoiceCommandEngine.commandSignalPulse.collectAsState()
    val signalBanner by VoiceCommandEngine.lastSignalBanner.collectAsState()

    val isVoiceActive = features.voiceCommandsEnabled ||
        decisionMode == AutomationDecisionMode.VOICE_COMMANDS ||
        decisionMode == AutomationDecisionMode.DUAL_FILTERS_AND_VOICE

    val bubbleCircleColor by animateColorAsState(
        targetValue = when {
            signalPulse -> tokens.acceptGreen
            isVoiceActive && isListening -> Color(0xFF0A84FF)
            isPaused -> Color(0xFFFF9F0A)
            else -> tokens.primaryAccent
        },
        label = "bubble_circle_color"
    )

    Surface(
        shape = tokens.cardShape,
        color = tokens.cardBackground,
        border = BorderStroke(
            width = if (signalPulse) 2.dp else 1.dp,
            color = if (signalPulse) tokens.acceptGreen else tokens.primaryAccent.copy(alpha = 0.4f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                // Círculo de la burbuja con ícono de Micrófono cuando Comando de Voz está activo
                Surface(
                    shape = CircleShape,
                    color = bubbleCircleColor,
                    modifier = Modifier.size(56.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isVoiceActive) {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = "Micrófono Activo en Burbuja",
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        } else {
                            Text(
                                text = "DP",
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 18.sp
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Burbuja Flotante • ${decisionMode.label}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = tokens.titleColor
                    )
                    Text(
                        text = "Señal: $signalBanner",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (signalPulse) tokens.acceptGreen else tokens.bodyColor
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (features.autoAcceptEnabled) "✓ Auto-Aceptar ON" else "✓ Auto-Aceptar OFF",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (features.autoAcceptEnabled) tokens.acceptGreen else tokens.bodyColor
                        )
                        Text(
                            text = if (features.autoRejectEnabled) "✕ Auto-Rechazar ON" else "✕ Auto-Rechazar OFF",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (features.autoRejectEnabled) tokens.rejectRed else tokens.bodyColor
                        )
                    }
                }
            }

            // Panel desplegado dinámico de la burbuja: cambia sus ajustes según la función activa
            if (isVoiceActive) {
                Text(
                    text = "Ajustes de Burbuja Desplegada (Modo Comando de Voz):",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = tokens.primaryAccent
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            VoiceCommandEngine.processSpokenCommand(context, "Aceptar orden", isSimulation = true, simulatedHasOrder = true)
                        },
                        shape = tokens.buttonShape,
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.acceptGreen),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Voz Aceptar", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = {
                            VoiceCommandEngine.processSpokenCommand(context, "Rechazar orden", isSimulation = true, simulatedHasOrder = true)
                        },
                        shape = tokens.buttonShape,
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.rejectRed),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Voz Rechazar", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            VoiceCommandEngine.processSpokenCommand(context, "Mensaje 1", isSimulation = true, simulatedHasOrder = true)
                        },
                        shape = tokens.buttonShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Texto 1", fontSize = 11.sp, color = tokens.titleColor)
                    }
                    OutlinedButton(
                        onClick = {
                            VoiceCommandEngine.processSpokenCommand(context, "Mensaje 2", isSimulation = true, simulatedHasOrder = true)
                        },
                        shape = tokens.buttonShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Texto 2", fontSize = 11.sp, color = tokens.titleColor)
                    }
                    OutlinedButton(
                        onClick = {
                            VoiceCommandEngine.processSpokenCommand(context, "Leer oferta", isSimulation = true, simulatedHasOrder = true)
                        },
                        shape = tokens.buttonShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Leer Oferta", fontSize = 11.sp, color = tokens.titleColor)
                    }
                }
            } else {
                Text(
                    text = "Ajustes de Burbuja Desplegada (Modo Automatización por Filtros):",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = tokens.primaryAccent
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = onTogglePause,
                        shape = tokens.buttonShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isPaused) tokens.acceptGreen else Color(0xFFFF9F0A)
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                            contentDescription = null,
                            tint = Color.Black,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isPaused) "Producir" else "Pausa",
                            color = Color.Black,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                    Surface(
                        shape = tokens.buttonShape,
                        color = tokens.acceptGreen.copy(alpha = 0.18f),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = tokens.acceptGreen, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Verificada", color = tokens.acceptGreen, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                    Surface(
                        shape = tokens.buttonShape,
                        color = tokens.rejectRed.copy(alpha = 0.18f),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Close, contentDescription = null, tint = tokens.rejectRed, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Rechazada", color = tokens.rejectRed, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DesignSystemSelectorCard() {
    val context = LocalContext.current
    LaunchedEffect(Unit) { DesignSystemThemeEngine.init(context) }

    val selected by DesignSystemThemeEngine.selectedSystem.collectAsState()
    val glassTint by DesignSystemThemeEngine.liquidGlassTint.collectAsState()
    val tokens = DesignSystemThemeEngine.rememberTokens()

    Surface(
        shape = tokens.cardShape,
        color = tokens.cardBackground,
        border = tokens.cardBorder,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Sistema de Diseño Visual (3 Estilos Reales)",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = tokens.titleColor
            )
            AppDesignSystem.entries.forEach { sys ->
                val isSelected = selected == sys
                OutlinedButton(
                    onClick = { DesignSystemThemeEngine.selectSystem(context, sys) },
                    shape = tokens.buttonShape,
                    border = BorderStroke(
                        if (isSelected) 2.dp else 1.dp,
                        if (isSelected) tokens.primaryAccent else tokens.bodyColor.copy(alpha = 0.3f)
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (isSelected) tokens.primaryAccent.copy(alpha = 0.14f) else Color.Transparent
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(sys.displayName, fontWeight = FontWeight.Bold, color = tokens.titleColor, fontSize = 14.sp)
                            Text(
                                text = if (isSelected) "APLICADO" else "Aplicar",
                                color = if (isSelected) tokens.acceptGreen else tokens.primaryAccent,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 12.sp
                            )
                        }
                        Text(sys.subtitle, fontSize = 11.sp, color = tokens.bodyColor)
                    }
                }
            }

            if (selected == AppDesignSystem.IOS_27_LIQUID_GLASS) {
                Text(
                    text = "Intensidad Liquid Glass iOS 27: ${(glassTint * 100).toInt()}% (${if (glassTint < 0.35f) "Ultra Clear" else if (glassTint > 0.72f) "Fully Tinted" else "Equilibrado"})",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.titleColor
                )
                Slider(
                    value = glassTint,
                    onValueChange = { DesignSystemThemeEngine.setLiquidGlassTint(context, it) },
                    valueRange = 0.10f..0.95f
                )
            }
        }
    }
}
KTEOF

log_green "[5/6] Conectando pestaña 'Comando de Voz' y los 3 diseños reales en DashPilotScreen.kt y compilando ${TARGET_TAG}..."
python3 - <<PYEOF
from pathlib import Path
import re

ver_name = "${TARGET_VER_NAME}"
ver_code = "${TARGET_VER_CODE}"

screen = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen.exists():
    stxt = screen.read_text(encoding="utf-8")

    imports = [
        "import com.dashpilotauto.app.theme.DesignSystemThemeEngine",
        "import com.dashpilotauto.app.voice.VoiceCommandEngine"
    ]
    for imp in imports:
        if imp not in stxt:
            stxt = stxt.replace("package com.dashpilotauto.app.ui", f"package com.dashpilotauto.app.ui\n\n{imp}", 1)

    if "DesignSystemThemeEngine.init(context)" not in stxt and "val tabs = listOf(" in stxt:
        stxt = stxt.replace(
            "val tabs = listOf(",
            "androidx.compose.runtime.LaunchedEffect(Unit) { DesignSystemThemeEngine.init(context); VoiceCommandEngine.init(context) }\n    val designTokens = DesignSystemThemeEngine.rememberTokens()\n    val tabs = listOf(",
            1
        )

    # Agregar pestaña "Comando de Voz" en el menú principal si no existe
    if '"Comando de Voz"' not in stxt and '"Permisos"' in stxt:
        stxt = stxt.replace('"Permisos"', '"Permisos",\n        "Comando de Voz"', 1)

    # Conectar ruta de pestaña "Comando de Voz" y "Contacto"
    if "VoiceCommandTabScreen(" not in stxt:
        stxt = stxt.replace(
            "12 -> SystemPermissionsTabScreen(onOpenLiveNotificationTab = { selectedTab = 9 })",
            "12 -> SystemPermissionsTabScreen(onOpenLiveNotificationTab = { selectedTab = 9 })\n            13 -> VoiceCommandTabScreen(isPaused = isPaused, onTogglePause = { isPaused = !isPaused })",
            1
        )
        stxt = stxt.replace("13 -> ContactTabScreen()", "14 -> ContactTabScreen()", 1)

    # Inyectar DesignSystemSelectorCard en el apartado de Temas y Colores
    if "DesignSystemSelectorCard()" not in stxt and "TemasYColoresTab(" in stxt:
        anchor = "fun TemasYColoresTab("
        idx = stxt.find(anchor)
        if idx != -1:
            col_idx = stxt.find("verticalArrangement = Arrangement.spacedBy(", idx)
            if col_idx != -1:
                brace = stxt.find("{", col_idx)
                if brace != -1:
                    stxt = stxt[:brace + 1] + "\n        DesignSystemSelectorCard()\n" + stxt[brace + 1:]

    # Actualizar etiqueta de versión en cabecera y ChangeLog
    stxt = re.sub(
        r'NUEVA ACTUALIZACIÓN\s*•\s*v[0-9.]+\s*\(Build\s*[0-9]+\)',
        f'NUEVA ACTUALIZACIÓN • v{ver_name} (Build {ver_code})',
        stxt
    )
    stxt = stxt.replace(
        "Comandos de Voz (Aceptar/Rechazar/Mensajes 1-3), Modo Dual e Inicio Limpio",
        "Pestaña Comando de Voz, Burbuja Adaptativa con Micrófono y 3 Diseños Reales (iOS 27 / Android / One UI 9)"
    )

    screen.write_text(stxt, encoding="utf-8")
    print("DashPilotScreen.kt actualizado con pestaña Comando de Voz y selector de 3 diseños.")
PYEOF

LOG_FILE="/tmp/dashpilot_v047_build.log"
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

log_green "[6/6] Subiendo cambios a GitHub (main), publicando Release ${TARGET_TAG} y verificando SHA-256..."
git add -A
git commit -m "Release ${TARGET_TAG} (Build ${TARGET_VER_CODE}): dedicated Voice Command tab, adaptive bubble with mic icon & signal feedback, and 3 real design systems (iOS 27 Liquid Glass, Android Expressive, Samsung One UI 9)" || true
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
