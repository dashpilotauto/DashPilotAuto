#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/3] Actualizando versión a v3.20.11..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}32011", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.20.11{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")

screen_p = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen_p.exists():
    stxt = screen_p.read_text(encoding="utf-8")
    stxt = stxt.replace("DashPilotAuto • v3.20.10", "DashPilotAuto • v3.20.11")
    screen_p.write_text(stxt, encoding="utf-8")
PYEOF

log_green "[2/3] Implementando máquina de estados por etapa y dedupe estricto por orden en DashPilotAccessibilityService.kt..."
python3 - <<'PYEOF'
import re
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt")
txt = p.read_text(encoding="utf-8")

state_vars = """    @Volatile private var currentOrderSessionKey: String = ""
    @Volatile private var sentStagesForOrder: MutableSet<String> = mutableSetOf()
    @Volatile private var lastSentStageName: String = "NINGUNA"
    @Volatile private var currentDeliveryStageName: String = "ESPERA\""""

if "sentStagesForOrder" not in txt:
    txt = txt.replace(
        "@Volatile private var beforeDeliveryAttemptMs: Long = 0L",
        "@Volatile private var beforeDeliveryAttemptMs: Long = 0L\n" + state_vars
    )

reset_helper = """
    private fun ensureOrderSession(merchantHint: String, customerHint: String) {
        val cleanM = merchantHint.trim().lowercase()
        val cleanC = customerHint.trim().lowercase()
        val candidateKey = listOf(cleanM, cleanC).filter { it.isNotBlank() }.joinToString("|")
        if (candidateKey.isNotBlank() && candidateKey != currentOrderSessionKey) {
            currentOrderSessionKey = candidateKey
            sentStagesForOrder.clear()
            lastSentStageName = "NINGUNA"
            sentArriveStoreMsg = false
            sentAfterConfirmMsg = false
            sentBeforeDeliveryMsg = false
        }
    }

    private fun resetOrderMessageStages() {
        currentOrderSessionKey = ""
        sentStagesForOrder.clear()
        lastSentStageName = "NINGUNA"
        currentDeliveryStageName = "ESPERA"
        sentArriveStoreMsg = false
        sentAfterConfirmMsg = false
        sentBeforeDeliveryMsg = false
    }
"""

if "resetOrderMessageStages" not in txt:
    txt = txt.replace(
        "    private fun tryHandleDoorDashMessages(",
        reset_helper + "\n    private fun tryHandleDoorDashMessages("
    )

# Reinicia etapas al volver a buscar ofertas
txt = txt.replace(
    "            sentArriveStoreMsg = false\n            sentAfterConfirmMsg = false\n            sentBeforeDeliveryMsg = false",
    "            resetOrderMessageStages()"
)

old_msg_fn = re.search(
    r"    private fun tryHandleDoorDashMessages\(root: AccessibilityNodeInfo, pkg: String, texts: List<String>\): Boolean \{.*?\n    \}",
    txt,
    flags=re.DOTALL
)

new_msg_fn = """    private fun tryHandleDoorDashMessages(root: AccessibilityNodeInfo, pkg: String, texts: List<String>): Boolean {
        val isMsgCapablePkg = pkg == "com.doordash.driverapp" ||
            (pkg == "com.dashersim.pro" && AppPrefs.isPackageAllowedForOffers(applicationContext, pkg, packageName))
        if (!isMsgCapablePkg) return false

        val now = SystemClock.elapsedRealtime()

        val manualQueued = AppPrefs.consumePendingBubbleMessage()
        if (!manualQueued.isNullOrBlank()) {
            isActionLocked = true
            lastMessageDispatchMs = now
            pasteAndSendInDoorDashChat(root, manualQueued, "MSG_MANUAL")
            handler.postDelayed({
                isActionLocked = false
                AppPrefs.setBubbleTouchPassthrough(false)
            }, 1100L)
            return true
        }

        if (!AppPrefs.isAutoMessagesMasterEnabled(applicationContext)) return false

        val activeStore = AppPrefs.activeStoreName.value.ifBlank { pendingEval?.merchant.orEmpty() }
        val activeCust = AppPrefs.activeCustomerName.value
        ensureOrderSession(activeStore, activeCust)

        val hasStoreCue = texts.any {
            it.contains("llegué a la tienda", ignoreCase = true) ||
                it.contains("llegaste a la tienda", ignoreCase = true) ||
                it.contains("recoger pedido", ignoreCase = true) ||
                it.contains("confirmar recogida", ignoreCase = true) ||
                it.contains("recoger desde", ignoreCase = true) ||
                it.contains("arrived at store", ignoreCase = true) ||
                it.contains("confirm pickup", ignoreCase = true)
        }
        val hasCustomerDeliveryCue = texts.any {
            it.contains("entrega para", ignoreCase = true) ||
                it.contains("entregar a", ignoreCase = true) ||
                it.contains("deliver to", ignoreCase = true) ||
                it.contains("en camino al cliente", ignoreCase = true) ||
                it.contains("en ruta al cliente", ignoreCase = true)
        }
        val hasBeforeDropoffCue = texts.any {
            it.contains("completar entrega", ignoreCase = true) ||
                it.contains("finalizar entrega", ignoreCase = true) ||
                it.contains("tomar foto", ignoreCase = true) ||
                it.contains("entregado al cliente", ignoreCase = true) ||
                it.contains("complete delivery", ignoreCase = true)
        }

        val detectedStage = when {
            hasBeforeDropoffCue -> MessageStage.BEFORE_DELIVERY
            hasCustomerDeliveryCue -> MessageStage.AFTER_CONFIRM_ORDER
            hasStoreCue -> MessageStage.ARRIVE_STORE
            else -> null
        } ?: return false

        currentDeliveryStageName = detectedStage.name

        // Evita reenviar el mismo mensaje 2 o más veces en la misma etapa o al reabrir el chat
        if (sentStagesForOrder.contains(detectedStage.name)) {
            return false
        }
        if (now - lastMessageDispatchMs < 2500L) return false

        val stageEnabled = when (detectedStage) {
            MessageStage.ARRIVE_STORE -> AppPrefs.isMsgArriveStoreEnabled(applicationContext)
            MessageStage.AFTER_CONFIRM_ORDER -> AppPrefs.isMsgAfterConfirmEnabled(applicationContext)
            MessageStage.BEFORE_DELIVERY -> AppPrefs.isMsgBeforeDeliveryEnabled(applicationContext)
        }
        if (!stageEnabled) return false

        val tpl = AppPrefs.getActiveTemplateForStage(applicationContext, detectedStage)
        if (tpl == null || tpl.body.isBlank()) return false

        val delaySeconds = when (detectedStage) {
            MessageStage.ARRIVE_STORE -> AppPrefs.getMsgArriveStoreDelay(applicationContext)
            MessageStage.AFTER_CONFIRM_ORDER -> AppPrefs.getMsgAfterConfirmDelay(applicationContext)
            MessageStage.BEFORE_DELIVERY -> AppPrefs.getMsgBeforeDeliveryDelay(applicationContext)
        }

        sentStagesForOrder.add(detectedStage.name)
        lastSentStageName = detectedStage.name
        when (detectedStage) {
            MessageStage.ARRIVE_STORE -> sentArriveStoreMsg = true
            MessageStage.AFTER_CONFIRM_ORDER -> sentAfterConfirmMsg = true
            MessageStage.BEFORE_DELIVERY -> sentBeforeDeliveryMsg = true
        }

        isActionLocked = true
        lastMessageDispatchMs = now
        handler.postDelayed({
            pasteAndSendInDoorDashChat(rootInActiveWindow ?: root, tpl.body, "STAGE_${detectedStage.name}")
            handler.postDelayed({
                isActionLocked = false
                AppPrefs.setBubbleTouchPassthrough(false)
            }, 1000L)
        }, delaySeconds * 1000L)

        return true
    }"""

if old_msg_fn:
    txt = txt[:old_msg_fn.start()] + new_msg_fn + txt[old_msg_fn.end():]

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[3/3] Compilando APK v3.20.11 e instalando..."
./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ -x "$HOME/Library/Android/sdk/platform-tools/adb" ]; then
  "$HOME/Library/Android/sdk/platform-tools/adb" -d install -r -d "$APK_PATH" || log_green "Usa el botón RUN en Android Studio."
elif command -v adb >/dev/null 2>&1; then
  adb -d install -r -d "$APK_PATH" || log_green "Usa el botón RUN en Android Studio."
else
  log_green "APK compilado. Usa el botón RUN en Android Studio para instalar."
fi

git add -A
git commit -m "FIX v3.20.11: Track sent stages per order session to prevent duplicate sends and advance cleanly across stages" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.20.11 COMPILADO"
log_green "=========================================================="
