#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Creando respaldo y aplicando Fase 1 (normalización, alias y estado de voz)..."
git add -A
git commit -m "BACKUP before v3.23.7 voice phase 1 normalization and guards" || true

python3 - <<'PYEOF'
from pathlib import Path
import re

vc_path = Path("app/src/main/java/com/dashpilotauto/app/service/VoiceCommandController.kt")
vtxt = vc_path.read_text(encoding="utf-8")

if "java.text.Normalizer" not in vtxt:
    vtxt = vtxt.replace(
        "import java.util.Locale",
        "import java.text.Normalizer\nimport java.util.Locale",
        1,
    )

if "lastStatusMessage" not in vtxt:
    vtxt = vtxt.replace(
        "    var isListening: Boolean = false\n        private set",
        "    var isListening: Boolean = false\n        private set\n\n    @Volatile\n    var lastStatusMessage: String = \"Listo\"\n        private set\n\n    @Volatile\n    var hasActiveOfferDetected: Boolean = false",
        1,
    )

normalize_fn = '''    private fun normalizeSpokenPhrase(raw: String): String {
        val decomposed = Normalizer.normalize(raw.trim().lowercase(Locale.ROOT), Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("\\\\p{Mn}+"), "")
            .replace(Regex("[^a-z0-9\\\\s]"), " ")
            .replace(Regex("\\\\s+"), " ")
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
    }'''

pattern_parse = re.compile(r"    fun parseCommand\(spokenText: String\): HandsFreeVoiceCommand\?\s*\{.*?\n    \}", re.DOTALL)
if pattern_parse.search(vtxt):
    vtxt = pattern_parse.sub(normalize_fn, vtxt, count=1)

old_exec = '''    fun executeTranscript(transcript: String): HandsFreeVoiceCommand? {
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
        lastTriggeredCommand = cmd'''

new_exec = '''    fun executeTranscript(transcript: String): HandsFreeVoiceCommand? {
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
        lastStatusMessage = "Ejecutado: ${cmd.name}"'''

if old_exec in vtxt:
    vtxt = vtxt.replace(old_exec, new_exec, 1)

vc_path.write_text(vtxt, encoding="utf-8")
print("OK: Fase 1 aplicada en VoiceCommandController.kt.")

# Sincronizar hasActiveOfferDetected cuando pendingEval cambia en DashPilotAccessibilityService.kt
svc_path = Path("app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt")
stxt = svc_path.read_text(encoding="utf-8")
if "VoiceCommandController.hasActiveOfferDetected = pendingEval != null" not in stxt:
    stxt = stxt.replace(
        "pendingEval = null",
        "pendingEval = null\n        VoiceCommandController.hasActiveOfferDetected = false",
        1,
    )
    stxt = stxt.replace(
        "val active = pendingEval",
        "VoiceCommandController.hasActiveOfferDetected = pendingEval != null\n            val active = pendingEval",
        1,
    )
    svc_path.write_text(stxt, encoding="utf-8")
    print("OK: Estado de oferta activa sincronizado con VoiceCommandController.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v3237_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 85%] Compilación exitosa. Generando y publicando v3.23.7 (32307)..."
bash scripts/build_and_publish_release.sh "3.23.7" "32307" "Fase 1: Normalización sin acentos, alias de voz en español e inglés, estado de ejecución y guardia de oferta activa."

log_green "[100%] Build succesfull"
