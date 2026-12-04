#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/5] Actualizando versión a v3.11.0..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}3110", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.11.0{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/5] Actualizando AppPrefs con deduplicación estricta de historial, tiempos de 'Indicaciones' y detección de apto..."
mkdir -p app/src/main/java/com/dashpilotauto/app/data
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt
package com.dashpilotauto.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

object AppPrefs {
    private const val PREFS = "dashpilot_prefs_v3110"

    private val _bubbleState = MutableStateFlow(BubbleLiveOfferState())
    val bubbleState: StateFlow<BubbleLiveOfferState> = _bubbleState.asStateFlow()

    private val _savedBubbleSnapshots = MutableStateFlow<List<BubbleLiveOfferState>>(emptyList())
    val savedBubbleSnapshots: StateFlow<List<BubbleLiveOfferState>> = _savedBubbleSnapshots.asStateFlow()

    private val _historyRecords = MutableStateFlow<List<OrderHistoryRecord>>(emptyList())
    val historyRecords: StateFlow<List<OrderHistoryRecord>> = _historyRecords.asStateFlow()

    private val _manualScanTrigger = MutableStateFlow(0L)
    val manualScanTrigger: StateFlow<Long> = _manualScanTrigger.asStateFlow()

    private val _bubbleTouchPassthrough = MutableStateFlow(false)
    val bubbleTouchPassthrough: StateFlow<Boolean> = _bubbleTouchPassthrough.asStateFlow()

    private val _bubbleEnabledFlow = MutableStateFlow(false)
    val bubbleEnabledFlow: StateFlow<Boolean> = _bubbleEnabledFlow.asStateFlow()

    private val _botPausedFlow = MutableStateFlow(false)
    val botPausedFlow: StateFlow<Boolean> = _botPausedFlow.asStateFlow()

    @Volatile private var lastAutoExpandedOfferKey: String = ""
    @Volatile private var manualCollapseOverride: Boolean = false

    fun init(context: Context) {
        _bubbleEnabledFlow.value = isBubbleEnabled(context)
        _botPausedFlow.value = isBotPaused(context)
        loadHistory(context)
        loadSavedBubbleSnapshots(context)
    }

    fun requestImmediateScan() {
        manualCollapseOverride = false
        lastAutoExpandedOfferKey = ""
        _manualScanTrigger.value = System.currentTimeMillis()
    }

    fun setBubbleTouchPassthrough(passthrough: Boolean) {
        _bubbleTouchPassthrough.value = passthrough
    }

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isBotPaused(c: Context) = prefs(c).getBoolean("bot_paused", false)
    fun setBotPaused(c: Context, paused: Boolean) {
        prefs(c).edit().putBoolean("bot_paused", paused).apply()
        _botPausedFlow.value = paused
    }

    fun isPauseWhenSearchingEnabled(c: Context) = prefs(c).getBoolean("pause_when_searching", true)
    fun setPauseWhenSearchingEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("pause_when_searching", v).apply()

    fun isBubbleEnabled(c: Context) = prefs(c).getBoolean("bubble_enabled", false)
    fun setBubbleEnabled(c: Context, v: Boolean) {
        prefs(c).edit().putBoolean("bubble_enabled", v).apply()
        _bubbleEnabledFlow.value = v
    }

    fun isAutoAcceptEnabled(c: Context) = prefs(c).getBoolean("auto_accept", false)
    fun setAutoAcceptEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("auto_accept", v).apply()

    fun isAutoRejectStep1Enabled(c: Context) = prefs(c).getBoolean("auto_reject_step1", false)
    fun setAutoRejectStep1Enabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("auto_reject_step1", v).apply()

    fun isAutoRejectStep2Enabled(c: Context) = prefs(c).getBoolean("auto_reject_step2", false)
    fun setAutoRejectStep2Enabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("auto_reject_step2", v).apply()

    fun isAutoRejectEnabled(c: Context) = isAutoRejectStep1Enabled(c) || isAutoRejectStep2Enabled(c)

    // Botón "Indicaciones" dentro de DoorDash (sin abrir Google Maps externo)
    fun isStoreDirectionsAutoEnabled(c: Context) = prefs(c).getBoolean("dd_store_indications_on", true)
    fun setStoreDirectionsAutoEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("dd_store_indications_on", v).apply()

    fun isPickupRouteAutoEnabled(c: Context) = prefs(c).getBoolean("dd_pickup_indications_on", true)
    fun setPickupRouteAutoEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("dd_pickup_indications_on", v).apply()

    fun isRouteDelayEnabled(c: Context) = prefs(c).getBoolean("dd_route_delay_on", true)
    fun setRouteDelayEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("dd_route_delay_on", v).apply()

    fun getRouteDelaySeconds(c: Context) = prefs(c).getInt("dd_route_delay_sec", 1).coerceIn(0, 8)
    fun setRouteDelaySeconds(c: Context, v: Int) = prefs(c).edit().putInt("dd_route_delay_sec", v.coerceIn(0, 8)).apply()

    fun isAptFlagEnabled(c: Context) = prefs(c).getBoolean("dd_apt_flag_on", true)
    fun setAptFlagEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("dd_apt_flag_on", v).apply()

    fun isDismissPopupsEnabled(c: Context) = prefs(c).getBoolean("dismiss_popups", false)
    fun setDismissPopupsEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("dismiss_popups", v).apply()

    fun isMinPayoutFilterEnabled(c: Context) = prefs(c).getBoolean("filter_min_payout_on", true)
    fun setMinPayoutFilterEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("filter_min_payout_on", v).apply()
    fun getMinPayout(c: Context) = prefs(c).getFloat("min_payout", 7.0f)
    fun setMinPayout(c: Context, v: Float) = prefs(c).edit().putFloat("min_payout", v.coerceAtLeast(0f)).apply()

    fun isMinDpmFilterEnabled(c: Context) = prefs(c).getBoolean("filter_min_dpm_on", true)
    fun setMinDpmFilterEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("filter_min_dpm_on", v).apply()
    fun getMinDpm(c: Context) = prefs(c).getFloat("min_dpm", 1.5f)
    fun setMinDpm(c: Context, v: Float) = prefs(c).edit().putFloat("min_dpm", v.coerceAtLeast(0f)).apply()

    fun isMaxMilesFilterEnabled(c: Context) = prefs(c).getBoolean("filter_max_miles_on", true)
    fun setMaxMilesFilterEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("filter_max_miles_on", v).apply()
    fun getMaxMiles(c: Context) = prefs(c).getFloat("max_miles", 8.5f)
    fun setMaxMiles(c: Context, v: Float) = prefs(c).edit().putFloat("max_miles", v.coerceAtLeast(0.1f)).apply()

    fun isMaxTimeFilterEnabled(c: Context) = prefs(c).getBoolean("filter_max_time_on", true)
    fun setMaxTimeFilterEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("filter_max_time_on", v).apply()
    fun getMaxTime(c: Context) = prefs(c).getInt("max_time", 30)
    fun setMaxTime(c: Context, v: Int) = prefs(c).edit().putInt("max_time", v.coerceAtLeast(1)).apply()

    fun isMaxMinPerMileEnabled(c: Context) = prefs(c).getBoolean("filter_max_mpm_on", true)
    fun setMaxMinPerMileEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("filter_max_mpm_on", v).apply()
    fun getMaxMinPerMile(c: Context) = prefs(c).getFloat("max_mpm", 6.5f)
    fun setMaxMinPerMile(c: Context, v: Float) = prefs(c).edit().putFloat("max_mpm", v.coerceAtLeast(0.5f)).apply()

    fun isMinPerStopFilterEnabled(c: Context) = prefs(c).getBoolean("filter_min_per_stop_on", false)
    fun setMinPerStopFilterEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("filter_min_per_stop_on", v).apply()
    fun getMinPerStop(c: Context) = prefs(c).getFloat("min_per_stop", 6.0f)
    fun setMinPerStop(c: Context, v: Float) = prefs(c).edit().putFloat("min_per_stop", v.coerceAtLeast(0f)).apply()

    fun isHighRateOverrideEnabled(c: Context) = prefs(c).getBoolean("override_high_rate_on", true)
    fun setHighRateOverrideEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("override_high_rate_on", v).apply()
    fun getHighRateOverrideDpm(c: Context) = prefs(c).getFloat("override_high_rate_dpm", 2.5f)
    fun setHighRateOverrideDpm(c: Context, v: Float) = prefs(c).edit().putFloat("override_high_rate_dpm", v.coerceAtLeast(0.1f)).apply()

    fun isMinArFilterEnabled(c: Context) = prefs(c).getBoolean("filter_min_ar_on", false)
    fun setMinArFilterEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("filter_min_ar_on", v).apply()
    fun getMinAr(c: Context) = prefs(c).getInt("min_ar", 0)
    fun setMinAr(c: Context, v: Int) = prefs(c).edit().putInt("min_ar", v.coerceIn(0, 100)).apply()

    fun isStep1DelayEnabled(c: Context) = prefs(c).getBoolean("delay_step1_on", true)
    fun setStep1DelayEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("delay_step1_on", v).apply()
    fun getActionDelay(c: Context) = prefs(c).getInt("action_delay", 2).coerceIn(0, 15)
    fun setActionDelay(c: Context, v: Int) = prefs(c).edit().putInt("action_delay", v.coerceIn(0, 15)).apply()

    fun isStep2DelayEnabled(c: Context) = prefs(c).getBoolean("delay_step2_on", true)
    fun setStep2DelayEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("delay_step2_on", v).apply()
    fun getStep2Delay(c: Context) = prefs(c).getInt("step2_delay", 1).coerceIn(0, 10)
    fun setStep2Delay(c: Context, v: Int) = prefs(c).edit().putInt("step2_delay", v.coerceIn(0, 10)).apply()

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
        val cleanMerchant = merchant.ifBlank { "Tienda" }
        val offerKey = "$cleanMerchant|$payout|$miles|$minutes"
        val isNewOffer = hasOffer && offerKey != lastAutoExpandedOfferKey
        if (isNewOffer) {
            lastAutoExpandedOfferKey = offerKey
            manualCollapseOverride = false
        }
        val nextExpanded = when {
            !hasOffer -> false
            manualCollapseOverride -> false
            isNewOffer && autoExpand -> true
            else -> _bubbleState.value.expanded
        }
        _bubbleState.value = BubbleLiveOfferState(
            hasOffer = hasOffer,
            phase = phase,
            merchant = cleanMerchant,
            address = address.ifBlank { "Dirección pendiente" },
            payout = payout,
            miles = miles,
            minutes = minutes,
            verdict = verdict,
            statusSummary = statusSummary,
            expanded = nextExpanded
        )
    }

    fun setBubbleExpanded(expanded: Boolean) {
        manualCollapseOverride = !expanded
        _bubbleState.value = _bubbleState.value.copy(expanded = expanded)
    }

    fun clearBubbleOffer() {
        lastAutoExpandedOfferKey = ""
        manualCollapseOverride = true
        _bubbleState.value = BubbleLiveOfferState(
            hasOffer = false,
            phase = "LIBRE",
            merchant = "Buscando ofertas",
            address = "Pantalla libre para Finalizar Dash",
            payout = 0.0,
            miles = 0.0,
            minutes = 0,
            verdict = "LISTO",
            statusSummary = "Sin oferta activa • Toques libres",
            expanded = false
        )
    }

    fun saveCurrentBubbleSnapshot(context: Context) {
        val current = _bubbleState.value
        if (!current.hasOffer || current.payout <= 0.0) return
        val updated = listOf(current.copy(expanded = false)) + _savedBubbleSnapshots.value
        val trimmed = updated.take(40)
        val arr = JSONArray()
        trimmed.forEach { snap ->
            arr.put(
                JSONObject().apply {
                    put("hasOffer", snap.hasOffer)
                    put("phase", snap.phase)
                    put("merchant", snap.merchant)
                    put("address", snap.address)
                    put("payout", snap.payout)
                    put("miles", snap.miles)
                    put("minutes", snap.minutes)
                    put("verdict", snap.verdict)
                    put("statusSummary", snap.statusSummary)
                }
            )
        }
        prefs(context).edit().putString("saved_bubble_snapshots", arr.toString()).apply()
        _savedBubbleSnapshots.value = trimmed
    }

    fun loadSavedBubbleSnapshots(context: Context): List<BubbleLiveOfferState> {
        val raw = prefs(context).getString("saved_bubble_snapshots", "[]") ?: "[]"
        val out = ArrayList<BubbleLiveOfferState>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                out.add(
                    BubbleLiveOfferState(
                        hasOffer = obj.optBoolean("hasOffer", true),
                        phase = obj.optString("phase", "GUARDADA"),
                        merchant = obj.optString("merchant", "Tienda"),
                        address = obj.optString("address", "Dirección"),
                        payout = obj.optDouble("payout", 0.0),
                        miles = obj.optDouble("miles", 0.0),
                        minutes = obj.optInt("minutes", 0),
                        verdict = obj.optString("verdict", "GUARDADA"),
                        statusSummary = obj.optString("statusSummary", ""),
                        expanded = false
                    )
                )
            }
        } catch (_: Exception) {}
        _savedBubbleSnapshots.value = out
        return out
    }

    fun clearSavedBubbleSnapshots(context: Context) {
        prefs(context).edit().putString("saved_bubble_snapshots", "[]").apply()
        _savedBubbleSnapshots.value = emptyList()
    }

    private fun isJunkMerchant(name: String): Boolean {
        val low = name.trim().lowercase()
        if (low.length < 2 || low.length > 50) return true
        val junkTokens = listOf(
            "dashpilotauto", "abrir configuración", "abrir configuracion",
            "lecturas guardadas", "historial del automatizador", "ganancias garantizadas",
            "alcohol, edad 21+", "activa • despliega", "burbuja flotante",
            "motor activo según filtros", "dirección no detectada", "direccion no detectada",
            "antes de confirmar", "después:", "despues:"
        )
        if (junkTokens.any { low.contains(it) }) return true
        if (low.matches(Regex("""^\+?\$?\s*\d+(\.\d+)?$"""))) return true
        return false
    }

    fun loadHistory(context: Context): List<OrderHistoryRecord> {
        val raw = prefs(context).getString("history_json", "[]") ?: "[]"
        val list = ArrayList<OrderHistoryRecord>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                OrderHistoryRecord.fromJson(obj)?.let { rec ->
                    if (!isJunkMerchant(rec.merchant) && rec.payout > 0.0) {
                        list.add(rec)
                    }
                }
            }
        } catch (_: Exception) {}
        _historyRecords.value = list
        return list
    }

    fun addHistoryRecord(context: Context, record: OrderHistoryRecord) {
        if (isJunkMerchant(record.merchant) || record.payout <= 0.0) return
        val current = loadHistory(context)
        // Evita duplicados exactos de la misma orden dentro de 45 segundos
        val isDuplicate = current.any { existing ->
            existing.merchant.equals(record.merchant, ignoreCase = true) &&
                abs(existing.payout - record.payout) < 0.01 &&
                abs(existing.miles - record.miles) < 0.15 &&
                existing.accepted == record.accepted &&
                abs(record.timestampMs - existing.timestampMs) < 45_000L
        }
        if (isDuplicate) return

        val updated = (listOf(record) + current).take(200)
        val arr = JSONArray()
        updated.forEach { arr.put(it.toJson()) }
        prefs(context).edit().putString("history_json", arr.toString()).apply()
        _historyRecords.value = updated
    }

    fun clearHistory(context: Context) {
        prefs(context).edit().putString("history_json", "[]").apply()
        _historyRecords.value = emptyList()
    }
}
KTEOF

log_green "[3/5] Arreglando arrastre real de la burbuja flotante y banner lateral derecho..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt
package com.dashpilotauto.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.dashpilotauto.app.data.AppPrefs

class FloatingOfferBubbleService : Service(), LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

    private var windowManager: WindowManager? = null
    private var bubbleView: ComposeView? = null
    private var bubbleLayoutParams: WindowManager.LayoutParams? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        savedStateController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

        if (!Settings.canDrawOverlays(this)) {
            AppPrefs.setBubbleEnabled(applicationContext, false)
            stopSelf()
            return
        }

        AppPrefs.setBubbleEnabled(applicationContext, true)
        startForegroundBubbleNotification()
        attachFloatingBubble()
    }

    private fun startForegroundBubbleNotification() {
        val channelId = "dashpilot_floating_bubble"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(channelId, "Burbuja Flotante DashPilot", NotificationManager.IMPORTANCE_LOW)
            nm.createNotificationChannel(channel)
        }
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, channelId)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        val notification = builder
            .setContentTitle("DashPilotAuto Burbuja Activa")
            .setContentText("Arrastra para mover • Despliega a la derecha sin bloquear toques")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .build()
        startForeground(4041, notification)
    }

    private fun baseLayoutParams(): WindowManager.LayoutParams {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 16
            y = 320
        }
    }

    private fun applyTouchPassthrough(passthrough: Boolean) {
        val params = bubbleLayoutParams ?: return
        val view = bubbleView ?: return
        params.flags = if (passthrough) {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        }
        try {
            windowManager?.updateViewLayout(view, params)
        } catch (_: Exception) {}
    }

    private fun moveBubbleBy(dx: Float, dy: Float) {
        val params = bubbleLayoutParams ?: return
        val view = bubbleView ?: return
        params.x = (params.x + dx.toInt()).coerceIn(0, 900)
        params.y = (params.y + dy.toInt()).coerceIn(40, 2100)
        try {
            windowManager?.updateViewLayout(view, params)
        } catch (_: Exception) {}
    }

    private fun attachFloatingBubble() {
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val params = baseLayoutParams()
        bubbleLayoutParams = params

        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@FloatingOfferBubbleService)
            setViewTreeViewModelStoreOwner(this@FloatingOfferBubbleService)
            setViewTreeSavedStateRegistryOwner(this@FloatingOfferBubbleService)
            setContent {
                val bubbleState by AppPrefs.bubbleState.collectAsState()
                val passthrough by AppPrefs.bubbleTouchPassthrough.collectAsState()

                LaunchedEffect(passthrough) {
                    applyTouchPassthrough(passthrough)
                }

                RightBannerBubbleOverlay(
                    state = bubbleState,
                    onToggleExpand = { AppPrefs.setBubbleExpanded(!bubbleState.expanded) },
                    onMinimize = { AppPrefs.setBubbleExpanded(false) },
                    onForceScan = { AppPrefs.requestImmediateScan() },
                    onSaveSnapshot = { AppPrefs.saveCurrentBubbleSnapshot(applicationContext) },
                    onDisableBubble = {
                        AppPrefs.setBubbleEnabled(applicationContext, false)
                        stopSelf()
                    },
                    onDrag = { dx, dy -> moveBubbleBy(dx, dy) }
                )
            }
        }

        // Respaldo táctil directo en la ventana para mover en cualquier punto
        var startX = 0f
        var startY = 0f
        var dragging = false
        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = event.rawX
                    startY = event.rawY
                    dragging = false
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - startX
                    val dy = event.rawY - startY
                    if (dragging || kotlin.math.hypot(dx, dy) > 10f) {
                        dragging = true
                        startX = event.rawX
                        startY = event.rawY
                        moveBubbleBy(dx, dy)
                        true
                    } else {
                        false
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val wasDragging = dragging
                    dragging = false
                    wasDragging
                }
                else -> false
            }
        }

        bubbleView = view
        try {
            windowManager?.addView(view, params)
        } catch (_: Exception) {
            AppPrefs.setBubbleEnabled(applicationContext, false)
            stopSelf()
        }
    }

    override fun onDestroy() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
        try {
            bubbleView?.let { windowManager?.removeView(it) }
        } catch (_: Exception) {}
        super.onDestroy()
    }
}

@Composable
private fun RightBannerBubbleOverlay(
    state: com.dashpilotauto.app.data.BubbleLiveOfferState,
    onToggleExpand: () -> Unit,
    onMinimize: () -> Unit,
    onForceScan: () -> Unit,
    onSaveSnapshot: () -> Unit,
    onDisableBubble: () -> Unit,
    onDrag: (Float, Float) -> Unit
) {
    val accent = when {
        state.verdict.contains("ACEPT", true) -> Color(0xFF16A34A)
        state.verdict.contains("RECHAZ", true) -> Color(0xFFDC2626)
        else -> Color(0xFF2563EB)
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.pointerInput(Unit) {
            detectDragGestures { change, dragAmount ->
                change.consume()
                onDrag(dragAmount.x, dragAmount.y)
            }
        }
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xF2111827))
                .border(1.5.dp, accent, RoundedCornerShape(20.dp))
                .clickable { onToggleExpand() }
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(accent))
            Text(
                text = if (state.hasOffer && state.payout > 0.0) "$${"%.2f".format(state.payout)}" else "DP",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Black
            )
            Icon(
                imageVector = if (state.expanded) Icons.Rounded.KeyboardArrowLeft else Icons.Rounded.ChevronRight,
                contentDescription = if (state.expanded) "Minimizar" else "Expandir",
                tint = Color.White,
                modifier = Modifier.size(16.dp)
            )
        }

        AnimatedVisibility(
            visible = state.expanded,
            enter = expandHorizontally(expandFrom = Alignment.Start) + fadeIn(),
            exit = shrinkHorizontally(shrinkTowards = Alignment.Start) + fadeOut()
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xF5111827)),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .width(268.dp)
                    .border(1.5.dp, accent, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${state.phase} • ${state.verdict}",
                            color = accent,
                            fontWeight = FontWeight.Black,
                            fontSize = 11.sp
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.BookmarkAdd,
                                contentDescription = "Guardar lectura",
                                tint = Color(0xFF4ADE80),
                                modifier = Modifier.size(18.dp).clickable { onSaveSnapshot() }
                            )
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Leer orden",
                                tint = Color(0xFF60A5FA),
                                modifier = Modifier.size(18.dp).clickable { onForceScan() }
                            )
                            Icon(
                                imageVector = Icons.Rounded.Remove,
                                contentDescription = "Minimizar",
                                tint = Color(0xFFFBBF24),
                                modifier = Modifier.size(18.dp).clickable { onMinimize() }
                            )
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Desactivar burbuja",
                                tint = Color(0xFFF87171),
                                modifier = Modifier.size(18.dp).clickable { onDisableBubble() }
                            )
                        }
                    }
                    Text(state.merchant, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                    Text(state.address, color = Color(0xFFD1D5DB), fontSize = 10.sp, maxLines = 1)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("$${"%.2f".format(state.payout)}", color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 11.sp)
                        Text("${"%.1f".format(state.miles)} mi", color = Color(0xFF93C5FD), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        Text("${state.minutes} min", color = Color(0xFFFBBF24), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                    Text(state.statusSummary, color = Color(0xFFE5E7EB), fontSize = 10.sp, maxLines = 2)
                }
            }
        }
    }
}
KTEOF

log_green "[4/5] Actualizando servicio para pulsar 'Indicaciones' dentro de DoorDash y evitar lecturas falsas en burbuja/historial..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt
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
        val isAptOrBuilding: Boolean,
        val payout: Double,
        val miles: Double,
        val minutes: Int,
        val shouldAccept: Boolean,
        val reason: String
    )

    private val handler = Handler(Looper.getMainLooper())

    @Volatile private var isActionLocked = false
    @Volatile private var pendingEval: PendingOfferEval? = null
    @Volatile private var awaitingStoreRouteAfterAccept = false
    @Volatile private var lastConfirmedRejectMs: Long = 0L
    @Volatile private var lastStoreRouteClickMs: Long = 0L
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
        awaitingStoreRouteAfterAccept = false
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
                awaitingStoreRouteAfterAccept = true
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
        val list = ArrayList<String>(90)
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

    private fun isAptOrBuilding(joined: String): Boolean {
        return joined.contains("apt", ignoreCase = true) ||
            joined.contains("suite", ignoreCase = true) ||
            joined.contains("edificio", ignoreCase = true) ||
            joined.contains("apartamento", ignoreCase = true)
    }

    private fun extractMerchantAndAddress(texts: List<String>): Pair<String, String> {
        val ignoredExact = setOf(
            "aceptar", "accept", "rechazar", "decline", "rechazar oferta",
            "confirmar rechazo", "decline offer", "pedido estándar", "incl. propinas",
            "punto de entrega al cliente", "¡nueva entrega!", "nueva entrega!",
            "buscando ofertas...", "buscando ofertas.", "buscando pedidos...", "volver",
            "ver detalles de la oferta", "pausar ofertas de esta tienda",
            "direcciones", "directions", "indicaciones", "continuar",
            "llamar", "mensaje", "déjalo en la puerta", "recoger desde", "entrega para"
        )
        val filtered = texts.filter { t ->
            val low = t.lowercase()
            low !in ignoredExact &&
                !low.matches(Regex("""^\+?\$?\s*\d+(\.\d+)?$""")) &&
                !low.matches(Regex("""^\d+(\.\d+)?\s*(mi|miles|millas)$""", RegexOption.IGNORE_CASE)) &&
                !low.matches(Regex("""^\d+\s*(min|minutos|minutes)$""", RegexOption.IGNORE_CASE)) &&
                !low.matches(Regex("""^0:\d{2}$""")) &&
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
            Regex("""\b\d{2,6}\s+[A-Za-z0-9\s.#-]+(?:St|Ave|Rd|Blvd|Dr|Ln|Way|Pkwy|Hwy|TX)\b""", RegexOption.IGNORE_CASE)
                .containsMatchIn(line) || line.contains("TX", ignoreCase = true)
        } ?: ""

        val merchantCandidate = filtered.firstOrNull { line ->
            line != addressCandidate &&
                line.length in 2..48 &&
                !line.startsWith("Apt", ignoreCase = true) &&
                !line.startsWith("Nombre del edificio", ignoreCase = true) &&
                !line.startsWith("DP") &&
                !line.startsWith("ANTES") &&
                !line.startsWith("DESPUES")
        } ?: ""

        return merchantCandidate to addressCandidate
    }

    private fun tryHandleInAppDoorDashIndications(root: AccessibilityNodeInfo, pkg: String, texts: List<String>): Boolean {
        if (pkg != "com.doordash.driverapp") return false
        val now = SystemClock.elapsedRealtime()
        val active = pendingEval

        val indicationsNode = AutoAcceptRejectOptimizer.findNodeByLabels(
            root,
            listOf("indicaciones", "directions", "direcciones")
        ) ?: return false

        val isOfferCard = texts.any { it.contains("aceptar", true) || it.contains("accept", true) } &&
            texts.any { it.contains("rechazar", true) || it.contains("decline", true) }
        if (isOfferCard) return false

        val isDeliveringToCustomer = texts.any {
            it.contains("entrega para", ignoreCase = true) ||
                it.contains("déjalo en la puerta", ignoreCase = true) ||
                it.contains("apt./suite", ignoreCase = true) ||
                it.contains("apt./ suite", ignoreCase = true)
        }

        val routeDelayMs = if (AppPrefs.isRouteDelayEnabled(applicationContext)) {
            AppPrefs.getRouteDelaySeconds(applicationContext) * 1000L
        } else {
            0L
        }

        // Caso A: Ir a la tienda ("Indicaciones" tras aceptar o en pantalla de recogida en tienda)
        if (!isDeliveringToCustomer &&
            AppPrefs.isStoreDirectionsAutoEnabled(applicationContext) &&
            (awaitingStoreRouteAfterAccept || active?.shouldAccept == true) &&
            (now - lastStoreRouteClickMs) > 4500L
        ) {
            isActionLocked = true
            lastStoreRouteClickMs = now
            handler.postDelayed({
                val ok = runGestureWithoutBubbleCollision {
                    AutoAcceptRejectOptimizer.triggerNodeOrGesture(
                        this@DashPilotAccessibilityService,
                        indicationsNode
                    )
                }
                if (ok) {
                    awaitingStoreRouteAfterAccept = false
                    if (active != null && active.payout > 0.0) {
                        AppPrefs.updateBubbleOffer(
                            hasOffer = true,
                            phase = "INDICACIONES_TIENDA",
                            merchant = active.merchant,
                            address = active.address.ifBlank { "Ruta a tienda en DoorDash" },
                            payout = active.payout,
                            miles = active.miles,
                            minutes = active.minutes,
                            verdict = "INDICACIONES",
                            statusSummary = "Indicaciones iniciadas hacia la tienda en DoorDash",
                            autoExpand = false
                        )
                    }
                }
                handler.postDelayed({
                    isActionLocked = false
                    AppPrefs.setBubbleTouchPassthrough(false)
                }, 600L)
            }, routeDelayMs)
            return true
        }

        // Caso B: Tras recoger la orden, abrir ruta ("Indicaciones") hacia el cliente en DoorDash
        if (isDeliveringToCustomer &&
            AppPrefs.isPickupRouteAutoEnabled(applicationContext) &&
            (now - lastPickupRouteClickMs) > 4500L
        ) {
            isActionLocked = true
            lastPickupRouteClickMs = now
            handler.postDelayed({
                val ok = runGestureWithoutBubbleCollision {
                    AutoAcceptRejectOptimizer.triggerNodeOrGesture(
                        this@DashPilotAccessibilityService,
                        indicationsNode
                    )
                }
                if (ok && active != null && active.payout > 0.0) {
                    val aptTag = if (active.isAptOrBuilding && AppPrefs.isAptFlagEnabled(applicationContext)) " • Apto/Edificio" else ""
                    AppPrefs.updateBubbleOffer(
                        hasOffer = true,
                        phase = "INDICACIONES_ENTREGA",
                        merchant = active.merchant,
                        address = active.address.ifBlank { "Ruta al cliente en DoorDash" },
                        payout = active.payout,
                        miles = active.miles,
                        minutes = active.minutes,
                        verdict = "EN RUTA",
                        statusSummary = "Indicaciones activas tras recoger$aptTag",
                        autoExpand = false
                    )
                }
                handler.postDelayed({
                    isActionLocked = false
                    AppPrefs.setBubbleTouchPassthrough(false)
                }, 600L)
            }, routeDelayMs)
            return true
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
            awaitingStoreRouteAfterAccept = false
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
            if (active != null && active.payout > 0.0) {
                AppPrefs.updateBubbleOffer(
                    hasOffer = true,
                    phase = "ANTES_CAPA_2",
                    merchant = active.merchant,
                    address = active.address.ifBlank { "Dirección pendiente" },
                    payout = active.payout,
                    miles = active.miles,
                    minutes = active.minutes,
                    verdict = "RECHAZAR",
                    statusSummary = "Antes de confirmar rechazo (Capa 2)"
                )
            }
            if (AppPrefs.isAutoRejectStep2Enabled(applicationContext)) {
                val now = SystemClock.elapsedRealtime()
                if (now - lastConfirmedRejectMs > 2500L) {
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
                            if (active != null && active.payout > 0.0 && active.merchant.isNotBlank()) {
                                AppPrefs.addHistoryRecord(
                                    applicationContext,
                                    OrderHistoryRecord(
                                        id = System.currentTimeMillis(),
                                        timestampMs = System.currentTimeMillis(),
                                        merchant = active.merchant,
                                        address = active.address.ifBlank { "Sin dirección" },
                                        payout = active.payout,
                                        miles = active.miles,
                                        minutes = active.minutes,
                                        accepted = false,
                                        reason = active.reason
                                    )
                                )
                                AppPrefs.updateBubbleOffer(
                                    hasOffer = true,
                                    phase = "DESPUES_RECHAZO",
                                    merchant = active.merchant,
                                    address = active.address.ifBlank { "Sin dirección" },
                                    payout = active.payout,
                                    miles = active.miles,
                                    minutes = active.minutes,
                                    verdict = "RECHAZADA",
                                    statusSummary = "Después: Rechazo confirmado (Capa 2)"
                                )
                            }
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
            if (tryHandleInAppDoorDashIndications(root, pkg, texts)) return
            dismissPopupsIfEnabled(root)
            return
        }

        val joined = texts.joinToString(" | ")
        val payoutMatch = Regex("""\$\s*(\d+(?:\.\d+)?)""").find(joined)
        val milesMatch = Regex("""(\d+(?:\.\d+)?)\s*(mi|miles|millas)""", RegexOption.IGNORE_CASE).find(joined)
        val timeMatch = Regex("""(\d+)\s*(min|minutos|minutes)""", RegexOption.IGNORE_CASE).find(joined)

        val payout = payoutMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: return
        val miles = milesMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 0.0
        val minutes = timeMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        if (payout <= 0.0 || miles <= 0.0) return

        val stops = extractStopsCount(joined)
        val aptFlag = isAptOrBuilding(joined)
        val (merchant, address) = extractMerchantAndAddress(texts)
        if (merchant.isBlank()) return

        val fingerprint = "$merchant|$payout|$miles|$minutes|$stops"
        if (!AutoAcceptRejectOptimizer.shouldProcessOffer(fingerprint)) return

        val dpm = payout / miles
        val minPerMile = if (minutes > 0) minutes.toDouble() / miles else 0.0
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
        val aptBadge = if (aptFlag && AppPrefs.isAptFlagEnabled(applicationContext)) " • Apto/Edificio" else ""
        val metricsTag = "$${"%.2f".format(dpm)}/mi • ${"%.1f".format(minPerMile)}m/mi$aptBadge"
        val reasonText = when {
            failures.isEmpty() -> "Cumple filtros ($metricsTag)"
            highRateOverride -> "Compensación por $/mi ($metricsTag)"
            else -> "$metricsTag • ${failures.joinToString(" • ")}"
        }

        pendingEval = PendingOfferEval(
            fingerprint = fingerprint,
            merchant = merchant,
            address = address,
            isAptOrBuilding = aptFlag,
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
            address = address.ifBlank { "Sin dirección" },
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
                    awaitingStoreRouteAfterAccept = true
                    AppPrefs.addHistoryRecord(
                        applicationContext,
                        OrderHistoryRecord(
                            id = System.currentTimeMillis(),
                            timestampMs = System.currentTimeMillis(),
                            merchant = merchant,
                            address = address.ifBlank { "Sin dirección" },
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
                        address = address.ifBlank { "Sin dirección" },
                        payout = payout,
                        miles = miles,
                        minutes = minutes,
                        verdict = "ACEPTADA",
                        statusSummary = "Después: Aceptada • Esperando 'Indicaciones' en DoorDash"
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
                    address = address.ifBlank { "Sin dirección" },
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
                address = address.ifBlank { "Sin dirección" },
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
KTEOF

log_green "[5/5] Mejorando interfaz, bloques de ajustes y depuración del historial en DashPilotScreen.kt y compilando v3.11.0..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt
package com.dashpilotauto.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ListAlt
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.data.BubbleLiveOfferState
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

private enum class HistoryFilterMode(val label: String) {
    TODAS("Todas"),
    ACEPTADAS("Aceptadas"),
    RECHAZADAS("Rechazadas")
}

@Composable
fun DashPilotScreen(
    onOpenAccessibilitySettings: () -> Unit,
    onToggleBubbleService: (Boolean) -> Unit
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        AppPrefs.init(context)
    }

    var section by remember { mutableStateOf(ClassicSection.FILTROS_AR) }
    var historyMode by remember { mutableStateOf(HistoryFilterMode.TODAS) }
    var menuExpanded by remember { mutableStateOf(false) }

    val bubbleEnabled by AppPrefs.bubbleEnabledFlow.collectAsState()
    val botPaused by AppPrefs.botPausedFlow.collectAsState()
    val bubbleState by AppPrefs.bubbleState.collectAsState()
    val savedSnapshots by AppPrefs.savedBubbleSnapshots.collectAsState()
    val historyList by AppPrefs.historyRecords.collectAsState()

    val filteredHistory = remember(historyList, historyMode) {
        when (historyMode) {
            HistoryFilterMode.TODAS -> historyList
            HistoryFilterMode.ACEPTADAS -> historyList.filter { it.accepted }
            HistoryFilterMode.RECHAZADAS -> historyList.filter { !it.accepted }
        }
    }

    val acceptedSum = remember(historyList) { historyList.filter { it.accepted }.sumOf { it.payout } }
    val rejectedSum = remember(historyList) { historyList.filter { !it.accepted }.sumOf { it.payout } }
    val acceptedCount = remember(historyList) { historyList.count { it.accepted } }
    val rejectedCount = remember(historyList) { historyList.count { !it.accepted } }
    val formatter = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF070B14))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, Color(0xFF1F2937), RoundedCornerShape(18.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("DashPilotAuto • v3.11.0", color = Color.White, fontWeight = FontWeight.Black, fontSize = 18.sp)
                            Text("Panel elegante • ${section.title}", color = Color(0xFF60A5FA), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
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

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Burbuja flotante movible (banner lateral)", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text(
                                if (bubbleEnabled) "Activa • Arrastra y despliega a la derecha" else "Desactivada",
                                color = if (bubbleEnabled) Color(0xFF4ADE80) else Color(0xFF9CA3AF),
                                fontSize = 11.sp
                            )
                        }
                        Switch(
                            checked = bubbleEnabled,
                            onCheckedChange = { enabled -> onToggleBubbleService(enabled) },
                            colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF16A34A))
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Pausar autoclick (modo manual / Finalizar Dash)", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text(
                                if (botPaused) "Pausado • Toques libres" else "Motor activo según filtros",
                                color = if (botPaused) Color(0xFFFBBF24) else Color(0xFF60A5FA),
                                fontSize = 11.sp
                            )
                        }
                        Switch(
                            checked = botPaused,
                            onCheckedChange = { paused -> AppPrefs.setBotPaused(context, paused) },
                            colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFFD97706))
                        )
                    }

                    Button(
                        onClick = onOpenAccessibilitySettings,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B))
                    ) {
                        Text("Abrir Ajustes de Accesibilidad", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        item {
            SavedBubbleReadsCard(
                currentState = bubbleState,
                snapshots = savedSnapshots,
                onSaveSnapshot = { AppPrefs.saveCurrentBubbleSnapshot(context) },
                onClearSnapshots = { AppPrefs.clearSavedBubbleSnapshots(context) }
            )
        }

        when (section) {
            ClassicSection.SIMULADOR -> {
                item { NativeDasherSimulatorTab() }
            }
            ClassicSection.FILTROS_AR -> {
                item { FiltersAndArTypedSection() }
            }
            ClassicSection.INICIO -> {
                item { SummaryTotalsBanner(acceptedSum, rejectedSum, acceptedCount, rejectedCount) }
                item { FiltersAndArTypedSection() }
            }
            ClassicSection.HISTORIAL -> {
                item { SummaryTotalsBanner(acceptedSum, rejectedSum, acceptedCount, rejectedCount) }
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        HistoryFilterMode.entries.forEach { mode ->
                            val selected = historyMode == mode
                            Button(
                                onClick = { historyMode = mode },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (selected) Color(0xFF2563EB) else Color(0xFF1E293B)
                                )
                            ) {
                                Text(mode.label, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.AutoMirrored.Rounded.ListAlt, contentDescription = null, tint = Color.White)
                            Text("Historial limpio (${filteredHistory.size})", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                        if (historyList.isNotEmpty()) {
                            TextButton(onClick = { AppPrefs.clearHistory(context) }) {
                                Text("Borrar historial", color = Color(0xFFF87171), fontSize = 12.sp)
                            }
                        }
                    }
                }
                if (filteredHistory.isEmpty()) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Sin registros válidos en este filtro.",
                                color = Color(0xFF9CA3AF),
                                fontSize = 13.sp,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(filteredHistory, key = { it.id }) { item ->
                        val accent = if (item.accepted) Color(0xFF22C55E) else Color(0xFFEF4444)
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth().border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(if (item.accepted) "ACEPTADA" else "RECHAZADA", color = accent, fontWeight = FontWeight.Black, fontSize = 12.sp)
                                    Text(formatter.format(Date(item.timestampMs)), color = Color(0xFF9CA3AF), fontSize = 11.sp)
                                }
                                Text(item.merchant, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                if (item.address.isNotBlank() && item.address != "Sin dirección") {
                                    Text(item.address, color = Color(0xFFD1D5DB), fontSize = 12.sp)
                                }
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
    }
}

@Composable
private fun SavedBubbleReadsCard(
    currentState: BubbleLiveOfferState,
    snapshots: List<BubbleLiveOfferState>,
    onSaveSnapshot: () -> Unit,
    onClearSnapshots: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, Color(0xFF1F2937), RoundedCornerShape(18.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Lecturas Guardadas en App (${snapshots.size})", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = onSaveSnapshot) {
                        Text("Guardar lectura", color = Color(0xFF4ADE80), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    if (snapshots.isNotEmpty()) {
                        TextButton(onClick = onClearSnapshots) {
                            Text("Limpiar", color = Color(0xFFF87171), fontSize = 12.sp)
                        }
                    }
                }
            }

            if (currentState.hasOffer && currentState.payout > 0.0) {
                Text(
                    text = "Última: ${currentState.merchant} • $${"%.2f".format(currentState.payout)} • ${"%.1f".format(currentState.miles)} mi • ${currentState.minutes} min (${currentState.verdict})",
                    color = Color(0xFFD1D5DB),
                    fontSize = 12.sp
                )
            } else {
                Text("Sin oferta activa en lectura.", color = Color(0xFF9CA3AF), fontSize = 12.sp)
            }

            snapshots.take(4).forEach { snap ->
                Text(
                    text = "• ${snap.merchant} | $${"%.2f".format(snap.payout)} | ${"%.1f".format(snap.miles)} mi | ${snap.minutes}m [${snap.verdict}]",
                    color = Color(0xFF9CA3AF),
                    fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
private fun FiltersAndArTypedSection() {
    val context = LocalContext.current

    var autoAccept by remember { mutableStateOf(AppPrefs.isAutoAcceptEnabled(context)) }
    var autoReject1 by remember { mutableStateOf(AppPrefs.isAutoRejectStep1Enabled(context)) }
    var autoReject2 by remember { mutableStateOf(AppPrefs.isAutoRejectStep2Enabled(context)) }
    var storeIndicationsOn by remember { mutableStateOf(AppPrefs.isStoreDirectionsAutoEnabled(context)) }
    var pickupIndicationsOn by remember { mutableStateOf(AppPrefs.isPickupRouteAutoEnabled(context)) }
    var routeDelayOn by remember { mutableStateOf(AppPrefs.isRouteDelayEnabled(context)) }
    var routeDelayText by remember { mutableStateOf(AppPrefs.getRouteDelaySeconds(context).toString()) }
    var aptFlagOn by remember { mutableStateOf(AppPrefs.isAptFlagEnabled(context)) }
    var pauseWhenSearchingOn by remember { mutableStateOf(AppPrefs.isPauseWhenSearchingEnabled(context)) }
    var dismissPopups by remember { mutableStateOf(AppPrefs.isDismissPopupsEnabled(context)) }

    var minPayoutOn by remember { mutableStateOf(AppPrefs.isMinPayoutFilterEnabled(context)) }
    var minPayoutText by remember { mutableStateOf("%.2f".format(AppPrefs.getMinPayout(context))) }

    var minDpmOn by remember { mutableStateOf(AppPrefs.isMinDpmFilterEnabled(context)) }
    var minDpmText by remember { mutableStateOf("%.2f".format(AppPrefs.getMinDpm(context))) }

    var maxMilesOn by remember { mutableStateOf(AppPrefs.isMaxMilesFilterEnabled(context)) }
    var maxMilesText by remember { mutableStateOf("%.1f".format(AppPrefs.getMaxMiles(context))) }

    var maxTimeOn by remember { mutableStateOf(AppPrefs.isMaxTimeFilterEnabled(context)) }
    var maxTimeText by remember { mutableStateOf(AppPrefs.getMaxTime(context).toString()) }

    var maxMpmOn by remember { mutableStateOf(AppPrefs.isMaxMinPerMileEnabled(context)) }
    var maxMpmText by remember { mutableStateOf("%.1f".format(AppPrefs.getMaxMinPerMile(context))) }

    var minPerStopOn by remember { mutableStateOf(AppPrefs.isMinPerStopFilterEnabled(context)) }
    var minPerStopText by remember { mutableStateOf("%.2f".format(AppPrefs.getMinPerStop(context))) }

    var highRateOverrideOn by remember { mutableStateOf(AppPrefs.isHighRateOverrideEnabled(context)) }
    var highRateOverrideText by remember { mutableStateOf("%.2f".format(AppPrefs.getHighRateOverrideDpm(context))) }

    var minArOn by remember { mutableStateOf(AppPrefs.isMinArFilterEnabled(context)) }
    var minArText by remember { mutableStateOf(AppPrefs.getMinAr(context).toString()) }

    var step1DelayOn by remember { mutableStateOf(AppPrefs.isStep1DelayEnabled(context)) }
    var step1DelayText by remember { mutableStateOf(AppPrefs.getActionDelay(context).toString()) }

    var step2DelayOn by remember { mutableStateOf(AppPrefs.isStep2DelayEnabled(context)) }
    var step2DelayText by remember { mutableStateOf(AppPrefs.getStep2Delay(context).toString()) }

    fun applyTypedConfig() {
        AppPrefs.setAutoAcceptEnabled(context, autoAccept)
        AppPrefs.setAutoRejectStep1Enabled(context, autoReject1)
        AppPrefs.setAutoRejectStep2Enabled(context, autoReject2)
        AppPrefs.setStoreDirectionsAutoEnabled(context, storeIndicationsOn)
        AppPrefs.setPickupRouteAutoEnabled(context, pickupIndicationsOn)
        AppPrefs.setRouteDelayEnabled(context, routeDelayOn)
        routeDelayText.trim().toIntOrNull()?.let { AppPrefs.setRouteDelaySeconds(context, it) }
        AppPrefs.setAptFlagEnabled(context, aptFlagOn)
        AppPrefs.setPauseWhenSearchingEnabled(context, pauseWhenSearchingOn)
        AppPrefs.setDismissPopupsEnabled(context, dismissPopups)

        AppPrefs.setMinPayoutFilterEnabled(context, minPayoutOn)
        minPayoutText.replace(",", ".").toFloatOrNull()?.let { AppPrefs.setMinPayout(context, it) }

        AppPrefs.setMinDpmFilterEnabled(context, minDpmOn)
        minDpmText.replace(",", ".").toFloatOrNull()?.let { AppPrefs.setMinDpm(context, it) }

        AppPrefs.setMaxMilesFilterEnabled(context, maxMilesOn)
        maxMilesText.replace(",", ".").toFloatOrNull()?.let { AppPrefs.setMaxMiles(context, it) }

        AppPrefs.setMaxTimeFilterEnabled(context, maxTimeOn)
        maxTimeText.trim().toIntOrNull()?.let { AppPrefs.setMaxTime(context, it) }

        AppPrefs.setMaxMinPerMileEnabled(context, maxMpmOn)
        maxMpmText.replace(",", ".").toFloatOrNull()?.let { AppPrefs.setMaxMinPerMile(context, it) }

        AppPrefs.setMinPerStopFilterEnabled(context, minPerStopOn)
        minPerStopText.replace(",", ".").toFloatOrNull()?.let { AppPrefs.setMinPerStop(context, it) }

        AppPrefs.setHighRateOverrideEnabled(context, highRateOverrideOn)
        highRateOverrideText.replace(",", ".").toFloatOrNull()?.let { AppPrefs.setHighRateOverrideDpm(context, it) }

        AppPrefs.setMinArFilterEnabled(context, minArOn)
        minArText.trim().toIntOrNull()?.let { AppPrefs.setMinAr(context, it) }

        AppPrefs.setStep1DelayEnabled(context, step1DelayOn)
        step1DelayText.trim().toIntOrNull()?.let { AppPrefs.setActionDelay(context, it) }

        AppPrefs.setStep2DelayEnabled(context, step2DelayOn)
        step2DelayText.trim().toIntOrNull()?.let { AppPrefs.setStep2Delay(context, it) }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Bloque 1: Acciones y Tiempos
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, Color(0xFF1F2937), RoundedCornerShape(18.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("1. Acciones y Tiempos de Ejecución", color = Color(0xFF60A5FA), fontWeight = FontWeight.Black, fontSize = 15.sp)

                ToggleOnlyRow("Auto-Aceptar orden", autoAccept, Color(0xFF16A34A)) {
                    autoAccept = it; applyTypedConfig()
                }
                ToggleOnlyRow("Auto-Rechazar (Capa 1)", autoReject1, Color(0xFFDC2626)) {
                    autoReject1 = it; applyTypedConfig()
                }
                ToggleOnlyRow("Confirmar rechazo (Capa 2)", autoReject2, Color(0xFFDC2626)) {
                    autoReject2 = it; applyTypedConfig()
                }
                ToggleOnlyRow("Liberar toques en 'Buscando ofertas.'", pauseWhenSearchingOn, Color(0xFF16A34A)) {
                    pauseWhenSearchingOn = it; applyTypedConfig()
                }
                ToggleOnlyRow("Cerrar pop-ups molestos", dismissPopups, Color(0xFF2563EB)) {
                    dismissPopups = it; applyTypedConfig()
                }

                TypedFilterRow("Espera Capa 1 (seg)", step1DelayText, step1DelayOn, KeyboardType.Number,
                    onValueChange = { step1DelayText = it },
                    onToggle = { step1DelayOn = it; applyTypedConfig() }
                )
                TypedFilterRow("Espera Capa 2 (seg)", step2DelayText, step2DelayOn, KeyboardType.Number,
                    onValueChange = { step2DelayText = it },
                    onToggle = { step2DelayOn = it; applyTypedConfig() }
                )
            }
        }

        // Bloque 2: Navegación interna en DoorDash ("Indicaciones")
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, Color(0xFF1F2937), RoundedCornerShape(18.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("2. Ruta Interna en DoorDash ('Indicaciones')", color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 15.sp)

                ToggleOnlyRow("Pulsar 'Indicaciones' hacia la tienda", storeIndicationsOn, Color(0xFF2563EB)) {
                    storeIndicationsOn = it; applyTypedConfig()
                }
                ToggleOnlyRow("Pulsar 'Indicaciones' al recoger orden", pickupIndicationsOn, Color(0xFF2563EB)) {
                    pickupIndicationsOn = it; applyTypedConfig()
                }
                ToggleOnlyRow("Marcar entrega en Apto / Suite / Edificio", aptFlagOn, Color(0xFFFBBF24)) {
                    aptFlagOn = it; applyTypedConfig()
                }
                TypedFilterRow("Espera antes de 'Indicaciones' (seg)", routeDelayText, routeDelayOn, KeyboardType.Number,
                    onValueChange = { routeDelayText = it },
                    onToggle = { routeDelayOn = it; applyTypedConfig() }
                )
            }
        }

        // Bloque 3: Filtros de Rentabilidad y AR
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, Color(0xFF1F2937), RoundedCornerShape(18.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("3. Filtros y AR (Valores Escritos)", color = Color(0xFFFBBF24), fontWeight = FontWeight.Black, fontSize = 15.sp)

                TypedFilterRow("Pago mínimo ($)", minPayoutText, minPayoutOn, KeyboardType.Decimal,
                    onValueChange = { minPayoutText = it },
                    onToggle = { minPayoutOn = it; applyTypedConfig() }
                )
                TypedFilterRow("Mínimo $/milla", minDpmText, minDpmOn, KeyboardType.Decimal,
                    onValueChange = { minDpmText = it },
                    onToggle = { minDpmOn = it; applyTypedConfig() }
                )
                TypedFilterRow("Millas máximas (mi)", maxMilesText, maxMilesOn, KeyboardType.Decimal,
                    onValueChange = { maxMilesText = it },
                    onToggle = { maxMilesOn = it; applyTypedConfig() }
                )
                TypedFilterRow("Tiempo máximo (min)", maxTimeText, maxTimeOn, KeyboardType.Number,
                    onValueChange = { maxTimeText = it },
                    onToggle = { maxTimeOn = it; applyTypedConfig() }
                )
                TypedFilterRow("Cuello botella (min/mi max)", maxMpmText, maxMpmOn, KeyboardType.Decimal,
                    onValueChange = { maxMpmText = it },
                    onToggle = { maxMpmOn = it; applyTypedConfig() }
                )
                TypedFilterRow("Mínimo por parada ($)", minPerStopText, minPerStopOn, KeyboardType.Decimal,
                    onValueChange = { minPerStopText = it },
                    onToggle = { minPerStopOn = it; applyTypedConfig() }
                )
                TypedFilterRow("Compensar si $/mi >= ", highRateOverrideText, highRateOverrideOn, KeyboardType.Decimal,
                    onValueChange = { highRateOverrideText = it },
                    onToggle = { highRateOverrideOn = it; applyTypedConfig() }
                )
                TypedFilterRow("AR mínimo (%)", minArText, minArOn, KeyboardType.Number,
                    onValueChange = { minArText = it },
                    onToggle = { minArOn = it; applyTypedConfig() }
                )

                Button(
                    onClick = { applyTypedConfig() },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))
                ) {
                    Text("Guardar y aplicar configuración", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun ToggleOnlyRow(
    label: String,
    checked: Boolean,
    activeColor: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = activeColor)
        )
    }
}

@Composable
private fun TypedFilterRow(
    label: String,
    value: String,
    enabled: Boolean,
    keyboardType: KeyboardType,
    onValueChange: (String) -> Unit,
    onToggle: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label, fontSize = 11.sp) },
            singleLine = true,
            enabled = enabled,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                disabledTextColor = Color(0xFF6B7280),
                focusedBorderColor = Color(0xFF2563EB),
                unfocusedBorderColor = Color(0xFF374151),
                focusedLabelColor = Color(0xFF60A5FA),
                unfocusedLabelColor = Color(0xFF9CA3AF)
            ),
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = enabled,
            onCheckedChange = onToggle,
            colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF16A34A))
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
            modifier = Modifier.weight(1f).border(1.dp, Color(0xFF16A34A), RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("ACEPTADAS ($acceptedCount)", color = Color(0xFF4ADE80), fontSize = 12.sp, fontWeight = FontWeight.Black)
                Text("$${"%.2f".format(acceptedSum)}", color = Color(0xFF22C55E), fontSize = 22.sp, fontWeight = FontWeight.Black)
            }
        }
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF450A0A)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.weight(1f).border(1.dp, Color(0xFFDC2626), RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("RECHAZADAS ($rejectedCount)", color = Color(0xFFF87171), fontSize = 12.sp, fontWeight = FontWeight.Black)
                Text("$${"%.2f".format(rejectedSum)}", color = Color(0xFFEF4444), fontSize = 22.sp, fontWeight = FontWeight.Black)
            }
        }
    }
}
KTEOF

./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ -x "$HOME/Library/Android/sdk/platform-tools/adb" ]; then
  "$HOME/Library/Android/sdk/platform-tools/adb" -d install -r -d "$APK_PATH" || log_green "Usa el botón RUN en Android Studio."
elif command -v adb >/dev/null 2>&1; then
  adb -d install -r -d "$APK_PATH" || log_green "Usa el botón RUN en Android Studio."
else
  log_green "APK compilado. Usa el botón RUN en Android Studio para instalar."
fi

git add -A
git commit -m "V3.11.0: In-app DoorDash 'Indicaciones' auto-click, clean deduplicated history, movable banner bubble, and apt/suite detection" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.11.0 COMPILADO"
log_green "=========================================================="
