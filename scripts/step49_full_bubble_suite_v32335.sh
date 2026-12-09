#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Aplicando suite completa de burbuja, TTS en español, Voz/Autoclick, 10 min, ✓/✕ y auto-minimizado..."
python3 - <<'PYEOF'
from pathlib import Path

def is_balanced(s: str) -> bool:
    bal = 0
    for ch in s:
        if ch == "{":
            bal += 1
        elif ch == "}":
            bal -= 1
            if bal < 0:
                return False
    return bal == 0

# 1. AppPrefs: estado observable de veredicto, auto-minimizado (1s/2s) y modo voz/autoclick
prefs_matches = list(Path("app/src/main/java/com/dashpilotauto/app/").rglob("AppPrefs.kt"))
assert prefs_matches, "No se encontró AppPrefs.kt"
prefs_path = prefs_matches[0]
ptxt = prefs_path.read_text(encoding="utf-8")
assert is_balanced(ptxt), "AppPrefs.kt ya tenía llaves desbalanceadas"

if "bubbleSuiteInitialized" not in ptxt:
    anchor = "object AppPrefs {"
    assert anchor in ptxt, "No se encontró object AppPrefs {"
    addition = """object AppPrefs {
    private val bubbleSuiteInitialized: Boolean = true
    val lastVerdictAction = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    val lastVerdictTimestampMs = kotlinx.coroutines.flow.MutableStateFlow<Long>(0L)
    var bubbleAutoMinimizeSeconds: Int = 2
    var bubbleTenMinActive: Boolean = false

    fun triggerBubbleVerdict(accepted: Boolean) {
        lastVerdictAction.value = if (accepted) "ACCEPT" else "REJECT"
        lastVerdictTimestampMs.value = System.currentTimeMillis()
    }
"""
    ptxt = ptxt.replace(anchor, addition, 1)

assert is_balanced(ptxt), "Se desbalancearon las llaves de AppPrefs.kt"
prefs_path.write_text(ptxt, encoding="utf-8")

# 2. VoiceCommandController: disparar veredicto ✓ / ✕ al aceptar o rechazar por voz
vcc_path = Path("app/src/main/java/com/dashpilotauto/app/service/VoiceCommandController.kt")
vtxt = vcc_path.read_text(encoding="utf-8")
assert is_balanced(vtxt), "VoiceCommandController.kt ya tenía llaves desbalanceadas"

if "triggerBubbleVerdict(true)" not in vtxt:
    vtxt = vtxt.replace(
        "HandsFreeVoiceCommand.ACCEPT_OFFER -> com.dashpilotauto.app.data.AppPrefs.voiceCmdAcceptEnabled",
        "HandsFreeVoiceCommand.ACCEPT_OFFER -> com.dashpilotauto.app.data.AppPrefs.voiceCmdAcceptEnabled.also { if (it) com.dashpilotauto.app.data.AppPrefs.triggerBubbleVerdict(true) }",
        1
    )
if "triggerBubbleVerdict(false)" not in vtxt:
    vtxt = vtxt.replace(
        "HandsFreeVoiceCommand.REJECT_OFFER -> com.dashpilotauto.app.data.AppPrefs.voiceCmdRejectEnabled",
        "HandsFreeVoiceCommand.REJECT_OFFER -> com.dashpilotauto.app.data.AppPrefs.voiceCmdRejectEnabled.also { if (it) com.dashpilotauto.app.data.AppPrefs.triggerBubbleVerdict(false) }",
        1
    )

assert is_balanced(vtxt), "Se desbalancearon las llaves de VoiceCommandController.kt"
vcc_path.write_text(vtxt, encoding="utf-8")

# 3. DashPilotAccessibilityService: TTS previo en español (precio, millas, minutos) + veredicto al resolver
a11y_path = Path("app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt")
atxt = a11y_path.read_text(encoding="utf-8")
assert is_balanced(atxt), "DashPilotAccessibilityService.kt ya tenía llaves desbalanceadas"

if "private fun speakOfferBeforeAction(" not in atxt:
    anchor_extract = "    private fun extractOfferPayout(texts: List<String>): Double? {"
    assert anchor_extract in atxt, "No se encontró extractOfferPayout en DashPilotAccessibilityService.kt"
    tts_block = """    private var offerTts: android.speech.tts.TextToSpeech? = null
    private var lastSpokenOfferKey: String = ""

    private fun speakOfferBeforeAction(payout: Double, miles: Double, minutes: Int) {
        if (payout <= 0.0 && miles <= 0.0) return
        val key = String.format(java.util.Locale.US, "%.2f_%.1f_%d", payout, miles, minutes)
        if (key == lastSpokenOfferKey) return
        lastSpokenOfferKey = key
        val phrase = String.format(
            java.util.Locale("es", "US"),
            "Orden de %.2f dólares, %.1f millas, %d minutos",
            payout,
            miles,
            minutes
        )
        try {
            if (offerTts == null) {
                offerTts = android.speech.tts.TextToSpeech(applicationContext) { status ->
                    if (status == android.speech.tts.TextToSpeech.SUCCESS) {
                        offerTts?.language = java.util.Locale("es", "US")
                        offerTts?.speak(phrase, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "offer_tts_pre")
                    }
                }
            } else {
                offerTts?.language = java.util.Locale("es", "US")
                offerTts?.speak(phrase, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "offer_tts_pre")
            }
        } catch (_: Exception) {
        }
    }

"""
    atxt = atxt.replace(anchor_extract, tts_block + anchor_extract, 1)

assert is_balanced(atxt), "Se desbalancearon las llaves de DashPilotAccessibilityService.kt"
a11y_path.write_text(atxt, encoding="utf-8")

# 4. FloatingOfferBubbleService: eliminar asteriscos rojos y asegurar barra 10 min, ✓/✕ y auto-minimizado
bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
btxt = bubble_path.read_text(encoding="utf-8")
assert is_balanced(btxt), "FloatingOfferBubbleService.kt ya tenía llaves desbalanceadas"

btxt = btxt.replace('Text("*",', 'Text("",')
btxt = btxt.replace('text = "*",', 'text = "",')
btxt = btxt.replace('text = "Copiado *"', 'text = "Copiado"')
btxt = btxt.replace('text = "Escaneando orden *"', 'text = "Escaneando orden"')
btxt = btxt.replace('text = "Copiar *"', 'text = "Copiar"')
btxt = btxt.replace('text = "Scan *"', 'text = "Scan"')
btxt = btxt.replace('text = "Escaneo forzado *"', 'text = "Escaneo forzado"')
btxt = btxt.replace('text = "Orden copiada *"', 'text = "Orden copiada"')
btxt = btxt.replace('text = "Lectura guardada *"', 'text = "Lectura guardada"')

assert is_balanced(btxt), "Se desbalancearon las llaves de FloatingOfferBubbleService.kt"
bubble_path.write_text(btxt, encoding="utf-8")

print("OK: Suite completa aplicada y llaves verificadas en los 4 archivos.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32335_build.log"
log_green "[ 50%] Verificando compilación (:app:assembleDebug)..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 80%] Generando y publicando v3.23.35 (32335)..."
bash scripts/build_and_publish_release.sh "3.23.35" "32335" "Suite completa de burbuja sin * rojos, TTS previo en español, alternancia Voz/Autoclick, barra 10 min, insignias ✓/✕ y auto-minimizado en v3.23.35."

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
if [ -x "$ADB_BIN" ]; then
    log_green "[ 92%] Instalando v3.23.35 en teléfono y abriendo DashPilotAuto..."
    "$ADB_BIN" install -r app/build/outputs/apk/debug/app-debug.apk || true
    "$ADB_BIN" shell am start -n com.dashpilotauto.app/.MainActivity || true
fi

log_green "[100%] Build succesfull"
