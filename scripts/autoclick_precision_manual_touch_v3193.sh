#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/4] Actualizando versión a v3.19.3..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}3193", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.19.3{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/4] Actualizando etiqueta de versión en DashPilotScreen.kt a v3.19.3..."
python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if p.exists():
    txt = p.read_text(encoding="utf-8")
    txt = txt.replace("DashPilotAuto • v3.19.2", "DashPilotAuto • v3.19.3")
    p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[3/4] Optimizando reconocimiento de órdenes, evaluación de filtros y libertad de toques manuales en DashPilotAccessibilityService.kt..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt
package com.dashpilotauto.app.service

import android.accessibilityservice.AccessibilityService
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.dashpilotauto.app.data.AccessCodeDetector
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.data.DynamicMessageResolver
import com.dashpilotauto.app.data.MessageStage
import com.dashpilotauto.app.data.OrderHistoryRecord
import com.dashpilotauto.app.engine.AutoAcceptRejectOptimizer

class DashPilotAccessibilityService : AccessibilityService() {

    private data class PendingOfferEval(
        val fingerprint: String,
        val merchant: String,
        val address: String,
        val isAptOrBuilding: Boolean,
        val payout: Double,
        val miles: Double,
        val minutes: Int,
        val shouldAccept: Boolean,
        val reason: String
    )

    private val handler = Handler(Looper.getMainLooper())

    @Volatile private var isActionLocked = false
    @Volatile private var pendingEval: PendingOfferEval? = null
    @Volatile private var awaitingStoreRouteAfterAccept = false
    @Volatile private var lastConfirmedRejectMs: Long = 0L
    @Volatile private var lastStoreRouteClickMs: Long = 0L
    @Volatile private var lastPickupRouteClickMs: Long = 0L
    @Volatile private var lastManualScanSeen: Long = 0L
    @Volatile private var lastManualTouchSeenMs: Long = 0L

    @Volatile private var sentArriveStoreMsg = false
    @Volatile private var sentAfterConfirmMsg = false
    @Volatile private var sentBeforeDeliveryMsg = false
    @Volatile private var lastMessageDispatchMs: Long = 0L

    private val scanRunnable = object : Runnable {
        override fun run() {
            val manualTrigger = AppPrefs.manualScanTrigger.value
            if (manualTrigger != lastManualScanSeen) {
                lastManualScanSeen = manualTrigger
                AutoAcceptRejectOptimizer.resetOfferCycle()
            }
            val now = SystemClock.elapsedRealtime()
            // Nunca interrumpe mientras hay gesto activo o un toque manual reciente (< 350ms)
            if (!isActionLocked && (now - lastManualTouchSeenMs) > 350L) {
                try {
                    evaluateScreen(rootInActiveWindow)
                } catch (_: Exception) {}
            }
            handler.postDelayed(this, 850L)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        AppPrefs.init(applicationContext)
        AppPrefs.setBubbleTouchPassthrough(false)
        handler.post(scanRunnable)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        handler.removeCallbacks(scanRunnable)
        handler.removeCallbacksAndMessages(null)
        AppPrefs.setBubbleTouchPassthrough(false)
        isActionLocked = false
        pendingEval = null
        awaitingStoreRouteAfterAccept = false
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        if (event.eventType == AccessibilityEvent.TYPE_TOUCH_INTERACTION_START ||
            event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED
        ) {
            lastManualTouchSeenMs = SystemClock.elapsedRealtime()
            return
        }

        if (event.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            lastManualTouchSeenMs = SystemClock.elapsedRealtime()
            val txt = event.source?.text?.toString()?.lowercase().orEmpty()
            val desc = event.source?.contentDescription?.toString()?.lowercase().orEmpty()
            val raw = event.text?.joinToString(" ")?.lowercase().orEmpty()
            if (txt.contains("aceptar") || txt.contains("accept") ||
                desc.contains("aceptar") || desc.contains("accept") ||
                raw.contains("aceptar") || raw.contains("accept")
            ) {
                awaitingStoreRouteAfterAccept = true
                sentArriveStoreMsg = false
                sentAfterConfirmMsg = false
                sentBeforeDeliveryMsg = false
            }
        }

        if (!isActionLocked && (SystemClock.elapsedRealtime() - lastManualTouchSeenMs) > 250L) {
            try {
                evaluateScreen(rootInActiveWindow)
            } catch (_: Exception) {}
        }
    }

    override fun onInterrupt() {
        AppPrefs.setBubbleTouchPassthrough(false)
    }

    private fun runGestureWithoutBubbleCollision(action: () -> Boolean): Boolean {
        AppPrefs.setBubbleTouchPassthrough(true)
        val result = try {
            action()
        } catch (_: Exception) {
            false
        }
        handler.postDelayed({
            AppPrefs.setBubbleTouchPassthrough(false)
        }, 300L)
        return result
    }

    private fun dismissPopupsIfEnabled(root: AccessibilityNodeInfo): Boolean {
        if (!AppPrefs.isDismissPopupsEnabled(applicationContext)) return false
        val labels = listOf("ahora no", "no gracias", "descartar", "not now")
        val node = AutoAcceptRejectOptimizer.findNodeByLabels(root, labels) ?: return false
        return runGestureWithoutBubbleCollision {
            AutoAcceptRejectOptimizer.triggerNodeOrGesture(this, node)
        }
    }

    private fun collectTexts(root: AccessibilityNodeInfo?): List<String> {
        if (root == null) return emptyList()
        val list = ArrayList<String>(96)
        val queue = ArrayDeque<AccessibilityNodeInfo>().apply { add(root) }
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            try {
                node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { list.add(it) }
                node.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { list.add(it) }
                for (i in 0 until node.childCount) {
                    node.getChild(i)?.let { queue.add(it) }
                }
            } catch (_: Exception) {}
        }
        return list
    }

    private fun extractOfferPayout(texts: List<String>): Double? {
        // Prioriza montos de oferta y evita líneas como "este dash" o "ganancias garantizadas"
        val candidateLines = texts.filterNot { line ->
            line.contains("este dash", ignoreCase = true) ||
                line.contains("ganancias garantizadas", ignoreCase = true) ||
                line.contains("propina", ignoreCase = true)
        }
        for (line in candidateLines) {
            val m = Regex("""\$\s*(\d+(?:\.\d{1,2})?)""").find(line)
            val value = m?.groupValues?.getOrNull(1)?.toDoubleOrNull()
            if (value != null && value > 0.0 && value < 500.0) {
                return value
            }
        }
        return null
    }

    private fun extractStopsCount(joined: String): Int {
        val stopsMatch = Regex("""(\d+)\s*(paradas|stops|pedidos|orders)""", RegexOption.IGNORE_CASE).find(joined)
        return stopsMatch?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceAtLeast(1) ?: 1
    }

    private fun isAptOrBuilding(joined: String): Boolean {
        return joined.contains("apt", ignoreCase = true) ||
            joined.contains("suite", ignoreCase = true) ||
            joined.contains("edificio", ignoreCase = true) ||
            joined.contains("apartamento", ignoreCase = true) ||
            joined.contains("bldg", ignoreCase = true) ||
            joined.contains("unit", ignoreCase = true)
    }

    private fun extractMerchantAndAddress(texts: List<String>): Pair<String, String> {
        val ignoredExact = setOf(
            "aceptar", "accept", "rechazar", "decline", "rechazar oferta",
            "confirmar rechazo", "decline offer", "pedido estándar", "incl. propinas",
            "punto de entrega al cliente", "¡nueva entrega!", "nueva entrega!",
            "buscando ofertas...", "buscando ofertas.", "buscando pedidos...", "volver",
            "ver detalles de la oferta", "pausar ofertas de esta tienda",
            "direcciones", "directions", "indicaciones", "continuar",
            "llamar", "mensaje", "déjalo en la puerta", "recoger desde", "entrega para",
            "inicio", "filtros", "mensajes", "historial", "usuarios", "burbuja", "temas", "simulador"
        )
        val filtered = texts.filter { t ->
            val low = t.lowercase()
            low !in ignoredExact &&
                !low.matches(Regex("""^\+?\$?\s*\d+(\.\d+)?$""")) &&
                !low.matches(Regex("""^\d+(\.\d+)?\s*(mi|miles|millas)$""", RegexOption.IGNORE_CASE)) &&
                !low.matches(Regex("""^\d+\s*(min|minutos|minutes)$""", RegexOption.IGNORE_CASE)) &&
                !low.matches(Regex("""^0:\d{2}$""")) &&
                !low.startsWith("antes de las") &&
                !low.startsWith("para llevar antes") &&
                !low.contains("recogida estimada", true) &&
                !low.contains("paradas", true) &&
                !low.contains("tasa de aceptación", true) &&
                !low.contains("índice de aceptación", true) &&
                !low.contains("¿confirmas", true) &&
                !low.contains("reduce el índice", true) &&
                !low.contains("pago elevado", true) &&
                !low.contains("dashpilotauto", true) &&
                !low.contains("abrir configuración", true) &&
                !low.contains("lecturas guardadas", true) &&
                !low.contains("ganancias garantizadas", true) &&
                !low.contains("este dash", true)
        }

        val addressCandidate = filtered.firstOrNull { line ->
            Regex("""\b\d{2,6}\s+[A-Za-z0-9\s.#-]+(?:St|Ave|Rd|Blvd|Dr|Ln|Way|Pkwy|Hwy|TX)\b""", RegexOption.IGNORE_CASE)
                .containsMatchIn(line) || line.contains("TX", ignoreCase = true)
        } ?: ""

        val merchantCandidate = filtered.firstOrNull { line ->
            line != addressCandidate &&
                line.length in 2..48 &&
                !line.startsWith("Apt", ignoreCase = true) &&
                !line.startsWith("Nombre del edificio", ignoreCase = true) &&
                !line.startsWith("DP") &&
                !line.startsWith("ANTES") &&
                !line.startsWith("DESPUES")
        } ?: ""

        return merchantCandidate to addressCandidate
    }

    private fun extractCustomerInfoFromDelivery(texts: List<String>, fallbackAddress: String): Triple<String, String, String>? {
        val entregaIdx = texts.indexOfFirst { it.equals("entrega para", ignoreCase = true) || it.startsWith("entrega para", ignoreCase = true) }
        var customerName = ""
        if (entregaIdx >= 0) {
            val inline = texts[entregaIdx].replace(Regex("""^(entrega para|entregar a|deliver to)[:\s-]*""", RegexOption.IGNORE_CASE), "").trim()
            if (inline.length >= 2 && !inline.equals("cliente", ignoreCase = true)) {
                customerName = inline
            } else {
                for (offset in 1..4) {
                    val candidate = texts.getOrNull(entregaIdx + offset)?.trim().orEmpty()
                    if (candidate.length in 2..42 &&
                        !candidate.equals("cliente", ignoreCase = true) &&
                        !candidate.equals("indicaciones", ignoreCase = true) &&
                        !candidate.equals("llamar", ignoreCase = true) &&
                        !candidate.equals("mensaje", ignoreCase = true) &&
                        !candidate.startsWith("$")
                    ) {
                        customerName = candidate
                        break
                    }
                }
            }
        }
        if (customerName.isBlank()) return null

        val addressLines = texts.filter { line ->
            Regex("""\b\d{2,6}\s+[A-Za-z0-9\s.#-]+(?:St|Ave|Rd|Blvd|Dr|Ln|Way|Pkwy|Hwy|TX)\b""", RegexOption.IGNORE_CASE)
                .containsMatchIn(line) || line.contains("TX", ignoreCase = true)
        }
        val detailLines = texts.filter { line ->
            line.contains("apt", ignoreCase = true) ||
                line.contains("suite", ignoreCase = true) ||
                line.contains("edificio", ignoreCase = true) ||
                line.contains("apartamento", ignoreCase = true) ||
                line.contains("bldg", ignoreCase = true) ||
                line.contains("unit", ignoreCase = true) ||
                line.contains("código", ignoreCase = true) ||
                line.contains("codigo", ignoreCase = true) ||
                line.contains("gate", ignoreCase = true) ||
                line.contains("pin", ignoreCase = true) ||
                line.contains("acceso", ignoreCase = true) ||
                line.contains("#")
        }
        val baseAddr = (addressLines.firstOrNull() ?: fallbackAddress).ifBlank { "Dirección pendiente" }
        val extraDetail = detailLines.firstOrNull { !baseAddr.contains(it, ignoreCase = true) && it != customerName && it.length < 45 }
        val fullCustomerAddr = if (!extraDetail.isNullOrBlank()) "$baseAddr • $extraDetail" else baseAddr
        val dwellingHint = (detailLines + addressLines).joinToString(" | ")
        return Triple(customerName, fullCustomerAddr, dwellingHint)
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
            val args = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, messageText)
            }
            val setOk = try {
                editNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
            } catch (_: Exception) {
                false
            }
            if (setOk && AppPrefs.isMsgAutoPressSendEnabled(applicationContext)) {
                handler.postDelayed({
                    val afterRoot = rootInActiveWindow ?: currentRoot
                    val sendNode = AutoAcceptRejectOptimizer.findNodeByLabels(
                        afterRoot,
                        listOf("enviar", "send", "enviar mensaje", "send message")
                    )
                    if (sendNode != null) {
                        runGestureWithoutBubbleCollision {
                            AutoAcceptRejectOptimizer.triggerNodeOrGesture(this@DashPilotAccessibilityService, sendNode)
                        }
                    }
                }, 450L)
            }
            return
        }

        val msgButton = AutoAcceptRejectOptimizer.findNodeByLabels(currentRoot, listOf("mensaje", "message"))
        if (msgButton != null) {
            runGestureWithoutBubbleCollision {
                AutoAcceptRejectOptimizer.triggerNodeOrGesture(this@DashPilotAccessibilityService, msgButton)
            }
            handler.postDelayed({
                val chatRoot = rootInActiveWindow ?: return@postDelayed
                val inputBox = findEditableChatField(chatRoot) ?: return@postDelayed
                val args = Bundle().apply {
                    putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, messageText)
                }
                val ok = try {
                    inputBox.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
                } catch (_: Exception) {
                    false
                }
                if (ok && AppPrefs.isMsgAutoPressSendEnabled(applicationContext)) {
                    handler.postDelayed({
                        val sRoot = rootInActiveWindow ?: chatRoot
                        val sendBtn = AutoAcceptRejectOptimizer.findNodeByLabels(
                            sRoot,
                            listOf("enviar", "send", "enviar mensaje", "send message")
                        )
                        if (sendBtn != null) {
                            runGestureWithoutBubbleCollision {
                                AutoAcceptRejectOptimizer.triggerNodeOrGesture(this@DashPilotAccessibilityService, sendBtn)
                            }
                        }
                    }, 450L)
                }
            }, 950L)
        }
    }

    private fun findEditableChatField(root: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (root == null) return null
        val queue = ArrayDeque<AccessibilityNodeInfo>().apply { add(root) }
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            try {
                val cls = node.className?.toString().orEmpty()
                if (node.isEditable || cls.contains("EditText", ignoreCase = true)) {
                    return node
                }
                for (i in 0 until node.childCount) {
                    node.getChild(i)?.let { queue.add(it) }
                }
            } catch (_: Exception) {}
        }
        return null
    }

    private fun tryHandleDoorDashMessages(root: AccessibilityNodeInfo, pkg: String, texts: List<String>): Boolean {
        if (pkg != "com.doordash.driverapp") return false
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
        if (now - lastMessageDispatchMs < 5000L) return false

        val isAtStoreBeforeConfirm = texts.any {
            it.contains("llegué a la tienda", ignoreCase = true) ||
                it.contains("recoger pedido", ignoreCase = true) ||
                it.contains("confirmar recogida", ignoreCase = true) ||
                it.contains("recoger desde", ignoreCase = true)
        } && texts.none { it.contains("entrega para", ignoreCase = true) }

        val isAfterConfirmOrder = texts.any {
            it.contains("entrega para", ignoreCase = true) ||
                it.contains("en camino al cliente", ignoreCase = true)
        } && texts.none {
            it.contains("completar entrega", ignoreCase = true) ||
                it.contains("finalizar entrega", ignoreCase = true) ||
                it.contains("tomar foto", ignoreCase = true)
        }

        val isBeforeDelivery = texts.any {
            it.contains("completar entrega", ignoreCase = true) ||
                it.contains("finalizar entrega", ignoreCase = true) ||
                it.contains("tomar foto", ignoreCase = true) ||
                it.contains("entregado al cliente", ignoreCase = true)
        }

        if (!sentArriveStoreMsg && isAtStoreBeforeConfirm && AppPrefs.isMsgArriveStoreEnabled(applicationContext)) {
            val tpl = AppPrefs.getActiveTemplateForStage(applicationContext, MessageStage.ARRIVE_STORE) ?: return false
            sentArriveStoreMsg = true
            isActionLocked = true
            lastMessageDispatchMs = now
            val delayMs = AppPrefs.getMsgArriveStoreDelay(applicationContext) * 1000L
            handler.postDelayed({
                pasteAndSendInDoorDashChat(rootInActiveWindow ?: root, tpl.body, "MSG_TIENDA")
                handler.postDelayed({
                    isActionLocked = false
                    AppPrefs.setBubbleTouchPassthrough(false)
                }, 1100L)
            }, delayMs)
            return true
        }

        if (!sentAfterConfirmMsg && isAfterConfirmOrder && AppPrefs.isMsgAfterConfirmEnabled(applicationContext)) {
            val tpl = AppPrefs.getActiveTemplateForStage(applicationContext, MessageStage.AFTER_CONFIRM_ORDER) ?: return false
            sentAfterConfirmMsg = true
            isActionLocked = true
            lastMessageDispatchMs = now
            val delayMs = AppPrefs.getMsgAfterConfirmDelay(applicationContext) * 1000L
            handler.postDelayed({
                pasteAndSendInDoorDashChat(rootInActiveWindow ?: root, tpl.body, "MSG_CONFIRMADA")
                handler.postDelayed({
                    isActionLocked = false
                    AppPrefs.setBubbleTouchPassthrough(false)
                }, 1100L)
            }, delayMs)
            return true
        }

        if (!sentBeforeDeliveryMsg && isBeforeDelivery && AppPrefs.isMsgBeforeDeliveryEnabled(applicationContext)) {
            val tpl = AppPrefs.getActiveTemplateForStage(applicationContext, MessageStage.BEFORE_DELIVERY) ?: return false
            sentBeforeDeliveryMsg = true
            isActionLocked = true
            lastMessageDispatchMs = now
            val delayMs = AppPrefs.getMsgBeforeDeliveryDelay(applicationContext) * 1000L
            handler.postDelayed({
                pasteAndSendInDoorDashChat(rootInActiveWindow ?: root, tpl.body, "MSG_ENTREGA")
                handler.postDelayed({
                    isActionLocked = false
                    AppPrefs.setBubbleTouchPassthrough(false)
                }, 1100L)
            }, delayMs)
            return true
        }

        return false
    }

    private fun tryHandleInAppDoorDashIndications(root: AccessibilityNodeInfo, pkg: String, texts: List<String>): Boolean {
        if (pkg != "com.doordash.driverapp") return false
        val now = SystemClock.elapsedRealtime()
        val active = pendingEval

        val indicationsNode = AutoAcceptRejectOptimizer.findNodeByLabels(
            root,
            listOf("indicaciones", "directions", "direcciones")
        ) ?: return false

        val isOfferCard = texts.any { it.contains("aceptar", true) || it.contains("accept", true) } &&
            texts.any { it.contains("rechazar", true) || it.contains("decline", true) }
        if (isOfferCard) return false

        val isDeliveringToCustomer = texts.any {
            it.contains("entrega para", ignoreCase = true) ||
                it.contains("déjalo en la puerta", ignoreCase = true) ||
                it.contains("apt./suite", ignoreCase = true) ||
                it.contains("apt./ suite", ignoreCase = true)
        }

        val routeDelayMs = if (AppPrefs.isRouteDelayEnabled(applicationContext)) {
            AppPrefs.getRouteDelaySeconds(applicationContext) * 1000L
        } else {
            0L
        }

        if (!isDeliveringToCustomer &&
            AppPrefs.isStoreDirectionsAutoEnabled(applicationContext) &&
            (awaitingStoreRouteAfterAccept || active?.shouldAccept == true) &&
            (now - lastStoreRouteClickMs) > 4500L
        ) {
            isActionLocked = true
            lastStoreRouteClickMs = now
            handler.postDelayed({
                val ok = runGestureWithoutBubbleCollision {
                    AutoAcceptRejectOptimizer.triggerNodeOrGesture(
                        this@DashPilotAccessibilityService,
                        indicationsNode
                    )
                }
                if (ok) {
                    awaitingStoreRouteAfterAccept = false
                    if (active != null && active.payout > 0.0) {
                        AppPrefs.updateBubbleOffer(
                            hasOffer = true,
                            phase = "INDICACIONES_TIENDA",
                            merchant = active.merchant,
                            address = active.address.ifBlank { "Ruta a tienda en DoorDash" },
                            payout = active.payout,
                            miles = active.miles,
                            minutes = active.minutes,
                            verdict = "INDICACIONES",
                            statusSummary = "Indicaciones iniciadas hacia la tienda en DoorDash",
                            autoExpand = false
                        )
                    }
                }
                handler.postDelayed({
                    isActionLocked = false
                    AppPrefs.setBubbleTouchPassthrough(false)
                }, 600L)
            }, routeDelayMs)
            return true
        }

        if (isDeliveringToCustomer &&
            AppPrefs.isPickupRouteAutoEnabled(applicationContext) &&
            (now - lastPickupRouteClickMs) > 4500L
        ) {
            isActionLocked = true
            lastPickupRouteClickMs = now
            handler.postDelayed({
                val ok = runGestureWithoutBubbleCollision {
                    AutoAcceptRejectOptimizer.triggerNodeOrGesture(
                        this@DashPilotAccessibilityService,
                        indicationsNode
                    )
                }
                if (ok && active != null && active.payout > 0.0) {
                    val aptTag = if (active.isAptOrBuilding && AppPrefs.isAptFlagEnabled(applicationContext)) " • Apto/Edificio" else ""
                    AppPrefs.updateBubbleOffer(
                        hasOffer = true,
                        phase = "INDICACIONES_ENTREGA",
                        merchant = active.merchant,
                        address = active.address.ifBlank { "Ruta al cliente en DoorDash" },
                        payout = active.payout,
                        miles = active.miles,
                        minutes = active.minutes,
                        verdict = "EN RUTA",
                        statusSummary = "Indicaciones activas tras recoger$aptTag",
                        autoExpand = false
                    )
                }
                handler.postDelayed({
                    isActionLocked = false
                    AppPrefs.setBubbleTouchPassthrough(false)
                }, 600L)
            }, routeDelayMs)
            return true
        }

        return false
    }

    private fun evaluateScreen(root: AccessibilityNodeInfo?) {
        if (root == null) return
        val pkg = try { root.packageName?.toString().orEmpty() } catch (_: Exception) { "" }
        if (pkg != packageName && pkg != "com.doordash.driverapp") return

        val manualCmd = AppPrefs.consumeManualBubbleAction()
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
        }

        val texts = collectTexts(root)
        if (texts.isEmpty()) return

        val detectedStore = DynamicMessageResolver.sanitizeStoreName(pendingEval?.merchant)
        val detectedCustFromScreen = run {
            var found = ""
            for (i in texts.indices) {
                val line = texts[i].trim()
                if (line.equals("entrega para", ignoreCase = true) ||
                    line.startsWith("entrega para", ignoreCase = true) ||
                    line.startsWith("entregar a", ignoreCase = true) ||
                    line.startsWith("deliver to", ignoreCase = true)
                ) {
                    val inline = line.replace(Regex("""^(entrega para|entregar a|deliver to)[:\s-]*""", RegexOption.IGNORE_CASE), "").trim()
                    val cleanInline = DynamicMessageResolver.sanitizeCustomerName(inline)
                    if (cleanInline.isNotEmpty()) {
                        found = cleanInline
                        break
                    }
                    for (offset in 1..4) {
                        val cand = texts.getOrNull(i + offset).orEmpty()
                        val cleanCand = DynamicMessageResolver.sanitizeCustomerName(cand)
                        if (cleanCand.isNotEmpty()) {
                            found = cleanCand
                            break
                        }
                    }
                    if (found.isNotEmpty()) break
                }
            }
            found
        }
        AppPrefs.updateActiveDeliveryContext(
            customerName = detectedCustFromScreen,
            storeName = detectedStore
        )

        val detectedCode = AccessCodeDetector.extractCode(texts, pendingEval?.address ?: "")
        val customerDelivery = extractCustomerInfoFromDelivery(texts, pendingEval?.address ?: "")
        if (customerDelivery != null) {
            val active = pendingEval
            AppPrefs.upsertCustomerOrder(
                context = applicationContext,
                customerName = customerDelivery.first,
                customerAddress = customerDelivery.second,
                dwellingHintText = customerDelivery.third,
                detectedAccessCode = detectedCode,
                storeName = active?.merchant ?: "Tienda",
                storeAddress = active?.address ?: "Dirección de tienda no detectada",
                payout = active?.payout ?: 0.0,
                miles = active?.miles ?: 0.0,
                minutes = active?.minutes ?: 0
            )
        }

        val isSearchingOffers = texts.any {
            it.contains("buscando ofertas", ignoreCase = true) ||
                it.contains("buscando pedidos", ignoreCase = true)
        }

        val isConfirmScreen = texts.any { t ->
            val low = t.lowercase()
            low == "rechazar oferta" || low == "confirmar rechazo" ||
                low == "decline offer" || low.contains("¿confirmas que quieres rechazar", true)
        }

        val hasAccept = texts.any { it.contains("aceptar", true) || it.contains("accept", true) }
        val hasReject = texts.any { it.contains("rechazar", true) || it.contains("decline", true) }

        if (isSearchingOffers && !hasAccept && !hasReject && !isConfirmScreen) {
            awaitingStoreRouteAfterAccept = false
            AppPrefs.clearActiveDeliveryContext()
            sentArriveStoreMsg = false
            sentAfterConfirmMsg = false
            sentBeforeDeliveryMsg = false
            AppPrefs.setBubbleTouchPassthrough(false)
            if (AppPrefs.isPauseWhenSearchingEnabled(applicationContext)) {
                AutoAcceptRejectOptimizer.resetOfferCycle()
                pendingEval = null
                AppPrefs.clearBubbleOffer()
                return
            }
        }

        if (AppPrefs.isBotPaused(applicationContext)) {
            AppPrefs.setBubbleTouchPassthrough(false)
            return
        }

        // CAPA 2: Confirmación de rechazo
        if (isConfirmScreen) {
            val active = pendingEval
            if (active != null && active.payout > 0.0) {
                AppPrefs.updateBubbleOffer(
                    hasOffer = true,
                    phase = "ANTES_CAPA_2",
                    merchant = active.merchant,
                    address = active.address.ifBlank { "Dirección pendiente" },
                    payout = active.payout,
                    miles = active.miles,
                    minutes = active.minutes,
                    verdict = "RECHAZAR",
                    statusSummary = "Antes de confirmar rechazo (Capa 2)"
                )
            }
            if (AppPrefs.isAutoRejectStep2Enabled(applicationContext)) {
                val now = SystemClock.elapsedRealtime()
                if (now - lastConfirmedRejectMs > 2500L) {
                    isActionLocked = true
                    lastConfirmedRejectMs = now
                    val step2DelayMs = if (AppPrefs.isStep2DelayEnabled(applicationContext)) {
                        AppPrefs.getStep2Delay(applicationContext) * 1000L
                    } else {
                        0L
                    }
                    handler.postDelayed({
                        val clicked = runGestureWithoutBubbleCollision {
                            AutoAcceptRejectOptimizer.clickRejectConfirmStepTwo(
                                rootInActiveWindow ?: root,
                                this@DashPilotAccessibilityService
                            )
                        }
                        if (clicked) {
                            if (active != null && active.payout > 0.0 && active.merchant.isNotBlank()) {
                                AppPrefs.addHistoryRecord(
                                    applicationContext,
                                    OrderHistoryRecord(
                                        id = System.currentTimeMillis(),
                                        timestampMs = System.currentTimeMillis(),
                                        merchant = active.merchant,
                                        address = active.address.ifBlank { "Sin dirección" },
                                        payout = active.payout,
                                        miles = active.miles,
                                        minutes = active.minutes,
                                        accepted = false,
                                        reason = active.reason
                                    )
                                )
                                AppPrefs.updateBubbleOffer(
                                    hasOffer = true,
                                    phase = "DESPUES_RECHAZO",
                                    merchant = active.merchant,
                                    address = active.address.ifBlank { "Sin dirección" },
                                    payout = active.payout,
                                    miles = active.miles,
                                    minutes = active.minutes,
                                    verdict = "RECHAZADO",
                                    statusSummary = "Rechazo confirmado (Capa 2)"
                                )
                            }
                            AutoAcceptRejectOptimizer.resetOfferCycle()
                            pendingEval = null
                        }
                        handler.postDelayed({
                            isActionLocked = false
                            AppPrefs.setBubbleTouchPassthrough(false)
                        }, 650L)
                    }, step2DelayMs)
                }
            }
            return
        }

        if (!hasAccept || !hasReject) {
            if (tryHandleDoorDashMessages(root, pkg, texts)) return
            if (tryHandleInAppDoorDashIndications(root, pkg, texts)) return
            dismissPopupsIfEnabled(root)
            return
        }

        val joined = texts.joinToString(" | ")
        val payout = extractOfferPayout(texts) ?: return
        val milesMatch = Regex("""(\d+(?:\.\d+)?)\s*(mi|miles|millas)""", RegexOption.IGNORE_CASE).find(joined)
        val timeMatch = Regex("""(\d+)\s*(min|minutos|minutes)""", RegexOption.IGNORE_CASE).find(joined)

        val miles = milesMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 0.0
        val minutes = timeMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        if (payout <= 0.0 || miles <= 0.0) return

        val stops = extractStopsCount(joined)
        val aptFlag = isAptOrBuilding(joined)
        val (merchant, address) = extractMerchantAndAddress(texts)
        if (merchant.isBlank()) return

        val fingerprint = "$merchant|$payout|$miles|$minutes|$stops"
        if (!AutoAcceptRejectOptimizer.shouldProcessOffer(fingerprint)) return

        val dpm = payout / miles
        val minPerMile = if (minutes > 0) minutes.toDouble() / miles else 0.0
        val perStop = payout / stops.coerceAtLeast(1)
        val isBlacklisted = AppPrefs.isAddressBlacklisted(applicationContext, "$merchant $address") &&
            AppPrefs.isAutoRejectBlacklistEnabled(applicationContext)

        val failures = ArrayList<String>()
        if (isBlacklisted) failures.add("Cliente/dirección en Lista Negra")
        if (AppPrefs.isMinPayoutFilterEnabled(applicationContext)) {
            val minP = AppPrefs.getMinPayout(applicationContext).toDouble()
            if (payout < minP) failures.add("Pago $${"%.2f".format(payout)} < $${"%.2f".format(minP)}")
        }
        if (AppPrefs.isMinDpmFilterEnabled(applicationContext)) {
            val minD = AppPrefs.getMinDpm(applicationContext).toDouble()
            if (dpm < minD) failures.add("$/mi ${"%.2f".format(dpm)} < ${"%.2f".format(minD)}")
        }
        if (AppPrefs.isMaxMilesFilterEnabled(applicationContext)) {
            val maxMi = AppPrefs.getMaxMiles(applicationContext).toDouble()
            if (miles > maxMi) failures.add("Millas ${"%.1f".format(miles)} > ${"%.1f".format(maxMi)}")
        }
        if (AppPrefs.isMaxTimeFilterEnabled(applicationContext) && minutes > 0) {
            val maxMin = AppPrefs.getMaxTime(applicationContext)
            if (minutes > maxMin) failures.add("Tiempo ${minutes}m > ${maxMin}m")
        }
        if (AppPrefs.isMaxMinPerMileEnabled(applicationContext) && minPerMile > 0.0) {
            val maxMpm = AppPrefs.getMaxMinPerMile(applicationContext).toDouble()
            if (minPerMile > maxMpm) failures.add("Ritmo ${"%.1f".format(minPerMile)}m/mi > ${"%.1f".format(maxMpm)}")
        }
        if (AppPrefs.isMinPerStopFilterEnabled(applicationContext) && stops > 1) {
            val minStop = AppPrefs.getMinPerStop(applicationContext).toDouble()
            if (perStop < minStop) failures.add("Por parada $${"%.2f".format(perStop)} < $${"%.2f".format(minStop)}")
        }

        val highRateOverride = !isBlacklisted &&
            AppPrefs.isHighRateOverrideEnabled(applicationContext) &&
            dpm >= AppPrefs.getHighRateOverrideDpm(applicationContext).toDouble()

        val shouldAccept = failures.isEmpty() || highRateOverride
        val aptBadge = if (aptFlag && AppPrefs.isAptFlagEnabled(applicationContext)) " • Apto/Edificio" else ""
        val metricsTag = "$${"%.2f".format(dpm)}/mi • ${"%.1f".format(minPerMile)}m/mi$aptBadge"
        val reasonText = when {
            failures.isEmpty() -> "Cumple filtros ($metricsTag)"
            highRateOverride -> "Compensación por $/mi ($metricsTag)"
            else -> "$metricsTag • ${failures.joinToString(" • ")}"
        }

        pendingEval = PendingOfferEval(
            fingerprint = fingerprint,
            merchant = merchant,
            address = address,
            isAptOrBuilding = aptFlag,
            payout = payout,
            miles = miles,
            minutes = minutes,
            shouldAccept = shouldAccept,
            reason = reasonText
        )

        val delaySecs = if (AppPrefs.isStep1DelayEnabled(applicationContext)) {
            AppPrefs.getActionDelay(applicationContext)
        } else {
            0
        }
        val autoAcc = AppPrefs.isAutoAcceptEnabled(applicationContext)
        val autoRej1 = AppPrefs.isAutoRejectStep1Enabled(applicationContext)

        AppPrefs.updateBubbleOffer(
            hasOffer = true,
            phase = "ANTES",
            merchant = merchant,
            address = address.ifBlank { "Sin dirección" },
            payout = payout,
            miles = miles,
            minutes = minutes,
            verdict = if (shouldAccept) "ACEPTAR" else "RECHAZAR",
            statusSummary = "Antes (${delaySecs}s): $reasonText"
        )

        if (shouldAccept && autoAcc) {
            isActionLocked = true
            handler.postDelayed({
                val clicked = runGestureWithoutBubbleCollision {
                    AutoAcceptRejectOptimizer.clickAcceptButton(
                        rootInActiveWindow ?: root,
                        this@DashPilotAccessibilityService
                    )
                }
                if (clicked) {
                    awaitingStoreRouteAfterAccept = true
                    sentArriveStoreMsg = false
                    sentAfterConfirmMsg = false
                    sentBeforeDeliveryMsg = false
                    AppPrefs.addHistoryRecord(
                        applicationContext,
                        OrderHistoryRecord(
                            id = System.currentTimeMillis(),
                            timestampMs = System.currentTimeMillis(),
                            merchant = merchant,
                            address = address.ifBlank { "Sin dirección" },
                            payout = payout,
                            miles = miles,
                            minutes = minutes,
                            accepted = true,
                            reason = reasonText
                        )
                    )
                    AppPrefs.updateBubbleOffer(
                        hasOffer = true,
                        phase = "DESPUES",
                        merchant = merchant,
                        address = address.ifBlank { "Sin dirección" },
                        payout = payout,
                        miles = miles,
                        minutes = minutes,
                        verdict = "ACEPTADO",
                        statusSummary = "Aceptado automáticamente • $reasonText"
                    )
                    AutoAcceptRejectOptimizer.resetOfferCycle()
                }
                handler.postDelayed({
                    isActionLocked = false
                    AppPrefs.setBubbleTouchPassthrough(false)
                }, 650L)
            }, delaySecs * 1000L)
        } else if (!shouldAccept && autoRej1) {
            isActionLocked = true
            handler.postDelayed({
                runGestureWithoutBubbleCollision {
                    AutoAcceptRejectOptimizer.clickRejectStepOne(
                        rootInActiveWindow ?: root,
                        this@DashPilotAccessibilityService
                    )
                }
                AppPrefs.updateBubbleOffer(
                    hasOffer = true,
                    phase = "DESPUES_CAPA_1",
                    merchant = merchant,
                    address = address.ifBlank { "Sin dirección" },
                    payout = payout,
                    miles = miles,
                    minutes = minutes,
                    verdict = "RECHAZADO",
                    statusSummary = "Rechazado automáticamente • $reasonText"
                )
                handler.postDelayed({
                    isActionLocked = false
                    AppPrefs.setBubbleTouchPassthrough(false)
                }, 450L)
            }, delaySecs * 1000L)
        } else {
            AppPrefs.updateBubbleOffer(
                hasOffer = true,
                phase = "DESPUES",
                merchant = merchant,
                address = address.ifBlank { "Sin dirección" },
                payout = payout,
                miles = miles,
                minutes = minutes,
                verdict = if (shouldAccept) "ACEPTAR (SIN AUTO)" else "RECHAZAR (SIN AUTO)",
                statusSummary = "Evaluada: $reasonText"
            )
            AutoAcceptRejectOptimizer.resetOfferCycle()
        }
    }
}
KTEOF

log_green "[4/4] Compilando APK v3.19.3 e instalando..."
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
git commit -m "V3.19.3: Precision order recognition, full filter evaluation, and zero manual touch interference" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.19.3 COMPILADO"
log_green "=========================================================="
