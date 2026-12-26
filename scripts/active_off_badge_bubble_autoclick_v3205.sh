#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/4] Actualizando versión a v3.20.5..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}3205", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.20.5{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/4] Mejorando claridad visual de ACTIVO / APAGADO en DashPilotScreen.kt..."
python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
txt = p.read_text(encoding="utf-8")

txt = txt.replace("DashPilotAuto • v3.20.4", "DashPilotAuto • v3.20.5")

old_circle = """@Composable
private fun CenteredMasterCircleSwitch(
    theme: AppThemeStyle,
    isActive: Boolean,
    onToggleMaster: (Boolean) -> Unit
) {
    val circleBg = if (isActive) Color(0xFF052E16) else Color(0xFF450A0A)
    val circleBorder = if (isActive) Color(0xFF22C55E) else Color(0xFFEF4444)
    val labelText = if (isActive) "ENCENDER" else "STOP"
    val labelColor = if (isActive) Color(0xFF4ADE80) else Color(0xFFF87171)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Surface(
            color = circleBg,
            shape = CircleShape,
            modifier = Modifier
                .size(92.dp)
                .border(3.dp, circleBorder, CircleShape)
                .clickable { onToggleMaster(!isActive) }
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = if (isActive) Icons.Rounded.PowerSettingsNew else Icons.Rounded.StopCircle,
                    contentDescription = labelText,
                    tint = labelColor,
                    modifier = Modifier.size(30.dp)
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = labelText,
                    color = labelColor,
                    fontWeight = FontWeight.Black,
                    fontSize = 11.sp
                )
            }
        }
        Text(
            text = if (isActive) "Funciones y burbuja activas" else "Todas las funciones y burbuja detenidas",
            color = theme.textSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}"""

new_circle = """@Composable
private fun CenteredMasterCircleSwitch(
    theme: AppThemeStyle,
    isActive: Boolean,
    onToggleMaster: (Boolean) -> Unit
) {
    val circleBg = if (isActive) Color(0xFF052E16) else Color(0xFF450A0A)
    val circleBorder = if (isActive) Color(0xFF22C55E) else Color(0xFFEF4444)
    val badgeBg = if (isActive) Color(0xFF14532D) else Color(0xFF7F1D1D)
    val stateWord = if (isActive) "ACTIVO" else "APAGADO"
    val labelColor = if (isActive) Color(0xFF4ADE80) else Color(0xFFF87171)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            color = circleBg,
            shape = CircleShape,
            modifier = Modifier
                .size(98.dp)
                .border(3.5.dp, circleBorder, CircleShape)
                .clickable { onToggleMaster(!isActive) }
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = if (isActive) Icons.Rounded.PowerSettingsNew else Icons.Rounded.PowerOff,
                    contentDescription = stateWord,
                    tint = labelColor,
                    modifier = Modifier.size(30.dp)
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = stateWord,
                    color = labelColor,
                    fontWeight = FontWeight.Black,
                    fontSize = 12.sp
                )
            }
        }

        Surface(
            color = badgeBg,
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.border(1.5.dp, circleBorder, RoundedCornerShape(20.dp))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(labelColor)
                )
                Text(
                    text = if (isActive) "SISTEMA ACTIVO" else "SISTEMA APAGADO",
                    color = labelColor,
                    fontWeight = FontWeight.Black,
                    fontSize = 11.sp
                )
            }
        }
    }
}"""

if old_circle in txt:
    txt = txt.replace(old_circle, new_circle)

if "import androidx.compose.ui.draw.clip" not in txt:
    txt = txt.replace(
        "import androidx.compose.ui.graphics.Color",
        "import androidx.compose.ui.draw.clip\nimport androidx.compose.ui.graphics.Color"
    )

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[3/4] Añadiendo interruptor compacto de Autoclick y acceso rápido a DashPilotAuto junto al indicador verde en la burbuja..."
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
import com.dashpilotauto.app.MainActivity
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
            .setContentText("Acceso rápido • Control de autoclick")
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
            y = 260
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

    private fun openDashPilotMainApp() {
        try {
            val intent = Intent(applicationContext, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            applicationContext.startActivity(intent)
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
                val botPaused by AppPrefs.botPausedFlow.collectAsState()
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
                val cmdSaveSnap = AppPrefs.isBubbleCmdSaveSnapEnabled(applicationContext)
                val cmdScanNow = AppPrefs.isBubbleCmdScanNowEnabled(applicationContext)

                LaunchedEffect(passthrough, currentTheme, currentEffect, bubbleState.expanded, bubbleState.verdict, botPaused) {
                    forceOverlayRefresh(passthrough)
                }

                CompactActionBubbleOverlay(
                    state = bubbleState,
                    theme = currentTheme,
                    expandEffect = currentEffect,
                    autoclickActive = !botPaused,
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
                    cmdSaveSnap = cmdSaveSnap,
                    cmdScanNow = cmdScanNow,
                    onToggleAutoclick = { activeNow ->
                        AppPrefs.setBotPaused(applicationContext, !activeNow)
                    },
                    onOpenMainApp = {
                        AppPrefs.setBubbleExpanded(false)
                        openDashPilotMainApp()
                    },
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
private fun CompactActionBubbleOverlay(
    state: com.dashpilotauto.app.data.BubbleLiveOfferState,
    theme: AppThemeStyle,
    expandEffect: BubbleExpandEffect,
    autoclickActive: Boolean,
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
    cmdSaveSnap: Boolean,
    cmdScanNow: Boolean,
    onToggleAutoclick: (Boolean) -> Unit,
    onOpenMainApp: () -> Unit,
    onToggleAutoMessages: (Boolean) -> Unit,
    onToggleDynamicVars: (Boolean) -> Unit,
    onSendQuickMessage: (QuickMessageTemplate) -> Unit,
    onToggleExpand: () -> Unit,
    onMinimize: () -> Unit,
    onForceScan: () -> Unit,
    onSaveSnapshot: () -> Unit,
    onDisableBubble: () -> Unit,
    onDrag: (Float, Float) -> Unit
) {
    var bubbleTab by remember { mutableStateOf(0) } // 0 = Oferta, 1 = Mensajes

    val isAcceptedDecision = state.verdict.contains("ACEPTAD", true)
    val isRejectedDecision = state.verdict.contains("RECHAZAD", true)

    val neonGreen = Color(0xFF22C55E)
    val neonRed = Color(0xFFEF4444)

    val neonBorderColor = when {
        isAcceptedDecision -> neonGreen
        isRejectedDecision -> neonRed
        else -> theme.primaryAccent.copy(alpha = 0.9f)
    }

    val dpm = if (state.miles > 0.05) state.payout / state.miles else 0.0
    val mpm = if (state.miles > 0.05 && state.minutes > 0) state.minutes.toDouble() / state.miles else 0.0
    val customerDisplay = activeCustomer.ifBlank { "Sin detectar" }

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
                .border(2.dp, neonBorderColor, RoundedCornerShape(24.dp))
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Punto verde de estado + insignia rápida para abrir DashPilotAuto
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(if (autoclickActive) neonGreen else neonRed)
            )
            Surface(
                color = theme.elevatedSurface,
                shape = CircleShape,
                modifier = Modifier
                    .size(22.dp)
                    .border(1.dp, neonGreen.copy(alpha = 0.8f), CircleShape)
                    .clickable { onOpenMainApp() }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.RocketLaunch,
                        contentDescription = "Abrir DashPilotAuto",
                        tint = Color(0xFF4ADE80),
                        modifier = Modifier.size(13.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.clickable { onToggleExpand() },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = if (state.hasOffer && state.payout > 0.0) "$${"%.2f".format(state.payout)}" else "DP",
                    color = theme.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Black
                )
                Icon(
                    imageVector = if (state.expanded) Icons.Rounded.KeyboardArrowLeft else Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = neonBorderColor,
                    modifier = Modifier.size(16.dp)
                )
            }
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
                    .width(292.dp)
                    .border(2.dp, neonBorderColor, RoundedCornerShape(20.dp))
            ) {
                Column(modifier = Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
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
                            Surface(
                                color = theme.elevatedSurface,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.clickable { onOpenMainApp() }
                            ) {
                                Text(
                                    "App",
                                    color = Color(0xFF4ADE80),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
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

                    // Interruptor compacto de Autoclick (sin palabras extra)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (autoclickActive) "Autoclick • ON" else "Autoclick • OFF",
                            color = if (autoclickActive) Color(0xFF4ADE80) else Color(0xFFF87171),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black
                        )
                        Switch(
                            checked = autoclickActive,
                            onCheckedChange = onToggleAutoclick,
                            modifier = Modifier.height(22.dp),
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = neonGreen,
                                uncheckedTrackColor = neonRed
                            )
                        )
                    }

                    if (bubbleTab == 0) {
                        if (isAcceptedDecision) {
                            Surface(
                                color = Color(0xFF052E16),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(2.dp, neonGreen, RoundedCornerShape(10.dp))
                            ) {
                                Text(
                                    text = "ACEPTADO",
                                    color = Color(0xFF4ADE80),
                                    fontWeight = FontWeight.Black,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        } else if (isRejectedDecision) {
                            Surface(
                                color = Color(0xFF450A0A),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(2.dp, neonRed, RoundedCornerShape(10.dp))
                            ) {
                                Text(
                                    text = "RECHAZADO",
                                    color = Color(0xFFF87171),
                                    fontWeight = FontWeight.Black,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }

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

log_green "[4/4] Compilando APK v3.20.5 e instalando..."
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
git commit -m "V3.20.5: Clear ACTIVO/APAGADO state, compact Autoclick toggle in bubble, and quick DashPilotAuto launch badge next to green dot" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.20.5 COMPILADO"
log_green "=========================================================="
