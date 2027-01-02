package com.dashpilotauto.app.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import com.dashpilotauto.app.data.*
import com.dashpilotauto.app.engine.*

internal fun realClickable(n: AccessibilityNodeInfo): Boolean = n.isClickable ||
    n.actionList?.any { it.id == AccessibilityNodeInfo.ACTION_CLICK } == true

// For observation only: a semantic offer label may be nested inside its button.
internal fun hasRealOfferActionAncestor(node: AccessibilityNodeInfo): Boolean {
    if (node.packageName?.toString() != "com.doordash.driverapp" ||
        node.isEditable || !node.isEnabled || !node.isVisibleToUser) return false
    val labels = listOf(node.text?.toString().orEmpty(), node.contentDescription?.toString().orEmpty())
    if (labels.none { RealButtonSemantics.isAccept(it) || RealButtonSemantics.isDecline(it) }) return false
    var candidate: AccessibilityNodeInfo? = node
    repeat(4) {
        val current = candidate ?: return false
        if (current.packageName?.toString() != "com.doordash.driverapp" ||
            current.windowId != node.windowId || !current.isVisibleToUser || !current.isEnabled ||
            current.parent == null) return false
        if (realClickable(current) && !current.isEditable) return true
        candidate = current.parent
    }
    return false
}

/** Real-only adapter; no coordinates, no synthetic resource IDs, no automatic retries. */
internal class VerifiedRealActionAdapter(private val service: AccessibilityService) {
    private val context get() = service.applicationContext
    private val pkg = "com.doordash.driverapp"
    private val offerGate = RealRouteStabilityGate()
    private val decisionSequence = RealDecisionSequence()
    private var lastRouteOfferKey = ""
    private var lastRequestedOfferKey = ""
    private val opening = RealChatOpeningPolicy()
    private val visibleMessages = linkedSetOf<String>()
    private val routeMessageSince = linkedMapOf<String, Long>()
    private var job: ChatJob? = null
    private var rejection: RejectJob? = null
    private var lastCancelSignalSeen: Long = AppPrefs.cancelAutoAcceptSignal.value
    private var canceledOfferKey: String = ""
    private var acceptance: AcceptJob? = null
    private var manualOfferSnapshot: AcceptJob? = null
    private var manualDecision: ManualOfferDecision? = null

    /** Orden explícita del conductor; conserva todas las verificaciones previas al clic. */
    fun requestManualDecision(decision: ManualOfferDecision) { manualDecision = decision }
    fun manualDecisionPending(now: Long): Boolean = manualDecision?.live(now) == true

    fun noteManualAcceptance(now: Long) {
        val candidate = manualOfferSnapshot ?: return
        manualOfferSnapshot = null
        if (!RealDecisionHistoryPolicy.manualCaptureValid(active(), candidate.at, now) ||
            acceptancePending(now) || rejectionPending(now)) return
        acceptance = candidate.copy(at = now, record = candidate.record.copy(timestampMs = System.currentTimeMillis()))
        RealDiagnosticJournal.record(context, "REAL_MANUAL_ACCEPT observed=true")
    }
    private data class AcceptJob(val at: Long, val record: OrderHistoryRecord, val merchantEvidence: String, val fingerprint: String, val singleVisit: Boolean, val rawFingerprint: String = fingerprint)
    fun acceptancePending(now: Long): Boolean = acceptance?.let { now - it.at in 0L..15000L } == true
    private fun saveObserved(record: OrderHistoryRecord, reason: String): Boolean {
        if (record.payout <= 0.0 || record.miles <= 0.0 || record.minutes <= 0) return true
        val saved = AppPrefs.addObservedDecision(context, record.copy(reason = reason))
        if (saved) AppPrefs.updateBubbleOffer(true, "DESPUES_REAL", record.merchant, record.address,
            record.payout, record.miles, record.minutes,
            if (record.accepted) "ACEPTADA" else "RECHAZADA", reason, autoExpand = null)
        RealDiagnosticJournal.record(context, "REAL_HISTORY " + (if (saved) "SAVED" else "WRITE_FAILED") +
            " accepted=" + record.accepted)
        return saved
    }
    private val continuity = RealOrderContinuity()
    fun identityFor(lines: List<String>, stage: String, now: Long): OrderIdentityEvidence {
        val sourceStage = when (stage) {
            "WAITING_ORDER" -> "ARRIVED_STORE"
            "ARRIVED_DESTINATION", "EN_ROUTE", "ACCESS_NOTICE", "LOCATION_ISSUE" -> "DELIVERY_CONTEXT"
            else -> stage
        }
        if (RealActionEvidence.chatOrderIds(lines).size > 1) {
            continuity.clear()
            return OrderIdentityEvidence(null, null)
        }
        return continuity.resolveMultiStop(MultiOrderSessionEngine.extractEvidence(lines, sourceStage), stage, now)
    }
    fun routeScope(): String? = continuity.routeScope()
    fun decisionInProgress(now: Long) = acceptancePending(now) || rejectionPending(now)
    fun chatPending(now: Long) = job?.let { allowMessages() && now - it.started in 0L..30000L } == true

    private data class ChatJob(val identity: OrderIdentityEvidence, val stage: AutoMessageProStage,
        val body: String, val started: Long, val reservation: String, var wrote: Boolean = false,
        var sent: Boolean = false, var imeRequested: Long = -1L,
        var postSendImeRequested: Boolean = false,
        var returnRequested: Boolean = false, var writeFailures: Int = 0,
        var sendReserved: Boolean = false, var wroteAt: Long = -1L, var sendRequested: Boolean = false, var outgoingBefore: Int = 0, var visibleBefore: Int = -1, var seenChat: Boolean = false)
    private data class RejectJob(val at: Long, val fingerprint: String, val metrics: RealOfferReadOnly, val record: OrderHistoryRecord,
        var closedAt: Long = -1L,
        var dialogAt: Long = -1L, var attempted: Boolean = false, var requestAccepted: Boolean = false,
        val manual: Boolean = false)
    fun rejectionPending(now: Long): Boolean = rejection?.let {
        allowOffers() && (it.manual || AppPrefs.isAutoRejectStep1Enabled(context)) && RealRejectConfirmation.active(it.at, now)
    } == true
    fun rejectionRemaining(now: Long): Long = rejection?.let {
        (RealRejectConfirmation.HOLD_MS - (now - it.at)).coerceIn(0L, RealRejectConfirmation.HOLD_MS)
    } ?: 0L
    data class Result(val busy: Boolean = false, val offer: String = "", val message: String = "",
        val metricProbe: RealOfferMetricProbe? = null, val metricScope: String = "")

    private var observationOnly = false
    fun setObservationOnly(enabled: Boolean) {
        if (enabled && !observationOnly) interrupt(preserveOrder = true)
        observationOnly = enabled
    }

    fun interrupt(preserveOrder: Boolean = false) {
        offerGate.interrupt()
        decisionSequence.reset()
        lastRouteOfferKey = ""
        AppPrefs.clearPendingActionCountdown()
        job?.let { if (it.wrote || it.sent) opening.terminal(it.reservation, SystemClock.elapsedRealtime()) }
        job = null
        rejection = null
        val now = SystemClock.elapsedRealtime()
        if (!preserveOrder || !active() || !acceptancePending(now)) acceptance = null
        if (!preserveOrder || !active() || manualOfferSnapshot?.let { now - it.at in 0L..5000L } != true)
            manualOfferSnapshot = null
        manualDecision = null
        if (!preserveOrder) continuity.clear()
    }

    private fun active(): Boolean = AppPrefs.isMasterAppActive(context) && !AppPrefs.isBotPaused(context)
    private fun allowOffers() = active() && RealOperationSettings.state.value.offersAllowed
    private fun allowMessages() = active() && RealOperationSettings.state.value.messagesAllowed &&
        AppPrefs.isAutoMessagesMasterEnabled(context) && AppPrefs.isMsgAutoPressSendEnabled(context)
    private fun norm(s: CharSequence?) = RouteLaunchProEngine.normalize(s?.toString().orEmpty())
    private class FreshTree2129(
        nodes: List<AccessibilityNodeInfo>,
        val parents: Map<AccessibilityNodeInfo, AccessibilityNodeInfo?>
    ) : List<AccessibilityNodeInfo> by nodes

    private fun tree(root: AccessibilityNodeInfo): List<AccessibilityNodeInfo>? {
        if (root.packageName?.toString() != pkg) return null
        val queue = java.util.ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        val parents = HashMap<AccessibilityNodeInfo, AccessibilityNodeInfo?>()
        parents[root] = null
        val nodes = mutableListOf<AccessibilityNodeInfo>()
        var count = 0
        while (queue.isNotEmpty() && count++ < 1000) {
            val n = queue.removeFirst()
            if (n.packageName?.toString() != pkg || n.windowId != root.windowId) continue
            if (n.isVisibleToUser) nodes.add(n)
            for (i in 0 until n.childCount) n.getChild(i)?.let {
                if (parents.containsKey(it) || parents.size >= 1000) return null
                parents[it] = n
                queue.add(it)
            }
        }
        return if (queue.isEmpty()) FreshTree2129(nodes, parents) else null
    }
    private fun texts(nodes: List<AccessibilityNodeInfo>) = nodes.filterNot { it.isEditable }
        .flatMap { listOf(it.text?.toString().orEmpty(), observedDescription(it)) }
        .filter { it.isNotBlank() }
    // Only a named toolbar/conversation header in a screen with a unique
    // editor may supply an otherwise unlabeled recipient title.
    private fun chatLines(nodes: List<AccessibilityNodeInfo>): List<String> {
        val raw = texts(nodes)
        if (nodes.count { it.isEditable && it.isEnabled } != 1) return raw
        val titles = nodes.filter {
            it.viewIdResourceName?.substringAfterLast("/") in setOf(
                "toolbar_title", "chat_title", "conversation_title", "recipient_name", "customer_name")
        }.mapNotNull { it.text?.toString()?.trim()?.takeIf { t -> t.isNotBlank() } }.distinct()
        val outgoing = nodes.filter {
            it.viewIdResourceName?.substringAfterLast("/") in setOf(
                "outgoing_message_text", "sent_message_text", "message_sent_text")
        }.mapNotNull { it.text?.toString()?.trim()?.takeIf { t -> t.isNotBlank() } }
            .map { "sent: $it" }
        return raw + titles.singleOrNull()?.let { listOf("Chat con $it") }.orEmpty() + outgoing
    }
    private fun controls(nodes: List<AccessibilityNodeInfo>) = nodes.map {
        SmartChatControl(it.text?.toString().orEmpty(), observedDescription(it),
            it.viewIdResourceName.orEmpty(), realClickable(it) || (if (nodes is FreshTree2129) nodes.parents[it] else it.parent)?.isClickable == true || hasRealOfferActionAncestor(it),
            it.isEditable, it.isEnabled, it.isVisibleToUser)
    }
    private fun matchingLabel(node: AccessibilityNodeInfo, match: (String) -> Boolean): Boolean =
        !node.isEditable && node.isEnabled && node.isVisibleToUser &&
            semanticLabels(node).any { match(norm(it)) }

    private fun buttonTargets(nodes: List<AccessibilityNodeInfo>, match: (String) -> Boolean) =
        RealButtonSemantics.targets(nodes, { matchingLabel(it, match) }, { it.parent },
            { realClickable(it) && it.isVisibleToUser && it.isEnabled && !it.isEditable &&
                it.packageName?.toString() == pkg })

    private fun uniqueButton(nodes: List<AccessibilityNodeInfo>, match: (String) -> Boolean): AccessibilityNodeInfo? =
        buttonTargets(nodes, match).singleOrNull()

    fun allowedWindow(root: AccessibilityNodeInfo): Boolean = runCatching {
        val current = service.rootInActiveWindow ?: return false
        val keyguard = service.getSystemService(android.app.KeyguardManager::class.java) ?: return false
        val screen = service.getSystemService(android.os.PowerManager::class.java) ?: return false
        val appWindow = service.windows.any {
            it.id == current.windowId && it.isActive &&
                it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION
        }
        DoorDashLabels.windowAllowed(root.windowId, current.windowId,
            current.packageName?.toString() == pkg && root.packageName?.toString() == pkg,
            appWindow, keyguard.isKeyguardLocked || !screen.isInteractive)
    }.getOrDefault(false)

    private fun semanticLabels(n: AccessibilityNodeInfo): List<String> = buildList {
        n.text?.let { add(it.toString()) }
        n.contentDescription?.let { add(it.toString()) }
        if (android.os.Build.VERSION.SDK_INT >= 28) n.tooltipText?.let { add(it.toString()) }
        n.actionList?.forEach { action ->
            if (action.id == AccessibilityNodeInfo.ACTION_CLICK) action.label?.let { add(it.toString()) }
        }
    }

    fun consistentTarget(n: AccessibilityNodeInfo): Boolean {
        val words = semanticLabels(n)
        val id = n.viewIdResourceName.orEmpty()
        if (RealButtonSemantics.forbiddenChatTarget(words + id.substringAfterLast('/'))) return false
        return DoorDashLabels.compatible(words.any(RealButtonSemantics::isAccept),
            words.any(RealRejectConfirmation::isConfirm), words.any(RouteLaunchProEngine::isDirectionsLabel),
            RealButtonSemantics.isEntryId(id) || words.any(RealButtonSemantics::isChatEntry),
            RealButtonSemantics.isSendId(id) || (!RealButtonSemantics.isEntryId(id) && words.any(RealButtonSemantics::isChatSend)))
    }

    fun hasDirections(n: AccessibilityNodeInfo): Boolean = !n.isEditable &&
        semanticLabels(n).any(RouteLaunchProEngine::isDirectionsLabel)

    fun observedDescription(n: AccessibilityNodeInfo): String {
        val description = n.contentDescription?.toString().orEmpty()
        if (n.isEditable || !realClickable(n)) return description
        val labels = semanticLabels(n)
        if (RealButtonSemantics.forbiddenChatTarget(labels)) return description
        val extra = labels.firstOrNull { it != n.text?.toString() && it != description &&
            (RealButtonSemantics.isChatEntry(it) || RealButtonSemantics.isChatSend(it) ||
            RealButtonSemantics.isAccept(it) || RealRejectConfirmation.isConfirm(it) ||
            RealRejectConfirmation.isCancel(it) || RouteLaunchProEngine.isDirectionsLabel(it)) } ?: return description
        return if (description.isBlank()) extra else description
    }

    private fun isOrderScreen(nodes: List<AccessibilityNodeInfo>) =
        nodes.none { it.isEditable } && nodes.any {
            val header = norm(it.text).ifBlank { norm(it.contentDescription) }
            header == "orden para" || header.startsWith("orden para ") ||
                header == "order for" || header.startsWith("order for ") ||
                header == "pedido para" || header.startsWith("pedido para ") ||
                header.startsWith("entregar a ") || header.startsWith("deliver to ")
        }

    private fun noteUnknownChatButtons(nodes: List<AccessibilityNodeInfo>, screen: String) {
        val buttons = nodes.filter { !it.isEditable && it.isVisibleToUser && realClickable(it) }.map {
            com.dashpilotauto.app.engine.RealChatDiagnostics.Button(
                it.viewIdResourceName.orEmpty(), it.text?.toString().orEmpty(), it.contentDescription?.toString().orEmpty())
        }
        RealDiagnosticJournal.setChatHint(context,
            "$screen ${com.dashpilotauto.app.engine.RealChatDiagnostics.describe(buttons)}")
    }

    private fun chatTargets(nodes: List<AccessibilityNodeInfo>, send: Boolean): List<AccessibilityNodeInfo> {
        val orderScreen = isOrderScreen(nodes)
        if (send && nodes.count { it.isEditable && it.isEnabled } != 1) return emptyList()
        fun find(match: (List<String>, String, Boolean, Boolean) -> Boolean) = RealButtonSemantics.targets(nodes, { n ->
            !n.isEditable && n.isEnabled && match(semanticLabels(n), n.viewIdResourceName.orEmpty(), send, orderScreen)
        }, { it.parent }, { realClickable(it) && it.isVisibleToUser && !it.isEditable &&
            it.packageName?.toString() == pkg && !RealButtonSemantics.forbiddenChatTarget(semanticLabels(it) +
                it.viewIdResourceName.orEmpty().substringAfterLast('/')) })
        return find(RealButtonSemantics::chatRoleMatches).ifEmpty { find(RealButtonSemantics::chatIdFallback) }
    }

    fun verifiedProbe(root: AccessibilityNodeInfo, raw: RealScreenProbe): RealScreenProbe {
        val nodes = tree(root) ?: return raw.copy(completeTree = false, ambiguous = true)
        return dedupProbe(nodes, raw)
    }
    fun dedupProbe(nodes: List<AccessibilityNodeInfo>, raw: RealScreenProbe): RealScreenProbe {
        val input = nodes.count { it.isEditable && it.isEnabled }
        val send = chatTargets(nodes, true)
        val entry = chatTargets(nodes, false).filter { it.isEnabled }
        runCatching {
            if (entry.size != 1 && isOrderScreen(nodes)) noteUnknownChatButtons(nodes, "pedido entry=${entry.size}")
            else if (input == 1 && send.size != 1) noteUnknownChatButtons(nodes, "chat send=${send.size}")
        }
        val state = when {
            raw.chat.state == SmartChatState.PROTECTED_SCREEN -> SmartChatState.PROTECTED_SCREEN
            !raw.completeTree || input > 1 || send.size > 1 -> SmartChatState.AMBIGUOUS
            input == 1 && send.size == 1 -> SmartChatState.CHAT_CANDIDATE
            input == 0 && entry.size > 1 -> SmartChatState.AMBIGUOUS
            input == 0 && entry.size == 1 -> SmartChatState.ENTRY_CANDIDATE
            else -> SmartChatState.UNKNOWN
        }
        return raw.copy(chat = SmartChatRecognition(state, entry.size, input, send.size, send.count { it.isEnabled }))
    }
    private fun probe(nodes: List<AccessibilityNodeInfo>, ime: Boolean) =
        dedupProbe(nodes, RealScreenProbeEngine.inspect(controls(nodes), true, ime))
    private fun draft(field: AccessibilityNodeInfo?) =
        if (field == null || field.isShowingHintText) "" else field.text?.toString().orEmpty()

    private fun imeVisible(): Boolean = runCatching { service.windows.any {
        if (it.type != android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD) false
        else android.graphics.Rect().let { rect -> it.getBoundsInScreen(rect); !rect.isEmpty }
    } }.getOrDefault(false)

    // Android can give focus to the IME instead of the conversation. In that
    // case only dismiss the keyboard, never write or send in a background app.
    fun recoverFocusedKeyboard(now: Long): Boolean {
        val j = job ?: return false
        if (!chatPending(now) || j.sent || j.imeRequested >= 0L || !imeVisible()) return false
        val foreground = service.rootInActiveWindow ?: return false
        val windows = service.windows
        if (windows.none { it.id == foreground.windowId &&
                it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD }) return false
        val candidates = windows.filter {
            it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION
        }.mapNotNull { it.root }.filter { it.packageName?.toString() == pkg }
        val real = candidates.singleOrNull() ?: return false
        val nodes = tree(real) ?: return false
        val report = probe(nodes, true)
        if (!report.completeTree || report.ambiguous || report.chat.inputCount != 1 ||
            report.chat.state == SmartChatState.PROTECTED_SCREEN ||
            report.stage in setOf("OFFER", "RECEIPT_SCAN", "PHOTO_PENDING", "DELIVERY_CHECKLIST", "FINALIZATION_PENDING") ||
            !continuity.conversationMatches(j.identity, chatLines(nodes)) || !allowMessages()) return false
        if (service.rootInActiveWindow?.windowId != foreground.windowId || !imeVisible()) return false
        j.imeRequested = now
        val requested = service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        RealDiagnosticJournal.record(context, "REAL_IME_FOCUSED_DISMISS requested=$requested")
        return requested
    }

    private fun within(node: AccessibilityNodeInfo, target: AccessibilityNodeInfo): Boolean {
        var current: AccessibilityNodeInfo? = node
        repeat(64) {
            val c = current ?: return false
            if (c == target) return true
            current = c.parent
        }
        return current != null // excessively deep ancestry: fail closed
    }

    private fun offerPair(nodes: List<AccessibilityNodeInfo>): Pair<AccessibilityNodeInfo, AccessibilityNodeInfo>? {
        val a = buttonTargets(nodes, RealButtonSemantics::isAccept).singleOrNull() ?: return null
        val d = buttonTargets(nodes, RealButtonSemantics::isDecline).singleOrNull() ?: return null
        if (a == d || within(a, d) || within(d, a)) return null
        if (nodes.any { matchingLabel(it, RealButtonSemantics::isDecline) && within(it, a) } ||
            nodes.any { matchingLabel(it, RealButtonSemantics::isAccept) && within(it, d) }) return null
        return a to d
    }

    fun scopedOffer(nodes: List<AccessibilityNodeInfo>, links: Map<AccessibilityNodeInfo, AccessibilityNodeInfo?>? = null): RealScopedOffer {
        val full = texts(nodes)
        val pair = offerPair(nodes) ?: return RealOfferScopeEngine.select(full, emptyList())
        val available = nodes.toHashSet()
        // Cache parent links once: avoid repeatedly querying the accessibility
        // service while scanning multiple ancestor branches.
        val parentByNode = links ?: (nodes as? FreshTree2129)?.parents ?: nodes.associateWith { it.parent }
        val childrenByParent = nodes.groupBy { parentByNode[it] }
        fun branchNodes(branch: AccessibilityNodeInfo): List<AccessibilityNodeInfo> {
            val found = linkedSetOf<AccessibilityNodeInfo>()
            val q = java.util.ArrayDeque<AccessibilityNodeInfo>()
            q.add(branch)
            while (q.isNotEmpty() && found.size < nodes.size) {
                val n = q.removeFirst()
                if (found.add(n)) childrenByParent[n]?.forEach { q.add(it) }
            }
            // Preserve tree traversal order for parser fingerprint and labels.
            return nodes.filter { it in found }
        }
        val auxiliaries = mutableSetOf<AccessibilityNodeInfo>()
        if (RealOfferReadOnlyEngine.inspect(full).payCount > 1) {
            for (label in nodes.filter { n ->
                listOf(n.text?.toString().orEmpty(), n.contentDescription?.toString().orEmpty())
                    .any(RealOfferScopeEngine::isSeparateEarningsLabel)
            }) {
                var group: AccessibilityNodeInfo? = parentByNode[label]
                repeat(3) {
                    val candidate = group ?: return@repeat
                    if (candidate !in available || parentByNode[candidate] == null) {
                        group = null
                        return@repeat
                    }
                    val children = branchNodes(candidate)
                    if (pair.first !in children && pair.second !in children &&
                        RealOfferScopeEngine.isSeparateEarningsGroup(texts(children))) {
                        auxiliaries.addAll(children)
                        group = null
                    } else group = parentByNode[candidate]
                }
            }
        }
        val eligibleNodes = nodes.filterNot { it in auxiliaries }
        val filteredFull = texts(eligibleNodes)
        val ancestors = mutableListOf<List<String>>()
        var current = parentByNode[pair.first]
        // Search the current control ancestry, not generic resource IDs or screen coordinates.
        repeat(12) {
            val branch = current ?: return@repeat
            if (branch !in available || parentByNode[branch] == null || branch.windowId != pair.first.windowId) {
                current = null
                return@repeat
            }
            val scoped = branchNodes(branch).filterNot { it in auxiliaries }
            // Whole-window wrappers with only one visible child are not offer cards.
            if (scoped.isNotEmpty() && scoped.size < nodes.size - 1) {
                val candidateLines = texts(scoped)
                ancestors.add(candidateLines)
                if (RealOfferScopeEngine.select(filteredFull, ancestors).source == "ACCEPT_CARD") {
                    current = null
                    return@repeat
                }
            }
            current = parentByNode[branch]
        }
        val selected = RealOfferScopeEngine.select(filteredFull, ancestors)
        val fullProbe = RealOfferReadOnlyEngine.inspect(filteredFull)
        if (selected.probe.metrics != null && fullProbe.metrics == selected.probe.metrics) {
            val full = OfferMetricsParser.parse(RealOfferReadOnlyEngine.offerLines(filteredFull))
            val local = OfferMetricsParser.parse(RealOfferReadOnlyEngine.offerLines(selected.lines))
            if ((full.stopsCount != null && local.stopsCount == null) ||
                (full.ordersCount != null && local.ordersCount == null))
                return RealScopedOffer(filteredFull, fullProbe, "WINDOW_METADATA")
        }
        return if (selected.source == "WINDOW" && auxiliaries.isNotEmpty() &&
            selected.probe.metrics != null) selected.copy(source = "EARNINGS_EXCLUDED") else selected
    }

    // Observation only, used by the bubble even when offers are not armed.
    fun offerReading(root: AccessibilityNodeInfo): RealScopedOffer? =
        tree(root)?.let { scopedOffer(it) }

    private fun corroborate(scoped: RealScopedOffer): ParsedOffer? {
        val metrics = scoped.probe.metrics ?: return null
        val parsed = DoorDashParser.parseOffer(RealOfferReadOnlyEngine.offerLines(scoped.lines)) ?: return null
        return parsed.takeIf { it.totalPayout == metrics.payout &&
            it.totalMiles == metrics.miles && it.estimatedMinutes == metrics.minutes }
    }
    private fun click(root: AccessibilityNodeInfo, target: AccessibilityNodeInfo?, permitted: () -> Boolean,
                      reserve: (() -> Boolean)? = null,
                      verify: ((List<AccessibilityNodeInfo>) -> Boolean)? = null): Boolean {
        val current = service.rootInActiveWindow ?: return false
        if (!permitted() || !allowedWindow(root) || current.packageName?.toString() != pkg || current.windowId != root.windowId ||
            target == null || !target.refresh() || target.windowId != current.windowId ||
            target.packageName?.toString() != pkg || !target.isVisibleToUser || !target.isEnabled || !realClickable(target)) return false
        val freshNodes = tree(current) ?: return false
        if (!consistentTarget(target) || target !in freshNodes || AutoclickVisualAndRouteGuard.isPausedByHumanTouch() || !permitted()) return false
        // Reserve only after all interaction gates pass. No intervening main-thread callbacks.
        if (verify != null && !verify(freshNodes)) return false
        val r = android.graphics.Rect()
        target.getBoundsInScreen(r)
        if (r.isEmpty || !permitted() || !allowedWindow(root) || AutoclickVisualAndRouteGuard.isPausedByHumanTouch()) {
            RealDiagnosticJournal.record(context, "REAL_CANCEL_BEFORE_CLICK invalidWindowOrTouch=true")
            return false
        }
        if (reserve != null && !reserve()) return false
        AutoclickVisualAndRouteGuard.markAutomaticClick()
        val clickStarted = SystemClock.elapsedRealtime()
        val clicked = runCatching { target.performAction(AccessibilityNodeInfo.ACTION_CLICK) }.getOrDefault(false)
        com.dashpilotauto.app.engine.RealActionDiagnostics.sample("click", SystemClock.elapsedRealtime() - clickStarted, clicked)
        if (clicked && !r.isEmpty) {
            val lbl = norm(target.text ?: target.contentDescription)
            val actType = when {
                RealButtonSemantics.isAccept(lbl) -> TapActionType.ACCEPT
                RealButtonSemantics.isDecline(lbl) || RealRejectConfirmation.isConfirm(lbl) -> TapActionType.REJECT
                RealButtonSemantics.isChatEntry(lbl) || RealButtonSemantics.isChatSend(lbl) -> TapActionType.MESSAGE
                else -> TapActionType.GENERIC
            }
            AutoclickVisualAndRouteGuard.showTapIndicator(context, r.exactCenterX(), r.exactCenterY(), actType)
        }
        return clicked
    }
    private fun offer(root: AccessibilityNodeInfo, nodes: List<AccessibilityNodeInfo>, lines: List<String>,
                      scoped: RealScopedOffer, now: Long): Result {
        if (rejection != null || acceptancePending(now)) return Result(busy = true, offer = "Decisión en comprobación")
        AutoclickVisualAndRouteGuard.publishStep(AutomationLiveStep.READING_ORDER, "Leyendo oferta en pantalla...")
        val metrics = scoped.probe.metrics ?: return Result(offer = "Oferta incompleta: sin acción")
        val parsed = corroborate(scoped) ?: return Result(offer = "Lectura no corroborada")
        if (!allowOffers()) { offerGate.interrupt(); return Result(offer = "Ofertas automáticas desactivadas") }
        val review = RealBasicOfferReviewEngine.review(metrics, AppPrefs.realBasicFilterSnapshot(context))
        val stops = parsed.reportedStopsCount
        val globalMetrics = OfferMetricsParser.parse(RealOfferReadOnlyEngine.offerLines(lines))
        if (globalMetrics.stopsCount != null && globalMetrics.stopsCount != stops ||
            globalMetrics.ordersCount != null && globalMetrics.ordersCount !=
                OfferMetricsParser.parse(RealOfferReadOnlyEngine.offerLines(scoped.lines)).ordersCount)
            return Result(offer = "Paradas o pedidos fuera de tarjeta: sin acción")
        val joined = lines.joinToString(" | ")
        val fullLower = RouteLaunchProEngine.normalize(joined)
        val stackCue = listOf("stacked", "varias entregas", "pedido doble", "orden doble", "double order")
            .any { fullLower.contains(it) }
        val addressList = AppPrefs.isAutoRejectBlacklistEnabled(context) && AppPrefs.blacklistFlow.value.isNotEmpty()
        val merchantCandidate = parsed.merchantName.ifBlank { joined }
        val blacklisted = AppPrefs.isStoreBlacklisted(context, merchantCandidate) ||
            (addressList && AppPrefs.isAddressBlacklisted(context, joined))
        val dpm = metrics.payout / metrics.miles
        val mpm = metrics.minutes / metrics.miles
        val perStop = metrics.payout / (stops ?: 1).coerceAtLeast(1)
        val shopRejected = AutoclickPowerEngines.shouldRejectShopAndDeliver(context, metrics.payout, lines)
        val addOnSniperHit = !blacklisted && !shopRejected &&
            AutoclickPowerEngines.shouldSniperAcceptAddOn(context, metrics.payout, metrics.miles, lines)
        val extra = blacklisted || shopRejected ||
            (AppPrefs.isMinPerStopFilterEnabled(context) && (stops ?: 1) > 1 && perStop < AppPrefs.getMinPerStop(context)) ||
            (AppPrefs.isStackSmartFilterEnabled(context) && (stops ?: 1) >= AppPrefs.getStackMinStopsTrigger(context) &&
                (perStop < AppPrefs.getStackMinPerStop(context) || mpm * 0.9 > AppPrefs.getStackMaxMpm(context)))
        val rescue = "pago" !in review.failed && (addOnSniperHit ||
            (!blacklisted && !shopRejected && AppPrefs.isHighRateOverrideEnabled(context) && dpm >= AppPrefs.getHighRateOverrideDpm(context)))
        val manual = manualDecision?.takeIf { it.matches(metrics, now) }
        if (manual == null && manualDecision != null) {
            manualDecision = null
            RealDiagnosticJournal.record(context, "REAL_MANUAL_DECISION discarded=true")
        }
        val action = manual?.action ?: RealActionEvidence.offerAction(review, extra, rescue, false,
            AppPrefs.isAutoAcceptEnabled(context), AppPrefs.isAutoRejectStep1Enabled(context))
            ?: return Result(offer = "Sin acción según filtros o interruptores")
        // Solo bloquear en Capa 1 si la proyección de AR ya es visible y cae bajo el mínimo.
        if (manual == null && action == "DECLINE" && AppPrefs.isMinArFilterEnabled(context)) {
            val projected = DoorDashParser.parseArProjection(lines)?.projectedAfterDeclinePercent
            if (projected != null && projected in 0..100 && projected < AppPrefs.getMinAr(context))
                return Result(offer = "AR protegido: rechazo manual")
        }
        val pair = offerPair(nodes)
        if (pair == null) {
            val al = nodes.count { matchingLabel(it, RealButtonSemantics::isAccept) }
            val dl = nodes.count { matchingLabel(it, RealButtonSemantics::isDecline) }
            val at = buttonTargets(nodes, RealButtonSemantics::isAccept).size
            val dt = buttonTargets(nodes, RealButtonSemantics::isDecline).size
            return Result(offer = "Botones de oferta no verificados: acceptLabels=$al acceptTargets=$at declineLabels=$dl declineTargets=$dt")
        }
        val (a, d) = pair
        val fingerprint = parsed.fingerprint
        val reservationKey = RealActionEvidence.offerReservationKey(fingerprint, lines)
        if (lastRouteOfferKey != reservationKey) {
            lastRouteOfferKey = reservationKey
            lastRequestedOfferKey = ""
        }
        if (lastRequestedOfferKey == reservationKey) return Result(offer = "Oferta ya solicitada; sin repetir")
        val cancelNow = AppPrefs.cancelAutoAcceptSignal.value
        if (manual != null) {
            // La orden manual es posterior a cualquier cancelación de la cuenta atrás.
            lastCancelSignalSeen = cancelNow
            canceledOfferKey = ""
            decisionSequence.reset()
        } else if (cancelNow != lastCancelSignalSeen) {
            lastCancelSignalSeen = cancelNow
            canceledOfferKey = reservationKey
            offerGate.interrupt()
            decisionSequence.reset()
            AppPrefs.clearPendingActionCountdown()
            return Result(offer = "Acción cancelada por usuario")
        }
        if (canceledOfferKey == reservationKey) {
            return Result(offer = "Acción cancelada por usuario")
        }
        val voiceOn = AppPrefs.isAutoReadVoiceEnabled(context) && !AppPrefs.bubbleSilentAllFlow.value
        val delay = if (action == "ACCEPT") {
            if (AppPrefs.isAutoAcceptDelayEnabled(context)) AppPrefs.getAutoAcceptDelaySec(context) * 1000L else 0L
        } else {
            if (AppPrefs.isStep1DelayEnabled(context)) AppPrefs.getActionDelay(context) * 1000L else 0L
        }
        val sequenceKey = "$reservationKey|$action"
        val decisionState = if (manual != null) RealDecisionSequence.State.READY
            else decisionSequence.observe(sequenceKey, voiceOn, delay, now)
        when (decisionState) {
            RealDecisionSequence.State.START_VOICE -> {
                val label = if (action == "ACCEPT") "Aceptar." else "Rechazar."
                val spoken = String.format(java.util.Locale("es","US"),
                    "%s %.2f dólares, %.1f millas, %d minutos, %.2f por milla.",
                    label, metrics.payout, metrics.miles, metrics.minutes, dpm)
                val token = decisionSequence.token()
                AppPrefs.startPendingActionCountdown("Leyendo decisión", RealDecisionSequence.VOICE_TIMEOUT_MS, action == "ACCEPT", true)
                val voiceRequestedAt = SystemClock.elapsedRealtime()
                com.dashpilotauto.app.util.DashPilotVoiceCopilot.speak(context, spoken, force = true,
                    verifiedResult = { ok ->
                        if (decisionSequence.token() == token) {
                            decisionSequence.voiceResult(token, ok, SystemClock.elapsedRealtime())
                            AppPrefs.clearPendingActionCountdown()
                        }
                        com.dashpilotauto.app.engine.RealActionDiagnostics.sample(
                            if (decisionSequence.token() == token) "voiceCurrent" else "voiceStale",
                            SystemClock.elapsedRealtime() - voiceRequestedAt, ok)
                    })
                return Result(offer = "Oferta verificada: esperando voz")
            }
            RealDecisionSequence.State.WAIT_VOICE -> return Result(offer = "Oferta verificada: esperando voz")
            RealDecisionSequence.State.VOICE_FAILED -> {
                AppPrefs.clearPendingActionCountdown()
                return Result(offer = "Voz no confirmada: decisión manual")
            }
            RealDecisionSequence.State.WAIT_DELAY -> {
                if (AppPrefs.pendingActionCountdownFlow.value.let {
                    !it.active || it.isVoiceReading ||
                        it.remainingMs(SystemClock.elapsedRealtime(), System.currentTimeMillis()) <= 0L
                })
                    AppPrefs.startPendingActionCountdown(if (action == "ACCEPT") "Auto-Aceptar" else "Rechazar (Capa 1)",
                        decisionSequence.remaining(delay, now), action == "ACCEPT", false)
                return Result(offer = "Oferta verificada: esperando retraso")
            }
            RealDecisionSequence.State.READY -> Unit
        }
        if (manual == null && com.dashpilotauto.app.util.DashPilotVoiceCopilot.isSpeaking)
            return Result(offer = "Oferta verificada: esperando voz")
        // Require two fresh observations even with delay disabled.
        if (!offerGate.observe("${root.windowId}|$reservationKey|$action", true, 0L, now))
            return Result(offer = "Oferta verificada: esperando retraso")
        AppPrefs.clearPendingActionCountdown()
        var requested = false
        val clicked = click(root, if (action == "ACCEPT") a else d, { allowOffers() && if (manual != null) manual.live(SystemClock.elapsedRealtime()) else !com.dashpilotauto.app.util.DashPilotVoiceCopilot.isSpeaking && (if (action == "ACCEPT") AppPrefs.isAutoAcceptEnabled(context) else AppPrefs.isAutoRejectStep1Enabled(context)) }, reserve = {
            RealOperationSettings.reserveVerifiedAction(context, "offer", reservationKey, System.currentTimeMillis(), 120000L).also { requested = it }
        }) { fresh ->
            val freshLines = texts(fresh)
            val freshScoped = scopedOffer(fresh)
            val freshGlobal = OfferMetricsParser.parse(RealOfferReadOnlyEngine.offerLines(freshLines))
            val f = RealScreenProbeEngine.inspect(controls(fresh), true, false)
            f.stage == "OFFER" && !f.ambiguous && f.chat.inputCount == 0 &&
                !imeVisible() && freshScoped.probe.metrics == metrics &&
                corroborate(freshScoped)?.fingerprint == fingerprint &&
                freshGlobal.stopsCount == globalMetrics.stopsCount &&
                freshGlobal.ordersCount == globalMetrics.ordersCount &&
                listOf("stacked", "varias entregas", "pedido doble", "orden doble", "double order")
                    .any { RouteLaunchProEngine.normalize(freshLines.joinToString(" | ")).contains(it) } == stackCue &&
                (!addressList || AppPrefs.isAddressBlacklisted(context, freshLines.joinToString(" | ")) ==
                    AppPrefs.isAddressBlacklisted(context, joined)) &&
                (manual != null || action != "DECLINE" || !AppPrefs.isMinArFilterEnabled(context) ||
                    DoorDashParser.parseArProjection(freshLines)?.projectedAfterDeclinePercent?.let {
                        it !in 0..100 || it >= AppPrefs.getMinAr(context)
                    } != false) &&
                offerPair(fresh) == pair &&
                RealActionEvidence.offerReservationKey(fingerprint, freshLines) == reservationKey
        }
        if (!requested) return Result(offer = "Oferta cambió o ya reservada; sin clic")
        if (clicked) AutoclickVisualAndRouteGuard.publishStep(
            if (action == "ACCEPT") AutomationLiveStep.ACCEPTING_ORDER else AutomationLiveStep.REJECTING_ORDER,
            "Solicitud ejecutada; verificando resultado")
        lastRequestedOfferKey = reservationKey
        manualDecision = null
        val record = OrderHistoryRecord(
            id = java.util.UUID.randomUUID().mostSignificantBits and Long.MAX_VALUE,
            timestampMs = System.currentTimeMillis(),
            merchant = parsed.merchantName.ifBlank { "Oferta DoorDash" },
            address = "", payout = metrics.payout, miles = metrics.miles, minutes = metrics.minutes,
            accepted = action == "ACCEPT", reason = "",
            stopsCount = stops ?: 1, isShopAndDeliver = parsed.isShopAndDeliver
        )
        if (clicked && action == "DECLINE") rejection = RejectJob(now, fingerprint, metrics, record, manual = manual != null)
        if (clicked && action == "ACCEPT") {
            acceptance = AcceptJob(now, record, parsed.merchantName, fingerprint,
                RealActionEvidence.singleVisitVerified(stops, globalMetrics.ordersCount, parsed.isStacked || stackCue), parsed.fingerprint)
        }
        if (clicked) AppPrefs.updateBubbleOffer(true, "DESPUES_PENDIENTE", record.merchant, record.address,
            record.payout, record.miles, record.minutes, "DECISION_PENDIENTE",
            if (action == "ACCEPT") "Aceptación solicitada; verificando" else "Rechazo solicitado; verificando", autoExpand = null)
        decisionSequence.reset()
        val status = if (clicked) "Solicitud $action ejecutada (sin confirmación)" else "Acción incierta; no reintentar"
        if (clicked) DriverGamificationEngine.recordAutoClickAction(context, action == "ACCEPT")
        RealDiagnosticJournal.record(context, "REAL_OFFER $action requested=$clicked")
        return Result(busy = true, offer = status)
    }

    private fun confirmTarget(nodes: List<AccessibilityNodeInfo>): AccessibilityNodeInfo? {
        val candidates = buttonTargets(nodes, RealRejectConfirmation::isConfirm)
        val cancel = nodes.filter { matchingLabel(it, RealRejectConfirmation::isCancel) }
        val accept = nodes.filter { matchingLabel(it, RealButtonSemantics::isAccept) }
        val markers = nodes.filter { n ->
            matchingLabel(n, RealRejectConfirmation::isQuestion) || matchingLabel(n, RealRejectConfirmation::isHeading)
        }
        fun valid(target: AccessibilityNodeInfo) = (cancel + accept).none { within(it, target) }
        // If the underlying offer remains visible, require a distinct confirmation
        // container without the original Accept button.
        fun scoped(target: AccessibilityNodeInfo): Boolean {
            var p: AccessibilityNodeInfo? = target
            repeat(5) {
                val scope = p ?: return false
                if (scope.parent == null || scope !in nodes) return false
                if (accept.none { within(it, scope) } &&
                    markers.any { it != target && within(it, scope) } &&
                    cancel.any { within(it, scope) } &&
                    candidates.count { within(it, scope) } == 1) return true
                p = scope.parent
            }
            return false
        }
        return candidates.filter { valid(it) && (accept.isEmpty() || scoped(it)) }.singleOrNull()
    }

    private fun handleReject(root: AccessibilityNodeInfo, nodes: List<AccessibilityNodeInfo>, lines: List<String>,
                             report: RealScreenProbe, now: Long): Result? {
        val r = rejection ?: return null
        fun end(reason: String): Result {
            rejection = null
            AppPrefs.clearPendingActionCountdown()
            RealDiagnosticJournal.record(context, "REAL_REJECT_END " + reason)
            return Result(busy = true, offer = reason)
        }
        val cancelNow = AppPrefs.cancelAutoAcceptSignal.value
        if (cancelNow != lastCancelSignalSeen) {
            lastCancelSignalSeen = cancelNow
            return end("Confirmación cancelada por usuario")
        }
        if (!rejectionPending(now)) return end("Rechazo detenido o vencido")
        if (report.stage == "OFFER") {
            val currentScope = scopedOffer(nodes)
            val current = currentScope.probe.metrics
            val fingerprint = corroborate(currentScope)?.fingerprint
            if ((current != null && current != r.metrics) ||
                // Mismo pago, millas y minutos recién pulsado Rechazar: es la misma tarjeta a medio redibujar.
                (fingerprint != null && fingerprint != r.fingerprint && now - r.at > 1500L)) {
                if (r.requestAccepted && !RealRejectConfirmation.dialog(lines) &&
                    report.completeTree && !report.ambiguous && !report.imeVisible) {
                    if (!saveObserved(r.record, "Rechazo observado: nueva oferta tras confirmación"))
                        return Result(busy = true, offer = "Historial: error de escritura")
                }
                return end("Nueva oferta: rechazo anterior cerrado")
            }
        }
        val dialog = RealRejectConfirmation.dialog(lines)
        if (!dialog) {
            if (r.dialogAt >= 0L) {
                if (!r.requestAccepted) return end("Ventana de rechazo cerrada; resultado no verificado")
                if (!RealDecisionHistoryPolicy.closedRejectScreen(report, lines)) {
                    r.closedAt = -1L
                    return Result(busy = true, offer = "Esperando pantalla posterior al rechazo")
                }
                if (r.closedAt < 0L) r.closedAt = now
                if (now - r.closedAt < 500L) return Result(busy = true, offer = "Verificando cierre del rechazo")
                if (!saveObserved(r.record, "Rechazo observado: confirmación y cierre de ventana"))
                    return Result(busy = true, offer = "Historial: error de escritura")
                return end("Rechazo observado; historial actualizado")
            }
            if (now - r.at >= RealRejectConfirmation.OPEN_MS) return end("Confirmación no identificada")
            return Result(busy = true, offer = "Esperando ventana de confirmación")
        }
        if (report.ambiguous || !report.completeTree || report.imeVisible || report.chat.inputCount > 0)
            return Result(busy = true, offer = "Confirmación: pantalla no verificada")
        r.closedAt = -1L
        if (r.dialogAt < 0L) {
            r.dialogAt = now
            RealDiagnosticJournal.record(context, "REAL_REJECT_DIALOG_VERIFIED")
            AutoclickVisualAndRouteGuard.publishStep(AutomationLiveStep.REJECTING_ORDER, "Confirmando rechazo (capa 2)...")
        }
        if (r.attempted) return Result(busy = true, offer = if (r.requestAccepted) "Confirmación solicitada; esperando cierre" else "Confirmación incierta; no repetir")
        if (!AppPrefs.isAutoRejectStep2Enabled(context))
            return Result(busy = true, offer = "Confirmación manual configurada")
        fun arPermits(freshLines: List<String>): Boolean {
            if (!AppPrefs.isMinArFilterEnabled(context)) return true
            val projected = DoorDashParser.parseArProjection(freshLines)?.projectedAfterDeclinePercent
            return projected != null && projected in 0..100 && projected >= AppPrefs.getMinAr(context)
        }
        if (!arPermits(lines)) return Result(busy = true, offer = "AR protegido: confirmación manual")
        if (com.dashpilotauto.app.util.DashPilotVoiceCopilot.isSpeaking) return Result(busy = true, offer = "Esperando fin de voz")
        val delay = if (AppPrefs.isStep2DelayEnabled(context)) AppPrefs.getStep2Delay(context) * 1000L else 0L
        val targetDelay = delay.coerceAtLeast(900L)
        if (now - r.dialogAt < targetDelay) {
            val rem = targetDelay - (now - r.dialogAt)
            if (AppPrefs.pendingActionCountdownFlow.value.let {
                    !it.active || it.isVoiceReading ||
                        it.remainingMs(SystemClock.elapsedRealtime(), System.currentTimeMillis()) <= 0L
                }) {
                AppPrefs.startPendingActionCountdown(
                    label = "Confirmar rechazo (Capa 2)",
                    durationMs = rem,
                    isAccept = false,
                    isVoiceReading = false
                )
            }
            return Result(busy = true, offer = "Retraso de confirmación")
        }
        AppPrefs.clearPendingActionCountdown()
        val target = confirmTarget(nodes)
            ?: return Result(busy = true, offer = "Botón de confirmación ambiguo o no visible")
        // No second request if the first one has an uncertain outcome.
        val clicked = click(root, target, {
            rejection === r && rejectionPending(SystemClock.elapsedRealtime()) &&
                AppPrefs.isAutoRejectStep2Enabled(context)
        }, reserve = { r.attempted = true; true }) { fresh ->
            val f = texts(fresh)
            val freshScope = scopedOffer(fresh)
            val fingerprint = corroborate(freshScope)?.fingerprint
            val freshReport = RealScreenProbeEngine.inspect(controls(fresh), true, false)
            val newOffer = freshReport.stage == "OFFER" &&
                ((freshScope.probe.metrics?.let { it != r.metrics } == true) ||
                 (fingerprint != null && fingerprint != r.fingerprint))
            !newOffer && !freshReport.ambiguous && freshReport.chat.inputCount == 0 &&
                RealRejectConfirmation.dialog(f) && arPermits(f) && confirmTarget(fresh) == target
        }
        if (!r.attempted) return Result(busy = true, offer = "Confirmación cambió; esperando nueva lectura")
        r.requestAccepted = clicked
        if (clicked) DriverGamificationEngine.recordAutoClickAction(context, false)
        RealDiagnosticJournal.record(context, "REAL_REJECT_CONFIRM requested=$clicked")
        return Result(busy = true, offer = if (clicked) "Confirmación solicitada; esperando cierre" else "Confirmación incierta; no repetir")
    }

    private fun classicStageEnabled(stage: AutoMessageProStage): Boolean = when (stage) {
        AutoMessageProStage.ARRIVAL -> AppPrefs.isMsgArriveStoreEnabled(context)
        AutoMessageProStage.PICKUP, AutoMessageProStage.ROUTE -> AppPrefs.isMsgAfterConfirmEnabled(context)
        AutoMessageProStage.COMPLETED -> AppPrefs.isMsgBeforeDeliveryEnabled(context)
        else -> false
    }

    private fun body(stage: AutoMessageProStage, identity: OrderIdentityEvidence): String? {
        val rule = AutoMessageProSettings.read(context, stage)
        if (!rule.enabled && !classicStageEnabled(stage)) return null
        val classicTemplate = when (stage) {
            AutoMessageProStage.ARRIVAL -> AppPrefs.getActiveTemplateForStage(context, MessageStage.ARRIVE_STORE)?.body
            AutoMessageProStage.PICKUP, AutoMessageProStage.ROUTE -> AppPrefs.getActiveTemplateForStage(context, MessageStage.AFTER_CONFIRM_ORDER)?.body
            AutoMessageProStage.COMPLETED -> AppPrefs.getActiveTemplateForStage(context, MessageStage.BEFORE_DELIVERY)?.body
            else -> null
        }
        val raw = AutoMessageBodyChoice.choose(rule.enabled, rule.templateId,
            AppPrefs.messageTemplates.value.firstOrNull { it.id == rule.templateId && it.enabled }?.body,
            classicStageEnabled(stage) && !(stage == AutoMessageProStage.ROUTE && rule.enabled), classicTemplate) ?: return null
        return DynamicMessageResolver.resolve(raw, AppPrefs.isDynamicVarsEnabled(context), identity.recipientKey, null)
            .trim().takeIf { it.isNotBlank() && it.length <= 500 && '{' !in it && '}' !in it }
    }

    private fun outgoingVisible(j: ChatJob, nodes: List<AccessibilityNodeInfo>): Boolean {
        val lines = chatLines(nodes)
        return RealMessageVisibility.confirmedOutgoingCount(lines, j.body) > j.outgoingBefore ||
            (j.sendRequested && RealMessageVisibility.appearedAfterSend(j.visibleBefore, lines, j.body))
    }

    private fun handleChat(root: AccessibilityNodeInfo, nodes: List<AccessibilityNodeInfo>,
                           lines: List<String>, report: RealScreenProbe, now: Long): Result? {
        val j = job ?: return null
        fun end(reason: String): Result {
            if (j.wrote || j.sent || j.sendReserved) opening.terminal(j.reservation, now)
            job = null
            RealDiagnosticJournal.record(context, "REAL_CHAT_END stage=${j.stage.name} reason=$reason")
            return Result(busy = true, message = reason)
        }
        if (!allowedWindow(root)) return Result(busy = true, message = "Chat en pausa: ventana no activa")
        if (j.returnRequested && report.chat.inputCount == 0 &&
            report.chat.state == SmartChatState.ENTRY_CANDIDATE &&
            RealActionEvidence.sameIdentity(j.identity, identityFor(lines, report.stage, now))) {
            RealDiagnosticJournal.record(context, "REAL_RETURN_CONFIRMED stage=${j.stage.name}")
            return end("Retorno al pedido confirmado")
        }
        if (!allowMessages() || body(j.stage, j.identity) != j.body || now - j.started > 30000L)
            return end(if (j.sent || j.sendReserved) "Envío sin confirmación; no se repite" else "Transacción pausada o vencida")
        if (j.seenChat && report.chat.inputCount == 0 && !j.returnRequested && !report.imeVisible &&
            report.stage == "UNKNOWN" && report.chat.entryCount == 0 && now - j.started < 3000L)
            return Result(busy = true, message = "Verificando transición de chat")
        if (j.seenChat && report.chat.inputCount == 0 && !j.returnRequested && !report.imeVisible) {
            opening.terminal(j.reservation, now)
            return end("Chat cerrado manualmente; no reabrir")
        }
        if (!continuity.conversationMatches(j.identity, chatLines(nodes))) {
            if (report.chat.inputCount > 0) return end("Chat no verificado: identidad insuficiente")
            return Result(busy = true, message = "Esperando chat identificado")
        }
        if (report.chat.state == SmartChatState.AMBIGUOUS || report.chat.state == SmartChatState.PROTECTED_SCREEN ||
            !report.completeTree || report.ambiguous || report.stage in setOf("OFFER", "RECEIPT_SCAN", "PHOTO_PENDING", "DELIVERY_CHECKLIST", "FINALIZATION_PENDING"))
            return end("Pantalla protegida")
        if (report.chat.inputCount == 1) j.seenChat = true
        val editors = nodes.filter { it.isEditable && it.isEnabled }
        val field = editors.singleOrNull()
        val send = chatTargets(nodes, true).filter { it.isEnabled }.singleOrNull()
        if (report.imeVisible && !j.sent && !j.sendReserved) {
            if (j.imeRequested < 0L) {
                val freshRoot = service.rootInActiveWindow
                val fresh = freshRoot?.let { tree(it) }
                if (freshRoot != null && freshRoot.windowId == root.windowId && fresh != null &&
                    allowMessages() && imeVisible() &&
                    continuity.conversationMatches(j.identity, chatLines(fresh))) {
                    j.imeRequested = now
                    service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
                    RealDiagnosticJournal.record(context, "REAL_IME_DISMISS_REQUEST")
                }
            }
            return Result(busy = true, message = "Esperando cierre del teclado")
        }
        if (j.returnRequested) return Result(busy = true, message = "Esperando retorno al pedido")
        if (!j.sent && j.sendRequested && j.wrote && field != null && draft(field).isBlank() &&
            outgoingVisible(j, nodes)) {
            j.sent = true
            RealOperationSettings.recordVisibleMessage(context, j.reservation, System.currentTimeMillis())
        }
        if (j.sent) {
            if (report.imeVisible) {
                if (!j.postSendImeRequested) {
                    val freshRoot = service.rootInActiveWindow
                    val fresh = freshRoot?.let { tree(it) }
                    if (freshRoot != null && freshRoot.windowId == root.windowId && fresh != null &&
                        allowMessages() && imeVisible() &&
                        continuity.conversationMatches(j.identity, chatLines(fresh))) {
                        j.postSendImeRequested = true
                        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
                    }
                }
                return Result(busy = true, message = "Esperando cierre del teclado tras envío")
            }
            val outgoing = outgoingVisible(j, nodes)
            if (outgoing && (field == null || draft(field).isBlank())) {
                val back = uniqueButton(nodes) {
                    it in setOf(
                        "volver", "back", "atras", "regresar", "cerrar chat", "close chat",
                        "navegar hacia arriba", "navigate up", "cerrar", "close"
                    )
                }
                fun safeReturn(fresh: List<AccessibilityNodeInfo>): Boolean {
                    val editor = fresh.filter { it.isEditable && it.isEnabled }.singleOrNull() ?: return false
                    return !imeVisible() && draft(editor).isBlank() &&
                        continuity.conversationMatches(j.identity, chatLines(fresh)) &&
                        outgoingVisible(j, fresh)
                }
                val returned = if (back != null) click(root, back, ::allowMessages) { fresh ->
                    safeReturn(fresh)
                } else {
                    val active = service.rootInActiveWindow
                    val fresh = active?.let { tree(it) }
                    if (active != null && active.windowId == root.windowId && fresh != null &&
                        allowMessages() && !AutoclickVisualAndRouteGuard.isPausedByHumanTouch() && safeReturn(fresh))
                        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK) else false
                }
                if (visibleMessages.size < 2048) visibleMessages.add(j.reservation)
                RealOperationSettings.recordVisibleMessage(context, j.reservation, System.currentTimeMillis())
                if (j.sendRequested && !j.returnRequested) DriverGamificationEngine.recordAutoMessageSent(context)
                AutoclickVisualAndRouteGuard.publishStep(AutomationLiveStep.SENDING_STAGE_MESSAGE, "Mensaje enviado · volviendo a la orden...")
                RealDiagnosticJournal.record(context, "REAL_MESSAGE_VISIBLE stage=${j.stage.name} returnRequested=$returned")
                if (returned) {
                    j.returnRequested = true
                    return Result(busy = true, message = "Mensaje visible; verificando retorno")
                }
                return end("Mensaje visible; retorno manual necesario")
            }
            return Result(busy = true, message = "Esperando evidencia de mensaje saliente")
        }
        if (j.sendReserved) return Result(busy = true, message = "Envío reservado; esperando evidencia sin repetir")
        if (field == null || report.chat.inputCount != 1) return Result(busy = true, message = "Esperando editor único")
        val actual = draft(field)
        if (!j.wrote) {
            if (RealMessageVisibility.confirmedOutgoingCount(chatLines(nodes), j.body) > 0) {
                j.sent = true
                if (visibleMessages.size < 2048) visibleMessages.add(j.reservation)
                RealOperationSettings.recordVisibleMessage(context, j.reservation, System.currentTimeMillis())
                opening.terminal(j.reservation, now)
                return Result(busy = true, message = "Mensaje ya visible; verificando cierre sin reenviar")
            }
            val guard = MessageDispatchGuard.evaluate(MessageDispatchEvidence(j.stage,
                j.identity.orderKey, j.identity.orderKey, j.identity.recipientKey, j.identity.recipientKey,
                true, true, true, true, true, true, false, actual.isBlank(),
                j.stage in setOf(AutoMessageProStage.ACCESS, AutoMessageProStage.LOCATION), j.body))
            if (!guard.allowed) {
                opening.terminal(j.reservation, now)
                return end(guard.reason)
            }
            val args = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, j.body) }
            val current = service.rootInActiveWindow ?: return end("Ventana cambió")
            val fresh = tree(current) ?: return end("Ventana cambió")
            if (!allowedWindow(root) || !allowMessages() || imeVisible() || current.windowId != root.windowId ||
                !continuity.conversationMatches(j.identity, chatLines(fresh)) ||
                fresh.filter { it.isEditable && it.isEnabled }.singleOrNull() != field ||
                !field.refresh() || !field.isVisibleToUser || draft(field).isNotBlank()) return end("Editor no disponible")
            if (!field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
                j.writeFailures++
                if (j.writeFailures < 2) return Result(busy = true, message = "Editor rechazó escritura; revalidando")
                opening.terminal(j.reservation, now)
                return end("Editor no aceptó escritura")
            }
            j.wroteAt = now
            j.wrote = true
            opening.terminal(j.reservation, now)
            return Result(busy = true, message = "Borrador solicitado")
        }
        if (j.wroteAt >= 0L && now - j.wroteAt >= 6500L &&
            (actual.isBlank() || send == null || report.chat.enabledSendCount != 1)) {
            RealDiagnosticJournal.record(context, "REAL_CHAT_MANUAL stage=${j.stage.name} send=${report.chat.sendCount} enabled=${report.chat.enabledSendCount} unlabeled=${report.unlabeledButtons}")
            return end("Verifica el borrador y envía manualmente")
        }
        if (actual.isBlank()) return Result(busy = true, message = "Esperando borrador escrito")
        if (actual != j.body) return end("Borrador cambió o no coincide")
        if (send == null || report.chat.enabledSendCount != 1) return Result(busy = true, message = "Esperando botón Enviar único")
        // Do not resend an already visible outgoing message with the same body.
        if (RealMessageVisibility.confirmedOutgoingCount(chatLines(nodes), j.body) > 0)
            return end("Mensaje ya visible; no duplicar")
        j.outgoingBefore = RealMessageVisibility.confirmedOutgoingCount(chatLines(nodes), j.body)
        j.visibleBefore = RealMessageVisibility.outgoingOrSentInChatCount(chatLines(nodes), j.body)
        var reserved = false
        val clicked = click(root, send, ::allowMessages, reserve = {
            RealOperationSettings.reserveVerifiedAction(context, "message", j.reservation, System.currentTimeMillis(), 4 * 60 * 60 * 1000L)
                .also { reserved = it; j.sendReserved = it }
        }) { fresh ->
            !imeVisible() && continuity.conversationMatches(j.identity, chatLines(fresh)) &&
                draft(fresh.filter { it.isEditable && it.isEnabled }.singleOrNull()) == j.body &&
                RealMessageVisibility.confirmedOutgoingCount(chatLines(fresh), j.body) == 0 &&
                chatTargets(fresh, true).size == 1 &&
                chatTargets(fresh, true).filter { it.isEnabled }.singleOrNull() == send
        }
        if (!reserved) return Result(busy = true, message = "Envío no solicitado: control cambió o etapa reservada")
        j.sendRequested = clicked
        RealDiagnosticJournal.record(context, "REAL_MESSAGE stage=${j.stage.name} requested=$clicked")
        return Result(busy = true, message = if (clicked) "Envío solicitado, verificando" else "Envío incierto, no repetir")
    }

    // Observation only: no click, chat opening, route or voice dispatch.
    fun observeManualDecision(root: AccessibilityNodeInfo, nodes: List<AccessibilityNodeInfo>,
                              report: RealScreenProbe, observedOffer: RealScopedOffer?) {
        val now = SystemClock.elapsedRealtime()
        if (!active()) { interrupt(); return }
        if (manualOfferSnapshot?.let { !RealDecisionHistoryPolicy.manualCaptureValid(true, it.at, now) } == true)
            manualOfferSnapshot = null
        if (!allowedWindow(root)) { manualOfferSnapshot = null; return }
        if (!report.completeTree || nodes.isEmpty() || report.ambiguous || report.imeVisible) return
        val lines = texts(nodes)
        val offerFrame = report.stage == "OFFER" && report.chat.inputCount == 0
        val verifiedOffer = if (offerFrame) (observedOffer ?: scopedOffer(nodes)) else null
        val verifiedParsed = verifiedOffer?.let { corroborate(it) }
        val verifiedFingerprint = verifiedParsed?.fingerprint?.takeIf { offerPair(nodes) != null }
        acceptance?.let { a ->
            if (!acceptancePending(now)) {
                acceptance = null
                val old = AppPrefs.bubbleState.value
                if (old.phase == "DESPUES_PENDIENTE" && old.payout == a.record.payout && old.merchant == a.record.merchant)
                    AppPrefs.updateBubbleOffer(true, "DESPUES_PENDIENTE", old.merchant, old.address, old.payout, old.miles, old.minutes,
                        "DECISION_NO_VERIFICADA", "Aceptación no verificada", autoExpand = null)
                RealDiagnosticJournal.record(context, "REAL_HISTORY ACCEPT_UNVERIFIED")
            } else if (RealDecisionHistoryPolicy.acceptedScreen(report, lines, a.merchantEvidence)) {
                if (saveObserved(a.record, "Aceptación observada: pantalla de recogida")) {
                    continuity.accepted(a.fingerprint + "|" + a.record.timestampMs, a.singleVisit, now, verifiedStoreScreen = true)
                    acceptance = null
                }
            } else if (offerFrame && (RealDecisionHistoryPolicy.differentOffer(a.rawFingerprint, verifiedFingerprint) || now - a.at > 5000L)) {
                // Keep the existing reservation; do not block a fresh offer indefinitely.
                acceptance = null
            }
        }
        if (!offerFrame) {
            if (report.stage != "UNKNOWN") manualOfferSnapshot = null
            return
        }
        if (acceptancePending(now) || rejectionPending(now)) { manualOfferSnapshot = null; return }
        if (verifiedOffer?.probe?.contradictory == true) { manualOfferSnapshot = null; return }
        val metrics = verifiedOffer?.probe?.metrics ?: return
        val parsed = verifiedParsed ?: return
        manualOfferSnapshot = null
        val manualMetrics = OfferMetricsParser.parse(RealOfferReadOnlyEngine.offerLines(lines))
        val manualStack = parsed.isStacked || RouteLaunchProEngine.normalize(lines.joinToString(" ")).contains("varias entregas")
        if (offerPair(nodes) != null) {
            manualOfferSnapshot = AcceptJob(now, OrderHistoryRecord(
                id = java.util.UUID.randomUUID().mostSignificantBits and Long.MAX_VALUE,
                timestampMs = System.currentTimeMillis(), merchant = parsed.merchantName.ifBlank { "Oferta DoorDash" },
                address = "", payout = metrics.payout, miles = metrics.miles, minutes = metrics.minutes,
                accepted = true, reason = "", stopsCount = parsed.reportedStopsCount ?: 1,
                isShopAndDeliver = parsed.isShopAndDeliver),
                parsed.merchantName, parsed.fingerprint,
                RealActionEvidence.singleVisitVerified(parsed.reportedStopsCount, manualMetrics.ordersCount, manualStack))
        }
    }

    fun tick(root: AccessibilityNodeInfo, preview: RealDeliveryPreview, ime: Boolean,
             nodes: List<AccessibilityNodeInfo>, report: RealScreenProbe, observedOffer: RealScopedOffer?): Result {
        if (!report.completeTree || nodes.isEmpty()) return Result(busy = true, offer = "Árbol incompleto", message = "Árbol incompleto")
        val lines = texts(nodes)
        val now = SystemClock.elapsedRealtime()
        if (!active()) { interrupt(); return Result() }
        if (report.stage != "OFFER" && com.dashpilotauto.app.util.DashPilotVoiceCopilot.isSpeaking)
            return Result(busy = true, message = "Esperando fin de voz")
        handleChat(root, nodes, lines, report, now)?.let { return it }
        handleReject(root, nodes, lines, report, now)?.let { return it }
        if (RealRejectConfirmation.dialog(lines)) {
            return Result(busy = true, offer = "Confirmación manual: sin rechazo activo")
        }
        if (report.stage == "OFFER" && report.completeTree && !report.ambiguous && !ime && report.chat.inputCount == 0) {
            val scoped = observedOffer ?: scopedOffer(nodes)
            val metricProbe = scoped.probe
            val result = offer(root, nodes, lines, scoped, now)
            // A brief missing-field frame does not authorize action. Preserve the
            // gate only until its existing 5s continuity limit, and require the
            // same full fingerprint and fresh controls before any click.
            val partial = metricProbe.metrics == null && !metricProbe.contradictory &&
                result.offer == "Oferta incompleta: sin acción"
            if (result.offer != "Oferta verificada: esperando retraso" && !partial) offerGate.interrupt()
            if (result.offer !in setOf("Oferta verificada: esperando retraso", "Oferta verificada: esperando voz", "Voz no confirmada: decisión manual") && !partial)
                decisionSequence.reset()
            return result.copy(metricProbe = metricProbe, metricScope = scoped.source)
        }
        offerGate.interrupt()
        if (report.stage != "UNKNOWN" || !decisionSequence.retainAcrossGap(now)) decisionSequence.reset()
        if (!allowMessages()) return Result(message = "Mensajería real desactivada")
        var stage = preview.candidate ?: return Result()
        if (preview.identity != "IDENTIFIED" || report.chat.state != SmartChatState.ENTRY_CANDIDATE ||
            report.ambiguous || ime) return Result(message = "Etapa sin identidad o chat verificados")
        val identity = identityFor(lines, report.stage, now)
        if (identity.orderKey.isNullOrBlank() || identity.recipientKey.isNullOrBlank() ||
            identity.orderKey.startsWith("session:")) return Result(message = "Pedido/destinatario sin visita o ID verificado")
        val pickupKey = "${identity.orderKey}|${identity.recipientKey}|PICKUP"
        if (stage == AutoMessageProStage.PICKUP && report.stage == "DELIVERY_CONTEXT" &&
            (preview.routeReady || report.directions in 1..2) && RealOperationSettings.state.value.routeAllowed &&
            (pickupKey in visibleMessages ||
                RealOperationSettings.hasVisibleMessage(context, pickupKey, System.currentTimeMillis()) ||
                (!AutoMessageProSettings.read(context, AutoMessageProStage.PICKUP).enabled &&
                    !classicStageEnabled(AutoMessageProStage.PICKUP))) &&
            AutoMessageProSettings.read(context, AutoMessageProStage.ROUTE).enabled) {
            stage = AutoMessageProStage.ROUTE
            val since = routeMessageSince.getOrPut(pickupKey) { now }
            if (routeMessageSince.size > 1024) routeMessageSince.clear()
            if (now - since < AutoMessageProSettings.read(context, stage).delaySeconds * 1000L)
                return Result(busy = true, message = "Retraso de mensaje en camino")
        } else if (!preview.delayReady && preview.ruleEnabled) {
            return Result(busy = true, message = "Retraso de mensaje pendiente")
        }
        if (stage == AutoMessageProStage.ACCESS && lines.map { norm(it) }.none {
            it in setOf("falta codigo de acceso", "codigo de acceso no proporcionado", "access code missing", "no access code provided")
        }) return Result(message = "No consta que falte el código de acceso")
        val message = body(stage, identity) ?: return Result(message = "Plantilla o regla no válida")
        val key = "${identity.orderKey}|${identity.recipientKey}|${stage.name}"
        if (key in visibleMessages ||
            RealOperationSettings.hasVisibleMessage(context, key, System.currentTimeMillis()) ||
            RealOperationSettings.hasMessageReservation(context, key, System.currentTimeMillis()))
            return Result(message = "Etapa ya enviada o reservada; no repetir")
        if (!opening.canOpen(key, now)) return Result(message = "Chat: espera de recuperación o límite de intentos")
        val entry = chatTargets(nodes, false).filter { it.isEnabled }.singleOrNull()
        if (entry == null) return Result(message = "Botón de chat no verificado")
        if (!click(root, entry, ::allowMessages, reserve = { opening.recordOpen(key, now) }) { fresh ->
            val freshLines = texts(fresh)
            val f = probe(fresh, false)
            f.stage == report.stage && !f.ambiguous && f.chat.state == SmartChatState.ENTRY_CANDIDATE &&
                RealActionEvidence.sameIdentity(identity, identityFor(freshLines, f.stage, now)) &&
                chatTargets(fresh, false).filter { it.isEnabled }.singleOrNull() == entry
        }) {
            RealDiagnosticJournal.record(context, "REAL_CHAT_OPEN_NOT_ACCEPTED stage=${stage.name}")
            return Result(message = "Chat no abierto; recuperación limitada con identidad verificada")
        }
        job = ChatJob(identity, stage, message, now, key)
        AutoclickVisualAndRouteGuard.publishStep(AutomationLiveStep.SENDING_STAGE_MESSAGE, "Chat: ${stage.label}")
        return Result(busy = true, message = "Chat solicitado: ${stage.label}")
    }
}
