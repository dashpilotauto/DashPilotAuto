package com.dashpilotauto.app.engine

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityNodeInfo
import com.dashpilotauto.app.service.AutoclickVisualAndRouteGuard

/**
 * Motor de auto-cierre de pop-ups molestos (encuestas, promociones,
 * avisos de pausa o banners que bloquean la vista de ofertas).
 * Nunca cierra pantallas activas de retiro, cámara, verificación, entrega, oferta o chat.
 */
object PopupDismissEngine {

    private val dismissLabels = setOf(
        "not now",
        "no thanks",
        "dismiss",
        "got it",
        "continue dashing",
        "resume dash",
        "ahora no",
        "no gracias",
        "entendido",
        "omitir",
        "reanudar",
        "descartar"
    )

    private val protectedScreenMarkers = listOf(
        "pasos para el retiro",
        "pickup steps",
        "tomar foto del recibo",
        "take receipt photo",
        "sin recibo",
        "escanear recibo",
        "scan receipt",
        "verificar articulos",
        "verify items",
        "confirmar para llevar",
        "confirm pickup",
        "comenzar retiro",
        "start pickup",
        "dejarla en la puerta",
        "dejalo en la puerta",
        "leave at door",
        "verificar que sea la orden correcta",
        "toma una foto",
        "tomar foto",
        "take photo",
        "volver a tomar",
        "cargando tu foto",
        "completar entrega",
        "complete delivery",
        "orden para",
        "order for",
        "recoger desde",
        "pick up from",
        "entregar a",
        "entrega para",
        "deliver to",
        "escribir mensaje al cliente",
        "escribe un mensaje al cliente",
        "aceptar",
        "rechazar",
        "decline"
    )

    private var lastDismissAtMs = 0L

    fun isProtectedWorkflowScreen(texts: List<String>): Boolean {
        if (texts.isEmpty()) return false
        val normalizedLines = texts
            .flatMap { it.lines() }
            .map { RouteLaunchProEngine.normalize(it) }
            .filter { it.isNotBlank() }
        return normalizedLines.any { line ->
            protectedScreenMarkers.any { marker ->
                line == marker || line.contains(marker)
            }
        }
    }

    private fun collectVisibleTexts(root: AccessibilityNodeInfo): List<String> {
        val result = ArrayList<String>(64)
        val queue = java.util.ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var scanned = 0
        while (queue.isNotEmpty() && scanned < 300) {
            val node = queue.removeFirst()
            scanned++
            runCatching {
                node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { result.add(it) }
                node.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { result.add(it) }
                for (i in 0 until node.childCount) node.getChild(i)?.let { queue.add(it) }
            }
        }
        return result
    }

    fun tryDismissKnownPopup(
        service: AccessibilityService,
        root: AccessibilityNodeInfo?,
        cooldownMs: Long = 2_500L
    ): Boolean {
        if (root == null) return false
        if (AutoclickVisualAndRouteGuard.isPausedByHumanTouch()) return false
        val now = System.currentTimeMillis()
        if (now - lastDismissAtMs < cooldownMs) return false

        val visibleTexts = collectVisibleTexts(root)
        if (isProtectedWorkflowScreen(visibleTexts)) return false

        val target = findDismissNode(root) ?: return false
        lastDismissAtMs = now
        return HumanTouchEngine.tapNodeHuman(service, target)
    }

    private fun findDismissNode(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        val text = RouteLaunchProEngine.normalize(node.text?.toString().orEmpty())
        val desc = RouteLaunchProEngine.normalize(node.contentDescription?.toString().orEmpty())
        val matches = (text.isNotEmpty() && text in dismissLabels) ||
            (desc.isNotEmpty() && desc in dismissLabels)
        if (matches && (node.isClickable || node.parent?.isClickable == true)) {
            return if (node.isClickable) node else node.parent
        }
        for (i in 0 until node.childCount) {
            val found = findDismissNode(node.getChild(i))
            if (found != null) return found
        }
        return null
    }
}
