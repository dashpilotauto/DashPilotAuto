#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/3] Actualizando versión a v3.20.10..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}32010", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.20.10{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")

screen_p = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen_p.exists():
    stxt = screen_p.read_text(encoding="utf-8")
    stxt = stxt.replace("DashPilotAuto • v3.20.9", "DashPilotAuto • v3.20.10")
    screen_p.write_text(stxt, encoding="utf-8")
PYEOF

log_green "[2/3] Mejorando detección de etapas, reintentos y envío de mensajes en DashPilotAccessibilityService.kt..."
python3 - <<'PYEOF'
import re
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt")
txt = p.read_text(encoding="utf-8")

# Permite reintento tras 4s si la bandera se activó pero no hubo envío efectivo
if "arriveStoreAttemptMs" not in txt:
    txt = txt.replace(
        "@Volatile private var lastMessageDispatchMs: Long = 0L",
        """@Volatile private var lastMessageDispatchMs: Long = 0L
    @Volatile private var arriveStoreAttemptMs: Long = 0L
    @Volatile private var afterConfirmAttemptMs: Long = 0L
    @Volatile private var beforeDeliveryAttemptMs: Long = 0L"""
    )

# Amplía el método pasteAndSendInDoorDashChat para enfocar, escribir y buscar botón de enviar con más etiquetas
old_paste_fn = re.search(
    r"    private fun pasteAndSendInDoorDashChat\(root: AccessibilityNodeInfo, rawMessageText: String, stageTag: String\): Unit \{.*?\n    \}|    private fun pasteAndSendInDoorDashChat\(root: AccessibilityNodeInfo, rawMessageText: String, stageTag: String\) \{.*?\n    \}",
    txt,
    flags=re.DOTALL
)

new_paste_fn = """    private fun clickSendButtonIfPresent(rootNode: AccessibilityNodeInfo?): Boolean {
        if (rootNode == null) return false
        val sendBtn = AutoAcceptRejectOptimizer.findNodeByLabels(
            rootNode,
            listOf("enviar", "send", "enviar mensaje", "send message", "enviar chat", "send chat")
        ) ?: return false
        return runGestureWithoutBubbleCollision {
            clickNodeOrCenterBounds(sendBtn)
        }
    }

    private fun writeTextToEditNode(editNode: AccessibilityNodeInfo, messageText: String): Boolean {
        return try {
            editNode.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            val args = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, messageText)
            }
            editNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        } catch (_: Exception) {
            false
        }
    }

    private fun pasteAndSendInDoorDashChat(root: AccessibilityNodeInfo, rawMessageText: String, stageTag: String) {
        val messageText = AppPrefs.formatMessageForCurrentContext(applicationContext, rawMessageText)
        if (messageText.isBlank()) return
        try {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("DashPilot", messageText))
        } catch (_: Exception) {}

        val currentRoot = rootInActiveWindow ?: root
        val editNode = findEditableChatField(currentRoot)
        if (editNode != null) {
            val setOk = writeTextToEditNode(editNode, messageText)
            if (setOk && AppPrefs.isMsgAutoPressSendEnabled(applicationContext)) {
                handler.postDelayed({
                    clickSendButtonIfPresent(rootInActiveWindow ?: currentRoot)
                }, 450L)
            }
            return
        }

        val msgButton = AutoAcceptRejectOptimizer.findNodeByLabels(
            currentRoot,
            listOf("mensaje", "message", "chat", "enviar mensaje", "text", "sms")
        )
        if (msgButton != null) {
            runGestureWithoutBubbleCollision {
                clickNodeOrCenterBounds(msgButton)
            }
            handler.postDelayed({
                val chatRoot = rootInActiveWindow ?: return@postDelayed
                val inputBox = findEditableChatField(chatRoot) ?: return@postDelayed
                val ok = writeTextToEditNode(inputBox, messageText)
                if (ok && AppPrefs.isMsgAutoPressSendEnabled(applicationContext)) {
                    handler.postDelayed({
                        clickSendButtonIfPresent(rootInActiveWindow ?: chatRoot)
                    }, 500L)
                }
            }, 900L)
        }
    }"""

if old_paste_fn:
    txt = txt[:old_paste_fn.start()] + new_paste_fn + txt[old_paste_fn.end():]

# Reemplaza tryHandleDoorDashMessages para soportar com.doordash.driverapp y com.dashersim.pro + reintentos limpios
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
        if (now - lastMessageDispatchMs < 2500L) return false

        val isAtStoreBeforeConfirm = texts.any {
            it.contains("llegué a la tienda", ignoreCase = true) ||
                it.contains("llegaste a la tienda", ignoreCase = true) ||
                it.contains("recoger pedido", ignoreCase = true) ||
                it.contains("confirmar recogida", ignoreCase = true) ||
                it.contains("recoger desde", ignoreCase = true) ||
                it.contains("arrived at store", ignoreCase = true) ||
                it.contains("confirm pickup", ignoreCase = true)
        } && texts.none {
            it.contains("entrega para", ignoreCase = true) ||
                it.contains("entregar a", ignoreCase = true) ||
                it.contains("deliver to", ignoreCase = true)
        }

        val isAfterConfirmOrder = texts.any {
            it.contains("entrega para", ignoreCase = true) ||
                it.contains("entregar a", ignoreCase = true) ||
                it.contains("deliver to", ignoreCase = true) ||
                it.contains("en camino al cliente", ignoreCase = true) ||
                it.contains("en ruta al cliente", ignoreCase = true)
        } && texts.none {
            it.contains("completar entrega", ignoreCase = true) ||
                it.contains("finalizar entrega", ignoreCase = true) ||
                it.contains("tomar foto", ignoreCase = true) ||
                it.contains("complete delivery", ignoreCase = true)
        }

        val isBeforeDelivery = texts.any {
            it.contains("completar entrega", ignoreCase = true) ||
                it.contains("finalizar entrega", ignoreCase = true) ||
                it.contains("tomar foto", ignoreCase = true) ||
                it.contains("entregado al cliente", ignoreCase = true) ||
                it.contains("complete delivery", ignoreCase = true)
        }

        val canRetryArrive = !sentArriveStoreMsg || (now - arriveStoreAttemptMs > 4500L)
        if (canRetryArrive && isAtStoreBeforeConfirm && AppPrefs.isMsgArriveStoreEnabled(applicationContext)) {
            val tpl = AppPrefs.getActiveTemplateForStage(applicationContext, MessageStage.ARRIVE_STORE)
            if (tpl != null && tpl.body.isNotBlank()) {
                sentArriveStoreMsg = true
                arriveStoreAttemptMs = now
                isActionLocked = true
                lastMessageDispatchMs = now
                val delayMs = AppPrefs.getMsgArriveStoreDelay(applicationContext) * 1000L
                handler.postDelayed({
                    pasteAndSendInDoorDashChat(rootInActiveWindow ?: root, tpl.body, "MSG_TIENDA")
                    handler.postDelayed({
                        isActionLocked = false
                        AppPrefs.setBubbleTouchPassthrough(false)
                    }, 1000L)
                }, delayMs)
                return true
            }
        }

        val canRetryAfterConfirm = !sentAfterConfirmMsg || (now - afterConfirmAttemptMs > 4500L)
        if (canRetryAfterConfirm && isAfterConfirmOrder && AppPrefs.isMsgAfterConfirmEnabled(applicationContext)) {
            val tpl = AppPrefs.getActiveTemplateForStage(applicationContext, MessageStage.AFTER_CONFIRM_ORDER)
            if (tpl != null && tpl.body.isNotBlank()) {
                sentAfterConfirmMsg = true
                afterConfirmAttemptMs = now
                isActionLocked = true
                lastMessageDispatchMs = now
                val delayMs = AppPrefs.getMsgAfterConfirmDelay(applicationContext) * 1000L
                handler.postDelayed({
                    pasteAndSendInDoorDashChat(rootInActiveWindow ?: root, tpl.body, "MSG_CONFIRMADA")
                    handler.postDelayed({
                        isActionLocked = false
                        AppPrefs.setBubbleTouchPassthrough(false)
                    }, 1000L)
                }, delayMs)
                return true
            }
        }

        val canRetryBeforeDelivery = !sentBeforeDeliveryMsg || (now - beforeDeliveryAttemptMs > 4500L)
        if (canRetryBeforeDelivery && isBeforeDelivery && AppPrefs.isMsgBeforeDeliveryEnabled(applicationContext)) {
            val tpl = AppPrefs.getActiveTemplateForStage(applicationContext, MessageStage.BEFORE_DELIVERY)
            if (tpl != null && tpl.body.isNotBlank()) {
                sentBeforeDeliveryMsg = true
                beforeDeliveryAttemptMs = now
                isActionLocked = true
                lastMessageDispatchMs = now
                val delayMs = AppPrefs.getMsgBeforeDeliveryDelay(applicationContext) * 1000L
                handler.postDelayed({
                    pasteAndSendInDoorDashChat(rootInActiveWindow ?: root, tpl.body, "MSG_ENTREGA")
                    handler.postDelayed({
                        isActionLocked = false
                        AppPrefs.setBubbleTouchPassthrough(false)
                    }, 1000L)
                }, delayMs)
                return true
            }
        }

        return false
    }"""

if old_msg_fn:
    txt = txt[:old_msg_fn.start()] + new_msg_fn + txt[old_msg_fn.end():]

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[3/3] Compilando APK v3.20.10 e instalando..."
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
git commit -m "FIX v3.20.10: Improve auto-message stage detection, retries, focus/setText, and send button fallback" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.20.10 COMPILADO"
log_green "=========================================================="
