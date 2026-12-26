#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

apply_step2_voice_commands() {
  python3 - <<'PYEOF'
import re
from pathlib import Path

# 1. Crear módulo independiente VoiceCommandController.kt
voice_path = Path("app/src/main/java/com/dashpilotauto/app/service/VoiceCommandController.kt")
voice_path.parent.mkdir(parents=True, exist_ok=True)
voice_code = '''package com.dashpilotauto.app.service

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
    PAUSE_AUTOCLICK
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
            else -> null
        }
    }

    fun executeTranscript(transcript: String): HandsFreeVoiceCommand? {
        lastRecognizedText = transcript
        val cmd = parseCommand(transcript) ?: return null
        lastTriggeredCommand = cmd
        when (cmd) {
            HandsFreeVoiceCommand.ACCEPT_OFFER -> onAcceptOffer?.invoke()
            HandsFreeVoiceCommand.REJECT_OFFER -> onRejectOffer?.invoke()
            HandsFreeVoiceCommand.SEND_ARRIVAL -> onSendArrivalMessage?.invoke()
            HandsFreeVoiceCommand.PAUSE_AUTOCLICK -> onPauseAutoclick?.invoke()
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
'''
voice_path.write_text(voice_code, encoding="utf-8")

# 2. Agregar preferencia voiceCommandsEnabled en AppPrefs.kt si no existe
prefs_path = Path("app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt")
if prefs_path.exists():
    ptxt = prefs_path.read_text(encoding="utf-8")
    if "voiceCommandsEnabled" not in ptxt:
        if "import androidx.compose.runtime.mutableStateOf" not in ptxt:
            ptxt = ptxt.replace(
                "package com.dashpilotauto.app.data",
                "package com.dashpilotauto.app.data\n\nimport androidx.compose.runtime.getValue\nimport androidx.compose.runtime.mutableStateOf\nimport androidx.compose.runtime.setValue"
            )
        ptxt = re.sub(
            r"(object AppPrefs\s*\{)",
            r"\1\n    var voiceCommandsEnabled by mutableStateOf(true)\n",
            ptxt,
            count=1
        )
        prefs_path.write_text(ptxt, encoding="utf-8")

# 3. Registrar callback de pausa en FloatingOfferBubbleService.kt
bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
if bubble_path.exists():
    btxt = bubble_path.read_text(encoding="utf-8")
    if "VoiceCommandController.onPauseAutoclick" not in btxt:
        target = "isAutoClickEnabled = false"
        if target in btxt:
            btxt = btxt.replace(
                target,
                'target.also { VoiceCommandController.onPauseAutoclick = { isAutoClickEnabled = false } }',
                1
            )
        bubble_path.write_text(btxt, encoding="utf-8")

# 4. Agregar tarjeta VoiceCommandsCard() en DashPilotScreen.kt
screen_path = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen_path.exists():
    stxt = screen_path.read_text(encoding="utf-8")
    if "VoiceCommandsCard" not in stxt:
        card_composable = '''
@Composable
private fun VoiceCommandsCard() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val enabled = com.dashpilotauto.app.data.AppPrefs.voiceCommandsEnabled
    val lastText = com.dashpilotauto.app.service.VoiceCommandController.lastRecognizedText
    val lastCmd = com.dashpilotauto.app.service.VoiceCommandController.lastTriggeredCommand

    androidx.compose.material3.Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(
            containerColor = Color(0xFF1E293B)
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Comandos de Voz Manos Libres",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Text(
                        text = "Di: Aceptar • Rechazar • Llegada • Pausar",
                        color = Color(0xFF94A3B8),
                        fontSize = 12.sp
                    )
                }
                androidx.compose.material3.Switch(
                    checked = enabled,
                    onCheckedChange = {
                        com.dashpilotauto.app.data.AppPrefs.voiceCommandsEnabled = it
                        if (!it) com.dashpilotauto.app.service.VoiceCommandController.stopListening()
                    }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Último audio: ${lastText.ifBlank { "Ninguno" }} • Acción: ${lastCmd?.name ?: "—"}",
                color = Color(0xFF38BDF8),
                fontSize = 12.sp
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                androidx.compose.material3.Button(
                    onClick = {
                        if (com.dashpilotauto.app.data.AppPrefs.voiceCommandsEnabled) {
                            com.dashpilotauto.app.service.VoiceCommandController.startListening(context)
                            android.widget.Toast.makeText(context, "Escuchando comando de voz...", android.widget.Toast.LENGTH_SHORT).show()
                        } else {
                            android.widget.Toast.makeText(context, "Activa primero los comandos de voz", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF10B981),
                        contentColor = Color.White
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Escuchar voz", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }

                androidx.compose.material3.Button(
                    onClick = {
                        com.dashpilotauto.app.service.VoiceCommandController.stopListening()
                        android.widget.Toast.makeText(context, "Micrófono detenido", android.widget.Toast.LENGTH_SHORT).show()
                    },
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF334155),
                        contentColor = Color.White
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Detener", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
'''
        stxt = stxt.rstrip() + "\n" + card_composable + "\n"

        main_fn = re.search(r"(@Composable\s+(?:fun|private fun)\s+DashPilotScreen\s*\([^)]*\)\s*\{)", stxt)
        if main_fn:
            idx = main_fn.end()
            stxt = stxt[:idx] + "\n    VoiceCommandsCard()" + stxt[idx:]

        screen_path.write_text(stxt, encoding="utf-8")
PYEOF
}

log_green "[ 20%] Aplicando Paso 2: Control por Comandos de Voz Manos Libres..."
git add -A
git commit -m "BACKUP before v3.22.46 Step 2 VoiceCommandController" || true
apply_step2_voice_commands

BUILD_LOG="/tmp/dashpilot_v32246_build.log"
COMPILED=0

for attempt in 1 2 3; do
  log_green "[ 50%] Compilando proyecto (intento ${attempt}/3)..."
  set +e
  ./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1
  rc=$?
  set -e
  if [ "$rc" -eq 0 ]; then
    COMPILED=1
    break
  fi
  cat "$BUILD_LOG"
  log_green "Error de compilación detectado en el intento ${attempt}."
done

if [ "$COMPILED" -ne 1 ]; then
  echo "No se pudo compilar el Paso 2."
  exit 1
fi

log_green "[ 85%] Compilación exitosa. Generando y publicando v3.22.46 (32246)..."
bash scripts/build_and_publish_release.sh "3.22.46" "32246" "Paso 2: Control por Comandos de Voz Manos Libres (Aceptar, Rechazar, Llegada, Pausar)."

log_green "[100%] Build succesfull"
