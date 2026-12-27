package com.dashpilotauto.app.engine

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo
import kotlin.math.max
import kotlin.random.Random

/**
 * Motor de firma humana para evitar detección de autoclick:
 * - Jitter aleatorio en píxeles (X/Y) dentro del área segura del botón.
 * - Jitter aleatorio en milisegundos (retraso previo y duración del toque).
 * - Micro-desplazamiento natural (drift) y gestos de scroll humano.
 */
object HumanTouchEngine {

    data class HumanProfile(
        val jitterPx: Int = 12,
        val minDelayMs: Long = 140L,
        val maxDelayMs: Long = 420L,
        val minPressMs: Long = 55L,
        val maxPressMs: Long = 135L,
        val microDriftPx: Int = 3
    )

    fun nextHumanDelayMs(profile: HumanProfile = HumanProfile()): Long {
        val lo = minOf(profile.minDelayMs, profile.maxDelayMs).coerceAtLeast(30L)
        val hi = maxOf(profile.minDelayMs, profile.maxDelayMs).coerceAtLeast(lo + 10L)
        return Random.nextLong(lo, hi + 1L)
    }

    fun tapNodeHuman(
        service: AccessibilityService,
        node: AccessibilityNodeInfo,
        profile: HumanProfile = HumanProfile(),
        onDone: ((Boolean) -> Unit)? = null
    ): Boolean {
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        if (bounds.isEmpty) {
            onDone?.invoke(false)
            return false
        }
        val safeMarginX = max(2, minOf(profile.jitterPx, bounds.width() / 4))
        val safeMarginY = max(2, minOf(profile.jitterPx, bounds.height() / 4))
        val cx = bounds.centerX() + Random.nextInt(-safeMarginX, safeMarginX + 1)
        val cy = bounds.centerY() + Random.nextInt(-safeMarginY, safeMarginY + 1)
        return tapPointHuman(service, cx.toFloat(), cy.toFloat(), profile, onDone)
    }

    fun tapPointHuman(
        service: AccessibilityService,
        x: Float,
        y: Float,
        profile: HumanProfile = HumanProfile(),
        onDone: ((Boolean) -> Unit)? = null
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            onDone?.invoke(false)
            return false
        }
        val startX = (x + Random.nextInt(-profile.jitterPx, profile.jitterPx + 1)).coerceAtLeast(1f)
        val startY = (y + Random.nextInt(-profile.jitterPx, profile.jitterPx + 1)).coerceAtLeast(1f)
        val endX = (startX + Random.nextInt(-profile.microDriftPx, profile.microDriftPx + 1)).coerceAtLeast(1f)
        val endY = (startY + Random.nextInt(-profile.microDriftPx, profile.microDriftPx + 1)).coerceAtLeast(1f)

        val pressMs = Random.nextLong(
            profile.minPressMs.coerceAtLeast(30L),
            profile.maxPressMs.coerceAtLeast(profile.minPressMs + 10L) + 1L
        )
        val path = Path().apply {
            moveTo(startX, startY)
            lineTo(endX, endY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, pressMs)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return service.dispatchGesture(
            gesture,
            object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    onDone?.invoke(true)
                }
                override fun onCancelled(gestureDescription: GestureDescription?) {
                    onDone?.invoke(false)
                }
            },
            null
        )
    }

    fun swipeHuman(
        service: AccessibilityService,
        fromX: Float,
        fromY: Float,
        toX: Float,
        toY: Float,
        durationMs: Long = Random.nextLong(260L, 460L),
        onDone: ((Boolean) -> Unit)? = null
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            onDone?.invoke(false)
            return false
        }
        val midX = ((fromX + toX) / 2f) + Random.nextInt(-18, 19)
        val midY = ((fromY + toY) / 2f) + Random.nextInt(-12, 13)
        val path = Path().apply {
            moveTo(fromX, fromY)
            quadTo(midX, midY, toX, toY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs.coerceAtLeast(120L))
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return service.dispatchGesture(
            gesture,
            object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) { onDone?.invoke(true) }
                override fun onCancelled(gestureDescription: GestureDescription?) { onDone?.invoke(false) }
            },
            null
        )
    }
}
