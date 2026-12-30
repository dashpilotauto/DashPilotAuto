package com.dashpilotauto.app.service

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

enum class AutomationLiveStep(val label: String) {
    IDLE("En espera"),
    READING_ORDER("Leyendo orden..."),
    ACCEPTING_ORDER("Aceptando orden..."),
    REJECTING_ORDER("Rechazando orden..."),
    STARTING_STORE_ROUTE("Iniciando indicaciones a tienda..."),
    STARTING_CUSTOMER_ROUTE("Iniciando indicaciones a cliente..."),
    SENDING_STAGE_MESSAGE("Enviando mensaje de etapa..."),
    PAUSED_BY_HUMAN_TOUCH("Pausa breve por toque manual...")
}

data class AutomationGuardConfig(
    val humanTouchPauseMs: Long = 3500L,
    val showTapPulseEnabled: Boolean = true
)

object AutoclickVisualAndRouteGuard {
    private const val PREFS = "dp_automation_guard_v1"
    private const val KEY_PAUSE_MS = "human_touch_pause_ms"
    private const val KEY_TAP_PULSE = "show_tap_pulse_enabled"

    private val startedRouteKeys = linkedSetOf<String>()
    private val sentMessageKeys = linkedSetOf<String>()

    @Volatile
    private var lastHumanTouchElapsedMs: Long = 0L

    private val _config = MutableStateFlow(AutomationGuardConfig())
    val config: StateFlow<AutomationGuardConfig> = _config.asStateFlow()

    private val _liveStep = MutableStateFlow(AutomationLiveStep.IDLE)
    val liveStep: StateFlow<AutomationLiveStep> = _liveStep.asStateFlow()

    private val _liveDetail = MutableStateFlow("")
    val liveDetail: StateFlow<String> = _liveDetail.asStateFlow()

    fun init(context: Context) {
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val pauseMs = p.getLong(KEY_PAUSE_MS, 3500L).coerceIn(1000L, 10000L)
        val pulse = p.getBoolean(KEY_TAP_PULSE, true)
        _config.value = AutomationGuardConfig(pauseMs, pulse)
    }

    fun setHumanTouchPauseMs(context: Context, pauseMs: Long) {
        val clamped = pauseMs.coerceIn(1000L, 10000L)
        _config.value = _config.value.copy(humanTouchPauseMs = clamped)
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putLong(KEY_PAUSE_MS, clamped).apply()
    }

    fun setShowTapPulseEnabled(context: Context, enabled: Boolean) {
        _config.value = _config.value.copy(showTapPulseEnabled = enabled)
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_TAP_PULSE, enabled).apply()
    }

    fun publishStep(step: AutomationLiveStep, detail: String = "") {
        _liveStep.value = step
        _liveDetail.value = detail
    }

    fun registerHumanTouch(nowElapsedMs: Long = SystemClock.elapsedRealtime()) {
        lastHumanTouchElapsedMs = nowElapsedMs
        _liveStep.value = AutomationLiveStep.PAUSED_BY_HUMAN_TOUCH
        val sec = String.format(Locale.US, "%.1f", _config.value.humanTouchPauseMs / 1000.0)
        _liveDetail.value = "Pausa por toque manual (${sec}s)..."
    }

    fun isPausedByHumanTouch(nowElapsedMs: Long = SystemClock.elapsedRealtime()): Boolean {
        val cooldown = _config.value.humanTouchPauseMs.coerceIn(1000L, 10000L)
        val elapsed = nowElapsedMs - lastHumanTouchElapsedMs
        return lastHumanTouchElapsedMs > 0L && elapsed in 0L until cooldown
    }

    fun remainingHumanPauseMs(nowElapsedMs: Long = SystemClock.elapsedRealtime()): Long {
        if (!isPausedByHumanTouch(nowElapsedMs)) return 0L
        val cooldown = _config.value.humanTouchPauseMs.coerceIn(1000L, 10000L)
        return (cooldown - (nowElapsedMs - lastHumanTouchElapsedMs)).coerceAtLeast(0L)
    }

    fun isDoorDashNavigationActive(screenLines: List<String>): Boolean {
        val joined = screenLines.joinToString(" ").lowercase(Locale.ROOT)
        val hasExit = joined.contains("salir") || joined.contains("exit")
        val hasSpeedOrNav = joined.contains("mph") || joined.contains("km/h") || joined.contains("hacia ") || joined.contains("gira ")
        return hasExit && hasSpeedOrNav
    }

    fun routeKey(orderKey: String, leg: String, stopLabel: String): String =
        "${orderKey.trim().lowercase(Locale.ROOT)}|${leg.trim().lowercase(Locale.ROOT)}|${stopLabel.trim().lowercase(Locale.ROOT)}"

    fun markRouteStarted(orderKey: String, leg: String, stopLabel: String) {
        val k = routeKey(orderKey, leg, stopLabel)
        synchronized(startedRouteKeys) {
            startedRouteKeys.add(k)
            if (startedRouteKeys.size > 80) startedRouteKeys.remove(startedRouteKeys.first())
        }
    }

    fun hasRouteAlreadyStarted(orderKey: String, leg: String, stopLabel: String): Boolean {
        val k = routeKey(orderKey, leg, stopLabel)
        synchronized(startedRouteKeys) { return startedRouteKeys.contains(k) }
    }

    fun markStageMessageSent(orderKey: String, stage: String): Boolean {
        val k = "${orderKey.trim().lowercase(Locale.ROOT)}|${stage.trim().lowercase(Locale.ROOT)}"
        synchronized(sentMessageKeys) {
            if (sentMessageKeys.size > 120) sentMessageKeys.remove(sentMessageKeys.first())
            return sentMessageKeys.add(k)
        }
    }

    fun clearSessionGuards() {
        synchronized(startedRouteKeys) { startedRouteKeys.clear() }
        synchronized(sentMessageKeys) { sentMessageKeys.clear() }
        _liveStep.value = AutomationLiveStep.IDLE
        _liveDetail.value = ""
    }

    fun resetForTests() {
        lastHumanTouchElapsedMs = 0L
        _config.value = AutomationGuardConfig()
        clearSessionGuards()
    }

    fun showTapIndicator(context: Context, x: Float, y: Float, colorHex: Int = Color.parseColor("#22C55E")) {
        if (!_config.value.showTapPulseEnabled) return
        val mainHandler = runCatching { Handler(Looper.getMainLooper()) }.getOrNull() ?: return
        mainHandler.post {
            runCatching {
                val wm = context.applicationContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return@post
                val sizePx = (56 * context.resources.displayMetrics.density).toInt().coerceAtLeast(48)
                val view = object : View(context.applicationContext) {
                    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = colorHex
                        style = Paint.Style.STROKE
                        strokeWidth = 6f
                    }
                    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = colorHex
                        alpha = 170
                        style = Paint.Style.FILL
                    }
                    override fun onDraw(canvas: Canvas) {
                        val cx = width / 2f
                        val cy = height / 2f
                        canvas.drawCircle(cx, cy, width * 0.42f, ringPaint)
                        canvas.drawCircle(cx, cy, width * 0.16f, dotPaint)
                    }
                }
                val params = WindowManager.LayoutParams(
                    sizePx,
                    sizePx,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.START
                    this.x = (x - sizePx / 2f).toInt()
                    this.y = (y - sizePx / 2f).toInt()
                }
                wm.addView(view, params)
                mainHandler.postDelayed({ runCatching { wm.removeView(view) } }, 550L)
            }
        }
    }
}
