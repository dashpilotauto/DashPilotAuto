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
import androidx.compose.foundation.combinedClickable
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
enum class BubbleDesign { GLASSMORPHISM, NEUMORPHISM, NEON_CYBERPUNK, MATERIAL_YOU, TACTICAL_HUD, ROUTE_CARD }

@Composable
fun BubbleThemeWrapper(theme: BubbleDesign, content: @Composable () -> Unit) {
    val bgColor = when(theme) {
        BubbleDesign.GLASSMORPHISM -> Color(0xB3121212)
        BubbleDesign.NEUMORPHISM -> Color(0xFFE0E5EC)
        BubbleDesign.NEON_CYBERPUNK -> Color(0xFF0D0D0D)
        BubbleDesign.MATERIAL_YOU -> MaterialTheme.colorScheme.surfaceVariant
        BubbleDesign.TACTICAL_HUD -> Color(0xFF090D16)
        BubbleDesign.ROUTE_CARD -> Color(0xFF111827)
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

    private var lastPassthroughApplied: Boolean? = null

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
                val showDpm = AppPrefs.isBubbleShowDpmEnabled(applicationContext)
                val showMpm = AppPrefs.isBubbleShowMpmEnabled(applicationContext)
                val showCustomer = AppPrefs.isBubbleShowCustomerEnabled(applicationContext)
                val cmdQuickMsg = AppPrefs.isBubbleCmdQuickMsgEnabled(applicationContext)
                val cmdSaveSnap = AppPrefs.isBubbleCmdSaveSnapEnabled(applicationContext)
                val cmdScanNow = AppPrefs.isBubbleCmdScanNowEnabled(applicationContext)

                LaunchedEffect(passthrough) {
                    forceOverlayRefresh(passthrough)
                }

                val liveOfferHeadline = String.format(
                    java.util.Locale.US,
                    "$%.2f • %.1f mi",
                    bubbleState.payout,
                    bubbleState.miles
                )
                val liveStoreText = bubbleState.merchant.ifBlank { activeStore.ifBlank { "Buscando ofertas" } }
                val liveCustomerText = activeCust.ifBlank { "Sin detectar" }
                val liveMinutesText = "${bubbleState.minutes} min"
                val liveDpmText = if (bubbleState.miles > 0.0) {
                    String.format(java.util.Locale.US, "$%.2f/mi", bubbleState.payout / bubbleState.miles)
                } else {
                    "$0.00/mi"
                }
                val liveMpmText = if (bubbleState.miles > 0.0 && bubbleState.minutes > 0) {
                    String.format(java.util.Locale.US, "%.1fm/mi", bubbleState.minutes.toDouble() / bubbleState.miles)
                } else {
                    "0.0m/mi"
                }

                FourDesignOfferBubbleRoot(
                    expanded = bubbleState.expanded,
                    autoClickOn = !botPaused,
                    offerHeadline = liveOfferHeadline,
                    storeText = liveStoreText,
                    customerText = liveCustomerText,
                    minutesText = liveMinutesText,
                    dpmText = liveDpmText,
                    mpmText = liveMpmText,
                    showTime = showTime,
                    showDpm = showDpm,
                    showMpm = showMpm,
                    showCustomer = showCustomer,
                    templates = templates,
                    autoMsgOn = autoMsgOn,
                    dynVarsOn = dynVarsOn,
                    onToggleExpand = { AppPrefs.setBubbleExpanded(!bubbleState.expanded) },
                    onDrag = { dx, dy -> moveBubbleBy(dx, dy) },
                    onMinimize = { AppPrefs.setBubbleExpanded(false) },
                    onClose = {
                        AppPrefs.setBubbleEnabled(applicationContext, false)
                        stopSelf()
                    },
                    onForceScan = {
                        AppPrefs.requestImmediateScan()
                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                            android.widget.Toast.makeText(applicationContext, "Escaneando pantalla...", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    },
                    onToggleAutoClick = { activeNow ->
                        AppPrefs.setBotPaused(applicationContext, !activeNow)
                    },
                    onOpenApp = {
                        openDashPilotMainApp()
                    },
                    onCopyAll = {
                        val summary = "Oferta: $liveOfferHeadline | Tienda: $liveStoreText | Cliente: $liveCustomerText | Dir: ${bubbleState.address}"
                        copyText(summary)
                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                            android.widget.Toast.makeText(applicationContext, "Datos de la oferta copiados", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    },
                    onSaveSnapshot = {
                        AppPrefs.saveCurrentBubbleSnapshot(applicationContext)
                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                            android.widget.Toast.makeText(applicationContext, "Snapshot guardado", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    },
                    onToggleAutoMsg = { next ->
                        autoMsgOn = next
                        AppPrefs.setAutoMessagesMasterEnabled(applicationContext, next)
                    },
                    onToggleDynVars = { next ->
                        AppPrefs.setDynamicVarsEnabled(applicationContext, next)
                    },
                    onSendQuickTemplate = { tpl ->
                        val resolved = AppPrefs.formatMessageForCurrentContext(applicationContext, tpl.body)
                        copyText(resolved)
                        AppPrefs.queueBubbleManualMessage(resolved)
                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                            android.widget.Toast.makeText(applicationContext, "Mensaje enviado/copiado", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }
                )
            }
        }

        var startX = 0f
        var startY = 0f
        var dragging = false
        // Arrastre manejado nativamente en Compose con detectDragGestures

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

    @OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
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
            // Punto de estado de autoclick + indicador de voz activa en burbuja minimizada
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(if (autoclickActive) neonGreen else neonRed)
            )
            val voiceListeningNow = VoiceCommandController.isListening
            val offerActiveNow = VoiceCommandController.hasActiveOfferDetected || state.hasOffer
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            voiceListeningNow -> Color(0xFF38BDF8)
                            offerActiveNow -> Color(0xFFFBBF24)
                            else -> theme.textSecondary.copy(alpha = 0.45f)
                        }
                    )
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
                modifier = Modifier.combinedClickable(
                    onClick = { onToggleExpand() },
                    onDoubleClick = {
                        com.dashpilotauto.app.data.AppPrefs.requestImmediateScan()
                        VoiceCommandController.startListening(bubbleCtx, com.dashpilotauto.app.data.AppPrefs.voiceLocaleTag)
                    }
                ),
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

                    // Barra táctica del driver: Copiar Info (*), Reiniciar Zona Fría (*), Cambiar Perfil (*)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = theme.elevatedSurface,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f).clickable {
                                val storeLabel = activeStore.ifBlank { state.merchant }
                                val custLabel = com.dashpilotauto.app.data.AppPrefs.activeCustomerName.value.ifBlank { "Cliente" }
                                val addrLabel = state.address.ifBlank { "Sin dirección" }
                                val pinPart = if (savedPin.isNotBlank()) " • PIN: $savedPin" else ""
                                val fullPack = "$storeLabel | $custLabel | $addrLabel$pinPart"
                                try {
                                    val cm = bubbleCtx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                    cm.setPrimaryClip(android.content.ClipData.newPlainText("DashPilot Info", fullPack))
                                } catch (_: Exception) {}
                                android.widget.Toast.makeText(bubbleCtx, "Info copiada: $storeLabel", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Copiar Info", color = Color(0xFF38BDF8), fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                Text(" *", color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.Black)
                            }
                        }

                        Surface(
                            color = theme.elevatedSurface,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f).clickable {
                                com.dashpilotauto.app.service.DeadTimeMonitor.resetStreak()
                                android.widget.Toast.makeText(bubbleCtx, "Zona Fría reiniciada a 0m", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("0m Zona", color = Color(0xFF7DD3FC), fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                Text(" *", color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.Black)
                            }
                        }

                        Surface(
                            color = theme.elevatedSurface,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f).clickable {
                                val st = com.dashpilotauto.app.data.DashPilotStateHolder.state.value
                                if (st.profiles.isNotEmpty()) {
                                    val nextIdx = (st.activeProfileIndex + 1).mod(st.profiles.size)
                                    com.dashpilotauto.app.data.DashPilotStateHolder.selectProfile(nextIdx)
                                    val nextName = st.profiles[nextIdx].name
                                    android.widget.Toast.makeText(bubbleCtx, "Perfil: $nextName", android.widget.Toast.LENGTH_SHORT).show()
                                }
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Perfil", color = Color(0xFF4ADE80), fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                Text(" *", color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.Black)
                            }
                        }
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

                                        // Fase 3: Boton rapido Solo Voz + Diagnostico en vivo del ultimo comando
                    val currentDecisionMode = com.dashpilotauto.app.voice.VoiceCommandEngine.decisionMode.collectAsState().value
                    val isSoloVoice = currentDecisionMode == com.dashpilotauto.app.voice.AutomationDecisionMode.VOICE_COMMANDS
                    val lastHeard = VoiceCommandController.lastRecognizedText
                    val lastVoiceStatus = VoiceCommandController.lastStatusMessage

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = if (isSoloVoice) Color(0xFF0284C7) else theme.elevatedSurface,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    if (isSoloVoice) {
                                        com.dashpilotauto.app.voice.VoiceCommandEngine.setDecisionMode(
                                            bubbleCtx,
                                            com.dashpilotauto.app.voice.AutomationDecisionMode.FILTERS
                                        )
                                    } else {
                                        com.dashpilotauto.app.data.AppPrefs.voiceCommandsEnabled = true
                                        com.dashpilotauto.app.voice.VoiceCommandEngine.setDecisionMode(
                                            bubbleCtx,
                                            com.dashpilotauto.app.voice.AutomationDecisionMode.VOICE_COMMANDS
                                        )
                                        VoiceCommandController.startListening(
                                            bubbleCtx,
                                            com.dashpilotauto.app.data.AppPrefs.voiceLocaleTag
                                        )
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = if (isSoloVoice) "Modo: Solo Voz" else "Activar Solo Voz",
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text("", color = Color(0xFFEF4444), fontWeight = FontWeight.Black, fontSize = 12.sp)
                            }
                        }
                        Surface(
                            color = theme.elevatedSurface,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.clickable {
                                VoiceCommandController.startListening(
                                    bubbleCtx,
                                    com.dashpilotauto.app.data.AppPrefs.voiceLocaleTag
                                )
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = if (VoiceCommandController.hasActiveOfferDetected || state.hasOffer) "Oír Oferta" else "Oír Comando",
                                    color = Color(0xFF38BDF8),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text("", color = Color(0xFFEF4444), fontWeight = FontWeight.Black, fontSize = 12.sp)
                            }
                        }
                    }

                    if (lastHeard.isNotBlank() || lastVoiceStatus != "Listo") {
                        Surface(
                            color = theme.elevatedSurface.copy(alpha = 0.85f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                                if (lastHeard.isNotBlank()) {
                                    Text(
                                        text = "Voz: \"$lastHeard\"",
                                        color = theme.textPrimary,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
                                Text(
                                    text = "Estado: $lastVoiceStatus",
                                    color = theme.textSecondary,
                                    fontSize = 9.sp,
                                    maxLines = 1
                                )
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

// === FOUR_BUBBLE_LAYOUTS_START ===
@Composable
private fun BubbleInlineSettingsPanel(
    isLightSurface: Boolean,
    onSaveSnapshot: () -> Unit,
    onOpenApp: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var showTimeLocal by remember { mutableStateOf(AppPrefs.isBubbleShowTimeEnabled(context)) }
    var showDpmLocal by remember { mutableStateOf(AppPrefs.isBubbleShowDpmEnabled(context)) }
    var showMpmLocal by remember { mutableStateOf(AppPrefs.isBubbleShowMpmEnabled(context)) }
    var showCustLocal by remember { mutableStateOf(AppPrefs.isBubbleShowCustomerEnabled(context)) }

    val panelBg = if (isLightSurface) Color(0xFFD5DFEA) else Color(0x550F172A)
    val textColor = if (isLightSurface) Color(0xFF0F172A) else Color.White

    androidx.compose.material3.Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
        color = panelBg,
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x5538BDF8)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Ajuste Rápido de Burbuja", color = Color(0xFF38BDF8), fontWeight = FontWeight.Black, fontSize = 12.sp)

            // Selector rápido de los 4 modelos en vivo
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("Cristal", "Relieve", "Cyber", "M3").forEachIndexed { idx, lbl ->
                    val sel = AppPrefs.bubbleThemeIndex == idx
                    androidx.compose.material3.Surface(
                        onClick = { AppPrefs.bubbleThemeIndex = idx },
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
                        color = if (sel) Color(0xFF0EA5E9) else Color(0x3364748B),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 5.dp)) {
                            Text(lbl, color = if (sel) Color.White else textColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Toggles de métricas visibles
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(
                    Triple("Min", showTimeLocal) { v: Boolean -> showTimeLocal = v; AppPrefs.setBubbleShowTimeEnabled(context, v) },
                    Triple("$/mi", showDpmLocal) { v: Boolean -> showDpmLocal = v; AppPrefs.setBubbleShowDpmEnabled(context, v) },
                    Triple("m/mi", showMpmLocal) { v: Boolean -> showMpmLocal = v; AppPrefs.setBubbleShowMpmEnabled(context, v) },
                    Triple("Cliente", showCustLocal) { v: Boolean -> showCustLocal = v; AppPrefs.setBubbleShowCustomerEnabled(context, v) }
                ).forEach { (lbl, checked, onToggle) ->
                    androidx.compose.material3.Surface(
                        onClick = { onToggle(!checked) },
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
                        color = if (checked) Color(0x3322C55E) else Color(0x2264748B),
                        border = androidx.compose.foundation.BorderStroke(1.dp, if (checked) Color(0xFF22C55E) else Color(0x4494A3B8)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 5.dp)) {
                            Text(lbl, color = if (checked) Color(0xFF22C55E) else textColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                androidx.compose.material3.Button(
                    onClick = onSaveSnapshot,
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9), contentColor = Color.White),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    modifier = Modifier.weight(1f)
                ) { Text("Snapshot", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                androidx.compose.material3.Button(
                    onClick = onOpenApp,
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Color(0xFF334155), contentColor = Color.White),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    modifier = Modifier.weight(1f)
                ) { Text("Abrir App", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            }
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
            androidx.compose.material3.Surface(
                onClick = { onToggleAutoMsg(!autoMsgOn) },
                shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                color = if (autoMsgOn) Color(0x3322C55E) else Color(0x22EF4444),
                border = androidx.compose.foundation.BorderStroke(1.dp, if (autoMsgOn) Color(0xFF22C55E) else Color(0xFFEF4444)),
                modifier = Modifier.weight(1f)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp)) {
                    Text(if (autoMsgOn) "AutoMsg: ON" else "AutoMsg: OFF", color = if (autoMsgOn) Color(0xFF22C55E) else Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
            androidx.compose.material3.Surface(
                onClick = { onToggleDynVars(!dynVarsOn) },
                shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                color = if (dynVarsOn) Color(0x3338BDF8) else Color(0x2264748B),
                border = androidx.compose.foundation.BorderStroke(1.dp, if (dynVarsOn) Color(0xFF38BDF8) else Color(0xFF64748B)),
                modifier = Modifier.weight(1f)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp)) {
                    Text(if (dynVarsOn) "Vars: ON" else "Vars: OFF", color = if (dynVarsOn) Color(0xFF38BDF8) else textColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (templates.isEmpty()) {
            Text("Sin plantillas guardadas", color = textColor.copy(alpha = 0.7f), fontSize = 12.sp)
        } else {
            templates.take(4).forEach { tpl ->
                androidx.compose.material3.Surface(
                    onClick = { onSendQuickTemplate(tpl) },
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                    color = cardBg,
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x4438BDF8)),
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
private fun BubbleMiniActionRing(
    autoClickOn: Boolean,
    showCloseBtn: Boolean,
    showScanBtn: Boolean,
    showVoiceBtn: Boolean,
    onToggleAutoClick: (Boolean) -> Unit,
    onForceScan: () -> Unit,
    onTriggerVoice: () -> Unit,
    onClose: () -> Unit
) {
    androidx.compose.material3.Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
        color = Color(0xCC0F172A),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x6638BDF8)),
        shadowElevation = 4.dp
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Text(
                text = if (autoClickOn) "⏸" else "▶",
                color = if (autoClickOn) Color(0xFF4ADE80) else Color(0xFFFBBF24),
                fontSize = 11.sp,
                fontWeight = FontWeight.Black,
                modifier = Modifier.clickable { onToggleAutoClick(!autoClickOn) }.padding(horizontal = 2.dp)
            )
            if (showScanBtn) {
                Text(
                    text = "↻",
                    color = Color(0xFF38BDF8),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.clickable { onForceScan() }.padding(horizontal = 2.dp)
                )
            }
            if (showVoiceBtn) {
                Text(
                    text = "🎙",
                    fontSize = 11.sp,
                    modifier = Modifier.clickable { onTriggerVoice() }.padding(horizontal = 2.dp)
                )
            }
            if (showCloseBtn) {
                Text(
                    text = "✕",
                    color = Color(0xFFF87171),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.clickable { onClose() }.padding(horizontal = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun BubbleExtraCommandsBar(
    onClose: () -> Unit,
    onForceScan: () -> Unit,
    onSaveSnapshot: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val cfgVer = AppPrefs.bubbleConfigVersion
    val showAccept = remember(cfgVer) { AppPrefs.isBubbleCmdAcceptEnabled(context) }
    val showReject = remember(cfgVer) { AppPrefs.isBubbleCmdRejectEnabled(context) }
    val showPause5m = remember(cfgVer) { AppPrefs.isBubbleCmdPause5mEnabled(context) }
    val showGas15 = remember(cfgVer) { AppPrefs.isBubbleCmdGas15Enabled(context) }
    val showVoice = remember(cfgVer) { AppPrefs.isBubbleCmdVoiceEnabled(context) }
    val showColdZone = remember(cfgVer) { AppPrefs.isBubbleCmdColdZoneEnabled(context) }
    val showSnap = remember(cfgVer) { AppPrefs.isBubbleCmdSaveSnapEnabled(context) }
    val showClose = remember(cfgVer) { AppPrefs.isBubbleCloseBtnEnabled(context) }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        if (showAccept || showReject) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (showAccept) {
                    androidx.compose.material3.Surface(
                        onClick = {
                            if (AppPrefs.triggerBubbleCommand(context, "ACCEPT")) {
                                AppPrefs.recordManualBubbleDecision(context, true, "Aceptada desde Burbuja")
                                AppPrefs.setBotPaused(context, false)
                                android.widget.Toast.makeText(context, "Aceptar enviado a Accesibilidad", android.widget.Toast.LENGTH_SHORT).show()
                            } else {
                                android.widget.Toast.makeText(context, "Activa el comando Aceptar en Burbuja", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        },
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                        color = Color(0x3322C55E),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF22C55E)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 6.dp)) {
                            Text("Aceptar", color = Color(0xFF4ADE80), fontSize = 11.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
                if (showReject) {
                    androidx.compose.material3.Surface(
                        onClick = {
                            if (AppPrefs.triggerBubbleCommand(context, "REJECT")) {
                                AppPrefs.recordManualBubbleDecision(context, false, "Rechazada desde Burbuja")
                                android.widget.Toast.makeText(context, "Rechazar enviado a Accesibilidad", android.widget.Toast.LENGTH_SHORT).show()
                            } else {
                                android.widget.Toast.makeText(context, "Activa el comando Rechazar en Burbuja", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        },
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                        color = Color(0x33EF4444),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFEF4444)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 6.dp)) {
                            Text("Rechazar", color = Color(0xFFF87171), fontSize = 11.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }
        }

        val quickChips = buildList<Triple<String, Color, () -> Unit>> {
            if (showPause5m) add(Triple("Pausa 5m", Color(0xFFFBBF24)) {
                AppPrefs.setBotPaused(context, true)
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                    AppPrefs.setBotPaused(context, false)
                }, 5 * 60 * 1000L)
                android.widget.Toast.makeText(context, "Autoclick pausado por 5 min", android.widget.Toast.LENGTH_SHORT).show()
            })
            if (showGas15) add(Triple("+$15 Gas", Color(0xFF38BDF8)) {
                android.widget.Toast.makeText(context, "+$15 Gas registrado en jornada", android.widget.Toast.LENGTH_SHORT).show()
            })
            if (showVoice) add(Triple("🎙 Voz", Color(0xFF10B981)) {
                if (AppPrefs.voiceCommandsEnabled) {
                    com.dashpilotauto.app.service.VoiceCommandController.startListening(context, AppPrefs.voiceLocaleTag)
                    android.widget.Toast.makeText(context, "Escuchando comando de voz...", android.widget.Toast.LENGTH_SHORT).show()
                } else {
                    android.widget.Toast.makeText(context, "Activa Comandos de Voz primero", android.widget.Toast.LENGTH_SHORT).show()
                }
            })
            if (showColdZone) add(Triple("❄ Zona", Color(0xFF7DD3FC)) {
                com.dashpilotauto.app.service.DeadTimeMonitor.resetStreak()
                android.widget.Toast.makeText(context, "Contador de Zona Fría reiniciado", android.widget.Toast.LENGTH_SHORT).show()
            })
            if (showSnap) add(Triple("📷 Snap", Color(0xFFA78BFA)) { onSaveSnapshot() })
            if (showClose) add(Triple("✕ Quitar", Color(0xFFF87171)) { onClose() })
        }

        quickChips.chunked(3).forEach { rowItems ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                rowItems.forEach { (label, tint, action) ->
                    androidx.compose.material3.Surface(
                        onClick = action,
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(9.dp),
                        color = tint.copy(alpha = 0.14f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, tint.copy(alpha = 0.55f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 5.dp, horizontal = 3.dp)) {
                            Text(label, color = tint, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DrivingBubbleControlPanel(
    voiceModeEnabled: Boolean,
    onToggleVoiceMode: (Boolean) -> Unit,
    autoClickOn: Boolean,
    onToggleAutoClick: (Boolean) -> Unit,
    tenMinTimerActive: Boolean,
    tenMinRemainingSec: Int,
    onToggleTenMinTimer: () -> Unit,
    autoMinimizeSeconds: Int,
    onCycleAutoMinimize: () -> Unit,
    onOpenApp: () -> Unit,
    onCopyAll: () -> Unit,
    onForceScan: () -> Unit
,
    onMinimize: () -> Unit = {}) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            androidx.compose.material3.FilledTonalButton(
                onClick = {
                    val nextVoice = !voiceModeEnabled
                    onToggleVoiceMode(nextVoice)
                    onToggleAutoClick(!nextVoice)
                },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = if (voiceModeEnabled) "Voz: ON" else "Voz: OFF",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    softWrap = false
                )
            }
            androidx.compose.material3.FilledTonalButton(
                onClick = { onToggleAutoClick(!autoClickOn) },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = if (autoClickOn) "Auto: ACTIVO" else "Auto: PAUSA",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            androidx.compose.material3.Button(
                onClick = onToggleTenMinTimer,
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFFBBF24),
                    contentColor = Color(0xFF0F172A)
                ),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.weight(1f)
            ) {
                val mins = tenMinRemainingSec / 60
                val secs = tenMinRemainingSec % 60
                Text(
                    text = if (tenMinTimerActive) String.format(java.util.Locale.US, "10 min (%d:%02d)", mins, secs) else "10 min",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    softWrap = false
                )
            }
            androidx.compose.material3.FilledTonalButton(
                onClick = onCycleAutoMinimize,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "Cierre: ${autoMinimizeSeconds}s",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false
                )
            }
            androidx.compose.material3.FilledTonalButton(
                onClick = onMinimize,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "Minimizar",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            androidx.compose.material3.FilledTonalButton(
                onClick = onForceScan,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text("Mensajes / Scan", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
            androidx.compose.material3.FilledTonalButton(
                onClick = onCopyAll,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text("Ajustes / Copiar", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
            androidx.compose.material3.Button(
                onClick = onOpenApp,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text("Ir a App", fontSize = 11.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
private fun FourDesignOfferBubbleRoot(
    expanded: Boolean,
    autoClickOn: Boolean,
    offerHeadline: String,
    storeText: String,
    customerText: String,
    minutesText: String,
    dpmText: String,
    mpmText: String,
    showTime: Boolean,
    showDpm: Boolean,
    showMpm: Boolean,
    showCustomer: Boolean,
    templates: List<QuickMessageTemplate>,
    autoMsgOn: Boolean,
    dynVarsOn: Boolean,
    onToggleExpand: () -> Unit,
    onDrag: (Float, Float) -> Unit,
    onMinimize: () -> Unit,
    onClose: () -> Unit,
    onForceScan: () -> Unit,
    onToggleAutoClick: (Boolean) -> Unit,
    onOpenApp: () -> Unit,
    onCopyAll: () -> Unit,
    onSaveSnapshot: () -> Unit,
    onToggleAutoMsg: (Boolean) -> Unit,
    onToggleDynVars: (Boolean) -> Unit,
    onSendQuickTemplate: (QuickMessageTemplate) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val design = BubbleDesign.values().getOrElse(AppPrefs.bubbleThemeIndex) { BubbleDesign.GLASSMORPHISM }
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Oferta, 1 = Mensajes
    var inlineCfgOpen by remember { mutableStateOf(false) }
    var pillCfgOpen by remember { mutableStateOf(false) }
    var showPillHud by remember { mutableStateOf(true) }
    var showPillCopy by remember { mutableStateOf(true) }
    var showPillScan by remember { mutableStateOf(false) }
    var pillVariantIndex by remember { mutableIntStateOf(0) } // 0 = Círculo $/mi/min, 1 = Cápsula AUTO+Copiar, 2 = Doble Chip $/mi+Scan, 3 = Orbe Precio
    var sizePresetIndex by remember { mutableIntStateOf(1) } // 0 = 58dp, 1 = 66dp, 2 = 76dp
    var layoutModeIndex by remember { mutableIntStateOf(0) } // 0 = Grupos, 1 = Compacto
    var voiceModeEnabled by remember { mutableStateOf(false) }
    var tenMinTimerActive by remember { mutableStateOf(false) }
    var tenMinRemainingSec by remember { mutableIntStateOf(600) }
    var verdictSymbol by remember { mutableStateOf<String?>(null) } // "✓" o "✕"
    var verdictIsAccept by remember { mutableStateOf(true) }
    var autoMinimizeSeconds by remember { mutableIntStateOf(2) } // 1 o 2 segundos
    var customWidthDp by remember { mutableIntStateOf(256) } // 220..320 dp
    var customHeightPaddingDp by remember { mutableIntStateOf(10) } // 8..22 dp
    var freeScaleFactor by remember { mutableFloatStateOf(1.0f) } // 0.85f..1.35f

    LaunchedEffect(tenMinTimerActive) {
        if (tenMinTimerActive) {
            if (tenMinRemainingSec <= 0) tenMinRemainingSec = 600
            while (tenMinTimerActive && tenMinRemainingSec > 0) {
                kotlinx.coroutines.delay(1000L)
                tenMinRemainingSec -= 1
            }
            if (tenMinRemainingSec <= 0) {
                tenMinTimerActive = false
                tenMinRemainingSec = 600
            }
        }
    }

    val externalVerdict by AppPrefs.lastVerdictAction.collectAsState()
    val externalVerdictTs by AppPrefs.lastVerdictTimestampMs.collectAsState()

    LaunchedEffect(externalVerdictTs) {
        if (externalVerdictTs > 0L && externalVerdict != null) {
            verdictIsAccept = (externalVerdict == "ACCEPT")
            verdictSymbol = if (verdictIsAccept) "✓" else "✕"
            AppPrefs.lastVerdictAction.value = null
        }
    }

    LaunchedEffect(offerHeadline) {
        if (offerHeadline.isNotBlank() && offerHeadline != "Oferta activa" && !expanded) {
            onToggleExpand()
            kotlinx.coroutines.delay(autoMinimizeSeconds.coerceIn(1, 5) * 1000L)
            if (expanded && verdictSymbol == null) {
                onMinimize()
            }
        }
    }

    LaunchedEffect(verdictSymbol) {
        if (verdictSymbol != null) {
            onToggleExpand()
            kotlinx.coroutines.delay(autoMinimizeSeconds.coerceIn(1, 5) * 1000L)
            verdictSymbol = null
            if (expanded) onMinimize()
        }
    }
    val circleSizeDp = when (sizePresetIndex) {
        0 -> 58.dp
        2 -> 76.dp
        else -> 66.dp
    }
    val uiScale = when (sizePresetIndex) {
        0 -> 0.90f
        2 -> 1.15f
        else -> 1.0f
    }
    val headlineParts = offerHeadline.split("•").map { it.trim() }.filter { it.isNotEmpty() }
    val circlePriceText = headlineParts.firstOrNull()?.ifBlank { "$0.00" } ?: "$0.00"
    val circleMilesText = headlineParts.getOrNull(1) ?: ""
    val circleSubText = remember(circleMilesText, minutesText, showTime) {
        val cleanMin = minutesText.replace(" min", "m").trim()
        val items = buildList {
            if (circleMilesText.isNotBlank()) add(circleMilesText)
            if (showTime && cleanMin.isNotBlank()) add(cleanMin)
        }
        items.joinToString(" • ")
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .padding(4.dp)
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDrag(dragAmount.x, dragAmount.y)
                }
            }
    ) {
        val pillBg = when (design) {
            BubbleDesign.GLASSMORPHISM -> Color(0x991E293B)
            BubbleDesign.NEUMORPHISM -> Color(0xFFE6ECF2)
            BubbleDesign.NEON_CYBERPUNK -> Color(0xEB070B14)
            BubbleDesign.MATERIAL_YOU -> MaterialTheme.colorScheme.surfaceVariant
            BubbleDesign.TACTICAL_HUD -> Color(0xF2090D16)
            BubbleDesign.ROUTE_CARD -> Color(0xF2111827)
        }
        val pillBorder = when (design) {
            BubbleDesign.GLASSMORPHISM -> Color(0x88E2E8F0)
            BubbleDesign.NEUMORPHISM -> Color(0xFFB8C4D4)
            BubbleDesign.NEON_CYBERPUNK -> Color(0xFF00FFCC)
            BubbleDesign.MATERIAL_YOU -> MaterialTheme.colorScheme.primary
            BubbleDesign.TACTICAL_HUD -> Color(0xFF38BDF8)
            BubbleDesign.ROUTE_CARD -> Color(0xFFFBBF24)
        }
        val pillText = if (design == BubbleDesign.NEUMORPHISM) Color(0xFF0F172A) else Color.White
        val hudBadgeLabel = remember(offerHeadline, dpmText, autoClickOn) {
            val modeTag = if (autoClickOn) "AUTO" else "PAUSA"
            val dpmPart = if (showDpm && dpmText.isNotBlank()) " • $dpmText" else ""
            "$modeTag$dpmPart"
        }
        val pillShape = if (design == BubbleDesign.NEON_CYBERPUNK) {
            androidx.compose.foundation.shape.RoundedCornerShape(10.dp)
        } else {
            androidx.compose.foundation.shape.RoundedCornerShape(50)
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(circleSizeDp + 6.dp)
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        onDrag(dragAmount.x, dragAmount.y)
                    }
                }
        ) {
            androidx.compose.material3.Surface(
                shape = androidx.compose.foundation.shape.CircleShape,
                color = pillBg,
                border = androidx.compose.foundation.BorderStroke(
                    width = 1.6.dp,
                    color = if (autoClickOn) Color(0xFF22C55E) else pillBorder
                ),
                shadowElevation = if (design == BubbleDesign.NEUMORPHISM) 6.dp else 4.dp,
                modifier = Modifier
                    .size(circleSizeDp)
                    .clickable { onToggleExpand() }
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 4.dp)
                ) {
                    Text(
                        text = circlePriceText,
                        color = pillText,
                        fontWeight = FontWeight.Black,
                        fontSize = (14.5f * uiScale).sp,
                        maxLines = 1,
                        softWrap = false
                    )
                    if (pillVariantIndex != 3 && circleSubText.isNotBlank()) {
                        Text(
                            text = circleSubText,
                            color = if (design == BubbleDesign.NEUMORPHISM) Color(0xFF334155) else Color(0xFF94A3B8),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = (9f * uiScale).sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
            Text(
                text = "",
                color = Color(0xFFEF4444),
                fontWeight = FontWeight.Black,
                fontSize = 12.sp,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 2.dp, top = 1.dp)
                    .clickable { onToggleAutoClick(!autoClickOn) }
            )
            if (tenMinTimerActive) {
                val progressFraction = (tenMinRemainingSec.coerceAtLeast(0).toFloat() / 600f).coerceIn(0f, 1f)
                androidx.compose.foundation.Canvas(modifier = Modifier.size(circleSizeDp + 5.dp)) {
                    drawArc(
                        color = Color(0xFFFBBF24),
                        startAngle = -90f,
                        sweepAngle = 360f * progressFraction,
                        useCenter = false,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3.dp.toPx())
                    )
                }
            }
            androidx.compose.material3.Surface(
                color = if (tenMinTimerActive) Color(0xFFF59E0B) else Color(0xFFFBBF24),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .clickable {
                        if (!tenMinTimerActive) {
                            tenMinRemainingSec = 600
                            tenMinTimerActive = true
                        } else {
                            tenMinTimerActive = false
                        }
                    }
            ) {
                val pct = ((tenMinRemainingSec.coerceAtLeast(0).toFloat() / 600f) * 100f).toInt()
                Text(
                    text = if (tenMinTimerActive) "10 min $pct%" else "10 min",
                    color = Color(0xFF0F172A),
                    fontWeight = FontWeight.Black,
                    fontSize = 8.5.sp,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                )
            }
            if (verdictSymbol != null) {
                androidx.compose.material3.Surface(
                    color = if (verdictIsAccept) Color(0xFF16A34A) else Color(0xFFDC2626),
                    shape = androidx.compose.foundation.shape.CircleShape,
                    modifier = Modifier.align(Alignment.TopStart)
                ) {
                    Text(
                        text = verdictSymbol ?: "",
                        color = Color.White,
                        fontWeight = FontWeight.Black,
                        fontSize = 11.sp,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }
            if (pillVariantIndex == 1 || pillVariantIndex == 2) {
                Surface(
                    color = if (pillVariantIndex == 1) Color(0xFF2563EB) else Color(0xFF0284C7),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .clickable {
                            if (pillVariantIndex == 1) {
                                val quickCopy = "$circlePriceText | ${circleSubText.ifBlank { "sin datos" }}"
                                val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                                cm?.setPrimaryClip(android.content.ClipData.newPlainText("DashPilotOrden", quickCopy))
                                android.widget.Toast.makeText(context, "Copiado *", android.widget.Toast.LENGTH_SHORT).show()
                            } else {
                                AppPrefs.requestImmediateScan()
                                android.widget.Toast.makeText(context, "Escaneando orden *", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }
                ) {
                    Text(
                        text = if (pillVariantIndex == 1) "Copiar *" else "Scan *",
                        color = Color.White,
                        fontWeight = FontWeight.Black,
                        fontSize = 8.sp,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }
        }

        if (expanded) {
            androidx.compose.material3.Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xF20B1324),
                border = androidx.compose.foundation.BorderStroke(
                    width = if (tenMinTimerActive) 2.dp else 1.2.dp,
                    color = if (tenMinTimerActive) Color(0xFFFBBF24) else Color(0xFF38BDF8)
                ),
                modifier = Modifier.width(customWidthDp.coerceIn(220, 330).dp)
            ) {
                Column(
                    modifier = Modifier.padding(customHeightPaddingDp.coerceIn(8, 20).dp),
                    verticalArrangement = Arrangement.spacedBy((6f * freeScaleFactor).coerceIn(4f, 12f).dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        androidx.compose.material3.FilledTonalButton(
                            onClick = {
                                val nextVoice = !voiceModeEnabled
                                voiceModeEnabled = nextVoice
                                onToggleAutoClick(!nextVoice)
                            },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 3.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = if (voiceModeEnabled) "Voz: ON" else "Voz: OFF",
                                fontSize = (11f * freeScaleFactor).coerceIn(9f, 14f).sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        androidx.compose.material3.FilledTonalButton(
                            onClick = { onToggleAutoClick(!autoClickOn) },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 3.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = if (autoClickOn) "Auto: ON" else "Auto: PAUSA",
                                fontSize = (11f * freeScaleFactor).coerceIn(9f, 14f).sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        androidx.compose.material3.Button(
                            onClick = {
                                if (!tenMinTimerActive) {
                                    tenMinRemainingSec = 600
                                    tenMinTimerActive = true
                                } else {
                                    tenMinTimerActive = false
                                }
                            },
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFFBBF24),
                                contentColor = Color(0xFF0F172A)
                            ),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 3.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            val m = tenMinRemainingSec / 60
                            val s = tenMinRemainingSec % 60
                            Text(
                                text = if (tenMinTimerActive) String.format(java.util.Locale.US, "10 min (%d:%02d)", m, s) else "10 min",
                                fontSize = (11f * freeScaleFactor).coerceIn(9f, 14f).sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        androidx.compose.material3.FilledTonalButton(
                            onClick = { autoMinimizeSeconds = if (autoMinimizeSeconds == 1) 2 else 1 },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 3.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "Cierre ${autoMinimizeSeconds}s",
                                fontSize = (11f * freeScaleFactor).coerceIn(9f, 14f).sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        androidx.compose.material3.FilledTonalButton(
                            onClick = onMinimize,
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 3.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "Minimizar",
                                fontSize = (11f * freeScaleFactor).coerceIn(9f, 14f).sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        androidx.compose.material3.FilledTonalButton(
                            onClick = { activeTab = 1 },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 3.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Mensajes", fontSize = (10.5f * freeScaleFactor).coerceIn(9f, 13f).sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                        androidx.compose.material3.FilledTonalButton(
                            onClick = { inlineCfgOpen = !inlineCfgOpen },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 3.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Ajustes", fontSize = (10.5f * freeScaleFactor).coerceIn(9f, 13f).sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                        androidx.compose.material3.Button(
                            onClick = onOpenApp,
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 3.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Ir a App", fontSize = (10.5f * freeScaleFactor).coerceIn(9f, 13f).sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        androidx.compose.material3.FilledTonalButton(
                            onClick = { customWidthDp = if (customWidthDp >= 320) 224 else customWidthDp + 24 },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Ancho ${customWidthDp}", fontSize = 9.5.sp, maxLines = 1, softWrap = false)
                        }
                        androidx.compose.material3.FilledTonalButton(
                            onClick = { customHeightPaddingDp = if (customHeightPaddingDp >= 18) 8 else customHeightPaddingDp + 4 },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Alto ${customHeightPaddingDp}", fontSize = 9.5.sp, maxLines = 1, softWrap = false)
                        }
                        androidx.compose.material3.FilledTonalButton(
                            onClick = { freeScaleFactor = if (freeScaleFactor >= 1.25f) 0.90f else (freeScaleFactor + 0.10f) },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(String.format(java.util.Locale.US, "Escala %.1fx", freeScaleFactor), fontSize = 9.5.sp, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
        if (false && expanded) {
            val effScale = (uiScale * freeScaleFactor).coerceIn(0.8f, 1.45f)
            androidx.compose.material3.Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xF20B1324),
                border = androidx.compose.foundation.BorderStroke(
                    width = if (tenMinTimerActive) 2.2.dp else 1.4.dp,
                    color = if (tenMinTimerActive) Color(0xFFFBBF24) else pillBorder
                ),
                modifier = Modifier.width(customWidthDp.coerceIn(210, 340).dp)
            ) {
                Column(
                    modifier = Modifier.padding(customHeightPaddingDp.coerceIn(8, 22).dp),
                    verticalArrangement = Arrangement.spacedBy((7f * effScale).coerceIn(5f, 14f).dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        androidx.compose.material3.FilledTonalButton(
                            onClick = { customWidthDp = if (customWidthDp >= 310) 224 else customWidthDp + 28 },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Ancho ${customWidthDp}dp", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                        androidx.compose.material3.FilledTonalButton(
                            onClick = { customHeightPaddingDp = if (customHeightPaddingDp >= 20) 8 else customHeightPaddingDp + 4 },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Alto ${customHeightPaddingDp}dp", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                        androidx.compose.material3.FilledTonalButton(
                            onClick = { freeScaleFactor = if (freeScaleFactor >= 1.30f) 0.90f else (freeScaleFactor + 0.10f) },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = String.format(java.util.Locale.US, "Escala %.1fx", freeScaleFactor),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.weight(1f)) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = circlePriceText,
                                    color = Color.White,
                                    fontWeight = FontWeight.Black,
                                    fontSize = (16.5f * uiScale).sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = "${circleMilesText.ifBlank { "0.0 mi" }} • $minutesText",
                                    color = Color(0xFFCBD5E1),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (11f * uiScale).sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            
                        }
                        if (showDpm && dpmText.isNotBlank()) {
                            Surface(color = Color(0xFF0F291E), shape = RoundedCornerShape(8.dp)) {
                                Text(
                                    text = dpmText,
                                    color = Color(0xFF4ADE80),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    val liveAddr = AppPrefs.bubbleState.value.address.trim()
                    val orderSummaryFull = buildString {
                        append(offerHeadline.ifBlank { "Oferta" })
                        if (dpmText.isNotBlank()) append(" • $dpmText")
                        if (showMpm && mpmText.isNotBlank()) append(" • $mpmText")
                        append(" | Tienda: $storeText | Cliente: $customerText | Tiempo: $minutesText")
                        if (liveAddr.isNotBlank()) append(" | Dir: $liveAddr")
                    }

                    Surface(
                        color = Color(0xFF0F172A),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "Tienda: $storeText • $minutesText",
                                color = Color(0xFFE2E8F0),
                                fontWeight = FontWeight.Bold,
                                fontSize = (10f * uiScale).sp,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = "Cliente: $customerText${if (showMpm && mpmText.isNotBlank()) " • $mpmText" else ""}",
                                color = Color(0xFF94A3B8),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = (9.5f * uiScale).sp,
                                maxLines = 1,
                                softWrap = false
                            )
                            if (layoutModeIndex == 0 && liveAddr.isNotBlank()) {
                                Text(
                                    text = "Entrega: $liveAddr",
                                    color = Color(0xFFFBBF24),
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = (9.5f * uiScale).sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Surface(
                            color = if (autoClickOn) Color(0xFF16A34A) else Color(0xFFDC2626),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onToggleAutoClick(!autoClickOn) }
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(vertical = 5.dp, horizontal = 4.dp)
                            ) {
                                Text(
                                    text = if (autoClickOn) "Auto ON" else "Auto PAUSA",
                                    color = Color.White,
                                    fontWeight = FontWeight.Black,
                                    fontSize = (9.5f * uiScale).sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(" *", color = Color(0xFFEF4444), fontWeight = FontWeight.Black, fontSize = 10.sp)
                            }
                        }
                        Surface(
                            color = Color(0xFF0284C7),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    AppPrefs.requestImmediateScan()
                                    android.widget.Toast.makeText(context, "Escaneo forzado *", android.widget.Toast.LENGTH_SHORT).show()
                                }
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(vertical = 5.dp, horizontal = 4.dp)
                            ) {
                                Text(
                                    text = "Scan Ya",
                                    color = Color.White,
                                    fontWeight = FontWeight.Black,
                                    fontSize = (9.5f * uiScale).sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(" *", color = Color(0xFFEF4444), fontWeight = FontWeight.Black, fontSize = 10.sp)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Surface(
                            color = Color(0xFF1E293B),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                                    cm?.setPrimaryClip(android.content.ClipData.newPlainText("DashPilotOrdenCompleta", orderSummaryFull))
                                    android.widget.Toast.makeText(context, "Orden copiada *", android.widget.Toast.LENGTH_SHORT).show()
                                }
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(vertical = 5.dp, horizontal = 4.dp)
                            ) {
                                Text(
                                    text = "Copiar Orden",
                                    color = Color(0xFF38BDF8),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (9f * uiScale).sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(" *", color = Color(0xFFEF4444), fontWeight = FontWeight.Black, fontSize = 10.sp)
                            }
                        }
                        Surface(
                            color = Color(0xFF1E293B),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    val navTarget = if (liveAddr.isNotBlank()) liveAddr else storeText
                                    try {
                                        val uri = android.net.Uri.parse("google.navigation:q=${android.net.Uri.encode(navTarget)}")
                                        val mapIntent = android.content.Intent(android.content.Intent.ACTION_VIEW, uri)
                                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                        context.startActivity(mapIntent)
                                    } catch (_: Exception) {
                                        android.widget.Toast.makeText(context, "Ruta: $navTarget", android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                }
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(vertical = 5.dp, horizontal = 4.dp)
                            ) {
                                Text(
                                    text = "Ruta Maps",
                                    color = Color(0xFF4ADE80),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (9f * uiScale).sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(" *", color = Color(0xFFEF4444), fontWeight = FontWeight.Black, fontSize = 10.sp)
                            }
                        }
                        Surface(
                            color = Color(0xFF1E293B),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    AppPrefs.saveCurrentBubbleSnapshot(context)
                                    android.widget.Toast.makeText(context, "Lectura guardada *", android.widget.Toast.LENGTH_SHORT).show()
                                }
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(vertical = 5.dp, horizontal = 4.dp)
                            ) {
                                Text(
                                    text = "Guardar",
                                    color = Color(0xFFFBBF24),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (9f * uiScale).sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(" *", color = Color(0xFFEF4444), fontWeight = FontWeight.Black, fontSize = 10.sp)
                            }
                        }
                    }

                        Surface(
                            color = Color(0xFF1E293B),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.clickable {
                                val entries = BubbleDesign.entries
                                val nextIdx = (design.ordinal + 1).mod(entries.size)
                                AppPrefs.bubbleThemeIndex = nextIdx
                            }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "Modelo",
                                    color = Color(0xFF38BDF8),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = "",
                                    color = Color(0xFFEF4444),
                                    fontWeight = FontWeight.Black,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                        Surface(
                            color = Color(0xFF1E293B),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.clickable { layoutModeIndex = (layoutModeIndex + 1).mod(2) }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = if (layoutModeIndex == 0) "Grupos" else "Compacto",
                                    color = Color(0xFFFBBF24),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (9f * uiScale).sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = "",
                                    color = Color(0xFFEF4444),
                                    fontWeight = FontWeight.Black,
                                    fontSize = (11f * uiScale).sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                        Surface(
                            color = Color(0xFF1E293B),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.clickable { sizePresetIndex = (sizePresetIndex + 1).mod(3) }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "Tamaño",
                                    color = Color(0xFF4ADE80),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (9f * uiScale).sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = "",
                                    color = Color(0xFFEF4444),
                                    fontWeight = FontWeight.Black,
                                    fontSize = (11f * uiScale).sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                        Surface(
                            color = Color(0xFF1E293B),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.clickable { pillVariantIndex = (pillVariantIndex + 1).mod(4) }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "Píldora #${pillVariantIndex + 1}",
                                    color = Color(0xFFF472B6),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (9f * uiScale).sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = "",
                                    color = Color(0xFFEF4444),
                                    fontWeight = FontWeight.Black,
                                    fontSize = (11f * uiScale).sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                    DrivingBubbleControlPanel(
                        voiceModeEnabled = voiceModeEnabled,
                        onToggleVoiceMode = { voiceModeEnabled = it },
                        autoClickOn = autoClickOn,
                        onToggleAutoClick = { nextAuto ->
                            onToggleAutoClick(nextAuto)
                            verdictIsAccept = nextAuto
                            verdictSymbol = if (nextAuto) "✓" else "✕"
                        },
                        tenMinTimerActive = tenMinTimerActive,
                        tenMinRemainingSec = tenMinRemainingSec,
                        onToggleTenMinTimer = {
                            if (!tenMinTimerActive) {
                                tenMinRemainingSec = 600
                                tenMinTimerActive = true
                            } else {
                                tenMinTimerActive = false
                            }
                        },
                        autoMinimizeSeconds = autoMinimizeSeconds,
                        onCycleAutoMinimize = {
                            autoMinimizeSeconds = if (autoMinimizeSeconds == 1) 2 else 1
                        },
                        onOpenApp = onOpenApp,
                        onCopyAll = onCopyAll,
                        onForceScan = onForceScan
                    )
                        Surface(
                            color = Color(0xFF1E293B),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.clickable { pillVariantIndex = (pillVariantIndex + 1).mod(4) }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "Píldora #${pillVariantIndex + 1}",
                                    color = Color(0xFFF472B6),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (9f * uiScale).sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = "",
                                    color = Color(0xFFEF4444),
                                    fontWeight = FontWeight.Black,
                                    fontSize = (11f * uiScale).sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                        Surface(
                            color = Color(0xFF1E293B),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.clickable { pillVariantIndex = (pillVariantIndex + 1).mod(4) }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "Píldora #${pillVariantIndex + 1}",
                                    color = Color(0xFFF472B6),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (9f * uiScale).sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = "",
                                    color = Color(0xFFEF4444),
                                    fontWeight = FontWeight.Black,
                                    fontSize = (11f * uiScale).sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                        Surface(
                            color = if (pillCfgOpen) Color(0xFF0F291E) else Color(0xFF1E293B),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.clickable { pillCfgOpen = !pillCfgOpen }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "Píldora",
                                    color = Color(0xFF4ADE80),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = "",
                                    color = Color(0xFFEF4444),
                                    fontWeight = FontWeight.Black,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    if (pillCfgOpen) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                color = if (showPillHud) Color(0xFF0F291E) else Color(0xFF1E293B),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f).clickable { showPillHud = !showPillHud }
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 4.dp, horizontal = 4.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("HUD", color = if (showPillHud) Color(0xFF4ADE80) else Color(0xFF94A3B8), fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                    Text(" *", color = Color(0xFFEF4444), fontSize = 10.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
                                }
                            }
                            Surface(
                                color = if (showPillCopy) Color(0xFF0F291E) else Color(0xFF1E293B),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f).clickable { showPillCopy = !showPillCopy }
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 4.dp, horizontal = 4.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Copiar", color = if (showPillCopy) Color(0xFF38BDF8) else Color(0xFF94A3B8), fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                    Text(" *", color = Color(0xFFEF4444), fontSize = 10.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
                                }
                            }
                            Surface(
                                color = if (showPillScan) Color(0xFF0F291E) else Color(0xFF1E293B),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f).clickable { showPillScan = !showPillScan }
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 4.dp, horizontal = 4.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Scan", color = if (showPillScan) Color(0xFFFBBF24) else Color(0xFF94A3B8), fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                    Text(" *", color = Color(0xFFEF4444), fontSize = 10.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            color = Color(0xFF111C2E),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = storeText.ifBlank { "Comercio" },
                                color = Color(0xFF38BDF8),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                        }
                        if (showTime && minutesText.isNotBlank()) {
                            Surface(
                                color = Color(0xFF111C2E),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = minutesText,
                                    color = Color(0xFFFBBF24),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            color = Color(0xFF1E293B),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f).clickable { onCopyAll() }
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 5.dp, horizontal = 4.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Copiar", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                Text(" *", color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
                            }
                        }
                        Surface(
                            color = Color(0xFF1E293B),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f).clickable { onForceScan() }
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 5.dp, horizontal = 4.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Escanear", color = Color(0xFF38BDF8), fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                Text(" *", color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
                            }
                        }
                        Surface(
                            color = Color(0xFF1E293B),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f).clickable { onMinimize() }
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 5.dp, horizontal = 4.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Minimizar", color = Color(0xFFFCA5A5), fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                Text(" *", color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }
            when (design) {
                BubbleDesign.GLASSMORPHISM -> GlassmorphismBubbleLayout(
                    activeTab = activeTab,
                    onSelectTab = { activeTab = it },
                    inlineCfgOpen = inlineCfgOpen,
                    onToggleInlineCfg = { inlineCfgOpen = !inlineCfgOpen },
                    autoClickOn = autoClickOn,
                    offerHeadline = offerHeadline,
                    storeText = storeText,
                    customerText = customerText,
                    minutesText = minutesText,
                    dpmText = dpmText,
                    mpmText = mpmText,
                    showTime = showTime,
                    showDpm = showDpm,
                    showMpm = showMpm,
                    showCustomer = showCustomer,
                    templates = templates,
                    autoMsgOn = autoMsgOn,
                    dynVarsOn = dynVarsOn,
                    onMinimize = onMinimize,
                    onClose = onClose,
                    onForceScan = onForceScan,
                    onToggleAutoClick = onToggleAutoClick,
                    onOpenApp = onOpenApp,
                    onCopyAll = onCopyAll,
                    onSaveSnapshot = onSaveSnapshot,
                    onToggleAutoMsg = onToggleAutoMsg,
                    onToggleDynVars = onToggleDynVars,
                    onSendQuickTemplate = onSendQuickTemplate
                )
                BubbleDesign.NEUMORPHISM -> NeumorphismExecutiveLayout(
                    activeTab = activeTab,
                    onSelectTab = { activeTab = it },
                    inlineCfgOpen = inlineCfgOpen,
                    onToggleInlineCfg = { inlineCfgOpen = !inlineCfgOpen },
                    autoClickOn = autoClickOn,
                    offerHeadline = offerHeadline,
                    storeText = storeText,
                    customerText = customerText,
                    minutesText = minutesText,
                    dpmText = dpmText,
                    mpmText = mpmText,
                    templates = templates,
                    autoMsgOn = autoMsgOn,
                    dynVarsOn = dynVarsOn,
                    onMinimize = onMinimize,
                    onClose = onClose,
                    onForceScan = onForceScan,
                    onToggleAutoClick = onToggleAutoClick,
                    onOpenApp = onOpenApp,
                    onCopyAll = onCopyAll,
                    onSaveSnapshot = onSaveSnapshot,
                    onToggleAutoMsg = onToggleAutoMsg,
                    onToggleDynVars = onToggleDynVars,
                    onSendQuickTemplate = onSendQuickTemplate
                )
                BubbleDesign.NEON_CYBERPUNK -> CyberpunkHudLayout(
                    activeTab = activeTab,
                    onSelectTab = { activeTab = it },
                    inlineCfgOpen = inlineCfgOpen,
                    onToggleInlineCfg = { inlineCfgOpen = !inlineCfgOpen },
                    autoClickOn = autoClickOn,
                    offerHeadline = offerHeadline,
                    storeText = storeText,
                    customerText = customerText,
                    minutesText = minutesText,
                    dpmText = dpmText,
                    mpmText = mpmText,
                    templates = templates,
                    autoMsgOn = autoMsgOn,
                    dynVarsOn = dynVarsOn,
                    onMinimize = onMinimize,
                    onClose = onClose,
                    onForceScan = onForceScan,
                    onToggleAutoClick = onToggleAutoClick,
                    onOpenApp = onOpenApp,
                    onCopyAll = onCopyAll,
                    onSaveSnapshot = onSaveSnapshot,
                    onToggleAutoMsg = onToggleAutoMsg,
                    onToggleDynVars = onToggleDynVars,
                    onSendQuickTemplate = onSendQuickTemplate
                )
                BubbleDesign.MATERIAL_YOU -> MaterialYouDockLayout(
                    activeTab = activeTab,
                    onSelectTab = { activeTab = it },
                    inlineCfgOpen = inlineCfgOpen,
                    onToggleInlineCfg = { inlineCfgOpen = !inlineCfgOpen },
                    autoClickOn = autoClickOn,
                    offerHeadline = offerHeadline,
                    storeText = storeText,
                    customerText = customerText,
                    minutesText = minutesText,
                    dpmText = dpmText,
                    mpmText = mpmText,
                    templates = templates,
                    autoMsgOn = autoMsgOn,
                    dynVarsOn = dynVarsOn,
                    onMinimize = onMinimize,
                    onClose = onClose,
                    onForceScan = onForceScan,
                    onToggleAutoClick = onToggleAutoClick,
                    onOpenApp = onOpenApp,
                    onCopyAll = onCopyAll,
                    onSaveSnapshot = onSaveSnapshot,
                    onToggleAutoMsg = onToggleAutoMsg,
                    onToggleDynVars = onToggleDynVars,
                    onSendQuickTemplate = onSendQuickTemplate
                )
                BubbleDesign.TACTICAL_HUD -> CyberpunkHudLayout(
                    activeTab = activeTab,
                    onSelectTab = { activeTab = it },
                    inlineCfgOpen = inlineCfgOpen,
                    onToggleInlineCfg = { inlineCfgOpen = !inlineCfgOpen },
                    autoClickOn = autoClickOn,
                    offerHeadline = offerHeadline,
                    storeText = storeText,
                    customerText = customerText,
                    minutesText = minutesText,
                    dpmText = dpmText,
                    mpmText = mpmText,
                    templates = templates,
                    autoMsgOn = autoMsgOn,
                    dynVarsOn = dynVarsOn,
                    onMinimize = onMinimize,
                    onClose = onClose,
                    onForceScan = onForceScan,
                    onToggleAutoClick = onToggleAutoClick,
                    onOpenApp = onOpenApp,
                    onCopyAll = onCopyAll,
                    onSaveSnapshot = onSaveSnapshot,
                    onToggleAutoMsg = onToggleAutoMsg,
                    onToggleDynVars = onToggleDynVars,
                    onSendQuickTemplate = onSendQuickTemplate
                )
                BubbleDesign.ROUTE_CARD -> MaterialYouDockLayout(
                    activeTab = activeTab,
                    onSelectTab = { activeTab = it },
                    inlineCfgOpen = inlineCfgOpen,
                    onToggleInlineCfg = { inlineCfgOpen = !inlineCfgOpen },
                    autoClickOn = autoClickOn,
                    offerHeadline = offerHeadline,
                    storeText = storeText,
                    customerText = customerText,
                    minutesText = minutesText,
                    dpmText = dpmText,
                    mpmText = mpmText,
                    templates = templates,
                    autoMsgOn = autoMsgOn,
                    dynVarsOn = dynVarsOn,
                    onMinimize = onMinimize,
                    onClose = onClose,
                    onForceScan = onForceScan,
                    onToggleAutoClick = onToggleAutoClick,
                    onOpenApp = onOpenApp,
                    onCopyAll = onCopyAll,
                    onSaveSnapshot = onSaveSnapshot,
                    onToggleAutoMsg = onToggleAutoMsg,
                    onToggleDynVars = onToggleDynVars,
                    onSendQuickTemplate = onSendQuickTemplate
                )
            }
        }
    }
}

@Composable
private fun GlassmorphismBubbleLayout(
    activeTab: Int,
    onSelectTab: (Int) -> Unit,
    inlineCfgOpen: Boolean,
    onToggleInlineCfg: () -> Unit,
    autoClickOn: Boolean,
    offerHeadline: String,
    storeText: String,
    customerText: String,
    minutesText: String,
    dpmText: String,
    mpmText: String,
    showTime: Boolean,
    showDpm: Boolean,
    showMpm: Boolean,
    showCustomer: Boolean,
    templates: List<QuickMessageTemplate>,
    autoMsgOn: Boolean,
    dynVarsOn: Boolean,
    onMinimize: () -> Unit,
    onClose: () -> Unit,
    onForceScan: () -> Unit,
    onToggleAutoClick: (Boolean) -> Unit,
    onOpenApp: () -> Unit,
    onCopyAll: () -> Unit,
    onSaveSnapshot: () -> Unit,
    onToggleAutoMsg: (Boolean) -> Unit,
    onToggleDynVars: (Boolean) -> Unit,
    onSendQuickTemplate: (QuickMessageTemplate) -> Unit
) {
    androidx.compose.material3.Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
        color = Color(0xB81E293B),
        border = androidx.compose.foundation.BorderStroke(1.2.dp, Color(0x88E2E8F0)),
        modifier = Modifier.width(304.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Surface(
                        onClick = { onSelectTab(0) },
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
                        color = if (activeTab == 0) Color(0xFF0EA5E9) else Color(0x33FFFFFF),
                        border = androidx.compose.foundation.BorderStroke(1.dp, if (activeTab == 0) Color(0xFF38BDF8) else Color(0x55FFFFFF))
                    ) {
                        Text("Oferta", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                    }
                    androidx.compose.material3.Surface(
                        onClick = { onSelectTab(1) },
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
                        color = if (activeTab == 1) Color(0xFF0EA5E9) else Color(0x33FFFFFF),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x55FFFFFF))
                    ) {
                        Text("Mensajes", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                    }
                    Text("App", color = Color(0xFF4ADE80), fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.clickable { onOpenApp() }.padding(horizontal = 4.dp, vertical = 4.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("↻", color = Color(0xFFE2E8F0), fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onForceScan() }.padding(2.dp))
                    Text("—", color = Color(0xFFE2E8F0), fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onMinimize() }.padding(2.dp))
                    Text("✕", color = Color(0xFFE2E8F0), fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onClose() }.padding(2.dp))
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                androidx.compose.material3.Surface(
                    onClick = onToggleInlineCfg,
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                    color = if (inlineCfgOpen) Color(0x4438BDF8) else Color(0x2838BDF8),
                    border = androidx.compose.foundation.BorderStroke(1.2.dp, Color(0xFF38BDF8))
                ) {
                    Text(if (inlineCfgOpen) "Cerrar Ajuste" else "Ajuste Burbuja", color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp))
                }
                androidx.compose.material3.Surface(
                    onClick = onCopyAll,
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                    color = Color(0x2822C55E),
                    border = androidx.compose.foundation.BorderStroke(1.2.dp, Color(0xFF22C55E))
                ) {
                    Text("Copiar Todo", color = Color(0xFF4ADE80), fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp))
                }
            }

            if (inlineCfgOpen) {
                BubbleInlineSettingsPanel(isLightSurface = false, onSaveSnapshot = onSaveSnapshot, onOpenApp = onOpenApp)
            }

            if (activeTab == 1) {
                BubbleMessagesTabPanel(
                    isLightSurface = false,
                    templates = templates,
                    autoMsgOn = autoMsgOn,
                    dynVarsOn = dynVarsOn,
                    onToggleAutoMsg = onToggleAutoMsg,
                    onToggleDynVars = onToggleDynVars,
                    onSendQuickTemplate = onSendQuickTemplate
                )
            } else {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(if (autoClickOn) "Autoclick • ON" else "Autoclick • OFF", color = if (autoClickOn) Color(0xFF4ADE80) else Color(0xFFF87171), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    androidx.compose.material3.Switch(checked = autoClickOn, onCheckedChange = onToggleAutoClick)
                }

                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("Oferta: $offerHeadline", color = Color.White, fontWeight = FontWeight.Black, fontSize = 17.sp)
                    Text("Tienda: $storeText", color = Color(0xFF38BDF8), fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1)
                    if (showCustomer) {
                        Text("Cliente: $customerText", color = Color(0xFF7DD3FC), fontWeight = FontWeight.Medium, fontSize = 13.sp, maxLines = 1)
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val metrics = buildList {
                        if (showTime) add(minutesText to Color(0xFFFBBF24))
                        if (showDpm) add(dpmText to Color(0xFF4ADE80))
                        if (showMpm) add(mpmText to Color(0xFF38BDF8))
                    }
                    metrics.forEach { (label, txtColor) ->
                        androidx.compose.material3.Surface(
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                            color = Color(0x33FFFFFF),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x44FFFFFF)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 7.dp, horizontal = 4.dp)) {
                                Text(label, color = txtColor, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NeumorphismExecutiveLayout(
    activeTab: Int,
    onSelectTab: (Int) -> Unit,
    inlineCfgOpen: Boolean,
    onToggleInlineCfg: () -> Unit,
    autoClickOn: Boolean,
    offerHeadline: String,
    storeText: String,
    customerText: String,
    minutesText: String,
    dpmText: String,
    mpmText: String,
    templates: List<QuickMessageTemplate>,
    autoMsgOn: Boolean,
    dynVarsOn: Boolean,
    onMinimize: () -> Unit,
    onClose: () -> Unit,
    onForceScan: () -> Unit,
    onToggleAutoClick: (Boolean) -> Unit,
    onOpenApp: () -> Unit,
    onCopyAll: () -> Unit,
    onSaveSnapshot: () -> Unit,
    onToggleAutoMsg: (Boolean) -> Unit,
    onToggleDynVars: (Boolean) -> Unit,
    onSendQuickTemplate: (QuickMessageTemplate) -> Unit
) {
    androidx.compose.material3.Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(22.dp),
        color = Color(0xFFE6ECF2),
        border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFFFFFFFF)),
        shadowElevation = 10.dp,
        modifier = Modifier.width(306.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    androidx.compose.material3.Surface(
                        onClick = { onSelectTab(0) },
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                        color = if (activeTab == 0) Color(0xFF0F172A) else Color(0xFFCBD5E1)
                    ) { Text("Oferta", color = if (activeTab == 0) Color.White else Color(0xFF0F172A), fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)) }
                    androidx.compose.material3.Surface(
                        onClick = { onSelectTab(1) },
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                        color = if (activeTab == 1) Color(0xFF0F172A) else Color(0xFFCBD5E1)
                    ) { Text("Mensajes", color = if (activeTab == 1) Color.White else Color(0xFF0F172A), fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)) }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.material3.Switch(checked = autoClickOn, onCheckedChange = onToggleAutoClick)
                    Text("—", color = Color(0xFF334155), fontWeight = FontWeight.Black, modifier = Modifier.clickable { onMinimize() }.padding(4.dp))
                    Text("✕", color = Color(0xFF334155), fontWeight = FontWeight.Black, modifier = Modifier.clickable { onClose() }.padding(4.dp))
                }
            }

            if (inlineCfgOpen) {
                BubbleInlineSettingsPanel(isLightSurface = true, onSaveSnapshot = onSaveSnapshot, onOpenApp = onOpenApp)
            }

            if (activeTab == 1) {
                BubbleMessagesTabPanel(true, templates, autoMsgOn, dynVarsOn, onToggleAutoMsg, onToggleDynVars, onSendQuickTemplate)
            } else {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    androidx.compose.material3.Surface(
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                        color = Color(0xFFDCE4EE),
                        modifier = Modifier.weight(1.45f)
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(offerHeadline, color = Color(0xFF0F172A), fontWeight = FontWeight.Black, fontSize = 16.sp)
                            Text(storeText, color = Color(0xFF1D4ED8), fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                            Text(customerText, color = Color(0xFF475569), fontSize = 11.sp, maxLines = 1)
                        }
                    }
                    Column(modifier = Modifier.weight(0.9f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(minutesText to Color(0xFFB45309), dpmText to Color(0xFF15803D), mpmText to Color(0xFF0369A1)).forEach { (m, c) ->
                            androidx.compose.material3.Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp), color = Color(0xFFF1F5F9), modifier = Modifier.fillMaxWidth()) {
                                Text(m, color = c, fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp))
                            }
                        }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.Button(onClick = onCopyAll, colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Color(0xFF0F172A), contentColor = Color.White), contentPadding = PaddingValues(vertical = 6.dp), modifier = Modifier.weight(1f)) { Text("Copiar", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                androidx.compose.material3.Button(onClick = onForceScan, colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Color(0xFFCBD5E1), contentColor = Color(0xFF0F172A)), contentPadding = PaddingValues(vertical = 6.dp), modifier = Modifier.weight(1f)) { Text("Scan", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                androidx.compose.material3.Button(onClick = onToggleInlineCfg, colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB), contentColor = Color.White), contentPadding = PaddingValues(vertical = 6.dp), modifier = Modifier.weight(1f)) { Text("Ajustes", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
private fun CyberpunkHudLayout(
    activeTab: Int,
    onSelectTab: (Int) -> Unit,
    inlineCfgOpen: Boolean,
    onToggleInlineCfg: () -> Unit,
    autoClickOn: Boolean,
    offerHeadline: String,
    storeText: String,
    customerText: String,
    minutesText: String,
    dpmText: String,
    mpmText: String,
    templates: List<QuickMessageTemplate>,
    autoMsgOn: Boolean,
    dynVarsOn: Boolean,
    onMinimize: () -> Unit,
    onClose: () -> Unit,
    onForceScan: () -> Unit,
    onToggleAutoClick: (Boolean) -> Unit,
    onOpenApp: () -> Unit,
    onCopyAll: () -> Unit,
    onSaveSnapshot: () -> Unit,
    onToggleAutoMsg: (Boolean) -> Unit,
    onToggleDynVars: (Boolean) -> Unit,
    onSendQuickTemplate: (QuickMessageTemplate) -> Unit
) {
    androidx.compose.material3.Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
        color = Color(0xF0070B14),
        border = androidx.compose.foundation.BorderStroke(1.8.dp, Color(0xFF00FFCC)),
        modifier = Modifier.width(304.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().background(Color(0xFF0F172A), androidx.compose.foundation.shape.RoundedCornerShape(6.dp)).padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("$minutesText  |  $dpmText  |  $mpmText", color = Color(0xFF00FFCC), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (activeTab == 0) "MSG" else "OFR", color = Color(0xFF38BDF8), fontWeight = FontWeight.Black, fontSize = 11.sp, modifier = Modifier.clickable { onSelectTab(if (activeTab == 0) 1 else 0) })
                    Text("—", color = Color(0xFF94A3B8), modifier = Modifier.clickable { onMinimize() })
                    Text("✕", color = Color(0xFFF43F5E), modifier = Modifier.clickable { onClose() })
                }
            }

            if (inlineCfgOpen) {
                BubbleInlineSettingsPanel(isLightSurface = false, onSaveSnapshot = onSaveSnapshot, onOpenApp = onOpenApp)
            }

            if (activeTab == 1) {
                BubbleMessagesTabPanel(false, templates, autoMsgOn, dynVarsOn, onToggleAutoMsg, onToggleDynVars, onSendQuickTemplate)
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth().background(Color(0xFF0B1324), androidx.compose.foundation.shape.RoundedCornerShape(6.dp)).padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(offerHeadline, color = Color.White, fontWeight = FontWeight.Black, fontSize = 18.sp)
                    Text("TIENDA // $storeText", color = Color(0xFF38BDF8), fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text("CLIENTE // $customerText", color = Color(0xFFA78BFA), fontSize = 12.sp, maxLines = 1)
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.OutlinedButton(onClick = { onToggleAutoClick(!autoClickOn) }, border = androidx.compose.foundation.BorderStroke(1.2.dp, if (autoClickOn) Color(0xFF22C55E) else Color(0xFFF43F5E)), modifier = Modifier.weight(1f)) {
                    Text(if (autoClickOn) "AUTO: ON" else "AUTO: OFF", color = if (autoClickOn) Color(0xFF4ADE80) else Color(0xFFF87171), fontSize = 11.sp, fontWeight = FontWeight.Black)
                }
                androidx.compose.material3.OutlinedButton(onClick = onCopyAll, border = androidx.compose.foundation.BorderStroke(1.2.dp, Color(0xFF00FFCC)), modifier = Modifier.weight(1f)) {
                    Text("COPIAR", color = Color(0xFF00FFCC), fontSize = 11.sp, fontWeight = FontWeight.Black)
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.OutlinedButton(onClick = onForceScan, border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF38BDF8)), modifier = Modifier.weight(1f)) {
                    Text("SCAN", color = Color(0xFF38BDF8), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                androidx.compose.material3.OutlinedButton(onClick = onToggleInlineCfg, border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFBBF24)), modifier = Modifier.weight(1f)) {
                    Text("AJUSTES", color = Color(0xFFFBBF24), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun MaterialYouDockLayout(
    activeTab: Int,
    onSelectTab: (Int) -> Unit,
    inlineCfgOpen: Boolean,
    onToggleInlineCfg: () -> Unit,
    autoClickOn: Boolean,
    offerHeadline: String,
    storeText: String,
    customerText: String,
    minutesText: String,
    dpmText: String,
    mpmText: String,
    templates: List<QuickMessageTemplate>,
    autoMsgOn: Boolean,
    dynVarsOn: Boolean,
    onMinimize: () -> Unit,
    onClose: () -> Unit,
    onForceScan: () -> Unit,
    onToggleAutoClick: (Boolean) -> Unit,
    onOpenApp: () -> Unit,
    onCopyAll: () -> Unit,
    onSaveSnapshot: () -> Unit,
    onToggleAutoMsg: (Boolean) -> Unit,
    onToggleDynVars: (Boolean) -> Unit,
    onSendQuickTemplate: (QuickMessageTemplate) -> Unit
) {
    androidx.compose.material3.Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        modifier = Modifier.width(304.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    androidx.compose.material3.Surface(
                        onClick = { onToggleAutoClick(!autoClickOn) },
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
                        color = if (autoClickOn) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer
                    ) {
                        Text(if (autoClickOn) "Auto ON" else "Auto OFF", color = if (autoClickOn) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer, fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                    }
                    androidx.compose.material3.Surface(
                        onClick = { onSelectTab(if (activeTab == 0) 1 else 0) },
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(if (activeTab == 0) "Mensajes" else "Oferta", color = MaterialTheme.colorScheme.onSecondaryContainer, fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("—", color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onMinimize() }.padding(4.dp))
                    Text("✕", color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onClose() }.padding(4.dp))
                }
            }

            if (inlineCfgOpen) {
                BubbleInlineSettingsPanel(isLightSurface = false, onSaveSnapshot = onSaveSnapshot, onOpenApp = onOpenApp)
            }

            if (activeTab == 1) {
                BubbleMessagesTabPanel(false, templates, autoMsgOn, dynVarsOn, onToggleAutoMsg, onToggleDynVars, onSendQuickTemplate)
            } else {
                androidx.compose.material3.Surface(
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(offerHeadline, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Black, fontSize = 18.sp)
                        Text("$storeText • $customerText", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, maxLines = 1)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(minutesText, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text(dpmText, color = Color(0xFF16A34A), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text(mpmText, color = MaterialTheme.colorScheme.tertiary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Ajustes" to onToggleInlineCfg, "Copiar" to onCopyAll, "Scan" to onForceScan).forEach { (lbl, action) ->
                    androidx.compose.material3.FilledTonalButton(onClick = action, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp), modifier = Modifier.weight(1f)) {
                        Text(lbl, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
// === FOUR_BUBBLE_LAYOUTS_END ===

