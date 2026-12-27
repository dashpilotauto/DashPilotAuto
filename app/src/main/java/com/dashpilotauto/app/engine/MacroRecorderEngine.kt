package com.dashpilotauto.app.engine

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper

/**
 * Motor de macros, keep-alive y auto-scroll en listas:
 * - Graba secuencias de toques con timestamps relativos.
 * - Reproduce macros aplicando HumanTouchEngine.
 * - Ejecuta keep-alive y auto-scroll periódico seguro.
 */
object MacroRecorderEngine {

    data class MacroStep(
        val x: Float,
        val y: Float,
        val delayFromPreviousMs: Long
    )

    private val handler = Handler(Looper.getMainLooper())
    private val recordedSteps = mutableListOf<MacroStep>()
    private var isRecording = false
    private var lastRecordAtMs = 0L
    private var keepAliveRunnable: Runnable? = null

    fun startRecording() {
        recordedSteps.clear()
        isRecording = true
        lastRecordAtMs = System.currentTimeMillis()
    }

    fun recordTap(x: Float, y: Float) {
        if (!isRecording) return
        val now = System.currentTimeMillis()
        val delta = (now - lastRecordAtMs).coerceIn(120L, 15_000L)
        recordedSteps.add(MacroStep(x, y, delta))
        lastRecordAtMs = now
    }

    fun stopRecording(): List<MacroStep> {
        isRecording = false
        return recordedSteps.toList()
    }

    fun getRecordedSteps(): List<MacroStep> = recordedSteps.toList()

    fun playMacro(
        service: AccessibilityService,
        steps: List<MacroStep> = recordedSteps.toList(),
        profile: HumanTouchEngine.HumanProfile = HumanTouchEngine.HumanProfile(),
        onFinished: (() -> Unit)? = null
    ) {
        if (steps.isEmpty()) {
            onFinished?.invoke()
            return
        }
        var cumulativeDelay = 0L
        steps.forEachIndexed { idx, step ->
            cumulativeDelay += step.delayFromPreviousMs + HumanTouchEngine.nextHumanDelayMs(profile)
            handler.postDelayed({
                HumanTouchEngine.tapPointHuman(service, step.x, step.y, profile)
                if (idx == steps.lastIndex) onFinished?.invoke()
            }, cumulativeDelay)
        }
    }

    fun startKeepAlive(
        service: AccessibilityService,
        intervalMs: Long = 90_000L,
        tapX: Float = 540f,
        tapY: Float = 220f
    ) {
        stopKeepAlive()
        val task = object : Runnable {
            override fun run() {
                HumanTouchEngine.tapPointHuman(service, tapX, tapY)
                handler.postDelayed(this, intervalMs.coerceAtLeast(30_000L))
            }
        }
        keepAliveRunnable = task
        handler.postDelayed(task, intervalMs.coerceAtLeast(30_000L))
    }

    fun stopKeepAlive() {
        keepAliveRunnable?.let { handler.removeCallbacks(it) }
        keepAliveRunnable = null
    }

    fun autoScrollListDown(
        service: AccessibilityService,
        screenWidth: Int,
        screenHeight: Int,
        onDone: ((Boolean) -> Unit)? = null
    ): Boolean {
        val x = screenWidth * 0.5f
        val fromY = screenHeight * 0.72f
        val toY = screenHeight * 0.28f
        return HumanTouchEngine.swipeHuman(service, x, fromY, x, toY, onDone = onDone)
    }
}
