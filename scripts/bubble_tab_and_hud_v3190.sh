#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/5] Actualizando versión a v3.19.0..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}3190", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.19.0{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/5] Añadiendo interruptores individuales de opciones y comandos de burbuja en AppPrefs..."
python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt")
txt = p.read_text(encoding="utf-8")

txt = txt.replace("dashpilot_prefs_v3140", "dashpilot_prefs_v3190")

if "_manualBubbleAction" not in txt:
    txt = txt.replace(
        "private val _pendingBubbleMessage = MutableStateFlow<String?>(null)\n    val pendingBubbleMessage: StateFlow<String?> = _pendingBubbleMessage.asStateFlow()",
        """private val _pendingBubbleMessage = MutableStateFlow<String?>(null)
    val pendingBubbleMessage: StateFlow<String?> = _pendingBubbleMessage.asStateFlow()

    private val _manualBubbleAction = MutableStateFlow<String?>(null)
    val manualBubbleAction: StateFlow<String?> = _manualBubbleAction.asStateFlow()"""
    )

bubble_cfg_funcs = """
    fun dispatchManualBubbleAction(action: String) {
        _manualBubbleAction.value = action
    }

    fun consumeManualBubbleAction(): String? {
        val act = _manualBubbleAction.value
        _manualBubbleAction.value = null
        return act
    }

    fun isBubbleShowTimeEnabled(c: Context) = prefs(c).getBoolean("bub_show_time", true)
    fun setBubbleShowTimeEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("bub_show_time", v).apply()

    fun isBubbleShowDpmEnabled(c: Context) = prefs(c).getBoolean("bub_show_dpm", true)
    fun setBubbleShowDpmEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("bub_show_dpm", v).apply()

    fun isBubbleShowMpmEnabled(c: Context) = prefs(c).getBoolean("bub_show_mpm", true)
    fun setBubbleShowMpmEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("bub_show_mpm", v).apply()

    fun isBubbleShowCustomerEnabled(c: Context) = prefs(c).getBoolean("bub_show_customer", true)
    fun setBubbleShowCustomerEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("bub_show_customer", v).apply()

    fun isBubbleCmdQuickMsgEnabled(c: Context) = prefs(c).getBoolean("bub_cmd_quick_msg", true)
    fun setBubbleCmdQuickMsgEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("bub_cmd_quick_msg", v).apply()

    fun isBubbleCmdAcceptEnabled(c: Context) = prefs(c).getBoolean("bub_cmd_accept", true)
    fun setBubbleCmdAcceptEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("bub_cmd_accept", v).apply()

    fun isBubbleCmdRejectEnabled(c: Context) = prefs(c).getBoolean("bub_cmd_reject", true)
    fun setBubbleCmdRejectEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("bub_cmd_reject", v).apply()

    fun isBubbleCmdSaveSnapEnabled(c: Context) = prefs(c).getBoolean("bub_cmd_save_snap", true)
    fun setBubbleCmdSaveSnapEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("bub_cmd_save_snap", v).apply()

    fun isBubbleCmdScanNowEnabled(c: Context) = prefs(c).getBoolean("bub_cmd_scan_now", true)
    fun setBubbleCmdScanNowEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("bub_cmd_scan_now", v).apply()
"""

if "isBubbleShowTimeEnabled" not in txt:
    txt = txt.replace(
        "    // Interruptores maestros (solo en Inicio)",
        bubble_cfg_funcs + "\n    // Interruptores maestros (solo en Inicio)"
    )

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[3/5] Conectando comandos manuales de burbuja (Aceptar / Rechazar / Mensaje Rápido) en DashPilotAccessibilityService..."
python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt")
txt = p.read_text(encoding="utf-8")

manual_cmd_block = """
        val manualCmd = AppPrefs.consumeManualBubbleAction()
        if (manualCmd != null) {
            when (manualCmd) {
                "ACCEPT" -> {
                    isActionLocked = true
                    runGestureWithoutBubbleCollision {
                        AutoAcceptRejectOptimizer.clickAcceptButton(root, this@DashPilotAccessibilityService)
                    }
                    awaitingStoreRouteAfterAccept = true
                    handler.postDelayed({ isActionLocked = false }, 500L)
                    return
                }
                "REJECT" -> {
                    isActionLocked = true
                    runGestureWithoutBubbleCollision {
                        AutoAcceptRejectOptimizer.clickRejectStepOne(root, this@DashPilotAccessibilityService)
                    }
                    handler.postDelayed({ isActionLocked = false }, 500L)
                    return
                }
            }
        }
"""

if "consumeManualBubbleAction" not in txt:
    txt = txt.replace(
        "        val texts = collectTexts(root)",
        manual_cmd_block + "\n        val texts = collectTexts(root)"
    )

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[4/5] Rediseñando burbuja flotante con métricas ($/mi, min/mi, tiempo, nombre del cliente) y comandos configurables..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt
package com.dashpilotauto.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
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
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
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
import com.dashpilotauto.app.data.AppThemeStyle
import com.dashpilotauto.app.data.BubbleExpandEffect
import com.dashpilotauto.app.data.QuickMessageTemplate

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

        AppPrefs.init(applicationContext)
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
            .setContentText("Métricas en vivo • Comandos configurables")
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

    private fun forceOverlayRefresh(passthrough: Boolean) {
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
            view.invalidate()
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

    private fun copyText(text: String) {
        try {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("DashPilot Mensaje", text))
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
                val templates by AppPrefs.messageTemplates.collectAsState()
                val dynVarsOn by AppPrefs.dynamicVarsEnabledFlow.collectAsState()
                val activeCust by AppPrefs.activeCustomerName.collectAsState()
                val activeStore by AppPrefs.activeStoreName.collectAsState()
                val currentTheme by AppPrefs.themeStyleFlow.collectAsState()
                val currentEffect by AppPrefs.bubbleEffectFlow.collectAsState()

                var autoMsgOn by remember { mutableStateOf(AppPrefs.isAutoMessagesMasterEnabled(applicationContext)) }

                val showTime = AppPrefs.isBubbleShowTimeEnabled(applicationContext)
                val showDpm = AppPrefs.isBubbleShowDpmEnabled(applicationContext)
                val showMpm = AppPrefs.isBubbleShowMpmEnabled(applicationContext)
                val showCustomer = AppPrefs.isBubbleShowCustomerEnabled(applicationContext)
                val cmdQuickMsg = AppPrefs.isBubbleCmdQuickMsgEnabled(applicationContext)
                val cmdAccept = AppPrefs.isBubbleCmdAcceptEnabled(applicationContext)
                val cmdReject = AppPrefs.isBubbleCmdRejectEnabled(applicationContext)
                val cmdSaveSnap = AppPrefs.isBubbleCmdSaveSnapEnabled(applicationContext)
                val cmdScanNow = AppPrefs.isBubbleCmdScanNowEnabled(applicationContext)

                LaunchedEffect(passthrough, currentTheme, currentEffect, bubbleState.expanded) {
                    forceOverlayRefresh(passthrough)
                }

                HudOfferBubbleOverlay(
                    state = bubbleState,
                    theme = currentTheme,
                    expandEffect = currentEffect,
                    templates = templates,
                    autoMessagesEnabled = autoMsgOn,
                    dynamicVarsEnabled = dynVarsOn,
                    activeCustomer = activeCust,
                    activeStore = activeStore,
                    showTime = showTime,
                    showDpm = showDpm,
                    showMpm = showMpm,
                    showCustomer = showCustomer,
                    cmdQuickMsg = cmdQuickMsg,
                    cmdAccept = cmdAccept,
                    cmdReject = cmdReject,
                    cmdSaveSnap = cmdSaveSnap,
                    cmdScanNow = cmdScanNow,
                    onToggleAutoMessages = { next ->
                        autoMsgOn = next
                        AppPrefs.setAutoMessagesMasterEnabled(applicationContext, next)
                    },
                    onToggleDynamicVars = { next ->
                        AppPrefs.setDynamicVarsEnabled(applicationContext, next)
                    },
                    onSendQuickMessage = { msg ->
                        val resolved = AppPrefs.formatMessageForCurrentContext(applicationContext, msg.body)
                        copyText(resolved)
                        AppPrefs.queueBubbleManualMessage(resolved)
                    },
                    onTriggerAccept = { AppPrefs.dispatchManualBubbleAction("ACCEPT") },
                    onTriggerReject = { AppPrefs.dispatchManualBubbleAction("REJECT") },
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
private fun HudOfferBubbleOverlay(
    state: com.dashpilotauto.app.data.BubbleLiveOfferState,
    theme: AppThemeStyle,
    expandEffect: BubbleExpandEffect,
    templates: List<QuickMessageTemplate>,
    autoMessagesEnabled: Boolean,
    dynamicVarsEnabled: Boolean,
    activeCustomer: String,
    activeStore: String,
    showTime: Boolean,
    showDpm: Boolean,
    showMpm: Boolean,
    showCustomer: Boolean,
    cmdQuickMsg: Boolean,
    cmdAccept: Boolean,
    cmdReject: Boolean,
    cmdSaveSnap: Boolean,
    cmdScanNow: Boolean,
    onToggleAutoMessages: (Boolean) -> Unit,
    onToggleDynamicVars: (Boolean) -> Unit,
    onSendQuickMessage: (QuickMessageTemplate) -> Unit,
    onTriggerAccept: () -> Unit,
    onTriggerReject: () -> Unit,
    onToggleExpand: () -> Unit,
    onMinimize: () -> Unit,
    onForceScan: () -> Unit,
    onSaveSnapshot: () -> Unit,
    onDisableBubble: () -> Unit,
    onDrag: (Float, Float) -> Unit
) {
    var bubbleTab by remember { mutableStateOf(0) } // 0 = Oferta, 1 = Mensajes

    val dpm = if (state.miles > 0.05) state.payout / state.miles else 0.0
    val mpm = if (state.miles > 0.05 && state.minutes > 0) state.minutes.toDouble() / state.miles else 0.0
    val customerDisplay = activeCustomer.ifBlank { "Sin detectar" }

    val statusColor = when {
        state.verdict.contains("ACEPT", true) -> Color(0xFF16A34A)
        state.verdict.contains("RECHAZ", true) -> Color(0xFFDC2626)
        else -> theme.primaryAccent
    }

    val containerModifier = Modifier.pointerInput(Unit) {
        detectDragGestures { change, dragAmount ->
            change.consume()
            onDrag(dragAmount.x, dragAmount.y)
        }
    }

    val bubblePill: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(24.dp))
                .background(theme.cardSurface.copy(alpha = 0.96f))
                .border(2.dp, statusColor, RoundedCornerShape(24.dp))
                .clickable { onToggleExpand() }
                .padding(horizontal = 11.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(statusColor))
            Text(
                text = if (state.hasOffer && state.payout > 0.0) "$${"%.2f".format(state.payout)}" else "DP",
                color = theme.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Black
            )
            Icon(
                imageVector = if (state.expanded) Icons.Rounded.KeyboardArrowLeft else Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = theme.secondaryAccent,
                modifier = Modifier.size(16.dp)
            )
        }
    }

    val expandedPanel: @Composable () -> Unit = {
        val enterAnim = when (expandEffect) {
            BubbleExpandEffect.RIGHT_BANNER -> expandHorizontally(expandFrom = Alignment.Start) + fadeIn()
            BubbleExpandEffect.EXPAND_DOWN -> expandVertically(expandFrom = Alignment.Top) + fadeIn()
            BubbleExpandEffect.COMPACT_PANEL -> fadeIn()
        }
        val exitAnim = when (expandEffect) {
            BubbleExpandEffect.RIGHT_BANNER -> shrinkHorizontally(shrinkTowards = Alignment.Start) + fadeOut()
            BubbleExpandEffect.EXPAND_DOWN -> shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut()
            BubbleExpandEffect.COMPACT_PANEL -> fadeOut()
        }

        AnimatedVisibility(
            visible = state.expanded,
            enter = enterAnim,
            exit = exitAnim
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = theme.cardSurface.copy(alpha = 0.98f)),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .width(296.dp)
                    .border(2.dp, theme.primaryAccent.copy(alpha = 0.85f), RoundedCornerShape(20.dp))
            ) {
                Column(modifier = Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Surface(
                                color = if (bubbleTab == 0) theme.primaryAccent else theme.elevatedSurface,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.clickable { bubbleTab = 0 }
                            ) {
                                Text(
                                    "Oferta",
                                    color = theme.textPrimary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            if (cmdQuickMsg) {
                                Surface(
                                    color = if (bubbleTab == 1) theme.secondaryAccent else theme.elevatedSurface,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.clickable { bubbleTab = 1 }
                                ) {
                                    Text(
                                        "Mensajes",
                                        color = theme.textPrimary,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (cmdSaveSnap) {
                                Icon(
                                    imageVector = Icons.Rounded.BookmarkAdd,
                                    contentDescription = "Guardar",
                                    tint = theme.secondaryAccent,
                                    modifier = Modifier.size(17.dp).clickable { onSaveSnapshot() }
                                )
                            }
                            if (cmdScanNow) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Leer",
                                    tint = theme.primaryAccent,
                                    modifier = Modifier.size(17.dp).clickable { onForceScan() }
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.Remove,
                                contentDescription = "Minimizar",
                                tint = Color(0xFFFBBF24),
                                modifier = Modifier.size(17.dp).clickable { onMinimize() }
                            )
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Cerrar",
                                tint = Color(0xFFF87171),
                                modifier = Modifier.size(17.dp).clickable { onDisableBubble() }
                            )
                        }
                    }

                    if (bubbleTab == 0) {
                        Text(
                            text = "Oferta: $${"%.2f".format(state.payout)} • ${"%.1f".format(state.miles)} mi",
                            color = theme.textPrimary,
                            fontWeight = FontWeight.Black,
                            fontSize = 13.sp
                        )
                        Text(
                            text = "Tienda: ${activeStore.ifBlank { state.merchant }}",
                            color = theme.textSecondary,
                            fontSize = 11.sp,
                            maxLines = 1
                        )
                        if (showCustomer) {
                            Text(
                                text = "Cliente: $customerDisplay",
                                color = theme.secondaryAccent,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                maxLines = 1
                            )
                        }

                        // Fila de métricas: Tiempo, $/mi y min/mi
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (showTime) {
                                Surface(
                                    color = theme.elevatedSurface,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = "${state.minutes} min",
                                        color = Color(0xFFFBBF24),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            if (showDpm) {
                                Surface(
                                    color = theme.elevatedSurface,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = "$${"%.2f".format(dpm)}/mi",
                                        color = Color(0xFF4ADE80),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            if (showMpm) {
                                Surface(
                                    color = theme.elevatedSurface,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = "${"%.1f".format(mpm)}m/mi",
                                        color = theme.secondaryAccent,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        if (cmdQuickMsg || cmdAccept || cmdReject) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (cmdQuickMsg) {
                                    Surface(
                                        color = theme.elevatedSurface,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .border(1.dp, theme.borderColor, RoundedCornerShape(10.dp))
                                            .clickable { bubbleTab = 1 }
                                    ) {
                                        Text(
                                            text = "Mensaje Rápido",
                                            color = theme.textPrimary,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(vertical = 6.dp, horizontal = 6.dp)
                                        )
                                    }
                                }
                                if (cmdAccept) {
                                    Surface(
                                        color = Color(0xFF052E16),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .border(1.dp, Color(0xFF22C55E), RoundedCornerShape(10.dp))
                                            .clickable { onTriggerAccept() }
                                    ) {
                                        Text(
                                            text = "Aceptar",
                                            color = Color(0xFF4ADE80),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Black,
                                            modifier = Modifier.padding(vertical = 6.dp, horizontal = 8.dp)
                                        )
                                    }
                                }
                                if (cmdReject) {
                                    Surface(
                                        color = Color(0xFF450A0A),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .border(1.dp, Color(0xFFEF4444), RoundedCornerShape(10.dp))
                                            .clickable { onTriggerReject() }
                                    ) {
                                        Text(
                                            text = "Rechazar",
                                            color = Color(0xFFF87171),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Black,
                                            modifier = Modifier.padding(vertical = 6.dp, horizontal = 8.dp)
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Envío auto por etapa", color = theme.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Switch(
                                checked = autoMessagesEnabled,
                                onCheckedChange = onToggleAutoMessages,
                                modifier = Modifier.height(22.dp),
                                colors = SwitchDefaults.colors(checkedTrackColor = theme.secondaryAccent)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (dynamicVarsEnabled) "Vars: ${activeCustomer.ifBlank { "Auto" }}" else "Vars: Off",
                                color = theme.textSecondary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Switch(
                                checked = dynamicVarsEnabled,
                                onCheckedChange = onToggleDynamicVars,
                                modifier = Modifier.height(20.dp),
                                colors = SwitchDefaults.colors(checkedTrackColor = theme.primaryAccent)
                            )
                        }
                        templates.take(4).forEach { msg ->
                            Surface(
                                color = theme.elevatedSurface,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, theme.borderColor.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                                    .clickable { onSendQuickMessage(msg) }
                            ) {
                                Column(modifier = Modifier.padding(7.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(msg.title, color = theme.secondaryAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        Text("Enviar / Copiar", color = Color(0xFF4ADE80), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Text(msg.body, color = theme.textPrimary, fontSize = 10.sp, maxLines = 2)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (expandEffect == BubbleExpandEffect.EXPAND_DOWN) {
        Column(
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = containerModifier
        ) {
            bubblePill()
            expandedPanel()
        }
    } else {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = containerModifier
        ) {
            bubblePill()
            expandedPanel()
        }
    }
}
KTEOF

log_green "[5/5] Creando pestaña 'Burbuja' con interruptores individuales por opción y comando, y registrándola en DashPilotScreen..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/BubbleTabSection.kt
package com.dashpilotauto.app.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BubbleChart
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.data.AppThemeStyle
import com.dashpilotauto.app.data.BubbleExpandEffect

@Composable
fun BubbleTabSection(theme: AppThemeStyle? = null) {
    val context = LocalContext.current
    val flowTheme by AppPrefs.themeStyleFlow.collectAsState()
    val uiTheme = theme ?: flowTheme
    val selectedEffect by AppPrefs.bubbleEffectFlow.collectAsState()

    var showTime by remember { mutableStateOf(AppPrefs.isBubbleShowTimeEnabled(context)) }
    var showDpm by remember { mutableStateOf(AppPrefs.isBubbleShowDpmEnabled(context)) }
    var showMpm by remember { mutableStateOf(AppPrefs.isBubbleShowMpmEnabled(context)) }
    var showCustomer by remember { mutableStateOf(AppPrefs.isBubbleShowCustomerEnabled(context)) }

    var cmdQuickMsg by remember { mutableStateOf(AppPrefs.isBubbleCmdQuickMsgEnabled(context)) }
    var cmdAccept by remember { mutableStateOf(AppPrefs.isBubbleCmdAcceptEnabled(context)) }
    var cmdReject by remember { mutableStateOf(AppPrefs.isBubbleCmdRejectEnabled(context)) }
    var cmdSaveSnap by remember { mutableStateOf(AppPrefs.isBubbleCmdSaveSnapEnabled(context)) }
    var cmdScanNow by remember { mutableStateOf(AppPrefs.isBubbleCmdScanNowEnabled(context)) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            colors = CardDefaults.cardColors(containerColor = uiTheme.cardSurface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, uiTheme.borderColor, RoundedCornerShape(18.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.BubbleChart, contentDescription = null, tint = uiTheme.primaryAccent)
                    Text("Datos Visibles en la Burbuja", color = uiTheme.textPrimary, fontWeight = FontWeight.Black, fontSize = 15.sp)
                }

                BubbleIndividualSwitch("Mostrar tiempo (min)", showTime, uiTheme) {
                    showTime = it; AppPrefs.setBubbleShowTimeEnabled(context, it)
                }
                BubbleIndividualSwitch("Mostrar precio por milla ($/mi)", showDpm, uiTheme) {
                    showDpm = it; AppPrefs.setBubbleShowDpmEnabled(context, it)
                }
                BubbleIndividualSwitch("Mostrar minutos por milla (min/mi)", showMpm, uiTheme) {
                    showMpm = it; AppPrefs.setBubbleShowMpmEnabled(context, it)
                }
                BubbleIndividualSwitch("Mostrar nombre del cliente", showCustomer, uiTheme) {
                    showCustomer = it; AppPrefs.setBubbleShowCustomerEnabled(context, it)
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = uiTheme.cardSurface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, uiTheme.borderColor, RoundedCornerShape(18.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Tune, contentDescription = null, tint = uiTheme.secondaryAccent)
                    Text("Comandos Ejecutables desde la Burbuja", color = uiTheme.textPrimary, fontWeight = FontWeight.Black, fontSize = 15.sp)
                }

                BubbleIndividualSwitch("Comando: Mensaje Rápido", cmdQuickMsg, uiTheme) {
                    cmdQuickMsg = it; AppPrefs.setBubbleCmdQuickMsgEnabled(context, it)
                }
                BubbleIndividualSwitch("Comando: Aceptar orden", cmdAccept, uiTheme) {
                    cmdAccept = it; AppPrefs.setBubbleCmdAcceptEnabled(context, it)
                }
                BubbleIndividualSwitch("Comando: Rechazar orden", cmdReject, uiTheme) {
                    cmdReject = it; AppPrefs.setBubbleCmdRejectEnabled(context, it)
                }
                BubbleIndividualSwitch("Comando: Guardar lectura", cmdSaveSnap, uiTheme) {
                    cmdSaveSnap = it; AppPrefs.setBubbleCmdSaveSnapEnabled(context, it)
                }
                BubbleIndividualSwitch("Comando: Escanear pantalla ahora", cmdScanNow, uiTheme) {
                    cmdScanNow = it; AppPrefs.setBubbleCmdScanNowEnabled(context, it)
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = uiTheme.cardSurface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, uiTheme.borderColor, RoundedCornerShape(18.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Efecto de Desplegamiento", color = uiTheme.textPrimary, fontWeight = FontWeight.Black, fontSize = 15.sp)
                BubbleExpandEffect.entries.forEach { effect ->
                    val active = selectedEffect == effect
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { AppPrefs.setBubbleExpandEffect(context, effect) }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(effect.title, color = uiTheme.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text(effect.description, color = uiTheme.textSecondary, fontSize = 11.sp)
                        }
                        RadioButton(
                            selected = active,
                            onClick = { AppPrefs.setBubbleExpandEffect(context, effect) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BubbleIndividualSwitch(
    label: String,
    checked: Boolean,
    theme: AppThemeStyle,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = theme.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF16A34A))
        )
    }
}
KTEOF

python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
txt = p.read_text(encoding="utf-8")

txt = txt.replace("DashPilotAuto • v3.18.0", "DashPilotAuto • v3.19.0")

if 'BURBUJA("Burbuja"' not in txt:
    txt = txt.replace(
        '    TEMAS("Temas", "Temas", Icons.Rounded.Palette),',
        '    BURBUJA("Burbuja", "Burbuja", Icons.Rounded.BubbleChart),\n    TEMAS("Temas", "Temas", Icons.Rounded.Palette),'
    )
    txt = txt.replace(
        '            AppMenuTab.TEMAS -> {\n                item { ThemesTabSection(theme) }\n            }',
        '            AppMenuTab.BURBUJA -> {\n                item { BubbleTabSection(theme) }\n            }\n            AppMenuTab.TEMAS -> {\n                item { ThemesTabSection(theme) }\n            }'
    )
    p.write_text(txt, encoding="utf-8")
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
git commit -m "V3.19.0: Added Burbuja tab with individual command/metric switches, HUD offer bubble with time/$/mi/min/mi/customer, keeping 3x3 grid" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.19.0 COMPILADO"
log_green "=========================================================="
