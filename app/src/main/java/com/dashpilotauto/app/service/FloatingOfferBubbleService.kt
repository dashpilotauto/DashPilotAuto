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
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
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
import com.dashpilotauto.app.data.DashPilotStateHolder
import com.dashpilotauto.app.data.QuickMessageTemplate
import com.dashpilotauto.app.overlay.BubbleEnhancements
import com.dashpilotauto.app.util.DashPilotAdvancedStore
import com.dashpilotauto.app.voice.VoiceCommandEngine
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs

enum class BubbleDesign { GLASSMORPHISM, NEUMORPHISM, NEON_CYBERPUNK, MATERIAL_YOU }

private fun scaledSp(baseSp: Float, fontScale: Float): TextUnit =
    (baseSp * fontScale.coerceIn(0.80f, 1.35f)).sp

private fun scaledDp(baseDp: Float, scale: Float): Dp =
    (baseDp * scale.coerceIn(0.80f, 1.35f)).dp

private val bubbleAudioHandler = Handler(Looper.getMainLooper())
private var activeBubbleToneGenerator: ToneGenerator? = null

private fun playBubbleToneSequence(streamType: Int, volume: Int, steps: List<Pair<Int, Long>>) {
    bubbleAudioHandler.removeCallbacksAndMessages(null)
    runCatching { activeBubbleToneGenerator?.release() }
    val tg = runCatching { ToneGenerator(streamType, volume) }.getOrNull() ?: return
    activeBubbleToneGenerator = tg
    var elapsed = 0L
    steps.forEachIndexed { idx, (tone, durationMs) ->
        bubbleAudioHandler.postDelayed({
            runCatching { tg.startTone(tone, durationMs.toInt()) }
        }, elapsed)
        elapsed += durationMs + 45L
        if (idx == steps.lastIndex) {
            bubbleAudioHandler.postDelayed({
                runCatching { tg.release() }
                if (activeBubbleToneGenerator === tg) activeBubbleToneGenerator = null
            }, elapsed + 90L)
        }
    }
}

private fun playAutoclickDecisionSound(isAccept: Boolean, style: Int) {
    if (isAccept) {
        when (style) {
            1 -> playBubbleToneSequence(AudioManager.STREAM_NOTIFICATION, 85, listOf(ToneGenerator.TONE_PROP_BEEP2 to 180L))
            2 -> playBubbleToneSequence(AudioManager.STREAM_NOTIFICATION, 85, listOf(ToneGenerator.TONE_PROP_ACK to 120L))
            else -> playBubbleToneSequence(
                AudioManager.STREAM_NOTIFICATION,
                85,
                listOf(ToneGenerator.TONE_PROP_BEEP to 110L, ToneGenerator.TONE_PROP_ACK to 150L)
            )
        }
    } else {
        when (style) {
            1 -> playBubbleToneSequence(
                AudioManager.STREAM_NOTIFICATION,
                85,
                listOf(ToneGenerator.TONE_PROP_NACK to 140L, ToneGenerator.TONE_PROP_NACK to 140L)
            )
            2 -> playBubbleToneSequence(
                AudioManager.STREAM_NOTIFICATION,
                85,
                listOf(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD to 160L)
            )
            else -> playBubbleToneSequence(AudioManager.STREAM_NOTIFICATION, 85, listOf(ToneGenerator.TONE_PROP_NACK to 200L))
        }
    }
}

private fun playTenMinExpiredTone() {
    playBubbleToneSequence(
        AudioManager.STREAM_ALARM,
        90,
        listOf(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD to 180L, ToneGenerator.TONE_PROP_BEEP2 to 180L)
    )
}

private fun resolveTriggerRuleBadge(
    reasonText: String,
    verdict: String,
    isBlacklisted: Boolean,
    dpm: Double,
    mpm: Double,
    minDpmThreshold: Double
): Triple<String, Color, Color> {
    val low = reasonText.lowercase(Locale.US)
    return when {
        isBlacklisted || low.contains("lista negra") || low.contains("blacklisted") ->
            Triple("LISTA NEGRA", Color(0xFFFCA5A5), Color(0xFF7F1D1D))
        low.contains("rescate") || low.contains("rescue") || low.contains("high value") ->
            Triple("RESCATE", Color(0xFFFDE047), Color(0xFF78350F))
        low.contains("stack") || low.contains("parada") || low.contains("bundle") ->
            Triple("STACK", Color(0xFF93C5FD), Color(0xFF1E3A8A))
        low.contains("min/mi") || low.contains("mpm") || low.contains("lento") || mpm > 6.0 ->
            Triple("MIN/MI ALTO", Color(0xFFFDBA74), Color(0xFF7C2D12))
        low.contains("ar") || low.contains("racha") ->
            Triple("AR SHIELD", Color(0xFFC4B5FD), Color(0xFF4C1D95))
        verdict.contains("ACEPTAD", true) || (dpm > 0.0 && dpm >= minDpmThreshold) ->
            Triple("$/MI OK", Color(0xFF86EFAC), Color(0xFF14532D))
        verdict.contains("RECHAZAD", true) ->
            Triple("FILTRO", Color(0xFFFCA5A5), Color(0xFF450A0A))
        else ->
            Triple("RADAR", Color(0xFF7DD3FC), Color(0xFF0F172A))
    }
}

private fun nextCollapsePreset(current: Int): Int {
    val presets = listOf(5, 10, 15, 20, 35, 50, -1)
    val idx = presets.indexOf(current)
    return presets[(if (idx >= 0) idx + 1 else 0) % presets.size]
}

@Composable
fun BubbleThemeWrapper(
    theme: BubbleDesign,
    panelWidthDp: Int = 320,
    content: @Composable () -> Unit
) {
    val bgColor = when (theme) {
        BubbleDesign.GLASSMORPHISM -> Color(0xD90B1220)
        BubbleDesign.NEUMORPHISM -> Color(0xFFE2E8F0)
        BubbleDesign.NEON_CYBERPUNK -> Color(0xFA060913)
        BubbleDesign.MATERIAL_YOU -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.97f)
    }
    val borderColor = when (theme) {
        BubbleDesign.GLASSMORPHISM -> Color(0x8838BDF8)
        BubbleDesign.NEUMORPHISM -> Color(0xFF64748B)
        BubbleDesign.NEON_CYBERPUNK -> Color(0xFF00E5FF)
        BubbleDesign.MATERIAL_YOU -> MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)
    }
    val contentColor = if (theme == BubbleDesign.NEUMORPHISM) Color(0xFF0F172A) else Color.White
    val shadowElev = if (theme == BubbleDesign.NEUMORPHISM || theme == BubbleDesign.MATERIAL_YOU) 10.dp else 6.dp

    Surface(
        color = bgColor,
        contentColor = contentColor,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.5.dp, borderColor),
        shadowElevation = shadowElev,
        modifier = Modifier
            .width(panelWidthDp.coerceIn(280, 380).dp)
            .heightIn(max = 520.dp)
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            Box(modifier = Modifier.padding(12.dp)) { content() }
        }
    }
}

@Composable
fun BubbleActionButton(
    text: String,
    theme: BubbleDesign,
    buttonScale: Float = 1.0f,
    fontScale: Float = 1.0f,
    onClick: () -> Unit
) {
    val btnColor = when (theme) {
        BubbleDesign.NEON_CYBERPUNK -> Color(0xFF0F172A)
        BubbleDesign.NEUMORPHISM -> Color(0xFFCBD5E1)
        else -> Color(0xFF1E293B)
    }
    val border = when (theme) {
        BubbleDesign.NEON_CYBERPUNK -> BorderStroke(1.dp, Color(0xFF00E5FF))
        BubbleDesign.NEUMORPHISM -> BorderStroke(1.dp, Color(0xFF64748B))
        else -> BorderStroke(1.dp, Color(0xFF334155))
    }

    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = btnColor, contentColor = LocalContentColor.current),
        border = border,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.height(scaledDp(34f, buttonScale)),
        contentPadding = PaddingValues(
            horizontal = scaledDp(10f, buttonScale),
            vertical = scaledDp(2f, buttonScale)
        )
    ) {
        Text(
            text = text,
            fontSize = scaledSp(11f, fontScale),
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false
        )
    }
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
        DashPilotStateHolder.initContext(applicationContext)
        AppPrefs.setBubbleEnabled(applicationContext, true)
        startForegroundBubbleNotification()
        attachFloatingBubble()
    }

    private fun startForegroundBubbleNotification() {
        val channelId = "dashpilot_floating_bubble"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, "Burbuja Flotante DashPilot", NotificationManager.IMPORTANCE_LOW)
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, channelId)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        val notification = builder
            .setContentTitle("DashPilotAuto Burbuja Activa • v3.24.7")
            .setContentText("Acceso rápido • Reglas, lista negra, voz y mensajes")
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

    private fun publishExclusionZone(expanded: Boolean) {
        val lp = bubbleLayoutParams ?: return
        val v = bubbleView ?: return
        val padPx = (20 * resources.displayMetrics.density).toInt()
        val w = if (v.width > 0) v.width else if (expanded) (360 * resources.displayMetrics.density).toInt() else (104 * resources.displayMetrics.density).toInt()
        val h = if (v.height > 0) v.height else if (expanded) (460 * resources.displayMetrics.density).toInt() else (136 * resources.displayMetrics.density).toInt()
        BubbleExclusionZone.update(lp.x, lp.y, lp.x + w, lp.y + h, padPx)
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
            publishExclusionZone(AppPrefs.bubbleState.value.expanded)
        } catch (_: Exception) {}
    }

    private fun moveBubbleBy(dx: Float, dy: Float) {
        val params = bubbleLayoutParams ?: return
        val view = bubbleView ?: return
        val maxW = resources.displayMetrics.widthPixels
        val maxH = resources.displayMetrics.heightPixels
        params.x = (params.x + dx.toInt()).coerceIn(0, (maxW - 140).coerceAtLeast(0))
        params.y = (params.y + dy.toInt()).coerceIn(32, (maxH - 180).coerceAtLeast(64))
        try {
            windowManager?.updateViewLayout(view, params)
            publishExclusionZone(AppPrefs.bubbleState.value.expanded)
        } catch (_: Exception) {}
    }

    private fun snapBubbleToEdge() {
        val params = bubbleLayoutParams ?: return
        val view = bubbleView ?: return
        val screenWidth = resources.displayMetrics.widthPixels
        val centerX = params.x + (view.width / 2)
        params.x = if (centerX < screenWidth / 2) 12 else (screenWidth - view.width - 12).coerceAtLeast(12)
        try {
            windowManager?.updateViewLayout(view, params)
            publishExclusionZone(AppPrefs.bubbleState.value.expanded)
        } catch (_: Exception) {}
    }

    private fun copyText(text: String) {
        try {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("DashPilot", text))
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
                val holderUi by DashPilotStateHolder.state.collectAsState()
                val appHistory by AppPrefs.historyRecords.collectAsState()
                val blacklistedStores by AppPrefs.blacklistedStoresFlow.collectAsState()
                val autoReadVoiceOn by AppPrefs.autoReadVoiceFlow.collectAsState()
                val silentAll by AppPrefs.bubbleSilentAllFlow.collectAsState()
                val compactIdleMode by AppPrefs.bubbleCompactIdleModeFlow.collectAsState()
                val collapseOfferSec by AppPrefs.bubbleCollapseOfferSecFlow.collectAsState()
                val collapseIdleSec by AppPrefs.bubbleCollapseIdleSecFlow.collectAsState()
                val passthrough by AppPrefs.bubbleTouchPassthrough.collectAsState()
                val botPaused by AppPrefs.botPausedFlow.collectAsState()
                val templates by AppPrefs.messageTemplates.collectAsState()
                val dynVarsOn by AppPrefs.dynamicVarsEnabledFlow.collectAsState()
                val activeCust by AppPrefs.activeCustomerName.collectAsState()
                val activeStore by AppPrefs.activeStoreName.collectAsState()
                val currentTheme by AppPrefs.themeStyleFlow.collectAsState()
                val currentEffect by AppPrefs.bubbleEffectFlow.collectAsState()
                val ringHex by AppPrefs.tenMinRingColorHex.collectAsState()
                val isVoiceListening by VoiceCommandEngine.isListening.collectAsState()

                val quickControlsExpanded by AppPrefs.bubbleQuickControlsExpandedFlow.collectAsState()
                val buttonScale by AppPrefs.bubbleButtonScaleFlow.collectAsState()
                val cardScale by AppPrefs.bubbleCardScaleFlow.collectAsState()
                val fontScale by AppPrefs.bubbleFontScaleFlow.collectAsState()
                val expandedWidthDp by AppPrefs.bubbleExpandedWidthDpFlow.collectAsState()

                val acceptSoundEnabled by AppPrefs.bubbleAcceptSoundEnabledFlow.collectAsState()
                val rejectSoundEnabled by AppPrefs.bubbleRejectSoundEnabledFlow.collectAsState()
                val acceptSoundStyle by AppPrefs.bubbleAcceptSoundStyleFlow.collectAsState()
                val rejectSoundStyle by AppPrefs.bubbleRejectSoundStyleFlow.collectAsState()
                val tenMinAlarmEnabled by AppPrefs.bubbleTenMinAlarmEnabledFlow.collectAsState()
                val tenMinLoopForever by AppPrefs.bubbleTenMinLoopForeverFlow.collectAsState()
                val tenMinRepeatSec by AppPrefs.bubbleTenMinRepeatIntervalSecFlow.collectAsState()

                var autoMsgOn by remember { mutableStateOf(AppPrefs.isAutoMessagesMasterEnabled(applicationContext)) }
                var isDraggingBubble by remember { mutableStateOf(false) }
                var nearDiscardZone by remember { mutableStateOf(false) }
                var pause5mRemainingSec by remember { mutableIntStateOf(0) }
                var lastAutoExpandedOfferKey by remember { mutableStateOf("") }
                var lastSpokenOfferKey by remember { mutableStateOf("") }
                var lastSoundedDecisionKey by remember { mutableStateOf("") }
                var expandedAutoCloseNonce by remember { mutableIntStateOf(0) }
                var undoBlacklistStoreName by remember { mutableStateOf<String?>(null) }

                val hasActiveOffer = bubbleState.hasOffer && bubbleState.payout > 0.0
                val effectiveVoiceOn = autoReadVoiceOn && !silentAll
                val activeCollapseSec = if (hasActiveOffer) collapseOfferSec else collapseIdleSec

                val bubbleCfgVer = AppPrefs.bubbleConfigVersion
                val designIdx = AppPrefs.bubbleThemeIndex
                val showTime = remember(bubbleCfgVer) { AppPrefs.isBubbleShowTimeEnabled(applicationContext) }
                val showDpm = remember(bubbleCfgVer) { AppPrefs.isBubbleShowDpmEnabled(applicationContext) }
                val showMpm = remember(bubbleCfgVer) { AppPrefs.isBubbleShowMpmEnabled(applicationContext) }
                val showCustomer = remember(bubbleCfgVer) { AppPrefs.isBubbleShowCustomerEnabled(applicationContext) }
                val cmdQuickMsg = remember(bubbleCfgVer) { AppPrefs.isBubbleCmdQuickMsgEnabled(applicationContext) }
                val cmdAccept = remember(bubbleCfgVer) { AppPrefs.isBubbleCmdAcceptEnabled(applicationContext) }
                val cmdReject = remember(bubbleCfgVer) { AppPrefs.isBubbleCmdRejectEnabled(applicationContext) }
                val cmdSaveSnap = remember(bubbleCfgVer) { AppPrefs.isBubbleCmdSaveSnapEnabled(applicationContext) }
                val cmdScanNow = remember(bubbleCfgVer) { AppPrefs.isBubbleCmdScanNowEnabled(applicationContext) }
                val miniBarOn = remember(bubbleCfgVer) { AppPrefs.isBubbleMiniBarEnabled(applicationContext) }
                val closeBtnOn = remember(bubbleCfgVer) { AppPrefs.isBubbleCloseBtnEnabled(applicationContext) }
                val cmdPause5m = remember(bubbleCfgVer) { AppPrefs.isBubbleCmdPause5mEnabled(applicationContext) }
                val cmdGas15 = remember(bubbleCfgVer) { AppPrefs.isBubbleCmdGas15Enabled(applicationContext) }
                val cmdVoice = remember(bubbleCfgVer) { AppPrefs.isBubbleCmdVoiceEnabled(applicationContext) }
                val cmdColdZone = remember(bubbleCfgVer) { AppPrefs.isBubbleCmdColdZoneEnabled(applicationContext) }
                val cmdCopyAll = remember(bubbleCfgVer) { AppPrefs.isBubbleCmdCopyAllEnabled(applicationContext) }
                val cmdOpenApp = remember(bubbleCfgVer) { AppPrefs.isBubbleCmdOpenAppEnabled(applicationContext) }

                val currentStoreCandidate = bubbleState.merchant
                    .takeIf { it.isNotBlank() && it != "Sin oferta activa" }
                    ?: activeStore.takeIf { it.isNotBlank() }
                    ?: ""

                val isCurrentStoreBlacklisted = remember(currentStoreCandidate, blacklistedStores) {
                    currentStoreCandidate.isNotBlank() && blacklistedStores.any {
                        it.enabled && currentStoreCandidate.contains(it.storeName, ignoreCase = true)
                    }
                }

                LaunchedEffect(undoBlacklistStoreName) {
                    if (undoBlacklistStoreName != null) {
                        delay(7000L)
                        undoBlacklistStoreName = null
                    }
                }

                LaunchedEffect(bubbleState.hasOffer, bubbleState.payout, bubbleState.merchant) {
                    val offerKey = if (hasActiveOffer) {
                        "${bubbleState.payout}|${bubbleState.merchant}|${bubbleState.address}|${bubbleState.miles}|${bubbleState.minutes}"
                    } else {
                        ""
                    }
                    if (offerKey.isNotEmpty() && offerKey != lastAutoExpandedOfferKey) {
                        lastAutoExpandedOfferKey = offerKey
                        AppPrefs.setBubbleExpanded(true)
                        if (collapseOfferSec > 0) {
                            expandedAutoCloseNonce += 1
                        }
                    } else if (offerKey.isEmpty()) {
                        lastAutoExpandedOfferKey = ""
                    }
                }

                LaunchedEffect(bubbleState.expanded, expandedAutoCloseNonce, activeCollapseSec) {
                    publishExclusionZone(bubbleState.expanded)
                    if (bubbleState.expanded && expandedAutoCloseNonce > 0 && activeCollapseSec > 0) {
                        delay(activeCollapseSec * 1000L)
                        AppPrefs.setBubbleExpanded(false)
                    }
                }

                LaunchedEffect(passthrough) {
                    forceOverlayRefresh(passthrough)
                }

                LaunchedEffect(pause5mRemainingSec) {
                    if (pause5mRemainingSec > 0) {
                        delay(1000L)
                        pause5mRemainingSec -= 1
                        if (pause5mRemainingSec == 0) {
                            AppPrefs.setBotPaused(applicationContext, false)
                            if (effectiveVoiceOn) {
                                DashPilotStateHolder.speak("Pausa de 5 minutos terminada, piloto activo")
                            }
                            mainHandler.post {
                                Toast.makeText(applicationContext, "Piloto reanudado tras pausa de 5m", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }

                val dpmNow = if (bubbleState.miles > 0.05) bubbleState.payout / bubbleState.miles else 0.0
                val mpmNow = if (bubbleState.miles > 0.05 && bubbleState.minutes > 0) {
                    bubbleState.minutes.toDouble() / bubbleState.miles
                } else {
                    0.0
                }

                LaunchedEffect(
                    bubbleState.verdict,
                    bubbleState.payout,
                    bubbleState.merchant,
                    holderUi.acceptedCount,
                    holderUi.declinedCount,
                    effectiveVoiceOn,
                    silentAll,
                    acceptSoundEnabled,
                    rejectSoundEnabled,
                    acceptSoundStyle,
                    rejectSoundStyle
                ) {
                    val isAcc = bubbleState.verdict.contains("ACEPTAD", true)
                    val isRej = bubbleState.verdict.contains("RECHAZAD", true)
                    if (!isAcc && !isRej) {
                        lastSoundedDecisionKey = ""
                        return@LaunchedEffect
                    }
                    val tag = if (isAcc) "ACCEPT" else "REJECT"
                    val decisionKey = "$tag|${bubbleState.payout}|${bubbleState.merchant}|${holderUi.acceptedCount}|${holderUi.declinedCount}"
                    if (decisionKey != lastSoundedDecisionKey) {
                        lastSoundedDecisionKey = decisionKey
                        if (!silentAll && !effectiveVoiceOn) {
                            if (isAcc && acceptSoundEnabled) {
                                playAutoclickDecisionSound(isAccept = true, style = acceptSoundStyle)
                            } else if (isRej && rejectSoundEnabled) {
                                playAutoclickDecisionSound(isAccept = false, style = rejectSoundStyle)
                            }
                        }
                    }
                }

                LaunchedEffect(
                    bubbleState.hasOffer,
                    bubbleState.payout,
                    bubbleState.miles,
                    bubbleState.minutes,
                    bubbleState.merchant,
                    effectiveVoiceOn
                ) {
                    if (!effectiveVoiceOn) {
                        lastSpokenOfferKey = ""
                        DashPilotStateHolder.stopSpeaking()
                        return@LaunchedEffect
                    }
                    val offerKey = if (hasActiveOffer) {
                        "${bubbleState.payout}|${bubbleState.miles}|${bubbleState.minutes}|${bubbleState.merchant}"
                    } else {
                        ""
                    }
                    if (offerKey.isNotEmpty() && offerKey != lastSpokenOfferKey) {
                        lastSpokenOfferKey = offerKey
                        val storeLbl = bubbleState.merchant.ifBlank { activeStore.ifBlank { "comercio" } }
                        val dpmSpoken = if (dpmNow > 0.0) {
                            String.format(Locale.US, "%.2f dólares por milla", dpmNow)
                        } else {
                            ""
                        }
                        val msg = "Oferta de ${String.format(Locale.US, "%.2f", bubbleState.payout)} dólares, " +
                                "${String.format(Locale.US, "%.1f", bubbleState.miles)} millas, " +
                                "${bubbleState.minutes} minutos, $dpmSpoken en $storeLbl"
                        DashPilotStateHolder.speak(msg)
                    } else if (offerKey.isEmpty()) {
                        lastSpokenOfferKey = ""
                    }
                }

                val acceptedFromApp = remember(appHistory) { appHistory.filter { it.accepted } }
                val rejectedFromApp = remember(appHistory) { appHistory.filter { !it.accepted } }
                val acceptedFromHolder = remember(holderUi.decisionHistory) {
                    holderUi.decisionHistory.filter { it.actionLabel == "ACEPTADA" }
                }
                val rejectedFromHolder = remember(holderUi.decisionHistory) {
                    holderUi.decisionHistory.filter { it.actionLabel == "RECHAZADA" }
                }

                val acceptedTodayCount = remember(
                    acceptedFromApp,
                    acceptedFromHolder,
                    holderUi.dailyAutoAcceptedCount,
                    holderUi.acceptedCount
                ) {
                    maxOf(
                        acceptedFromApp.size,
                        acceptedFromHolder.size,
                        holderUi.dailyAutoAcceptedCount,
                        holderUi.acceptedCount
                    )
                }
                val acceptedTodaySum = remember(
                    acceptedFromApp,
                    acceptedFromHolder,
                    holderUi.dailyAutoAcceptedEarnings
                ) {
                    maxOf(
                        acceptedFromApp.sumOf { it.payout },
                        acceptedFromHolder.sumOf { it.payout ?: 0.0 },
                        holderUi.dailyAutoAcceptedEarnings
                    )
                }
                val rejectedTodayCount = remember(
                    rejectedFromApp,
                    rejectedFromHolder,
                    holderUi.dailyDeclinedCount,
                    holderUi.declinedCount
                ) {
                    maxOf(
                        rejectedFromApp.size,
                        rejectedFromHolder.size,
                        holderUi.dailyDeclinedCount,
                        holderUi.declinedCount
                    )
                }
                val rejectedTodaySum = remember(
                    rejectedFromApp,
                    rejectedFromHolder,
                    holderUi.dailyDeclinedMissedPayout
                ) {
                    maxOf(
                        rejectedFromApp.sumOf { it.payout },
                        rejectedFromHolder.sumOf { it.payout ?: 0.0 },
                        holderUi.dailyDeclinedMissedPayout
                    )
                }

                val topGateCode = holderUi.gateRecords.firstOrNull()?.gateCode?.takeIf { it.isNotBlank() && it != "N/A" }

                CompactActionBubbleOverlay(
                    state = bubbleState,
                    theme = currentTheme,
                    designIndex = designIdx,
                    expandEffect = currentEffect,
                    autoclickActive = !botPaused && pause5mRemainingSec == 0,
                    pause5mRemainingSec = pause5mRemainingSec,
                    autoCollapseSeconds = activeCollapseSec,
                    collapseContextLabel = if (hasActiveOffer) "Oferta" else "Espera",
                    compactIdleMode = compactIdleMode,
                    silentAll = silentAll,
                    undoBlacklistStoreName = undoBlacklistStoreName,
                    bubbleSizeDp = holderUi.bubbleSizeDp,
                    panelWidthDp = expandedWidthDp,
                    buttonScale = buttonScale,
                    cardScale = cardScale,
                    fontScale = fontScale,
                    quickControlsExpanded = quickControlsExpanded,
                    tenMinAlarmEnabled = tenMinAlarmEnabled && !silentAll,
                    tenMinLoopForever = tenMinLoopForever,
                    tenMinRepeatSec = tenMinRepeatSec,
                    acceptedCount = acceptedTodayCount,
                    acceptedSum = acceptedTodaySum,
                    rejectedCount = rejectedTodayCount,
                    rejectedSum = rejectedTodaySum,
                    ar100Percent = holderUi.rolling100ArPercent,
                    arFloorPercent = holderUi.activeProfile.arFloorPercent,
                    minDpmThreshold = holderUi.activeProfile.minDollarsPerMile,
                    rainNightModeActive = isCurrentStoreBlacklisted,
                    topGateCode = topGateCode,
                    activeProfileName = holderUi.activeProfile.name,
                    isVoiceListening = isVoiceListening,
                    autoReadVoiceEnabled = effectiveVoiceOn,
                    templates = templates,
                    autoMessagesEnabled = autoMsgOn,
                    dynamicVarsEnabled = dynVarsOn,
                    activeCustomer = activeCust,
                    activeStore = activeStore,
                    ringColorHex = ringHex,
                    showTime = showTime,
                    showDpm = showDpm,
                    showMpm = showMpm,
                    showCustomer = showCustomer,
                    cmdQuickMsg = cmdQuickMsg,
                    cmdAccept = cmdAccept,
                    cmdReject = cmdReject,
                    cmdSaveSnap = cmdSaveSnap,
                    cmdScanNow = cmdScanNow,
                    miniBarEnabled = miniBarOn,
                    closeBtnEnabled = closeBtnOn,
                    cmdPause5m = cmdPause5m,
                    cmdGas15 = cmdGas15,
                    cmdVoice = cmdVoice,
                    cmdColdZone = cmdColdZone,
                    cmdCopyAll = cmdCopyAll,
                    cmdOpenApp = cmdOpenApp,
                    isDragging = isDraggingBubble,
                    nearDiscard = nearDiscardZone,
                    onDragStart = {
                        isDraggingBubble = true
                        nearDiscardZone = false
                    },
                    onDragMove = { dx, dy ->
                        moveBubbleBy(dx, dy)
                        val lpNow = bubbleLayoutParams
                        val screenH = resources.displayMetrics.heightPixels
                        val screenW = resources.displayMetrics.widthPixels
                        if (lpNow != null) {
                            nearDiscardZone = lpNow.y > (screenH * 0.72f).toInt() &&
                                    abs((lpNow.x + 80) - (screenW / 2)) < 220
                        }
                    },
                    onDragEnd = {
                        val shouldHide = nearDiscardZone
                        isDraggingBubble = false
                        nearDiscardZone = false
                        if (shouldHide) {
                            AppPrefs.setBubbleEnabled(applicationContext, false)
                            DashPilotStateHolder.setBubbleVisible(false)
                            BubbleExclusionZone.clear()
                            stopSelf()
                        } else {
                            snapBubbleToEdge()
                        }
                    },
                    onToggleQuickControlsExpanded = { nextExp ->
                        AppPrefs.setBubbleQuickControlsExpanded(applicationContext, nextExp)
                    },
                    onCycleCollapseSeconds = {
                        val nextVal = nextCollapsePreset(activeCollapseSec)
                        if (hasActiveOffer) {
                            AppPrefs.setBubbleCollapseOfferSec(applicationContext, nextVal)
                        } else {
                            AppPrefs.setBubbleCollapseIdleSec(applicationContext, nextVal)
                        }
                        AppPrefs.notifyBubbleConfigChanged()
                        if (bubbleState.expanded && nextVal > 0) {
                            expandedAutoCloseNonce += 1
                        }
                    },
                    onToggleAutoclick = { activeNow ->
                        if (activeNow) pause5mRemainingSec = 0
                        AppPrefs.setBotPaused(applicationContext, !activeNow)
                    },
                    onManualAcceptOffer = {
                        AppPrefs.queueManualBubbleAction("ACCEPT")
                        AppPrefs.requestImmediateScan()
                        if (effectiveVoiceOn) {
                            DashPilotStateHolder.speak("Aceptando orden manualmente")
                        }
                        mainHandler.post {
                            Toast.makeText(applicationContext, "Comando: Aceptar orden", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onManualRejectOffer = {
                        AppPrefs.queueManualBubbleAction("REJECT")
                        AppPrefs.requestImmediateScan()
                        if (effectiveVoiceOn) {
                            DashPilotStateHolder.speak("Rechazando orden manualmente")
                        }
                        mainHandler.post {
                            Toast.makeText(applicationContext, "Comando: Rechazar orden", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onToggleRainNightMode = {
                        if (currentStoreCandidate.isNotBlank()) {
                            AppPrefs.setAutoRejectBlacklistedStoresEnabled(applicationContext, true)
                            AppPrefs.addBlacklistEntry(applicationContext, currentStoreCandidate)
                            AppPrefs.addBlacklistedStore(
                                context = applicationContext,
                                storeName = currentStoreCandidate,
                                reason = "Agregada desde panel de burbuja"
                            )
                            undoBlacklistStoreName = currentStoreCandidate
                            if (effectiveVoiceOn) {
                                DashPilotStateHolder.speak("$currentStoreCandidate agregada a lista negra")
                            }
                            mainHandler.post {
                                Toast.makeText(
                                    applicationContext,
                                    "Lista Negra: $currentStoreCandidate",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        } else {
                            mainHandler.post {
                                Toast.makeText(
                                    applicationContext,
                                    "No hay tienda activa para agregar a Lista Negra",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    },
                    onUndoBlacklistStore = { storeToUndo ->
                        AppPrefs.removeBlacklistEntry(applicationContext, storeToUndo)
                        blacklistedStores
                            .filter { it.storeName.equals(storeToUndo, ignoreCase = true) }
                            .forEach { AppPrefs.deleteBlacklistedStore(applicationContext, it.id) }
                        undoBlacklistStoreName = null
                        mainHandler.post {
                            Toast.makeText(applicationContext, "Quitada de Lista Negra: $storeToUndo", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onToggleSilentAll = { nextSilent ->
                        AppPrefs.setBubbleSilentAll(applicationContext, nextSilent)
                        if (nextSilent) {
                            DashPilotStateHolder.stopSpeaking()
                        }
                        AppPrefs.notifyBubbleConfigChanged()
                    },
                    onPause5m = {
                        pause5mRemainingSec = 300
                        AppPrefs.setBotPaused(applicationContext, true)
                        if (effectiveVoiceOn) {
                            DashPilotStateHolder.speak("Piloto pausado por 5 minutos")
                        }
                        mainHandler.post {
                            Toast.makeText(applicationContext, "Pausa de 5 min activada", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onAddGas15 = {
                        AppPrefs.addDailyExpenseGas15(applicationContext)
                        if (effectiveVoiceOn) {
                            DashPilotStateHolder.speak("Registrados 15 dólares de gasolina")
                        }
                        mainHandler.post {
                            Toast.makeText(applicationContext, "Registrado +$15.00 gasto gasolina", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onToggleVoiceMic = {
                        if (isVoiceListening) {
                            VoiceCommandEngine.stopListening()
                        } else {
                            VoiceCommandEngine.startListening(applicationContext)
                        }
                    },
                    onToggleAutoReadVoice = { next ->
                        AppPrefs.setAutoReadVoiceEnabled(applicationContext, next)
                        if (next && silentAll) {
                            AppPrefs.setBubbleSilentAll(applicationContext, false)
                        }
                        lastSpokenOfferKey = ""
                        if (!next) {
                            DashPilotStateHolder.stopSpeaking()
                        } else {
                            val stNow = DashPilotStateHolder.state.value
                            if (!stNow.toggles.voiceAlertsEnabled || !stNow.activeProfile.voiceAlertsEnabled) {
                                DashPilotStateHolder.updateToggles(stNow.toggles.copy(voiceAlertsEnabled = true))
                                DashPilotStateHolder.updateActiveProfile(stNow.activeProfile.copy(voiceAlertsEnabled = true))
                            }
                        }
                    },
                    onCopyGateOrNote = {
                        val targetText = topGateCode ?: bubbleState.address.takeIf { it.isNotBlank() && it != "Sin dirección" } ?: ""
                        if (targetText.isNotBlank()) {
                            copyText(targetText)
                            if (effectiveVoiceOn) {
                                DashPilotStateHolder.speak("Copiado $targetText")
                            }
                            mainHandler.post {
                                Toast.makeText(applicationContext, "Copiado: $targetText", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    onCopyAllOfferInfo = {
                        val fullInfo = buildString {
                            append("Cliente: ${activeCust.ifBlank { "N/D" }}\n")
                            append("Tienda: ${bubbleState.merchant.ifBlank { activeStore.ifBlank { "N/D" } }}\n")
                            append("Dirección: ${bubbleState.address.ifBlank { "N/D" }}\n")
                            append("Pago: $${String.format(Locale.US, "%.2f", bubbleState.payout)}\n")
                            append("Millas: ${String.format(Locale.US, "%.1f", bubbleState.miles)} mi (${bubbleState.minutes} min)\n")
                            append("$/mi: $${String.format(Locale.US, "%.2f", dpmNow)}")
                        }
                        copyText(fullInfo)
                        if (effectiveVoiceOn) {
                            DashPilotStateHolder.speak("Datos de la orden copiados")
                        }
                        mainHandler.post {
                            Toast.makeText(applicationContext, "Todo copiado al portapapeles", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onResetColdZone = {
                        AppPrefs.requestImmediateScan()
                        if (effectiveVoiceOn) {
                            DashPilotStateHolder.speak("Zona fría reiniciada")
                        }
                        mainHandler.post {
                            Toast.makeText(applicationContext, "Zona fría reiniciada y radar activo", Toast.LENGTH_SHORT).show()
                        }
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
                            Toast.makeText(applicationContext, "Mensaje copiado y listo para chat", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onToggleExpand = {
                        val nextExp = !bubbleState.expanded
                        AppPrefs.setBubbleExpanded(nextExp)
                        publishExclusionZone(nextExp)
                        if (nextExp && activeCollapseSec > 0) expandedAutoCloseNonce += 1
                    },
                    onMinimize = {
                        AppPrefs.setBubbleExpanded(false)
                        publishExclusionZone(false)
                    },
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
                    onChangeRingColor = { newHex ->
                        AppPrefs.setTenMinRingColorHex(applicationContext, newHex)
                    },
                    onDisableBubble = {
                        AppPrefs.setBubbleEnabled(applicationContext, false)
                        DashPilotStateHolder.setBubbleVisible(false)
                        BubbleExclusionZone.clear()
                        stopSelf()
                    }
                )
            }
        }

        bubbleView = view
        try {
            windowManager?.addView(view, params)
            publishExclusionZone(false)
        } catch (_: Exception) {
            AppPrefs.setBubbleEnabled(applicationContext, false)
            stopSelf()
        }
    }

    override fun onDestroy() {
        BubbleExclusionZone.clear()
        bubbleAudioHandler.removeCallbacksAndMessages(null)
        runCatching { activeBubbleToneGenerator?.release() }
        activeBubbleToneGenerator = null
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
    designIndex: Int,
    expandEffect: BubbleExpandEffect,
    autoclickActive: Boolean,
    pause5mRemainingSec: Int,
    autoCollapseSeconds: Int,
    collapseContextLabel: String = "Oferta",
    compactIdleMode: Boolean = false,
    silentAll: Boolean = false,
    undoBlacklistStoreName: String? = null,
    bubbleSizeDp: Int,
    panelWidthDp: Int = 320,
    buttonScale: Float = 1.0f,
    cardScale: Float = 1.0f,
    fontScale: Float = 1.0f,
    quickControlsExpanded: Boolean = true,
    tenMinAlarmEnabled: Boolean = true,
    tenMinLoopForever: Boolean = true,
    tenMinRepeatSec: Int = 4,
    acceptedCount: Int,
    acceptedSum: Double,
    rejectedCount: Int,
    rejectedSum: Double,
    ar100Percent: Int,
    arFloorPercent: Int,
    minDpmThreshold: Double,
    rainNightModeActive: Boolean,
    topGateCode: String?,
    activeProfileName: String,
    isVoiceListening: Boolean,
    autoReadVoiceEnabled: Boolean,
    templates: List<QuickMessageTemplate>,
    autoMessagesEnabled: Boolean,
    dynamicVarsEnabled: Boolean,
    activeCustomer: String,
    activeStore: String,
    ringColorHex: Long,
    showTime: Boolean,
    showDpm: Boolean,
    showMpm: Boolean,
    showCustomer: Boolean,
    cmdQuickMsg: Boolean,
    cmdAccept: Boolean = true,
    cmdReject: Boolean = true,
    cmdSaveSnap: Boolean,
    cmdScanNow: Boolean,
    miniBarEnabled: Boolean,
    closeBtnEnabled: Boolean,
    cmdPause5m: Boolean,
    cmdGas15: Boolean,
    cmdVoice: Boolean,
    cmdColdZone: Boolean,
    cmdCopyAll: Boolean,
    cmdOpenApp: Boolean,
    isDragging: Boolean,
    nearDiscard: Boolean,
    onDragStart: () -> Unit,
    onDragMove: (Float, Float) -> Unit,
    onDragEnd: () -> Unit,
    onToggleQuickControlsExpanded: (Boolean) -> Unit = {},
    onCycleCollapseSeconds: () -> Unit,
    onToggleAutoclick: (Boolean) -> Unit,
    onManualAcceptOffer: () -> Unit = {},
    onManualRejectOffer: () -> Unit = {},
    onToggleRainNightMode: () -> Unit,
    onUndoBlacklistStore: (String) -> Unit = {},
    onToggleSilentAll: (Boolean) -> Unit = {},
    onPause5m: () -> Unit,
    onAddGas15: () -> Unit,
    onToggleVoiceMic: () -> Unit,
    onToggleAutoReadVoice: (Boolean) -> Unit,
    onCopyGateOrNote: () -> Unit,
    onCopyAllOfferInfo: () -> Unit,
    onResetColdZone: () -> Unit,
    onOpenMainApp: () -> Unit,
    onToggleAutoMessages: (Boolean) -> Unit,
    onToggleDynamicVars: (Boolean) -> Unit,
    onSendQuickMessage: (QuickMessageTemplate) -> Unit,
    onToggleExpand: () -> Unit,
    onMinimize: () -> Unit,
    onForceScan: () -> Unit,
    onSaveSnapshot: () -> Unit,
    onChangeRingColor: (Long) -> Unit,
    onDisableBubble: () -> Unit
) {
    var bubbleTab by remember { mutableIntStateOf(0) }

    val hasActiveOffer = state.hasOffer && state.payout > 0.0
    val isAcceptedDecision = state.verdict.contains("ACEPTAD", true)
    val isRejectedDecision = state.verdict.contains("RECHAZAD", true)

    val bubbleCtx = LocalContext.current
    val isNightDim = remember { DashPilotAdvancedStore.isNightGlareGuardEnabled(bubbleCtx) && DashPilotAdvancedStore.isNightHoursNow() }
    val neonGreen = if (isNightDim) Color(0xFF16A34A) else Color(0xFF22C55E)
    val neonRed = if (isNightDim) Color(0xFFDC2626) else Color(0xFFEF4444)

    val dpm = if (state.miles > 0.05) state.payout / state.miles else 0.0
    val mpm = if (state.miles > 0.05 && state.minutes > 0) state.minutes.toDouble() / state.miles else 0.0
    val dpmColor = when {
        dpm <= 0.0 -> Color(0xFF94A3B8)
        dpm >= minDpmThreshold -> neonGreen
        dpm >= minDpmThreshold * 0.78 -> Color(0xFFF59E0B)
        else -> neonRed
    }
    val mpmColor = when {
        mpm <= 0.0 -> Color(0xFF94A3B8)
        mpm <= 3.5 -> neonGreen
        mpm <= 6.0 -> Color(0xFFF59E0B)
        else -> neonRed
    }
    val arColor = when {
        ar100Percent >= arFloorPercent -> neonGreen
        ar100Percent >= (arFloorPercent - 5).coerceAtLeast(0) -> Color(0xFFF59E0B)
        else -> neonRed
    }

    val customerDisplay = activeCustomer.ifBlank { "Sin detectar" }
    val reasonText = state.statusSummary.takeIf { it.isNotBlank() && it != "Esperando lectura de pantalla..." }
        ?: BubbleEnhancements.decisionReason

    val (ruleBadgeText, ruleBadgeTextColor, ruleBadgeBg) = remember(
        reasonText,
        state.verdict,
        rainNightModeActive,
        dpm,
        mpm,
        minDpmThreshold
    ) {
        resolveTriggerRuleBadge(reasonText, state.verdict, rainNightModeActive, dpm, mpm, minDpmThreshold)
    }

    val verdictBarColor by animateColorAsState(
        targetValue = when {
            rainNightModeActive -> neonRed
            isAcceptedDecision -> neonGreen
            isRejectedDecision -> neonRed
            hasActiveOffer -> Color(0xFF38BDF8)
            else -> Color(0xFF334155)
        },
        label = "verdictBarColor"
    )

    val acceptedPop by animateFloatAsState(
        targetValue = 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 420f),
        label = "acceptedPop"
    )
    var acceptedPulse by remember { mutableStateOf(false) }
    LaunchedEffect(acceptedCount) {
        acceptedPulse = true
        delay(180L)
        acceptedPulse = false
    }
    val acceptedScale by animateFloatAsState(
        targetValue = if (acceptedPulse) 1.12f else acceptedPop,
        label = "acceptedScale"
    )

    var rejectedPulse by remember { mutableStateOf(false) }
    LaunchedEffect(rejectedCount) {
        rejectedPulse = true
        delay(180L)
        rejectedPulse = false
    }
    val rejectedScale by animateFloatAsState(
        targetValue = if (rejectedPulse) 1.12f else 1f,
        label = "rejectedScale"
    )

    val activeDesign = when (designIndex) {
        1 -> BubbleDesign.NEUMORPHISM
        2 -> BubbleDesign.NEON_CYBERPUNK
        3 -> BubbleDesign.MATERIAL_YOU
        else -> BubbleDesign.GLASSMORPHISM
    }
    val isLightDesign = activeDesign == BubbleDesign.NEUMORPHISM

    val dragModifier = Modifier.pointerInput(Unit) {
        detectDragGestures(
            onDragStart = { onDragStart() },
            onDragEnd = { onDragEnd() },
            onDragCancel = { onDragEnd() },
            onDrag = { change, dragAmount ->
                change.consume()
                onDragMove(dragAmount.x, dragAmount.y)
            }
        )
    }

    val bubblePill: @Composable () -> Unit = {
        var tenMinActive by remember { mutableStateOf(false) }
        var tenMinSec by remember { mutableIntStateOf(600) }
        var tenMinExpiredAlerting by remember { mutableStateOf(false) }

        LaunchedEffect(tenMinActive) {
            while (tenMinActive && tenMinSec > 0) {
                delay(1000L)
                tenMinSec -= 1
                if ((tenMinSec == 60 || tenMinSec == 15) && autoReadVoiceEnabled) {
                    DashPilotStateHolder.speak("Quedan ${tenMinSec} segundos en el temporizador de 10 minutos")
                }
            }
            if (tenMinActive && tenMinSec <= 0) {
                tenMinActive = false
                tenMinSec = 0
                if (autoReadVoiceEnabled) {
                    DashPilotStateHolder.speak("Tiempo de 10 minutos completado")
                }
                if (tenMinAlarmEnabled) {
                    tenMinExpiredAlerting = true
                }
            }
        }

        LaunchedEffect(tenMinExpiredAlerting, tenMinAlarmEnabled, tenMinLoopForever, tenMinRepeatSec) {
            if (!tenMinExpiredAlerting || !tenMinAlarmEnabled) return@LaunchedEffect
            val waitMs = (tenMinRepeatSec.coerceIn(2, 15)) * 1000L
            do {
                playTenMinExpiredTone()
                if (!tenMinLoopForever) break
                delay(waitMs)
            } while (tenMinExpiredAlerting)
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

        val payoutStr = if (hasActiveOffer) {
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

        UnTimeCircleTenMinBubble(
            payoutText = payoutStr,
            metricsText = metricsStr,
            hasActiveOffer = hasActiveOffer,
            verdictSymbol = timedVerdictSymbol,
            verdictIsAccept = timedVerdictAccept,
            tenMinActive = tenMinActive,
            tenMinRemainingSec = tenMinSec,
            tenMinExpiredAlerting = tenMinExpiredAlerting,
            ringColorHex = ringColorHex,
            bubbleSizeDp = bubbleSizeDp.coerceIn(48, 92),
            miniBarEnabled = miniBarEnabled,
            showCloseBadge = closeBtnEnabled && !state.expanded,
            onToggleExpand = { onToggleExpand() },
            onToggleTenMin = {
                if (tenMinExpiredAlerting) {
                    tenMinExpiredAlerting = false
                    tenMinActive = false
                    tenMinSec = 600
                } else if (tenMinActive) {
                    tenMinActive = false
                    tenMinSec = 600
                } else {
                    tenMinExpiredAlerting = false
                    tenMinSec = 600
                    tenMinActive = true
                }
            },
            onCloseBubble = {
                tenMinExpiredAlerting = false
                onDisableBubble()
            },
            modifier = dragModifier
        )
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
            BubbleThemeWrapper(theme = activeDesign, panelWidthDp = panelWidthDp) {
                val panelRingColor = Color(ringColorHex)
                val ringPalette = listOf(
                    0xFFFBBF24L,
                    0xFF00E5FFL,
                    0xFF22C55EL,
                    0xFFF43F5EL,
                    0xFFA855F7L
                )
                val subTextColor = if (isLightDesign) Color(0xFF475569) else Color(0xFF94A3B8)
                val boxBg = if (isLightDesign) Color(0xFFF1F5F9) else Color(0xFF111827)
                val boxBorder = if (isLightDesign) Color(0xFFCBD5E1) else Color(0xFF1E293B)

                val storeTitleText = state.merchant.takeIf { it.isNotBlank() && it != "Sin oferta activa" }
                    ?: activeStore.takeIf { it.isNotBlank() }
                    ?: "Esperando comercio"
                val priceBadgeText = if (state.payout > 0.0) {
                    "$" + String.format(Locale.US, "%.2f", state.payout)
                } else {
                    "$0.00"
                }

                val pulseTransition = rememberInfiniteTransition(label = "offerPulse")
                val priceScale by pulseTransition.animateFloat(
                    initialValue = 1f,
                    targetValue = if (hasActiveOffer) 1.07f else 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 650, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "priceScale"
                )
                val animatedPriceBg by animateColorAsState(
                    targetValue = if (hasActiveOffer) Color(0xFF16A34A) else Color(0xFF1E3A8A),
                    label = "priceBg"
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(scaledDp(8f, cardScale))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(scaledDp(6f, cardScale)),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color(0x2E22C55E)),
                            border = BorderStroke(1.5.dp, neonGreen),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).scale(acceptedScale)
                        ) {
                            Column(
                                modifier = Modifier.padding(
                                    horizontal = scaledDp(8f, cardScale),
                                    vertical = scaledDp(8f, cardScale)
                                ),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "ACEPTADAS",
                                    color = neonGreen,
                                    fontSize = scaledSp(9f, fontScale),
                                    fontWeight = FontWeight.Black,
                                    maxLines = 1
                                )
                                Text(
                                    text = "$" + String.format(Locale.US, "%.2f", acceptedSum),
                                    color = if (isLightDesign) Color(0xFF14532D) else Color(0xFF86EFAC),
                                    style = TextStyle(
                                        fontSize = scaledSp(13.5f, fontScale),
                                        fontWeight = FontWeight.ExtraBold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    maxLines = 1
                                )
                                Text(
                                    text = "$acceptedCount órd.",
                                    color = neonGreen,
                                    fontSize = scaledSp(10.5f, fontScale),
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }

                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color(0x2EEF4444)),
                            border = BorderStroke(1.5.dp, neonRed),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).scale(rejectedScale)
                        ) {
                            Column(
                                modifier = Modifier.padding(
                                    horizontal = scaledDp(8f, cardScale),
                                    vertical = scaledDp(8f, cardScale)
                                ),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "RECHAZADAS",
                                    color = neonRed,
                                    fontSize = scaledSp(9f, fontScale),
                                    fontWeight = FontWeight.Black,
                                    maxLines = 1
                                )
                                Text(
                                    text = "$" + String.format(Locale.US, "%.2f", rejectedSum),
                                    color = if (isLightDesign) Color(0xFF7F1D1D) else Color(0xFFFCA5A5),
                                    style = TextStyle(
                                        fontSize = scaledSp(13.5f, fontScale),
                                        fontWeight = FontWeight.ExtraBold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    maxLines = 1
                                )
                                Text(
                                    text = "$rejectedCount órd.",
                                    color = neonRed,
                                    fontSize = scaledSp(10.5f, fontScale),
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }

                        Card(
                            colors = CardDefaults.cardColors(containerColor = arColor.copy(alpha = 0.20f)),
                            border = BorderStroke(1.5.dp, arColor),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(
                                    horizontal = scaledDp(8f, cardScale),
                                    vertical = scaledDp(8f, cardScale)
                                ),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "AR100",
                                    color = arColor,
                                    fontSize = scaledSp(9.5f, fontScale),
                                    fontWeight = FontWeight.Black
                                )
                                Text(
                                    text = "$ar100Percent%",
                                    color = arColor,
                                    style = TextStyle(
                                        fontSize = scaledSp(14f, fontScale),
                                        fontWeight = FontWeight.ExtraBold,
                                        fontFeatureSettings = "tnum"
                                    )
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.Transparent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        Color(0xFF0F172A),
                                        Color(0xFF172554),
                                        Color(0xFF14532D).copy(alpha = 0.7f)
                                    )
                                ),
                                RoundedCornerShape(16.dp)
                            )
                            .border(1.5.dp, Color(0xFF38BDF8), RoundedCornerShape(16.dp))
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        horizontal = scaledDp(10f, cardScale),
                                        vertical = scaledDp(8f, cardScale)
                                    ),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                                ) {
                                    Text(
                                        text = storeTitleText,
                                        color = Color.White,
                                        fontSize = scaledSp(15f, fontScale),
                                        fontWeight = FontWeight.Black,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (state.miles > 0.0) {
                                            String.format(Locale.US, "%.1f mi", state.miles) +
                                                    if (state.minutes > 0) " • ${state.minutes} min" else ""
                                        } else {
                                            "Perfil: $activeProfileName"
                                        },
                                        color = Color(0xFF7DD3FC),
                                        fontSize = scaledSp(11f, fontScale),
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = animatedPriceBg,
                                    border = BorderStroke(1.5.dp, Color(0xFFFDE047)),
                                    modifier = Modifier.scale(priceScale)
                                ) {
                                    Text(
                                        text = priceBadgeText,
                                        color = Color.White,
                                        style = TextStyle(
                                            fontSize = scaledSp(17f, fontScale),
                                            fontWeight = FontWeight.Black,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(
                                            horizontal = scaledDp(10f, buttonScale),
                                            vertical = scaledDp(6f, buttonScale)
                                        )
                                    )
                                }

                                Spacer(modifier = Modifier.width(6.dp))

                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Surface(
                                        color = boxBg,
                                        shape = CircleShape,
                                        modifier = Modifier
                                            .size(scaledDp(26f, buttonScale))
                                            .clickable { onMinimize() }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text("−", fontSize = scaledSp(14f, fontScale), fontWeight = FontWeight.Black)
                                        }
                                    }
                                    if (closeBtnEnabled) {
                                        Surface(
                                            color = Color(0xFF7F1D1D),
                                            shape = CircleShape,
                                            modifier = Modifier
                                                .size(scaledDp(26f, buttonScale))
                                                .clickable { onDisableBubble() }
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text("✕", color = Color(0xFFFCA5A5), fontSize = scaledSp(12f, fontScale), fontWeight = FontWeight.Black)
                                            }
                                        }
                                    }
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .background(verdictBarColor)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(boxBg)
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Surface(
                            color = if (bubbleTab == 0) Color(0xFF1D4ED8) else Color.Transparent,
                            shape = RoundedCornerShape(11.dp),
                            modifier = Modifier.weight(1f).clickable { bubbleTab = 0 }
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = scaledDp(6f, buttonScale))) {
                                Text(
                                    "Oferta",
                                    color = if (bubbleTab == 0) Color.White else LocalContentColor.current,
                                    fontSize = scaledSp(12f, fontScale),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        if (cmdQuickMsg) {
                            Surface(
                                color = if (bubbleTab == 1) Color(0xFF1D4ED8) else Color.Transparent,
                                shape = RoundedCornerShape(11.dp),
                                modifier = Modifier.weight(1f).clickable { bubbleTab = 1 }
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = scaledDp(6f, buttonScale))) {
                                    Text(
                                        "Mensajes",
                                        color = if (bubbleTab == 1) Color.White else LocalContentColor.current,
                                        fontSize = scaledSp(12f, fontScale),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    if (bubbleTab == 1 && cmdQuickMsg) {
                        BubbleMessagesTabPanel(
                            isLightSurface = isLightDesign,
                            templates = templates,
                            autoMsgOn = autoMessagesEnabled,
                            dynVarsOn = dynamicVarsEnabled,
                            buttonScale = buttonScale,
                            cardScale = cardScale,
                            fontScale = fontScale,
                            onToggleAutoMsg = onToggleAutoMessages,
                            onToggleDynVars = onToggleDynamicVars,
                            onSendQuickTemplate = onSendQuickMessage
                        )
                    } else {
                        Surface(
                            color = boxBg,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, boxBorder, RoundedCornerShape(16.dp))
                        ) {
                            Column(
                                modifier = Modifier.padding(scaledDp(10f, cardScale)),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Surface(
                                            color = ruleBadgeBg,
                                            shape = RoundedCornerShape(6.dp),
                                            border = BorderStroke(1.dp, ruleBadgeTextColor.copy(alpha = 0.65f))
                                        ) {
                                            Text(
                                                text = ruleBadgeText,
                                                color = ruleBadgeTextColor,
                                                fontSize = scaledSp(9.5f, fontScale),
                                                fontWeight = FontWeight.Black,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                        if (showDpm) {
                                            Text(
                                                text = if (dpm > 0.0) "$" + String.format(Locale.US, "%.2f/mi", dpm) else "$0.00/mi",
                                                color = dpmColor,
                                                style = TextStyle(
                                                    fontSize = scaledSp(11.5f, fontScale),
                                                    fontWeight = FontWeight.ExtraBold,
                                                    fontFeatureSettings = "tnum"
                                                )
                                            )
                                        }
                                        if (showMpm) {
                                            Text(
                                                text = if (mpm > 0.0) String.format(Locale.US, "%.1fm/mi", mpm) else "0.0m/mi",
                                                color = mpmColor,
                                                style = TextStyle(
                                                    fontSize = scaledSp(11.5f, fontScale),
                                                    fontWeight = FontWeight.ExtraBold,
                                                    fontFeatureSettings = "tnum"
                                                )
                                            )
                                        }
                                    }
                                    val autoStatusLabel = if (pause5mRemainingSec > 0) {
                                        "PAUSA ${pause5mRemainingSec / 60}:${String.format(Locale.US, "%02d", pause5mRemainingSec % 60)}"
                                    } else if (autoclickActive) {
                                        "AUTO ON"
                                    } else {
                                        "AUTO OFF"
                                    }
                                    Text(
                                        text = autoStatusLabel,
                                        color = if (autoclickActive) neonGreen else neonRed,
                                        fontSize = scaledSp(10.5f, fontScale),
                                        fontWeight = FontWeight.Black
                                    )
                                }

                                if (showCustomer) {
                                    Text(
                                        text = "Cliente: $customerDisplay",
                                        color = if (isLightDesign) Color(0xFF0369A1) else Color(0xFF7DD3FC),
                                        fontSize = scaledSp(11f, fontScale),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                if (state.address.isNotBlank()) {
                                    Text(
                                        text = state.address,
                                        color = subTextColor,
                                        fontSize = scaledSp(11f, fontScale),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Text(
                                    text = "Motivo: $reasonText",
                                    color = if (isLightDesign) Color(0xFF334155) else Color(0xFFE2E8F0),
                                    fontSize = scaledSp(10.5f, fontScale),
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (hasActiveOffer && (cmdAccept || cmdReject)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (cmdAccept) {
                                    Surface(
                                        color = Color(0xFF14532D),
                                        border = BorderStroke(1.5.dp, neonGreen),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f).clickable { onManualAcceptOffer() }
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(vertical = scaledDp(8f, buttonScale))
                                        ) {
                                            Text(
                                                "✓ Aceptar",
                                                color = Color(0xFF86EFAC),
                                                fontSize = scaledSp(11.5f, fontScale),
                                                fontWeight = FontWeight.Black,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                                if (cmdReject) {
                                    Surface(
                                        color = Color(0xFF7F1D1D),
                                        border = BorderStroke(1.5.dp, neonRed),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f).clickable { onManualRejectOffer() }
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(vertical = scaledDp(8f, buttonScale))
                                        ) {
                                            Text(
                                                "✕ Rechazar",
                                                color = Color(0xFFFCA5A5),
                                                fontSize = scaledSp(11.5f, fontScale),
                                                fontWeight = FontWeight.Black,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (undoBlacklistStoreName != null) {
                            Surface(
                                color = Color(0xFF450A0A),
                                border = BorderStroke(1.dp, neonRed),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Bloqueada: $undoBlacklistStoreName",
                                        color = Color(0xFFFCA5A5),
                                        fontSize = scaledSp(10.5f, fontScale),
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f).padding(end = 6.dp)
                                    )
                                    Text(
                                        text = "DESHACER",
                                        color = Color(0xFFFDE047),
                                        fontSize = scaledSp(10.5f, fontScale),
                                        fontWeight = FontWeight.Black,
                                        modifier = Modifier.clickable { onUndoBlacklistStore(undoBlacklistStoreName) }
                                    )
                                }
                            }
                        }

                        if (topGateCode != null || (state.address.isNotBlank() && state.address != "Sin dirección")) {
                            val gateBtnLabel = if (topGateCode != null) "Copiar Portón: $topGateCode" else "Copiar Dirección / Nota"
                            Surface(
                                color = Color(0x2600E676),
                                border = BorderStroke(1.dp, Color(0xFF00E676)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().clickable { onCopyGateOrNote() }
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(
                                        vertical = scaledDp(8f, buttonScale),
                                        horizontal = scaledDp(10f, buttonScale)
                                    )
                                ) {
                                    Text(
                                        text = gateBtnLabel,
                                        color = if (isLightDesign) Color(0xFF065F46) else Color(0xFF6EE7B7),
                                        fontSize = scaledSp(11.5f, fontScale),
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        Surface(
                            color = boxBg,
                            border = BorderStroke(1.dp, boxBorder),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleQuickControlsExpanded(!quickControlsExpanded) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        horizontal = scaledDp(10f, cardScale),
                                        vertical = scaledDp(6f, buttonScale)
                                    ),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "4 Controles (Tiempo · AutoVoz · Pausar · Lista Negra)",
                                    color = LocalContentColor.current,
                                    fontSize = scaledSp(10.5f, fontScale),
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f).padding(end = 6.dp)
                                )
                                Text(
                                    text = if (quickControlsExpanded) "Ocultar ▲" else "Mostrar ▼",
                                    color = Color(0xFF38BDF8),
                                    fontSize = scaledSp(10.5f, fontScale),
                                    fontWeight = FontWeight.Black,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        AnimatedVisibility(
                            visible = quickControlsExpanded,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(scaledDp(6f, cardScale))) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val collapseLabel = if (autoCollapseSeconds > 0) {
                                        "Ocultar ($collapseContextLabel): ${autoCollapseSeconds}s ↻"
                                    } else {
                                        "Ocultar ($collapseContextLabel): Nunca ↻"
                                    }
                                    Surface(
                                        color = if (autoCollapseSeconds > 0) Color(0xFF1E3A8A) else Color(0xFF334155),
                                        border = BorderStroke(1.dp, if (autoCollapseSeconds > 0) Color(0xFF38BDF8) else Color(0xFF94A3B8)),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f).clickable { onCycleCollapseSeconds() }
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(
                                                vertical = scaledDp(8f, buttonScale),
                                                horizontal = scaledDp(8f, buttonScale)
                                            )
                                        ) {
                                            Text(
                                                text = collapseLabel,
                                                color = Color.White,
                                                fontSize = scaledSp(10.5f, fontScale),
                                                fontWeight = FontWeight.ExtraBold,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                    Surface(
                                        color = if (autoReadVoiceEnabled) Color(0x2622C55E) else boxBg,
                                        border = BorderStroke(1.dp, if (autoReadVoiceEnabled) neonGreen else boxBorder),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.clickable { onToggleAutoReadVoice(!autoReadVoiceEnabled) }
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(
                                                horizontal = scaledDp(10f, buttonScale),
                                                vertical = scaledDp(8f, buttonScale)
                                            )
                                        ) {
                                            Text(
                                                text = if (autoReadVoiceEnabled) "AutoVoz: ON" else "AutoVoz: OFF",
                                                color = if (autoReadVoiceEnabled) neonGreen else subTextColor,
                                                fontSize = scaledSp(10.5f, fontScale),
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Surface(
                                        color = if (autoclickActive) Color(0xFF14532D) else Color(0xFF450A0A),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f).clickable { onToggleAutoclick(!autoclickActive) }
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(vertical = scaledDp(8f, buttonScale))
                                        ) {
                                            Text(
                                                text = if (autoclickActive) "Pausar" else "Activar",
                                                color = Color.White,
                                                fontSize = scaledSp(10.5f, fontScale),
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    Surface(
                                        color = if (rainNightModeActive) Color(0xFF7F1D1D) else boxBg,
                                        border = BorderStroke(1.dp, if (rainNightModeActive) neonRed else boxBorder),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f).clickable { onToggleRainNightMode() }
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(
                                                vertical = scaledDp(8f, buttonScale),
                                                horizontal = scaledDp(4f, buttonScale)
                                            )
                                        ) {
                                            Text(
                                                text = if (rainNightModeActive) "Lista Negra ✓" else "Lista Negra",
                                                color = if (rainNightModeActive) Color(0xFFFCA5A5) else LocalContentColor.current,
                                                fontSize = scaledSp(10f, fontScale),
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        val showSecondarySections = hasActiveOffer || !compactIdleMode

                        if (showSecondarySections && (cmdScanNow || cmdSaveSnap)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (cmdScanNow) {
                                    Surface(
                                        color = Color(0xFF172554),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f).clickable { onForceScan() }
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(vertical = scaledDp(8f, buttonScale))
                                        ) {
                                            Text(
                                                "Escanear",
                                                color = Color(0xFF93C5FD),
                                                fontSize = scaledSp(10.5f, fontScale),
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                                if (cmdSaveSnap) {
                                    Surface(
                                        color = Color(0xFF064E3B),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f).clickable { onSaveSnapshot() }
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(vertical = scaledDp(8f, buttonScale))
                                        ) {
                                            Text(
                                                "Guardar",
                                                color = Color(0xFF6EE7B7),
                                                fontSize = scaledSp(10.5f, fontScale),
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        val extraRow1 = listOfNotNull(
                            if (cmdPause5m) Triple("Pausa 5m", Color(0xFF78350F)) { onPause5m() } else null,
                            if (cmdGas15) Triple("+$15 Gas", Color(0xFF312E81)) { onAddGas15() } else null,
                            if (cmdVoice) Triple(
                                if (isVoiceListening) "Mic ON" else "Mic Voz",
                                if (isVoiceListening) Color(0xFF065F46) else Color(0xFF1E293B)
                            ) { onToggleVoiceMic() } else null
                        )
                        if (showSecondarySections && extraRow1.isNotEmpty()) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                extraRow1.forEach { (lbl, cBg, act) ->
                                    Surface(
                                        color = cBg,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f).clickable { act() }
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(vertical = scaledDp(7f, buttonScale))
                                        ) {
                                            Text(
                                                lbl,
                                                color = Color.White,
                                                fontSize = scaledSp(10.5f, fontScale),
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        val extraRow2 = listOfNotNull(
                            if (cmdCopyAll) Triple("Copiar Todo", boxBg) { onCopyAllOfferInfo() } else null,
                            if (cmdColdZone) Triple("Zona Fría", boxBg) { onResetColdZone() } else null,
                            if (cmdOpenApp) Triple("Abrir App", Color(0xFF0F766E)) { onOpenMainApp() } else null
                        )
                        if (showSecondarySections && extraRow2.isNotEmpty()) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                extraRow2.forEach { (lbl, cBg, act) ->
                                    Surface(
                                        color = cBg,
                                        border = if (cBg == boxBg) BorderStroke(1.dp, boxBorder) else null,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f).clickable { act() }
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(vertical = scaledDp(7f, buttonScale))
                                        ) {
                                            Text(
                                                lbl,
                                                color = if (cBg == boxBg) LocalContentColor.current else Color.White,
                                                fontSize = scaledSp(10.5f, fontScale),
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Surface(
                            color = if (silentAll) Color(0xFF450A0A) else boxBg,
                            border = BorderStroke(1.dp, if (silentAll) neonRed else boxBorder),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().clickable { onToggleSilentAll(!silentAll) }
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(vertical = scaledDp(7f, buttonScale))
                            ) {
                                Text(
                                    text = if (silentAll) "Silencio Total: ON (Toca para restaurar)" else "Silencio Total: OFF",
                                    color = if (silentAll) Color(0xFFFCA5A5) else subTextColor,
                                    fontSize = scaledSp(10.5f, fontScale),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        if (showSecondarySections) {
                            Surface(
                                color = boxBg,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, boxBorder, RoundedCornerShape(14.dp))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(
                                            horizontal = scaledDp(10f, cardScale),
                                            vertical = scaledDp(7f, cardScale)
                                        ),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "Anillo 10m",
                                        color = panelRingColor,
                                        fontSize = scaledSp(11f, fontScale),
                                        fontWeight = FontWeight.Bold
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        ringPalette.forEach { hexItem ->
                                            val activeSw = ringColorHex == hexItem
                                            Box(
                                                modifier = Modifier
                                                    .size(scaledDp(if (activeSw) 20f else 16f, buttonScale))
                                                    .clip(CircleShape)
                                                    .background(Color(hexItem))
                                                    .border(
                                                        width = if (activeSw) 2.dp else 1.dp,
                                                        color = if (activeSw) LocalContentColor.current else Color(0x66888888),
                                                        shape = CircleShape
                                                    )
                                                    .clickable { onChangeRingColor(hexItem) }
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
    }

    Column(
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (expandEffect == BubbleExpandEffect.EXPAND_DOWN) {
            Column(horizontalAlignment = Alignment.Start, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                bubblePill()
                expandedPanel()
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                bubblePill()
                expandedPanel()
            }
        }

        AnimatedVisibility(visible = isDragging) {
            Surface(
                color = if (nearDiscard) Color(0xFFDC2626) else Color(0xCC1E293B),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.5.dp, if (nearDiscard) Color.White else Color(0xFFEF4444)),
                modifier = Modifier.padding(top = 4.dp)
            ) {
                Text(
                    text = if (nearDiscard) "✕ Soltar para ocultar" else "✕ Arrastra abajo para quitar",
                    color = Color.White,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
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
    buttonScale: Float = 1.0f,
    cardScale: Float = 1.0f,
    fontScale: Float = 1.0f,
    onToggleAutoMsg: (Boolean) -> Unit,
    onToggleDynVars: (Boolean) -> Unit,
    onSendQuickTemplate: (QuickMessageTemplate) -> Unit
) {
    val textColor = if (isLightSurface) Color(0xFF0F172A) else Color.White
    val cardBg = if (isLightSurface) Color(0xFFCBD5E1) else Color(0x440F172A)

    Column(verticalArrangement = Arrangement.spacedBy(scaledDp(8f, cardScale)), modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Surface(
                onClick = { onToggleAutoMsg(!autoMsgOn) },
                shape = RoundedCornerShape(10.dp),
                color = if (autoMsgOn) Color(0x3322C55E) else Color(0x22EF4444),
                border = BorderStroke(1.dp, if (autoMsgOn) Color(0xFF22C55E) else Color(0xFFEF4444)),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(
                        vertical = scaledDp(6f, buttonScale),
                        horizontal = scaledDp(4f, buttonScale)
                    )
                ) {
                    Text(
                        if (autoMsgOn) "AutoMsg: ON" else "AutoMsg: OFF",
                        color = if (autoMsgOn) Color(0xFF15803D) else Color(0xFFEF4444),
                        fontSize = scaledSp(11f, fontScale),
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
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(
                        vertical = scaledDp(6f, buttonScale),
                        horizontal = scaledDp(4f, buttonScale)
                    )
                ) {
                    Text(
                        if (dynVarsOn) "Vars: ON" else "Vars: OFF",
                        color = if (dynVarsOn) Color(0xFF0284C7) else textColor,
                        fontSize = scaledSp(11f, fontScale),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        if (templates.isEmpty()) {
            Text("Sin plantillas guardadas", color = textColor.copy(alpha = 0.75f), fontSize = scaledSp(12f, fontScale))
        } else {
            templates.filter { it.enabled }.take(4).forEach { tpl ->
                Surface(
                    onClick = { onSendQuickTemplate(tpl) },
                    shape = RoundedCornerShape(10.dp),
                    color = cardBg,
                    border = BorderStroke(1.dp, Color(0x5538BDF8)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(
                            horizontal = scaledDp(10f, cardScale),
                            vertical = scaledDp(7f, cardScale)
                        )
                    ) {
                        Text(
                            tpl.title.ifBlank { "Mensaje rápido" },
                            color = if (isLightSurface) Color(0xFF0369A1) else Color(0xFF38BDF8),
                            fontWeight = FontWeight.Bold,
                            fontSize = scaledSp(12f, fontScale),
                            maxLines = 1
                        )
                        Text(
                            tpl.body,
                            color = textColor.copy(alpha = 0.88f),
                            fontSize = scaledSp(11f, fontScale),
                            maxLines = 1
                        )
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
    hasActiveOffer: Boolean = false,
    verdictSymbol: String?,
    verdictIsAccept: Boolean,
    tenMinActive: Boolean,
    tenMinRemainingSec: Int,
    tenMinExpiredAlerting: Boolean = false,
    ringColorHex: Long,
    bubbleSizeDp: Int,
    miniBarEnabled: Boolean = true,
    showCloseBadge: Boolean = true,
    onToggleExpand: () -> Unit,
    onToggleTenMin: () -> Unit,
    onCloseBubble: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val ringColor = Color(ringColorHex)
    val progress = if (tenMinActive) (tenMinRemainingSec.toFloat() / 600f).coerceIn(0f, 1f) else 0f

    val priceBounceTransition = rememberInfiniteTransition(label = "bubblePriceBounce")
    val priceBounceScale by priceBounceTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (hasActiveOffer && verdictSymbol == null) 1.15f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 520, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "priceBounceScale"
    )

    val metricsColorTransition = rememberInfiniteTransition(label = "bubbleMetricsColor")
    val metricsColorShift by metricsColorTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "metricsColorShift"
    )
    val metricsVibrantColor = if (hasActiveOffer) {
        if (metricsColorShift < 0.5f) Color(0xFF38BDF8) else Color(0xFFFDE047)
    } else {
        if (metricsColorShift < 0.5f) Color(0xFF7DD3FC) else Color(0xFF6EE7B7)
    }

    val priceVibrantColor = if (hasActiveOffer) {
        Color(0xFF86EFAC)
    } else {
        Color(0xFFFDE047)
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
        modifier = modifier
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size((bubbleSizeDp + 16).dp)
                .clickable { onToggleExpand() }
        ) {
            if (miniBarEnabled) {
                Canvas(modifier = Modifier.fillMaxSize().padding(2.dp)) {
                    drawCircle(
                        color = ringColor.copy(alpha = 0.35f),
                        style = Stroke(width = 3.6.dp.toPx())
                    )
                    if (tenMinActive) {
                        drawArc(
                            color = ringColor,
                            startAngle = -90f,
                            sweepAngle = 360f * progress,
                            useCenter = false,
                            style = Stroke(
                                width = 5.2.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        )
                    }
                }
            }

            Surface(
                shape = CircleShape,
                color = Color(0xF5090E1A),
                border = BorderStroke(
                    width = 2.dp,
                    color = when {
                        verdictSymbol != null && verdictIsAccept -> Color(0xFF22C55E)
                        verdictSymbol != null && !verdictIsAccept -> Color(0xFFEF4444)
                        tenMinExpiredAlerting -> Color(0xFFEF4444)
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
                            color = priceVibrantColor,
                            style = TextStyle(
                                fontSize = if (hasActiveOffer) 13.5.sp else 12.sp,
                                fontWeight = FontWeight.Black,
                                fontFeatureSettings = "tnum",
                                shadow = Shadow(
                                    color = if (hasActiveOffer) Color(0xFF16A34A) else Color(0xFF0284C7),
                                    offset = Offset(0f, 1.5f),
                                    blurRadius = 6f
                                )
                            ),
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.scale(priceBounceScale)
                        )
                        Text(
                            text = metricsText,
                            color = metricsVibrantColor,
                            style = TextStyle(
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFeatureSettings = "tnum",
                                shadow = Shadow(
                                    color = Color(0xAA000000),
                                    offset = Offset(0f, 1f),
                                    blurRadius = 4f
                                )
                            ),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            if (showCloseBadge) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFDC2626))
                        .border(1.dp, Color.White, CircleShape)
                        .clickable { onCloseBubble() }
                ) {
                    Text("✕", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Black)
                }
            }
        }

        val mins = tenMinRemainingSec / 60
        val secs = tenMinRemainingSec % 60
        val btnBg = when {
            tenMinExpiredAlerting -> Color(0xFFDC2626)
            tenMinActive -> ringColor
            else -> Color(0xFF0F172A)
        }
        val btnBorder = if (tenMinExpiredAlerting) Color.White else ringColor
        val btnText = when {
            tenMinExpiredAlerting -> "10m FIN ✕"
            tenMinActive -> String.format(Locale.US, "10m %d:%02d", mins, secs)
            else -> "10 min"
        }
        val btnTextColor = when {
            tenMinExpiredAlerting -> Color.White
            tenMinActive -> Color(0xFF071019)
            else -> ringColor
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = btnBg,
            border = BorderStroke(1.5.dp, btnBorder),
            modifier = Modifier
                .defaultMinSize(minWidth = 74.dp, minHeight = 30.dp)
                .clickable { onToggleTenMin() }
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = btnText,
                    color = btnTextColor,
                    style = TextStyle(
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Black,
                        fontFeatureSettings = "tnum"
                    ),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
