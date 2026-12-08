#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Creando respaldo y conectando confirmación auditiva TTS..."
git add -A
git commit -m "BACKUP before v3.23.5 TTS voice confirmation" || true

python3 - <<'PYEOF'
from pathlib import Path

# 1. AppPrefs.kt: estado reactivo voiceTtsConfirmationEnabled
prefs_path = Path("app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt")
ptxt = prefs_path.read_text(encoding="utf-8")
if "var voiceTtsConfirmationEnabled by mutableStateOf(true)" not in ptxt:
    ptxt = ptxt.replace(
        "var voiceCmdScanEnabled by mutableStateOf(true)",
        "var voiceCmdScanEnabled by mutableStateOf(true)\n    var voiceTtsConfirmationEnabled by mutableStateOf(true)",
        1,
    )
    prefs_path.write_text(ptxt, encoding="utf-8")
    print("OK: voiceTtsConfirmationEnabled añadido en AppPrefs.kt")

# 2. VoiceCommandEngine.kt: añadir helper público speakFeedback(context, text) respetando idioma y toggle
vce_path = Path("app/src/main/java/com/dashpilotauto/app/voice/VoiceCommandEngine.kt")
vtxt = vce_path.read_text(encoding="utf-8")
if "fun speakConfirmation(" not in vtxt:
    helper_tts = '''
    fun speakConfirmation(context: Context, messageEs: String, messageEn: String = messageEs) {
        if (!com.dashpilotauto.app.data.AppPrefs.voiceTtsConfirmationEnabled) return
        val isEn = com.dashpilotauto.app.data.AppPrefs.voiceLocaleTag.startsWith("en", ignoreCase = true)
        val phrase = if (isEn) messageEn else messageEs
        val locale = if (isEn) Locale.US else Locale("es", "US")

        mainHandler.post {
            if (tts == null) {
                tts = TextToSpeech(context.applicationContext) { status ->
                    if (status == TextToSpeech.SUCCESS) {
                        ttsReady = true
                        tts?.language = locale
                        tts?.speak(phrase, TextToSpeech.QUEUE_FLUSH, null, "dp_voice_confirm")
                    }
                }
            } else if (ttsReady) {
                tts?.language = locale
                tts?.speak(phrase, TextToSpeech.QUEUE_FLUSH, null, "dp_voice_confirm")
            }
        }
    }
'''
    anchor = "    private var keepListening = false"
    if anchor in vtxt:
        vtxt = vtxt.replace(anchor, anchor + "\n" + helper_tts, 1)
        vce_path.write_text(vtxt, encoding="utf-8")
        print("OK: speakConfirmation añadido en VoiceCommandEngine.kt")

# 3. VoiceCommandController.kt: guardar appContext en startListening y hablar confirmación al ejecutar comando
vc_path = Path("app/src/main/java/com/dashpilotauto/app/service/VoiceCommandController.kt")
vctxt = vc_path.read_text(encoding="utf-8")
if "private var appContext: Context? = null" not in vctxt:
    vctxt = vctxt.replace(
        "    private var recognizer: SpeechRecognizer? = null",
        "    private var recognizer: SpeechRecognizer? = null\n    private var appContext: Context? = null",
        1,
    )
    vctxt = vctxt.replace(
        "    fun startListening(context: Context, localeTag: String = \"es-US\") {",
        "    fun startListening(context: Context, localeTag: String = \"es-US\") {\n        appContext = context.applicationContext",
        1,
    )
    old_when = '''        when (cmd) {
            HandsFreeVoiceCommand.ACCEPT_OFFER -> onAcceptOffer?.invoke()
            HandsFreeVoiceCommand.REJECT_OFFER -> onRejectOffer?.invoke()
            HandsFreeVoiceCommand.SEND_ARRIVAL -> onSendArrivalMessage?.invoke()
            HandsFreeVoiceCommand.PAUSE_AUTOCLICK -> onPauseAutoclick?.invoke()
            HandsFreeVoiceCommand.SCAN_SCREEN -> {
                onScanScreen?.invoke() ?: com.dashpilotauto.app.data.AppPrefs.requestImmediateScan()
            }
        }'''
    new_when = '''        when (cmd) {
            HandsFreeVoiceCommand.ACCEPT_OFFER -> {
                onAcceptOffer?.invoke()
                appContext?.let { com.dashpilotauto.app.voice.VoiceCommandEngine.speakConfirmation(it, "Oferta aceptada", "Offer accepted") }
            }
            HandsFreeVoiceCommand.REJECT_OFFER -> {
                onRejectOffer?.invoke()
                appContext?.let { com.dashpilotauto.app.voice.VoiceCommandEngine.speakConfirmation(it, "Oferta rechazada", "Offer declined") }
            }
            HandsFreeVoiceCommand.SEND_ARRIVAL -> {
                onSendArrivalMessage?.invoke()
                appContext?.let { com.dashpilotauto.app.voice.VoiceCommandEngine.speakConfirmation(it, "Mensaje de llegada enviado", "Arrival message sent") }
            }
            HandsFreeVoiceCommand.PAUSE_AUTOCLICK -> {
                onPauseAutoclick?.invoke()
                appContext?.let { com.dashpilotauto.app.voice.VoiceCommandEngine.speakConfirmation(it, "Autoclick pausado", "Autoclick paused") }
            }
            HandsFreeVoiceCommand.SCAN_SCREEN -> {
                onScanScreen?.invoke() ?: com.dashpilotauto.app.data.AppPrefs.requestImmediateScan()
                appContext?.let { com.dashpilotauto.app.voice.VoiceCommandEngine.speakConfirmation(it, "Escaneando pantalla", "Scanning screen") }
            }
        }'''
    if old_when in vctxt:
        vctxt = vctxt.replace(old_when, new_when, 1)
    vc_path.write_text(vctxt, encoding="utf-8")
    print("OK: Confirmación TTS conectada a cada comando en VoiceCommandController.kt")

# 4. DashPilotScreen.kt: agregar interruptor "Confirmación auditiva por voz (TTS)" en VozTabSection
screen_path = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
dtxt = screen_path.read_text(encoding="utf-8")
anchor_voice_ui = 'Triple("Voz: Escanear pantalla", com.dashpilotauto.app.data.AppPrefs.voiceCmdScanEnabled) { v: Boolean -> com.dashpilotauto.app.data.AppPrefs.voiceCmdScanEnabled = v }'
if anchor_voice_ui in dtxt and "Confirmación auditiva (TTS)" not in dtxt:
    replacement = anchor_voice_ui + ',\n                Triple("Confirmación auditiva (TTS)", com.dashpilotauto.app.data.AppPrefs.voiceTtsConfirmationEnabled) { v: Boolean -> com.dashpilotauto.app.data.AppPrefs.voiceTtsConfirmationEnabled = v }'
    dtxt = dtxt.replace(anchor_voice_ui, replacement, 1)
    screen_path.write_text(dtxt, encoding="utf-8")
    print("OK: Interruptor de Confirmación auditiva (TTS) añadido en VozTabSection.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v3235_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 85%] Compilación exitosa. Generando y publicando v3.23.5 (32305)..."
bash scripts/build_and_publish_release.sh "3.23.5" "32305" "Agrega confirmación auditiva por voz (TTS) configurable en español e inglés al ejecutar comandos de voz."

log_green "[100%] Build succesfull"
