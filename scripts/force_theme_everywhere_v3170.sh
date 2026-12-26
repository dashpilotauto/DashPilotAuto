#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/5] Actualizando versión a v3.17.0..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}3170", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.17.0{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/5] Reforzando ThemeModels.kt con colores de acento de burbuja y superficies bien diferenciadas..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/data/ThemeModels.kt
package com.dashpilotauto.app.data

import androidx.compose.ui.graphics.Color

enum class AppThemeStyle(
    val title: String,
    val subtitle: String,
    val background: Color,
    val cardSurface: Color,
    val elevatedSurface: Color,
    val borderColor: Color,
    val primaryAccent: Color,
    val secondaryAccent: Color,
    val textPrimary: Color,
    val textSecondary: Color
) {
    OBSIDIAN_TELEMETRY(
        title = "Obsidian Telemetry",
        subtitle = "Obsidiana profundo, azul eléctrico y tarjetas pizarra",
        background = Color(0xFF060911),
        cardSurface = Color(0xFF101726),
        elevatedSurface = Color(0xFF1B263B),
        borderColor = Color(0xFF2D3E5E),
        primaryAccent = Color(0xFF2563EB),
        secondaryAccent = Color(0xFF22C55E),
        textPrimary = Color(0xFFFFFFFF),
        textSecondary = Color(0xFF9CA3AF)
    ),
    COBALT_GLASS_HUD(
        title = "Cobalt Glass HUD",
        subtitle = "Azul cobalto intenso, bordes neón cian y paneles cristal",
        background = Color(0xFF030B1C),
        cardSurface = Color(0xFF0A1D42),
        elevatedSurface = Color(0xFF12306B),
        borderColor = Color(0xFF38BDF8),
        primaryAccent = Color(0xFF0284C7),
        secondaryAccent = Color(0xFF38BDF8),
        textPrimary = Color(0xFFF0F9FF),
        textSecondary = Color(0xFF7DD3FC)
    ),
    CARBON_AMBER_PRO(
        title = "Carbon Amber Pro",
        subtitle = "Carbón mate, oro ámbar y detalles verde esmeralda",
        background = Color(0xFF0C0A08),
        cardSurface = Color(0xFF1A1612),
        elevatedSurface = Color(0xFF29221B),
        borderColor = Color(0xFFF59E0B),
        primaryAccent = Color(0xFFD97706),
        secondaryAccent = Color(0xFF10B981),
        textPrimary = Color(0xFFFFFBEB),
        textSecondary = Color(0xFFFDE68A)
    );

    companion object {
        fun fromName(name: String?): AppThemeStyle =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: OBSIDIAN_TELEMETRY
    }
}

enum class BubbleExpandEffect(val title: String, val description: String) {
    RIGHT_BANNER("Banner hacia la derecha", "Despliega lateralmente a la derecha como banner"),
    EXPAND_DOWN("Despliegue hacia abajo", "Abre el panel de lectura y mensajes hacia abajo"),
    COMPACT_PANEL("Panel compacto directo", "Muestra una tarjeta compacta junto a la burbuja");

    companion object {
        fun fromName(name: String?): BubbleExpandEffect =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: RIGHT_BANNER
    }
}
KTEOF

log_green "[3/5] Forzando redibujado inmediato de tema y efecto en FloatingOfferBubbleService.kt..."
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
            .setContentText("Tema sincronizado • Arrastra para mover")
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

                LaunchedEffect(passthrough, currentTheme, currentEffect, bubbleState.expanded) {
                    forceOverlayRefresh(passthrough)
                }

                ThemedFloatingBubbleOverlay(
                    state = bubbleState,
                    theme = currentTheme,
                    expandEffect = currentEffect,
                    templates = templates,
                    autoMessagesEnabled = autoMsgOn,
                    dynamicVarsEnabled = dynVarsOn,
                    activeCustomer = activeCust,
                    activeStore = activeStore,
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
private fun ThemedFloatingBubbleOverlay(
    state: com.dashpilotauto.app.data.BubbleLiveOfferState,
    theme: AppThemeStyle,
    expandEffect: BubbleExpandEffect,
    templates: List<QuickMessageTemplate>,
    autoMessagesEnabled: Boolean,
    dynamicVarsEnabled: Boolean,
    activeCustomer: String,
    activeStore: String,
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
    var bubbleTab by remember { mutableStateOf(0) } // 0 = Orden, 1 = Mensajes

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
                .clip(RoundedCornerShape(22.dp))
                .background(theme.cardSurface.copy(alpha = 0.96f))
                .border(2.dp, statusColor, RoundedCornerShape(22.dp))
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
                imageVector = when {
                    expandEffect == BubbleExpandEffect.EXPAND_DOWN && state.expanded -> Icons.Rounded.KeyboardArrowUp
                    expandEffect == BubbleExpandEffect.EXPAND_DOWN && !state.expanded -> Icons.Rounded.KeyboardArrowDown
                    state.expanded -> Icons.Rounded.KeyboardArrowLeft
                    else -> Icons.Rounded.ChevronRight
                },
                contentDescription = if (state.expanded) "Minimizar" else "Expandir",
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
                colors = CardDefaults.cardColors(containerColor = theme.cardSurface.copy(alpha = 0.97f)),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .width(284.dp)
                    .border(2.dp, theme.borderColor, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                                    "Orden",
                                    color = theme.textPrimary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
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

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.BookmarkAdd,
                                contentDescription = "Guardar lectura",
                                tint = theme.secondaryAccent,
                                modifier = Modifier.size(17.dp).clickable { onSaveSnapshot() }
                            )
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Leer pantalla",
                                tint = theme.primaryAccent,
                                modifier = Modifier.size(17.dp).clickable { onForceScan() }
                            )
                            Icon(
                                imageVector = Icons.Rounded.Remove,
                                contentDescription = "Minimizar",
                                tint = Color(0xFFFBBF24),
                                modifier = Modifier.size(17.dp).clickable { onMinimize() }
                            )
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Cerrar burbuja",
                                tint = Color(0xFFF87171),
                                modifier = Modifier.size(17.dp).clickable { onDisableBubble() }
                            )
                        }
                    }

                    if (bubbleTab == 0) {
                        Text("${state.phase} • ${state.verdict}", color = statusColor, fontWeight = FontWeight.Black, fontSize = 11.sp)
                        Text(state.merchant, color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                        Text(state.address, color = theme.textSecondary, fontSize = 10.sp, maxLines = 1)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("$${"%.2f".format(state.payout)}", color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 11.sp)
                            Text("${"%.1f".format(state.miles)} mi", color = theme.secondaryAccent, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            Text("${state.minutes} min", color = Color(0xFFFBBF24), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                        Text(state.statusSummary, color = theme.textSecondary, fontSize = 10.sp, maxLines = 2)
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Envío automático por etapa", color = theme.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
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
                                text = if (dynamicVarsEnabled) "Vars {cliente}/{tienda}: ${activeCustomer.ifBlank { "Auto" }}" else "Vars {cliente}/{tienda}: Off",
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

log_green "[4/5] Propagando el tema activo a MessagesTabSection, CustomersTabSection, ThemesTabSection y DashPilotScreen..."
python3 - <<'PYEOF'
from pathlib import Path

# 1. Propagar tema en MessagesTabSection.kt
msg_path = Path("app/src/main/java/com/dashpilotauto/app/ui/MessagesTabSection.kt")
if msg_path.exists():
    mtxt = msg_path.read_text(encoding="utf-8")
    if "val uiTheme" not in mtxt:
        mtxt = mtxt.replace(
            "    val templates by AppPrefs.messageTemplates.collectAsState()",
            "    val templates by AppPrefs.messageTemplates.collectAsState()\n    val activeTheme by AppPrefs.themeStyleFlow.collectAsState()\n    val uiTheme = theme ?: activeTheme"
        )
    mtxt = mtxt.replace("Color(0xFF111827)", "uiTheme.cardSurface")
    mtxt = mtxt.replace("Color(0xFF1F2937)", "uiTheme.borderColor")
    mtxt = mtxt.replace("Color(0xFF1E293B)", "uiTheme.elevatedSurface")
    mtxt = mtxt.replace("Color(0xFF2563EB)", "uiTheme.primaryAccent")
    msg_path.write_text(mtxt, encoding="utf-8")

# 2. Propagar tema en CustomersTabSection.kt
cust_path = Path("app/src/main/java/com/dashpilotauto/app/ui/CustomersTabSection.kt")
if cust_path.exists():
    ctxt = cust_path.read_text(encoding="utf-8")
    if "themeStyleFlow" not in ctxt:
        ctxt = ctxt.replace(
            "    val customers by AppPrefs.customerProfiles.collectAsState()",
            "    val customers by AppPrefs.customerProfiles.collectAsState()\n    val uiTheme by AppPrefs.themeStyleFlow.collectAsState()"
        )
    ctxt = ctxt.replace("Color(0xFF111827)", "uiTheme.cardSurface")
    ctxt = ctxt.replace("Color(0xFF1F2937)", "uiTheme.borderColor")
    ctxt = ctxt.replace("Color(0xFF1E293B)", "uiTheme.elevatedSurface")
    ctxt = ctxt.replace("Color(0xFF2563EB)", "uiTheme.primaryAccent")
    cust_path.write_text(ctxt, encoding="utf-8")

# 3. Propagar tema en DashPilotScreen.kt
screen_path = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen_path.exists():
    stxt = screen_path.read_text(encoding="utf-8")
    stxt = stxt.replace("DashPilotAuto • v3.16.0", "DashPilotAuto • v3.17.0")
    stxt = stxt.replace("DashPilotAuto • v3.16.5", "DashPilotAuto • v3.17.0")
    stxt = stxt.replace("Color(0xFF070B14)", "theme.background")
    stxt = stxt.replace("Color(0xFF111827)", "theme.cardSurface")
    stxt = stxt.replace("Color(0xFF1E293B)", "theme.elevatedSurface")
    stxt = stxt.replace("Color(0xFF1F2937)", "theme.borderColor")
    stxt = stxt.replace("Color(0xFF2563EB)", "theme.primaryAccent")
    screen_path.write_text(stxt, encoding="utf-8")
PYEOF

log_green "[5/5] Añadiendo botón 'Forzar actualización visual' en ThemesTabSection.kt y compilando v3.17.0..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/ThemesTabSection.kt
package com.dashpilotauto.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ViewQuilt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.data.AppThemeStyle
import com.dashpilotauto.app.data.BubbleExpandEffect

@Composable
fun ThemesTabSection(theme: AppThemeStyle? = null) {
    val context = LocalContext.current
    val flowTheme by AppPrefs.themeStyleFlow.collectAsState()
    val selectedTheme = theme ?: flowTheme
    val selectedEffect by AppPrefs.bubbleEffectFlow.collectAsState()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            colors = CardDefaults.cardColors(containerColor = selectedTheme.cardSurface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, selectedTheme.borderColor, RoundedCornerShape(18.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Palette, contentDescription = null, tint = selectedTheme.primaryAccent)
                        Text("Paletas de Diseño", color = selectedTheme.textPrimary, fontWeight = FontWeight.Black, fontSize = 16.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            AppPrefs.setThemeStyle(context, selectedTheme)
                            AppPrefs.setBubbleExpandEffect(context, selectedEffect)
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(14.dp), tint = selectedTheme.secondaryAccent)
                        Spacer(Modifier.width(4.dp))
                        Text("Forzar", fontSize = 11.sp, color = selectedTheme.textPrimary)
                    }
                }

                AppThemeStyle.entries.forEach { style ->
                    val isSelected = selectedTheme == style
                    val activeBorder = if (isSelected) style.primaryAccent else style.borderColor.copy(alpha = 0.6f)

                    Card(
                        colors = CardDefaults.cardColors(containerColor = style.elevatedSurface),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(if (isSelected) 2.dp else 1.dp, activeBorder, RoundedCornerShape(14.dp))
                            .clickable { AppPrefs.setThemeStyle(context, style) }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(style.primaryAccent))
                                    Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(style.secondaryAccent))
                                    Text(style.title, color = style.textPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                }
                                Text(style.subtitle, color = style.textSecondary, fontSize = 11.sp)
                            }

                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Aplicado",
                                    tint = style.secondaryAccent
                                )
                            } else {
                                Button(
                                    onClick = { AppPrefs.setThemeStyle(context, style) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = style.primaryAccent)
                                ) {
                                    Text("Aplicar", fontSize = 11.sp, color = style.textPrimary)
                                }
                            }
                        }
                    }
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = selectedTheme.cardSurface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, selectedTheme.borderColor, RoundedCornerShape(18.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.ViewQuilt, contentDescription = null, tint = selectedTheme.secondaryAccent)
                    Text("Efecto de Desplegamiento de la Burbuja", color = selectedTheme.textPrimary, fontWeight = FontWeight.Black, fontSize = 15.sp)
                }

                BubbleExpandEffect.entries.forEach { effect ->
                    val active = selectedEffect == effect
                    Card(
                        colors = CardDefaults.cardColors(containerColor = selectedTheme.elevatedSurface),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                width = if (active) 2.dp else 1.dp,
                                color = if (active) selectedTheme.primaryAccent else selectedTheme.borderColor.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable { AppPrefs.setBubbleExpandEffect(context, effect) }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(effect.title, color = selectedTheme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text(effect.description, color = selectedTheme.textSecondary, fontSize = 11.sp)
                            }
                            RadioButton(
                                selected = active,
                                onClick = { AppPrefs.setBubbleExpandEffect(context, effect) },
                                colors = RadioButtonDefaults.colors(selectedColor = selectedTheme.primaryAccent)
                            )
                        }
                    }
                }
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
git commit -m "V3.17.0: Force reactive theme & bubble unfold effect updates across all tabs and floating overlay service" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.17.0 COMPILADO"
log_green "=========================================================="
