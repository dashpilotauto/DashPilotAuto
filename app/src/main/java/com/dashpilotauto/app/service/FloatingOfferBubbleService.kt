package com.dashpilotauto.app.service
import androidx.compose.material3.Divider
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.BorderStroke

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
import com.dashpilotauto.app.util.DashPilotAdvancedStore
import com.dashpilotauto.app.util.DashPilotVoiceCopilot
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.data.AppThemeStyle
import com.dashpilotauto.app.data.BubbleExpandEffect
import com.dashpilotauto.app.data.QuickMessageTemplate


// --- ARQUITECTURA MODULAR ---
enum class BubbleDesign { GLASSMORPHISM, NEUMORPHISM, NEON_CYBERPUNK, MATERIAL_YOU }

@Composable
fun BubbleThemeWrapper(theme: BubbleDesign, content: @Composable () -> Unit) {
    val bgColor = when(theme) {
        BubbleDesign.GLASSMORPHISM -> Color(0xB3121212)
        BubbleDesign.NEUMORPHISM -> Color(0xFFE0E5EC)
        BubbleDesign.NEON_CYBERPUNK -> Color(0xFF0D0D0D)
        BubbleDesign.MATERIAL_YOU -> MaterialTheme.colorScheme.surfaceVariant
    }
    val borderColor = when(theme) {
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
    val btnColor = when(theme) {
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

                val selectedBubbleDesign = BubbleDesign.values().getOrElse(AppPrefs.bubbleThemeIndex) { BubbleDesign.GLASSMORPHISM }
                BubbleThemeWrapper(theme = selectedBubbleDesign) {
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

    val bubbleCtx = androidx.compose.ui.platform.LocalContext.current
    val isNightDim = remember { DashPilotAdvancedStore.isNightGlareGuardEnabled(bubbleCtx) && DashPilotAdvancedStore.isNightHoursNow() }
    val neonGreen = if (isNightDim) Color(0xFF16A34A) else Color(0xFF22C55E)
    val neonRed = if (isNightDim) Color(0xFFDC2626) else Color(0xFFEF4444)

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


                    // Acceso rápido condicionado a los interruptores individuales de la pestaña Burbuja
                    val showPinBtn = remember(state.expanded) { DashPilotAdvancedStore.isBubblePinButtonEnabled(bubbleCtx) }
                    val showSnoozeBtn = remember(state.expanded) { DashPilotAdvancedStore.isBubbleSnoozeButtonEnabled(bubbleCtx) }
                    val showExpenseBtn = remember(state.expanded) { DashPilotAdvancedStore.isBubbleExpenseButtonEnabled(bubbleCtx) }
                    val savedPin = remember(state.address, state.expanded) {
                        DashPilotAdvancedStore.findGatePinForAddress(bubbleCtx, state.address)
                            .ifBlank { DashPilotAdvancedStore.getLastDetectedPin(bubbleCtx) }
                    }
                    if ((showPinBtn && savedPin.isNotBlank()) || showSnoozeBtn || showExpenseBtn) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (showPinBtn && savedPin.isNotBlank()) {
                                Surface(
                                    color = Color(0xFF1E3A8A),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable {
                                            try {
                                                val cm = bubbleCtx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                                cm.setPrimaryClip(android.content.ClipData.newPlainText("PIN", savedPin))
                                            } catch (_: Exception) {}
                                            DashPilotVoiceCopilot.speak(bubbleCtx, "PIN $savedPin copiado")
                                        }
                                ) {
                                    Text(
                                        text = "PIN: $savedPin",
                                        color = Color(0xFF93C5FD),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Black,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            if (showSnoozeBtn) {
                                Surface(
                                    color = theme.elevatedSurface,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.clickable {
                                        DashPilotAdvancedStore.setBubbleSnoozeUntilMs(bubbleCtx, System.currentTimeMillis() + 300_000L)
                                        DashPilotVoiceCopilot.speak(bubbleCtx, "Autoclick pausado 5 minutos")
                                    }
                                ) {
                                    Text(
                                        text = "Pausa 5m",
                                        color = Color(0xFFFBBF24),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            if (showExpenseBtn) {
                                Surface(
                                    color = theme.elevatedSurface,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.clickable {
                                        DashPilotAdvancedStore.addRouteExpense(bubbleCtx, "Gasolina", 15.0, "Carga rápida burbuja")
                                        DashPilotVoiceCopilot.speak(bubbleCtx, "Gasto de gasolina de 15 dólares registrado")
                                    }
                                ) {
                                    Text(
                                        text = "+$15 Gas",
                                        color = Color(0xFF38BDF8),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }


                    // Ajuste rápido de la burbuja DENTRO de la propia burbuja
                    var inlineCfgOpen by remember { mutableStateOf(false) }
                    val allowInlineCfg = remember(state.expanded) { DashPilotAdvancedStore.isBubbleInlineSettingsEnabled(bubbleCtx) }
                    if (allowInlineCfg) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (inlineCfgOpen) "Ajuste Burbuja (Abierto)" else "Ajuste Burbuja",
                                color = theme.secondaryAccent,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.background(theme.elevatedSurface, RoundedCornerShape(8.dp)).border(1.dp, theme.borderColor, RoundedCornerShape(8.dp)).clickable { inlineCfgOpen = !inlineCfgOpen }.padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                            Text(
                                text = "Copiar Todo",
                                color = Color(0xFF4ADE80),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                modifier = Modifier.background(theme.elevatedSurface, RoundedCornerShape(8.dp)).border(1.dp, Color(0xFF16A34A), RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 5.dp).clickable {
                                    val cust = AppPrefs.activeCustomerName.value.ifBlank { "Cliente" }
                                    val pin = DashPilotAdvancedStore.findGatePinForAddress(bubbleCtx, state.address)
                                        .ifBlank { DashPilotAdvancedStore.getLastDetectedPin(bubbleCtx) }
                                    val bundleText = buildString {
                                        append("Cliente: $cust")
                                        if (pin.isNotBlank()) append(" | PIN: $pin")
                                        if (state.address.isNotBlank()) append(" | Dir: ${state.address}")
                                    }
                                    try {
                                        val cm = bubbleCtx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                        cm.setPrimaryClip(android.content.ClipData.newPlainText("Entrega", bundleText))
                                    } catch (_: Exception) {}
                                    DashPilotVoiceCopilot.speak(bubbleCtx, "Cliente, código y dirección copiados")
                                }
                            )
                        }
                        if (inlineCfgOpen) {
                            var pinSw by remember { mutableStateOf(DashPilotAdvancedStore.isBubblePinButtonEnabled(bubbleCtx)) }
                            var snoozeSw by remember { mutableStateOf(DashPilotAdvancedStore.isBubbleSnoozeButtonEnabled(bubbleCtx)) }
                            var gasSw by remember { mutableStateOf(DashPilotAdvancedStore.isBubbleExpenseButtonEnabled(bubbleCtx)) }
                            var semiSw by remember { mutableStateOf(DashPilotAdvancedStore.isOnlyAutoRejectMode(bubbleCtx)) }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Surface(
                                    color = if (pinSw) Color(0xFF16A34A) else theme.elevatedSurface,
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier.clickable {
                                        pinSw = !pinSw
                                        DashPilotAdvancedStore.setBubblePinButtonEnabled(bubbleCtx, pinSw)
                                    }
                                ) {
                                    Text("PIN", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp))
                                }
                                Surface(
                                    color = if (snoozeSw) Color(0xFF16A34A) else theme.elevatedSurface,
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier.clickable {
                                        snoozeSw = !snoozeSw
                                        DashPilotAdvancedStore.setBubbleSnoozeButtonEnabled(bubbleCtx, snoozeSw)
                                    }
                                ) {
                                    Text("5m", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp))
                                }
                                Surface(
                                    color = if (gasSw) Color(0xFF16A34A) else theme.elevatedSurface,
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier.clickable {
                                        gasSw = !gasSw
                                        DashPilotAdvancedStore.setBubbleExpenseButtonEnabled(bubbleCtx, gasSw)
                                    }
                                ) {
                                    Text("Gas", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp))
                                }
                                Surface(
                                    color = if (semiSw) Color(0xFFF59E0B) else theme.elevatedSurface,
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier.clickable {
                                        semiSw = !semiSw
                                        DashPilotAdvancedStore.setOnlyAutoRejectMode(bubbleCtx, semiSw)
                                    }
                                ) {
                                    Text("SoloRech", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp))
                                }
                            }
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

enum class DashPhase {
    F1_OFFER,
    F2_ROUTE_TO_STORE,
    F3_ARRIVE_STORE,
    F4_PICKUP_CHAT_COUNTDOWN,
    F5_CONFIRM_PICKUP,
    F6_ROUTE_TO_CUSTOMER,
    F7_DELIVER_CUSTOMER
}

data class StopContextRecord(
    val stopKey: String = "",
    val customerName: String = "Sin detectar",
    val storeName: String = "",
    val address: String = "",
    val aptSuite: String = "",
    val deliveryNote: String = ""
)

data class PhaseCommandState(
    val phase: DashPhase = DashPhase.F1_OFFER,
    val customerName: String = "Sin detectar",
    val storeName: String = "",
    val directionsBlockedInCurrentWindow: Boolean = false,
    val lastWindowSignature: String = "",
    val stage1AutoMessageSent: Boolean = false,
    val countdownProgress: Float = 0f,
    val transientRetryCount: Int = 0,
    val activeStop: StopContextRecord = StopContextRecord()
)

internal fun resolveCustomerName(rawName: String?, fallbackText: String? = null): String {
    val blocked = setOf(
        "sin detectar", "cliente no detectado", "cliente plano norte",
        "plano norte", "plano", "dallas", "ingresa", "la orden incluye",
        "bebida", "instrucciones de estacionamiento", "a la llegada",
        "instrucciones de recolección", "protección contra demoras",
        "comenzar retiro", "orden para", "order for", "verdadero", "falso",
        "buscando ofertas", "alcohol, edad 21+", "algo salió mal", "chat con el cliente", "ntes", "escribe un mensaje"
    , "chat con el cliente", "ntes", "antes de", "con mucha demanda", "escribe un mensaje", "type a message")

    fun isValidCandidate(s: String): Boolean {
        val t = s.trim().replace(Regex("\\s+"), " ")
        if (t.length < 2 || t.length > 40) return false
        val low = t.lowercase()
        if (
            low in blocked ||
            low.startsWith("cliente plano") ||
            low.startsWith("cliente no detectado") ||
            low.endsWith(" artículos") ||
            low.endsWith(" artículo")
        ) return false
        if (t.contains("$") || t.any { it.isDigit() }) return false
        return t.any { it.isLetter() }
    }

    val combined = listOfNotNull(rawName, fallbackText).joinToString("\n")
    val patterns = listOf(
        Regex("""(?im)(?:orden\s+para|order\s+for)\s*[:\-]?\s*([A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\-]+(?:\s+[A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\-]+){0,2})"""),
        Regex("""(?im)(?:orden\s+para|order\s+for)\s*[\r\n]+\s*([A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\-]+(?:\s+[A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\-]+){0,2})"""),
        Regex("""(?im)(?:cliente|customer)\s*[:\-]?\s*([A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\-]+(?:\s+[A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\-]+){0,2})""")
    )

    for (rx in patterns) {
        val m = rx.find(combined)
        if (m != null) {
            val found = m.groupValues[1].trim()
            if (isValidCandidate(found)) return found
        }
    }

    val direct = rawName?.trim().orEmpty()
    if (isValidCandidate(direct)) return direct

    return "Sin detectar"
}

internal fun detectDoorDashPhase(screenText: String): DashPhase {
    val low = screenText.lowercase()
    return when {
        low.contains("completar entrega") || low.contains("llegué al destinatario") || low.contains("entregar a ") -> DashPhase.F7_DELIVER_CUSTOMER
        low.contains("confirmar para llevar") || low.contains("confirmar retiro") || low.contains("verificar artículos") -> DashPhase.F5_CONFIRM_PICKUP
        low.contains("orden para") || low.contains("order for") || low.contains("comenzar retiro") -> DashPhase.F4_PICKUP_CHAT_COUNTDOWN
        low.contains("llegué a la tienda") || low.contains("arrived at store") -> DashPhase.F3_ARRIVE_STORE
        low.contains("indicaciones") || low.contains("directions") || low.contains("comenzar ruta") -> DashPhase.F2_ROUTE_TO_STORE
        else -> DashPhase.F1_OFFER
    }
}

internal fun isChatIconOrLabel(descOrText: String): Boolean {
    val low = descOrText.lowercase().trim()
    return low.contains("chat") ||
        low.contains("mensaje") ||
        low.contains("message") ||
        low.contains("text") ||
        low.contains("burbuja")
}

internal fun shouldBlockDirectionsAfterExit(
    currentWindowSig: String,
    lastWindowSig: String,
    exitedDirectionsInWindow: Boolean
): Boolean {
    return exitedDirectionsInWindow && currentWindowSig.isNotBlank() && currentWindowSig == lastWindowSig
}

// 1. Banner transitorio "Algo salió mal."
internal fun isTransientErrorBanner(screenText: String): Boolean {
    val low = screenText.lowercase()
    return low.contains("algo salió mal") || low.contains("algo salio mal") || low.contains("something went wrong")
}

internal fun shouldRetryTransientError(retryCount: Int, maxRetries: Int = 4): Boolean {
    return retryCount < maxRetries
}

// 2. Modales de verificación de ubicación / orden correcta
internal fun isVerificationModal(screenText: String): Boolean {
    val low = screenText.lowercase()
    return low.contains("estás en la tienda correcta") ||
        low.contains("estas en la tienda correcta") ||
        low.contains("lejos del cliente") ||
        low.contains("confirma que tiene la orden correcta") ||
        low.contains("confirma que tienes la orden correcta")
}

internal fun resolveVerificationModalButton(screenText: String): String? {
    val low = screenText.lowercase()
    return when {
        low.contains("confirma que tiene la orden correcta") || low.contains("confirma que tienes la orden correcta") -> "Continuar"
        low.contains("estás en la tienda correcta") || low.contains("estas en la tienda correcta") || low.contains("lejos del cliente") -> "Entendido"
        else -> null
    }
}

// 3. Pantalla "Dash en pausa" y resumen ("This dash so far")
internal fun isDashPausedOrSummary(screenText: String): Boolean {
    val low = screenText.lowercase()
    return low.contains("dash en pausa") ||
        low.contains("this dash so far") ||
        low.contains("reanudar dash") ||
        low.contains("finalizar dash")
}

// 4. Pantallas de cámara, escaneo ID (SCANDIT), foto de entrega y firma
internal fun isCameraOrSignatureScreen(screenText: String): Boolean {
    val low = screenText.lowercase()
    return low.contains("scandit") ||
        low.contains("se requiere la firma del destinatario") ||
        low.contains("recibí esta orden") ||
        low.contains("recibi esta orden") ||
        low.contains("cargando tu foto") ||
        low.contains("volver a tomar") ||
        (low.contains("listo") && (low.contains("foto") || low.contains("recibo") || low.contains("firma")))
}

// 5. Contexto de aplicación en primer plano
internal fun isDoorDashPackage(packageName: String?): Boolean {
    return packageName == "com.dashrod.dasher"
}

internal fun isDashPilotPackage(packageName: String?): Boolean {
    return packageName == "com.dashpilotauto.app"
}

// 6. Entrada numérica segura en Filtros y AR (evita resetear al borrar parcialmente)
internal fun sanitizeNumericInputDraft(rawInput: String, fallbackValue: String): String {
    val trimmed = rawInput.trim()
    if (trimmed.isEmpty()) return ""
    val cleaned = trimmed.replace(Regex("[^0-9.]"), "")
    return if (cleaned.isEmpty()) fallbackValue else cleaned
}

// 7. Limpieza de códigos de portones/PIN
internal fun sanitizeGateCode(rawCode: String): String {
    val cleaned = rawCode
        .replace(Regex("(?i)\bdel\b"), "")
        .replace("#", "")
        .trim()
    return if (cleaned.isNotEmpty()) cleaned else rawCode.trim()
}

// 8. Sincronización por parada en stacks (Retiro / Entregar)
internal fun buildStopScopedRecord(
    stopTitle: String,
    screenText: String,
    previousCustomer: String = "Sin detectar"
): StopContextRecord {
    val resolvedCustomer = resolveCustomerName(null, "$stopTitle\n$screenText").let {
        if (it == "Sin detectar" && previousCustomer != "Sin detectar") previousCustomer else it
    }
    val aptMatch = Regex("""(?im)(?:apt\.?|suite|bldg|building)\s*[#:\-]?\s*([A-Za-z0-9\-]+)""").find(screenText)
    val aptSuite = aptMatch?.groupValues?.getOrNull(1)?.trim().orEmpty()
    val stopKey = "${stopTitle.trim().lowercase()}|${resolvedCustomer.lowercase()}|$aptSuite"
    return StopContextRecord(
        stopKey = stopKey,
        customerName = resolvedCustomer,
        storeName = stopTitle.trim(),
        aptSuite = aptSuite,
        deliveryNote = screenText.take(240).trim()
    )
}

