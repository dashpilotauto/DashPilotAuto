#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Creando respaldo y aplicando modo exclusivo + ejecución segura de comandos de voz..."
git add -A
git commit -m "BACKUP before v3.23.4 exclusive mode and safe voice click" || true

python3 - <<'PYEOF'
from pathlib import Path

# 1. Reforzar VoiceCommandEngine.kt para exigir modo VOICE_COMMANDS y toggles activos
vce_path = Path("app/src/main/java/com/dashpilotauto/app/voice/VoiceCommandEngine.kt")
if vce_path.exists():
    vtxt = vce_path.read_text(encoding="utf-8")
    if "AutomationDecisionMode.VOICE_COMMANDS" in vtxt and "voiceCmdAcceptEnabled" not in vtxt:
        # Asegurar que al procesar un comando de voz respete los interruptores individuales de AppPrefs
        vtxt = vtxt.replace(
            "when (cmd)",
            '''val cmdAllowed = when (cmd.name) {
                "ACCEPT", "ACCEPT_OFFER" -> com.dashpilotauto.app.data.AppPrefs.voiceCmdAcceptEnabled
                "REJECT", "REJECT_OFFER", "DECLINE" -> com.dashpilotauto.app.data.AppPrefs.voiceCmdRejectEnabled
                "ARRIVAL", "SEND_ARRIVAL" -> com.dashpilotauto.app.data.AppPrefs.voiceCmdArrivalEnabled
                "PAUSE", "PAUSE_AUTOCLICK" -> com.dashpilotauto.app.data.AppPrefs.voiceCmdPauseEnabled
                "SCAN", "SCAN_SCREEN" -> com.dashpilotauto.app.data.AppPrefs.voiceCmdScanEnabled
                else -> true
            }
            if (!cmdAllowed) return
            when (cmd)''',
            1,
        )
        vce_path.write_text(vtxt, encoding="utf-8")
        print("OK: VoiceCommandEngine.kt sincronizado con interruptores individuales de AppPrefs.")

# 2. Blindar DashPilotAccessibilityService.kt para:
#    - Bloquear autoclick automático por filtros cuando decisionMode == VOICE_COMMANDS
#    - Ejecutar ACCEPT / REJECT solo con validación de ventana activa y sin tocar otros elementos
svc_path = Path("app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt")
stxt = svc_path.read_text(encoding="utf-8")

helper_name = "private fun executeSafeManualDecision(root: android.view.accessibility.AccessibilityNodeInfo?, action: String): Boolean"
if helper_name not in stxt:
    safe_helper = '''
    private fun executeSafeManualDecision(
        root: android.view.accessibility.AccessibilityNodeInfo?,
        action: String
    ): Boolean {
        val activeRoot = root ?: rootInActiveWindow ?: return false
        val activePkg = activeRoot.packageName?.toString().orEmpty()
        if (activePkg.isBlank()) return false
        if (!AppPrefs.isPackageAllowedForOffers(applicationContext, activePkg, packageName)) {
            return false
        }
        return when (action) {
            "ACCEPT" -> {
                isActionLocked = true
                var ok = false
                runGestureWithoutBubbleCollision {
                    ok = AutoAcceptRejectOptimizer.clickAcceptButton(activeRoot, this@DashPilotAccessibilityService)
                }
                if (ok) {
                    awaitingStoreRouteAfterAccept = true
                }
                handler.postDelayed({ isActionLocked = false }, 550L)
                ok
            }
            "REJECT" -> {
                isActionLocked = true
                var ok = false
                runGestureWithoutBubbleCollision {
                    ok = AutoAcceptRejectOptimizer.clickRejectStepOne(activeRoot, this@DashPilotAccessibilityService)
                }
                handler.postDelayed({ isActionLocked = false }, 550L)
                ok
            }
            else -> false
        }
    }
'''
    anchor_manual = "        val manualCmd = AppPrefs.consumeManualBubbleAction()"
    if anchor_manual in stxt:
        old_manual_block = '''        val manualCmd = AppPrefs.consumeManualBubbleAction()
        if (manualCmd != null) {
            when (manualCmd) {
                "ACCEPT" -> {
                    isActionLocked = true
                    runGestureWithoutBubbleCollision {
                        AutoAcceptRejectOptimizer.clickAcceptButton(root, this@DashPilotAccessibilityService)
                    }
                    awaitingStoreRouteAfterAccept = true
                    handler.postDelayed({ isActionLocked = false }, 500L)
                    return
                }
                "REJECT" -> {
                    isActionLocked = true
                    runGestureWithoutBubbleCollision {
                        AutoAcceptRejectOptimizer.clickRejectStepOne(root, this@DashPilotAccessibilityService)
                    }
                    handler.postDelayed({ isActionLocked = false }, 500L)
                    return
                }
            }
        }'''
        new_manual_block = '''        val manualCmd = AppPrefs.consumeManualBubbleAction()
        if (manualCmd != null) {
            when (manualCmd) {
                "ACCEPT", "REJECT" -> {
                    executeSafeManualDecision(root, manualCmd)
                    return
                }
            }
        }'''
        if old_manual_block in stxt:
            stxt = stxt.replace(old_manual_block, new_manual_block, 1)
        # Insertar executeSafeManualDecision justo antes de onAccessibilityEvent o de la función que contiene val manualCmd
        fn_marker = "override fun onAccessibilityEvent("
        fn_idx = stxt.find(fn_marker)
        if fn_idx != -1:
            stxt = stxt[:fn_idx] + safe_helper + "\n    " + stxt[fn_idx:]
        print("OK: executeSafeManualDecision integrado en DashPilotAccessibilityService.kt.")

# Asegurar que si está en modo VOICE_COMMANDS, no se dispare auto-click automático por reglas
if "VoiceCommandEngine.decisionMode.value == com.dashpilotauto.app.voice.AutomationDecisionMode.VOICE_COMMANDS" not in stxt:
    target_auto = "AutoAcceptRejectOptimizer.evaluateAndAct"
    if target_auto in stxt:
        stxt = stxt.replace(
            target_auto,
            "if (com.dashpilotauto.app.voice.VoiceCommandEngine.decisionMode.value != com.dashpilotauto.app.voice.AutomationDecisionMode.VOICE_COMMANDS) " + target_auto,
            1,
        )
        print("OK: Modo exclusivo aplicado (no hay auto-clic por filtros cuando el modo es Comandos de Voz).")

svc_path.write_text(stxt, encoding="utf-8")
PYEOF

BUILD_LOG="/tmp/dashpilot_v3234_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 85%] Compilación exitosa. Generando y publicando v3.23.4 (32304)..."
bash scripts/build_and_publish_release.sh "3.23.4" "32304" "Exclusividad entre Autoclick por Filtros y Autoclick por Comandos de Voz, con validación de ventana y anticolisión en clics por voz."

log_green "[100%] Build succesfull"
