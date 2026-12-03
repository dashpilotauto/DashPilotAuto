package com.dashpilotauto.app.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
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
        val miles: Double,
        val minutes: Int,
        val shouldAccept: Boolean,
        val reason: String
    )

    private val handler = Handler(Looper.getMainLooper())

    @Volatile private var isActionLocked = false
    @Volatile private var pendingEval: PendingOfferEval? = null
    @Volatile private var awaitingStoreDirectionsAfterAccept = false
    @Volatile private var lastConfirmedRejectMs: Long = 0L
    @Volatile private var lastStoreDirectionsClickMs: Long = 0L
    @Volatile private var lastPickupRouteClickMs: Long = 0L
    @Volatile private var lastManualScanSeen: Long = 0L

    private val scanRunnable = object : Runnable {
        override fun run() {
            val manualTrigger = AppPrefs.manualScanTrigger.value
            if (manualTrigger != lastManualScanSeen) {
                lastManualScanSeen = manualTrigger
                AutoAcceptRejectOptimizer.resetOfferCycle()
            }
            if (!isActionLocked) {
                try {
                    evaluateScreen(rootInActiveWindow)
                } catch (_: Exception) {}
            }
            handler.postDelayed(this, 750L)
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
        AppPrefs.setBubbleTouchPassthrough(false)
        isActionLocked = false
        pendingEval = null
        awaitingStoreDirectionsAfterAccept = false
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!isActionLocked) {
            try {
                evaluateScreen(rootInActiveWindow)
            } catch (_: Exception) {}
        }

        if (event?.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            val txt = event.source?.text?.toString()?.lowercase().orEmpty()
            val desc = event.source?.contentDescription?.toString()?.lowercase().orEmpty()
            val raw = event.text?.joinToString(" ")?.lowercase().orEmpty()
            if (txt.contains("aceptar") || txt.contains("accept") ||
                desc.contains("aceptar") || desc.contains("accept") ||
                raw.contains("aceptar") || raw.contains("accept")
            ) {
                awaitingStoreDirectionsAfterAccept = true
            }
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
        }, 350L)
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
        val list = ArrayList<String>(80)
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

    private fun extractStopsCount(joined: String): Int {
        val stopsMatch = Regex("""(\d+)\s*(paradas|stops|pedidos|orders)""", RegexOption.IGNORE_CASE).find(joined)
        return stopsMatch?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceAtLeast(1) ?: 1
    }

    private fun extractMerchantAndAddress(texts: List<String>): Pair<String, String> {
        val ignoredExact = setOf(
            "aceptar", "accept", "rechazar", "decline", "rechazar oferta",
            "confirmar rechazo", "decline offer", "pedido estándar", "incl. propinas",
            "punto de entrega al cliente", "¡nueva entrega!", "nueva entrega!",
            "buscando ofertas...", "buscando ofertas.", "buscando pedidos...", "volver",
            "ver detalles de la oferta", "pausar ofertas de esta tienda", "direcciones", "directions"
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
                !low.contains("índice de aceptación", true) &&
                !low.contains("¿confirmas", true) &&
                !low.contains("reduce el índice", true) &&
                !low.contains("pago elevado", true)
        }

        val addressCandidate = filtered.firstOrNull { line ->
            Regex("""\b\d{2,6}\s+[A-Za-z0-9\s.#-]+(?:St|Ave|Rd|Blvd|Dr|Ln|Way|Pkwy|Hwy|TX)\b""", RegexOption.IGNORE_CASE)
                .containsMatchIn(line) || line.contains("TX", ignoreCase = true)
        } ?: "Dirección no detectada"

        val merchantCandidate = filtered.firstOrNull { line ->
            line != addressCandidate &&
                line.length in 2..52 &&
                !line.startsWith("DP") &&
                !line.startsWith("ANTES") &&
                !line.startsWith("DESPUES")
        } ?: "Tienda"

        return merchantCandidate to addressCandidate
    }

    private fun tryHandleInAppDoorDashRoutes(root: AccessibilityNodeInfo, pkg: String, texts: List<String>): Boolean {
        if (pkg != "com.doordash.driverapp") return false
        val now = SystemClock.elapsedRealtime()
        val active = pendingEval

        // 1) Tras aceptar o al ver "Direcciones" hacia la tienda, pulsar "Direcciones" dentro de DoorDash
        val directionsNode = AutoAcceptRejectOptimizer.findNodeByLabels(
            root,
            listOf("direcciones", "directions")
        )
        if (directionsNode != null && AppPrefs.isStoreDirectionsAutoEnabled(applicationContext)) {
            if ((awaitingStoreDirectionsAfterAccept || active?.shouldAccept == true) && (now - lastStoreDirectionsClickMs) > 3500L) {
                isActionLocked = true
                lastStoreDirectionsClickMs = now
                val ok = runGestureWithoutBubbleCollision {
                    AutoAcceptRejectOptimizer.triggerNodeOrGesture(this, directionsNode)
                }
                if (ok) {
                    awaitingStoreDirectionsAfterAccept = false
                    AppPrefs.updateBubbleOffer(
                        hasOffer = active != null,
                        phase = "RUTA_TIENDA",
                        merchant = active?.merchant ?: "Tienda",
                        address = active?.address ?: "Ruta a tienda en DoorDash",
                        payout = active?.payout ?: 0.0,
                        miles = active?.miles ?: 0.0,
                        minutes = active?.minutes ?: 0,
                        verdict = "DIRECCIONES",
                        statusSummary = "Ruta iniciada en mapa de DoorDash hacia tienda",
                        autoExpand = false
                    )
                }
                handler.postDelayed({
                    isActionLocked = false
                    AppPrefs.setBubbleTouchPassthrough(false)
                }, 600L)
                return ok
            }
        }

        // 2) Al recoger la orden en tienda, abrir ruta automáticamente dentro de DoorDash
        val isPickupStage = texts.any { t ->
            t.contains("confirmar recogida", ignoreCase = true) ||
                t.contains("recogida confirmada", ignoreCase = true) ||
                t.contains("ir al cliente", ignoreCase = true) ||
                t.contains("navegar", ignoreCase = true) ||
                t.contains("navigate", ignoreCase = true) ||
                t.contains("directions", ignoreCase = true) ||
                t.contains("direcciones", ignoreCase = true)
        }
        val isOfferCard = texts.any { it.contains("aceptar", true) || it.contains("accept", true) } &&
            texts.any { it.contains("rechazar", true) || it.contains("decline", true) }

        if (!isOfferCard && isPickupStage && AppPrefs.isPickupRouteAutoEnabled(applicationContext) && (now - lastPickupRouteClickMs) > 4000L) {
            val routeNode = AutoAcceptRejectOptimizer.findNodeByLabels(
                root,
                listOf("direcciones", "directions", "navegar", "navigate", "ir al cliente")
            )
            if (routeNode != null) {
                isActionLocked = true
                lastPickupRouteClickMs = now
                val ok = runGestureWithoutBubbleCollision {
                    AutoAcceptRejectOptimizer.triggerNodeOrGesture(this, routeNode)
                }
                if (ok) {
                    AppPrefs.updateBubbleOffer(
                        hasOffer = active != null,
                        phase = "RUTA_RECOGIDA",
                        merchant = active?.merchant ?: "Recogida en tienda",
                        address = active?.address ?: "Ruta abierta en DoorDash",
                        payout = active?.payout ?: 0.0,
                        miles = active?.miles ?: 0.0,
                        minutes = active?.minutes ?: 0,
                        verdict = "RUTA ACTIVA",
                        statusSummary = "Ruta abierta tras recoger en tienda (DoorDash)",
                        autoExpand = false
                    )
                }
                handler.postDelayed({
                    isActionLocked = false
                    AppPrefs.setBubbleTouchPassthrough(false)
                }, 600L)
                return ok
            }
        }

        return false
    }

    private fun evaluateScreen(root: AccessibilityNodeInfo?) {
        if (root == null) return
        val pkg = try { root.packageName?.toString().orEmpty() } catch (_: Exception) { "" }
        if (pkg != packageName && pkg != "com.doordash.driverapp") return

        val texts = collectTexts(root)
        if (texts.isEmpty()) return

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
            awaitingStoreDirectionsAfterAccept = false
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
            if (AppPrefs.isAutoRejectStep2Enabled(applicationContext)) {
                val now = SystemClock.elapsedRealtime()
                if (now - lastConfirmedRejectMs > 2000L) {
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
                            val record = OrderHistoryRecord(
                                id = System.currentTimeMillis(),
                                timestampMs = System.currentTimeMillis(),
                                merchant = active?.merchant ?: "Tienda",
                                address = active?.address ?: "Dirección no detectada",
                                payout = active?.payout ?: 0.0,
                                miles = active?.miles ?: 0.0,
                                minutes = active?.minutes ?: 0,
                                accepted = false,
                                reason = active?.reason ?: "Rechazada en 2 capas"
                            )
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
                                statusSummary = "Después: Rechazo confirmado (Capa 2)"
                            )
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
            if (tryHandleInAppDoorDashRoutes(root, pkg, texts)) return
            dismissPopupsIfEnabled(root)
            return
        }

        val joined = texts.joinToString(" | ")
        val payoutMatch = Regex("""\$\s*(\d+(?:\.\d+)?)""").find(joined)
        val milesMatch = Regex("""(\d+(?:\.\d+)?)\s*(mi|miles|millas)""", RegexOption.IGNORE_CASE).find(joined)
        val timeMatch = Regex("""(\d+)\s*(min|minutos|minutes)""", RegexOption.IGNORE_CASE).find(joined)

        val payout = payoutMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: return
        val miles = milesMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 1.0
        val minutes = timeMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        val stops = extractStopsCount(joined)

        val (merchant, address) = extractMerchantAndAddress(texts)
        val fingerprint = "$merchant|$payout|$miles|$minutes|$stops"

        if (!AutoAcceptRejectOptimizer.shouldProcessOffer(fingerprint)) return

        val dpm = if (miles > 0.05) payout / miles else payout
        val minPerMile = if (miles > 0.05 && minutes > 0) minutes.toDouble() / miles else 0.0
        val perStop = payout / stops.coerceAtLeast(1)

        val failures = ArrayList<String>()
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

        val highRateOverride = AppPrefs.isHighRateOverrideEnabled(applicationContext) &&
            dpm >= AppPrefs.getHighRateOverrideDpm(applicationContext).toDouble()

        val shouldAccept = failures.isEmpty() || highRateOverride
        val metricsTag = "$${"%.2f".format(dpm)}/mi • ${"%.1f".format(minPerMile)}m/mi"
        val reasonText = when {
            failures.isEmpty() -> "Cumple filtros ($metricsTag)"
            highRateOverride -> "Compensación por $/mi ($metricsTag)"
            else -> "$metricsTag • ${failures.joinToString(" • ")}"
        }

        pendingEval = PendingOfferEval(
            fingerprint = fingerprint,
            merchant = merchant,
            address = address,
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
                val clicked = runGestureWithoutBubbleCollision {
                    AutoAcceptRejectOptimizer.clickAcceptButton(
                        rootInActiveWindow ?: root,
                        this@DashPilotAccessibilityService
                    )
                }
                if (clicked) {
                    awaitingStoreDirectionsAfterAccept = true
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
                        statusSummary = "Después: Aceptada • Esperando ruta en DoorDash"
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
                    address = address,
                    payout = payout,
                    miles = miles,
                    minutes = minutes,
                    verdict = "RECHAZANDO",
                    statusSummary = "Después Capa 1: Esperando confirmación"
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
                address = address,
                payout = payout,
                miles = miles,
                minutes = minutes,
                verdict = if (shouldAccept) "ACEPTAR (SIN AUTO)" else "RECHAZAR (SIN AUTO)",
                statusSummary = "Después: $reasonText"
            )
            AutoAcceptRejectOptimizer.resetOfferCycle()
        }
    }
}
