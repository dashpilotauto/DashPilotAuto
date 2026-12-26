#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Creando respaldo y aplicando Fase 1 (leer oferta TTS + reanudar autoclick)..."
git add -A
git commit -m "BACKUP before v3.23.12 phase 1 read offer and resume voice commands" || true

python3 - <<'PYEOF'
from pathlib import Path

# 1. AppPrefs.kt: agregar toggles voiceCmdReadOfferEnabled y voiceCmdResumeEnabled, y reactivar '*' en VOZ
prefs_path = Path("app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt")
ptxt = prefs_path.read_text(encoding="utf-8")

if "var voiceCmdReadOfferEnabled by mutableStateOf(true)" not in ptxt:
    ptxt = ptxt.replace(
        "var voiceTtsConfirmationEnabled by mutableStateOf(true)",
        "var voiceTtsConfirmationEnabled by mutableStateOf(true)\n    var voiceCmdReadOfferEnabled by mutableStateOf(true)\n    var voiceCmdResumeEnabled by mutableStateOf(true)",
        1,
    )

ptxt = ptxt.replace(
    'val tabsWithNewFeatures = mutableStateListOf("VOZ", "BURBUJA", "FILTROS_AR")',
    'val tabsWithNewFeatures = mutableStateListOf("VOZ")',
)
prefs_path.write_text(ptxt, encoding="utf-8")
print("OK: Estados de Fase 1 actualizados en AppPrefs.kt.")

# 2. VoiceCommandController.kt: añadir READ_OFFER y RESUME_AUTOCLICK
vc_path = Path("app/src/main/java/com/dashpilotauto/app/service/VoiceCommandController.kt")
vtxt = vc_path.read_text(encoding="utf-8")

if "READ_OFFER" not in vtxt:
    vtxt = vtxt.replace(
        "    SCAN_SCREEN\n}",
        "    SCAN_SCREEN,\n    READ_OFFER,\n    RESUME_AUTOCLICK\n}",
        1,
    )
    vtxt = vtxt.replace(
        "    @Volatile\n    var onScanScreen: (() -> Unit)? = null",
        "    @Volatile\n    var onScanScreen: (() -> Unit)? = null\n\n    @Volatile\n    var onResumeAutoclick: (() -> Unit)? = null",
        1,
    )
    vtxt = vtxt.replace(
        '            tokens.any { it in setOf("escanear", "escanea", "actualizar", "scan", "refresh") } ->\n                HandsFreeVoiceCommand.SCAN_SCREEN',
        '''            tokens.any { it in setOf("escanear", "escanea", "actualizar", "scan", "refresh") } ->
                HandsFreeVoiceCommand.SCAN_SCREEN
            tokens.any { it in setOf("leer", "lee", "cuanto", "detalles", "read", "details") } ||
                clean.contains("leer oferta") || clean.contains("read offer") ->
                HandsFreeVoiceCommand.READ_OFFER
            tokens.any { it in setOf("reanudar", "reanuda", "activar", "activa", "resume", "start") } ->
                HandsFreeVoiceCommand.RESUME_AUTOCLICK''',
        1,
    )
    vtxt = vtxt.replace(
        "            HandsFreeVoiceCommand.SCAN_SCREEN -> com.dashpilotauto.app.data.AppPrefs.voiceCmdScanEnabled\n        }",
        """            HandsFreeVoiceCommand.SCAN_SCREEN -> com.dashpilotauto.app.data.AppPrefs.voiceCmdScanEnabled
            HandsFreeVoiceCommand.READ_OFFER -> com.dashpilotauto.app.data.AppPrefs.voiceCmdReadOfferEnabled
            HandsFreeVoiceCommand.RESUME_AUTOCLICK -> com.dashpilotauto.app.data.AppPrefs.voiceCmdResumeEnabled
        }""",
        1,
    )
    old_scan_branch = '''            HandsFreeVoiceCommand.SCAN_SCREEN -> {
                onScanScreen?.invoke() ?: com.dashpilotauto.app.data.AppPrefs.requestImmediateScan()
                appContext?.let { com.dashpilotauto.app.voice.VoiceCommandEngine.speakConfirmation(it, "Escaneando pantalla", "Scanning screen") }
            }'''
    new_branches = old_scan_branch + '''
            HandsFreeVoiceCommand.READ_OFFER -> {
                val st = com.dashpilotauto.app.data.AppPrefs.bubbleState.value
                if (st.hasOffer && st.payout > 0.0) {
                    val esMsg = String.format(java.util.Locale.US, "Oferta de %.2f dólares por %.1f millas y %d minutos", st.payout, st.miles, st.minutes)
                    val enMsg = String.format(java.util.Locale.US, "Offer %.2f dollars for %.1f miles and %d minutes", st.payout, st.miles, st.minutes)
                    appContext?.let { com.dashpilotauto.app.voice.VoiceCommandEngine.speakConfirmation(it, esMsg, enMsg) }
                } else {
                    appContext?.let { com.dashpilotauto.app.voice.VoiceCommandEngine.speakConfirmation(it, "No hay oferta activa en pantalla", "No active offer on screen") }
                }
            }
            HandsFreeVoiceCommand.RESUME_AUTOCLICK -> {
                onResumeAutoclick?.invoke() ?: com.dashpilotauto.app.data.AppPrefs.setBotPaused(false)
                appContext?.let { com.dashpilotauto.app.voice.VoiceCommandEngine.speakConfirmation(it, "Autoclick reanudado", "Autoclick resumed") }
            }'''
    vtxt = vtxt.replace(old_scan_branch, new_branches, 1)
    vc_path.write_text(vtxt, encoding="utf-8")
    print("OK: Comandos READ_OFFER y RESUME_AUTOCLICK añadidos en VoiceCommandController.kt.")

# 3. DashPilotScreen.kt: añadir switches con '*' rojo en VozTabSection
screen_path = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
stxt = screen_path.read_text(encoding="utf-8")

anchor_tts = 'Triple("Confirmación auditiva (TTS)", com.dashpilotauto.app.data.AppPrefs.voiceTtsConfirmationEnabled) { v: Boolean -> com.dashpilotauto.app.data.AppPrefs.voiceTtsConfirmationEnabled = v }'
if anchor_tts in stxt and "Voz: Leer oferta (TTS)" not in stxt:
    new_switches = anchor_tts + ''',\n                Triple("Voz: Leer oferta (TTS)", com.dashpilotauto.app.data.AppPrefs.voiceCmdReadOfferEnabled) { v: Boolean -> com.dashpilotauto.app.data.AppPrefs.voiceCmdReadOfferEnabled = v },\n                Triple("Voz: Reanudar autoclick", com.dashpilotauto.app.data.AppPrefs.voiceCmdResumeEnabled) { v: Boolean -> com.dashpilotauto.app.data.AppPrefs.voiceCmdResumeEnabled = v }'''
    stxt = stxt.replace(anchor_tts, new_switches, 1)

stxt = stxt.replace(
    'if (label.contains("TTS"))',
    'if (label.contains("TTS") || label.contains("Reanudar"))',
    1,
)
screen_path.write_text(stxt, encoding="utf-8")
print("OK: Nuevos interruptores con '*' rojo añadidos en VozTabSection (DashPilotScreen.kt).")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32312_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 80%] Generando y publicando v3.23.12 (32312)..."
bash scripts/build_and_publish_release.sh "3.23.12" "32312" "Fase 1: Comandos de voz 'leer oferta' (TTS) y 'reanudar autoclick' con controles marcados con * rojo."

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
if [ -x "$ADB_BIN" ]; then
    log_green "[ 92%] Instalando v3.23.12 en teléfono y abriendo DashPilotAuto..."
    "$ADB_BIN" install -r app/build/outputs/apk/debug/app-debug.apk || true
    "$ADB_BIN" shell am start -n com.dashpilotauto.app/.MainActivity || true
fi

log_green "[100%] Build succesfull"
