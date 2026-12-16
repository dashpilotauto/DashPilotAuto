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
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import com.dashpilotauto.app.data.BubbleLiveOfferState
import com.dashpilotauto.app.data.QuickMessageTemplate
import com.dashpilotauto.app.util.DashPilotAdvancedStore
import kotlinx.coroutines.delay
import java.util.Locale

enum class BubbleDesign { GLASSMORPHISM, NEUMORPHISM, NEON_CYBERPUNK, MATERIAL_YOU }

@Composable
fun BubbleThemeWrapper(theme: BubbleDesign, content: @Composable () -> Unit) {
    val bgColor = when (theme) {
        BubbleDesign.GLASSMORPHISM -> Color(0xB3121212)
        BubbleDesign.NEUMORPHISM -> Color(0xFFE0E5EC)
        BubbleDesign.NEON_CYBERPUNK -> Color(0xFF0D0D0D)
        BubbleDesign.MATERIAL_YOU -> MaterialTheme.colorScheme.surfaceVariant
    }
    val borderColor = when (theme) {
        BubbleDesign.GLASSMORPHISM -> Color(0x4DFFFFFF)
        BubbleDesign.NEON_CYBERPUNK -> Color(0xFF00FFCC)
        else -> Color.Transparent
    }
    val shadowElev = if (theme == BubbleDesign.NEUMORPHISM || theme == BubbleDesign.MATERIAL_YOU) 8.dp else 0.dp

    Surface(
        color = bgColor,
        shape = RoundedCornerShape(16.dp),
        border = if (borderColor != Color.Transparent) BorderStroke(1.dp, borderColor) else null,
        shadowElevation = shadowElev,
        modifier = Modifier.padding(4.dp)
    ) {
        CompositionLocalProvider(
            LocalContentColor provides if (theme == BubbleDesign.NEUMORPHISM) Color.DarkGray else Color.White
        ) {
            Box(modifier = Modifier.padding(16.dp)) { content() }
        }
    }
}

@Composable
fun BubbleActionButton(text: String, theme: BubbleDesign, onClick: () -> Unit) {
    val btnColor = when (theme) {
        BubbleDesign.NEON_CYBERPUNK -> Color.Transparent
        BubbleDesign.NEUMORPHISM -> Color(0xFFD1D9E6)
        else -> Color(0x33FFFFFF)
    }
    val border = if (theme == BubbleDesign.NEON_CYBERPUNK) BorderStroke(1.dp, Color(0xFF00FFCC)) else null

    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = btnColor, contentColor = LocalContentColor.current),
        border = border,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.height(36.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
    ) { Text(text, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
}

class FloatingOfferBubbleService : Service(), LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateController = SavedStateRegistryController.create(this)
    private val mainHandler = Handler(Looper.getMainLooper())

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

    private var windowManager: WindowManager? = null
    private var bubbleView: ComposeView? = null
    private var bubbleLayoutParams: WindowManager.LayoutParams? = null
    private var lastPassthroughApplied: Boolean? = null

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
            .setContentTitle("DashPilotAuto Burbuja Activa • v3.23.72")
            .setContentText("Acceso rápido • Control de autoclick y mensajes")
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
        if (lastPassthroughApplied == passthrough) return
        lastPassthroughApplied = passthrough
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
        params.x = (params.x + dx.toInt()).coerceIn(0, 1400)
        params.y = (params.y + dy.toInt()).coerceIn(32, 2400)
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
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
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

                val bubbleCfgVer = AppPrefs.bubbleConfigVersion
                val showTime = remember(bubbleCfgVer) { AppPrefs.isBubbleShowTimeEnabled(applicationContext) }
                val showDpm = remember(bubbleCfgVer) { AppPrefs.isBubbleShowDpmEnabled(applicationContext) }
                val showMpm = remember(bubbleCfgVer) { AppPrefs.isBubbleShowMpmEnabled(applicationContext) }
                val showCustomer = remember(bubbleCfgVer) { AppPrefs.isBubbleShowCustomerEnabled(applicationContext) }
                val cmdQuickMsg = AppPrefs.isBubbleCmdQuickMsgEnabled(applicationContext)
                val cmdSaveSnap = AppPrefs.isBubbleCmdSaveSnapEnabled(applicationContext)
                val cmdScanNow = AppPrefs.isBubbleCmdScanNowEnabled(applicationContext)

                LaunchedEffect(passthrough) {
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
                        openDashPilotMainApp()
                    },
                    onToggleAutoMessages = { next ->
                        autoMsgOn = next
                        AppPrefs.setAutoMessagesMasterEnabled(applicationContext, next)
                    },
                    onToggleDynamicVars = { next ->
                        AppPrefs.setDynamicVarsEnabled(applicationContext, next)
                    },
                    onSendQuickMessage = { tpl ->
                        val resolved = AppPrefs.formatMessageForCurrentContext(applicationContext, tpl.body)
                        copyText(resolved)
                        AppPrefs.queueBubbleManualMessage(resolved)
                        mainHandler.post {
                            Toast.makeText(applicationContext, "Mensaje enviado/copiado", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onToggleExpand = { AppPrefs.setBubbleExpanded(!bubbleState.expanded) },
                    onMinimize = { AppPrefs.setBubbleExpanded(false) },
                    onForceScan = {
                        AppPrefs.requestImmediateScan()
                        mainHandler.post {
                            Toast.makeText(applicationContext, "Escaneando pantalla...", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onSaveSnapshot = {
                        AppPrefs.saveCurrentBubbleSnapshot(applicationContext)
                        mainHandler.post {
                            Toast.makeText(applicationContext, "Snapshot guardado", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onDisableBubble = {
                        AppPrefs.setBubbleEnabled(applicationContext, false)
                        stopSelf()
                    },
                    onDrag = { dx, dy -> moveBubbleBy(dx, dy) }
                )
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
        mainHandler.removeCallbacksAndMessages(null)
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
    state: BubbleLiveOfferState,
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
    var bubbleTab by remember { mutableIntStateOf(0) }

    val isAcceptedDecision = state.verdict.contains("ACEPTAD", true)
    val isRejectedDecision = state.verdict.contains("RECHAZAD", true)

    val bubbleCtx = LocalContext.current
    val isNightDim = remember { DashPilotAdvancedStore.isNightGlareGuardEnabled(bubbleCtx) && DashPilotAdvancedStore.isNightHoursNow() }
    val neonGreen = if (isNightDim) Color(0xFF16A34A) else Color(0xFF22C55E)
    val neonRed = if (isNightDim) Color(0xFFDC2626) else Color(0xFFEF4444)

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
        val ringHex by AppPrefs.tenMinRingColorHex.collectAsState()
        var tenMinActive by remember { mutableStateOf(false) }
        var tenMinSec by remember { mutableIntStateOf(600) }
        LaunchedEffect(tenMinActive) {
            while (tenMinActive && tenMinSec > 0) {
                delay(1000L)
                tenMinSec -= 1
            }
            if (tenMinSec <= 0) {
                tenMinActive = false
                tenMinSec = 600
            }
        }

        val currentDecisionTag = when {
            isAcceptedDecision -> "ACCEPT"
            isRejectedDecision -> "REJECT"
            else -> ""
        }
        var timedVerdictSymbol by remember { mutableStateOf<String?>(null) }
        var timedVerdictAccept by remember { mutableStateOf(false) }
        LaunchedEffect(currentDecisionTag) {
            if (currentDecisionTag == "ACCEPT") {
                timedVerdictSymbol = "✓"
                timedVerdictAccept = true
                delay(3000L)
                timedVerdictSymbol = null
            } else if (currentDecisionTag == "REJECT") {
                timedVerdictSymbol = "✕"
                timedVerdictAccept = false
                delay(3000L)
                timedVerdictSymbol = null
            }
        }

        val payoutStr = if (state.hasOffer && state.payout > 0.0) {
            "$" + String.format(Locale.US, "%.2f", state.payout)
        } else {
            "DP"
        }
        val metricsStr = buildString {
            if (state.miles > 0.0) append(String.format(Locale.US, "%.1fmi", state.miles))
            if (showTime && state.minutes > 0) {
                if (isNotEmpty()) append("·")
                append("${state.minutes}m")
            }
            if (isEmpty()) append("10m")
        }

        Box(modifier = containerModifier.sizeIn(minWidth = 64.dp, minHeight = 64.dp)) {
            UnTimeCircleTenMinBubble(
                payoutText = payoutStr,
                metricsText = metricsStr,
                verdictSymbol = timedVerdictSymbol,
                verdictIsAccept = timedVerdictAccept,
                tenMinActive = tenMinActive,
                tenMinRemainingSec = tenMinSec,
                ringColorHex = ringHex,
                bubbleSizeDp = 62,
                onToggleExpand = { onToggleExpand() },
                onToggleTenMin = {
                    if (tenMinActive) {
                        tenMinActive = false
                        tenMinSec = 600
                    } else {
                        tenMinSec = 600
                        tenMinActive = true
                    }
                },
                onChangeRingColor = { newHex ->
                    AppPrefs.setTenMinRingColorHex(bubbleCtx, newHex)
                },
                onDrag = { dx, dy -> onDrag(dx, dy) }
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
                colors = CardDefaults.cardColors(containerColor = Color(0xFA090E1A)),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .width(304.dp)
                    .heightIn(max = 430.dp)
                    .border(1.5.dp, Color(0xFF38BDF8).copy(alpha = 0.85f), RoundedCornerShape(22.dp))
            ) {
                val panelRingHex by AppPrefs.tenMinRingColorHex.collectAsState()
                val panelRingColor = Color(panelRingHex)
                val ringPalette = listOf(
                    0xFFFBBF24L,
                    0xFF00E5FFL,
                    0xFF22C55EL,
                    0xFFF43F5EL,
                    0xFFA855F7L
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (state.hasOffer && state.payout > 0.0) {
                                    "$" + String.format(Locale.US, "%.2f", state.payout)
                                } else {
                                    "DashPilotAuto"
                                },
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Black
                            )
                            Text(
                                text = if (state.miles > 0.0) {
                                    String.format(Locale.US, "%.1f mi", state.miles) +
                                            if (state.merchant.isNotBlank()) " · ${state.merchant}" else ""
                                } else {
                                    state.merchant.ifBlank { activeStore.ifBlank { "Radar de órdenes activo" } }
                                },
                                color = Color(0xFF94A3B8),
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                color = Color(0xFF162033),
                                shape = CircleShape,
                                modifier = Modifier
                                    .size(28.dp)
                                    .clickable { onMinimize() }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("−", color = Color(0xFFE2E8F0), fontSize = 15.sp, fontWeight = FontWeight.Black)
                                }
                            }
                            Surface(
                                color = Color(0xFF2B1218),
                                shape = CircleShape,
                                modifier = Modifier
                                    .size(28.dp)
                                    .clickable { onDisableBubble() }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("✕", color = Color(0xFFF87171), fontSize = 13.sp, fontWeight = FontWeight.Black)
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF111827))
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Surface(
                            color = if (bubbleTab == 0) Color(0xFF1D4ED8) else Color.Transparent,
                            shape = RoundedCornerShape(11.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { bubbleTab = 0 }
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 7.dp)) {
                                Text("Oferta", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (cmdQuickMsg) {
                            Surface(
                                color = if (bubbleTab == 1) Color(0xFF1D4ED8) else Color.Transparent,
                                shape = RoundedCornerShape(11.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { bubbleTab = 1 }
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 7.dp)) {
                                    Text("Mensajes", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    if (bubbleTab == 1 && cmdQuickMsg) {
                        BubbleMessagesTabPanel(
                            isLightSurface = false,
                            templates = templates,
                            autoMsgOn = autoMessagesEnabled,
                            dynVarsOn = dynamicVarsEnabled,
                            onToggleAutoMsg = onToggleAutoMessages,
                            onToggleDynVars = onToggleDynamicVars,
                            onSendQuickTemplate = onSendQuickMessage
                        )
                    } else {
                        Surface(
                            color = Color(0xFF111827),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(16.dp))
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    if (showDpm) {
                                        Text(
                                            text = if (dpm > 0.0) "$" + String.format(Locale.US, "%.2f/mi", dpm) else "$0.00/mi",
                                            color = Color(0xFF38BDF8),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    if (showMpm) {
                                        Text(
                                            text = if (mpm > 0.0) String.format(Locale.US, "%.1fm/mi", mpm) else "0.0m/mi",
                                            color = Color(0xFFA78BFA),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Text(
                                        text = if (autoclickActive) "AUTO ON" else "AUTO OFF",
                                        color = if (autoclickActive) neonGreen else neonRed,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                }
                                if (showCustomer) {
                                    Text(
                                        text = "Cliente: $customerDisplay",
                                        color = Color(0xFF7DD3FC),
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (state.address.isNotBlank()) {
                                    Text(
                                        text = state.address,
                                        color = Color(0xFFCBD5E1),
                                        fontSize = 11.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                color = if (autoclickActive) Color(0xFF14532D) else Color(0xFF450A0A),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onToggleAutoclick(!autoclickActive) }
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 9.dp)) {
                                    Text(
                                        text = if (autoclickActive) "Pausar Auto" else "Activar Auto",
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            if (cmdScanNow) {
                                Surface(
                                    color = Color(0xFF172554),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { onForceScan() }
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 9.dp)) {
                                        Text(
                                            text = "Escanear",
                                            color = Color(0xFF93C5FD),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                            if (cmdSaveSnap) {
                                Surface(
                                    color = Color(0xFF064E3B),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { onSaveSnapshot() }
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 9.dp)) {
                                        Text(
                                            text = "Guardar",
                                            color = Color(0xFF6EE7B7),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                            Surface(
                                color = Color(0xFF1E293B),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onOpenMainApp() }
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 9.dp)) {
                                    Text(
                                        text = "Abrir App",
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        Surface(
                            color = Color(0xFF111827),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(16.dp))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Anillo 10m",
                                    color = panelRingColor,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    ringPalette.forEach { hexItem ->
                                        val activeSw = panelRingHex == hexItem
                                        Box(
                                            modifier = Modifier
                                                .size(if (activeSw) 22.dp else 18.dp)
                                                .clip(CircleShape)
                                                .background(Color(hexItem))
                                                .border(
                                                    width = if (activeSw) 2.dp else 1.dp,
                                                    color = if (activeSw) Color.White else Color(0x66FFFFFF),
                                                    shape = CircleShape
                                                )
                                                .clickable {
                                                    AppPrefs.setTenMinRingColorHex(bubbleCtx, hexItem)
                                                }
                                        )
                                    }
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

@Composable
private fun BubbleMessagesTabPanel(
    isLightSurface: Boolean,
    templates: List<QuickMessageTemplate>,
    autoMsgOn: Boolean,
    dynVarsOn: Boolean,
    onToggleAutoMsg: (Boolean) -> Unit,
    onToggleDynVars: (Boolean) -> Unit,
    onSendQuickTemplate: (QuickMessageTemplate) -> Unit
) {
    val textColor = if (isLightSurface) Color(0xFF0F172A) else Color.White
    val cardBg = if (isLightSurface) Color(0xFFDCE4EE) else Color(0x440F172A)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Surface(
                onClick = { onToggleAutoMsg(!autoMsgOn) },
                shape = RoundedCornerShape(10.dp),
                color = if (autoMsgOn) Color(0x3322C55E) else Color(0x22EF4444),
                border = BorderStroke(1.dp, if (autoMsgOn) Color(0xFF22C55E) else Color(0xFFEF4444)),
                modifier = Modifier.weight(1f)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp)) {
                    Text(
                        if (autoMsgOn) "AutoMsg: ON" else "AutoMsg: OFF",
                        color = if (autoMsgOn) Color(0xFF22C55E) else Color(0xFFEF4444),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Surface(
                onClick = { onToggleDynVars(!dynVarsOn) },
                shape = RoundedCornerShape(10.dp),
                color = if (dynVarsOn) Color(0x3338BDF8) else Color(0x2264748B),
                border = BorderStroke(1.dp, if (dynVarsOn) Color(0xFF38BDF8) else Color(0xFF64748B)),
                modifier = Modifier.weight(1f)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp)) {
                    Text(
                        if (dynVarsOn) "Vars: ON" else "Vars: OFF",
                        color = if (dynVarsOn) Color(0xFF38BDF8) else textColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        if (templates.isEmpty()) {
            Text("Sin plantillas guardadas", color = textColor.copy(alpha = 0.7f), fontSize = 12.sp)
        } else {
            templates.filter { it.enabled }.take(4).forEach { tpl ->
                Surface(
                    onClick = { onSendQuickTemplate(tpl) },
                    shape = RoundedCornerShape(10.dp),
                    color = cardBg,
                    border = BorderStroke(1.dp, Color(0x4438BDF8)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                        Text(tpl.title.ifBlank { "Mensaje rápido" }, color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                        Text(tpl.body, color = textColor.copy(alpha = 0.85f), fontSize = 11.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
fun UnTimeCircleTenMinBubble(
    payoutText: String,
    metricsText: String,
    verdictSymbol: String?,
    verdictIsAccept: Boolean,
    tenMinActive: Boolean,
    tenMinRemainingSec: Int,
    ringColorHex: Long,
    bubbleSizeDp: Int,
    onToggleExpand: () -> Unit,
    onToggleTenMin: () -> Unit,
    onChangeRingColor: (Long) -> Unit,
    onDrag: ((Float, Float) -> Unit)? = null
) {
    val ringColor = Color(ringColorHex)
    val progress = if (tenMinActive) (tenMinRemainingSec.toFloat() / 600f).coerceIn(0f, 1f) else 0f
    var showColorPicker by remember { mutableStateOf(false) }
    val palette = listOf(
        0xFFFBBF24L,
        0xFF00E5FFL,
        0xFF22C55EL,
        0xFFF43F5EL,
        0xFFA855F7L
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = if (onDrag != null) {
            Modifier.pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDrag(dragAmount.x, dragAmount.y)
                }
            }
        } else {
            Modifier
        }
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size((bubbleSizeDp + 12).dp)
                .clickable { onToggleExpand() }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    color = Color(0x28FFFFFF),
                    style = Stroke(width = 2.dp.toPx())
                )
                if (tenMinActive) {
                    drawArc(
                        color = ringColor,
                        startAngle = -90f,
                        sweepAngle = 360f * progress,
                        useCenter = false,
                        style = Stroke(
                            width = 2.5.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    )
                }
            }

            Surface(
                shape = CircleShape,
                color = Color(0xF20B1220),
                border = BorderStroke(
                    width = 1.5.dp,
                    color = when {
                        verdictSymbol != null && verdictIsAccept -> Color(0xFF22C55E)
                        verdictSymbol != null && !verdictIsAccept -> Color(0xFFEF4444)
                        tenMinActive -> ringColor
                        else -> Color(0xFF38BDF8)
                    }
                ),
                modifier = Modifier.size(bubbleSizeDp.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(4.dp)
                ) {
                    if (verdictSymbol != null) {
                        Text(
                            text = verdictSymbol,
                            color = if (verdictIsAccept) Color(0xFF22C55E) else Color(0xFFEF4444),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Black
                        )
                    } else {
                        Text(
                            text = payoutText,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = metricsText,
                            color = Color(0xFF94A3B8),
                            fontSize = 8.5.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (tenMinActive) ringColor else Color(0xFF1E293B),
                modifier = Modifier.clickable { onToggleTenMin() }
            ) {
                val mins = tenMinRemainingSec / 60
                val secs = tenMinRemainingSec % 60
                Text(
                    text = if (tenMinActive) String.format(Locale.US, "10m %d:%02d", mins, secs) else "10 min",
                    color = if (tenMinActive) Color(0xFF071019) else Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFF1E293B),
                modifier = Modifier.clickable { showColorPicker = !showColorPicker }
            ) {
                Text(
                    text = "Color",
                    color = ringColor,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }

        if (showColorPicker) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.padding(top = 4.dp)
            ) {
                palette.forEach { hex ->
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .background(Color(hex), CircleShape)
                            .clickable {
                                onChangeRingColor(hex)
                                showColorPicker = false
                            }
                    )
                }
            }
        }
    }
}
