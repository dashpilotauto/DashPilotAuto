#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/5] Actualizando versión a v3.5.0..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}350", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.5.0{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/5] Actualizando AppPrefs con estado de burbuja activa y lectura guardada..."
mkdir -p app/src/main/java/com/dashpilotauto/app/data

cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt
package com.dashpilotauto.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

object AppPrefs {
    private const val PREFS = "dashpilot_prefs_v350"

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

    fun init(context: Context) {
        _bubbleEnabledFlow.value = isBubbleEnabled(context)
        loadHistory(context)
        loadSavedBubbleSnapshots(context)
    }

    fun requestImmediateScan() {
        _manualScanTrigger.value = System.currentTimeMillis()
    }

    fun setBubbleTouchPassthrough(passthrough: Boolean) {
        _bubbleTouchPassthrough.value = passthrough
    }

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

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

    fun isAutoNavEnabled(c: Context) = prefs(c).getBoolean("auto_nav", false)
    fun setAutoNavEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("auto_nav", v).apply()

    fun isDismissPopupsEnabled(c: Context) = prefs(c).getBoolean("dismiss_popups", true)
    fun setDismissPopupsEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("dismiss_popups", v).apply()

    fun isTrapPenaltyEnabled(c: Context) = prefs(c).getBoolean("trap_penalty_enabled", true)
    fun setTrapPenaltyEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("trap_penalty_enabled", v).apply()

    fun getTrapPenaltyAmount(c: Context) = prefs(c).getFloat("trap_penalty_amount", 3.0f)
    fun setTrapPenaltyAmount(c: Context, v: Float) = prefs(c).edit().putFloat("trap_penalty_amount", v.coerceAtLeast(0f)).apply()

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

    fun saveCurrentBubbleSnapshot(context: Context) {
        val current = _bubbleState.value
        val updated = listOf(current) + _savedBubbleSnapshots.value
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

log_green "[3/5] Actualizando FloatingOfferBubbleService con despliegue hacia la derecha tipo banner y guardado de lectura..."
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
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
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
import kotlin.math.abs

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
            .setContentText("Banner lateral en vivo sin interrumpir el autoclick")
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
            x = 12
            y = 210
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
                    onForceScan = { AppPrefs.requestImmediateScan() },
                    onSaveSnapshot = { AppPrefs.saveCurrentBubbleSnapshot(applicationContext) },
                    onDisableBubble = {
                        AppPrefs.setBubbleEnabled(applicationContext, false)
                        stopSelf()
                    }
                )
            }
        }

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
                    if (abs(dx) > 5f || abs(dy) > 5f) {
                        lastRawX = event.rawX
                        lastRawY = event.rawY
                        val p = bubbleLayoutParams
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
private fun RightBannerBubbleOverlay(
    state: com.dashpilotauto.app.data.BubbleLiveOfferState,
    onToggleExpand: () -> Unit,
    onForceScan: () -> Unit,
    onSaveSnapshot: () -> Unit,
    onDisableBubble: () -> Unit
) {
    val accent = when {
        state.verdict.contains("ACEPT", true) -> Color(0xFF16A34A)
        state.verdict.contains("RECHAZ", true) -> Color(0xFFDC2626)
        else -> Color(0xFF2563EB)
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Burbuja anclada a la izquierda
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
                text = if (state.hasOffer) "$${"%.2f".format(state.payout)}" else "DP",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Black
            )
            Icon(
                imageVector = if (state.expanded) Icons.Rounded.ChevronLeft else Icons.Rounded.ChevronRight,
                contentDescription = "Desplegar hacia la derecha",
                tint = Color.White,
                modifier = Modifier.size(16.dp)
            )
        }

        // Banner desplegable hacia la derecha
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

log_green "[4/5] Actualizando DashPilotScreen con interruptor de burbuja y lecturas guardadas..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt
package com.dashpilotauto.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
    onToggleBubbleService: (Boolean) -> Unit
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        AppPrefs.init(context)
    }

    var section by remember { mutableStateOf(ClassicSection.FILTROS_AR) }
    var menuExpanded by remember { mutableStateOf(false) }

    val bubbleEnabled by AppPrefs.bubbleEnabledFlow.collectAsState()
    val bubbleState by AppPrefs.bubbleState.collectAsState()
    val savedSnapshots by AppPrefs.savedBubbleSnapshots.collectAsState()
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
                        Text("DashPilotAuto • v3.5.0", color = Color.White, fontWeight = FontWeight.Black, fontSize = 18.sp)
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Burbuja flotante (banner lateral)", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text(
                            if (bubbleEnabled) "Activa • Despliega a la derecha sin bloquear toques" else "Desactivada",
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

        SavedBubbleReadsCard(
            currentState = bubbleState,
            snapshots = savedSnapshots,
            onSaveSnapshot = { AppPrefs.saveCurrentBubbleSnapshot(context) },
            onClearSnapshots = { AppPrefs.clearSavedBubbleSnapshots(context) }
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
private fun SavedBubbleReadsCard(
    currentState: com.dashpilotauto.app.data.BubbleLiveOfferState,
    snapshots: List<com.dashpilotauto.app.data.BubbleLiveOfferState>,
    onSaveSnapshot: () -> Unit,
    onClearSnapshots: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Lectura en Burbuja y Guardadas (${snapshots.size})", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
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

            Text(
                text = "Actual: ${currentState.merchant} • $${"%.2f".format(currentState.payout)} • ${"%.1f".format(currentState.miles)} mi • ${currentState.minutes} min (${currentState.verdict})",
                color = Color(0xFFD1D5DB),
                fontSize = 12.sp
            )

            snapshots.take(5).forEach { snap ->
                Text(
                    text = "• ${snap.merchant} | ${snap.address} | $${"%.2f".format(snap.payout)} | ${"%.1f".format(snap.miles)} mi | ${snap.minutes}m [${snap.verdict}]",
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
                    onToggleBubbleService = { enabled ->
                        val svc = Intent(this, FloatingOfferBubbleService::class.java)
                        if (enabled) {
                            if (!Settings.canDrawOverlays(this)) {
                                AppPrefs.setBubbleEnabled(applicationContext, false)
                                try {
                                    val intent = Intent(
                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        Uri.parse("package:$packageName")
                                    )
                                    startActivity(intent)
                                } catch (_: Exception) {}
                            } else {
                                AppPrefs.setBubbleEnabled(applicationContext, true)
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    startForegroundService(svc)
                                } else {
                                    startService(svc)
                                }
                            }
                        } else {
                            AppPrefs.setBubbleEnabled(applicationContext, false)
                            stopService(svc)
                        }
                    }
                )
            }
        }
    }
}
KTEOF

log_green "[5/5] Compilando APK v3.5.0 e instalando..."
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
git commit -m "BANNER BUBBLE v3.5.0: Right-expanding banner bubble, non-blocking touch passthrough, app toggle, and saved snapshots" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.5.0 COMPILADO"
log_green "=========================================================="
