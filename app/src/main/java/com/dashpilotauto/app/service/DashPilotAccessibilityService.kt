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
