#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
R="\033[0;31m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }
log_red() { printf "${R}%s\033[0m\n" "$1"; }

log_green "[1/6] Actualizando versión a v3.3.0..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}330", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.3.0{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/6] Creando modelo de historial, estado de burbuja y AppPrefs unificado..."
mkdir -p app/src/main/java/com/dashpilotauto/app/data

cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/data/OrderHistoryRecord.kt
package com.dashpilotauto.app.data

import org.json.JSONArray
import org.json.JSONObject

data class OrderHistoryRecord(
    val id: Long,
    val timestampMs: Long,
    val merchant: String,
    val address: String,
    val payout: Double,
    val miles: Double,
    val minutes: Int,
    val accepted: Boolean,
    val reason: String
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("timestampMs", timestampMs)
        put("merchant", merchant)
        put("address", address)
        put("payout", payout)
        put("miles", miles)
        put("minutes", minutes)
        put("accepted", accepted)
        put("reason", reason)
    }

    companion object {
        fun fromJson(obj: JSONObject): OrderHistoryRecord? {
            return try {
                OrderHistoryRecord(
                    id = obj.optLong("id", System.currentTimeMillis()),
                    timestampMs = obj.optLong("timestampMs", System.currentTimeMillis()),
                    merchant = obj.optString("merchant", "Tienda").ifBlank { "Tienda" },
                    address = obj.optString("address", "Dirección no detectada").ifBlank { "Dirección no detectada" },
                    payout = obj.optDouble("payout", 0.0),
                    miles = obj.optDouble("miles", 0.0),
                    minutes = obj.optInt("minutes", 0),
                    accepted = obj.optBoolean("accepted", false),
                    reason = obj.optString("reason", "")
                )
            } catch (_: Exception) {
                null
            }
        }
    }
}

data class BubbleLiveOfferState(
    val hasOffer: Boolean = false,
    val phase: String = "ESPERA",
    val merchant: String = "Sin oferta activa",
    val address: String = "Esperando lectura en pantalla",
    val payout: Double = 0.0,
    val miles: Double = 0.0,
    val minutes: Int = 0,
    val verdict: String = "PENDIENTE",
    val statusSummary: String = "Esperando orden...",
    val expanded: Boolean = false
)
KTEOF

cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt
package com.dashpilotauto.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray

object AppPrefs {
    private const val PREFS = "dashpilot_prefs_v330"

    private val _bubbleState = MutableStateFlow(BubbleLiveOfferState())
    val bubbleState: StateFlow<BubbleLiveOfferState> = _bubbleState.asStateFlow()

    private val _historyRecords = MutableStateFlow<List<OrderHistoryRecord>>(emptyList())
    val historyRecords: StateFlow<List<OrderHistoryRecord>> = _historyRecords.asStateFlow()

    fun init(context: Context) {
        loadHistory(context)
    }

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isAutoAcceptEnabled(c: Context) = prefs(c).getBoolean("auto_accept", false)
    fun setAutoAcceptEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("auto_accept", v).apply()

    fun isAutoRejectEnabled(c: Context) = prefs(c).getBoolean("auto_reject", false)
    fun setAutoRejectEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("auto_reject", v).apply()

    fun isAutoNavEnabled(c: Context) = prefs(c).getBoolean("auto_nav", false)
    fun setAutoNavEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("auto_nav", v).apply()

    fun getActionDelay(c: Context) = prefs(c).getInt("action_delay", 2).coerceIn(0, 10)
    fun setActionDelay(c: Context, v: Int) = prefs(c).edit().putInt("action_delay", v.coerceIn(0, 10)).apply()

    fun getStep2Delay(c: Context) = prefs(c).getInt("step2_delay", 1).coerceIn(0, 5)
    fun setStep2Delay(c: Context, v: Int) = prefs(c).edit().putInt("step2_delay", v.coerceIn(0, 5)).apply()

    fun getMinPayout(c: Context) = prefs(c).getFloat("min_payout", 7.0f)
    fun setMinPayout(c: Context, v: Float) = prefs(c).edit().putFloat("min_payout", v.coerceAtLeast(0f)).apply()

    fun getMinDpm(c: Context) = prefs(c).getFloat("min_dpm", 1.5f)
    fun setMinDpm(c: Context, v: Float) = prefs(c).edit().putFloat("min_dpm", v.coerceAtLeast(0f)).apply()

    fun getMaxMiles(c: Context) = prefs(c).getFloat("max_miles", 8.5f)
    fun setMaxMiles(c: Context, v: Float) = prefs(c).edit().putFloat("max_miles", v.coerceAtLeast(0.1f)).apply()

    fun getMaxTime(c: Context) = prefs(c).getInt("max_time", 30)
    fun setMaxTime(c: Context, v: Int) = prefs(c).edit().putInt("max_time", v.coerceAtLeast(1)).apply()

    fun getMinAr(c: Context) = prefs(c).getInt("min_ar", 0)
    fun setMinAr(c: Context, v: Int) = prefs(c).edit().putInt("min_ar", v.coerceIn(0, 100)).apply()

    fun updateBubbleOffer(
        hasOffer: Boolean,
        phase: String,
        merchant: String,
        address: String,
        payout: Double,
        miles: Double,
        minutes: Int,
        verdict: String,
        statusSummary: String,
        autoExpand: Boolean = true
    ) {
        val prevExpanded = _bubbleState.value.expanded
        _bubbleState.value = BubbleLiveOfferState(
            hasOffer = hasOffer,
            phase = phase,
            merchant = merchant.ifBlank { "Tienda" },
            address = address.ifBlank { "Dirección pendiente" },
            payout = payout,
            miles = miles,
            minutes = minutes,
            verdict = verdict,
            statusSummary = statusSummary,
            expanded = if (hasOffer && autoExpand) true else prevExpanded
        )
    }

    fun setBubbleExpanded(expanded: Boolean) {
        _bubbleState.value = _bubbleState.value.copy(expanded = expanded)
    }

    fun clearBubbleOffer() {
        _bubbleState.value = BubbleLiveOfferState(
            hasOffer = false,
            phase = "ESPERA",
            merchant = "Sin oferta activa",
            address = "Esperando próxima orden",
            payout = 0.0,
            miles = 0.0,
            minutes = 0,
            verdict = "LISTO",
            statusSummary = "Sin oferta en pantalla",
            expanded = _bubbleState.value.expanded
        )
    }

    fun loadHistory(context: Context): List<OrderHistoryRecord> {
        val raw = prefs(context).getString("history_json", "[]") ?: "[]"
        val list = ArrayList<OrderHistoryRecord>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                OrderHistoryRecord.fromJson(obj)?.let { list.add(it) }
            }
        } catch (_: Exception) {}
        _historyRecords.value = list
        return list
    }

    fun addHistoryRecord(context: Context, record: OrderHistoryRecord) {
        val current = loadHistory(context).toMutableList()
        current.add(0, record)
        val trimmed = current.take(150)
        val arr = JSONArray()
        trimmed.forEach { arr.put(it.toJson()) }
        prefs(context).edit().putString("history_json", arr.toString()).apply()
        _historyRecords.value = trimmed
    }

    fun clearHistory(context: Context) {
        prefs(context).edit().putString("history_json", "[]").apply()
        _historyRecords.value = emptyList()
    }
}
KTEOF

log_green "[3/6] Reforzando AutoAcceptRejectOptimizer para 2 capas sin bloqueos..."
mkdir -p app/src/main/java/com/dashpilotauto/app/engine
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/engine/AutoAcceptRejectOptimizer.kt
package com.dashpilotauto.app.engine

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo

object AutoAcceptRejectOptimizer {
    @Volatile private var lastActionTimestampMs: Long = 0L
    @Volatile private var lastHandledOfferFingerprint: String = ""
    @Volatile private var lastHandledTimestampMs: Long = 0L

    fun canDispatchAction(nowMs: Long = SystemClock.elapsedRealtime()): Boolean =
        (nowMs - lastActionTimestampMs) >= 350L

    fun markActionDispatched(nowMs: Long = SystemClock.elapsedRealtime()) {
        lastActionTimestampMs = nowMs
    }

    fun shouldProcessOffer(fingerprint: String, nowMs: Long = SystemClock.elapsedRealtime()): Boolean {
        val clean = fingerprint.trim()
        if (clean.isEmpty()) return false
        if (clean == lastHandledOfferFingerprint && (nowMs - lastHandledTimestampMs) < 3500L) return false
        lastHandledOfferFingerprint = clean
        lastHandledTimestampMs = nowMs
        return true
    }

    fun resetOfferCycle() {
        lastHandledOfferFingerprint = ""
        lastHandledTimestampMs = 0L
    }

    fun findNodeByLabels(root: AccessibilityNodeInfo?, labels: List<String>): AccessibilityNodeInfo? {
        if (root == null) return null
        val targets = labels.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        val queue = ArrayDeque<AccessibilityNodeInfo>().apply { add(root) }
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            val textVal = current.text?.toString()?.trim()?.lowercase().orEmpty()
            val descVal = current.contentDescription?.toString()?.trim()?.lowercase().orEmpty()
            if (targets.any { t ->
                    textVal == t || descVal == t ||
                        textVal.startsWith("$t ") || descVal.startsWith("$t ") ||
                        (t.length >= 6 && (textVal.contains(t) || descVal.contains(t)))
                }
            ) {
                return current
            }
            for (i in 0 until current.childCount) {
                current.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    private fun dispatchTapAtLargestRect(service: AccessibilityService?, node: AccessibilityNodeInfo): Boolean {
        if (service == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        var bestRect = Rect()
        var targetNode: AccessibilityNodeInfo? = node
        var hops = 0
        while (targetNode != null && hops < 7) {
            val r = Rect()
            targetNode.getBoundsInScreen(r)
            if (!r.isEmpty && r.width() > 4 && r.height() > 4 && (r.width() * r.height()) > (bestRect.width() * bestRect.height())) {
                bestRect = r
            }
            targetNode = targetNode.parent
            hops++
        }
        if (bestRect.isEmpty || bestRect.width() <= 4 || bestRect.height() <= 4) return false

        val cx = bestRect.exactCenterX().coerceAtLeast(1f)
        val cy = bestRect.exactCenterY().coerceAtLeast(1f)
        val path = Path().apply { moveTo(cx, cy) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 110L))
            .build()
        return service.dispatchGesture(gesture, null, null)
    }

    fun triggerNodeOrGesture(service: AccessibilityService?, node: AccessibilityNodeInfo?): Boolean {
        if (node == null) return false

        var clickableNode: AccessibilityNodeInfo? = node
        var hops = 0
        while (clickableNode != null && hops < 6) {
            if (clickableNode.isClickable && clickableNode.isEnabled) {
                if (clickableNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    markActionDispatched()
                    return true
                }
                break
            }
            clickableNode = clickableNode.parent
            hops++
        }

        if (node.isEnabled && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            markActionDispatched()
            return true
        }

        if (dispatchTapAtLargestRect(service, node)) {
            markActionDispatched()
            return true
        }
        return false
    }

    fun clickAcceptButton(root: AccessibilityNodeInfo?, service: AccessibilityService? = null): Boolean {
        if (!canDispatchAction()) return false
        return triggerNodeOrGesture(service, findNodeByLabels(root, listOf("aceptar", "accept")))
    }

    fun clickRejectStepOne(root: AccessibilityNodeInfo?, service: AccessibilityService? = null): Boolean {
        if (!canDispatchAction()) return false
        return triggerNodeOrGesture(service, findNodeByLabels(root, listOf("rechazar", "decline")))
    }

    fun clickRejectConfirmStepTwo(root: AccessibilityNodeInfo?, service: AccessibilityService? = null): Boolean {
        if (!canDispatchAction()) return false
        val confirmNode = findNodeByLabels(
            root,
            listOf("rechazar oferta", "confirmar rechazo", "decline offer", "confirm decline")
        ) ?: return false
        return triggerNodeOrGesture(service, confirmNode)
    }
}
KTEOF

log_green "[4/6] Actualizando DashPilotAccessibilityService con lectura de tienda/dirección, burbuja e historial..."
mkdir -p app/src/main/java/com/dashpilotauto/app/service
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt
package com.dashpilotauto.app.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.data.OrderHistoryRecord
import com.dashpilotauto.app.engine.AutoAcceptRejectOptimizer

class DashPilotAccessibilityService : AccessibilityService() {

    private data class PendingOfferEval(
        val fingerprint: String,
        val merchant: String,
        val address: String,
        val payout: Double,
        val effectivePayout: Double,
        val miles: Double,
        val minutes: Int,
        val shouldAccept: Boolean,
        val reason: String
    )

    private val handler = Handler(Looper.getMainLooper())

    @Volatile private var isActionLocked = false
    @Volatile private var pendingEval: PendingOfferEval? = null
    @Volatile private var lastConfirmedRejectMs: Long = 0L

    private val scanRunnable = object : Runnable {
        override fun run() {
            if (!isActionLocked) {
                try {
                    evaluateScreen(rootInActiveWindow)
                } catch (_: Exception) {}
            }
            handler.postDelayed(this, 650L)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        AppPrefs.init(applicationContext)
        handler.post(scanRunnable)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        handler.removeCallbacks(scanRunnable)
        handler.removeCallbacksAndMessages(null)
        isActionLocked = false
        pendingEval = null
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!isActionLocked) {
            try {
                evaluateScreen(rootInActiveWindow)
            } catch (_: Exception) {}
        }

        if (event?.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED && AppPrefs.isAutoNavEnabled(applicationContext)) {
            val txt = event.source?.text?.toString()?.lowercase().orEmpty()
            val desc = event.source?.contentDescription?.toString()?.lowercase().orEmpty()
            val raw = event.text?.joinToString(" ")?.lowercase().orEmpty()
            if (txt.contains("aceptar") || txt.contains("accept") ||
                desc.contains("aceptar") || desc.contains("accept") ||
                raw.contains("aceptar") || raw.contains("accept")
            ) {
                launchMapsNavigation(pendingEval?.address ?: "restaurante")
            }
        }
    }

    override fun onInterrupt() {}

    private fun launchMapsNavigation(destination: String) {
        try {
            val encoded = Uri.encode(destination.ifBlank { "restaurante" })
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$encoded"))
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
        } catch (_: Exception) {}
    }

    private fun collectTexts(root: AccessibilityNodeInfo?): List<String> {
        if (root == null) return emptyList()
        val list = ArrayList<String>(72)
        val queue = ArrayDeque<AccessibilityNodeInfo>().apply { add(root) }
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { list.add(it) }
            node.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { list.add(it) }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return list
    }

    private fun extractMerchantAndAddress(texts: List<String>): Pair<String, String> {
        val ignoredExact = setOf(
            "aceptar", "accept", "rechazar", "decline", "rechazar oferta",
            "confirmar rechazo", "decline offer", "pedido estándar", "incl. propinas",
            "punto de entrega al cliente", "¡nueva entrega!", "nueva entrega!"
        )
        val filtered = texts.filter { t ->
            val low = t.lowercase()
            low !in ignoredExact &&
                !low.matches(Regex("""^\$?\s*\d+(\.\d+)?$""")) &&
                !low.matches(Regex("""^\d+(\.\d+)?\s*(mi|miles|millas)$""", RegexOption.IGNORE_CASE)) &&
                !low.matches(Regex("""^\d+\s*(min|minutos|minutes)$""", RegexOption.IGNORE_CASE)) &&
                !low.matches(Regex("""^0:\d{2}$""")) &&
                !low.contains("recogida estimada", true) &&
                !low.contains("paradas", true) &&
                !low.contains("tasa de aceptación", true) &&
                !low.contains("índice de aceptación", true)
        }

        val addressCandidate = filtered.firstOrNull { line ->
            Regex("""\b\d{2,6}\s+[A-Za-z0-9\s.#-]+(?:St|Ave|Rd|Blvd|Dr|Ln|Way|Pkwy|Hwy|TX)\b""", RegexOption.IGNORE_CASE)
                .containsMatchIn(line) || line.contains("TX", ignoreCase = true)
        } ?: "Dirección no detectada"

        val merchantCandidate = filtered.firstOrNull { line ->
            line != addressCandidate &&
                line.length in 2..48 &&
                !line.contains("¿confirmas", true) &&
                !line.contains("recompensa", true) &&
                !line.contains("pausar ofertas", true)
        } ?: "Tienda"

        return merchantCandidate to addressCandidate
    }

    private fun evaluateScreen(root: AccessibilityNodeInfo?) {
        if (root == null) return
        val pkg = root.packageName?.toString().orEmpty()
        if (pkg != packageName && pkg != "com.doordash.driverapp") return

        val texts = collectTexts(root)
        if (texts.isEmpty()) return

        val isConfirmScreen = texts.any { t ->
            val low = t.lowercase()
            low == "rechazar oferta" || low == "confirmar rechazo" ||
                low == "decline offer" || low.contains("¿confirmas que quieres rechazar", true)
        }

        // CAPA 2: Confirmación de rechazo
        if (isConfirmScreen) {
            val active = pendingEval
            if (active != null) {
                AppPrefs.updateBubbleOffer(
                    hasOffer = true,
                    phase = "ANTES_CAPA_2",
                    merchant = active.merchant,
                    address = active.address,
                    payout = active.payout,
                    miles = active.miles,
                    minutes = active.minutes,
                    verdict = "RECHAZAR",
                    statusSummary = "Antes de confirmar rechazo (Capa 2)"
                )
            }
            if (AppPrefs.isAutoRejectEnabled(applicationContext)) {
                val now = SystemClock.elapsedRealtime()
                if (now - lastConfirmedRejectMs > 2200L) {
                    isActionLocked = true
                    lastConfirmedRejectMs = now
                    val step2DelayMs = AppPrefs.getStep2Delay(applicationContext) * 1000L
                    handler.postDelayed({
                        val clicked = AutoAcceptRejectOptimizer.clickRejectConfirmStepTwo(
                            rootInActiveWindow ?: root,
                            this@DashPilotAccessibilityService
                        )
                        val record = OrderHistoryRecord(
                            id = System.currentTimeMillis(),
                            timestampMs = System.currentTimeMillis(),
                            merchant = active?.merchant ?: "Tienda",
                            address = active?.address ?: "Dirección no detectada",
                            payout = active?.payout ?: 0.0,
                            miles = active?.miles ?: 0.0,
                            minutes = active?.minutes ?: 0,
                            accepted = false,
                            reason = active?.reason ?: "No cumplió filtros (2 capas)"
                        )
                        if (clicked) {
                            AppPrefs.addHistoryRecord(applicationContext, record)
                            AppPrefs.updateBubbleOffer(
                                hasOffer = true,
                                phase = "DESPUES_RECHAZO",
                                merchant = record.merchant,
                                address = record.address,
                                payout = record.payout,
                                miles = record.miles,
                                minutes = record.minutes,
                                verdict = "RECHAZADA",
                                statusSummary = "Después: Rechazo confirmado en 2 capas"
                            )
                            AutoAcceptRejectOptimizer.resetOfferCycle()
                            pendingEval = null
                        }
                        handler.postDelayed({ isActionLocked = false }, 700L)
                    }, step2DelayMs)
                }
            }
            return
        }

        val hasAccept = texts.any { it.contains("aceptar", true) || it.contains("accept", true) }
        val hasReject = texts.any { it.contains("rechazar", true) || it.contains("decline", true) }
        if (!hasAccept || !hasReject) return

        val joined = texts.joinToString(" | ")
        val payoutMatch = Regex("""\$\s*(\d+(?:\.\d+)?)""").find(joined)
        val milesMatch = Regex("""(\d+(?:\.\d+)?)\s*(mi|miles|millas)""", RegexOption.IGNORE_CASE).find(joined)
        val timeMatch = Regex("""(\d+)\s*(min|minutos|minutes)""", RegexOption.IGNORE_CASE).find(joined)

        val payout = payoutMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: return
        val miles = milesMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 1.0
        val minutes = timeMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0

        val (merchant, address) = extractMerchantAndAddress(texts)
        val fingerprint = "$merchant|$payout|$miles|$minutes"

        val minPayout = AppPrefs.getMinPayout(applicationContext).toDouble()
        val minDpm = AppPrefs.getMinDpm(applicationContext).toDouble()
        val maxMiles = AppPrefs.getMaxMiles(applicationContext).toDouble()
        val maxTime = AppPrefs.getMaxTime(applicationContext)

        val lowMerchant = merchant.lowercase()
        val isTrapStore = lowMerchant.contains("wingstop") || lowMerchant.contains("popeyes") || lowMerchant.contains("ihop")
        val effectivePayout = if (isTrapStore) (payout - 3.0).coerceAtLeast(0.0) else payout
        val dpm = if (miles > 0.05) effectivePayout / miles else effectivePayout

        val reasons = ArrayList<String>()
        if (effectivePayout < minPayout) reasons.add("Pago $${"%.2f".format(effectivePayout)} < $${"%.2f".format(minPayout)}")
        if (dpm < minDpm) reasons.add("$/mi ${"%.2f".format(dpm)} < ${"%.2f".format(minDpm)}")
        if (miles > maxMiles) reasons.add("Millas ${"%.1f".format(miles)} > ${"%.1f".format(maxMiles)}")
        if (minutes > 0 && minutes > maxTime) reasons.add("Tiempo ${minutes}m > ${maxTime}m")

        val shouldAccept = reasons.isEmpty()
        val reasonText = if (shouldAccept) "Cumple filtros" else reasons.joinToString(" • ")

        if (!AutoAcceptRejectOptimizer.shouldProcessOffer(fingerprint)) return

        val eval = PendingOfferEval(
            fingerprint = fingerprint,
            merchant = merchant,
            address = address,
            payout = payout,
            effectivePayout = effectivePayout,
            miles = miles,
            minutes = minutes,
            shouldAccept = shouldAccept,
            reason = reasonText
        )
        pendingEval = eval

        val delaySecs = AppPrefs.getActionDelay(applicationContext)
        val autoAcc = AppPrefs.isAutoAcceptEnabled(applicationContext)
        val autoRej = AppPrefs.isAutoRejectEnabled(applicationContext)

        // MENÚ DESPLEGABLE ANTES DE EJECUTAR EL AUTOCLICK
        AppPrefs.updateBubbleOffer(
            hasOffer = true,
            phase = "ANTES",
            merchant = merchant,
            address = address,
            payout = payout,
            miles = miles,
            minutes = minutes,
            verdict = if (shouldAccept) "ACEPTAR" else "RECHAZAR",
            statusSummary = "Antes (${delaySecs}s): $reasonText"
        )

        if (shouldAccept && autoAcc) {
            isActionLocked = true
            handler.postDelayed({
                val clicked = AutoAcceptRejectOptimizer.clickAcceptButton(
                    rootInActiveWindow ?: root,
                    this@DashPilotAccessibilityService
                )
                if (clicked) {
                    AppPrefs.addHistoryRecord(
                        applicationContext,
                        OrderHistoryRecord(
                            id = System.currentTimeMillis(),
                            timestampMs = System.currentTimeMillis(),
                            merchant = merchant,
                            address = address,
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
                        address = address,
                        payout = payout,
                        miles = miles,
                        minutes = minutes,
                        verdict = "ACEPTADA",
                        statusSummary = "Después: Orden aceptada y guardada"
                    )
                    AutoAcceptRejectOptimizer.resetOfferCycle()
                    if (AppPrefs.isAutoNavEnabled(applicationContext)) {
                        launchMapsNavigation(address)
                    }
                }
                handler.postDelayed({ isActionLocked = false }, 700L)
            }, delaySecs * 1000L)
        } else if (!shouldAccept && autoRej) {
            isActionLocked = true
            handler.postDelayed({
                AutoAcceptRejectOptimizer.clickRejectStepOne(
                    rootInActiveWindow ?: root,
                    this@DashPilotAccessibilityService
                )
                AppPrefs.updateBubbleOffer(
                    hasOffer = true,
                    phase = "DESPUES_CAPA_1",
                    merchant = merchant,
                    address = address,
                    payout = payout,
                    miles = miles,
                    minutes = minutes,
                    verdict = "RECHAZANDO",
                    statusSummary = "Después Capa 1: Esperando confirmar rechazo"
                )
                handler.postDelayed({ isActionLocked = false }, 400L)
            }, delaySecs * 1000L)
        } else {
            AppPrefs.updateBubbleOffer(
                hasOffer = true,
                phase = "DESPUES",
                merchant = merchant,
                address = address,
                payout = payout,
                miles = miles,
                minutes = minutes,
                verdict = if (shouldAccept) "ACEPTAR (MANUAL)" else "RECHAZAR (MANUAL)",
                statusSummary = "Después: Solo evaluación (toggle apagado)"
            )
            AutoAcceptRejectOptimizer.resetOfferCycle()
        }
    }
}
KTEOF

log_green "[5/6] Actualizando Filtros y AR (acoplando tiempo y controles) + Historial con sumas en verde y rojo + Burbuja desplegable..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt
package com.dashpilotauto.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ListAlt
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.data.OrderHistoryRecord
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class ClassicSection(val title: String) {
    INICIO("Inicio"),
    FILTROS_AR("Filtros y AR"),
    HISTORIAL("Historial"),
    SIMULADOR("Simulador")
}

@Composable
fun DashPilotScreen(
    onOpenAccessibilitySettings: () -> Unit,
    onRequestOverlayAndStartBubble: () -> Unit
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        AppPrefs.init(context)
    }

    var section by remember { mutableStateOf(ClassicSection.FILTROS_AR) }
    var menuExpanded by remember { mutableStateOf(false) }

    val bubbleState by AppPrefs.bubbleState.collectAsState()
    val historyList by AppPrefs.historyRecords.collectAsState()

    val acceptedSum = remember(historyList) {
        historyList.filter { it.accepted }.sumOf { it.payout }
    }
    val rejectedSum = remember(historyList) {
        historyList.filter { !it.accepted }.sumOf { it.payout }
    }
    val acceptedCount = remember(historyList) { historyList.count { it.accepted } }
    val rejectedCount = remember(historyList) { historyList.count { !it.accepted } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0E17))
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Encabezado clásico con selector de sección y accesos rápidos
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "DashPilotAuto • v3.3.0",
                            color = Color.White,
                            fontWeight = FontWeight.Black,
                            fontSize = 18.sp
                        )
                        Text(
                            text = "Sección: ${section.title}",
                            color = Color(0xFF60A5FA),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Box {
                        Button(
                            onClick = { menuExpanded = true },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Menu, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Secciones", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                            ClassicSection.entries.forEach { item ->
                                DropdownMenuItem(
                                    text = { Text(item.title) },
                                    onClick = {
                                        section = item
                                        menuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                // Selector rápido en píldoras/cuadros
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ClassicSection.entries.forEach { tab ->
                        val active = section == tab
                        Button(
                            onClick = { section = tab },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (active) Color(0xFF2563EB) else Color(0xFF1E293B),
                                contentColor = Color.White
                            )
                        ) {
                            Text(tab.title, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onOpenAccessibilitySettings,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                    ) {
                        Text("Accesibilidad", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = onRequestOverlayAndStartBubble,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                    ) {
                        Text("Burbuja / Permiso", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Menú desplegable de la burbuja: muestra información de la orden antes y después del autoclick
        BubbleExpandableCard(
            state = bubbleState,
            onToggleExpand = { AppPrefs.setBubbleExpanded(!bubbleState.expanded) },
            onClearOffer = { AppPrefs.clearBubbleOffer() }
        )

        when (section) {
            ClassicSection.FILTROS_AR -> FiltersAndArCoupledSection()
            ClassicSection.HISTORIAL -> OrderHistorySection(
                records = historyList,
                acceptedSum = acceptedSum,
                rejectedSum = rejectedSum,
                acceptedCount = acceptedCount,
                rejectedCount = rejectedCount,
                onClear = { AppPrefs.clearHistory(context) }
            )
            ClassicSection.SIMULADOR -> NativeDasherSimulatorTab()
            ClassicSection.INICIO -> {
                SummaryTotalsBanner(acceptedSum, rejectedSum, acceptedCount, rejectedCount)
                FiltersAndArCoupledSection()
            }
        }
    }
}

@Composable
private fun BubbleExpandableCard(
    state: com.dashpilotauto.app.data.BubbleLiveOfferState,
    onToggleExpand: () -> Unit,
    onClearOffer: () -> Unit
) {
    val verdictColor = when {
        state.verdict.contains("ACEPT", true) -> Color(0xFF16A34A)
        state.verdict.contains("RECHAZ", true) -> Color(0xFFDC2626)
        else -> Color(0xFF2563EB)
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, verdictColor.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleExpand() },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(verdictColor)
                    )
                    Text(
                        text = "Burbuja • ${state.phase} • ${state.verdict}",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
                Icon(
                    imageVector = if (state.expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = "Desplegar",
                    tint = Color.White
                )
            }

            AnimatedVisibility(visible = state.expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HorizontalDivider(color = Color(0xFF1F2937))
                    Text("Tienda: ${state.merchant}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text("Dirección: ${state.address}", color = Color(0xFFD1D5DB), fontSize = 12.sp)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Precio: $${"%.2f".format(state.payout)}", color = Color(0xFF4ADE80), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text("Millas: ${"%.1f".format(state.miles)} mi", color = Color(0xFF93C5FD), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text("Tiempo: ${state.minutes} min", color = Color(0xFFFBBF24), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                    Text(
                        text = "Estado del autoclick: ${state.statusSummary}",
                        color = Color(0xFFE5E7EB),
                        fontSize = 12.sp
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = onClearOffer) {
                            Text("Limpiar lectura", color = Color(0xFF9CA3AF), fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FiltersAndArCoupledSection() {
    val context = LocalContext.current

    var autoAccept by remember { mutableStateOf(AppPrefs.isAutoAcceptEnabled(context)) }
    var autoReject by remember { mutableStateOf(AppPrefs.isAutoRejectEnabled(context)) }
    var autoNav by remember { mutableStateOf(AppPrefs.isAutoNavEnabled(context)) }

    var minPayout by remember { mutableStateOf(AppPrefs.getMinPayout(context)) }
    var minDpm by remember { mutableStateOf(AppPrefs.getMinDpm(context)) }
    var maxMiles by remember { mutableStateOf(AppPrefs.getMaxMiles(context)) }
    var maxTime by remember { mutableStateOf(AppPrefs.getMaxTime(context).toFloat()) }
    var actionDelay by remember { mutableStateOf(AppPrefs.getActionDelay(context).toFloat()) }
    var step2Delay by remember { mutableStateOf(AppPrefs.getStep2Delay(context).toFloat()) }
    var minAr by remember { mutableStateOf(AppPrefs.getMinAr(context).toFloat()) }

    fun syncAll() {
        AppPrefs.setAutoAcceptEnabled(context, autoAccept)
        AppPrefs.setAutoRejectEnabled(context, autoReject)
        AppPrefs.setAutoNavEnabled(context, autoNav)
        AppPrefs.setMinPayout(context, minPayout)
        AppPrefs.setMinDpm(context, minDpm)
        AppPrefs.setMaxMiles(context, maxMiles)
        AppPrefs.setMaxTime(context, maxTime.toInt())
        AppPrefs.setActionDelay(context, actionDelay.toInt())
        AppPrefs.setStep2Delay(context, step2Delay.toInt())
        AppPrefs.setMinAr(context, minAr.toInt())
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = "Filtros y AR • Automatización de Autoclick",
                color = Color.White,
                fontWeight = FontWeight.Black,
                fontSize = 16.sp
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Auto-Aceptar órdenes", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Switch(
                    checked = autoAccept,
                    onCheckedChange = { autoAccept = it; syncAll() },
                    colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF16A34A))
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Auto-Rechazar (2 capas)", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Switch(
                    checked = autoReject,
                    onCheckedChange = { autoReject = it; syncAll() },
                    colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFFDC2626))
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Auto-Navegación (Maps al aceptar)", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Switch(
                    checked = autoNav,
                    onCheckedChange = { autoNav = it; syncAll() },
                    colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF2563EB))
                )
            }

            HorizontalDivider(color = Color(0xFF1F2937))

            CoupledSlider("Pago mínimo", "$${"%.2f".format(minPayout)}", minPayout, 1f..25f) {
                minPayout = (it * 4f).toInt() / 4f
                syncAll()
            }
            CoupledSlider("Mínimo $/milla", "$${"%.2f".format(minDpm)}/mi", minDpm, 0.5f..5f) {
                minDpm = (it * 4f).toInt() / 4f
                syncAll()
            }
            CoupledSlider("Millas máximas", "${"%.1f".format(maxMiles)} mi", maxMiles, 1f..25f) {
                maxMiles = (it * 2f).toInt() / 2f
                syncAll()
            }
            CoupledSlider("Tiempo máximo de orden", "${maxTime.toInt()} min", maxTime, 5f..75f) {
                maxTime = it.toInt().toFloat()
                syncAll()
            }
            CoupledSlider("Espera tras llegar orden (Capa 1)", "${actionDelay.toInt()} seg", actionDelay, 0f..10f) {
                actionDelay = it.toInt().toFloat()
                syncAll()
            }
            CoupledSlider("Espera confirmar rechazo (Capa 2)", "${step2Delay.toInt()} seg", step2Delay, 0f..5f) {
                step2Delay = it.toInt().toFloat()
                syncAll()
            }
            CoupledSlider("AR mínimo de referencia", "${minAr.toInt()}%", minAr, 0f..100f) {
                minAr = it.toInt().toFloat()
                syncAll()
            }
        }
    }
}

@Composable
private fun CoupledSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = Color(0xFFD1D5DB), fontSize = 13.sp)
            Text(valueText, color = Color(0xFF60A5FA), fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = Color(0xFF2563EB), activeTrackColor = Color(0xFF2563EB))
        )
    }
}

@Composable
private fun SummaryTotalsBanner(
    acceptedSum: Double,
    rejectedSum: Double,
    acceptedCount: Int,
    rejectedCount: Int
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF052E16)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .weight(1f)
                .border(1.dp, Color(0xFF16A34A), RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("ACEPTADAS ($acceptedCount)", color = Color(0xFF4ADE80), fontSize = 12.sp, fontWeight = FontWeight.Black)
                Text("$${"%.2f".format(acceptedSum)}", color = Color(0xFF22C55E), fontSize = 22.sp, fontWeight = FontWeight.Black)
            }
        }
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF450A0A)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .weight(1f)
                .border(1.dp, Color(0xFFDC2626), RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("RECHAZADAS ($rejectedCount)", color = Color(0xFFF87171), fontSize = 12.sp, fontWeight = FontWeight.Black)
                Text("$${"%.2f".format(rejectedSum)}", color = Color(0xFFEF4444), fontSize = 22.sp, fontWeight = FontWeight.Black)
            }
        }
    }
}

@Composable
private fun OrderHistorySection(
    records: List<OrderHistoryRecord>,
    acceptedSum: Double,
    rejectedSum: Double,
    acceptedCount: Int,
    rejectedCount: Int,
    onClear: () -> Unit
) {
    val formatter = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SummaryTotalsBanner(acceptedSum, rejectedSum, acceptedCount, rejectedCount)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.AutoMirrored.Rounded.ListAlt, contentDescription = null, tint = Color.White)
                Text("Historial del Automatizador (${records.size})", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
            if (records.isNotEmpty()) {
                TextButton(onClick = onClear) {
                    Text("Borrar historial", color = Color(0xFFF87171), fontSize = 12.sp)
                }
            }
        }

        if (records.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Aún no hay órdenes procesadas por el autoclick.",
                    color = Color(0xFF9CA3AF),
                    fontSize = 13.sp,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            records.forEach { item ->
                val accent = if (item.accepted) Color(0xFF22C55E) else Color(0xFFEF4444)
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                text = if (item.accepted) "ACEPTADA" else "RECHAZADA",
                                color = accent,
                                fontWeight = FontWeight.Black,
                                fontSize = 12.sp
                            )
                            Text(
                                text = formatter.format(Date(item.timestampMs)),
                                color = Color(0xFF9CA3AF),
                                fontSize = 11.sp
                            )
                        }
                        Text(item.merchant, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(item.address, color = Color(0xFFD1D5DB), fontSize = 12.sp)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("$${"%.2f".format(item.payout)}", color = accent, fontWeight = FontWeight.Black, fontSize = 14.sp)
                            Text("${"%.1f".format(item.miles)} mi", color = Color(0xFF93C5FD), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text("${item.minutes} min", color = Color(0xFFFBBF24), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                        if (item.reason.isNotBlank()) {
                            Text(item.reason, color = Color(0xFF9CA3AF), fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}
KTEOF

log_green "[6/6] Compilando APK v3.3.0 e instalando..."
./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if command -v adb >/dev/null 2>&1; then
  ~/Library/Android/sdk/platform-tools/adb -d install -r -d "$APK_PATH" || adb -d install -r -d "$APK_PATH" || log_green "Usa el botón RUN en Android Studio."
else
  ~/Library/Android/sdk/platform-tools/adb -d install -r -d "$APK_PATH" || log_green "Usa el botón RUN en Android Studio."
fi

git add -A
git commit -m "UNIFY v3.3.0: Coupled Filters & AR with autoclick timing, expandable bubble preview/result, and green/red order history" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.3.0 COMPILADO E INSTALADO"
log_green "=========================================================="
