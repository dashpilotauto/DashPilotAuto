#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
R="\033[0;31m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }
log_red() { printf "${R}%s\033[0m\n" "$1"; }

log_green "[1/6] Actualizando versión a v3.4.0..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}340", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.4.0{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/6] Actualizando AppPrefs con interruptores individuales por filtro y estado de burbuja..."
mkdir -p app/src/main/java/com/dashpilotauto/app/data

cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt
package com.dashpilotauto.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray

object AppPrefs {
    private const val PREFS = "dashpilot_prefs_v340"

    private val _bubbleState = MutableStateFlow(BubbleLiveOfferState())
    val bubbleState: StateFlow<BubbleLiveOfferState> = _bubbleState.asStateFlow()

    private val _historyRecords = MutableStateFlow<List<OrderHistoryRecord>>(emptyList())
    val historyRecords: StateFlow<List<OrderHistoryRecord>> = _historyRecords.asStateFlow()

    private val _manualScanTrigger = MutableStateFlow(0L)
    val manualScanTrigger: StateFlow<Long> = _manualScanTrigger.asStateFlow()

    private val _bubbleTouchPassthrough = MutableStateFlow(false)
    val bubbleTouchPassthrough: StateFlow<Boolean> = _bubbleTouchPassthrough.asStateFlow()

    fun init(context: Context) {
        loadHistory(context)
    }

    fun requestImmediateScan() {
        _manualScanTrigger.value = System.currentTimeMillis()
    }

    fun setBubbleTouchPassthrough(passthrough: Boolean) {
        _bubbleTouchPassthrough.value = passthrough
    }

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // Interruptores de acciones
    fun isAutoAcceptEnabled(c: Context) = prefs(c).getBoolean("auto_accept", false)
    fun setAutoAcceptEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("auto_accept", v).apply()

    fun isAutoRejectStep1Enabled(c: Context) = prefs(c).getBoolean("auto_reject_step1", false)
    fun setAutoRejectStep1Enabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("auto_reject_step1", v).apply()

    fun isAutoRejectStep2Enabled(c: Context) = prefs(c).getBoolean("auto_reject_step2", false)
    fun setAutoRejectStep2Enabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("auto_reject_step2", v).apply()

    fun isAutoRejectEnabled(c: Context) = isAutoRejectStep1Enabled(c) || isAutoRejectStep2Enabled(c)

    fun isAutoNavEnabled(c: Context) = prefs(c).getBoolean("auto_nav", false)
    fun setAutoNavEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("auto_nav", v).apply()

    fun isDismissPopupsEnabled(c: Context) = prefs(c).getBoolean("dismiss_popups", true)
    fun setDismissPopupsEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("dismiss_popups", v).apply()

    fun isTrapPenaltyEnabled(c: Context) = prefs(c).getBoolean("trap_penalty_enabled", true)
    fun setTrapPenaltyEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("trap_penalty_enabled", v).apply()

    fun getTrapPenaltyAmount(c: Context) = prefs(c).getFloat("trap_penalty_amount", 3.0f)
    fun setTrapPenaltyAmount(c: Context, v: Float) = prefs(c).edit().putFloat("trap_penalty_amount", v.coerceAtLeast(0f)).apply()

    // Interruptores y valores escritos de filtros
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

    fun isMaxMinPerMileEnabled(c: Context) = prefs(c).getBoolean("filter_max_mpm_on", false)
    fun setMaxMinPerMileEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("filter_max_mpm_on", v).apply()
    fun getMaxMinPerMile(c: Context) = prefs(c).getFloat("max_mpm", 6.5f)
    fun setMaxMinPerMile(c: Context, v: Float) = prefs(c).edit().putFloat("max_mpm", v.coerceAtLeast(0.5f)).apply()

    fun isMinArFilterEnabled(c: Context) = prefs(c).getBoolean("filter_min_ar_on", false)
    fun setMinArFilterEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("filter_min_ar_on", v).apply()
    fun getMinAr(c: Context) = prefs(c).getInt("min_ar", 0)
    fun setMinAr(c: Context, v: Int) = prefs(c).edit().putInt("min_ar", v.coerceIn(0, 100)).apply()

    // Tiempos de ejecución configurables con interruptor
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
        val prevExpanded = _bubbleState.value.expanded
        _bubbleState.value = BubbleLiveOfferState(
            hasOffer = hasOffer,
            phase = phase,
            merchant = merchant.ifBlank { "Tienda" },
            address = address.ifBlank { "Dirección pendiente" },
            payout = payout,
            miles = miles,
            minutes = minutes,
            verdict = verdict,
            statusSummary = statusSummary,
            expanded = if (hasOffer && autoExpand) true else prevExpanded
        )
    }

    fun setBubbleExpanded(expanded: Boolean) {
        _bubbleState.value = _bubbleState.value.copy(expanded = expanded)
    }

    fun clearBubbleOffer() {
        _bubbleState.value = BubbleLiveOfferState(
            hasOffer = false,
            phase = "ESPERA",
            merchant = "Sin oferta activa",
            address = "Esperando próxima orden",
            payout = 0.0,
            miles = 0.0,
            minutes = 0,
            verdict = "LISTO",
            statusSummary = "Sin oferta en pantalla",
            expanded = _bubbleState.value.expanded
        )
    }

    fun loadHistory(context: Context): List<OrderHistoryRecord> {
        val raw = prefs(context).getString("history_json", "[]") ?: "[]"
        val list = ArrayList<OrderHistoryRecord>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                OrderHistoryRecord.fromJson(obj)?.let { list.add(it) }
            }
        } catch (_: Exception) {}
        _historyRecords.value = list
        return list
    }

    fun addHistoryRecord(context: Context, record: OrderHistoryRecord) {
        val current = loadHistory(context).toMutableList()
        current.add(0, record)
        val trimmed = current.take(200)
        val arr = JSONArray()
        trimmed.forEach { arr.put(it.toJson()) }
        prefs(context).edit().putString("history_json", arr.toString()).apply()
        _historyRecords.value = trimmed
    }

    fun clearHistory(context: Context) {
        prefs(context).edit().putString("history_json", "[]").apply()
        _historyRecords.value = emptyList()
    }
}
KTEOF

log_green "[3/6] Creando servicio de burbuja flotante real sin choque con el autoclick..."
mkdir -p app/src/main/java/com/dashpilotauto/app/service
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
import android.view.View
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
    private var layoutParams: WindowManager.LayoutParams? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        savedStateController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }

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
            .setContentText("Lectura en vivo de órdenes y estado de autoclick")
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
            x = 24
            y = 220
        }
    }

    private fun attachFloatingBubble() {
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val params = baseLayoutParams()
        layoutParams = params

        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@FloatingOfferBubbleService)
            setViewTreeViewModelStoreOwner(this@FloatingOfferBubbleService)
            setViewTreeSavedStateRegistryOwner(this@FloatingOfferBubbleService)
            setContent {
                val bubbleState by AppPrefs.bubbleState.collectAsState()
                val passthrough by AppPrefs.bubbleTouchPassthrough.collectAsState()

                LaunchedEffect(passthrough) {
                    val current = layoutParams ?: return@LaunchedEffect
                    current.flags = if (passthrough) {
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                    } else {
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                    }
                    try {
                        windowManager?.updateViewLayout(this@apply, current)
                    } catch (_: Exception) {}
                }

                FloatingBubbleOverlayContent(
                    state = bubbleState,
                    onToggleExpand = { AppPrefs.setBubbleExpanded(!bubbleState.expanded) },
                    onForceScan = { AppPrefs.requestImmediateScan() },
                    onCloseBubble = { stopSelf() },
                    onDragDelta = { dx, dy ->
                        val current = layoutParams ?: return@FloatingBubbleOverlayContent
                        current.x = (current.x + dx.toInt()).coerceAtLeast(0)
                        current.y = (current.y + dy.toInt()).coerceAtLeast(0)
                        try {
                            windowManager?.updateViewLayout(this@apply, current)
                        } catch (_: Exception) {}
                    }
                )
            }
        }

        // Arrastre suave sin interferir con clics en pantalla
        var lastRawX = 0f
        var lastRawY = 0f
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    lastRawX = event.rawX
                    lastRawY = event.rawY
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - lastRawX
                    val dy = event.rawY - lastRawY
                    if (kotlin.math.abs(dx) > 4f || kotlin.math.abs(dy) > 4f) {
                        lastRawX = event.rawX
                        lastRawY = event.rawY
                        val p = layoutParams
                        if (p != null) {
                            p.x = (p.x + dx.toInt()).coerceAtLeast(0)
                            p.y = (p.y + dy.toInt()).coerceAtLeast(0)
                            try {
                                windowManager?.updateViewLayout(v, p)
                            } catch (_: Exception) {}
                        }
                        true
                    } else {
                        false
                    }
                }
                else -> false
            }
        }

        bubbleView = view
        try {
            windowManager?.addView(view, params)
        } catch (_: Exception) {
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
private fun FloatingBubbleOverlayContent(
    state: com.dashpilotauto.app.data.BubbleLiveOfferState,
    onToggleExpand: () -> Unit,
    onForceScan: () -> Unit,
    onCloseBubble: () -> Unit,
    onDragDelta: (Float, Float) -> Unit
) {
    val badgeColor = when {
        state.verdict.contains("ACEPT", true) -> Color(0xFF16A34A)
        state.verdict.contains("RECHAZ", true) -> Color(0xFFDC2626)
        else -> Color(0xFF2563EB)
    }

    if (!state.expanded) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xF0111827))
                .border(1.5.dp, badgeColor, RoundedCornerShape(18.dp))
                .clickable { onToggleExpand() }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(badgeColor))
            Text(
                text = if (state.hasOffer) "$${"%.2f".format(state.payout)} • ${state.verdict}" else "DP • ${state.phase}",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Black
            )
            Icon(Icons.Rounded.ExpandMore, contentDescription = "Abrir menú", tint = Color.White, modifier = Modifier.size(16.dp))
        }
    } else {
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xF5111827)),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .width(290.dp)
                .border(1.5.dp, badgeColor, RoundedCornerShape(18.dp))
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(badgeColor))
                        Text("${state.phase} • ${state.verdict}", color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Leer orden",
                            tint = Color(0xFF60A5FA),
                            modifier = Modifier.size(20.dp).clickable { onForceScan() }
                        )
                        Icon(
                            imageVector = Icons.Rounded.ExpandLess,
                            contentDescription = "Minimizar",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp).clickable { onToggleExpand() }
                        )
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Ocultar burbuja",
                            tint = Color(0xFFF87171),
                            modifier = Modifier.size(20.dp).clickable { onCloseBubble() }
                        )
                    }
                }
                HorizontalDivider(color = Color(0xFF1F2937))
                Text("Tienda: ${state.merchant}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
                Text("Dir: ${state.address}", color = Color(0xFFD1D5DB), fontSize = 11.sp, maxLines = 2)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("$${"%.2f".format(state.payout)}", color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 12.sp)
                    Text("${"%.1f".format(state.miles)} mi", color = Color(0xFF93C5FD), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Text("${state.minutes} min", color = Color(0xFFFBBF24), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                Text(state.statusSummary, color = Color(0xFFE5E7EB), fontSize = 11.sp)
            }
        }
    }
}
KTEOF

log_green "[4/6] Actualizando DashPilotAccessibilityService para no chocar con la burbuja y leer mejor órdenes y stacks..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt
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
        val miles: Double,
        val minutes: Int,
        val shouldAccept: Boolean,
        val reason: String
    )

    private val handler = Handler(Looper.getMainLooper())

    @Volatile private var isActionLocked = false
    @Volatile private var pendingEval: PendingOfferEval? = null
    @Volatile private var lastConfirmedRejectMs: Long = 0L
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
        AppPrefs.setBubbleTouchPassthrough(false)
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

    override fun onInterrupt() {
        AppPrefs.setBubbleTouchPassthrough(false)
    }

    private fun runGestureWithoutBubbleCollision(action: () -> Boolean): Boolean {
        // Evita que la burbuja intercepte o choque con el toque del autoclick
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

    private fun launchMapsNavigation(destination: String) {
        try {
            val encoded = Uri.encode(destination.ifBlank { "restaurante" })
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$encoded"))
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
        } catch (_: Exception) {}
    }

    private fun dismissPopupsIfEnabled(root: AccessibilityNodeInfo): Boolean {
        if (!AppPrefs.isDismissPopupsEnabled(applicationContext)) return false
        val labels = listOf("ahora no", "no gracias", "descartar", "cerrar", "dismiss", "close", "not now")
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
            "punto de entrega al cliente", "¡nueva entrega!", "nueva entrega!",
            "buscando ofertas...", "buscando pedidos...", "volver"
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
                !line.startsWith("DP •") &&
                !line.startsWith("ANTES") &&
                !line.startsWith("DESPUES")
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
                        handler.postDelayed({ isActionLocked = false }, 650L)
                    }, step2DelayMs)
                }
            }
            return
        }

        val hasAccept = texts.any { it.contains("aceptar", true) || it.contains("accept", true) }
        val hasReject = texts.any { it.contains("rechazar", true) || it.contains("decline", true) }
        if (!hasAccept || !hasReject) {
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

        val (merchant, address) = extractMerchantAndAddress(texts)
        val fingerprint = "$merchant|$payout|$miles|$minutes"

        if (!AutoAcceptRejectOptimizer.shouldProcessOffer(fingerprint)) return

        val lowMerchant = merchant.lowercase()
        val isTrapStore = lowMerchant.contains("wingstop") || lowMerchant.contains("popeyes") || lowMerchant.contains("ihop")
        val penalty = if (AppPrefs.isTrapPenaltyEnabled(applicationContext) && isTrapStore) {
            AppPrefs.getTrapPenaltyAmount(applicationContext).toDouble()
        } else {
            0.0
        }
        val effectivePayout = (payout - penalty).coerceAtLeast(0.0)
        val dpm = if (miles > 0.05) effectivePayout / miles else effectivePayout
        val minPerMile = if (miles > 0.05 && minutes > 0) minutes.toDouble() / miles else 0.0

        val failures = ArrayList<String>()
        if (AppPrefs.isMinPayoutFilterEnabled(applicationContext)) {
            val minP = AppPrefs.getMinPayout(applicationContext).toDouble()
            if (effectivePayout < minP) failures.add("Pago $${"%.2f".format(effectivePayout)} < $${"%.2f".format(minP)}")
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

        val shouldAccept = failures.isEmpty()
        val reasonText = if (shouldAccept) {
            if (penalty > 0.0) "Cumple filtros (ajuste -$${"%.2f".format(penalty)})" else "Cumple filtros activos"
        } else {
            failures.joinToString(" • ")
        }

        val eval = PendingOfferEval(
            fingerprint = fingerprint,
            merchant = merchant,
            address = address,
            payout = payout,
            miles = miles,
            minutes = minutes,
            shouldAccept = shouldAccept,
            reason = reasonText
        )
        pendingEval = eval

        val delaySecs = if (AppPrefs.isStep1DelayEnabled(applicationContext)) {
            AppPrefs.getActionDelay(applicationContext)
        } else {
            0
        }
        val autoAcc = AppPrefs.isAutoAcceptEnabled(applicationContext)
        val autoRej1 = AppPrefs.isAutoRejectStep1Enabled(applicationContext)

        // BURBUJA: Vista ANTES de ejecutar el autoclick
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
                        statusSummary = "Después: Aceptada y guardada en historial"
                    )
                    AutoAcceptRejectOptimizer.resetOfferCycle()
                    if (AppPrefs.isAutoNavEnabled(applicationContext)) {
                        launchMapsNavigation(address)
                    }
                }
                handler.postDelayed({ isActionLocked = false }, 650L)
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
                handler.postDelayed({ isActionLocked = false }, 450L)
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
                statusSummary = "Después: Solo lectura (${reasonText})"
            )
            AutoAcceptRejectOptimizer.resetOfferCycle()
        }
    }
}
KTEOF

log_green "[5/6] Reparando Simulador Nativo (sin crash) con lanzador de buenas, malas, stacks y lotes variados..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/NativeDasherSimulator.kt
package com.dashpilotauto.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import kotlin.random.Random

private data class SimulatedOffer(
    val payout: Double,
    val miles: Double,
    val minutes: Int,
    val merchant: String,
    val address: String,
    val badge: String
)

private fun variedOffersPool(): List<SimulatedOffer> = listOf(
    SimulatedOffer(18.50, 3.2, 16, "Zalat Pizza", "1200 W Plano Pkwy, Plano, TX", "Orden variada • Alta propina"),
    SimulatedOffer(5.25, 9.6, 38, "Wingstop", "1445 Los Rios Blvd, Plano, TX", "Orden variada • Ruta larga"),
    SimulatedOffer(21.40, 6.1, 29, "Velvet Taco (2)", "3900 Dallas Pkwy, Plano, TX", "Stack 2 entregas"),
    SimulatedOffer(8.90, 2.1, 13, "Cane Rosso", "6821 Coit Rd, Plano, TX", "Orden variada • Corta"),
    SimulatedOffer(4.75, 1.4, 24, "Popeyes", "2100 N Central Expy, Plano, TX", "Orden variada • Espera lenta"),
    SimulatedOffer(14.80, 4.5, 21, "Flower Child", "7301 Lone Star Dr, Plano, TX", "Orden variada • Balanceada")
)

@Composable
fun NativeDasherSimulatorTab() {
    var activeOffer by remember { mutableStateOf<SimulatedOffer?>(null) }
    var step2Decline by remember { mutableStateOf(false) }
    var countdown by remember { mutableStateOf(45) }
    var ar by remember { mutableStateOf(38) }
    var variedIndex by remember { mutableStateOf(0) }
    var autoBatch by remember { mutableStateOf(false) }
    var batchSeconds by remember { mutableStateOf(6) }
    var lastEvent by remember { mutableStateOf("Simulador listo. Selecciona o lanza una orden.") }

    LaunchedEffect(activeOffer?.merchant, activeOffer?.payout, step2Decline) {
        if (activeOffer != null) {
            while (countdown > 0) {
                delay(1000L)
                countdown -= 1
            }
            activeOffer = null
            step2Decline = false
            lastEvent = "Tiempo agotado en oferta simulada."
        }
    }

    LaunchedEffect(autoBatch, batchSeconds) {
        if (autoBatch) {
            val pool = variedOffersPool()
            while (autoBatch) {
                if (activeOffer == null && !step2Decline) {
                    val offer = pool[variedIndex % pool.size]
                    variedIndex += 1
                    activeOffer = offer
                    countdown = 45
                    step2Decline = false
                    lastEvent = "Variada #${variedIndex}: ${offer.merchant} $${"%.2f".format(offer.payout)}"
                }
                delay((batchSeconds.coerceIn(3, 20)) * 1000L)
            }
        }
    }

    fun launchOffer(offer: SimulatedOffer, tag: String) {
        activeOffer = offer
        step2Decline = false
        countdown = 45
        lastEvent = "$tag: ${offer.merchant} • $${"%.2f".format(offer.payout)} • ${offer.miles} mi • ${offer.minutes} min"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0E17))
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Lanzador de Órdenes del Simulador", color = Color.White, fontWeight = FontWeight.Black, fontSize = 15.sp)

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            launchOffer(
                                SimulatedOffer(16.50, 2.8, 14, "Zalat Pizza", "1200 W Plano Pkwy, Plano, TX", "Orden Buena"),
                                "Buena"
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Buena", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = {
                            launchOffer(
                                SimulatedOffer(4.25, 8.4, 34, "Wingstop", "1445 Los Rios Blvd, Plano, TX", "Orden Mala"),
                                "Mala"
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Mala", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = {
                            launchOffer(
                                SimulatedOffer(18.75, 5.8, 30, "Velvet Taco (2)", "3900 Dallas Pkwy, Plano, TX", "Stack (2)"),
                                "Stack"
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Stack", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val pool = variedOffersPool()
                            val chosen = pool[variedIndex % pool.size]
                            variedIndex += 1
                            launchOffer(chosen, "Variada #${variedIndex}")
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Variada (Ciclo)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = {
                            val merchants = listOf("Zalat Pizza", "Wingstop", "Cane Rosso", "Popeyes", "Flower Child")
                            val streets = listOf("1200 W Plano Pkwy, Plano, TX", "7301 Lone Star Dr, Plano, TX", "6821 Coit Rd, Plano, TX")
                            val p = ((Random.nextDouble(3.5, 22.0) * 4.0).roundToInt() / 4.0)
                            val mi = ((Random.nextDouble(1.0, 15.0) * 10.0).roundToInt() / 10.0)
                            val min = Random.nextInt(10, 46)
                            val m = merchants.random()
                            val dir = streets.random()
                            launchOffer(
                                SimulatedOffer(p, mi, min, m, dir, "Aleatoria • $min min"),
                                "Aleatoria"
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4F46E5)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Aleatoria", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Lanzamiento continuo variado", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text("Cada $batchSeconds seg lanza una orden distinta", color = Color(0xFF9CA3AF), fontSize = 11.sp)
                    }
                    Switch(
                        checked = autoBatch,
                        onCheckedChange = { autoBatch = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF2563EB))
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(4, 6, 10).forEach { sec ->
                        Button(
                            onClick = { batchSeconds = sec },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (batchSeconds == sec) Color(0xFF2563EB) else Color(0xFF1F2937)
                            )
                        ) {
                            Text("${sec}s", fontSize = 11.sp)
                        }
                    }
                }

                Text(lastEvent, color = Color(0xFF4ADE80), fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }
        }

        val currentOffer = activeOffer
        if (currentOffer == null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Buscando ofertas...", fontSize = 19.sp, fontWeight = FontWeight.Black, color = Color.Black)
                    Text("Usa los botones de arriba para lanzar una orden y probar el autoclick.", fontSize = 13.sp, color = Color.DarkGray)
                }
            }
        } else if (step2Decline) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("Confirmación de rechazo (Capa 2)", color = Color(0xFFDC2626), fontWeight = FontWeight.Black, fontSize = 13.sp)
                    Text("¿Confirmas que quieres rechazar esta oferta?", fontSize = 19.sp, fontWeight = FontWeight.Black, color = Color.Black)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, Color(0xFFD1D5DB), RoundedCornerShape(12.dp))
                            .padding(14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("$ar% → ${(ar - 1).coerceAtLeast(0)}%", fontSize = 22.sp, fontWeight = FontWeight.Black, color = Color(0xFFDC2626))
                    }
                    Button(
                        onClick = {
                            ar = (ar - 1).coerceAtLeast(0)
                            activeOffer = null
                            step2Decline = false
                            lastEvent = "Rechazo confirmado en Capa 2."
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .semantics { contentDescription = "rechazar oferta" },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                        shape = RoundedCornerShape(26.dp)
                    ) {
                        Text("Rechazar oferta • 0:${String.format("%02d", countdown)}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                }
            }
        } else {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .background(Color(0xFFFEE2E2), RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(currentOffer.badge, color = Color(0xFFDC2626), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = {
                                step2Decline = true
                                countdown = 15
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF3F4F6)),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.semantics { contentDescription = "rechazar" }
                        ) {
                            Text("Rechazar", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }

                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("$${"%.2f".format(currentOffer.payout)}", fontSize = 38.sp, fontWeight = FontWeight.Black, color = Color(0xFF2563EB))
                        Text("incl. propinas", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.DarkGray, modifier = Modifier.padding(bottom = 6.dp))
                    }

                    Text(
                        "${"%.1f".format(currentOffer.miles)} mi • ${currentOffer.minutes} min",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.Black
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, Color(0xFFE5E7EB), RoundedCornerShape(14.dp))
                            .padding(14.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(modifier = Modifier.size(22.dp).clip(CircleShape).background(Color(0xFFDC2626)), contentAlignment = Alignment.Center) {
                                    Text("1", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                Column {
                                    Text(currentOffer.merchant, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = Color.Black)
                                    Text("Recogida en tienda", fontSize = 11.sp, color = Color.Gray)
                                }
                            }
                            HorizontalDivider(color = Color(0xFFE5E7EB))
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(modifier = Modifier.size(22.dp).clip(CircleShape).background(Color.Black), contentAlignment = Alignment.Center) {
                                    Text("2", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                Column {
                                    Text(currentOffer.address, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.DarkGray)
                                    Text("Entrega al cliente", fontSize = 11.sp, color = Color.Gray)
                                }
                            }
                        }
                    }

                    Button(
                        onClick = {
                            activeOffer = null
                            step2Decline = false
                            lastEvent = "Orden aceptada en simulador."
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .semantics { contentDescription = "aceptar" },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                        shape = RoundedCornerShape(26.dp)
                    ) {
                        Text("Aceptar • 0:${String.format("%02d", countdown)}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                }
            }
        }
    }
}
KTEOF

log_green "[6/6] Actualizando DashPilotScreen (valores escritos + interruptores individuales), MainActivity y Manifest..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt
package com.dashpilotauto.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ListAlt
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.data.AppPrefs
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

@Composable
fun DashPilotScreen(
    onOpenAccessibilitySettings: () -> Unit,
    onRequestOverlayAndStartBubble: () -> Unit
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        AppPrefs.init(context)
    }

    var section by remember { mutableStateOf(ClassicSection.FILTROS_AR) }
    var menuExpanded by remember { mutableStateOf(false) }

    val bubbleState by AppPrefs.bubbleState.collectAsState()
    val historyList by AppPrefs.historyRecords.collectAsState()

    val acceptedSum = remember(historyList) { historyList.filter { it.accepted }.sumOf { it.payout } }
    val rejectedSum = remember(historyList) { historyList.filter { !it.accepted }.sumOf { it.payout } }
    val acceptedCount = remember(historyList) { historyList.count { it.accepted } }
    val rejectedCount = remember(historyList) { historyList.count { !it.accepted } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0E17))
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("DashPilotAuto • v3.4.0", color = Color.White, fontWeight = FontWeight.Black, fontSize = 18.sp)
                        Text("Sección: ${section.title}", color = Color(0xFF60A5FA), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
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

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onOpenAccessibilitySettings,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                    ) {
                        Text("Accesibilidad", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = onRequestOverlayAndStartBubble,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                    ) {
                        Text("Iniciar Burbuja", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        BubbleExpandableCard(
            state = bubbleState,
            onToggleExpand = { AppPrefs.setBubbleExpanded(!bubbleState.expanded) },
            onForceScan = { AppPrefs.requestImmediateScan() },
            onClearOffer = { AppPrefs.clearBubbleOffer() }
        )

        when (section) {
            ClassicSection.FILTROS_AR -> FiltersAndArTypedSection()
            ClassicSection.HISTORIAL -> OrderHistorySection(
                records = historyList,
                acceptedSum = acceptedSum,
                rejectedSum = rejectedSum,
                acceptedCount = acceptedCount,
                rejectedCount = rejectedCount,
                onClear = { AppPrefs.clearHistory(context) }
            )
            ClassicSection.SIMULADOR -> NativeDasherSimulatorTab()
            ClassicSection.INICIO -> {
                SummaryTotalsBanner(acceptedSum, rejectedSum, acceptedCount, rejectedCount)
                FiltersAndArTypedSection()
            }
        }
    }
}

@Composable
private fun BubbleExpandableCard(
    state: com.dashpilotauto.app.data.BubbleLiveOfferState,
    onToggleExpand: () -> Unit,
    onForceScan: () -> Unit,
    onClearOffer: () -> Unit
) {
    val verdictColor = when {
        state.verdict.contains("ACEPT", true) -> Color(0xFF16A34A)
        state.verdict.contains("RECHAZ", true) -> Color(0xFFDC2626)
        else -> Color(0xFF2563EB)
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, verdictColor.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleExpand() },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(verdictColor))
                    Text("Lectura en Vivo • ${state.phase} • ${state.verdict}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                Icon(
                    imageVector = if (state.expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = "Desplegar",
                    tint = Color.White
                )
            }

            AnimatedVisibility(visible = state.expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HorizontalDivider(color = Color(0xFF1F2937))
                    Text("Tienda: ${state.merchant}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text("Dirección: ${state.address}", color = Color(0xFFD1D5DB), fontSize = 12.sp)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Precio: $${"%.2f".format(state.payout)}", color = Color(0xFF4ADE80), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text("Millas: ${"%.1f".format(state.miles)} mi", color = Color(0xFF93C5FD), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text("Tiempo: ${state.minutes} min", color = Color(0xFFFBBF24), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                    Text("Detalle: ${state.statusSummary}", color = Color(0xFFE5E7EB), fontSize = 12.sp)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(onClick = onForceScan) {
                            Text("Leer orden ahora", color = Color(0xFF60A5FA), fontSize = 12.sp)
                        }
                        TextButton(onClick = onClearOffer) {
                            Text("Limpiar", color = Color(0xFF9CA3AF), fontSize = 12.sp)
                        }
                    }
                }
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
    var autoNav by remember { mutableStateOf(AppPrefs.isAutoNavEnabled(context)) }
    var dismissPopups by remember { mutableStateOf(AppPrefs.isDismissPopupsEnabled(context)) }
    var trapPenaltyOn by remember { mutableStateOf(AppPrefs.isTrapPenaltyEnabled(context)) }
    var trapPenaltyText by remember { mutableStateOf("%.2f".format(AppPrefs.getTrapPenaltyAmount(context))) }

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
        AppPrefs.setAutoNavEnabled(context, autoNav)
        AppPrefs.setDismissPopupsEnabled(context, dismissPopups)
        AppPrefs.setTrapPenaltyEnabled(context, trapPenaltyOn)
        trapPenaltyText.replace(",", ".").toFloatOrNull()?.let { AppPrefs.setTrapPenaltyAmount(context, it) }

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

        AppPrefs.setMinArFilterEnabled(context, minArOn)
        minArText.trim().toIntOrNull()?.let { AppPrefs.setMinAr(context, it) }

        AppPrefs.setStep1DelayEnabled(context, step1DelayOn)
        step1DelayText.trim().toIntOrNull()?.let { AppPrefs.setActionDelay(context, it) }

        AppPrefs.setStep2DelayEnabled(context, step2DelayOn)
        step2DelayText.trim().toIntOrNull()?.let { AppPrefs.setStep2Delay(context, it) }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Filtros y AR • Interruptores y Valores Escritos", color = Color.White, fontWeight = FontWeight.Black, fontSize = 16.sp)

            ToggleOnlyRow("Auto-Aceptar orden", autoAccept, Color(0xFF16A34A)) {
                autoAccept = it; applyTypedConfig()
            }
            ToggleOnlyRow("Auto-Rechazar (Capa 1)", autoReject1, Color(0xFFDC2626)) {
                autoReject1 = it; applyTypedConfig()
            }
            ToggleOnlyRow("Confirmar rechazo (Capa 2)", autoReject2, Color(0xFFDC2626)) {
                autoReject2 = it; applyTypedConfig()
            }
            ToggleOnlyRow("Auto-Navegación (Maps al aceptar)", autoNav, Color(0xFF2563EB)) {
                autoNav = it; applyTypedConfig()
            }
            ToggleOnlyRow("Cerrar pop-ups molestos", dismissPopups, Color(0xFF2563EB)) {
                dismissPopups = it; applyTypedConfig()
            }

            HorizontalDivider(color = Color(0xFF1F2937))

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
            TypedFilterRow("AR mínimo (%)", minArText, minArOn, KeyboardType.Number,
                onValueChange = { minArText = it },
                onToggle = { minArOn = it; applyTypedConfig() }
            )
            TypedFilterRow("Descuento tienda trampa ($)", trapPenaltyText, trapPenaltyOn, KeyboardType.Decimal,
                onValueChange = { trapPenaltyText = it },
                onToggle = { trapPenaltyOn = it; applyTypedConfig() }
            )

            HorizontalDivider(color = Color(0xFF1F2937))

            TypedFilterRow("Espera Capa 1 (seg)", step1DelayText, step1DelayOn, KeyboardType.Number,
                onValueChange = { step1DelayText = it },
                onToggle = { step1DelayOn = it; applyTypedConfig() }
            )
            TypedFilterRow("Espera Capa 2 (seg)", step2DelayText, step2DelayOn, KeyboardType.Number,
                onValueChange = { step2DelayText = it },
                onToggle = { step2DelayOn = it; applyTypedConfig() }
            )

            Button(
                onClick = { applyTypedConfig() },
                modifier = Modifier.fillMaxWidth().height(46.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))
            ) {
                Text("Guardar y aplicar valores escritos", fontWeight = FontWeight.Bold, fontSize = 13.sp)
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

@Composable
private fun OrderHistorySection(
    records: List<OrderHistoryRecord>,
    acceptedSum: Double,
    rejectedSum: Double,
    acceptedCount: Int,
    rejectedCount: Int,
    onClear: () -> Unit
) {
    val formatter = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SummaryTotalsBanner(acceptedSum, rejectedSum, acceptedCount, rejectedCount)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.AutoMirrored.Rounded.ListAlt, contentDescription = null, tint = Color.White)
                Text("Historial del Automatizador (${records.size})", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
            if (records.isNotEmpty()) {
                TextButton(onClick = onClear) {
                    Text("Borrar historial", color = Color(0xFFF87171), fontSize = 12.sp)
                }
            }
        }

        if (records.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Aún no hay órdenes procesadas por el autoclick.",
                    color = Color(0xFF9CA3AF),
                    fontSize = 13.sp,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            records.forEach { item ->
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
                        Text(item.address, color = Color(0xFFD1D5DB), fontSize = 12.sp)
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
KTEOF

cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/MainActivity.kt
package com.dashpilotauto.app

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.service.FloatingOfferBubbleService
import com.dashpilotauto.app.ui.DashPilotScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppPrefs.init(applicationContext)
        setContent {
            MaterialTheme {
                DashPilotScreen(
                    onOpenAccessibilitySettings = {
                        try {
                            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        } catch (_: Exception) {}
                    },
                    onRequestOverlayAndStartBubble = {
                        if (!Settings.canDrawOverlays(this)) {
                            try {
                                val intent = Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:$packageName")
                                )
                                startActivity(intent)
                            } catch (_: Exception) {}
                        } else {
                            val svc = Intent(this, FloatingOfferBubbleService::class.java)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                startForegroundService(svc)
                            } else {
                                startService(svc)
                            }
                        }
                    }
                )
            }
        }
    }
}
KTEOF

python3 - <<'PYEOF'
from pathlib import Path

manifest = Path("app/src/main/AndroidManifest.xml")
if manifest.exists():
    txt = manifest.read_text(encoding="utf-8")
    if "SYSTEM_ALERT_WINDOW" not in txt:
        txt = txt.replace("<application", '<uses-permission android:name="android.permission.SYSTEM_ALERT_WINDOW" />\n    <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />\n    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_SPECIAL_USE" />\n\n    <application')
    if "FloatingOfferBubbleService" not in txt:
        service_decl = """        <service
            android:name=".service.FloatingOfferBubbleService"
            android:exported="false"
            android:foregroundServiceType="specialUse" />
"""
        txt = txt.replace("</application>", f"{service_decl}    </application>")
    manifest.write_text(txt, encoding="utf-8")
PYEOF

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
git commit -m "UPGRADE v3.4.0: Floating bubble without autoclick collision, typed filters with per-rule toggles, crash-free simulator with varied order launcher" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.4.0 LISTO"
log_green "=========================================================="
