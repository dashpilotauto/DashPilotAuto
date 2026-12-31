package com.dashpilotauto.app.service

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference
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

enum class TapEffectStyle(val title: String) {
    RADAR_RING("Anillo Radar"),
    DOUBLE_WAVE("Onda Doble"),
    CROSSHAIR("Mira Táctica"),
    NEON_FLASH("Destello Neón"),
    SOLID_PULSE("Pulso Sólido")
}

enum class TapActionType(val defaultLabel: String) {
    ACCEPT("ACEPTAR"),
    REJECT("RECHAZAR"),
    ROUTE("INDICACIONES"),
    MESSAGE("MENSAJE"),
    GENERIC("AUTOCLICK")
}

enum class TapSoundPreset(val title: String) {
    NONE("Silencio"),
    TACTICAL_CLICK("Clic Táctico"),
    SOFT_BEEP("Bip Suave"),
    DOUBLE_CHIME("Doble Tono"),
    ARCADE_PING("Pulso Neón")
}

data class AutomationGuardConfig(
    val humanTouchPauseMs: Long = 3500L,
    val showTapPulseEnabled: Boolean = true,
    val effectStyle: TapEffectStyle = TapEffectStyle.RADAR_RING,
    val sizeDp: Int = 68,
    val durationMs: Long = 650L,
    val opacity: Float = 0.95f,
    val showActionLabel: Boolean = true,
    val showCoordinates: Boolean = false,
    val colorAcceptHex: Int = 0xFF22C55E.toInt(),
    val colorRejectHex: Int = 0xFFEF4444.toInt(),
    val colorRouteHex: Int = 0xFF38BDF8.toInt(),
    val colorMessageHex: Int = 0xFFA855F7.toInt(),
    val soundPreset: TapSoundPreset = TapSoundPreset.TACTICAL_CLICK,
    val soundVolume: Int = 80
)

object AutoclickVisualAndRouteGuard {
    private const val PREFS = "dp_automation_guard_v1"
    private const val KEY_PAUSE_MS = "human_touch_pause_ms"
    private const val KEY_TAP_PULSE = "show_tap_pulse_enabled"
    private const val KEY_STYLE = "tap_effect_style"
    private const val KEY_SIZE_DP = "tap_size_dp"
    private const val KEY_DURATION_MS = "tap_duration_ms"
    private const val KEY_OPACITY = "tap_opacity"
    private const val KEY_SHOW_LABEL = "tap_show_label"
    private const val KEY_SHOW_COORDS = "tap_show_coords"
    private const val KEY_COLOR_ACCEPT = "tap_color_accept"
    private const val KEY_COLOR_REJECT = "tap_color_reject"
    private const val KEY_COLOR_ROUTE = "tap_color_route"
    private const val KEY_COLOR_MSG = "tap_color_msg"
    private const val KEY_SOUND_PRESET = "tap_sound_preset"
    private const val KEY_SOUND_VOL = "tap_sound_vol"

    private val startedRouteKeys = linkedSetOf<String>()
    private val sentMessageKeys = linkedSetOf<String>()
    private val customerNavigatedKeys = linkedSetOf<String>()

    @Volatile
    private var accessibilityServiceRef: WeakReference<AccessibilityService>? = null

    @Volatile
    private var lastHumanTouchElapsedMs: Long = 0L

    private val _config = MutableStateFlow(AutomationGuardConfig())
    val config: StateFlow<AutomationGuardConfig> = _config.asStateFlow()

    private val _liveStep = MutableStateFlow(AutomationLiveStep.IDLE)
    val liveStep: StateFlow<AutomationLiveStep> = _liveStep.asStateFlow()

    private val _liveDetail = MutableStateFlow("")
    val liveDetail: StateFlow<String> = _liveDetail.asStateFlow()

    private val _lastEffectStatus = MutableStateFlow("Sin pulsaciones aún")
    val lastEffectStatus: StateFlow<String> = _lastEffectStatus.asStateFlow()

    private val _effectCount = MutableStateFlow(0)
    val effectCount: StateFlow<Int> = _effectCount.asStateFlow()

    fun attachAccessibilityService(service: AccessibilityService?) {
        accessibilityServiceRef = service?.let { WeakReference(it) }
    }

    fun isAccessibilityAttached(): Boolean = accessibilityServiceRef?.get() != null

    fun init(context: Context) {
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val style = runCatching { TapEffectStyle.valueOf(p.getString(KEY_STYLE, TapEffectStyle.RADAR_RING.name)!!) }
            .getOrDefault(TapEffectStyle.RADAR_RING)
        val sound = runCatching { TapSoundPreset.valueOf(p.getString(KEY_SOUND_PRESET, TapSoundPreset.TACTICAL_CLICK.name)!!) }
            .getOrDefault(TapSoundPreset.TACTICAL_CLICK)
        _config.value = AutomationGuardConfig(
            humanTouchPauseMs = p.getLong(KEY_PAUSE_MS, 3500L).coerceIn(1000L, 10000L),
            showTapPulseEnabled = p.getBoolean(KEY_TAP_PULSE, true),
            effectStyle = style,
            sizeDp = p.getInt(KEY_SIZE_DP, 68).coerceIn(40, 110),
            durationMs = p.getLong(KEY_DURATION_MS, 650L).coerceIn(250L, 1400L),
            opacity = p.getFloat(KEY_OPACITY, 0.95f).coerceIn(0.3f, 1.0f),
            showActionLabel = p.getBoolean(KEY_SHOW_LABEL, true),
            showCoordinates = p.getBoolean(KEY_SHOW_COORDS, false),
            colorAcceptHex = p.getInt(KEY_COLOR_ACCEPT, 0xFF22C55E.toInt()),
            colorRejectHex = p.getInt(KEY_COLOR_REJECT, 0xFFEF4444.toInt()),
            colorRouteHex = p.getInt(KEY_COLOR_ROUTE, 0xFF38BDF8.toInt()),
            colorMessageHex = p.getInt(KEY_COLOR_MSG, 0xFFA855F7.toInt()),
            soundPreset = sound,
            soundVolume = p.getInt(KEY_SOUND_VOL, 80).coerceIn(10, 100)
        )
    }

    fun updateConfig(context: Context, transform: (AutomationGuardConfig) -> AutomationGuardConfig) {
        val next = transform(_config.value)
        val sanitized = next.copy(
            humanTouchPauseMs = next.humanTouchPauseMs.coerceIn(1000L, 10000L),
            sizeDp = next.sizeDp.coerceIn(40, 110),
            durationMs = next.durationMs.coerceIn(250L, 1400L),
            opacity = next.opacity.coerceIn(0.3f, 1.0f),
            soundVolume = next.soundVolume.coerceIn(10, 100)
        )
        _config.value = sanitized
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong(KEY_PAUSE_MS, sanitized.humanTouchPauseMs)
            .putBoolean(KEY_TAP_PULSE, sanitized.showTapPulseEnabled)
            .putString(KEY_STYLE, sanitized.effectStyle.name)
            .putInt(KEY_SIZE_DP, sanitized.sizeDp)
            .putLong(KEY_DURATION_MS, sanitized.durationMs)
            .putFloat(KEY_OPACITY, sanitized.opacity)
            .putBoolean(KEY_SHOW_LABEL, sanitized.showActionLabel)
            .putBoolean(KEY_SHOW_COORDS, sanitized.showCoordinates)
            .putInt(KEY_COLOR_ACCEPT, sanitized.colorAcceptHex)
            .putInt(KEY_COLOR_REJECT, sanitized.colorRejectHex)
            .putInt(KEY_COLOR_ROUTE, sanitized.colorRouteHex)
            .putInt(KEY_COLOR_MSG, sanitized.colorMessageHex)
            .putString(KEY_SOUND_PRESET, sanitized.soundPreset.name)
            .putInt(KEY_SOUND_VOL, sanitized.soundVolume)
            .apply()
    }

    fun setHumanTouchPauseMs(context: Context, pauseMs: Long) =
        updateConfig(context) { it.copy(humanTouchPauseMs = pauseMs) }

    fun setShowTapPulseEnabled(context: Context, enabled: Boolean) =
        updateConfig(context) { it.copy(showTapPulseEnabled = enabled) }

    fun publishStep(step: AutomationLiveStep, detail: String = "") {
        _liveStep.value = step
        _liveDetail.value = detail
    }

    @Volatile private var lastAutomaticClickMs = -1L
    fun markAutomaticClick(now: Long = SystemClock.elapsedRealtime()) { lastAutomaticClickMs = now }
    fun recentAutomaticClick(now: Long = SystemClock.elapsedRealtime()): Boolean =
        lastAutomaticClickMs >= 0L && now - lastAutomaticClickMs in 0L..650L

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
        val hasSpeedOrNav = joined.contains("mph") || joined.contains("km/h") ||
            joined.contains("hacia ") || joined.contains("gira ") || joined.contains("turn ")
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


    fun markCustomerNavigated(recipientKey: String) {
        val k = recipientKey.trim().lowercase(Locale.ROOT)
        if (k.isBlank()) return
        synchronized(customerNavigatedKeys) {
            customerNavigatedKeys.add(k)
            if (customerNavigatedKeys.size > 80) customerNavigatedKeys.remove(customerNavigatedKeys.first())
        }
    }

    fun hasCustomerNavigated(recipientKey: String): Boolean {
        val k = recipientKey.trim().lowercase(Locale.ROOT)
        if (k.isBlank()) return false
        synchronized(customerNavigatedKeys) { return customerNavigatedKeys.contains(k) }
    }

    fun hasStageMessageBeenSent(orderKey: String, stage: String): Boolean {
        val k = "${orderKey.trim().lowercase(Locale.ROOT)}|${stage.trim().lowercase(Locale.ROOT)}"
        synchronized(sentMessageKeys) { return sentMessageKeys.contains(k) }
    }

    fun clearSessionGuards() {
        synchronized(startedRouteKeys) { startedRouteKeys.clear() }
        synchronized(sentMessageKeys) { sentMessageKeys.clear() }
        synchronized(customerNavigatedKeys) { customerNavigatedKeys.clear() }
        _liveStep.value = AutomationLiveStep.IDLE
        _liveDetail.value = ""
    }

    fun resetForTests() {
        lastHumanTouchElapsedMs = 0L
        accessibilityServiceRef = null
        _config.value = AutomationGuardConfig()
        _lastEffectStatus.value = "Sin pulsaciones aún"
        _effectCount.value = 0
        clearSessionGuards()
    }

    fun resolveColorFor(action: TapActionType, cfg: AutomationGuardConfig = _config.value): Int = when (action) {
        TapActionType.ACCEPT -> cfg.colorAcceptHex
        TapActionType.REJECT -> cfg.colorRejectHex
        TapActionType.ROUTE -> cfg.colorRouteHex
        TapActionType.MESSAGE -> cfg.colorMessageHex
        TapActionType.GENERIC -> cfg.colorAcceptHex
    }

    private fun playTapSound(action: TapActionType, cfg: AutomationGuardConfig, mainHandler: Handler) {
        if (cfg.soundPreset == TapSoundPreset.NONE) return
        val vol = (cfg.soundVolume.coerceIn(10, 100) / 100f).coerceIn(0.1f, 1.0f)
        val preset = cfg.soundPreset
        Thread {
            runCatching {
                val sampleRate = 22050
                val segments: List<Pair<Double, Int>> = when (preset) {
                    TapSoundPreset.TACTICAL_CLICK -> when (action) {
                        TapActionType.ACCEPT -> listOf(880.0 to 70, 1320.0 to 90)
                        TapActionType.REJECT -> listOf(420.0 to 80, 280.0 to 100)
                        TapActionType.ROUTE -> listOf(660.0 to 75, 990.0 to 95)
                        TapActionType.MESSAGE -> listOf(784.0 to 65, 1046.0 to 85)
                        TapActionType.GENERIC -> listOf(920.0 to 85)
                    }
                    TapSoundPreset.SOFT_BEEP -> listOf(
                        when (action) {
                            TapActionType.REJECT -> 480.0
                            TapActionType.ROUTE -> 740.0
                            else -> 840.0
                        } to 130
                    )
                    TapSoundPreset.DOUBLE_CHIME -> listOf(784.0 to 75, 0.0 to 30, 1175.0 to 110)
                    TapSoundPreset.ARCADE_PING -> listOf(620.0 to 50, 980.0 to 50, 1480.0 to 80)
                    TapSoundPreset.NONE -> emptyList()
                }
                if (segments.isEmpty()) return@runCatching
                val totalSamples = segments.sumOf { (sampleRate * it.second) / 1000 }
                val pcm = ShortArray(totalSamples)
                var offset = 0
                for ((freq, durMs) in segments) {
                    val count = (sampleRate * durMs) / 1000
                    val fade = (count / 8).coerceAtLeast(1)
                    for (i in 0 until count) {
                        val env = when {
                            i < fade -> i.toFloat() / fade
                            i > count - fade -> (count - i).toFloat() / fade
                            else -> 1f
                        }
                        val v = if (freq <= 0.0) 0.0
                        else kotlin.math.sin(2.0 * kotlin.math.PI * freq * i / sampleRate)
                        pcm[offset + i] = (v * Short.MAX_VALUE * 0.85 * vol * env).toInt().toShort()
                    }
                    offset += count
                }
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val fmt = AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
                val track = AudioTrack.Builder()
                    .setAudioAttributes(attrs)
                    .setAudioFormat(fmt)
                    .setBufferSizeInBytes(pcm.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(pcm, 0, pcm.size)
                track.play()
                Thread.sleep((segments.sumOf { it.second } + 180).toLong())
                runCatching { track.stop() }
                runCatching { track.release() }
            }.onFailure {
                mainHandler.post {
                    runCatching {
                        val tg = ToneGenerator(AudioManager.STREAM_MUSIC, cfg.soundVolume.coerceIn(10, 100))
                        tg.startTone(ToneGenerator.TONE_PROP_ACK, 160)
                        mainHandler.postDelayed({ runCatching { tg.release() } }, 450L)
                    }
                }
            }
        }.apply { isDaemon = true; start() }
    }

    fun showTapIndicator(context: Context, x: Float, y: Float, colorHex: Int) {
        showTapIndicator(context, x, y, TapActionType.GENERIC, "", colorHex)
    }

    fun showTapIndicator(
        context: Context,
        x: Float,
        y: Float,
        action: TapActionType = TapActionType.GENERIC,
        customLabel: String = "",
        overrideColorHex: Int? = null
    ) {
        val cfg = _config.value
        if (!cfg.showTapPulseEnabled) {
            _lastEffectStatus.value = "Desactivado por usuario"
            return
        }
        val mainHandler = runCatching { Handler(Looper.getMainLooper()) }.getOrNull() ?: return
        val colorHex = overrideColorHex ?: resolveColorFor(action, cfg)
        val labelText = buildString {
            if (cfg.showActionLabel) append(customLabel.ifBlank { action.defaultLabel })
            if (cfg.showCoordinates) {
                if (isNotEmpty()) append(" ")
                append("(${x.toInt()},${y.toInt()})")
            }
        }

        mainHandler.post {
            playTapSound(action, cfg, mainHandler)

            val a11yService = accessibilityServiceRef?.get()
            val canOverlay = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)
            val hostContext: Context
            val windowType: Int
            when {
                a11yService != null -> {
                    hostContext = a11yService
                    windowType = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
                }
                canOverlay -> {
                    hostContext = context
                    windowType = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                }
                else -> {
                    _lastEffectStatus.value = "Falta permiso 'Mostrar sobre otras apps' o Accesibilidad"
                    runCatching {
                        Toast.makeText(context, "Activa Accesibilidad o permiso de superposición para ver los efectos", Toast.LENGTH_SHORT).show()
                    }
                    return@post
                }
            }

            val attachResult = runCatching {
                val wm = hostContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
                val density = hostContext.resources.displayMetrics.density
                val basePx = (cfg.sizeDp * density).toInt().coerceAtLeast(48)
                val extraW = if (labelText.isNotEmpty()) (110 * density).toInt() else 0
                val extraH = if (labelText.isNotEmpty()) (34 * density).toInt() else 0
                val widthPx = basePx + extraW
                val heightPx = basePx + extraH

                val view = object : View(hostContext) {
                    var progress: Float = 0f
                    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = colorHex
                        style = Paint.Style.STROKE
                        strokeWidth = 4f * density
                    }
                    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = colorHex
                        style = Paint.Style.FILL
                    }
                    private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.argb(225, 15, 23, 42)
                        style = Paint.Style.FILL
                    }
                    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.WHITE
                        textSize = 11.5f * density
                        isFakeBoldText = true
                        textAlign = Paint.Align.CENTER
                    }

                    override fun onDraw(canvas: Canvas) {
                        val fade = (1f - progress * 0.80f).coerceIn(0f, 1f) * cfg.opacity
                        val alphaInt = (fade * 255).toInt().coerceIn(0, 255)
                        val cx = width / 2f
                        val cy = height - basePx / 2f
                        val maxR = basePx * 0.46f

                        ringPaint.alpha = alphaInt
                        fillPaint.alpha = (alphaInt * 0.50f).toInt()

                        when (cfg.effectStyle) {
                            TapEffectStyle.RADAR_RING -> {
                                val r = maxR * (0.28f + 0.72f * progress)
                                canvas.drawCircle(cx, cy, r, ringPaint)
                                canvas.drawCircle(cx, cy, maxR * 0.20f, fillPaint)
                            }
                            TapEffectStyle.DOUBLE_WAVE -> {
                                val r1 = maxR * (0.22f + 0.78f * progress)
                                val r2 = maxR * (0.10f + 0.55f * progress)
                                canvas.drawCircle(cx, cy, r1, ringPaint)
                                ringPaint.alpha = (alphaInt * 0.65f).toInt()
                                canvas.drawCircle(cx, cy, r2, ringPaint)
                                canvas.drawCircle(cx, cy, maxR * 0.16f, fillPaint)
                            }
                            TapEffectStyle.CROSSHAIR -> {
                                val r = maxR * (0.35f + 0.50f * progress)
                                canvas.drawCircle(cx, cy, r, ringPaint)
                                canvas.drawLine(cx - r * 1.15f, cy, cx + r * 1.15f, cy, ringPaint)
                                canvas.drawLine(cx, cy - r * 1.15f, cx, cy + r * 1.15f, ringPaint)
                            }
                            TapEffectStyle.NEON_FLASH -> {
                                fillPaint.alpha = (alphaInt * 0.68f).toInt()
                                canvas.drawCircle(cx, cy, maxR * (0.45f + 0.45f * progress), fillPaint)
                                canvas.drawCircle(cx, cy, maxR * (0.55f + 0.45f * progress), ringPaint)
                            }
                            TapEffectStyle.SOLID_PULSE -> {
                                fillPaint.alpha = (alphaInt * 0.78f).toInt()
                                val r = maxR * (0.58f - 0.15f * progress)
                                canvas.drawCircle(cx, cy, r, fillPaint)
                            }
                        }

                        if (labelText.isNotEmpty()) {
                            val tw = textPaint.measureText(labelText) + 18f * density
                            val th = 22f * density
                            val top = 2f * density
                            pillPaint.alpha = (alphaInt * 0.94f).toInt()
                            textPaint.alpha = alphaInt
                            val rect = RectF(cx - tw / 2f, top, cx + tw / 2f, top + th)
                            canvas.drawRoundRect(rect, 10f * density, 10f * density, pillPaint)
                            canvas.drawText(labelText, cx, top + th * 0.72f, textPaint)
                        }
                    }
                }

                val params = WindowManager.LayoutParams(
                    widthPx,
                    heightPx,
                    windowType,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.START
                    this.x = (x - widthPx / 2f).toInt()
                    this.y = (y - (heightPx - basePx / 2f)).toInt()
                }
                wm.addView(view, params)

                // Bucle por uptimeMillis: funciona siempre incluso con "Reducir animaciones" en Samsung
                val startMs = SystemClock.uptimeMillis()
                val duration = cfg.durationMs.coerceAtLeast(250L)
                val ticker = object : Runnable {
                    override fun run() {
                        val elapsed = SystemClock.uptimeMillis() - startMs
                        val frac = (elapsed.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                        view.progress = frac
                        view.invalidate()
                        if (frac < 1f) {
                            mainHandler.postDelayed(this, 16L)
                        } else {
                            runCatching { wm.removeView(view) }
                        }
                    }
                }
                mainHandler.post(ticker)
                _effectCount.value = _effectCount.value + 1
                val modeTag = if (windowType == WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY) "A11Y" else "OVL"
                _lastEffectStatus.value = "OK ($modeTag) · ${labelText.ifBlank { action.defaultLabel }} (${x.toInt()},${y.toInt()})"
            }

            attachResult.onFailure { err ->
                _lastEffectStatus.value = "Error overlay: ${err.javaClass.simpleName}"
            }
        }
    }
}
