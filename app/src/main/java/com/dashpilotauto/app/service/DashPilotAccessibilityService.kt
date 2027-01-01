package com.dashpilotauto.app.service

import com.dashpilotauto.app.engine.PhasesIntegrationBridge
import com.dashpilotauto.app.engine.OperationalRecovery2124

import com.dashpilotauto.app.engine.AutoMessageProStage as ProStage
import com.dashpilotauto.app.engine.MessageDispatchEvidence as ProEvidence
import com.dashpilotauto.app.engine.MessageDispatchGuard as ProGuard
import com.dashpilotauto.app.engine.DispatchTransactionKey as ProKey
import com.dashpilotauto.app.engine.DispatchTransactionStatus as ProStatus
import com.dashpilotauto.app.data.AutoMessageProSettings as ProSettings


import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipboardManager
import com.dashpilotauto.app.engine.LabHistoryEvent
import android.content.Context
import android.content.Intent
import android.graphics.Path as AndroidPath
import android.graphics.Rect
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
import com.dashpilotauto.app.util.DashPilotAdvancedStore
import com.dashpilotauto.app.util.DashPilotVoiceCopilot
import com.dashpilotauto.app.voice.VoiceCommandEngine
import java.util.Locale

var lastIndicacionesClick = 0L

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

    // Main host selects the verified adapter or the explicitly enabled simulator.
    private fun isMainHost() = packageName == "com.dashpilotauto.app"
    private fun simulatorHost() = com.dashpilotauto.app.engine.SimulatorExecutionPolicy.hostAllowed(
        packageName, com.dashpilotauto.app.data.RealOperationSettings.state.value.simulatorEnabled
    )
    private fun simulatorForeground(): Boolean =
        com.dashpilotauto.app.engine.SimulatorExecutionPolicy.actionAllowed(
            packageName, rootInActiveWindow?.packageName?.toString(),
            com.dashpilotauto.app.data.RealOperationSettings.state.value.simulatorEnabled
        )
    private var mainSimulatorActive = false

    private val realDeliveryPreview = com.dashpilotauto.app.engine.RealDeliveryPreviewEngine()
    private val realRouteGate = com.dashpilotauto.app.engine.RealRouteStabilityGate()
    private val verifiedRealAdapter by lazy { VerifiedRealActionAdapter(this) }
    private var realOfferSignature = ""
    private var realManualTouchActive = false
    private var realManualTouchStartedAt = -1L
    private val realRouteFailures = linkedMapOf<String, Int>()
    private data class PendingRealRoute(val key: String, val leg: String, val requestedAt: Long,
        val signature: String, val attempts: Int, val identity: String?)
    private var pendingRealRoute: PendingRealRoute? = null
    private var lastCandidateRoute: PendingRealRoute? = null
    private val confirmedCustomerRoutes = linkedSetOf<String>()
    private fun routeSignature(node: AccessibilityNodeInfo, directions: Int): String {
        val rect = android.graphics.Rect()
        node.getBoundsInScreen(rect)
        return "${node.windowId}|${rect.flattenToString()}|$directions"
    }
    private fun realInteractionBusy(now: Long): Boolean {
        val pauseMs = AutoclickVisualAndRouteGuard.config.value.humanTouchPauseMs.coerceIn(1000L, 10000L)
        val humanPaused = AutoclickVisualAndRouteGuard.isPausedByHumanTouch(now) ||
            (lastManualTouchSeenMs > 0L && now - lastManualTouchSeenMs in 0L until pauseMs)
        return (realManualTouchActive && now - realManualTouchStartedAt in 0L..15000L) ||
            humanPaused ||
            isActionLocked || runCatching { VoiceCommandEngine.isListening.value }.getOrDefault(false)
    }

    private var realOfferLastCompleteAt = -1L
    private var realOfferWindowId = -1
    private var realOfferFieldsLog = ""
    private var realOfferFieldsLogAt = -1L
    private var realProbeAt = 0L
    private var realProbeSignature = ""
    @Volatile private var offerBurstUntilMs = 0L

    // Read only on a single worker. The main thread owns every decision and click.
    private val readPool2129 = java.util.concurrent.Executors.newSingleThreadExecutor()
    private var reading2129 = false
    private var reread2129 = false
    private var epoch2129 = 0L
    private var slowLog2129 = -10000L
    private var timingLog2129 = -10000L
    private val scanDiagnostics2129 = com.dashpilotauto.app.engine.RealScanDiagnostics()
    private data class Observation2129(
        val root: AccessibilityNodeInfo,
        val controls: List<com.dashpilotauto.app.engine.SmartChatControl>,
        val visible: List<AccessibilityNodeInfo>,
        val raw: com.dashpilotauto.app.engine.RealScreenProbe,
        val verified: com.dashpilotauto.app.engine.RealScreenProbe,
        val route: AccessibilityNodeInfo?,
        val scope: com.dashpilotauto.app.engine.RealScopedOffer?
    )

    private fun read2129(root: AccessibilityNodeInfo): Observation2129? {
        val queue = java.util.ArrayDeque<AccessibilityNodeInfo>()
        val links = HashMap<AccessibilityNodeInfo, AccessibilityNodeInfo?>()
        val controls = mutableListOf<com.dashpilotauto.app.engine.SmartChatControl>()
        val visible = mutableListOf<AccessibilityNodeInfo>()
        queue.add(root)
        links[root] = null
        while (queue.isNotEmpty()) {
            if (!scanServiceConnected || Thread.currentThread().isInterrupted) return null
            val n = queue.removeFirst()
            if (n.packageName?.toString() != "com.doordash.driverapp" || n.windowId != root.windowId) continue
            val p = links[n]
            if (n.isVisibleToUser) visible.add(n)
            controls.add(com.dashpilotauto.app.engine.SmartChatControl(
                text = n.text?.toString().orEmpty(),
                description = verifiedRealAdapter.observedDescription(n),
                resourceId = n.viewIdResourceName.orEmpty(),
                clickable = realClickable(n) || (p != null && realClickable(p)) || hasRealOfferActionAncestor(n),
                editable = n.isEditable || n.className?.toString()?.contains("EditText") == true,
                enabled = n.isEnabled, visible = n.isVisibleToUser))
            for (i in 0 until n.childCount) {
                val child = n.getChild(i) ?: continue
                if (links.containsKey(child)) continue
                if (links.size >= 1000) return null
                links[child] = n
                queue.add(child)
            }
        }
        if (visible.isEmpty()) return null
        val raw = com.dashpilotauto.app.engine.RealScreenProbeEngine.inspect(controls, true, labImeVisible())
        val target = if (!raw.ambiguous &&
            (raw.directions > 0 || raw.stage in setOf("TO_STORE", "DELIVERY_CONTEXT")))
            findExactDirectionsNodePro(root, "com.doordash.driverapp") else null
        val checked = verifiedRealAdapter.dedupProbe(visible, raw)
            .copy(directions = if (target != null) 1 else 0)
        val scoped = if (checked.stage == "OFFER" && !checked.ambiguous)
            verifiedRealAdapter.scopedOffer(visible, links) else null
        return Observation2129(root, controls, visible, raw, checked, target, scoped)
    }

    private fun observeRealScreen(root: AccessibilityNodeInfo) {
        if (!scanServiceConnected || readPool2129.isShutdown) return
        if (reading2129) { scanDiagnostics2129.count("coalesced"); reread2129 = true; return }
        val started = SystemClock.elapsedRealtime()
        val gap = if (started < offerBurstUntilMs || pendingRealRoute != null ||
            verifiedRealAdapter.chatPending(started)) 190L else 350L
        if (realProbeAt > 0L && started - realProbeAt < gap) {
            scanDiagnostics2129.count("throttled")
            scheduleRealOfferRescan()
            return
        }
        val epoch = epoch2129
        realProbeAt = started
        reading2129 = true
        readPool2129.execute {
            val outcome = runCatching { read2129(root) }
            handler.post {
                reading2129 = false
                val again = reread2129
                reread2129 = false
                if (scanServiceConnected && epoch == epoch2129) {
                    runCatching {
                        val frame = outcome.getOrThrow()
                        val active = rootInActiveWindow
                        val elapsed = SystemClock.elapsedRealtime() - started
                        if (frame == null || elapsed !in 0L..1500L) {
                            if (frame == null) scanDiagnostics2129.count("nullTree")
                            if (elapsed !in 0L..1500L) scanDiagnostics2129.count("slow")
                            if (started - slowLog2129 >= 5000L) {
                                slowLog2129 = started
                                com.dashpilotauto.app.data.RealDiagnosticJournal.record(applicationContext,
                                    "REAL_SCAN_SKIPPED ms=$elapsed missing=${frame == null}")
                            }
                        } else if (!(active?.packageName?.toString() == "com.doordash.driverapp" &&
                            active != null && active.windowId == root.windowId && !mainSimulatorActive)) {
                            scanDiagnostics2129.count("window")
                        } else if (frame.verified.imeVisible != labImeVisible()) {
                            scanDiagnostics2129.count("ime")
                        } else if (!com.dashpilotauto.app.billing.LicenseManager.isFeatureAllowed(com.dashpilotauto.app.billing.LicenseTier.PRO)) {
                            scanDiagnostics2129.count("license")
                        } else {
                            apply2129(frame, elapsed)
                        }
                    }.onFailure {
                        scanDiagnostics2129.count("error")
                        verifiedRealAdapter.interrupt()
                        android.util.Log.w("DashPilotRealPRO", "READ_ERROR " + it.javaClass.simpleName)
                    }
                }
                else scanDiagnostics2129.count(if (!scanServiceConnected) "disconnected" else "epoch")
                if (again && scanServiceConnected) scheduleRealOfferRescan()
                runCatching {
                    scanDiagnostics2129.report(SystemClock.elapsedRealtime())?.let {
                        com.dashpilotauto.app.data.RealDiagnosticJournal.record(applicationContext, it + " " +
                            com.dashpilotauto.app.engine.RealActionDiagnostics.drain())
                    }
                }
            }
        }
    }

    private fun apply2129(frame: Observation2129, readMs: Long) {
        val now = SystemClock.elapsedRealtime()
        val root = frame.root
        val nodes = frame.controls
        val routeTarget = frame.route
        val rawReport = frame.raw
        val report = frame.verified
        val visibleTexts = nodes.filter { it.visible && !it.editable }
            .flatMap { listOf(it.text, it.description) }
        val realIdentity = verifiedRealAdapter.identityFor(visibleTexts, report.stage, now)
        val rawRules = ProSettings.readAll(applicationContext)
        val rules = rawRules.mapValues { (stage, rule) ->
            val classicOn = when (stage) {
                ProStage.ARRIVAL -> AppPrefs.isMsgArriveStoreEnabled(applicationContext)
                ProStage.PICKUP, ProStage.ROUTE -> AppPrefs.isMsgAfterConfirmEnabled(applicationContext)
                ProStage.COMPLETED -> AppPrefs.isMsgBeforeDeliveryEnabled(applicationContext)
                else -> false
            }
            if (classicOn && !rule.enabled) rule.copy(enabled = true, delaySeconds = when (stage) {
                ProStage.ARRIVAL -> AppPrefs.getMsgArriveStoreDelay(applicationContext)
                ProStage.PICKUP, ProStage.ROUTE -> AppPrefs.getMsgAfterConfirmDelay(applicationContext)
                ProStage.COMPLETED -> AppPrefs.getMsgBeforeDeliveryDelay(applicationContext)
                else -> rule.delaySeconds
            }.coerceIn(0, 15)) else rule
        }
        val templates = rules.mapNotNull { (stage, rule) ->
            val body = AppPrefs.messageTemplates.value.firstOrNull {
                it.id == rule.templateId && it.enabled
            }?.body
            if (body == null) null else stage to body
        }.toMap()
        val preview = realDeliveryPreview.observe(
            report, nodes, rules, templates,
            AppPrefs.isAutoMessagesMasterEnabled(applicationContext),
            AppPrefs.isMsgAutoPressSendEnabled(applicationContext),
            AppPrefs.isStoreDirectionsAutoEnabled(applicationContext),
            AppPrefs.isPickupRouteAutoEnabled(applicationContext),
            ProSettings.waitMinutes(applicationContext), now, realIdentity,
            OperationalRecovery2124.identityKey(realIdentity)?.let { it in confirmedCustomerRoutes } == true
        )
        val config = com.dashpilotauto.app.data.RealOperationSettings.state.value
        AppPrefs.consumeManualOffer()?.let(verifiedRealAdapter::requestManualDecision)
        val texts = nodes.filter { it.visible && !it.editable }
            .flatMap { listOf(it.text, it.description) }
        com.dashpilotauto.app.engine.AutoclickPowerEngines.processRealScreenAuxiliaries(
            this, root, texts, false // Only observe auxiliary radar; no competing popup, resume or survey clicks.
        )
        var reviewStatus = "Sin oferta observada"
        val rejectWasPending = verifiedRealAdapter.rejectionPending(now) ||
            AppPrefs.bubbleState.value.verdict == "RECHAZO_REAL_PENDIENTE"
        val offerScreen = report.stage == "OFFER" && report.completeTree && !report.ambiguous &&
            report.chat.inputCount == 0 && !report.imeVisible
        val displayProbe = if (offerScreen)
            com.dashpilotauto.app.engine.RealOfferReadOnlyEngine.inspect(texts) else null
        if (rejectWasPending) reviewStatus = "Rechazo pendiente de confirmación"
        val blocked2129 = (config.offersAllowed || config.messagesAllowed || config.routeAllowed) &&
            (offerScreen || report.directions > 0 || report.chat.inputCount > 0 || report.chat.entryCount > 0) &&
            !verifiedRealAdapter.allowedWindow(root)
        val observationOnly = !(config.offersAllowed || config.messagesAllowed || config.routeAllowed)
        val observationOk = runCatching {
            verifiedRealAdapter.setObservationOnly(observationOnly)
            verifiedRealAdapter.observeManualDecision(root, frame.visible, report, frame.scope)
        }.onFailure {
            verifiedRealAdapter.interrupt()
            com.dashpilotauto.app.data.RealDiagnosticJournal.record(applicationContext,
                "OBSERVATION_ERROR " + it.javaClass.simpleName)
        }.isSuccess
        val actionResult = if (!observationOk || blocked2129) {
            realRouteGate.interrupt()
            VerifiedRealActionAdapter.Result(busy = true, offer = "Ventana no activa o pantalla bloqueada",
                message = "Esperando ventana activa de DoorDash")
        } else if (realInteractionBusy(now)) {
            scanDiagnostics2129.count("userPause")
            scheduleRealOfferRescan()
            AutoclickVisualAndRouteGuard.publishStep(AutomationLiveStep.PAUSED_BY_HUMAN_TOUCH, "Pausa temporal; se revalidará la pantalla")
            VerifiedRealActionAdapter.Result(busy = true, offer = "Pausa breve por toque manual: reintentando...")
        } else if (config.offersAllowed || config.messagesAllowed || config.routeAllowed) {
            runCatching { verifiedRealAdapter.tick(root, preview, report.imeVisible, frame.visible, report, frame.scope) }
                .getOrElse {
                    verifiedRealAdapter.interrupt()
                    com.dashpilotauto.app.data.RealDiagnosticJournal.record(applicationContext,
                        "ADAPTER_ERROR " + it.javaClass.simpleName)
                    VerifiedRealActionAdapter.Result(busy = true, offer = "Acción no verificada", message = "Acción no verificada")
                }
        } else {
            VerifiedRealActionAdapter.Result()
        }
        if (actionResult.offer.isNotBlank()) reviewStatus = actionResult.offer
        val fallbackScope = if (offerScreen && actionResult.metricProbe == null)
            frame.scope else null
        if (!rejectWasPending && offerScreen && !verifiedRealAdapter.acceptancePending(now) && !verifiedRealAdapter.rejectionPending(now) && !actionResult.offer.startsWith("Solicitud")) {
            val observed = actionResult.metricProbe ?: fallbackScope?.probe ?: displayProbe
            val metrics = observed?.metrics
            if (realOfferSignature.isBlank() || metrics == null) {
                offerBurstUntilMs = now + 4000L
            }
            if (metrics != null) {
                val review = com.dashpilotauto.app.engine.RealBasicOfferReviewEngine.review(
                    metrics, AppPrefs.realBasicFilterSnapshot(applicationContext))
                if (actionResult.offer.isBlank()) reviewStatus = review.summary
                val fingerprint = metrics.toString() + "|" + review.toString() + "|" + config.offersAllowed
                val currentBubble = AppPrefs.bubbleState.value
                val expand = realOfferSignature.isBlank() &&
                    AppPrefs.isBubbleAutoExpandOnOfferEnabled(applicationContext)
                val parsedDisplay = com.dashpilotauto.app.engine.DoorDashParser.parseOffer(
                    com.dashpilotauto.app.engine.RealOfferReadOnlyEngine.offerLines(actionResult.metricProbe?.let {
                        fallbackScope?.lines ?: texts
                    } ?: fallbackScope?.lines ?: texts))
                val realMerchant = parsedDisplay?.merchantName?.takeIf { it.isNotBlank() } ?: "Oferta DoorDash"
                val realAddress = parsedDisplay?.addressLine.orEmpty()
                if (realOfferSignature != fingerprint || !currentBubble.hasOffer ||
                    currentBubble.statusSummary != reviewStatus || currentBubble.payout != metrics.payout ||
                    currentBubble.miles != metrics.miles || currentBubble.minutes != metrics.minutes ||
                    currentBubble.merchant != realMerchant) {
                    AppPrefs.updateBubbleOffer(true, "ANTES", realMerchant, realAddress,
                        metrics.payout, metrics.miles, metrics.minutes,
                        if (config.offersAllowed) "ANALISIS_REAL_OPERATIVO" else "ANALISIS_REAL",
                        reviewStatus, autoExpand = if (expand) true else null)
                }
                realOfferSignature = fingerprint
                realOfferLastCompleteAt = now
                realOfferWindowId = root.windowId
                // Real voice is owned by VerifiedRealActionAdapter, before its decision timer.
            } else {
                val joinedMiss = texts.joinToString(" ")
                val missReason = when {
                    extractOfferPayout(texts) == null -> "missing_payout"
                    !com.dashpilotauto.app.billing.RemoteOcrRulesManager.milesRegex(applicationContext).containsMatchIn(joinedMiss) -> "missing_miles"
                    !com.dashpilotauto.app.billing.RemoteOcrRulesManager.minutesRegex(applicationContext).containsMatchIn(joinedMiss) -> "missing_minutes"
                    else -> "metrics_null"
                }
                com.dashpilotauto.app.billing.RemoteOcrRulesManager.reportOcrMiss(
                    context = applicationContext,
                    appPkg = root.packageName?.toString().orEmpty().ifBlank { "unknown" },
                    screenType = report.stage.ifBlank { "OFFER" },
                    reason = missReason,
                    tokenCount = texts.size
                )
                if (actionResult.offer.isBlank()) reviewStatus = "Datos insuficientes"
                // Presentation only: never feed this last reading into the action engine.
                val previous = AppPrefs.bubbleState.value
                val hold = realOfferSignature.isNotBlank() && previous.hasOffer &&
                    com.dashpilotauto.app.engine.RealOfferDisplayPolicy.mayHold(
                        observed, realOfferWindowId == root.windowId, realOfferLastCompleteAt, now)
                if (hold) {
                    val status = "Última lectura; actualizando (sin acción)"
                    if (previous.statusSummary != status)
                        AppPrefs.updateBubbleOffer(true, "ANTES", previous.merchant, previous.address,
                            previous.payout, previous.miles, previous.minutes, previous.verdict,
                            status, autoExpand = null)
                } else {
                    realOfferSignature = ""
                    realOfferLastCompleteAt = -1L
                    if (previous.hasOffer && previous.phase == "ANTES") AppPrefs.clearBubbleOffer()
                }
            }
        } else if (!rejectWasPending && !verifiedRealAdapter.acceptancePending(now) && realOfferSignature.isNotBlank() && !offerScreen) {
            realOfferSignature = ""
            realOfferLastCompleteAt = -1L
            val existing = AppPrefs.bubbleState.value
            if (!existing.phase.startsWith("DESPUES") && !existing.phase.startsWith("INDICACIONES_"))
                AppPrefs.clearBubbleOffer()
        }
        if (offerScreen) {
            val metricDiagnostic = actionResult.metricProbe ?: fallbackScope?.probe ?: displayProbe
            val fieldsLog = "OFFER_FIELDS " + (metricDiagnostic?.summary ?: "unavailable") +
                " source=" + (if (actionResult.metricProbe != null) "adapter" else "screen") +
                " scope=" + actionResult.metricScope.ifBlank { fallbackScope?.source ?: "WINDOW" } +
                " screenFields=" + (displayProbe?.summary ?: "unavailable") +
                " bubble=" + AppPrefs.bubbleState.value.hasOffer
            if (fieldsLog != realOfferFieldsLog || now - realOfferFieldsLogAt >= 4000L) {
                realOfferFieldsLog = fieldsLog
                realOfferFieldsLogAt = now
                com.dashpilotauto.app.data.RealDiagnosticJournal.record(applicationContext, fieldsLog)
            }
            // Short polling only while an offer is visible, never a cached click.
            if (actionResult.offer.startsWith("Oferta verificada: esperando") ||
                actionResult.offer == "Oferta incompleta: sin acción")
                scheduleRealOfferRescan()
        }
        if (verifiedRealAdapter.rejectionPending(now) || verifiedRealAdapter.acceptancePending(now) ||
            verifiedRealAdapter.chatPending(now) || verifiedRealAdapter.manualDecisionPending(now))
            scheduleRealOfferRescan()
        if (verifiedRealAdapter.rejectionPending(now)) {
            AppPrefs.updateRealRejectBubbleStatus(reviewStatus,
                System.currentTimeMillis() + verifiedRealAdapter.rejectionRemaining(now))
        } else if (rejectWasPending) {
            realOfferSignature = ""
            val previous = AppPrefs.bubbleState.value
            if (previous.verdict == "RECHAZO_REAL_PENDIENTE" && previous.hasOffer)
                AppPrefs.updateBubbleOffer(true, "DESPUES_PENDIENTE", previous.merchant, previous.address,
                    previous.payout, previous.miles, previous.minutes, "DECISION_NO_VERIFICADA", reviewStatus, autoExpand = null)
        }
        run {
            com.dashpilotauto.app.data.SmartChatProRuntime.publish(
                stage = report.stage, chatState = report.chat.state.name,
                identityState = preview.identity, activeSessions = preview.sessions,
                entryCount = report.chat.entryCount, inputCount = report.chat.inputCount,
                sendCount = report.chat.sendCount, enabledSendCount = report.chat.enabledSendCount,
                ambiguousStage = report.ambiguous, configuredStageCount = rules.values.count { it.enabled },
                candidateStage = preview.candidate?.label.orEmpty(),
                dispatchDelaySeconds = preview.candidate?.let { rules[it]?.delaySeconds } ?: 0,
                dispatchReason = actionResult.message.ifBlank { preview.reason }
            )
        }
        val plan = if (report.directions in 1..2 && report.completeTree && !report.ambiguous &&
            report.chat.inputCount == 0 && report.chat.sendCount == 0 && !report.imeVisible &&
            !OperationalRecovery2124.blocksDirections(report.stage, texts))
            com.dashpilotauto.app.engine.RouteLaunchProEngine.createRealDoorDashPlan(report.stage, texts)
                ?.takeIf { if (it.leg.name == "TO_STORE") AppPrefs.isStoreDirectionsAutoEnabled(applicationContext)
                    else AppPrefs.isPickupRouteAutoEnabled(applicationContext) }
            else null
        val eligible = config.routeAllowed && AppPrefs.isMasterAppActive(applicationContext) &&
            !AppPrefs.isBotPaused(applicationContext) && !realInteractionBusy(now) &&
            !DashPilotVoiceCopilot.isSpeaking && !actionResult.busy &&
            !verifiedRealAdapter.decisionInProgress(now) && plan != null
        val delayMs = if (AppPrefs.isRouteDelayEnabled(applicationContext))
            AppPrefs.getRouteDelaySeconds(applicationContext).coerceIn(0, 15) * 1000L else 0L
        val scope = verifiedRealAdapter.routeScope()
        val identityKey = OperationalRecovery2124.identityKey(realIdentity)
        val routeKey = plan?.let {
            if (scope != null || com.dashpilotauto.app.engine.RealActionEvidence.chatOrderIds(texts).size == 1)
                com.dashpilotauto.app.engine.RealRouteReservationPolicy.key(it.destinationKey, scope, texts)
            else it.destinationKey
        }
        val sig = routeTarget?.let { routeSignature(it, report.directions) }.orEmpty()
        val prior = pendingRealRoute
        val navigation = report.stage == "NAVIGATION" && report.completeTree && !report.ambiguous
        var routeStatus = when {
            !config.routeAllowed -> "Indicaciones no armadas"
            navigation -> "Navegación observada"
            report.chat.inputCount > 0 -> "Ruta en espera durante el chat"
            plan == null && report.directions == 1 && report.stage == "UNKNOWN" -> "Indicaciones visibles, falta verificar etapa y destino"
            plan == null -> "Pantalla o configuración no válida para ruta"
            !eligible -> "Ruta pausada por estado operativo"
            routeKey == null -> "Ruta sin destino verificado"
            else -> "Ruta verificada; esperando retraso"
        }
        if (!config.routeAllowed || !AppPrefs.isMasterAppActive(applicationContext) ||
            AppPrefs.isBotPaused(applicationContext)) {
            pendingRealRoute = null
            lastCandidateRoute = null
        } else if (navigation) {
            val confirmed = (prior ?: lastCandidateRoute)?.takeIf { now - it.requestedAt in 0L..12000L }
            if (confirmed != null) {
                if (confirmed.leg == "TO_CUSTOMER") confirmed.identity?.let { confirmedCustomerRoutes.add(it) }
                if (confirmedCustomerRoutes.size > 128) confirmedCustomerRoutes.remove(confirmedCustomerRoutes.first())
                AutoclickVisualAndRouteGuard.markRouteStarted(confirmed.key, confirmed.leg, "nav")
                if (prior != null) {
                    com.dashpilotauto.app.data.RealOperationSettings.record(applicationContext, confirmed.leg, "NAVIGATION_VISIBLE")
                    com.dashpilotauto.app.engine.DriverGamificationEngine.recordAutoRouteClicked(applicationContext)
                } else {
                    // A manually launched route also suppresses automatic reopening.
                    com.dashpilotauto.app.data.RealOperationSettings.reserveRoute(applicationContext, confirmed.key, System.currentTimeMillis())
                }
                com.dashpilotauto.app.data.RealDiagnosticJournal.record(applicationContext, "ROUTE leg=${confirmed.leg} result=NAVIGATION_VISIBLE")
                pendingRealRoute = null
                lastCandidateRoute = null
            }
        } else if (prior != null && (report.stage == "OFFER" || report.stage == "DELIVERED" ||
                now - prior.requestedAt !in 0L..12000L)) {
            com.dashpilotauto.app.data.RealOperationSettings.record(applicationContext, prior.leg, "NOT_VERIFIED")
            com.dashpilotauto.app.data.RealDiagnosticJournal.record(applicationContext,
                "ROUTE leg=${prior.leg} result=NOT_VERIFIED")
            pendingRealRoute = null
            lastCandidateRoute = null
            routeStatus = "Ruta no confirmada; sin repetir a ciegas"
        }
        if (plan != null && routeKey != null && sig.isNotBlank() && config.routeAllowed) {
            lastCandidateRoute = PendingRealRoute(routeKey, plan.leg.name, now, sig, 0, identityKey)
        }
        val pending = pendingRealRoute
        val followup = pending != null && pending.key == routeKey &&
            OperationalRecovery2124.mayRepeatDirections(pending.signature, sig, pending.attempts, now - pending.requestedAt)
        val stable = realRouteGate.observe(routeKey?.let { "${root.windowId}|$it|$sig" },
            eligible && (pending == null || followup), delayMs, now)
        if ((eligible && !stable && (pending == null || followup)) || pending != null ||
            actionResult.message.startsWith("Retraso")) scheduleRealOfferRescan()
        if (pending != null) routeStatus = "Indicaciones solicitadas; verificando navegación"
        if (stable && plan != null && routeKey != null && (pending == null || followup) &&
            !AutoclickVisualAndRouteGuard.hasRouteAlreadyStarted(routeKey, plan.leg.name, "nav") &&
            (realRouteFailures[routeKey] ?: 0) < 2) {
            val active = rootInActiveWindow
            val freshTexts = active?.takeIf { it.packageName?.toString() == "com.doordash.driverapp" &&
                it.windowId == root.windowId }?.let { collectVisibleRealTexts(it) }
            val freshStage = freshTexts?.let {
                com.dashpilotauto.app.engine.DeliveryStageDetectionEngine.detect(it, true)
            }
            val freshPlan = if (freshTexts != null && freshStage != null && !freshStage.ambiguous &&
                    !OperationalRecovery2124.blocksDirections(freshStage.stage.name, freshTexts))
                com.dashpilotauto.app.engine.RouteLaunchProEngine.createRealDoorDashPlan(freshStage.stage.name, freshTexts)
                else null
            val freshKey = if (freshTexts != null && freshPlan == plan) {
                if (scope != null || com.dashpilotauto.app.engine.RealActionEvidence.chatOrderIds(freshTexts).size == 1)
                    com.dashpilotauto.app.engine.RealRouteReservationPolicy.key(plan.destinationKey, scope, freshTexts)
                else plan.destinationKey
            } else null
            val target = if (freshKey == routeKey && active != null)
                findExactDirectionsNodePro(active, "com.doordash.driverapp") else null
            if (target != null && target.refresh() && target.isVisibleToUser && target.isEnabled && realClickable(target) &&
                verifiedRealAdapter.allowedWindow(active ?: return) && verifiedRealAdapter.consistentTarget(target) &&
                routeSignature(target, report.directions) == sig &&
                !labImeVisible() && !realInteractionBusy(SystemClock.elapsedRealtime()) && !DashPilotVoiceCopilot.isSpeaking &&
                com.dashpilotauto.app.data.RealOperationSettings.state.value.routeAllowed &&
                AppPrefs.isMasterAppActive(applicationContext) && !AppPrefs.isBotPaused(applicationContext) &&
                (if (plan.leg.name == "TO_STORE") AppPrefs.isStoreDirectionsAutoEnabled(applicationContext)
                 else AppPrefs.isPickupRouteAutoEnabled(applicationContext))) {
                val reservedAt = System.currentTimeMillis()
                if (followup || com.dashpilotauto.app.data.RealOperationSettings.reserveRoute(applicationContext, routeKey, reservedAt)) {
                    val leg = plan.leg.name
                    if (!followup) com.dashpilotauto.app.data.RealOperationSettings.record(applicationContext, leg, "RESERVED")
                    val rect = android.graphics.Rect()
                    target.getBoundsInScreen(rect)
                    AutoclickVisualAndRouteGuard.markAutomaticClick()
                    val outcome = try {
                        if (target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) "CLICK_REQUESTED" else "CLICK_NOT_ACCEPTED"
                    } catch (_: Exception) { "UNCERTAIN" }
                    com.dashpilotauto.app.data.RealOperationSettings.record(applicationContext, leg, outcome)
                    com.dashpilotauto.app.data.RealDiagnosticJournal.record(applicationContext, "ROUTE leg=$leg result=$outcome layer=${if (followup) 2 else 1}")
                    if (outcome == "CLICK_REQUESTED") {
                        pendingRealRoute = PendingRealRoute(routeKey, leg,
                            if (followup) pending!!.requestedAt else now, sig, if (followup) 2 else 1, identityKey)
                        if (!rect.isEmpty) AutoclickVisualAndRouteGuard.showTapIndicator(applicationContext,
                            rect.exactCenterX(), rect.exactCenterY(), TapActionType.ROUTE,
                            if (leg == "TO_STORE") "INDICACIONES TIENDA" else "INDICACIONES CLIENTE")
                        AutoclickVisualAndRouteGuard.publishStep(
                            if (leg == "TO_STORE") AutomationLiveStep.STARTING_STORE_ROUTE else AutomationLiveStep.STARTING_CUSTOMER_ROUTE,
                            "Indicaciones solicitadas · verificando inicio")
                        scheduleRealOfferRescan()
                    } else if (outcome == "CLICK_NOT_ACCEPTED" && !followup) {
                        realRouteFailures[routeKey] = (realRouteFailures[routeKey] ?: 0) + 1
                        if (realRouteFailures.size > 128) realRouteFailures.remove(realRouteFailures.keys.first())
                        if ((realRouteFailures[routeKey] ?: 0) < 2) {
                            com.dashpilotauto.app.data.RealOperationSettings.releaseRejectedRoute(applicationContext, routeKey, reservedAt)
                            scheduleRealOfferRescan()
                        }
                    } else if (followup && pending != null) {
                        pendingRealRoute = pending.copy(attempts = 2)
                    }
                    routeStatus = "Ruta $leg: $outcome"
                    realRouteGate.interrupt()
                } else routeStatus = "Ruta ya reservada; no repetir"
            } else routeStatus = "Destino o botón de Indicaciones cambió"
        }
        if (!realInteractionBusy(now) && !offerScreen && pendingRealRoute == null &&
            !verifiedRealAdapter.decisionInProgress(now) && !verifiedRealAdapter.chatPending(now) &&
            !actionResult.busy) {
            AutoclickVisualAndRouteGuard.publishStep(AutomationLiveStep.IDLE)
        }
        com.dashpilotauto.app.data.RealWorkRuntime.publish(
            com.dashpilotauto.app.data.RealWorkSnapshot(
                stage = report.stage, treeComplete = report.completeTree,
                ambiguous = report.ambiguous, chatEntryCount = report.chat.entryCount,
                directionsCount = report.directions, offerStatus = reviewStatus,
                routeStatus = routeStatus,
                messageStatus = actionResult.message.ifBlank { preview.reason },
                observedAtMs = now
            )
        )
        if (verifiedRealAdapter.chatPending(now) && actionResult.busy) scanDiagnostics2129.count("busyWithPendingChat")
        val workMs = SystemClock.elapsedRealtime() - now
        scanDiagnostics2129.timing(readMs, workMs)
        if ((readMs > 450L || workMs > 150L) && now - timingLog2129 >= 5000L) {
            timingLog2129 = now
            com.dashpilotauto.app.data.RealDiagnosticJournal.record(applicationContext,
                "REAL_TIMING stage=${report.stage} readMs=$readMs mainMs=$workMs nodes=${nodes.size}")
        }
        val signature = report.toString() + " " + preview.toString() +
            " routeArmed=" + config.routeAllowed + " offer=" + actionResult.offer + " message=" + actionResult.message
        if (signature != realProbeSignature) realProbeSignature = signature
        val cueLines = texts.flatMap { listOf(it) + it.lines() }
            .map { com.dashpilotauto.app.engine.RouteLaunchProEngine.normalize(it) }
        fun cue(vararg keys: String) = cueLines.any { line ->
            keys.any { line == it || line.startsWith("$it ") }
        }
        val cues = listOf(
            "pickupHeader" to cue("recoger desde", "recoger en", "pick up from", "pickup from"),
            "arrivalButton" to cue("llegue a la tienda", "llegue al restaurante", "arrived at store"),
            "orderHeader" to cue("orden para", "pedido para", "order for"),
            "pickupAction" to cue("comenzar retiro", "start pickup", "escanear recibo", "scan receipt", "confirmar recogida", "confirm pickup"),
            "deliveryHeader" to cue("entregar a", "entrega para", "entrega a", "deliver to"),
            "continue" to cue("continuar", "continue"),
            "navExit" to cue("salir", "exit")
        ).filter { it.second }.joinToString(",") { it.first }
        com.dashpilotauto.app.data.RealDiagnosticJournal.record(applicationContext,
            "SCAN stage=${report.stage} complete=${report.completeTree} ambiguous=${report.ambiguous}" +
                " ime=${report.imeVisible} entry=${report.chat.entryCount} input=${report.chat.inputCount}" +
                " send=${report.chat.sendCount} directionsRaw=${rawReport.directions} directionsUnique=${report.directions}" +
                " engine=2129R3R3 readMs=$readMs mainMs=$workMs nodes=${nodes.size} activeBlocked=$blocked2129 unlabeled=${report.unlabeledButtons} sendEnabled=${report.chat.enabledSendCount}" +
                " cues=$cues roles=${report.roleTokens.joinToString(",")} identity=${preview.identity} candidate=${preview.candidate?.name ?: "NONE"} delayReady=${preview.delayReady}" +
                " offers=${config.offersAllowed} messages=${config.messagesAllowed} route=${config.routeAllowed}" +
                " routeReady=${preview.routeReady} routePlan=${plan != null} eligible=$eligible stable=$stable" +
                " routeStatus=$routeStatus offerStatus=$reviewStatus messageStatus=${actionResult.message.ifBlank { preview.reason }}")

    }

    private val handler = Handler(Looper.getMainLooper())
    @Volatile private var scanServiceConnected = false
    private var realRescanQueued = false
    private val realOfferRescan = Runnable {
        realRescanQueued = false
        if (scanServiceConnected) runCatching {
            val active = rootInActiveWindow
            if (active?.packageName?.toString() == "com.doordash.driverapp")
                evaluateScreen(active)
        }.onFailure {
            android.util.Log.w("DashPilotRealPRO", "REAL_2126 RESCAN_ERROR " + it.javaClass.simpleName)
        }
    }
    private fun scheduleRealOfferRescan() {
        if (!scanServiceConnected || realRescanQueued) return
        realRescanQueued = true
        if (!handler.postDelayed(realOfferRescan, 215L)) realRescanQueued = false
    }

    private var lastRealSkipAt = -1L
    private var lastRealForeground: Boolean? = null
    private var scanIntervalChecked = -1L
    private var cachedScanInterval = 850L


    @Volatile private var isActionLocked = false
    @Volatile private var pendingEval: PendingOfferEval? = null
    @Volatile private var awaitingStoreRouteAfterAccept = false
    @Volatile private var awaitingDeliveryRouteAfterPickup = false
    @Volatile private var lastConfirmedRejectMs: Long = 0L
    @Volatile private var lastStoreRouteClickMs: Long = 0L
    @Volatile private var lastPickupRouteClickMs: Long = 0L
    @Volatile private var lastManualScanSeen: Long = 0L
    @Volatile private var lastSeenPackage: String = ""
    @Volatile private var lastManualTouchSeenMs: Long = 0L

    @Volatile private var sentArriveStoreMsg = false
    @Volatile private var sentAfterConfirmMsg = false
    @Volatile private var sentBeforeDeliveryMsg = false
    @Volatile private var lastMessageDispatchMs: Long = 0L
    @Volatile private var currentOrderSessionKey: String = ""
    @Volatile private var sentStagesForOrder: MutableSet<String> = mutableSetOf()
    @Volatile private var lastSentStageName: String = "NINGUNA"
    @Volatile private var currentDeliveryStageName: String = "ESPERA"
    @Volatile private var storeArrivalStartedMs: Long = 0L
    @Volatile private var sentStoreWaitAlertForSession: Boolean = false
    @Volatile private var lastDoorDashForegroundMs: Long = 0L
    @Volatile private var lastSpecialAlertSignature: String = ""
    @Volatile private var autoClickedDirectionsForOrder: Boolean = false
    @Volatile private var lastDirectionsClickMs: Long = 0L
    @Volatile private var queuedStageToSend: MessageStage? = null
    @Volatile private var lastDetectedArPercent: Int? = null
    @Volatile private var lastDetectedArMs: Long = 0L

    // Control estricto de una sola lectura por oferta antes del autoclick
    @Volatile private var speechHoldUntilMs: Long = 0L
    @Volatile private var speechHoldOfferKey: String = ""
    @Volatile private var voiceReadStartedFingerprint: String = ""
    @Volatile private var voiceReadCompletedFingerprint: String = ""
    @Volatile private var pendingDecisionFingerprint: String = ""

    private fun isVoiceOrChatBusy(nowElapsedMs: Long = SystemClock.elapsedRealtime()): Boolean {
        val voiceListening = runCatching { VoiceCommandEngine.isListening.value }.getOrDefault(false)
        val recentChatDispatch = (nowElapsedMs - lastMessageDispatchMs) < 1200L
        return voiceListening || recentChatDispatch || DashPilotVoiceCopilot.isSpeaking
    }

    private fun estimateSpeechHoldMs(text: String): Long {
        val words = text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }.size
        return (words * 320L + 900L).coerceIn(2200L, 6000L)
    }

    private fun scheduleVoiceFollowUpScan(delayMs: Long = 250L) {
        if (!scanServiceConnected) return
        handler.removeCallbacks(scanRunnable)
        handler.postDelayed(scanRunnable, delayMs.coerceIn(100L, 1200L))
    }

    private fun shouldWaitForOfferVoiceRead(
        fingerprint: String,
        merchant: String,
        payout: Double,
        miles: Double,
        minutes: Int,
        dpm: Double
    ): Boolean {
        val voiceEnabled = AppPrefs.isAutoReadVoiceEnabled(applicationContext) &&
                !AppPrefs.bubbleSilentAllFlow.value
        if (!voiceEnabled) {
            speechHoldUntilMs = 0L
            speechHoldOfferKey = ""
            voiceReadStartedFingerprint = ""
            voiceReadCompletedFingerprint = ""
            return false
        }

        if (voiceReadCompletedFingerprint == fingerprint && !DashPilotVoiceCopilot.isSpeaking) {
            return false
        }

        val now = SystemClock.elapsedRealtime()

        if (voiceReadStartedFingerprint == fingerprint) {
            if (DashPilotVoiceCopilot.isSpeaking) {
                return true
            }
            if (now >= speechHoldUntilMs) {
                voiceReadCompletedFingerprint = fingerprint
                speechHoldUntilMs = 0L
                return false
            }
            return true
        }

        val storeLbl = merchant.ifBlank { AppPrefs.activeStoreName.value.ifBlank { "comercio" } }
        val speechText = if (dpm > 0.0) {
            String.format(
                Locale("es", "US"),
                "Oferta de %.2f dólares, %.1f millas, %d minutos, %.2f por milla en %s.",
                payout, miles, minutes, dpm, storeLbl
            )
        } else {
            String.format(
                Locale("es", "US"),
                "Oferta de %.2f dólares, %.1f millas, %d minutos en %s.",
                payout, miles, minutes, storeLbl
            )
        }

        val holdMs = estimateSpeechHoldMs(speechText)
        voiceReadStartedFingerprint = fingerprint
        speechHoldOfferKey = fingerprint
        speechHoldUntilMs = now + holdMs
        AppPrefs.startPendingActionCountdown(
            label = "Leyendo orden",
            durationMs = holdMs,
            isAccept = pendingEval?.shouldAccept != false,
            isVoiceReading = true
        )
        DashPilotVoiceCopilot.speak(applicationContext, speechText, force = true) {
            if (voiceReadStartedFingerprint == fingerprint) {
                voiceReadCompletedFingerprint = fingerprint
                speechHoldUntilMs = 0L
                AppPrefs.clearPendingActionCountdown()
                scheduleVoiceFollowUpScan(120L)
            }
        }
        scheduleVoiceFollowUpScan(holdMs + 200L)
        return true
    }

    private fun resetVoiceReadState() {
        speechHoldUntilMs = 0L
        speechHoldOfferKey = ""
        voiceReadStartedFingerprint = ""
        voiceReadCompletedFingerprint = ""
        pendingDecisionFingerprint = ""
        AppPrefs.clearPendingActionCountdown()
        DashPilotVoiceCopilot.stopSpeaking()
    }

    private fun collectVisibleRealTexts(root: AccessibilityNodeInfo): List<String>? {
        if (root.packageName?.toString() != "com.doordash.driverapp") return null
        val texts = mutableListOf<String>()
        val windowId = root.windowId
        val complete = com.dashpilotauto.app.engine.ScopedNodeTraversal.walk(
            root, limit = 1000,
            release = { node -> runCatching { node.recycle() }; Unit }
        ) { node, enqueue ->
            if (node.packageName?.toString() == "com.doordash.driverapp" && node.windowId == windowId) {
                if (node.isVisibleToUser && !node.isEditable) {
                    texts.add(node.text?.toString().orEmpty())
                    texts.add(verifiedRealAdapter.observedDescription(node))
                }
                for (i in 0 until node.childCount) node.getChild(i)?.let(enqueue)
            }
        }
        return if (complete) texts else null
    }

    private val scanRunnable = object : Runnable {
        override fun run() {
            if (!scanServiceConnected) return
            val manualTrigger = AppPrefs.manualScanTrigger.value
            if (manualTrigger != lastManualScanSeen) {
                lastManualScanSeen = manualTrigger
                AutoAcceptRejectOptimizer.resetOfferCycle()
                resetVoiceReadState()
            }
            val now = SystemClock.elapsedRealtime()
            val currentRoot = runCatching { rootInActiveWindow }.getOrNull()
            if (isMainHost()) {
                val foreground = currentRoot?.packageName?.toString() == "com.doordash.driverapp"
                if (foreground != lastRealForeground) {
                    lastRealForeground = foreground
                    com.dashpilotauto.app.data.RealDiagnosticJournal.record(applicationContext,
                        "FOREGROUND_REAL=$foreground")
                }
            }
            val realRoot = if (isMainHost()) currentRoot else null
            if (realRoot?.packageName?.toString() == "com.doordash.driverapp" ||
                (!isActionLocked && !isVoiceOrChatBusy(now) && (now - lastManualTouchSeenMs) > 350L)) {
                try {
                    evaluateScreen(currentRoot)
                } catch (error: Exception) {
                    if (isMainHost()) com.dashpilotauto.app.data.RealDiagnosticJournal.record(
                        applicationContext, "POLL_ERROR " + error.javaClass.simpleName)
                }
            }
            if (isMainHost() &&
                (lastRealSkipAt < 0L || now - lastRealSkipAt >= 15000L)) {
                val rootPackage = currentRoot?.packageName?.toString()
                if (rootPackage == "com.doordash.driverapp" &&
                    (isActionLocked || isVoiceOrChatBusy(now) || now - lastManualTouchSeenMs <= 350L)) {
                    lastRealSkipAt = now
                    com.dashpilotauto.app.data.RealDiagnosticJournal.record(applicationContext,
                        "SCAN_SKIPPED locked=$isActionLocked speaking=${DashPilotVoiceCopilot.isSpeaking}" +
                            " voiceOrChat=${isVoiceOrChatBusy(now)} manualTouch=${now - lastManualTouchSeenMs <= 350L}")
                }
            }
            // Battery/thermal snapshot is not needed on every accessibility poll.
            if (scanIntervalChecked < 0L || now - scanIntervalChecked >= 30000L) {
                cachedScanInterval = DashPilotAdvancedStore.getRecommendedScanIntervalMs(applicationContext, 850L)
                scanIntervalChecked = now
            }
            val nextInterval = if (now < offerBurstUntilMs) 250L else cachedScanInterval
            if (scanServiceConnected) {
                handler.removeCallbacks(this)
                handler.postDelayed(this, nextInterval)
            }
        }
    }

    private fun bindVoiceControllerCallbacks() {
        VoiceCommandController.hasActiveOfferDetected = pendingEval != null
        VoiceCommandController.onAcceptOffer = {
            requestVoiceDecision("ACCEPT")
        }
        VoiceCommandController.onRejectOffer = {
            requestVoiceDecision("REJECT")
        }
        VoiceCommandController.onSendArrivalMessage = {
            handler.post {
                val rootNow = rootInActiveWindow
                val pkgNow = rootNow?.packageName?.toString().orEmpty()
                if (isMainHost() && !labEnabled()) {
                    // En DoorDash real el envío depende de la etapa y el cliente verificados, no de la voz.
                    AppPrefs.requestImmediateScan()
                    return@post
                }
                val msg = defaultMessageForStage(MessageStage.ARRIVE_STORE)
                if (rootNow != null && pkgNow.isNotBlank()) {
                    pasteAndSendInDoorDashChat(rootNow, msg, "VOICE_ARRIVAL")
                } else {
                    AppPrefs.queueBubbleManualMessage(AppPrefs.formatMessageForCurrentContext(applicationContext, msg))
                }
            }
        }
        VoiceCommandController.onPauseAutoclick = { handler.post { DriverQuickActions.setPaused(applicationContext, true) } }
        VoiceCommandController.onResumeAutoclick = { handler.post { DriverQuickActions.setPaused(applicationContext, false) } }
        VoiceCommandController.onScanScreen = {
            handler.post {
                AppPrefs.requestImmediateScan()
                evaluateScreen(rootInActiveWindow)
            }
        }
    }

    /** Devuelve null si la orden se solicitó, o el motivo por el que no puede ejecutarse. */
    private fun requestVoiceDecision(action: String): String? {
        if (AppPrefs.bubbleState.value.verdict.startsWith("ANALISIS_REAL")) {
            AppPrefs.manualOfferBlock(applicationContext)?.let { return it }
            AppPrefs.queueManualBubbleAction(action)
            AppPrefs.requestImmediateScan()
            handler.post { scheduleRealOfferRescan() }
            return null
        }
        if (isMainHost() && !labEnabled()) return "No hay una oferta activa verificada"
        handler.post { executeSafeManualDecision(rootInActiveWindow, action) }
        return null
    }

    private fun clearVoiceControllerCallbacks() {
        VoiceCommandController.hasActiveOfferDetected = false
        VoiceCommandController.onAcceptOffer = null
        VoiceCommandController.onRejectOffer = null
        VoiceCommandController.onSendArrivalMessage = null
        VoiceCommandController.onPauseAutoclick = null
        VoiceCommandController.onResumeAutoclick = null
        VoiceCommandController.onScanScreen = null
    }

    override fun onServiceConnected() {
        com.dashpilotauto.app.billing.LicenseManager.initAndSync(applicationContext)

        super.onServiceConnected()
        if (isMainHost()) {
            runCatching {
                val info = serviceInfo ?: return@runCatching
                info.eventTypes = info.eventTypes or AccessibilityEvent.TYPE_VIEW_SCROLLED or
                    AccessibilityEvent.TYPE_TOUCH_INTERACTION_START or AccessibilityEvent.TYPE_TOUCH_INTERACTION_END
                serviceInfo = info
            }.onFailure { android.util.Log.w("DashPilotRealPRO","EVENT_CONFIG " + it.javaClass.simpleName) }
        }

        lastSmartChatProbeMs = 0L
        lastSmartChatSignature = ""
        if (packageName == "com.dashpilotauto.app.lab") {
            android.util.Log.i("DashPilotChatPRO", "LAB_10_3_5 DURABLE_HISTORY_READY")
        }


        com.dashpilotauto.app.data
            .SmartChatProRuntime.clear()

        com.dashpilotauto.app.data
            .RouteTelemetryProRuntime.clear()



        android.util.Log.i(
            "DashPilotChatPRO",
            "SERVICE_CONNECTED"
        )
        AppPrefs.init(applicationContext)
        AutoclickVisualAndRouteGuard.init(applicationContext)
        AutoclickVisualAndRouteGuard.attachAccessibilityService(this)
        DashPilotVoiceCopilot.init(applicationContext)
        AppPrefs.setBubbleTouchPassthrough(false)
        if (isMainHost()) {
            bindVoiceControllerCallbacks()
            val restored = com.dashpilotauto.app.data.RealOperationSettings.restoreAuthorizedSession(applicationContext)
            realRouteGate.interrupt()
            com.dashpilotauto.app.data.RealDiagnosticJournal.record(applicationContext,
                "REAL_21_24 OPERATIONAL_RECOVERY_READY restored=$restored")
            android.util.Log.i("DashPilotChatPRO", "MAIN_SIM_12_0_1 READY")
        } else {
            bindVoiceControllerCallbacks()
        }
        com.dashpilotauto.app.data
            .DashPilotHealthRuntime
            .setAccessibilityConnected(true)

        scanServiceConnected = true
        handler.removeCallbacks(scanRunnable)
        handler.post(scanRunnable)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        epoch2129++
        scanServiceConnected = false
        handler.removeCallbacks(realOfferRescan)
        realRescanQueued = false
        handler.removeCallbacks(scanRunnable)
        if (isMainHost()) {
            com.dashpilotauto.app.data.RealOperationSettings.disarm(applicationContext)
            realRouteGate.interrupt()
            realDeliveryPreview.interrupt()
            verifiedRealAdapter.interrupt()
            if (realOfferSignature.isNotBlank()) {
                realOfferSignature = ""
                AppPrefs.clearBubbleOffer()
            }
        }


        com.dashpilotauto.app.data
            .DashPilotHealthRuntime
            .setAccessibilityConnected(false)

        handler.removeCallbacks(scanRunnable)
        handler.removeCallbacksAndMessages(null)
        AppPrefs.setBubbleTouchPassthrough(false)
        isActionLocked = false
        pendingEval = null
        awaitingStoreRouteAfterAccept = false
        resetVoiceReadState()
        clearVoiceControllerCallbacks()
        return super.onUnbind(intent)
    }

    private fun executeSafeManualDecision(root: AccessibilityNodeInfo?, action: String): Boolean {
        if (isMainHost() && !labEnabled()) return false
        val activeRoot = root ?: rootInActiveWindow ?: return false
        val activePkg = activeRoot.packageName?.toString().orEmpty()
        if (activePkg.isBlank()) return false
        if (isMainHost() && activePkg != "com.dashersim.pro") return false
        if (!simulatorPackageAllowed(activePkg)) return false
        return when (action) {
            "ACCEPT" -> {
                isActionLocked = true
                runGestureWithoutBubbleCollision {
                    AutoAcceptRejectOptimizer.clickAcceptButton(activeRoot, this@DashPilotAccessibilityService)
                }
                awaitingStoreRouteAfterAccept = true
                handler.postDelayed({ isActionLocked = false }, 550L)
                true
            }
            "REJECT" -> {
                isActionLocked = true
                runGestureWithoutBubbleCollision {
                    AutoAcceptRejectOptimizer.clickRejectStepOne(activeRoot, this@DashPilotAccessibilityService)
                }
                handler.postDelayed({ isActionLocked = false }, 550L)
                true
            }
            else -> false
        }
    }

    private var multiAppLastScan = 0L
    private var multiAppLastPackage = ""
    private fun reviewOtherPlatform(event: AccessibilityEvent): Boolean {
        val pkg = event.packageName?.toString().orEmpty()
        val platform = com.dashpilotauto.app.engine.DeliveryPlatform.fromPackage(pkg) ?: return false
        if (platform == com.dashpilotauto.app.engine.DeliveryPlatform.DOORDASH) return false
        val runtime = com.dashpilotauto.app.data.DriverIntelligenceRuntime
        if (!isMainHost() || !scanServiceConnected || !runtime.enabledForAccount() ||
            !com.dashpilotauto.app.billing.RemoteFeatureManager.isFeatureEnabled("multi_app_review", platform = platform.androidPackage) ||
            !com.dashpilotauto.app.billing.LicenseManager.isFeatureAllowed(com.dashpilotauto.app.billing.LicenseTier.PRO)) {
            runtime.clear()
            return true
        }
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            event.eventType != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) return true
        val now = SystemClock.elapsedRealtime()
        if (pkg == multiAppLastPackage && now - multiAppLastScan < 1000L) return true
        multiAppLastScan = now
        multiAppLastPackage = pkg
        val root = rootInActiveWindow
        if (root == null || root.packageName?.toString() != pkg) { runtime.clear(); return true }
        val labels = ArrayList<String>()
        var visited = 0
        fun walk(node: AccessibilityNodeInfo, depth: Int) {
            if (visited >= 180 || depth >= 25 || node.packageName?.toString() != pkg) return
            visited++
            if (node.isVisibleToUser && !node.isPassword && !node.isEditable) {
                node.text?.toString()?.take(200)?.let { labels.add(it) }
                node.contentDescription?.toString()?.take(200)?.let { labels.add(it) }
                for (i in 0 until minOf(node.childCount, 180)) {
                    if (visited >= 180) break
                    val child = node.getChild(i) ?: continue
                    try { walk(child, depth + 1) } finally { child.recycle() }
                }
            }
        }
        runCatching {
            walk(root, 0)
            if (visited < 180 && rootInActiveWindow?.packageName?.toString() == pkg) runtime.publish(applicationContext, platform, labels.distinct())
            else runtime.clear()
        }.onFailure { runtime.clear() }
        return true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        com.dashpilotauto.app.engine.StreetProtectionSuite218.onAccessibilityPulse(applicationContext, event)
        if (event != null && reviewOtherPlatform(event)) return
        if (event?.packageName?.toString() == "com.doordash.driverapp")
            com.dashpilotauto.app.data.DriverIntelligenceRuntime.clear()
        if (isMainHost() && event != null) {
            when (event.eventType) {
                AccessibilityEvent.TYPE_TOUCH_INTERACTION_START -> {
                    realManualTouchActive = true
                    realManualTouchStartedAt = SystemClock.elapsedRealtime()
                    lastManualTouchSeenMs = realManualTouchStartedAt
                    AutoclickVisualAndRouteGuard.registerHumanTouch(realManualTouchStartedAt)
                    realRouteGate.interrupt()
                }
                AccessibilityEvent.TYPE_TOUCH_INTERACTION_END -> {
                    realManualTouchActive = false
                    lastManualTouchSeenMs = SystemClock.elapsedRealtime()
                    AutoclickVisualAndRouteGuard.registerHumanTouch(lastManualTouchSeenMs)
                    scheduleRealOfferRescan()
                }
            }
        }
        val allowedPackages = setOf(
            "com.doordash.driverapp",
            "com.dashersim.pro"
        )
        val evPkg = event?.packageName?.toString().orEmpty()
        if (isMainHost() && evPkg == "com.doordash.driverapp" && event != null &&
            event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED) {
            if (realManualTouchActive || !AutoclickVisualAndRouteGuard.recentAutomaticClick()) {
                lastManualTouchSeenMs = SystemClock.elapsedRealtime()
                AutoclickVisualAndRouteGuard.registerHumanTouch(lastManualTouchSeenMs)
                realRouteGate.interrupt()
            }
            scheduleRealOfferRescan()
            return
        }
        if (isMainHost() && event != null && event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
            if (evPkg == packageName) return
            if (evPkg == "com.doordash.driverapp" && scanServiceConnected) {
                if (reading2129) reread2129 = true
                else if (SystemClock.elapsedRealtime() - realProbeAt < 190L) scheduleRealOfferRescan()
                else runCatching {
                    rootInActiveWindow?.takeIf { it.packageName?.toString() == evPkg }?.let { evaluateScreen(it) }
                }.onFailure { android.util.Log.w("DashPilotRealPRO", "EVENT_READ " + it.javaClass.simpleName) }
                return
            }
        }
        val rootPkg = rootInActiveWindow?.packageName?.toString().orEmpty()
        if (evPkg !in allowedPackages && rootPkg !in allowedPackages) {
            return
        }
        if (rootPkg.isNotEmpty() && rootPkg !in allowedPackages) {
            return
        }
        // Real DoorDash must use only the verified adapter. Never dismiss generic popups.
        if (rootPkg == "com.dashersim.pro" && simulatorHost() &&
            AppPrefs.isDismissPopupsEnabled(applicationContext) &&
            AppPrefs.isMasterAppActive(applicationContext) && !AppPrefs.isBotPaused(applicationContext)) {
            try { PhasesIntegrationBridge.onAccessibilityTick(this, rootInActiveWindow) } catch (_: Exception) {}
        }

        if (!com.dashpilotauto.app.billing.LicenseManager.isFeatureAllowed(com.dashpilotauto.app.billing.LicenseTier.PRO)) {
            return
        }

        if (event == null || !scanServiceConnected) return

        if (isMainHost() &&
            event.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED &&
            event.packageName?.toString() == "com.doordash.driverapp" &&
            (realManualTouchActive || !AutoclickVisualAndRouteGuard.recentAutomaticClick())
        ) {
            val clickedLabels = listOf(
                event.source?.text?.toString().orEmpty(),
                event.source?.contentDescription?.toString().orEmpty()
            ).map { com.dashpilotauto.app.engine.RouteLaunchProEngine.normalize(it) }
            val role = when {
                clickedLabels.any { it in setOf("llegue a la tienda", "arrived at store") } -> "STORE_ARRIVAL_BUTTON"
                clickedLabels.any { it in setOf("indicaciones", "directions", "navigate", "navegar") } -> "DIRECTIONS"
                clickedLabels.any { it in setOf("salir", "exit") } -> "EXIT"
                clickedLabels.any { it in setOf("mensaje", "message", "chat") } -> "CHAT_ENTRY"
                clickedLabels.any { it in setOf("enviar", "send") } -> "SEND"
                clickedLabels.any { it in setOf("continuar", "continue") } -> "CONTINUE"
                clickedLabels.any { it in setOf("completar entrega", "complete delivery") } -> "COMPLETE_BUTTON"
                else -> null
            }
            if (clickedLabels.any(com.dashpilotauto.app.engine.RealButtonSemantics::isAccept))
                verifiedRealAdapter.noteManualAcceptance(SystemClock.elapsedRealtime())
            realRouteGate.interrupt()
            if (role != null) android.util.Log.i("DashPilotRealPRO", "USER_CLICK role=" + role)
        }

        if (event.eventType == AccessibilityEvent.TYPE_TOUCH_INTERACTION_START ||
            (event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED && (!isMainHost() || realManualTouchActive))
        ) {
            lastManualTouchSeenMs = SystemClock.elapsedRealtime()
            if (isMainHost()) realRouteGate.interrupt()
            return
        }

        if (event.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED &&
            (!isMainHost() || realManualTouchActive || !AutoclickVisualAndRouteGuard.recentAutomaticClick())) {
            lastManualTouchSeenMs = SystemClock.elapsedRealtime()
            if (isMainHost()) AutoclickVisualAndRouteGuard.registerHumanTouch(lastManualTouchSeenMs)
            val txt = event.source?.text?.toString()?.lowercase().orEmpty()
            val desc = event.source?.contentDescription?.toString()?.lowercase().orEmpty()
            val raw = event.text?.joinToString(" ")?.lowercase().orEmpty()
            val combinedClick = "$txt $desc $raw"
            if (combinedClick.contains("aceptar") || combinedClick.contains("accept")) {
                awaitingStoreRouteAfterAccept = true
                awaitingDeliveryRouteAfterPickup = false
                sentArriveStoreMsg = false
                sentAfterConfirmMsg = false
                sentBeforeDeliveryMsg = false
            }
            if (combinedClick.contains("confirmar recogida") ||
                combinedClick.contains("confirm pickup") ||
                combinedClick.contains("recoger pedido") ||
                combinedClick.contains("desliza para recoger")
            ) {
                awaitingDeliveryRouteAfterPickup = true
            }
        }

        val now = SystemClock.elapsedRealtime()
        val realRoot = if (isMainHost()) runCatching { rootInActiveWindow }.getOrNull() else null
        if (realRoot?.packageName?.toString() == "com.doordash.driverapp" ||
            (!isActionLocked && !isVoiceOrChatBusy(now) && (now - lastManualTouchSeenMs) > 250L)) {
            try {
                evaluateScreen(realRoot ?: rootInActiveWindow)
            } catch (error: Exception) {
                if (isMainHost()) com.dashpilotauto.app.data.RealDiagnosticJournal.record(
                    applicationContext, "EVENT_ERROR " + error.javaClass.simpleName)
            }
        }
    }

    override fun onDestroy() {
        epoch2129++
        readPool2129.shutdownNow()
        scanServiceConnected = false
        handler.removeCallbacksAndMessages(null)
        clearVoiceControllerCallbacks()
        AppPrefs.setBubbleTouchPassthrough(false)
        isActionLocked = false
        pendingEval = null
        resetVoiceReadState()
        if (isMainHost()) {
            com.dashpilotauto.app.data.RealOperationSettings.disarm(applicationContext)
            realRouteGate.interrupt()
            realDeliveryPreview.interrupt()
            verifiedRealAdapter.interrupt()
            if (realOfferSignature.isNotBlank()) {
                realOfferSignature = ""
                AppPrefs.clearBubbleOffer()
            }
        }


        com.dashpilotauto.app.data
            .DashPilotHealthRuntime
            .setAccessibilityConnected(false)

        super.onDestroy()
    }

    override fun onInterrupt() {
        epoch2129++
        AppPrefs.setBubbleTouchPassthrough(false)
    }

    private fun runGestureWithoutBubbleCollision(action: () -> Boolean): Boolean {
        if (isMainHost() && !labEnabled()) return false
        AppPrefs.setBubbleTouchPassthrough(true)
        val result = try { action() } catch (_: Exception) { false }
        handler.postDelayed({ AppPrefs.setBubbleTouchPassthrough(false) }, 300L)
        return result
    }

    private fun dismissPopupsIfEnabled(root: AccessibilityNodeInfo): Boolean {
        if (!AppPrefs.isDismissPopupsEnabled(applicationContext)) return false
        if (com.dashpilotauto.app.engine.PopupDismissEngine.isProtectedWorkflowScreen(collectTexts(root))) return false
        val labels = listOf("ahora no", "no gracias", "descartar", "not now")
        val node = AutoAcceptRejectOptimizer.findNodeByLabels(root, labels) ?: return false
        return runGestureWithoutBubbleCollision { AutoAcceptRejectOptimizer.triggerNodeOrGesture(this, node) }
    }

    private fun collectTexts(root: AccessibilityNodeInfo?): List<String> {
        if (root == null) return emptyList()
        val list = ArrayList<String>(96)
        com.dashpilotauto.app.engine.ScopedNodeTraversal.walk(
            root, release = { node -> runCatching { node.recycle() }; Unit }
        ) { node, enqueue ->
            try {
                node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { list.add(it) }
                node.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { list.add(it) }
                for (i in 0 until node.childCount) node.getChild(i)?.let(enqueue)
            } catch (_: Exception) {}
        }
        return list
    }

    private fun extractAcceptanceRatePercent(texts: List<String>): Int? {
        val keywords = (com.dashpilotauto.app.billing.RemoteOcrRulesManager.arKeywords(applicationContext) +
            listOf("índice de aceptación", "indice de aceptacion", "ar")).distinct()
        val inlineRegex = Regex(
            """(?:tasa de aceptaci[oó]n|[ií]ndice de aceptaci[oó]n|acceptance rate|\bar\b)[^\d]{0,20}(\d{1,3})\s*%""",
            RegexOption.IGNORE_CASE
        )
        val pctRegex = Regex("""\b(\d{1,3})\s*%""")

        for (i in texts.indices) {
            val line = texts[i].trim()
            if (line.isBlank()) continue
            inlineRegex.find(line)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { pct ->
                if (pct in 0..100) return pct
            }
            val low = line.lowercase(Locale.ROOT)
            if (keywords.any { kw -> if (kw == "ar") Regex("""\bar\b""").containsMatchIn(low) else low.contains(kw) }) {
                pctRegex.find(line)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { pct ->
                    if (pct in 0..100) return pct
                }
                for (offset in 1..3) {
                    val neighbor = texts.getOrNull(i + offset)?.trim().orEmpty()
                    val pct = pctRegex.find(neighbor)?.groupValues?.getOrNull(1)?.toIntOrNull()
                    if (pct != null && pct in 0..100) return pct
                }
            }
        }
        return null
    }

    private fun syncDetectedArPercent(texts: List<String>): Int? {
        val detected = extractAcceptanceRatePercent(texts)
        if (detected != null) {
            lastDetectedArPercent = detected
            lastDetectedArMs = SystemClock.elapsedRealtime()
            if (!isMainHost()) runCatching { DashPilotAdvancedStore.setCurrentArPercent(applicationContext, detected) }
            return detected
        }
        val now = SystemClock.elapsedRealtime()
        return if (lastDetectedArPercent != null && (now - lastDetectedArMs) < 120_000L) {
            lastDetectedArPercent
        } else {
            null
        }
    }

    private fun extractOfferPayout(texts: List<String>): Double? {
        val candidateLines = texts.filterNot { line ->
            line.contains("este dash", ignoreCase = true) ||
                    line.contains("ganancias garantizadas", ignoreCase = true) ||
                    line.contains("propina", ignoreCase = true)
        }
        for (line in candidateLines) {
            val value = com.dashpilotauto.app.billing.RemoteOcrRulesManager.payoutRegex(applicationContext).find(line)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
            if (value != null && value > 0.0 && value < 500.0) return value
        }
        return null
    }

    private fun extractStopsCount(joined: String): Int {
        val stopsMatch = com.dashpilotauto.app.billing.RemoteOcrRulesManager.stopsRegex(applicationContext).find(joined)
        val explicitStops = stopsMatch?.groupValues?.getOrNull(1)?.toIntOrNull()
        if (explicitStops != null && explicitStops >= 2) return explicitStops
        val plusMatches = Regex("\\+\\s*(\\d+)?\\s*(parada|stop|pedido|order|entrega)?", RegexOption.IGNORE_CASE).findAll(joined).count()
        val hasPlusToken = joined.contains(" + ") || joined.endsWith("+") || joined.contains("orden doble", true) || joined.contains("double order", true)
        return when {
            explicitStops != null -> explicitStops.coerceAtLeast(1)
            plusMatches >= 2 -> 3
            plusMatches == 1 || hasPlusToken -> 2
            else -> 1
        }
    }

    private fun isAptOrBuilding(joined: String): Boolean =
        listOf("apt", "suite", "edificio", "apartamento", "bldg", "unit").any { joined.contains(it, ignoreCase = true) }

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
                    !low.matches(Regex("^\\+?\\$?\\s*\\d+(\\.\\d+)?$")) &&
                    !low.matches(Regex("^\\d+(\\.\\d+)?\\s*(mi|miles|millas)$", RegexOption.IGNORE_CASE)) &&
                    !low.matches(Regex("^\\d+\\s*(min|minutos|minutes)$", RegexOption.IGNORE_CASE)) &&
                    !low.matches(Regex("^0:\\d{2}$")) &&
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
            Regex("\\b\\d{2,6}\\s+[A-Za-z0-9\\s.#-]+(?:St|Ave|Rd|Blvd|Dr|Ln|Way|Pkwy|Hwy|TX)\\b", RegexOption.IGNORE_CASE)
                .containsMatchIn(line) || line.contains("TX", ignoreCase = true)
        } ?: ""
        val merchantCandidate = filtered.firstOrNull { line ->
            line != addressCandidate &&
                    line.length in 2..48 &&
                    !line.startsWith("Apt", ignoreCase = true) &&
                    !line.startsWith("Nombre del edificio", ignoreCase = true) &&
                    !line.startsWith("DP", ignoreCase = true) &&
                    !line.startsWith("ANTES", ignoreCase = true) &&
                    !line.startsWith("DESPUES", ignoreCase = true)
        } ?: ""
        return merchantCandidate to addressCandidate
    }

    private fun extractCustomerInfoFromDelivery(texts: List<String>, fallbackAddress: String): Triple<String, String, String>? {
        val entregaIdx = texts.indexOfFirst { it.equals("entrega para", ignoreCase = true) || it.startsWith("entrega para", ignoreCase = true) }
        var customerName = ""
        if (entregaIdx >= 0) {
            val inline = texts[entregaIdx].replace(Regex("^(entrega para|entregar a|deliver to)[:\\s-]*", RegexOption.IGNORE_CASE), "").trim()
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
            Regex("\\b\\d{2,6}\\s+[A-Za-z0-9\\s.#-]+(?:St|Ave|Rd|Blvd|Dr|Ln|Way|Pkwy|Hwy|TX)\\b", RegexOption.IGNORE_CASE)
                .containsMatchIn(line) || line.contains("TX", ignoreCase = true)
        }
        val detailLines = texts.filter { line ->
            listOf("apt", "suite", "edificio", "apartamento", "bldg", "unit", "código", "codigo", "gate", "pin", "acceso", "#")
                .any { line.contains(it, ignoreCase = true) }
        }
        val baseAddr = (addressLines.firstOrNull() ?: fallbackAddress).ifBlank { "Dirección pendiente" }
        val extraDetail = detailLines.firstOrNull { !baseAddr.contains(it, ignoreCase = true) && it != customerName && it.length < 45 }
        val fullCustomerAddr = if (!extraDetail.isNullOrBlank()) "$baseAddr • $extraDetail" else baseAddr
        val dwellingHint = (detailLines + addressLines).joinToString(" | ")
        return Triple(customerName, fullCustomerAddr, dwellingHint)
    }

    private fun clickSendButtonIfPresent(rootNode: AccessibilityNodeInfo?): Boolean {
        if (rootNode == null) return false
        if (isMainHost() && !labEnabled()) return false
        if (simulatorHost()) {
            return labClick(rootNode, "send_message")
        }
        val sendBtn = AutoAcceptRejectOptimizer.findNodeByLabels(
            rootNode,
            listOf("enviar", "send", "enviar mensaje", "send message", "enviar chat", "send chat")
        ) ?: return false
        return runGestureWithoutBubbleCollision { clickNodeOrCenterBounds(sendBtn) }
    }

    private fun writeTextToEditNode(editNode: AccessibilityNodeInfo, messageText: String): Boolean {
        if (isMainHost() && (!labEnabled() || editNode.packageName?.toString() != "com.dashersim.pro")) return false
        return try {
            editNode.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            val args = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, messageText)
            }
            editNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        } catch (_: Exception) { false }
    }

    private fun pasteAndSendInDoorDashChat(root: AccessibilityNodeInfo, rawMessageText: String, stageTag: String) {
        // CHAT_PRO_REVIEW_MODE
        if (isMainHost() && !labEnabled()) return
        val targetPackage = root.packageName?.toString().orEmpty()

        if (
            (simulatorHost() || isMainHost()) &&
            targetPackage != "com.dashersim.pro"
        ) return

        if (
            targetPackage != "com.doordash.driverapp" &&
            targetPackage != "com.dashersim.pro"
        ) return

        val messageText = AppPrefs.formatMessageForCurrentContext(applicationContext, rawMessageText)
        if (messageText.isBlank()) return
        try {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("DashPilot", messageText))
        } catch (_: Exception) {}

        // Real DoorDash: clipboard only until chat validation.
        if (targetPackage == "com.doordash.driverapp") {
            return
        }

        val currentRoot = rootInActiveWindow ?: return

        if (currentRoot.packageName?.toString() != targetPackage) {
            return
        }

        val editNode = findEditableChatField(currentRoot)
        if (editNode != null) {
            val setOk = writeTextToEditNode(editNode, messageText)
            if (setOk && AppPrefs.isMsgAutoPressSendEnabled(applicationContext)) {
                handler.postDelayed({ clickSendButtonIfPresent(rootInActiveWindow) }, 450L)
            }
            return
        }

        val msgButton = if (simulatorHost()) {
            labNode(currentRoot, "chat_entry")
        } else AutoAcceptRejectOptimizer.findNodeByLabels(
            currentRoot,
            listOf("mensaje", "message", "chat", "enviar mensaje", "text", "sms")
        )
        if (msgButton != null) {
            val opened = if (simulatorHost()) {
                labClick(currentRoot, "chat_entry")
            } else runGestureWithoutBubbleCollision { clickNodeOrCenterBounds(msgButton) }
            if (!opened) return
            handler.postDelayed({
                val chatRoot = rootInActiveWindow ?: return@postDelayed
                val inputBox = findEditableChatField(chatRoot) ?: return@postDelayed
                val ok = writeTextToEditNode(inputBox, messageText)
                if (ok && AppPrefs.isMsgAutoPressSendEnabled(applicationContext)) {
                    handler.postDelayed({ clickSendButtonIfPresent(rootInActiveWindow) }, 500L)
                }
            }, 900L)
        }
    }

    private fun findEditableChatField(root: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (root == null) return null
        if (simulatorHost()) {
            return labNode(root, "chat_input")?.takeIf { it.isEnabled && it.isEditable }
        }
        val queue = ArrayDeque<AccessibilityNodeInfo>().apply { add(root) }
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            try {
                val cls = node.className?.toString().orEmpty()
                if (node.isEditable || cls.contains("EditText", ignoreCase = true)) return node
                for (i in 0 until node.childCount) node.getChild(i)?.let { queue.add(it) }
            } catch (_: Exception) {}
        }
        return null
    }

    private fun ensureOrderSession(merchantHint: String, customerHint: String) {
        if (currentOrderSessionKey.isBlank()) {
            val seedKey = listOf(merchantHint.trim().lowercase(), customerHint.trim().lowercase())
                .filter { it.isNotBlank() }.joinToString("|")
            currentOrderSessionKey = seedKey.ifBlank { "active_order_session" }
            val persisted = AppPrefs.getSentStagesForOrder(applicationContext, currentOrderSessionKey)
            sentStagesForOrder.clear()
            sentStagesForOrder.addAll(persisted)
            sentArriveStoreMsg = sentStagesForOrder.contains(MessageStage.ARRIVE_STORE.name)
            sentAfterConfirmMsg = sentStagesForOrder.contains(MessageStage.AFTER_CONFIRM_ORDER.name)
            sentBeforeDeliveryMsg = sentStagesForOrder.contains(MessageStage.BEFORE_DELIVERY.name)
        }
    }

    private fun resetOrderMessageStages() {
        com.dashpilotauto.app.engine.DeliveryStageRuntime.clear()
        currentOrderSessionKey = ""
        sentStagesForOrder.clear()
        lastSentStageName = "NINGUNA"
        currentDeliveryStageName = "ESPERA"
        sentArriveStoreMsg = false
        sentAfterConfirmMsg = false
        sentBeforeDeliveryMsg = false
        AppPrefs.clearSentStagesForOrder(applicationContext)
        storeArrivalStartedMs = 0L
        sentStoreWaitAlertForSession = false
        lastSpecialAlertSignature = ""
        autoClickedDirectionsForOrder = false
        queuedStageToSend = null
    }

    private fun isNoiseScreenToken(line: String): Boolean {
        val low = line.trim().lowercase()
        if (low.length < 2 || low.length > 55) return true
        val blockedExact = setOf(
            "aceptar", "accept", "rechazar", "decline", "indicaciones", "directions",
            "direcciones", "mensaje", "message", "chat", "llamar", "call", "ayuda", "help",
            "recoger pedido", "confirmar recogida", "completar entrega", "finalizar entrega",
            "entrega para", "entregar a", "deliver to", "cliente", "customer", "tienda", "store",
            "dash", "dasher", "total", "subtotal", "propina", "tip"
        )
        if (low in blockedExact) return true
        if (Regex("^\\$?\\d+([.,]\\d+)?(\\s*(mi|min|mins|minutos|miles))?$").matches(low)) return true
        if (Regex("^\\d+\\s+(street|st|ave|avenue|blvd|rd|road|dr|drive|ln|lane|pkwy|parkway|way|ct|cir)\\b", RegexOption.IGNORE_CASE).matches(low)) return true
        return false
    }

    private fun extractCustomerNameSmart(texts: List<String>): String {
        val patterns = listOf(
            Regex("(?:cliente|customer|entrega para|entregar a|deliver to|pedido para|recoger pedido de)\\s*[:\\-]?\\s*([A-Za-zÁÉÍÓÚÜÑáéíóúüñ .'-]{1,34})", RegexOption.IGNORE_CASE)
        )
        for (i in texts.indices) {
            val rawLine = texts[i].trim()
            for (pat in patterns) {
                val candidate = pat.find(rawLine)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                if (candidate.isNotBlank() && !isNoiseScreenToken(candidate)) return candidate.substringBefore("\n").trim()
            }
            val lowLine = rawLine.lowercase()
            if (lowLine == "entrega para" || lowLine == "entregar a" || lowLine == "deliver to" || lowLine == "cliente") {
                val nextLine = texts.getOrNull(i + 1)?.trim().orEmpty()
                if (nextLine.isNotBlank() && !isNoiseScreenToken(nextLine)) return nextLine
            }
        }
        return ""
    }

    private fun extractStoreNameSmart(texts: List<String>, fallbackMerchant: String): String {
        val pickupPatterns = listOf(
            Regex("(?:recoger en|recoger desde|pickup at|pick up from|ir a|tienda)\\s*[:\\-]?\\s*([A-Za-z0-9ÁÉÍÓÚÜÑáéíóúüñ&'’.,\\- ]{2,45})", RegexOption.IGNORE_CASE)
        )
        for (i in texts.indices) {
            val rawLine = texts[i].trim()
            for (pat in pickupPatterns) {
                val candidate = pat.find(rawLine)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                if (candidate.isNotBlank() && !isNoiseScreenToken(candidate)) return candidate.substringBefore("\n").trim()
            }
            val lowLine = rawLine.lowercase()
            if (lowLine == "recoger en" || lowLine == "recoger desde" || lowLine == "pickup at" || lowLine == "pick up from") {
                val nextLine = texts.getOrNull(i + 1)?.trim().orEmpty()
                if (nextLine.isNotBlank() && !isNoiseScreenToken(nextLine)) return nextLine
            }
        }
        if (fallbackMerchant.isNotBlank() && !isNoiseScreenToken(fallbackMerchant)) return fallbackMerchant.trim()
        return texts.firstOrNull { line ->
            val trimmed = line.trim()
            !isNoiseScreenToken(trimmed) && !trimmed.contains(",") && trimmed.any { it.isLetter() }
        }?.trim().orEmpty()
    }

    private fun handleAdvancedRealTimeSignals(pkg: String, texts: List<String>) {
        val now = SystemClock.elapsedRealtime()
        if (pkg == "com.doordash.driverapp" || pkg == "com.dashersim.pro") lastDoorDashForegroundMs = now

        val addrHint = AppPrefs.bubbleState.value.address
        val flags = DashPilotAdvancedStore.analyzeScreenSpecialFlags(texts, addrHint)
        if (flags.detectedPin.isNotBlank() && !(isMainHost() && pkg == "com.dashersim.pro")) {
            DashPilotAdvancedStore.saveGatePinForAddress(applicationContext, addrHint.ifBlank { "Entrega activa" }, flags.detectedPin)
        }
        val sig = "${flags.hasDrinksOrFragile}|${flags.isHighValueCatering}|${flags.requiresPinOrHandToMe}|${flags.requiresIdScan}|${flags.detectedPin}"
        if (sig != lastSpecialAlertSignature && (flags.hasDrinksOrFragile || flags.isHighValueCatering || flags.requiresPinOrHandToMe || flags.requiresIdScan)) {
            lastSpecialAlertSignature = sig
            val alerts = mutableListOf<String>()
            if (flags.requiresIdScan) alerts.add("Atención: requiere escanear identificación del cliente")
            if (flags.detectedPin.isNotBlank()) alerts.add("Código PIN detectado: ${flags.detectedPin}")
            else if (flags.requiresPinOrHandToMe) alerts.add("Entrega en mano o PIN requerido")
            if (flags.hasDrinksOrFragile) alerts.add("Pedido con bebidas o artículos frágiles")
            if (flags.isHighValueCatering) alerts.add("Pedido grande o catering de alto valor")
            if (AppPrefs.isAutoReadVoiceEnabled(applicationContext) && DashPilotAdvancedStore.isVoiceTtsEnabled(applicationContext) && alerts.isNotEmpty()) {
                DashPilotVoiceCopilot.speak(applicationContext, alerts.joinToString(". "))
            }
        }

        if (currentDeliveryStageName == MessageStage.ARRIVE_STORE.name && DashPilotAdvancedStore.isStoreWaitTimerEnabled(applicationContext)) {
            if (storeArrivalStartedMs == 0L) storeArrivalStartedMs = now
            else if (!sentStoreWaitAlertForSession) {
                val waitLimitMs = DashPilotAdvancedStore.getStoreWaitMinutes(applicationContext) * 60_000L
                if (now - storeArrivalStartedMs >= waitLimitMs) {
                    sentStoreWaitAlertForSession = true
                    val cust = AppPrefs.activeCustomerName.value.ifBlank { "cliente" }
                    val store = AppPrefs.activeStoreName.value.ifBlank { "el restaurante" }
                    // Store wait alerts do not enter the manual
                    // message queue while chat is unverified.
                    if (AppPrefs.isAutoReadVoiceEnabled(applicationContext) && DashPilotAdvancedStore.isVoiceTtsEnabled(applicationContext)) {
                        DashPilotVoiceCopilot.speak(applicationContext, "Tiempo de espera cumplido en $store.")
                    }
                }
            }
        } else if (currentDeliveryStageName != MessageStage.ARRIVE_STORE.name) {
            storeArrivalStartedMs = 0L
        }

        if (!(isMainHost() && pkg == "com.dashersim.pro") && DashPilotAdvancedStore.isAutoStopOnGoalEnabled(applicationContext) && AppPrefs.isMasterAppActive(applicationContext)) {
            val goal = AppPrefs.getDailyEarningsGoal(applicationContext)
            val cal = java.util.Calendar.getInstance().apply {
                set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
                set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
            }
            val todaySum = AppPrefs.historyRecords.value.filter { it.accepted && it.timestampMs >= cal.timeInMillis }.sumOf { it.payout }
            if (todaySum >= goal) {
                AppPrefs.setMasterAppActive(applicationContext, false)
                if (AppPrefs.isAutoReadVoiceEnabled(applicationContext) && DashPilotAdvancedStore.isVoiceTtsEnabled(applicationContext)) {
                    DashPilotVoiceCopilot.speak(applicationContext, "Meta diaria alcanzada. Sistema apagado automáticamente.", force = true)
                }
            }
        }
    }

    private fun defaultMessageForStage(stage: MessageStage): String = when (stage) {
        MessageStage.ARRIVE_STORE -> "Hola {cliente}, ya llegué a {tienda} y estoy revisando tu pedido."
        MessageStage.AFTER_CONFIRM_ORDER -> "Hola {cliente}, ya recogí tu orden en {tienda} y voy en camino."
        MessageStage.BEFORE_DELIVERY -> "Hola {cliente}, estoy llegando a tu ubicación con tu pedido de {tienda}."
        else -> ""
    }


    // LAB 10.2: only synthetic deliveries, exact controls, no real-order bypass.
    private var labSession = 0L
    private var labStage = "UNKNOWN"
    private val labStoreWait = com.dashpilotauto.app.engine.LabStoreWaitClock()
    private val labLedger = com.dashpilotauto.app.engine.LabOrderLedger()
    // Initialized only by the LAB handler, not by production automation.
    private val labHistory by lazy {
        val prefs = getSharedPreferences("lab_delivery_history_v1", Context.MODE_PRIVATE)
        com.dashpilotauto.app.engine.LabPersistentHistory(object : com.dashpilotauto.app.engine.LabHistoryBackend {
            override fun read(key: String): String? = prefs.getString(key, null)
            override fun commit(key: String, value: String): Boolean =
                prefs.edit().putString(key, value).commit()
        })
    }

    private fun labHistoryEvent(
        identity: com.dashpilotauto.app.engine.LabOrderIdentity,
        action: String,
        event: LabHistoryEvent
    ): Boolean {
        val saved = runCatching {
            labHistory.recordStop(identity, action, event, System.currentTimeMillis())
        }.getOrDefault(false)
        android.util.Log.i("DashPilotChatPRO",
            "LAB_HISTORY ${identity.orderId} $action ${event.name} saved=$saved")
        return saved
    }
    private var labOrderState = com.dashpilotauto.app.engine.LabOrderState()
    private var labCustomerNavigation: Boolean
        get() = labOrderState.customerNavigation
        set(value) { labOrderState.customerNavigation = value }
    private var labRoutePendingLeg = ""
    private var labRouteLastReason = ""
    private var labLastReason = "Esperando pantalla de prueba"
    private val labMessageAttempts get() = labOrderState.messageAttempts
    private val labChatStarts get() = labOrderState.chatStarts

    private fun labInteractionBlocked(): Boolean =
        (AppPrefs.isBubbleEnabled(applicationContext) && AppPrefs.bubbleState.value.expanded) ||
            SystemClock.elapsedRealtime() - lastManualTouchSeenMs < 650L

    private fun labCanStart(stage: ProStage): Boolean =
        labLedger.active != null && stage !in labMessageAttempts && (labChatStarts[stage] ?: 0) < 3

    private fun labIdentity(root: AccessibilityNodeInfo?, visibleOnly: Boolean = true): com.dashpilotauto.app.engine.LabOrderIdentity? {
        val nodes = root?.let { labNodes(it, visibleOnly) } ?: return null
        // Ignore editable drafts; multiple distinct identity markers block automation.
        val labels = nodes.filter { !it.isEditable }.flatMap {
            listOfNotNull(it.text?.toString(), it.contentDescription?.toString())
        }
        return com.dashpilotauto.app.engine.LabOrderIdentity.read(labels)
    }
    private val labRouteAttempts get() = labOrderState.routeAttempts

    private fun labLog(reason: String) {
        if (labLastReason != reason) {
            labLastReason = reason
            android.util.Log.i("DashPilotChatPRO", "LAB: $reason")
        }
    }

    private fun labNodes(root: AccessibilityNodeInfo, visibleOnly: Boolean = true): List<AccessibilityNodeInfo>? {
        if (!simulatorHost() ||
            root.packageName?.toString() != "com.dashersim.pro") return null
        val queue = java.util.ArrayDeque<AccessibilityNodeInfo>()
        val nodes = mutableListOf<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty() && nodes.size < 600) {
            val node = queue.removeFirst()
            nodes.add(node)
            for (i in 0 until node.childCount) node.getChild(i)?.let { queue.add(it) }
        }
        if (queue.isNotEmpty()) return null
        return nodes.filter {
            it.packageName?.toString() == "com.dashersim.pro" && (!visibleOnly || it.isVisibleToUser)
        }
    }

    // Compose restored simulator: resolve semantic descriptions before visible text.
    // A clickable ancestor is accepted only within the same simulator window/package.
    private fun labCandidates(
        nodes: List<AccessibilityNodeInfo>,
        name: String
    ): List<AccessibilityNodeInfo> {
        val engine = com.dashpilotauto.app.engine.LabDeliveryRecognition
        val exactIds = nodes.filter { it.viewIdResourceName == engine.id(name) }
        val labels = engine.semanticLabels(name)
        fun normalize(value: CharSequence?) = engine.normalizeLabel(value?.toString().orEmpty())
        fun canonical(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
            if (name == "chat_input") return node.takeIf { it.isEditable && it.isEnabled }
            if (!node.isVisibleToUser) return null
            var current = node
            repeat(4) {
                if (current.packageName?.toString() != engine.PACKAGE || !current.isVisibleToUser) return null
                if (current.isClickable) return current
                if (name == "send_message" && !current.isEnabled) return current
                val parent = current.parent ?: return null
                if (parent.windowId != node.windowId ||
                    (!parent.viewIdResourceName.isNullOrBlank() &&
                        parent.viewIdResourceName != current.viewIdResourceName)) return null
                current = parent
            }
            return null
        }
        fun candidates(raw: List<AccessibilityNodeInfo>): List<AccessibilityNodeInfo> =
            raw.mapNotNull { canonical(it) }.distinct()
        if (exactIds.isNotEmpty()) return candidates(exactIds)
        val descriptions = nodes.filter { normalize(it.contentDescription) in labels }
        val descTargets = candidates(descriptions)
        if (descTargets.isNotEmpty()) return descTargets
        val textTargets = candidates(nodes.filter { normalize(it.text) in labels })
        if (textTargets.isNotEmpty()) return textTargets
        // Compose may expose the label on a non-editable parent rather than on the field.
        if (name == "chat_input") {
            val send = labCandidates(nodes, "send_message").singleOrNull()
            val back = nodes.any { normalize(it.contentDescription) in engine.semanticLabels("chat_back") ||
                normalize(it.text) in engine.semanticLabels("chat_back") }
            if (send != null && back) return nodes.filter { it.isEditable && it.isEnabled }.distinct()
        }
        return emptyList()
    }

    private fun labRoleNodes(nodes: List<AccessibilityNodeInfo>, name: String): List<AccessibilityNodeInfo> {
        if (name == "chat_back" &&
            (labCandidates(nodes, "chat_input").size != 1 || labCandidates(nodes, "send_message").size != 1)) {
            return emptyList()
        }
        return labCandidates(nodes, name)
    }

    private fun labNode(root: AccessibilityNodeInfo, name: String): AccessibilityNodeInfo? =
        labNodes(root)?.let { labRoleNodes(it, name).singleOrNull() }

    private fun labDraftEmpty(node: AccessibilityNodeInfo): Boolean =
        node.text.isNullOrBlank() || node.isShowingHintText ||
            com.dashpilotauto.app.engine.LabDeliveryRecognition.isPlaceholder(node.text?.toString().orEmpty())

    private fun labChatRecognition(
        root: AccessibilityNodeInfo,
        stage: String,
        completeTree: Boolean
    ): com.dashpilotauto.app.engine.SmartChatRecognition {
        val nodes = labNodes(root)
        val entries = nodes?.let { labRoleNodes(it, "chat_entry") }.orEmpty().filter { it.isEnabled }
        val inputs = nodes?.let { labRoleNodes(it, "chat_input") }.orEmpty()
        val sends = nodes?.let { labRoleNodes(it, "send_message") }.orEmpty()
        val backs = nodes?.let { labRoleNodes(it, "chat_back") }.orEmpty()
        val state = when {
            stage in setOf("RECEIPT_SCAN", "DELIVERY_CHECKLIST", "PHOTO_PENDING", "FINALIZATION_PENDING") ->
                com.dashpilotauto.app.engine.SmartChatState.PROTECTED_SCREEN
            !completeTree || nodes == null || entries.size > 1 || inputs.size > 1 || sends.size > 1 || backs.size > 1 ->
                com.dashpilotauto.app.engine.SmartChatState.AMBIGUOUS
            inputs.size == 1 && sends.size == 1 && backs.size == 1 && entries.isEmpty() ->
                com.dashpilotauto.app.engine.SmartChatState.CHAT_CANDIDATE
            entries.size == 1 && inputs.isEmpty() && sends.isEmpty() ->
                com.dashpilotauto.app.engine.SmartChatState.ENTRY_CANDIDATE
            else -> com.dashpilotauto.app.engine.SmartChatState.UNKNOWN
        }
        return com.dashpilotauto.app.engine.SmartChatRecognition(
            state, entries.size, inputs.size, sends.size, sends.count { it.isEnabled }
        )
    }

    private fun labClick(root: AccessibilityNodeInfo, name: String): Boolean {
        if (isMainHost() && (!labEnabled() || rootInActiveWindow?.windowId != root.windowId)) return false
        var node = labNode(root, name) ?: return false
        if (!node.isEnabled) return false
        repeat(3) {
            if (node.packageName?.toString() != "com.dashersim.pro" ||
                !node.isEnabled || !node.isVisibleToUser) return false
        val simRect = android.graphics.Rect()
        node.getBoundsInScreen(simRect)
        if (!simRect.isEmpty) {
            val actType = when {
                name.contains("accept", true) -> TapActionType.ACCEPT
                name.contains("reject", true) || name.contains("decline", true) -> TapActionType.REJECT
                name.contains("direction", true) || name.contains("route", true) -> TapActionType.ROUTE
                name.contains("chat", true) || name.contains("send", true) || name.contains("msg", true) -> TapActionType.MESSAGE
                else -> TapActionType.GENERIC
            }
            AutoclickVisualAndRouteGuard.showTapIndicator(applicationContext, simRect.exactCenterX(), simRect.exactCenterY(), actType, name.uppercase())
        }
            if (node.isClickable) return node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            // Never climb into a different identified control.
            val parent = node.parent ?: return false
            if (!parent.viewIdResourceName.isNullOrBlank() &&
                parent.viewIdResourceName != node.viewIdResourceName) return false
            node = parent
        }
        return false
    }

    private fun labObservation(root: AccessibilityNodeInfo): com.dashpilotauto.app.engine.DeliveryStageObservation? {
        val nodes = labNodes(root) ?: return null
        val ids = nodes.mapNotNull { it.viewIdResourceName }.toSet()
        return com.dashpilotauto.app.engine.LabDeliveryRecognition.stage(ids, collectTexts(root))
    }

    private fun simulatorPackageAllowed(pkg: String): Boolean =
        if (isMainHost()) pkg == "com.dashersim.pro" && simulatorHost() &&
            AppPrefs.isDasherSimProEnabled(applicationContext)
        else AppPrefs.isPackageAllowedForOffers(applicationContext, pkg, packageName)

    private fun simulatorSessionEnabled(): Boolean =
        simulatorHost() &&
            simulatorPackageAllowed("com.dashersim.pro") &&
            AppPrefs.isMasterAppActive(applicationContext) &&
            !AppPrefs.isBotPaused(applicationContext)

    private fun labEnabled(): Boolean =
        simulatorSessionEnabled() && (!isMainHost() || simulatorForeground())

    private fun labMessageEnabled(stage: ProStage): Boolean =
        simulatorSessionEnabled() &&
            AppPrefs.isAutoMessagesMasterEnabled(applicationContext) &&
            AppPrefs.isMsgAutoPressSendEnabled(applicationContext) &&
            ProSettings.read(applicationContext, stage).enabled

    private fun labResetSession() {
        labSession++
        labLedger.deactivate()
        AppPrefs.clearActiveDeliveryContext()
        labOrderState = com.dashpilotauto.app.engine.LabOrderState()
        labStoreWait.reset()
        labRoutePendingLeg = ""
        labRouteLastReason = ""
        sentStoreWaitAlertForSession = false
        storeArrivalStartedMs = 0L
    }

    private fun labStageCandidates(stage: String, now: Long): List<ProStage> = when (stage) {
        "ARRIVED_STORE", "WAITING_ORDER" -> listOf(ProStage.ARRIVAL) +
            if (labStoreWait.ready(now, ProSettings.waitMinutes(applicationContext) * 60_000L))
                listOf(ProStage.WAITING) else emptyList()
        "PICKED_UP", "DELIVERY_CONTEXT" -> listOf(ProStage.PICKUP) +
            if (labCustomerNavigation) listOf(ProStage.ROUTE) else emptyList()
        "EN_ROUTE" -> listOf(ProStage.ROUTE)
        "ACCESS_NOTICE" -> listOf(ProStage.ACCESS)
        "LOCATION_ISSUE" -> listOf(ProStage.LOCATION)
        else -> if (com.dashpilotauto.app.engine.LabDeliveryRecognition.isFinalMessageWindow(stage))
            listOf(ProStage.COMPLETED) else emptyList()
    }

    private fun labMessageBody(stage: ProStage): String? {
        val templateId = ProSettings.read(applicationContext, stage).templateId
        val body = if (templateId == null) {
            return null
        } else {
            val template = AppPrefs.messageTemplates.value.firstOrNull { it.id == templateId && it.enabled }
                ?: return null
            val identity = labLedger.active ?: return null
            com.dashpilotauto.app.data.DynamicMessageResolver.resolve(
                template.body, AppPrefs.isDynamicVarsEnabled(applicationContext),
                identity.recipient, identity.store
            )
        }
        return body.trim().takeIf { it.isNotBlank() && it.length <= 500 && '{' !in it && '}' !in it }
    }

    private fun labUnlock() {
        isActionLocked = false
        AppPrefs.setBubbleTouchPassthrough(false)
    }

    private data class LabChatEvidence(
        val field: AccessibilityNodeInfo?,
        val send: AccessibilityNodeInfo?,
        val back: AccessibilityNodeInfo?,
        val hiddenField: Boolean
    )

    // Reads a fresh, single editor from the original synthetic chat. The keyboard
    // can leave its accessibility node outside the visible viewport. Hidden nodes
    // may be read for draft evidence only; all click targets must remain visible.
    private fun labChatEvidence(root: AccessibilityNodeInfo): LabChatEvidence? {
        val visible = labNodes(root) ?: return null
        if (labCandidates(visible, "chat_entry").isNotEmpty()) return null
        val send = labCandidates(visible, "send_message").singleOrNull()
        val back = labCandidates(visible, "chat_back").singleOrNull()
        // A partially exposed chat is useful for keyboard recovery, not for sending.
        if (send == null && back == null) return null
        val all = labNodes(root, visibleOnly = false) ?: return null
        val editors = all.filter {
            it.isEnabled && it.windowId == root.windowId &&
                (it.isEditable || it.actionList.any { action ->
                    action.id == AccessibilityNodeInfo.ACTION_SET_TEXT
                })
        }.distinct()
        // Never choose an editor from an ambiguous tree.
        val visibleEditors = labCandidates(visible, "chat_input")
        val field = when {
            visibleEditors.size == 1 -> visibleEditors.single()
            visibleEditors.isEmpty() -> editors.singleOrNull()
            else -> null
        }
        return LabChatEvidence(field, send, back, field != null && !field.isVisibleToUser)
    }

    private fun labImeVisible(): Boolean = runCatching {
        windows.any { window ->
            if (window.type != android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD) {
                false
            } else {
                val bounds = android.graphics.Rect()
                window.getBoundsInScreen(bounds)
                !bounds.isEmpty
            }
        }
    }.getOrDefault(false)

    // A verified synthetic chat can temporarily lose its editor/back node when
    // Compose recomposes behind the IME. Do not require those nodes to dismiss it.
    private fun labCanDismissIme(root: AccessibilityNodeInfo, expectedWindow: Int): Boolean {
        if (isMainHost() && !labEnabled()) return false
        val nodes = labNodes(root) ?: return false
        return com.dashpilotauto.app.engine.LabDraftGate.canDismissIme(
            correctWindow = root.windowId == expectedWindow,
            imeVisible = labImeVisible(),
            uniqueSend = labCandidates(nodes, "send_message").size == 1,
            entryAbsent = labCandidates(nodes, "chat_entry").isEmpty()
        )
    }

    // Only the simulator exposes this harmless, idempotent keyboard-hide action.
    // It is optional: a missing marker must never prevent a verified editor from working.
    private fun labRequestExplicitHide(
        expectedWindow: Int,
        expectedIdentity: com.dashpilotauto.app.engine.LabOrderIdentity
    ): Boolean {
        val fresh = rootInActiveWindow ?: return false
        if (fresh.windowId != expectedWindow || labNodes(fresh) == null ||
            labLedger.active != expectedIdentity) return false
        val visibleIdentity = labIdentity(fresh)
        val treeIdentity = labIdentity(fresh, visibleOnly = false)
        if (visibleIdentity != null && visibleIdentity != expectedIdentity ||
            treeIdentity != null && treeIdentity != expectedIdentity ||
            (visibleIdentity != expectedIdentity && treeIdentity != expectedIdentity)) return false
        val hide = labNode(fresh, "hide_keyboard") ?: return false
        val result = labClickVerifiedTarget(hide, expectedWindow)
        android.util.Log.i("DashPilotChatPRO", "LAB_IME_CONTROL_REQUEST=$result")
        return result
    }

    private fun labSetDraftWithoutFocus(field: AccessibilityNodeInfo, body: String): Boolean {
        if (!simulatorHost() || (isMainHost() && !labEnabled()) ||
            field.packageName?.toString() != "com.dashersim.pro" ||
            !field.isVisibleToUser || !field.isEnabled || !field.isEditable ||
            !labDraftEmpty(field)) return false
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, body)
        }
        // Do not invoke ACTION_FOCUS: it can reopen the keyboard.
        return field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    private fun labClickVerifiedTarget(node: AccessibilityNodeInfo?, windowId: Int): Boolean {
        if (!simulatorHost() || (isMainHost() && !labEnabled()) || node == null ||
            node.packageName?.toString() != "com.dashersim.pro" ||
            node.windowId != windowId || !node.isVisibleToUser || !node.isEnabled || !node.isClickable) return false
        val fresh = rootInActiveWindow ?: return false
        if (fresh.packageName?.toString() != "com.dashersim.pro" || fresh.windowId != windowId) return false
        val lRect = android.graphics.Rect()
        node.getBoundsInScreen(lRect)
        if (!lRect.isEmpty) {
            val txt = (node.text ?: node.contentDescription ?: "").toString()
            val act = when {
                txt.contains("aceptar", true) || txt.contains("accept", true) -> TapActionType.ACCEPT
                txt.contains("rechazar", true) || txt.contains("decline", true) -> TapActionType.REJECT
                txt.contains("indicacion", true) || txt.contains("direction", true) -> TapActionType.ROUTE
                txt.contains("enviar", true) || txt.contains("mensaje", true) || txt.contains("send", true) -> TapActionType.MESSAGE
                else -> TapActionType.GENERIC
            }
            AutoclickVisualAndRouteGuard.showTapIndicator(applicationContext, lRect.exactCenterX(), lRect.exactCenterY(), act, txt.take(14).uppercase())
        }
        return node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    private fun labDraftDiagnostic(evidence: LabChatEvidence?, expected: String): String {
        val field = evidence?.field
        return "editor=${field != null} hidden=${evidence?.hiddenField == true} " +
            "match=${field?.text?.toString() == expected} " +
            "send=${evidence?.send?.isEnabled == true} back=${evidence?.back != null} ime=${labImeVisible()} " +
            "draftLen=${field?.text?.length ?: -1} expectedLen=${expected.length}"
    }

    private fun labBodyCount(root: AccessibilityNodeInfo, body: String): Int {
        val nodes = labNodes(root) ?: return -1
        val input = labChatEvidence(root)?.field ?: return -1
        fun relatedToInput(node: AccessibilityNodeInfo): Boolean {
            if (node == input || node.isEditable) return true
            var parent = node.parent
            repeat(12) {
                val current = parent ?: return false
                if (current == input || current.isEditable) return true
                parent = current.parent
            }
            return false
        }
        val normBody = com.dashpilotauto.app.engine.RouteLaunchProEngine.normalize(body)
        return nodes.count { node ->
            if (relatedToInput(node)) false else {
                val t = node.text?.toString()?.trim().orEmpty()
                val d = node.contentDescription?.toString()?.trim().orEmpty()
                val nt = com.dashpilotauto.app.engine.RouteLaunchProEngine.normalize(t)
                val nd = com.dashpilotauto.app.engine.RouteLaunchProEngine.normalize(d)
                t == body || d == body || nt == normBody || nd == normBody ||
                    nt == "tu: $normBody" || nt == "you: $normBody"
            }
        }
    }

    private fun labDispatch(stage: ProStage, expectedStage: String, body: String, root: AccessibilityNodeInfo) {
        val session = labSession
        val sourceWindow = root.windowId
        val expectedIdentity = labIdentity(root) ?: return
        if (labLedger.active != expectedIdentity) return
        val openedChatIdentity = expectedIdentity
        val rule = ProSettings.read(applicationContext, stage)
        val waitingMinutes = if (stage == ProStage.WAITING) ProSettings.waitMinutes(applicationContext) else null
        isActionLocked = true
        labLog("Retraso: ${stage.name} ${rule.delaySeconds}s")
        val historyAction = labHistory.messageAction(stage)
        fun finish(reason: String) {
            if (reason.startsWith("SEND_UNCERTAIN") || reason.startsWith("SEND_REQUEST_FAILED")) {
                // A previously reserved request remains blocked even if confirmation is unavailable.
                labHistoryEvent(expectedIdentity, historyAction, LabHistoryEvent.UNCERTAIN)
            }
            labLog(reason)
            labUnlock()
        }
        fun valid(): Boolean =
            labSession == session && labLedger.active == expectedIdentity && labMessageEnabled(stage) &&
                ProSettings.read(applicationContext, stage) == rule && labMessageBody(stage) == body &&
                (waitingMinutes == null || ProSettings.waitMinutes(applicationContext) == waitingMinutes)

        val recoveryDeadline = SystemClock.elapsedRealtime() +
            rule.delaySeconds * 1000L + 30_000L

        fun recoveryAvailable(): Boolean =
            valid() && SystemClock.elapsedRealtime() < recoveryDeadline

        fun prepareDispatch() {
            try {
                if (!valid()) { finish("LAB_RULE_CHANGED ${stage.name}"); return }
                if (labInteractionBlocked()) {
                    if (recoveryAvailable()) {
                        labLog("LAB_PAUSED: interaccion ${stage.name}")
                        handler.postDelayed({ prepareDispatch() }, 500L)
                    } else finish("LAB_PENDING ${stage.name}; reanudar en pantalla original")
                    return
                }
                val fresh = rootInActiveWindow
                val freshIdentity = labIdentity(fresh)
                if (freshIdentity != null && freshIdentity != expectedIdentity) {
                    finish("LAB_ORDER_CHANGED ${stage.name}")
                    return
                }
                if (!valid() || fresh == null || freshIdentity != expectedIdentity || fresh.windowId != sourceWindow ||
                    labObservation(fresh)?.let { !it.ambiguous && it.stage.name == expectedStage } != true ||
                    labNode(fresh, "chat_entry") == null || labNode(fresh, "chat_input") != null) {
                    if (recoveryAvailable()) {
                        labLog("LAB_PAUSED: esperando pantalla valida")
                        handler.postDelayed({ prepareDispatch() }, 300L)
                    } else {
                        finish("Cancelado: pantalla o regla cambiada")
                    }
                    return
                }
                // A chat-open request is not an actual send request.
                if (!labCanStart(stage)) {
                    finish("LAB_CHAT_RETRY_LIMIT ${stage.name}")
                    return
                }
                labChatStarts[stage] = (labChatStarts[stage] ?: 0) + 1
                if (!labClick(fresh, "chat_entry")) {
                    finish("No se pudo abrir chat: ${stage.name}")
                    return
                }
                labLog("CHAT_OPEN_REQUEST ${stage.name}")
                var preWriteDismissRequested = false
                var explicitHideRequested = false
                fun awaitChat(remaining: Int) {
                    try {
                        if (valid() && labInteractionBlocked()) {
                            if (recoveryAvailable()) {
                                labLog("LAB_PAUSED: interaccion en chat ${stage.name}")
                                handler.postDelayed({ awaitChat(remaining) }, 500L)
                            } else finish("LAB_CHAT_PAUSED_TIMEOUT ${stage.name}")
                            return
                        }
                        val chat = rootInActiveWindow
                        if (!valid() || chat == null || labNodes(chat) == null) {
                            if (recoveryAvailable()) {
                                labLog("LAB_PAUSED: esperando chat")
                                handler.postDelayed({ awaitChat(remaining) }, 300L)
                            } else {
                                finish("Cancelado: chat no activo")
                            }
                            return
                        }
                        if (chat.windowId != sourceWindow) {
                            if (recoveryAvailable()) {
                                handler.postDelayed({ awaitChat(remaining) }, 300L)
                            } else {
                                finish("Cancelado: ventana de chat inesperada")
                            }
                            return
                        }
                        val visibleIdentity = labIdentity(chat)
                        val treeIdentity = labIdentity(chat, visibleOnly = false)
                        if ((visibleIdentity != null && visibleIdentity != expectedIdentity) ||
                            (treeIdentity != null && treeIdentity != expectedIdentity)) {
                            finish("LAB_CHAT_ID_CHANGED ${stage.name}")
                            return
                        }
                        // Prefer the idempotent simulator control even if Android
                        // fails to report an IME window. Missing control is not a block.
                        if (!explicitHideRequested && labRequestExplicitHide(sourceWindow, expectedIdentity)) {
                            explicitHideRequested = true
                            handler.postDelayed({ awaitChat(remaining - 1) }, 650L)
                            return
                        }
                        // Fallback only when Android reports an actual keyboard.
                        if (!preWriteDismissRequested && labCanDismissIme(chat, sourceWindow)) {
                            preWriteDismissRequested = true
                            val closed = performGlobalAction(GLOBAL_ACTION_BACK)
                            android.util.Log.i("DashPilotChatPRO", "LAB_IME_PREWRITE_REQUEST=$closed")
                            handler.postDelayed({ awaitChat(remaining - 1) }, 650L)
                            return
                        }
                        val input = labNode(chat, "chat_input")
                        val send = labNode(chat, "send_message")
                        val back = labNode(chat, "chat_back")
                        if (input == null || send == null || back == null || visibleIdentity != expectedIdentity) {
                            if (remaining > 0) handler.postDelayed({ awaitChat(remaining - 1) }, 300L)
                            else finish("LAB_CHAT_BLOCKED ${stage.name} input=${input != null} send=${send != null} back=${back != null} identity=${visibleIdentity == expectedIdentity} ime=${labImeVisible()}")
                            return
                        }
                        if (!input.isEditable || !input.isEnabled ||
                            !labDraftEmpty(input)) {
                            finish("Borrador existente o campo no editable")
                            return
                        }
                        val chatWindow = chat.windowId
                        val baseline = labBodyCount(chat, body)
                        if (baseline < 0 || labIdentity(rootInActiveWindow) != expectedIdentity ||
                            !labSetDraftWithoutFocus(input, body)) {
                            finish("No se pudo escribir borrador sin foco")
                            return
                        }
                        android.util.Log.i("DashPilotChatPRO", "LAB_DRAFT_SET_REQUEST ${stage.name}")
                        var imeDismissRequested = false
                        var postWriteExplicitHide = false
                        var rewriteRequested = false
                        var draftInterrupted = false
                        var draftDiagnostic = ""
                        fun awaitSend(remainingSend: Int) {
                            try {
                                if (valid() && labInteractionBlocked()) {
                                    draftInterrupted = true
                                    if (recoveryAvailable()) {
                                        labLog("LAB_PAUSED: interaccion con borrador ${stage.name}")
                                        handler.postDelayed({ awaitSend(remainingSend) }, 500L)
                                    } else finish("LAB_DRAFT_PENDING ${stage.name}; revisar chat")
                                    return
                                }
                                val current = rootInActiveWindow
                                if (!valid() || current == null || current.windowId != chatWindow ||
                                    labNodes(current) == null) {
                                    if (recoveryAvailable()) {
                                        labLog("LAB_PAUSED: borrador pendiente")
                                        handler.postDelayed({
                                            awaitSend(remainingSend)
                                        }, 300L)
                                    } else {
                                        finish("Envio cancelado: chat cambio")
                                    }
                                    return
                                }
                                val currentIdentity = labIdentity(current)
                                if (!postWriteExplicitHide &&
                                    (labImeVisible() || labChatEvidence(current)?.field?.isVisibleToUser != true) &&
                                    labRequestExplicitHide(chatWindow, expectedIdentity)) {
                                    postWriteExplicitHide = true
                                    handler.postDelayed({ awaitSend(remainingSend - 1) }, 650L)
                                    return
                                }
                                if (currentIdentity != openedChatIdentity) {
                                    val hiddenIdentity = labIdentity(current, visibleOnly = false)
                                    if (currentIdentity != null || (hiddenIdentity != null && hiddenIdentity != openedChatIdentity)) {
                                        finish("LAB_CHAT_ID_CHANGED ${stage.name}; revisar chat")
                                        return
                                    }
                                    if (!imeDismissRequested && labCanDismissIme(current, chatWindow)) {
                                        imeDismissRequested = true
                                        val closed = performGlobalAction(GLOBAL_ACTION_BACK)
                                        android.util.Log.i("DashPilotChatPRO", "LAB_IME_ID_RECOVERY_REQUEST=$closed")
                                        handler.postDelayed({ awaitSend(remainingSend - 1) }, 650L)
                                    } else if (remainingSend > 0 && recoveryAvailable()) {
                                        handler.postDelayed({ awaitSend(remainingSend - 1) }, 300L)
                                    } else finish("LAB_CHAT_ID_UNVERIFIED ${stage.name}; revisar chat")
                                    return
                                }
                                val evidence = labChatEvidence(current)
                                val field = evidence?.field
                                val button = evidence?.send
                                val currentBodyCount = labBodyCount(current, body)
                                if (currentBodyCount > baseline) {
                                    // The message may have been sent manually during an interruption.
                                    labMessageAttempts.add(stage)
                                    labHistoryEvent(expectedIdentity, historyAction, LabHistoryEvent.OBSERVED)
                                    finish("LAB_MESSAGE_ALREADY_VISIBLE ${stage.name}; sin reenvio")
                                    return
                                }
                                if (draftInterrupted && field != null && labDraftEmpty(field)) {
                                    // An empty draft after user interaction is not proof of a lost write.
                                    labMessageAttempts.add(stage)
                                    labHistoryEvent(expectedIdentity, historyAction, LabHistoryEvent.SUPPRESSED)
                                    finish("LAB_DRAFT_CHANGED ${stage.name}; revisar chat, sin reenvio")
                                    return
                                }
                                val diagnostic = labDraftDiagnostic(evidence, body)
                                if (diagnostic != draftDiagnostic) {
                                    draftDiagnostic = diagnostic
                                    android.util.Log.i("DashPilotChatPRO", "LAB_DRAFT_STATE ${stage.name} $diagnostic")
                                }
                                // Close only a currently observed input-method window, once, in the
                                // synthetic chat. Then resolve all nodes again after recomposition.
                                if (!imeDismissRequested && labCanDismissIme(current, chatWindow)) {
                                    imeDismissRequested = true
                                    val closed = performGlobalAction(GLOBAL_ACTION_BACK)
                                    android.util.Log.i("DashPilotChatPRO", "LAB_IME_DISMISS_REQUEST=$closed")
                                    handler.postDelayed({ awaitSend(remainingSend - 1) }, 650L)
                                    return
                                }
                                val allowed = com.dashpilotauto.app.engine.LabDraftGate.canSend(
                                    editorPresent = field != null,
                                    observed = field?.text?.toString(),
                                    expected = body,
                                    sendEnabled = button != null && button.isEnabled && button.isVisibleToUser,
                                    backPresent = evidence?.back != null
                                )
                                if (!allowed) {
                                    // Compose may discard the initial set-text during the IME
                                    // transition. A single retry is safe only while the same
                                    // verified chat is open and its editor is visibly empty.
                                    if (!draftInterrupted && !rewriteRequested && remainingSend in 1..15 &&
                                        !labImeVisible() && field != null && field.isVisibleToUser &&
                                        evidence != null && evidence.send?.isEnabled == true && evidence.back != null &&
                                        labDraftEmpty(field)) {
                                        rewriteRequested = true
                                        val rewritten = labSetDraftWithoutFocus(field, body)
                                        android.util.Log.i("DashPilotChatPRO", "LAB_DRAFT_REWRITE_REQUEST=$rewritten")
                                    }
                                    if (remainingSend > 0) handler.postDelayed({ awaitSend(remainingSend - 1) }, 300L)
                                    else finish("LAB_DRAFT_BLOCKED ${stage.name} $diagnostic")
                                    return
                                }
                                labLog("LAB_DRAFT_VERIFIED ${stage.name}")
                                // Reserve BEFORE the first send request. Never retry after a request.
                                if (!valid() || labIdentity(rootInActiveWindow) != expectedIdentity) {
                                    finish("LAB_CHAT_ID_UNVERIFIED ${stage.name}; revisar chat")
                                    return
                                }
                                if (!labMessageAttempts.add(stage)) {
                                    finish("LAB_DUPLICATE_BLOCKED ${stage.name}")
                                    return
                                }
                                if (!labHistoryEvent(expectedIdentity, historyAction, LabHistoryEvent.RESERVED)) {
                                    finish("LAB_HISTORY_WRITE_BLOCKED ${stage.name}; no se envió")
                                    return
                                }
                                if (!labClickVerifiedTarget(button, chatWindow)) {
                                    finish("SEND_REQUEST_FAILED ${stage.name}; sin reintento")
                                    return
                                }
                                labLog("SEND_REQUEST ${stage.name}")
                                fun verify(remainingVerify: Int) {
                                    try {
                                        if (labInteractionBlocked() && recoveryAvailable()) {
                                            handler.postDelayed({ verify(remainingVerify) }, 500L)
                                            return
                                        }
                                        val after = rootInActiveWindow
                                        if (after == null || after.windowId != chatWindow || labNodes(after) == null ||
                                            labIdentity(after) != openedChatIdentity) {
                                            if (recoveryAvailable() && remainingVerify > 0) {
                                                handler.postDelayed({ verify(remainingVerify - 1) }, 500L)
                                            } else finish("SEND_UNCERTAIN ${stage.name}; sin reintento")
                                            return
                                        }
                                        val afterEvidence = labChatEvidence(after)
                                        val draft = afterEvidence?.field
                                        if (draft != null && labDraftEmpty(draft) &&
                                            labBodyCount(after, body) > baseline) {
                                            labHistoryEvent(expectedIdentity, historyAction, LabHistoryEvent.VISIBLE)
                                            lastSentStageName = stage.name
                                            lastMessageDispatchMs = SystemClock.elapsedRealtime()
                                            val returned = if (valid() && !labInteractionBlocked()) labClickVerifiedTarget(afterEvidence?.back, chatWindow) else false
                                            labLog("LAB_MESSAGE_VISIBLE ${stage.name} backRequested=$returned")
                                            if (!returned) {
                                                labUnlock()
                                                return
                                            }
                                            // A requested back click does not itself prove the route screen returned.
                                            fun verifyReturn(remainingReturn: Int) {
                                                try {
                                                    val returnedRoot = rootInActiveWindow
                                                    val returnedStage = returnedRoot?.let { labObservation(it) }
                                                    if (labSession == session && labIdentity(returnedRoot) == expectedIdentity && returnedStage != null && returnedStage.stage.name == expectedStage && !returnedStage.ambiguous) {
                                                        labHistoryEvent(expectedIdentity, historyAction, LabHistoryEvent.RETURNED)
                                                        finish("LAB_RETURN_CONFIRMED ${stage.name}")
                                                    } else if (remainingReturn > 0) {
                                                        handler.postDelayed({ verifyReturn(remainingReturn - 1) }, 250L)
                                                    } else finish("LAB_RETURN_UNCERTAIN ${stage.name}")
                                                } catch (_: Exception) { finish("LAB_RETURN_UNCERTAIN ${stage.name}") }
                                            }
                                            handler.postDelayed({ verifyReturn(12) }, 250L)
                                        } else if (remainingVerify > 0) {
                                            handler.postDelayed({ verify(remainingVerify - 1) }, 300L)
                                        } else finish("SEND_UNCERTAIN ${stage.name}; sin reintento")
                                    } catch (_: Exception) { finish("SEND_UNCERTAIN ${stage.name}") }
                                }
                                handler.postDelayed({ verify(12) }, 300L)
                            } catch (_: Exception) { finish("Error verificando envio") }
                        }
                        handler.postDelayed({ awaitSend(30) }, 500L)
                    } catch (_: Exception) { finish("Error abriendo chat") }
                }
                handler.postDelayed({ awaitChat(24) }, 750L)
            } catch (_: Exception) { finish("Error preparando mensaje") }
        }

        handler.postDelayed({
            prepareDispatch()
        }, rule.delaySeconds * 1000L)
    }

    private fun labRouteLog(reason: String) {
        if (labRouteLastReason != reason) {
            labRouteLastReason = reason
            android.util.Log.i("DashPilotRoutePRO", "LAB $reason")
        }
    }

    private fun labRoute(root: AccessibilityNodeInfo, stage: String, leg: com.dashpilotauto.app.engine.RouteLegPro): Boolean {
        if (!routeAutomationEnabledPro(leg)) {
            labRouteLog("leg=${leg.name} bloqueada: revisa interruptores de indicaciones")
            return false
        }
        val expectedIdentity = labIdentity(root) ?: return false
        val labStopKey = "${leg.name}|$expectedIdentity"
        if (labLedger.active != expectedIdentity || leg.name in labRouteAttempts || labStopKey in labRouteAttempts) return false
        val exact = labNode(root, "directions") != null
        val fallbackPlan = if (!exact) createRoutePlanPro(collectTexts(root)) else null
        if (!exact && (fallbackPlan?.leg != leg || findExactDirectionsNodePro(root, "com.dashersim.pro") == null)) {
            labRouteLog("leg=${leg.name} bloqueada: boton o destino sin verificar")
            return false
        }
        val session = labSession
        val window = root.windowId
        val delay = if (AppPrefs.isRouteDelayEnabled(applicationContext))
            AppPrefs.getRouteDelaySeconds(applicationContext).coerceIn(0, 15) * 1000L else 0L
        isActionLocked = true
        handler.postDelayed({
            try {
                val fresh = rootInActiveWindow
                if (labSession != session || !labEnabled() || !routeAutomationEnabledPro(leg) ||
                    fresh == null || fresh.windowId != window || labIdentity(fresh) != expectedIdentity ||
                    labObservation(fresh)?.let { !it.ambiguous && it.stage.name == stage } != true) return@postDelayed
                val target = if (!exact) {
                    if (createRoutePlanPro(collectTexts(fresh)) != fallbackPlan) return@postDelayed
                    findExactDirectionsNodePro(fresh, "com.dashersim.pro") ?: return@postDelayed
                } else null
                labRouteAttempts.add(labStopKey)
                if (!labHistoryEvent(expectedIdentity, labHistory.routeAction(leg.name), LabHistoryEvent.RESERVED)) {
                    labRouteLog("LAB_HISTORY_WRITE_BLOCKED leg=${leg.name}")
                    return@postDelayed
                }
                val requested = if (exact) labClick(fresh, "directions")
                    else {
                        target?.let { t ->
                            val r = android.graphics.Rect()
                            t.getBoundsInScreen(r)
                            if (!r.isEmpty) AutoclickVisualAndRouteGuard.showTapIndicator(applicationContext, r.exactCenterX(), r.exactCenterY(), TapActionType.ROUTE, "INDICACIONES SIM")
                        }
                        target?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
                    }
                if (requested) labRoutePendingLeg = leg.name
                else labHistoryEvent(expectedIdentity, labHistory.routeAction(leg.name), LabHistoryEvent.UNCERTAIN)
                com.dashpilotauto.app.data.RouteTelemetryProRuntime.recordRequest(leg.name, requested)
                android.util.Log.i("DashPilotRoutePRO", "LAB leg=${leg.name} actionRequested=$requested")
            } catch (_: Exception) {
                android.util.Log.w("DashPilotRoutePRO", "LAB route error")
            } finally { handler.postDelayed({ labUnlock() }, 600L) }
        }, delay)
        return true
    }

    // Returns true for every non-offer LAB screen, including unknown/protected states.
    private fun handleLabAutomation(root: AccessibilityNodeInfo, texts: List<String>): Boolean {
        val nodes = labNodes(root) ?: run {
            labStoreWait.reset()
            return true
        }
        val ids = nodes.mapNotNull { it.viewIdResourceName }.toSet()
        fun has(name: String): Boolean =
            com.dashpilotauto.app.engine.LabDeliveryRecognition.id(name) in ids ||
                (name in setOf("chat_entry", "chat_input", "send_message", "chat_back", "directions") &&
                    labRoleNodes(nodes, name).size == 1)
        val obs = com.dashpilotauto.app.engine.LabDeliveryRecognition.stage(ids, texts)
        val stage = obs.stage.name
        val now = SystemClock.elapsedRealtime()
        val offer = texts.any { it.equals("aceptar", true) || it.equals("accept", true) } &&
            texts.any { it.equals("rechazar", true) || it.equals("decline", true) }
        val rejectConfirmation = texts.any {
            it.equals("rechazar oferta", true) || it.equals("confirmar rechazo", true) ||
                it.equals("decline offer", true) || it.contains("¿confirmas que quieres rechazar", true)
        }
        if (rejectConfirmation) { labStoreWait.reset(); return false }
        if (offer || has("launch_random") || has("launch_reference") ||
            com.dashpilotauto.app.engine.LabDeliveryRecognition.isIdle(texts)) {
            if (labStage != "IDLE") labResetSession()
            labStoreWait.reset()
            labStage = "IDLE"
            if (!offer) labLog("Sin orden activa; esperando nueva oferta LAB")
            return !offer
        }
        if (has("chat_input") || has("chat_back") || has("send_message")) {
            labStoreWait.reset()
            if (isActionLocked) return true
            if (labEnabled() && labLedger.active != null && labIdentity(root) == labLedger.active &&
                has("chat_input") && has("send_message") && has("chat_back")) {
                val manual = AppPrefs.consumePendingBubbleMessage()
                if (!manual.isNullOrBlank()) {
                    isActionLocked = true
                    lastMessageDispatchMs = SystemClock.elapsedRealtime()
                    pasteAndSendInDoorDashChat(root, manual, "MSG_MANUAL_LAB")
                    handler.postDelayed({ labUnlock() }, 2200L)
                }
            }
            return true
        }
        if (obs.ambiguous) { labStoreWait.reset(); labLog("Etapa ambigua"); return true }
        val identity = labIdentity(root)
        if (identity == null) {
            labStoreWait.reset()
            // Receipt/photo screens intentionally have no actionable identity.
            return true
        }
        if (labLedger.active != identity) {
            labResetSession()
            if (!labLedger.selectStop(identity)) {
                labLog("LAB_IDENTITY_CONFLICT: pedido y destinatario no coinciden")
                return true
            }
            val history = runCatching { labHistory.openStop(identity) }.getOrNull()
            if (history == null) {
                labLedger.deactivate()
                labLog("LAB_HISTORY_BLOCKED: identidad o almacenamiento no verificado")
                return true
            }
            labOrderState = requireNotNull(labLedger.state)
            labOrderState.messageAttempts.addAll(history.messageAttempts)
            labOrderState.routeAttempts.addAll(history.routeAttempts)
            labOrderState.customerNavigation = labOrderState.customerNavigation || history.customerNavigation
            labLog("LAB_ORDER_SWITCH ${identity.orderId}")
            android.util.Log.i("DashPilotChatPRO",
                "LAB_HISTORY_RESTORED ${identity.orderId} messages=${history.messageAttempts.size} routes=${history.routeAttempts.size}")
        }
        if (labStage != stage) {
            labStage = stage
            android.util.Log.i("DashPilotChatPRO", "LAB_STAGE $stage")
        }
        val verifiedWaiting =
            stage in setOf("ARRIVED_STORE", "WAITING_ORDER") &&
                has("chat_entry") && labMessageEnabled(ProStage.WAITING) &&
                labCanStart(ProStage.WAITING)
        labStoreWait.observe(now, verifiedWaiting)

        if (stage == "NAVIGATION" && labRoutePendingLeg.isNotEmpty()) {
            labHistoryEvent(identity, labHistory.routeAction(labRoutePendingLeg), LabHistoryEvent.NAVIGATION_VISIBLE)
            if (labRoutePendingLeg == "TO_CUSTOMER") labCustomerNavigation = true
            android.util.Log.i("DashPilotRoutePRO", "LAB NAVIGATION_VISIBLE leg=$labRoutePendingLeg")
            labRoutePendingLeg = ""
        }
        if (!labEnabled() || isActionLocked) return true
        currentDeliveryStageName = when (stage) {
            "ARRIVED_STORE", "WAITING_ORDER" -> MessageStage.ARRIVE_STORE.name
            "PICKED_UP", "DELIVERY_CONTEXT" -> MessageStage.AFTER_CONFIRM_ORDER.name
            "ARRIVED_DESTINATION" -> MessageStage.BEFORE_DELIVERY.name
            else -> "ESPERA"
        }
        handleAdvancedRealTimeSignals("com.dashersim.pro", texts)
        if (!labEnabled()) return true
        // Use verified synthetic identity for dynamic templates, not the prior order.
        AppPrefs.setDetectedCustomerAndStore(identity.recipient, identity.store)
        val manual = if (has("chat_entry") && stage !in setOf(
            "RECEIPT_SCAN", "DELIVERY_CHECKLIST", "PHOTO_PENDING", "FINALIZATION_PENDING"
        )) AppPrefs.consumePendingBubbleMessage() else null
        if (!manual.isNullOrBlank()) {
            isActionLocked = true
            lastMessageDispatchMs = now
            pasteAndSendInDoorDashChat(root, manual, "MSG_MANUAL_LAB")
            handler.postDelayed({ labUnlock() }, 2200L)
            return true
        }
        val eligible = labStageCandidates(stage, now)
        val candidate = eligible.firstOrNull {
            labCanStart(it) && labMessageEnabled(it)
        }
        if (verifiedWaiting && candidate == null) {
            val remainingMs = labStoreWait.remainingMs(now,
                ProSettings.waitMinutes(applicationContext) * 60_000L)
            // Update diagnostics in 15-second increments, not on every event.
            val remainingSeconds = ((remainingMs + 14_999L) / 15_000L) * 15L
            labLog("LAB_WAIT restante=${remainingSeconds}s")
        }
        if (eligible.isNotEmpty() && candidate == null &&
            !AppPrefs.isAutoMessagesMasterEnabled(applicationContext)) {
            labLog("Mensajes automaticos desactivados")
        } else if (eligible.isNotEmpty() && candidate == null &&
            !AppPrefs.isMsgAutoPressSendEnabled(applicationContext)) {
            labLog("Autoenviar desactivado")
        }
        if (candidate != null && has("chat_entry")) {
            if (labInteractionBlocked()) {
                labLog("LAB_PAUSED: interaccion ${candidate.name}; pendiente")
                return true
            }
            val body = labMessageBody(candidate)
            if (body != null) {
                labDispatch(candidate, stage, body, root)
                return true
            }
            labLog("Plantilla invalida: ${candidate.name}")
        } else if (candidate != null) {
            labLog("Sin chat disponible: ${candidate.name}")
        }
        when (stage) {
            "TO_STORE" -> labRoute(root, stage, com.dashpilotauto.app.engine.RouteLegPro.TO_STORE)
            "DELIVERY_CONTEXT" -> labRoute(root, stage, com.dashpilotauto.app.engine.RouteLegPro.TO_CUSTOMER)
        }
        return true
    }

    private val messageDispatchTransactionsPro =
        com.dashpilotauto.app.engine.MessageDispatchTransactionEngine()

    private val multiOrderSessionPro =
        com.dashpilotauto.app.engine.MultiOrderSessionEngine()

    // PRO_TELEMETRY_THROTTLE
    private var lastSmartChatProbeMs = 0L

    private var lastSmartChatSignature = ""

    private fun inspectSmartChatPro(
        root: AccessibilityNodeInfo,
        texts: List<String>
    ) {
        val expectedPackagePro = if (
            simulatorHost()
        ) {
            "com.dashersim.pro"
        } else {
            "com.doordash.driverapp"
        }

        if (
            root.packageName?.toString() !=
            expectedPackagePro
        ) return

        val probeNow =
            SystemClock.elapsedRealtime()

        val probeGap =
            probeNow - lastSmartChatProbeMs

        if (
            lastSmartChatProbeMs > 0L &&
            probeGap in 0L..749L
        ) {
            return
        }

        lastSmartChatProbeMs = probeNow

        runCatching {
            val nodes = mutableListOf<
                com.dashpilotauto.app.engine.SmartChatControl
            >()

            val queue = java.util.ArrayDeque<
                AccessibilityNodeInfo
            >()

            queue.add(root)

            var scanned = 0

            while (
                queue.isNotEmpty() &&
                scanned < 600
            ) {
                val node = queue.removeFirst()
                scanned++

                if (
                    node.packageName?.toString() !=
                    expectedPackagePro
                ) continue

                nodes.add(
                    com.dashpilotauto.app.engine.SmartChatControl(
                        text = node.text?.toString().orEmpty(),
                        description =
                            node.contentDescription
                                ?.toString().orEmpty(),
                        resourceId =
                            node.viewIdResourceName.orEmpty(),
                        clickable =
                            node.isClickable ||
                            node.parent?.isClickable == true,
                        editable = node.isEditable ||
                            node.className
                                ?.toString()
                                ?.contains("EditText") == true,
                        enabled = node.isEnabled,
                        visible = node.isVisibleToUser
                    )
                )

                for (i in 0 until node.childCount) {
                    node.getChild(i)?.let { queue.add(it) }
                }
            }

            val isLabProbe = simulatorHost()
            val observation = if (isLabProbe && queue.isEmpty()) {
                com.dashpilotauto.app.engine.LabDeliveryRecognition.stage(
                    nodes.filter { it.visible }.map { it.resourceId }.toSet(), texts
                )
            } else com.dashpilotauto.app.engine.DeliveryStageDetectionEngine.detect(texts)

            val stage = observation.stage.name

            val identityEvidence =
                com.dashpilotauto.app.engine
                    .MultiOrderSessionEngine.extractEvidence(
                        texts = texts,
                        stage = if (observation.ambiguous) {
                            "UNKNOWN"
                        } else {
                            stage
                        }
                    )

            val orderSessionState =
                multiOrderSessionPro.observe(
                    evidence = identityEvidence,
                    stage = stage,
                    nowMs = SystemClock.elapsedRealtime()
                )


            val result = if (isLabProbe) {
                labChatRecognition(root, stage, queue.isEmpty())
            } else
                com.dashpilotauto.app.engine
                    .SmartChatRecognitionEngine.analyze(
                        controls = nodes,
                        stage = stage,
                        completeTree = queue.isEmpty()
                    )



            val proRules = ProSettings.readAll(applicationContext)
            val configuredCount = proRules.values.count { it.enabled }
            val masterOn = AppPrefs.isAutoMessagesMasterEnabled(applicationContext)

            val waitData = com.dashpilotauto.app.data
                .RouteTelemetryProRuntime.state.value.telemetry

            val waitReached =
                waitData.phase.name == "STORE_WAIT" &&
                waitData.currentPhaseMs >=
                    ProSettings.waitMinutes(applicationContext) * 60000L

            val candidate = if (isLabProbe) {
                if (observation.ambiguous) null
                else labStageCandidates(stage, probeNow).firstOrNull {
                    proRules[it]?.enabled == true && labCanStart(it)
                }
            } else if (observation.ambiguous) null else when (stage) {
                "ARRIVED_STORE", "WAITING_ORDER" ->
                    if (
                        proRules[ProStage.WAITING]?.enabled == true &&
                        (waitReached || proRules[ProStage.ARRIVAL]?.enabled != true)
                    ) ProStage.WAITING else ProStage.ARRIVAL

                "PICKED_UP", "DELIVERY_CONTEXT" -> ProStage.PICKUP
                "EN_ROUTE" -> ProStage.ROUTE
                "ACCESS_NOTICE" -> ProStage.ACCESS
                "LOCATION_ISSUE" -> ProStage.LOCATION
                "DELIVERED" -> ProStage.COMPLETED
                else -> null
            }

            val rule = candidate?.let { proRules[it] }

            val template = rule?.templateId?.let { id ->
                AppPrefs.messageTemplates.value.firstOrNull {
                    it.id == id && it.enabled
                }
            }

            val key = if (
                candidate != null &&
                !identityEvidence.orderKey.isNullOrBlank() &&
                !identityEvidence.recipientKey.isNullOrBlank()
            ) {
                ProKey(
                    requireNotNull(identityEvidence.orderKey),
                    requireNotNull(identityEvidence.recipientKey),
                    candidate.name
                )
            } else null

            val previous = key?.let {
                messageDispatchTransactionsPro.status(it)
            }

            val check = candidate?.let {
                ProGuard.evaluate(
                    ProEvidence(
                        stage = it,
                        expectedOrderKey = identityEvidence.orderKey,
                        observedOrderKey = null,
                        expectedRecipientKey = identityEvidence.recipientKey,
                        observedRecipientKey = null,
                        stageVerified = false,
                        freshObservation = true,
                        chatVerified = false,
                        correctPackage = true,
                        ruleEnabled = masterOn && rule?.enabled == true,
                        delaySatisfied = false,
                        alreadyAttempted = previous != null &&
                            previous != ProStatus.CANCELLED,
                        draftEmpty = false,
                        incidentConfirmed = false,
                        message = template?.body.orEmpty()
                    )
                )
            }

            val labVisibleIdentity = if (isLabProbe && queue.isEmpty() && !observation.ambiguous)
                labIdentity(root) else null
            val displayedIdentity = if (isLabProbe) {
                if (labVisibleIdentity != null && labVisibleIdentity == labLedger.active) "VERIFIED"
                else "UNVERIFIED"
            } else orderSessionState.state.name
            // Only count the currently verified LAB identity, not all historical records.
            val displayedSessions = if (isLabProbe) {
                if (displayedIdentity == "VERIFIED") 1 else 0
            } else orderSessionState.activeSessions

            val reason = when {
                result.state.name == "PROTECTED_SCREEN" -> "Pantalla protegida"
                observation.ambiguous -> "Etapa ambigua"
                !masterOn -> "Mensajes desactivados"
                isLabProbe && configuredCount == 0 -> "Activa una regla de prueba LAB"
                isLabProbe && !AppPrefs.isMsgAutoPressSendEnabled(applicationContext) -> "Autoenviar desactivado"
                isLabProbe && candidate != null && result.state.name == "ENTRY_CANDIDATE" -> "Chat reconocido; etapa configurada"
                isLabProbe && candidate != null && result.state.name == "UNKNOWN" -> "Sin chat disponible para la etapa"
                isLabProbe -> labLastReason
                candidate == null -> "Sin etapa de mensaje"
                rule?.enabled != true -> "Etapa desactivada"
                template == null -> "Plantilla no configurada"
                candidate == ProStage.WAITING && !waitReached ->
                    "Espera observada insuficiente"
                orderSessionState.state.name == "CONFLICT" -> "Conflicto de identidad"
                result.state.name != "CHAT_CANDIDATE" -> "Chat no detectado"
                else -> check?.reason ?: "Pendiente de verificar"
            }

            com.dashpilotauto.app.data
                .SmartChatProRuntime.publish(
                    stage = stage,
                    chatState = result.state.name,
                    identityState = displayedIdentity,
                    activeSessions = displayedSessions,
                    entryCount = result.entryCount,
                    inputCount = result.inputCount,
                    sendCount = result.sendCount,
                    enabledSendCount = result.enabledSendCount,
                    ambiguousStage = observation.ambiguous,
                    configuredStageCount = configuredCount,
                    candidateStage = candidate?.label.orEmpty(),
                    dispatchReason = reason,
                    dispatchDelaySeconds = rule?.delaySeconds ?: 0
                )

            com.dashpilotauto.app.data
                .RouteTelemetryProRuntime.observe(
                    stage = stage,
                    ambiguous = observation.ambiguous
                )

            val signature =
                "stage=$stage " +
                "state=${result.state} " +
                "entry=${result.entryCount} " +
                "input=${result.inputCount} " +
                "send=${result.sendCount} " +
                "enabledSend=${result.enabledSendCount} " +
                "identity=$displayedIdentity " +
                "sessions=$displayedSessions " +
                "rules=$configuredCount reason=$reason"

            if (signature != lastSmartChatSignature) {

                lastSmartChatSignature = signature

                android.util.Log.i(
                    "DashPilotChatPRO",
                    signature
                )

                val safeIds = nodes
                    .filter {
                        it.visible &&
                        (it.clickable || it.editable)
                    }
                    .map { it.resourceId }
                    .filter {
                        it.matches(
                            Regex(
                                "[a-zA-Z0-9_.]+:id/[a-zA-Z0-9_]+"
                            )
                        )
                    }
                    .distinct()
                    .take(30)

                android.util.Log.i(
                    "DashPilotChatPRO",
                    "controlIds=" + safeIds.joinToString(",")
                )
            }
        }
    }

    private fun tryHandleDoorDashMessages(root: AccessibilityNodeInfo, pkg: String, texts: List<String>): Boolean {
        val isMsgCapablePkg = pkg == "com.doordash.driverapp" ||
                (pkg == "com.dashersim.pro" && AppPrefs.isPackageAllowedForOffers(applicationContext, pkg, packageName))
        if (!isMsgCapablePkg) return false

        val now = SystemClock.elapsedRealtime()
        val manualQueued = AppPrefs.consumePendingBubbleMessage()
        if (!manualQueued.isNullOrBlank()) {
            isActionLocked = true
            lastMessageDispatchMs = now
            pasteAndSendInDoorDashChat(root, manualQueued, "MSG_MANUAL")
            handler.postDelayed({ isActionLocked = false; AppPrefs.setBubbleTouchPassthrough(false) }, 1100L)
            return true
        }
        if (!AppPrefs.isAutoMessagesMasterEnabled(applicationContext)) {
            currentDeliveryStageName = "ESPERA"
            queuedStageToSend = null
            return false
        }

        val detectedCust = extractCustomerNameSmart(texts)
        val detectedStore = extractStoreNameSmart(texts, pendingEval?.merchant.orEmpty())
        AppPrefs.setDetectedCustomerAndStore(detectedCust, detectedStore)
        ensureOrderSession(
            detectedStore.ifBlank { AppPrefs.activeStoreName.value.ifBlank { pendingEval?.merchant.orEmpty() } },
            detectedCust.ifBlank { AppPrefs.activeCustomerName.value }
        )


        val stageObservation = com.dashpilotauto.app.engine.DeliveryStageDetectionEngine.detect(texts)

        val detectedStage = if (stageObservation.ambiguous) {
            null
        } else {
            when (stageObservation.stage.name) {

                "ARRIVED_STORE",
                "WAITING_ORDER" ->
                    MessageStage.ARRIVE_STORE

                "PICKED_UP",
                "DELIVERY_CONTEXT" ->
                    MessageStage.AFTER_CONFIRM_ORDER

                "ARRIVED_DESTINATION" ->
                    MessageStage.BEFORE_DELIVERY

                else -> null
            }
        }

        currentDeliveryStageName =
            detectedStage?.name ?: "ESPERA"

        if (detectedStage == null) {
            queuedStageToSend = null
            return false
        }

        // Real orders: do not register unverified dispatches.
        if (pkg == "com.doordash.driverapp") {
            queuedStageToSend = null
            return false
        }

        val persistedStages = AppPrefs.getSentStagesForOrder(applicationContext, currentOrderSessionKey)
        if (sentStagesForOrder.contains(detectedStage.name) || persistedStages.contains(detectedStage.name)) {
            sentStagesForOrder.add(detectedStage.name)
            if (queuedStageToSend == detectedStage) queuedStageToSend = null
            return false
        }

        val stageEnabled = when (detectedStage) {
            MessageStage.ARRIVE_STORE -> AppPrefs.isMsgArriveStoreEnabled(applicationContext)
            MessageStage.AFTER_CONFIRM_ORDER -> AppPrefs.isMsgAfterConfirmEnabled(applicationContext)
            MessageStage.BEFORE_DELIVERY -> AppPrefs.isMsgBeforeDeliveryEnabled(applicationContext)
            else -> false
        }
        if (!stageEnabled) return false

        val tplBody = AppPrefs.getActiveTemplateForStage(applicationContext, detectedStage)?.body?.trim().orEmpty()
        if (tplBody.isBlank()) return false

        val hasChatUiNow = findEditableChatField(root) != null ||
                AutoAcceptRejectOptimizer.findNodeByLabels(root, listOf("mensaje", "message", "chat", "enviar mensaje", "sms")) != null
        if (!hasChatUiNow) {
            queuedStageToSend = detectedStage
            return false
        }
        if (now - lastMessageDispatchMs < 2500L) return false

        val delaySeconds = when (detectedStage) {
            MessageStage.ARRIVE_STORE -> AppPrefs.getMsgArriveStoreDelay(applicationContext)
            MessageStage.AFTER_CONFIRM_ORDER -> AppPrefs.getMsgAfterConfirmDelay(applicationContext)
            MessageStage.BEFORE_DELIVERY -> AppPrefs.getMsgBeforeDeliveryDelay(applicationContext)
            else -> 0
        }
        queuedStageToSend = null
        sentStagesForOrder.add(detectedStage.name)
        AppPrefs.markStageSentForOrder(applicationContext, currentOrderSessionKey, detectedStage.name)
        lastSentStageName = detectedStage.name
        isActionLocked = true
        lastMessageDispatchMs = now
        handler.postDelayed({
            pasteAndSendInDoorDashChat(rootInActiveWindow ?: root, tplBody, "STAGE_${detectedStage.name}")
            handler.postDelayed({ isActionLocked = false; AppPrefs.setBubbleTouchPassthrough(false) }, 1000L)
        }, delaySeconds * 1000L)
        return true
    }

    private fun recordAutoclickTelemetryByText(textLower: String) {
        when {
            textLower.contains("accept") || textLower.contains("aceptar") ->
                com.dashpilotauto.app.billing.AutoclickTelemetry.recordAccept(applicationContext)
            textLower.contains("decline") || textLower.contains("reject") || textLower.contains("rechazar") ->
                com.dashpilotauto.app.billing.AutoclickTelemetry.recordReject(applicationContext)
            textLower.contains("indicaciones") || textLower.contains("directions") || textLower.contains("navigate") ->
                com.dashpilotauto.app.billing.AutoclickTelemetry.recordNav(applicationContext)
            textLower.contains("send") || textLower.contains("enviar") || textLower.contains("message") || textLower.contains("mensaje") ->
                com.dashpilotauto.app.billing.AutoclickTelemetry.recordMsg(applicationContext)
        }
    }

    private fun clickNodeOrCenterBounds(node: AccessibilityNodeInfo): Boolean {
        if (AutoclickVisualAndRouteGuard.isPausedByHumanTouch()) {
            return false
        }
        val tapRect = android.graphics.Rect()
        node.getBoundsInScreen(tapRect)
        if (!tapRect.isEmpty) {
            val rawLbl = (node.text ?: node.contentDescription ?: "").toString()
            val lowLbl = rawLbl.lowercase()
            val tapType = when {
                lowLbl.contains("aceptar") || lowLbl.contains("accept") -> TapActionType.ACCEPT
                lowLbl.contains("rechazar") || lowLbl.contains("decline") || lowLbl.contains("reject") -> TapActionType.REJECT
                lowLbl.contains("indicacion") || lowLbl.contains("direction") || lowLbl.contains("navegar") -> TapActionType.ROUTE
                lowLbl.contains("enviar") || lowLbl.contains("mensaje") || lowLbl.contains("send") || lowLbl.contains("message") -> TapActionType.MESSAGE
                else -> TapActionType.GENERIC
            }
            AutoclickVisualAndRouteGuard.showTapIndicator(
                this,
                tapRect.exactCenterX(),
                tapRect.exactCenterY(),
                tapType,
                rawLbl.take(16).uppercase()
            )
        }

        val activePkg = rootInActiveWindow?.packageName?.toString().orEmpty()
        if (activePkg.isNotEmpty() && activePkg != "com.doordash.driverapp" && activePkg != "com.dashersim.pro") {
            return false
        }
        val rawNodeText = (node.text ?: node.contentDescription ?: "").toString().lowercase()
        if (AutoAcceptRejectOptimizer.triggerNodeOrGesture(this, node)) {
            recordAutoclickTelemetryByText(rawNodeText)
            return true
        }
        var current: AccessibilityNodeInfo? = node
        for (i in 0..3) {
            if (current == null) break
            if (current.isClickable) {
                try {
                    val nodeText = (current.text ?: current.contentDescription ?: "").toString().lowercase()
                    val isNavBtn = nodeText.contains("indicaciones") || nodeText.contains("directions") || nodeText.contains("navigate")
                    val allowed = if (nodeText.contains("indicaciones") || nodeText.contains("directions")) {
                        val now = System.currentTimeMillis()
                        if (now - lastIndicacionesClick > 20000L) { lastIndicacionesClick = now; true } else false
                    } else true
                    if (allowed) {
                        val isAcceptBtn = nodeText.contains("accept") || nodeText.contains("aceptar")
                        val isRejectBtn = nodeText.contains("decline") || nodeText.contains("reject") || nodeText.contains("rechazar")
                        val isMsgBtn = nodeText.contains("send") || nodeText.contains("enviar") || nodeText.contains("message") || nodeText.contains("mensaje")
                        val humanOk = try {
                            PhasesIntegrationBridge.performHumanClick(this, current)
                        } catch (_: Exception) { false }
                        val clicked = humanOk || current.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                        if (clicked) {
                            if (isAcceptBtn) {
                                com.dashpilotauto.app.billing.AutoclickTelemetry.recordAccept(applicationContext)
                                PhasesIntegrationBridge.recordDecision(accepted = true)
                            } else if (isRejectBtn) {
                                com.dashpilotauto.app.billing.AutoclickTelemetry.recordReject(applicationContext)
                                val dec = PhasesIntegrationBridge.recordDecision(accepted = false)
                                if (dec.shouldPauseEngine) {
                                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                                        android.widget.Toast.makeText(applicationContext, dec.reason, android.widget.Toast.LENGTH_LONG).show()
                                    }
                                }
                            } else if (isNavBtn) {
                                com.dashpilotauto.app.billing.AutoclickTelemetry.recordNav(applicationContext)
                            } else if (isMsgBtn) {
                                com.dashpilotauto.app.billing.AutoclickTelemetry.recordMsg(applicationContext)
                            }
                            return true
                        }
                    }
                } catch (_: Exception) {}
            }
            current = current.parent
        }
        val rect = Rect()
        try { node.getBoundsInScreen(rect) } catch (_: Exception) { return false }
        if (rect.width() <= 0 || rect.height() <= 0) return false
        val path = AndroidPath().apply { moveTo(rect.centerX().toFloat(), rect.centerY().toFloat()) }
        val gesture = GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0L, 70L)).build()
        return try { dispatchGesture(gesture, null, null); true } catch (_: Exception) { false }
    }


    private val routeAttemptedKeysPro =
        mutableSetOf<String>()

    private fun routeAutomationEnabledPro(
        leg: com.dashpilotauto.app.engine.RouteLegPro
    ): Boolean {

        if (
            !AppPrefs.isMasterAppActive(applicationContext) ||
            AppPrefs.isBotPaused(applicationContext)
        ) {
            return false
        }

        return when (leg) {

            com.dashpilotauto.app.engine.RouteLegPro
                .TO_STORE ->
                    AppPrefs.isStoreDirectionsAutoEnabled(
                        applicationContext
                    )

            com.dashpilotauto.app.engine.RouteLegPro
                .TO_CUSTOMER ->
                    AppPrefs.isPickupRouteAutoEnabled(
                        applicationContext
                    )
        }
    }

    private fun createRoutePlanPro(
        texts: List<String>,
        realVariants: Boolean = false
    ): com.dashpilotauto.app.engine.RouteLaunchPlan? {

        val observation = com.dashpilotauto.app.engine.DeliveryStageDetectionEngine.detect(texts, realVariants)

        return com.dashpilotauto.app.engine
            .RouteLaunchProEngine.createPlan(
                stage = observation.stage.name,
                texts = texts,
                ambiguous = observation.ambiguous
            )
    }

    private fun findExactDirectionsNodePro(
        root: AccessibilityNodeInfo,
        expectedPackage: String
    ): AccessibilityNodeInfo? {

        val queue =
            java.util.ArrayDeque<AccessibilityNodeInfo>()

        val targets =
            mutableListOf<AccessibilityNodeInfo>()

        queue.add(root)

        var scanned = 0

        while (
            queue.isNotEmpty() &&
            scanned < 1000
        ) {

            val node = queue.removeFirst()
            scanned++

            if (
                node.packageName?.toString() !=
                expectedPackage
            ) continue

            val real = expectedPackage == "com.doordash.driverapp"
            if (real && node.windowId != root.windowId) continue
            val exactMatch = if (real) verifiedRealAdapter.hasDirections(node) else
                com.dashpilotauto.app.engine
                    .RouteLaunchProEngine.isDirectionsLabel(
                        node.text?.toString().orEmpty()
                    ) ||
                com.dashpilotauto.app.engine
                    .RouteLaunchProEngine.isDirectionsLabel(
                        node.contentDescription
                            ?.toString().orEmpty()
                    )

            if (
                exactMatch &&
                node.isVisibleToUser &&
                node.isEnabled
            ) {

                var candidate: AccessibilityNodeInfo? = node

                for (i in 0..3) {

                    val current = candidate ?: break

                    if (
                        current.packageName?.toString() !=
                        expectedPackage
                    ) break

                    if (
                        (if (real) realClickable(current) && verifiedRealAdapter.consistentTarget(current) &&
                            !current.isEditable && current.windowId == root.windowId else current.isClickable) &&
                        current.isEnabled &&
                        current.isVisibleToUser
                    ) {

                        if (
                            targets.none { it == current }
                        ) {
                            targets.add(current)
                        }

                        break
                    }

                    candidate = current.parent
                }
            }

            for (i in 0 until node.childCount) {
                node.getChild(i)?.let {
                    queue.add(it)
                }
            }
        }

        if (queue.isNotEmpty()) return null

        val validTargets = targets.distinct().filter { it.isVisibleToUser && it.isEnabled && (if (expectedPackage == "com.doordash.driverapp") realClickable(it) else it.isClickable) }
        if (validTargets.isEmpty()) return null
        if (expectedPackage == "com.doordash.driverapp") {
            val bounded = validTargets.filter { it.parent != null && it.windowId == root.windowId }
                .map { n -> n to android.graphics.Rect().also { n.getBoundsInScreen(it) } }
                .filter { !it.second.isEmpty }
                .sortedBy { it.second.centerY() }
            if (bounded.size == 1) return bounded.single().first
            if (bounded.size != 2) return null
            val upper = bounded[0].second
            val lower = bounded[1].second
            return bounded[1].first.takeIf { lower.top >= upper.bottom &&
                lower.width() >= upper.width() && lower.height() >= upper.height() }
        }
        // En DoorDash real y Dash Sim Pro pueden coexistir la píldora superior y el botón rojo inferior de Indicaciones:
        // priorizar siempre el botón principal inferior (mayor bottom / mayor área).
        return validTargets.maxByOrNull { n ->
            val r = android.graphics.Rect()
            runCatching { n.getBoundsInScreen(r) }
            (r.bottom.toLong() * 1000L) + (r.width().toLong() * r.height().toLong() / 1000L)
        }
    }

    private fun tryHandleInAppDoorDashIndications(
        root: AccessibilityNodeInfo,
        pkg: String,
        texts: List<String>
    ): Boolean {

        val allowedPackage =
            pkg == "com.doordash.driverapp" ||
                (
                    pkg == "com.dashersim.pro" &&
                    AppPrefs.isPackageAllowedForOffers(
                        applicationContext,
                        pkg,
                        packageName
                    )
                )

        if (!allowedPackage || isActionLocked) {
            return false
        }

        if (root.packageName?.toString() != pkg) {
            return false
        }

        val plan = createRoutePlanPro(texts)
            ?: return false

        if (!routeAutomationEnabledPro(plan.leg)) {
            return false
        }

        if (
            plan.destinationKey in routeAttemptedKeysPro ||
            routeAttemptedKeysPro.size >= 256
        ) {
            return false
        }

        if (
            findExactDirectionsNodePro(root, pkg) == null
        ) {
            return false
        }

        val routeDelayMs = if (
            AppPrefs.isRouteDelayEnabled(applicationContext)
        ) {
            AppPrefs.getRouteDelaySeconds(
                applicationContext
            ).coerceIn(0, 15) * 1000L
        } else {
            0L
        }

        isActionLocked = true

        handler.postDelayed({

            try {

                if (
                    !routeAutomationEnabledPro(plan.leg)
                ) {
                    return@postDelayed
                }

                val freshRoot =
                    rootInActiveWindow ?: return@postDelayed

                if (
                    freshRoot.packageName?.toString() != pkg
                ) {
                    return@postDelayed
                }

                if (
                    !AppPrefs.isPackageAllowedForOffers(
                        applicationContext,
                        pkg,
                        packageName
                    )
                ) {
                    return@postDelayed
                }

                val freshPlan = createRoutePlanPro(
                    collectTexts(freshRoot)
                ) ?: return@postDelayed

                if (freshPlan != plan) {
                    return@postDelayed
                }

                val target =
                    findExactDirectionsNodePro(
                        freshRoot,
                        pkg
                    ) ?: return@postDelayed

                if (
                    plan.destinationKey in
                        routeAttemptedKeysPro
                ) {
                    return@postDelayed
                }

                routeAttemptedKeysPro.add(
                    plan.destinationKey
                )

                val requested = target.performAction(
                    AccessibilityNodeInfo.ACTION_CLICK
                )

                com.dashpilotauto.app.data
                    .RouteTelemetryProRuntime.recordRequest(
                        leg = plan.leg.name,
                        accepted = requested
                    )


                android.util.Log.i(
                    "DashPilotRoutePRO",
                    "leg=${plan.leg} " +
                        "actionRequested=$requested"
                )

            } catch (error: Exception) {

                android.util.Log.w(
                    "DashPilotRoutePRO",
                    "routeError=" +
                        error.javaClass.simpleName
                )

            } finally {

                handler.postDelayed({

                    isActionLocked = false

                    AppPrefs.setBubbleTouchPassthrough(
                        false
                    )

                }, 550L)
            }

        }, routeDelayMs)

        return true
    }


    private fun clearIncompleteOfferPro(reason: String) {
        pendingEval = null
        VoiceCommandController.hasActiveOfferDetected = false
        AutoAcceptRejectOptimizer.resetOfferCycle()
        resetVoiceReadState()

        android.util.Log.i(
            "DashPilotOfferPRO",
            "WAITING_COMPLETE_OFFER: $reason"
        )
    }

    private fun validatePendingOfferPro(
        fingerprint: String
    ): Boolean {

        val pending = pendingEval ?: return false

        if (pending.fingerprint != fingerprint) return false

        if (
            !AppPrefs.isMasterAppActive(applicationContext) ||
            AppPrefs.isBotPaused(applicationContext)
        ) return false

        if (
            pending.shouldAccept &&
            !AppPrefs.isAutoAcceptEnabled(applicationContext)
        ) return false

        if (
            !pending.shouldAccept &&
            !AppPrefs.isAutoRejectStep1Enabled(applicationContext)
        ) return false

        val root = rootInActiveWindow ?: return false

        val pkg = root.packageName?.toString().orEmpty()

        if (!simulatorPackageAllowed(pkg) || (isMainHost() && !labEnabled())) return false

        val texts = collectTexts(root)

        val hasAccept = texts.any {
            it.trim().equals("Aceptar", true) ||
            it.trim().equals("Accept", true)
        }

        val hasReject = texts.any {
            it.trim().equals("Rechazar", true) ||
            it.trim().equals("Decline", true)
        }

        if (!hasAccept || !hasReject) return false

        val payout = extractOfferPayout(texts)
            ?: return false

        val joined = texts.joinToString(" | ")

        val miles = Regex(
            "(\\d+(?:\\.\\d+)?)\\s*(mi|miles|millas)",
            RegexOption.IGNORE_CASE
        ).find(joined)?.groupValues
            ?.getOrNull(1)?.toDoubleOrNull()
            ?: return false

        val minutes = Regex(
            "(\\d+)\\s*(min|minutos|minutes)",
            RegexOption.IGNORE_CASE
        ).find(joined)?.groupValues
            ?.getOrNull(1)?.toIntOrNull()
            ?: return false

        if (
            !payout.isFinite() ||
            !miles.isFinite() ||
            payout <= 0.0 ||
            miles <= 0.0 ||
            minutes <= 0
        ) return false

        val stops = extractStopsCount(joined)

        val (merchant, _) =
            extractMerchantAndAddress(texts)

        val currentFingerprint =
            "$merchant|$payout|$miles|$minutes|$stops"

        return currentFingerprint == fingerprint
    }

    // R3: contador de retraso en ambas modalidades
    private fun scheduleDecisionAfterVoice(
        fingerprint: String,
        delayMs: Long,
        block: () -> Unit
    ) {
        if (pendingDecisionFingerprint == fingerprint) return
        pendingDecisionFingerprint = fingerprint
        isActionLocked = true

        fun attempt() {
            if (DashPilotVoiceCopilot.isSpeaking) {
                handler.postDelayed({ attempt() }, 250L)
                return
            }
            if (
                pendingDecisionFingerprint != fingerprint ||
                !validatePendingOfferPro(fingerprint)
            ) {
                isActionLocked = false
                clearIncompleteOfferPro("Oferta cambiada o vencida")
                AppPrefs.setBubbleTouchPassthrough(false)
                return
            }

            pendingDecisionFingerprint = ""
            block()
        }

        val cancelAtStart = AppPrefs.cancelAutoAcceptSignal.value
        if (delayMs <= 0L) {
            attempt()
        } else {
            val isAcc = pendingEval?.shouldAccept == true
            AppPrefs.startPendingActionCountdown(
                label = if (isAcc) "Auto-Aceptar" else "Rechazar (Capa 1)",
                durationMs = delayMs,
                isAccept = isAcc,
                isVoiceReading = false
            )
            handler.postDelayed({
                if (AppPrefs.cancelAutoAcceptSignal.value != cancelAtStart) {
                    isActionLocked = false
                    pendingDecisionFingerprint = ""
                    AppPrefs.clearPendingActionCountdown()
                    AppPrefs.setBubbleTouchPassthrough(false)
                    return@postDelayed
                }
                AppPrefs.clearPendingActionCountdown()
                attempt()
            }, delayMs)
        }
    }

    private fun evaluateScreen(root: AccessibilityNodeInfo?) {
        if (reading2129 && root?.packageName?.toString() != "com.doordash.driverapp") epoch2129++
        val simScreen = root?.packageName?.toString() == "com.dashersim.pro" && simulatorHost()
        if (isMainHost() && !simScreen) {
            val activePackage = root?.packageName?.toString()
            if (mainSimulatorActive && simulatorSessionEnabled() &&
                (root == null || activePackage == packageName)) {
                // FASE_13: temporary overlay focus must not discard an active synthetic order.
                // No action may run on this screen; callbacks recheck the simulator root.
                return
            }
            if (mainSimulatorActive) {
                mainSimulatorActive = false
                labResetSession()
                labStage = "UNKNOWN"
                pendingEval = null
                resetVoiceReadState()
                AutoAcceptRejectOptimizer.resetOfferCycle()
                AppPrefs.clearBubbleOffer()
                AppPrefs.consumeManualBubbleAction()
                AppPrefs.consumePendingBubbleMessage()
            }
            if (root != null && root.packageName?.toString() == "com.doordash.driverapp") {
                if (com.dashpilotauto.app.billing.LicenseManager.isFeatureAllowed(com.dashpilotauto.app.billing.LicenseTier.PRO))
                    observeRealScreen(root)
                else verifiedRealAdapter.interrupt()
            } else {
                // A system dialog transition may briefly return a null root. No
                // action occurs until a real DoorDash root is available again.
                val transitionNow = SystemClock.elapsedRealtime()
                if ((root == null || activePackage == packageName || labImeVisible()) &&
                    (verifiedRealAdapter.rejectionPending(transitionNow) || verifiedRealAdapter.acceptancePending(transitionNow) || verifiedRealAdapter.chatPending(transitionNow))) {
                    if (labImeVisible() && !realInteractionBusy(transitionNow))
                        verifiedRealAdapter.recoverFocusedKeyboard(transitionNow)
                    return
                }
                // A short focus loss to our own overlay must not discard the
                // order/restaurant clock. No action is authorized off foreground.
                if ((root == null || activePackage == packageName || labImeVisible()) &&
                    realProbeAt > 0L &&
                    transitionNow - realProbeAt in 0L..30000L) {
                    realRouteGate.interrupt()
                    return
                }
                realProbeSignature = ""
                if (realOfferSignature.isNotBlank()) {
                    realOfferSignature = ""
                    AppPrefs.clearBubbleOffer()
                }
                realDeliveryPreview.interrupt()
                realRouteGate.interrupt()
                pendingRealRoute = null
                lastCandidateRoute = null
                AutoclickVisualAndRouteGuard.publishStep(AutomationLiveStep.IDLE)
                verifiedRealAdapter.interrupt(preserveOrder = true)
                com.dashpilotauto.app.data.SmartChatProRuntime.clear()
            }
            return
        }

        if (root == null) {
            if (simulatorHost()) labStoreWait.reset()
            return
        }
        val pkg = try { root.packageName?.toString().orEmpty() } catch (_: Exception) { "" }
        if (isMainHost() && pkg == "com.dashersim.pro" && !mainSimulatorActive) {
            mainSimulatorActive = true
            verifiedRealAdapter.interrupt()
            com.dashpilotauto.app.data.RealWorkRuntime.clear()
            realProbeSignature = ""
            realDeliveryPreview.interrupt()
            realRouteGate.interrupt()
            realOfferSignature = ""
            AppPrefs.clearBubbleOffer()
            lastSmartChatProbeMs = 0L
            lastSmartChatSignature = ""
            android.util.Log.i("DashPilotChatPRO", "MAIN_SIM_ACTIVE")
        }
        if (simulatorHost() && pkg != "com.dashersim.pro") {
            labStoreWait.reset()
        }
        if (pkg.isNotBlank() && pkg != lastSeenPackage) {
            lastSeenPackage = pkg
            AppPrefs.setLastDetectedPackage(pkg)
            AutoAcceptRejectOptimizer.resetOfferCycle()
            pendingEval = null
            resetVoiceReadState()
            VoiceCommandController.hasActiveOfferDetected = false
            AppPrefs.setBubbleTouchPassthrough(false)
        }
        // CHAT_PRO_EARLY_DIAGNOSTIC
        val smartChatTexts = if (
            pkg == (
                if (simulatorHost()) {
                    "com.dashersim.pro"
                } else {
                    "com.doordash.driverapp"
                }
            )
        ) {
            collectTexts(root).also {
                inspectSmartChatPro(root, it)
            }
        } else {
            null
        }

        if (!simulatorPackageAllowed(pkg)) {
            if (simulatorHost()) labStoreWait.reset()
            return
        }

        val manualCmd = AppPrefs.consumeManualBubbleAction()
        if (manualCmd == "ACCEPT" || manualCmd == "REJECT") {
            executeSafeManualDecision(root, manualCmd)
            return
        }

        val texts = smartChatTexts ?: collectTexts(root)
        if (simulatorHost() && pkg == "com.dashersim.pro") {
            if (handleLabAutomation(root, texts)) return
        }
        if (texts.isEmpty()) return

        val syncedAr = syncDetectedArPercent(texts)
        val detectedStore = DynamicMessageResolver.sanitizeStoreName(pendingEval?.merchant)
        val detectedCustFromScreen = run {
            var found = ""
            for (i in texts.indices) {
                val line = texts[i].trim()
                if (listOf("entrega para", "entregar a", "deliver to").any { line.startsWith(it, ignoreCase = true) }) {
                    val inline = line.replace(Regex("^(entrega para|entregar a|deliver to)[:\\s-]*", RegexOption.IGNORE_CASE), "").trim()
                    val cleanInline = DynamicMessageResolver.sanitizeCustomerName(inline)
                    if (cleanInline.isNotEmpty()) { found = cleanInline; break }
                    for (offset in 1..4) {
                        val cleanCand = DynamicMessageResolver.sanitizeCustomerName(texts.getOrNull(i + offset).orEmpty())
                        if (cleanCand.isNotEmpty()) { found = cleanCand; break }
                    }
                    if (found.isNotEmpty()) break
                }
            }
            found
        }
        AppPrefs.updateActiveDeliveryContext(customerName = detectedCustFromScreen, storeName = detectedStore)

        val detectedCode = AccessCodeDetector.extractCode(texts, pendingEval?.address ?: "")
        val customerDelivery = extractCustomerInfoFromDelivery(texts, pendingEval?.address ?: "")
        if (customerDelivery != null) {
            val active = pendingEval
            AppPrefs.enrichAcceptedOrderCustomer(applicationContext, customerDelivery.first, customerDelivery.second)
            AppPrefs.upsertCustomerOrder(
                applicationContext, customerDelivery.first, customerDelivery.second, customerDelivery.third,
                detectedCode, active?.merchant ?: "Tienda", active?.address ?: "Dirección de tienda no detectada",
                active?.payout ?: 0.0, active?.miles ?: 0.0, active?.minutes ?: 0
            )
        }

        com.dashpilotauto.app.engine.DeliveryStageRuntime.observe(
            texts = texts,
            packageName = pkg,
            nowMs = SystemClock.elapsedRealtime()
        )

        val isSearchingOffers = texts.any { it.contains("buscando ofertas", true) || it.contains("buscando pedidos", true) }
        val isConfirmScreen = texts.any { t ->
            val low = t.lowercase()
            low == "rechazar oferta" || low == "confirmar rechazo" || low == "decline offer" || low.contains("¿confirmas que quieres rechazar", true)
        }
        val hasAccept = texts.any { it.contains("aceptar", true) || it.contains("accept", true) }
        val hasReject = texts.any { it.contains("rechazar", true) || it.contains("decline", true) }

        if (isSearchingOffers && !hasAccept && !hasReject && !isConfirmScreen) {
            awaitingStoreRouteAfterAccept = false
            awaitingDeliveryRouteAfterPickup = false
            resetVoiceReadState()
            AppPrefs.clearActiveDeliveryContext()
            resetOrderMessageStages()
            AppPrefs.setBubbleTouchPassthrough(false)
            if (AppPrefs.isPauseWhenSearchingEnabled(applicationContext)) {
                AutoAcceptRejectOptimizer.resetOfferCycle()
                pendingEval = null
                VoiceCommandController.hasActiveOfferDetected = false
                AppPrefs.clearBubbleOffer()
                return
            }
        }

        if (!AppPrefs.isMasterAppActive(applicationContext) || AppPrefs.isBotPaused(applicationContext)) {
            AppPrefs.setBubbleTouchPassthrough(false)
            return
        }

        if (isConfirmScreen) {
            val active = pendingEval
            val arPrefix = syncedAr?.let { "AR $it% • " }.orEmpty()
            if (active != null && active.payout > 0.0) {
                AppPrefs.updateBubbleOffer(true, "ANTES_CAPA_2", active.merchant, active.address.ifBlank { "Dirección pendiente" }, active.payout, active.miles, active.minutes, "RECHAZAR", "${arPrefix}Antes de confirmar rechazo (Capa 2)")
            }
            if (AppPrefs.isAutoRejectStep2Enabled(applicationContext)) {
                val now = SystemClock.elapsedRealtime()
                if (now - lastConfirmedRejectMs > 2500L) {
                    isActionLocked = true
                    lastConfirmedRejectMs = now
                    val step2DelayMs = if (AppPrefs.isStep2DelayEnabled(applicationContext)) AppPrefs.getStep2Delay(applicationContext) * 1000L else 0L
                    val cancelStep2 = AppPrefs.cancelAutoAcceptSignal.value
                    if (step2DelayMs > 0L) {
                        AppPrefs.startPendingActionCountdown(
                            label = "Confirmar rechazo (Capa 2)",
                            durationMs = step2DelayMs,
                            isAccept = false,
                            isVoiceReading = false
                        )
                    }
                    handler.postDelayed({
                        AppPrefs.clearPendingActionCountdown()
                        if (AppPrefs.cancelAutoAcceptSignal.value != cancelStep2) {
                            isActionLocked = false
                            AppPrefs.setBubbleTouchPassthrough(false)
                            return@postDelayed
                        }
                        val confirmationRoot = rootInActiveWindow
                        if (isMainHost() && (!labEnabled() || confirmationRoot == null ||
                            confirmationRoot.packageName?.toString() != "com.dashersim.pro" ||
                            collectTexts(confirmationRoot).none {
                                it.equals("rechazar oferta", true) || it.equals("confirmar rechazo", true) ||
                                it.equals("decline offer", true) || it.contains("¿confirmas que quieres rechazar", true)
                            })) {
                            labUnlock()
                            return@postDelayed
                        }
                        val clicked = runGestureWithoutBubbleCollision {
                            AutoAcceptRejectOptimizer.clickRejectConfirmStepTwo(confirmationRoot ?: root, this@DashPilotAccessibilityService)
                        }
                        if (clicked) {
                            if (active != null && active.payout > 0.0 && active.merchant.isNotBlank()) {
                                recordContextOffer(
                                    applicationContext,
                                    OrderHistoryRecord(
                                        System.currentTimeMillis(),
                                        System.currentTimeMillis(),
                                        active.merchant,
                                        active.address.ifBlank { "Sin dirección" },
                                        active.payout,
                                        active.miles,
                                        active.minutes,
                                        false,
                                        if (arPrefix.isNotBlank()) "$arPrefix${active.reason}" else active.reason
                                    )
                                )
                                AppPrefs.updateBubbleOffer(true, "DESPUES_RECHAZO", active.merchant, active.address.ifBlank { "Sin dirección" }, active.payout, active.miles, active.minutes, "RECHAZADO", "${arPrefix}Rechazo confirmado (Capa 2)")
                            }
                            AutoAcceptRejectOptimizer.resetOfferCycle()
                            pendingEval = null
                            resetVoiceReadState()
                            VoiceCommandController.hasActiveOfferDetected = false
                        }
                        handler.postDelayed({ isActionLocked = false; AppPrefs.setBubbleTouchPassthrough(false) }, 650L)
                    }, step2DelayMs)
                }
            }
            return
        }

        if (!hasAccept || !hasReject) {
            handleAdvancedRealTimeSignals(pkg, texts)
            if (tryHandleDoorDashMessages(root, pkg, texts)) return
            if (tryHandleInAppDoorDashIndications(root, pkg, texts)) return
            dismissPopupsIfEnabled(root)
            return
        }

        val joined = texts.joinToString(" | ")
        val payout = extractOfferPayout(texts) ?: run {
            clearIncompleteOfferPro("Pago no detectado")
            return
        }
        val miles = Regex("(\\d+(?:\\.\\d+)?)\\s*(mi|miles|millas)", RegexOption.IGNORE_CASE).find(joined)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 0.0
        val minutes = Regex("(\\d+)\\s*(min|minutos|minutes)", RegexOption.IGNORE_CASE).find(joined)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        // PRO_COMPLETE_OFFER_GUARD
        if (
            !payout.isFinite() ||
            !miles.isFinite() ||
            payout <= 0.0 ||
            miles <= 0.0 ||
            minutes <= 0
        ) {
            clearIncompleteOfferPro("Metricas incompletas")
            return
        }

        val stops = extractStopsCount(joined)
        val aptFlag = isAptOrBuilding(joined)
        val (merchant, address) = extractMerchantAndAddress(texts)
        if (merchant.isBlank()) return

        val fingerprint = "$merchant|$payout|$miles|$minutes|$stops"
        val isWaitingVoiceSameOffer = voiceReadStartedFingerprint == fingerprint &&
                (voiceReadCompletedFingerprint != fingerprint || DashPilotVoiceCopilot.isSpeaking)
        if (!isWaitingVoiceSameOffer && !AutoAcceptRejectOptimizer.shouldProcessOffer(fingerprint)) return

        val dpm = payout / miles
        val minPerMile = if (minutes > 0) minutes.toDouble() / miles else 0.0
        val perStop = payout / stops.coerceAtLeast(1)
        val storeBlacklisted = AppPrefs.isStoreBlacklisted(applicationContext, merchant)
        val addressBlacklisted = AppPrefs.isAddressBlacklisted(applicationContext, "$merchant $address") &&
                AppPrefs.isAutoRejectBlacklistEnabled(applicationContext)
        val isBlacklisted = storeBlacklisted || addressBlacklisted

        val failures = ArrayList<String>()
        if (storeBlacklisted) failures.add("Tienda en Lista Negra ($merchant)")
        else if (addressBlacklisted) failures.add("Cliente/dirección en Lista Negra")
        if (AppPrefs.isMinPayoutFilterEnabled(applicationContext) && payout < AppPrefs.getMinPayout(applicationContext)) failures.add("Pago $${"%.2f".format(payout)} < min")
        if (AppPrefs.isMinDpmFilterEnabled(applicationContext) && dpm < AppPrefs.getMinDpm(applicationContext)) failures.add("$/mi ${"%.2f".format(dpm)} < min")
        if (AppPrefs.isMaxMilesFilterEnabled(applicationContext) && miles > AppPrefs.getMaxMiles(applicationContext)) failures.add("Millas ${"%.1f".format(miles)} > max")
        if (AppPrefs.isMaxTimeFilterEnabled(applicationContext) && minutes > 0 && minutes > AppPrefs.getMaxTime(applicationContext)) failures.add("Tiempo ${minutes}m > max")
        if (AppPrefs.isMaxMinPerMileEnabled(applicationContext) && minPerMile > 0.0 && minPerMile > AppPrefs.getMaxMinPerMile(applicationContext)) failures.add("Ritmo ${"%.1f".format(minPerMile)}m/mi > max")
        if (AppPrefs.isMinPerStopFilterEnabled(applicationContext) && stops > 1 && perStop < AppPrefs.getMinPerStop(applicationContext)) failures.add("Por parada $${"%.2f".format(perStop)} < min")
        if (AppPrefs.isStackSmartFilterEnabled(applicationContext) && stops >= AppPrefs.getStackMinStopsTrigger(applicationContext)) {
            val stackMinPerStop = AppPrefs.getStackMinPerStop(applicationContext).toDouble()
            if (perStop < stackMinPerStop) failures.add("Stack ($stops p): $${"%.2f".format(perStop)}/parada < min")
            val stackMaxMpm = AppPrefs.getStackMaxMpm(applicationContext).toDouble()
            val effectiveStackMpm = if (minutes > 0) (minutes * 0.90) / miles else 0.0
            if (effectiveStackMpm > 0.0 && effectiveStackMpm > stackMaxMpm) failures.add("Ritmo stack ${"%.1f".format(effectiveStackMpm)}m/mi > max")
        }

        val highRateOverride = !isBlacklisted &&
                !(AppPrefs.isMinPayoutFilterEnabled(applicationContext) && payout < AppPrefs.getMinPayout(applicationContext)) &&
                AppPrefs.isHighRateOverrideEnabled(applicationContext) &&
                dpm >= AppPrefs.getHighRateOverrideDpm(applicationContext).toDouble()
        val shouldAccept = failures.isEmpty() || highRateOverride
        val aptBadge = if (aptFlag && AppPrefs.isAptFlagEnabled(applicationContext)) " • Apto/Edificio" else ""
        val stackTag = if (stops >= 2) " • Stack ($stops p)" else ""
        val metricsTag = "$${"%.2f".format(dpm)}/mi • ${"%.1f".format(minPerMile)}m/mi$stackTag$aptBadge"
        val reasonText = when {
            failures.isEmpty() -> "Cumple filtros ($metricsTag)"
            highRateOverride -> "Rescate por $/mi ($metricsTag)"
            else -> "$metricsTag • ${failures.joinToString(" • ")}"
        }

        pendingEval = PendingOfferEval(fingerprint, merchant, address, aptFlag, payout, miles, minutes, shouldAccept, reasonText)
        VoiceCommandController.hasActiveOfferDetected = true

        val acceptDelaySecs = if (AppPrefs.isAutoAcceptDelayEnabled(applicationContext)) AppPrefs.getAutoAcceptDelaySec(applicationContext) else 0
        val rejectDelaySecs = if (AppPrefs.isStep1DelayEnabled(applicationContext)) AppPrefs.getActionDelay(applicationContext) else 0
        val delaySecs = if (shouldAccept) acceptDelaySecs else rejectDelaySecs
        val autoAcc = AppPrefs.isAutoAcceptEnabled(applicationContext)
        val autoRej1 = AppPrefs.isAutoRejectStep1Enabled(applicationContext)
        val arPrefix = syncedAr?.let { "AR $it% • " }.orEmpty()

        AppPrefs.updateBubbleOffer(
            true, "ANTES", merchant, address.ifBlank { "Sin dirección" }, payout, miles, minutes,
            if (shouldAccept) "ACEPTAR" else "RECHAZAR", "${arPrefix}Antes (${delaySecs}s): $reasonText"
        )

        if (shouldWaitForOfferVoiceRead(fingerprint, merchant, payout, miles, minutes, dpm)) {
            return
        }

        if (shouldAccept && autoAcc) {
            scheduleDecisionAfterVoice(fingerprint, delaySecs * 1000L) {

                val freshRootPro = rootInActiveWindow

                if (freshRootPro == null) {
                    isActionLocked = false
                    AppPrefs.setBubbleTouchPassthrough(false)
                    return@scheduleDecisionAfterVoice
                }

                val clicked = runGestureWithoutBubbleCollision {
                    AutoAcceptRejectOptimizer.clickAcceptButton(freshRootPro, this@DashPilotAccessibilityService)
                }
                if (clicked) {
                    awaitingStoreRouteAfterAccept = true
                    sentArriveStoreMsg = false; sentAfterConfirmMsg = false; sentBeforeDeliveryMsg = false
                    val currentCust = AppPrefs.activeCustomerName.value.trim()
                    val bubbleAddrWithCust = if (currentCust.isNotBlank()) "Cliente: $currentCust • ${address.ifBlank { "Sin dirección" }}" else address.ifBlank { "Sin dirección" }
                    recordContextOffer(applicationContext, OrderHistoryRecord(System.currentTimeMillis(), System.currentTimeMillis(), merchant, address.ifBlank { "Sin dirección" }, payout, miles, minutes, true, reasonText, currentCust, address.ifBlank { "Sin dirección" }))
                    val newAccumulatedSum = if (isMainHost())
                        getSharedPreferences("main_sim_offer_history_v1", Context.MODE_PRIVATE)
                            .getString("accepted_total", "0")?.toDoubleOrNull() ?: 0.0
                    else AppPrefs.historyRecords.value.filter { it.accepted }.sumOf { it.payout } + payout
                    speakVerdictOnlyV3247(true, newAccumulatedSum)
                    AppPrefs.updateBubbleOffer(true, "DESPUES", merchant, bubbleAddrWithCust, payout, miles, minutes, "ACEPTADO", "${arPrefix}Aceptado • Acum: $${"%.2f".format(newAccumulatedSum)}")
                    AutoAcceptRejectOptimizer.resetOfferCycle()
                }
                handler.postDelayed({ isActionLocked = false; AppPrefs.setBubbleTouchPassthrough(false) }, 650L)
            }
        } else if (!shouldAccept && autoRej1) {
            scheduleDecisionAfterVoice(fingerprint, delaySecs * 1000L) {

                val freshRootPro = rootInActiveWindow

                if (freshRootPro == null) {
                    isActionLocked = false
                    AppPrefs.setBubbleTouchPassthrough(false)
                    return@scheduleDecisionAfterVoice
                }

                runGestureWithoutBubbleCollision {
                    AutoAcceptRejectOptimizer.clickRejectStepOne(freshRootPro, this@DashPilotAccessibilityService)
                }
                speakVerdictOnlyV3247(false)
                AppPrefs.updateBubbleOffer(true, "DESPUES_CAPA_1", merchant, address.ifBlank { "Sin dirección" }, payout, miles, minutes, "RECHAZADO", "${arPrefix}Rechazado automáticamente • $reasonText")
                handler.postDelayed({ isActionLocked = false; AppPrefs.setBubbleTouchPassthrough(false) }, 450L)
            }
        } else {
            AppPrefs.updateBubbleOffer(true, "DESPUES", merchant, address.ifBlank { "Sin dirección" }, payout, miles, minutes, if (shouldAccept) "ACEPTAR (SIN AUTO)" else "RECHAZAR (SIN AUTO)", "${arPrefix}Evaluada: $reasonText")
            AutoAcceptRejectOptimizer.resetOfferCycle()
        }
    }

    private fun recordContextOffer(context: Context, record: OrderHistoryRecord) {
        if (!isMainHost()) {
            AppPrefs.addHistoryRecord(context, record)
            return
        }
        AppPrefs.addObservedDecision(context, record.copy(
            reason = "SIMULADOR: " + record.reason, platformApp = "simulator"
        ), simulator = true)
        val p = getSharedPreferences("main_sim_offer_history_v1", Context.MODE_PRIVATE)
        val previous = p.getString("events", "").orEmpty().lines().filter { it.isNotBlank() }
        val event = "${System.currentTimeMillis()} accepted=${record.accepted} payout=${record.payout}"
        val total = p.getString("accepted_total", "0")?.toDoubleOrNull() ?: 0.0
        p.edit().putString("events", (previous + event).takeLast(100).joinToString("\n"))
            .putString("accepted_total", (total + if (record.accepted) record.payout else 0.0).toString()).apply()
        android.util.Log.i("DashPilotChatPRO", "MAIN_SIM_OFFER accepted=${record.accepted}")
    }

    private fun speakVerdictOnlyV3247(accepted: Boolean, accumulatedTotal: Double? = null) {
        if (!AppPrefs.isAutoReadVoiceEnabled(applicationContext) || AppPrefs.bubbleSilentAllFlow.value) return
        val totalToReport = accumulatedTotal ?: AppPrefs.historyRecords.value.filter { it.accepted }.sumOf { it.payout }
        val verdictMsg = if (accepted) {
            String.format(Locale("es", "US"), "Orden aceptada. Acumulado: %.2f dólares.", totalToReport)
        } else {
            "Orden rechazada."
        }
        DashPilotVoiceCopilot.speak(applicationContext, verdictMsg, force = true)
    }
}
