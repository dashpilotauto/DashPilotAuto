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
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.ui.draw.rotate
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
import androidx.compose.ui.platform.LocalConfiguration
import com.dashpilotauto.app.engine.BubbleAdaptiveLayout
import com.dashpilotauto.app.engine.BubbleRuntimeDiagnostics
import com.dashpilotauto.app.engine.BubbleRuntimeInfo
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
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.data.AppThemeStyle
import com.dashpilotauto.app.data.BubbleExpandEffect
import com.dashpilotauto.app.data.BubbleLiveOfferState
import com.dashpilotauto.app.engine.BubbleOfferTelemetry
import com.dashpilotauto.app.engine.BubbleHudConfig
import com.dashpilotauto.app.engine.BubbleDisplayFreshness
import com.dashpilotauto.app.engine.BubbleReadingStage
import com.dashpilotauto.app.engine.TenMinuteTimerStage
import com.dashpilotauto.app.data.DashPilotStateHolder
import com.dashpilotauto.app.data.QuickMessageTemplate
import com.dashpilotauto.app.overlay.BubbleEnhancements
import com.dashpilotauto.app.util.DashPilotAdvancedStore
import com.dashpilotauto.app.voice.VoiceCommandEngine
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs

enum class BubbleDesign { GLASSMORPHISM, NEUMORPHISM, NEON_CYBERPUNK, MATERIAL_YOU }

private const val COLLAPSE_NO_EXPAND = AppPrefs.BUBBLE_COLLAPSE_NO_EXPAND
private const val COLLAPSE_NEVER = AppPrefs.BUBBLE_COLLAPSE_NEVER

private data class BubbleStructuralStyle(
    val panelCornerDp: Dp,
    val cardCornerDp: Dp,
    val pillCornerDp: Dp,
    val bgBrush: Brush,
    val borderColor: Color,
    val borderWidthDp: Dp,
    val contentColor: Color,
    val subTextColor: Color,
    val boxBg: Color,
    val boxBorder: Color,
    val tabActiveColor: Color,
    val headerBrush: Brush,
    val shadowElevation: Dp
)

private fun resolveBubbleStructuralStyle(design: BubbleDesign): BubbleStructuralStyle = when (design) {
    BubbleDesign.GLASSMORPHISM -> BubbleStructuralStyle(
        panelCornerDp = 24.dp,
        cardCornerDp = 16.dp,
        pillCornerDp = 12.dp,
        bgBrush = Brush.verticalGradient(listOf(Color(0xE60B172A), Color(0xF2060B16))),
        borderColor = Color(0xAA38BDF8),
        borderWidthDp = 1.6.dp,
        contentColor = Color.White,
        subTextColor = Color(0xFF93C5FD),
        boxBg = Color(0xCC0F1E36),
        boxBorder = Color(0x5538BDF8),
        tabActiveColor = Color(0xFF0284C7),
        headerBrush = Brush.horizontalGradient(listOf(Color(0xFF0F172A), Color(0xFF0369A1), Color(0xFF0F766E))),
        shadowElevation = 8.dp
    )
    BubbleDesign.NEUMORPHISM -> BubbleStructuralStyle(
        panelCornerDp = 20.dp,
        cardCornerDp = 14.dp,
        pillCornerDp = 10.dp,
        bgBrush = Brush.verticalGradient(listOf(Color(0xFFF1F5F9), Color(0xFFDCE4EE))),
        borderColor = Color(0xFF64748B),
        borderWidthDp = 1.8.dp,
        contentColor = Color(0xFF0F172A),
        subTextColor = Color(0xFF475569),
        boxBg = Color(0xFFE2E8F0),
        boxBorder = Color(0xFF94A3B8),
        tabActiveColor = Color(0xFF334155),
        headerBrush = Brush.horizontalGradient(listOf(Color(0xFFCBD5E1), Color(0xFF94A3B8), Color(0xFF64748B))),
        shadowElevation = 14.dp
    )
    BubbleDesign.NEON_CYBERPUNK -> BubbleStructuralStyle(
        panelCornerDp = 12.dp,
        cardCornerDp = 8.dp,
        pillCornerDp = 6.dp,
        bgBrush = Brush.verticalGradient(listOf(Color(0xFC070512), Color(0xFC040914))),
        borderColor = Color(0xFF00E5FF),
        borderWidthDp = 2.2.dp,
        contentColor = Color(0xFFF0FDFA),
        subTextColor = Color(0xFFF472B6),
        boxBg = Color(0xEE120A24),
        boxBorder = Color(0xFFEC4899),
        tabActiveColor = Color(0xFFDB2777),
        headerBrush = Brush.horizontalGradient(listOf(Color(0xFF1E0B36), Color(0xFF701A75), Color(0xFF0891B2))),
        shadowElevation = 12.dp
    )
    BubbleDesign.MATERIAL_YOU -> BubbleStructuralStyle(
        panelCornerDp = 28.dp,
        cardCornerDp = 20.dp,
        pillCornerDp = 999.dp,
        bgBrush = Brush.verticalGradient(listOf(Color(0xF51A2322), Color(0xF7111A19))),
        borderColor = Color(0xFF34D399),
        borderWidthDp = 1.4.dp,
        contentColor = Color(0xFFECFDF5),
        subTextColor = Color(0xFF6EE7B7),
        boxBg = Color(0xD91E332F),
        boxBorder = Color(0x6634D399),
        tabActiveColor = Color(0xFF059669),
        headerBrush = Brush.horizontalGradient(listOf(Color(0xFF064E3B), Color(0xFF047857), Color(0xFF1D4ED8))),
        shadowElevation = 6.dp
    )
}


private fun resolveBubbleDisplayStyle(
    design: BubbleDesign,
    nightDim: Boolean
): BubbleStructuralStyle {

    val base = resolveBubbleStructuralStyle(design)

    if (!nightDim) return base

    val colors = when (design) {

        BubbleDesign.GLASSMORPHISM -> listOf(
            Color(0xFF15283A),
            Color(0xFF08111D)
        )

        BubbleDesign.NEUMORPHISM -> listOf(
            Color(0xFF394552),
            Color(0xFF202933)
        )

        BubbleDesign.NEON_CYBERPUNK -> listOf(
            Color(0xFF321A43),
            Color(0xFF10091D)
        )

        BubbleDesign.MATERIAL_YOU -> listOf(
            Color(0xFF1D3931),
            Color(0xFF0C1C18)
        )
    }

    return base.copy(
        bgBrush = Brush.verticalGradient(colors),

        contentColor = Color(0xFFCBD5E1),

        subTextColor = Color(0xFF9CA3AF),

        boxBg = Color(0xFF18232E),

        boxBorder = base.borderColor.copy(
            alpha = 0.40f
        ),

        tabActiveColor = when (design) {

            BubbleDesign.GLASSMORPHISM ->
                Color(0xFF1E4970)

            BubbleDesign.NEUMORPHISM ->
                Color(0xFF475569)

            BubbleDesign.NEON_CYBERPUNK ->
                Color(0xFF58316B)

            BubbleDesign.MATERIAL_YOU ->
                Color(0xFF245548)
        },

        shadowElevation = 3.dp
    )
}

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

private fun extractArPercentFromText(vararg sources: String?): Int? {
    val regex = Regex("""(?:ar|aceptaci[oó]n|acceptance)[^\d]{0,16}(\d{1,3})\s*%""", RegexOption.IGNORE_CASE)
    for (src in sources) {
        val text = src.orEmpty()
        if (text.isBlank()) continue
        val m = regex.find(text)
        if (m != null) {
            val pct = m.groupValues[1].toIntOrNull()
            if (pct != null && pct in 0..100) return pct
        }
    }
    return null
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
    val presets = listOf(5, 10, 15, 20, 35, 50, COLLAPSE_NEVER, COLLAPSE_NO_EXPAND)
    val idx = presets.indexOf(current)
    return presets[(if (idx >= 0) idx + 1 else 0) % presets.size]
}

@Composable
fun BubbleThemeWrapper(
    theme: BubbleDesign,
    panelWidthDp: Int = 320,
    panelHeightDp: Int = 520,
    nightDim: Boolean = false,
    content: @Composable () -> Unit
) {

    val style = resolveBubbleDisplayStyle(
        theme,
        nightDim
    )
    Surface(
        color = Color.Transparent,
        contentColor = style.contentColor,
        shape = RoundedCornerShape(style.panelCornerDp),
        border = BorderStroke(style.borderWidthDp, style.borderColor),
        shadowElevation = style.shadowElevation,
        modifier = Modifier
            .width(
                panelWidthDp.coerceIn(
                    156, 380
                ).dp
            )
            .heightIn(
                max = panelHeightDp.coerceIn(
                    120, 520
                ).dp
            )
    ) {
        CompositionLocalProvider(LocalContentColor provides style.contentColor) {
            Box(
                modifier = Modifier
                    .background(style.bgBrush)
                    .padding(12.dp)
            ) { content() }
        }
    }
}

@Composable
private fun DynamicSumStatBox(
    label: String,
    amountText: String,
    countText: String?,
    baseColor: Color,
    textHighlightColor: Color,
    cardBg: Color,
    cornerDp: Dp,
    cardScale: Float,
    fontScale: Float,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = cardBg,
        shape = RoundedCornerShape(cornerDp),
        border = BorderStroke(
            1.dp,
            baseColor.copy(alpha = 0.45f)
        )
    ) {

        Column(
            modifier = Modifier.padding(
                scaledDp(7f, cardScale)
            ),
            verticalArrangement =
                Arrangement.spacedBy(3.dp)
        ) {

            Text(
                label,
                color = textHighlightColor,
                fontSize = scaledSp(
                    9f,
                    fontScale
                ),
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                amountText,
                color = textHighlightColor,
                fontSize = scaledSp(
                    14f,
                    fontScale
                ),
                fontWeight = FontWeight.Black,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            countText?.let {

                Text(
                    it,
                    color = textHighlightColor.copy(
                        alpha = 0.8f
                    ),
                    fontSize = scaledSp(
                        10f,
                        fontScale
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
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
            .setContentText("Acceso rápido • Reglas, lista negra y mensajes")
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
                var lastSoundedDecisionKey by remember { mutableStateOf("") }
                var expandedAutoCloseNonce by remember { mutableIntStateOf(0) }
                var undoBlacklistStoreName by remember { mutableStateOf<String?>(null) }
                var detectedDoorDashAr by remember { mutableStateOf<Int?>(null) }

                LaunchedEffect(
                    bubbleState.statusSummary,
                    bubbleState.verdict,
                    holderUi.lastDecisionReason
                ) {
                    val parsed = extractArPercentFromText(
                        bubbleState.statusSummary,
                        bubbleState.verdict,
                        holderUi.lastDecisionReason
                    )
                    if (parsed != null) {
                        detectedDoorDashAr = parsed
                        runCatching { DashPilotAdvancedStore.setCurrentArPercent(applicationContext, parsed) }
                    }
                }

                val effectiveArPercent = detectedDoorDashAr ?: holderUi.rolling100ArPercent

                val hasActiveOffer = bubbleState.hasOffer && bubbleState.payout > 0.0
                val effectiveVoiceOn = autoReadVoiceOn && !silentAll
                val activeCollapseSec = if (hasActiveOffer) collapseOfferSec else collapseIdleSec
                val noAutoExpandForOffer = collapseOfferSec == COLLAPSE_NO_EXPAND ||
                        !AppPrefs.isBubbleAutoExpandOnOfferEnabled(applicationContext)

                val bubbleCfgVer = AppPrefs.bubbleConfigVersion
                val designIdx = AppPrefs.bubbleThemeIndex

                val hudConfig = remember(bubbleCfgVer) {
                    AppPrefs.getBubbleHudConfig(
                        applicationContext
                    )
                }
                val showTime = remember(bubbleCfgVer) { AppPrefs.isBubbleShowTimeEnabled(applicationContext) }
                val showDpm = remember(bubbleCfgVer) { AppPrefs.isBubbleShowDpmEnabled(applicationContext) }
                val showMpm = remember(bubbleCfgVer) { AppPrefs.isBubbleShowMpmEnabled(applicationContext) }
                val showCustomer = remember(bubbleCfgVer) { AppPrefs.isBubbleShowCustomerEnabled(applicationContext) }
                val cmdQuickMsg = remember(bubbleCfgVer) { AppPrefs.isBubbleCmdQuickMsgEnabled(applicationContext) }
                val cmdAccept = remember(bubbleCfgVer) { AppPrefs.isBubbleCmdAcceptEnabled(applicationContext) }
                val cmdReject = remember(bubbleCfgVer) { AppPrefs.isBubbleCmdRejectEnabled(applicationContext) }
                val miniBarOn = remember(bubbleCfgVer) { AppPrefs.isBubbleMiniBarEnabled(applicationContext) }
                val closeBtnOn = remember(bubbleCfgVer) { AppPrefs.isBubbleCloseBtnEnabled(applicationContext) }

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

                LaunchedEffect(bubbleState.hasOffer, bubbleState.payout, bubbleState.merchant, collapseOfferSec, noAutoExpandForOffer) {
                    val offerKey = if (hasActiveOffer) {
                        "${bubbleState.payout}|${bubbleState.merchant}|${bubbleState.address}|${bubbleState.miles}|${bubbleState.minutes}"
                    } else {
                        ""
                    }
                    if (offerKey.isNotEmpty() && offerKey != lastAutoExpandedOfferKey) {
                        lastAutoExpandedOfferKey = offerKey
                        if (noAutoExpandForOffer) {
                            AppPrefs.setBubbleExpanded(false)
                            publishExclusionZone(false)
                        } else {
                            AppPrefs.setBubbleExpanded(true)
                            if (collapseOfferSec > 0) expandedAutoCloseNonce += 1
                        }
                    } else if (offerKey.isEmpty()) {
                        lastAutoExpandedOfferKey = ""
                    }
                }

                LaunchedEffect(collapseOfferSec, noAutoExpandForOffer) {
                    if (noAutoExpandForOffer && bubbleState.expanded) {
                        AppPrefs.setBubbleExpanded(false)
                        publishExclusionZone(false)
                    }
                }

                LaunchedEffect(bubbleState.expanded, expandedAutoCloseNonce, activeCollapseSec) {
                    publishExclusionZone(bubbleState.expanded)
                    if (bubbleState.expanded && expandedAutoCloseNonce > 0 && activeCollapseSec > 0) {
                        delay(activeCollapseSec * 1000L)
                        AppPrefs.setBubbleExpanded(false)
                    }
                }

                LaunchedEffect(passthrough) { forceOverlayRefresh(passthrough) }

                LaunchedEffect(pause5mRemainingSec) {
                    if (pause5mRemainingSec > 0) {
                        delay(1000L)
                        pause5mRemainingSec -= 1
                        if (pause5mRemainingSec == 0) {
                            AppPrefs.setBotPaused(applicationContext, false)
                            if (effectiveVoiceOn) DashPilotStateHolder.speak("Pausa de 5 minutos terminada, piloto activo")
                        }
                    }
                }

                LaunchedEffect(
                    bubbleState.verdict, bubbleState.payout, bubbleState.merchant,
                    holderUi.acceptedCount, holderUi.declinedCount,
                    effectiveVoiceOn, silentAll, acceptSoundEnabled, rejectSoundEnabled, acceptSoundStyle, rejectSoundStyle
                ) {
                    val isAcc = bubbleState.verdict.contains("ACEPTAD", true)
                    val isRej = bubbleState.verdict.contains("RECHAZAD", true)
                    if (!isAcc && !isRej) {
                        lastSoundedDecisionKey = ""
                        return@LaunchedEffect
                    }
                    val decisionKey = "${if (isAcc) "ACCEPT" else "REJECT"}|${bubbleState.payout}|${bubbleState.merchant}|${holderUi.acceptedCount}|${holderUi.declinedCount}"
                    if (decisionKey != lastSoundedDecisionKey) {
                        lastSoundedDecisionKey = decisionKey
                        if (!silentAll && !effectiveVoiceOn) {
                            if (isAcc && acceptSoundEnabled) playAutoclickDecisionSound(true, acceptSoundStyle)
                            else if (isRej && rejectSoundEnabled) playAutoclickDecisionSound(false, rejectSoundStyle)
                        }
                    }
                }

                val acceptedFromApp = remember(appHistory) { appHistory.filter { it.accepted } }
                val rejectedFromApp = remember(appHistory) { appHistory.filter { !it.accepted } }
                val acceptedFromHolder = remember(holderUi.decisionHistory) { holderUi.decisionHistory.filter { it.actionLabel == "ACEPTADA" } }
                val rejectedFromHolder = remember(holderUi.decisionHistory) { holderUi.decisionHistory.filter { it.actionLabel == "RECHAZADA" } }

                val acceptedTodayCount = maxOf(acceptedFromApp.size, acceptedFromHolder.size, holderUi.dailyAutoAcceptedCount, holderUi.acceptedCount)
                val acceptedTodaySum = maxOf(acceptedFromApp.sumOf { it.payout }, acceptedFromHolder.sumOf { it.payout ?: 0.0 }, holderUi.dailyAutoAcceptedEarnings)
                val rejectedTodayCount = maxOf(rejectedFromApp.size, rejectedFromHolder.size, holderUi.dailyDeclinedCount, holderUi.declinedCount)
                val rejectedTodaySum = maxOf(rejectedFromApp.sumOf { it.payout }, rejectedFromHolder.sumOf { it.payout ?: 0.0 }, holderUi.dailyDeclinedMissedPayout)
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
                    ar100Percent = effectiveArPercent,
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
                    hudConfig = hudConfig,
                    showCustomer = showCustomer,
                    cmdQuickMsg = cmdQuickMsg,
                    cmdAccept = cmdAccept,
                    cmdReject = cmdReject,
                    miniBarEnabled = miniBarOn,
                    closeBtnEnabled = closeBtnOn,
                    isDragging = isDraggingBubble,
                    nearDiscard = nearDiscardZone,
                    onDragStart = { isDraggingBubble = true; nearDiscardZone = false },
                    onDragMove = { dx, dy ->
                        moveBubbleBy(dx, dy)
                        val lpNow = bubbleLayoutParams
                        val screenH = resources.displayMetrics.heightPixels
                        val screenW = resources.displayMetrics.widthPixels
                        if (lpNow != null) {
                            nearDiscardZone = lpNow.y > (screenH * 0.72f).toInt() && abs((lpNow.x + 80) - (screenW / 2)) < 220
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
                    onToggleQuickControlsExpanded = { AppPrefs.setBubbleQuickControlsExpanded(applicationContext, it) },
                    onCycleCollapseSeconds = {
                        val nextVal = nextCollapsePreset(activeCollapseSec)
                        if (hasActiveOffer) {
                            AppPrefs.setBubbleCollapseOfferSec(applicationContext, nextVal)
                            AppPrefs.setBubbleAutoExpandOnOfferEnabled(applicationContext, nextVal != COLLAPSE_NO_EXPAND)
                        } else {
                            AppPrefs.setBubbleCollapseIdleSec(applicationContext, nextVal)
                        }
                        AppPrefs.notifyBubbleConfigChanged()
                        if (nextVal == COLLAPSE_NO_EXPAND) {
                            AppPrefs.setBubbleExpanded(false)
                            publishExclusionZone(false)
                        } else if (bubbleState.expanded && nextVal > 0) {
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
                        mainHandler.post { Toast.makeText(applicationContext, "Comando: Aceptar orden", Toast.LENGTH_SHORT).show() }
                    },
                    onManualRejectOffer = {
                        AppPrefs.queueManualBubbleAction("REJECT")
                        AppPrefs.requestImmediateScan()
                        mainHandler.post { Toast.makeText(applicationContext, "Comando: Rechazar orden", Toast.LENGTH_SHORT).show() }
                    },
                    onToggleRainNightMode = {
                        if (currentStoreCandidate.isNotBlank()) {
                            AppPrefs.setAutoRejectBlacklistedStoresEnabled(applicationContext, true)
                            AppPrefs.addBlacklistEntry(applicationContext, currentStoreCandidate)
                            AppPrefs.addBlacklistedStore(applicationContext, currentStoreCandidate, "Agregada desde panel de burbuja")
                            undoBlacklistStoreName = currentStoreCandidate
                        }
                    },
                    onUndoBlacklistStore = { storeToUndo ->
                        AppPrefs.removeBlacklistEntry(applicationContext, storeToUndo)
                        blacklistedStores.filter { it.storeName.equals(storeToUndo, ignoreCase = true) }
                            .forEach { AppPrefs.deleteBlacklistedStore(applicationContext, it.id) }
                        undoBlacklistStoreName = null
                    },
                    onToggleSilentAll = { nextSilent ->
                        AppPrefs.setBubbleSilentAll(applicationContext, nextSilent)
                        if (nextSilent) DashPilotStateHolder.stopSpeaking()
                        AppPrefs.notifyBubbleConfigChanged()
                    },
                    onToggleAutoReadVoice = { next ->
                        AppPrefs.setAutoReadVoiceEnabled(applicationContext, next)
                        if (next && silentAll) AppPrefs.setBubbleSilentAll(applicationContext, false)
                        if (!next) DashPilotStateHolder.stopSpeaking()
                    },
                    onCopyGateOrNote = {
                        val targetText = topGateCode ?: bubbleState.address.takeIf { it.isNotBlank() && it != "Sin dirección" } ?: ""
                        if (targetText.isNotBlank()) {
                            copyText(targetText)
                            mainHandler.post { Toast.makeText(applicationContext, "Copiado: $targetText", Toast.LENGTH_SHORT).show() }
                        }
                    },
                    onToggleAutoMessages = { next -> autoMsgOn = next; AppPrefs.setAutoMessagesMasterEnabled(applicationContext, next) },
                    onToggleDynamicVars = { AppPrefs.setDynamicVarsEnabled(applicationContext, it) },
                    onSendQuickMessage = { tpl ->
                        val resolved = AppPrefs.formatMessageForCurrentContext(applicationContext, tpl.body)
                        copyText(resolved)
                        AppPrefs.queueBubbleManualMessage(resolved)
                        mainHandler.post { Toast.makeText(applicationContext, "Mensaje copiado y listo para chat", Toast.LENGTH_SHORT).show() }
                    },
                    onToggleExpand = {
                        val nextExp = !bubbleState.expanded
                        AppPrefs.setBubbleExpanded(nextExp)
                        publishExclusionZone(nextExp)
                        if (nextExp && activeCollapseSec > 0) expandedAutoCloseNonce += 1
                    },
                    onMinimize = { AppPrefs.setBubbleExpanded(false); publishExclusionZone(false) },
                    onChangeRingColor = { AppPrefs.setTenMinRingColorHex(applicationContext, it) },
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
            view.addOnAttachStateChangeListener(

                object : android.view.View
                    .OnAttachStateChangeListener {

                    override fun onViewAttachedToWindow(
                        v: android.view.View
                    ) {

                        com.dashpilotauto.app.data
                            .DashPilotHealthRuntime
                            .setBubbleAttached(true)
                    }

                    override fun onViewDetachedFromWindow(
                        v: android.view.View
                    ) {

                        com.dashpilotauto.app.data
                            .DashPilotHealthRuntime
                            .setBubbleAttached(false)
                    }
                }
            )

            windowManager?.addView(view, params)

            if (view.isAttachedToWindow) {

                com.dashpilotauto.app.data
                    .DashPilotHealthRuntime
                    .setBubbleAttached(true)
            }

            publishExclusionZone(false)
        } catch (_: Exception) {
            AppPrefs.setBubbleEnabled(applicationContext, false)
            stopSelf()
        }
    }

    override fun onDestroy() {

        com.dashpilotauto.app.data
            .DashPilotHealthRuntime
            .setBubbleAttached(false)


        BubbleRuntimeDiagnostics.clear()

        BubbleExclusionZone.clear()
        bubbleAudioHandler.removeCallbacksAndMessages(null)
        runCatching { activeBubbleToneGenerator?.release() }
        activeBubbleToneGenerator = null
        mainHandler.removeCallbacksAndMessages(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
        try { bubbleView?.let { windowManager?.removeView(it) } } catch (_: Exception) {}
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
    hudConfig: BubbleHudConfig = BubbleHudConfig(),
    showCustomer: Boolean,
    cmdQuickMsg: Boolean,
    cmdAccept: Boolean = true,
    cmdReject: Boolean = true,
    miniBarEnabled: Boolean,
    closeBtnEnabled: Boolean,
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
    onToggleAutoReadVoice: (Boolean) -> Unit,
    onCopyGateOrNote: () -> Unit,
    onToggleAutoMessages: (Boolean) -> Unit,
    onToggleDynamicVars: (Boolean) -> Unit,
    onSendQuickMessage: (QuickMessageTemplate) -> Unit,
    onToggleExpand: () -> Unit,
    onMinimize: () -> Unit,
    onChangeRingColor: (Long) -> Unit,
    onDisableBubble: () -> Unit
) {
    var bubbleTab by remember { mutableIntStateOf(0) }
    val hasActiveOffer = state.hasOffer && state.payout > 0.0
    val isAcceptedDecision = state.verdict.contains("ACEPTAD", true)
    val isRejectedDecision = state.verdict.contains("RECHAZAD", true)

    val bubbleCtx = LocalContext.current

    val privacyMode = remember(
        AppPrefs.bubbleConfigVersion
    ) {
        AppPrefs.isBubblePrivacyModeEnabled(
            bubbleCtx
        )
    }
    // DASHPILOT_NIGHT_SYNC_PRO

    val nightConfigVersion = AppPrefs.bubbleConfigVersion

    val nightGuardEnabled = remember(nightConfigVersion) {
        DashPilotAdvancedStore.isNightGlareGuardEnabled(
            bubbleCtx
        )
    }

    var nightHoursNow by remember {
        mutableStateOf(
            DashPilotAdvancedStore.isNightHoursNow()
        )
    }

    LaunchedEffect(Unit) {
        while (true) {
            nightHoursNow =
                DashPilotAdvancedStore.isNightHoursNow()

            delay(60_000L)
        }
    }

    val isNightDim = nightGuardEnabled && nightHoursNow
    val neonGreen = if (isNightDim) Color(0xFF16A34A) else Color(0xFF22C55E)
    val neonRed = if (isNightDim) Color(0xFFDC2626) else Color(0xFFEF4444)

    val ttlSeconds by AppPrefs.offerTtlSecFlow
        .collectAsState()

    var displayNowMs by remember {
        mutableStateOf(System.currentTimeMillis())
    }

    LaunchedEffect(
        state.hasOffer,
        state.phase,
        state.capturedAtMs,
        ttlSeconds
    ) {

        displayNowMs = System.currentTimeMillis()

        while (
            BubbleDisplayFreshness.evaluate(
                state,
                displayNowMs,
                ttlSeconds
            ).stage == BubbleReadingStage.RECENT
        ) {
            delay(1000L)
            displayNowMs = System.currentTimeMillis()
        }
    }

    val freshness = BubbleDisplayFreshness.evaluate(
        state,
        displayNowMs,
        ttlSeconds
    )

    val telemetry = remember(
        state.hasOffer,
        state.payout,
        state.miles,
        state.minutes
    ) {
        BubbleOfferTelemetry.from(state)
    }

    val dpm =
        if (freshness.hideMetrics) 0.0
        else telemetry.dollarsPerMile ?: 0.0

    val mpm =
        if (freshness.hideMetrics) 0.0
        else telemetry.minutesPerMile ?: 0.0
    val arColor = when {
        ar100Percent >= arFloorPercent -> neonGreen
        ar100Percent >= (arFloorPercent - 5).coerceAtLeast(0) -> Color(0xFFF59E0B)
        else -> neonRed
    }

    val activeDesign = when (designIndex) {
        1 -> BubbleDesign.NEUMORPHISM
        2 -> BubbleDesign.NEON_CYBERPUNK
        3 -> BubbleDesign.MATERIAL_YOU
        else -> BubbleDesign.GLASSMORPHISM
    }
    val structStyle = resolveBubbleDisplayStyle(
        activeDesign,
        isNightDim
    )

    val isLightDesign =
        activeDesign == BubbleDesign.NEUMORPHISM &&
            !isNightDim

    val displayConfig = LocalConfiguration.current

    val panelLayout = remember(
        displayConfig.screenWidthDp,
        displayConfig.screenHeightDp,
        bubbleSizeDp,
        panelWidthDp,
        expandEffect
    ) {
        BubbleAdaptiveLayout.calculate(
            screenWidthDp =
                displayConfig.screenWidthDp,
            screenHeightDp =
                displayConfig.screenHeightDp,
            bubbleSizeDp = bubbleSizeDp,
            preferredPanelWidthDp = panelWidthDp,
            preferVertical =
                expandEffect ==
                    BubbleExpandEffect.EXPAND_DOWN
        )
    }

    LaunchedEffect(
        activeDesign,
        isNightDim,
        privacyMode,
        panelLayout
    ) {

        BubbleRuntimeDiagnostics.report(
            BubbleRuntimeInfo(
                design = activeDesign.name,
                nightMode = isNightDim,
                privacyMode = privacyMode,
                layout = panelLayout
            )
        )
    }

    val customerDisplay = activeCustomer.ifBlank { "Sin detectar" }
    val reasonText = if (freshness.hideMetrics) {
        "Se necesita una nueva lectura"
    } else {
        state.statusSummary.takeIf {
            it.isNotBlank() &&
                it != "Esperando lectura de pantalla..."
        } ?: BubbleEnhancements.decisionReason
    }

    val (ruleBadgeText, ruleBadgeTextColor, ruleBadgeBg) = remember(reasonText, state.verdict, rainNightModeActive, dpm, mpm, minDpmThreshold) {
        resolveTriggerRuleBadge(reasonText, state.verdict, rainNightModeActive, dpm, mpm, minDpmThreshold)
    }

    val verdictBarColor by animateColorAsState(
        targetValue = when {
            rainNightModeActive -> neonRed
            isAcceptedDecision -> neonGreen
            isRejectedDecision -> neonRed
            hasActiveOffer -> Color(0xFF38BDF8)
            else -> structStyle.borderColor
        },
        label = "verdictBarColor"
    )

    val dragModifier = Modifier.pointerInput(Unit) {
        detectDragGestures(
            onDragStart = { onDragStart() },
            onDragEnd = { onDragEnd() },
            onDragCancel = { onDragEnd() },
            onDrag = { change, dragAmount -> change.consume(); onDragMove(dragAmount.x, dragAmount.y) }
        )
    }

    // DASHPILOT_SMART_TIMER_PRO

    val timerSnapshot by AppPrefs
        .tenMinuteTimerFlow.collectAsState()

    var timerNowMs by remember {
        mutableStateOf(System.currentTimeMillis())
    }

    var alarmToken by remember {
        mutableStateOf(0L)
    }

    val latestVoiceEnabled by rememberUpdatedState(
        autoReadVoiceEnabled && !silentAll
    )

    LaunchedEffect(timerSnapshot) {

        timerNowMs = System.currentTimeMillis()

        if (
            timerSnapshot.stage !=
                TenMinuteTimerStage.RUNNING
        ) {
            return@LaunchedEffect
        }

        var previousSeconds =
            timerSnapshot.remainingSeconds(timerNowMs)

        // Al recuperar una cuenta ya vencida,
        // mostrar el estado sin repetir alarmas antiguas.

        if (previousSeconds <= 0) {

            AppPrefs.saveTenMinuteTimer(
                bubbleCtx,
                timerSnapshot.resolve(timerNowMs)
            )

            return@LaunchedEffect
        }

        while (previousSeconds > 0) {

            delay(1000L)

            timerNowMs = System.currentTimeMillis()

            val currentSeconds =
                timerSnapshot.remainingSeconds(
                    timerNowMs
                )

            if (currentSeconds <= 0) {

                alarmToken =
                    System.currentTimeMillis()

                AppPrefs.saveTenMinuteTimer(
                    bubbleCtx,
                    timerSnapshot.resolve(timerNowMs)
                )

                break
            }

            val crossedSixty =
                previousSeconds > 60 &&
                    currentSeconds <= 60

            val crossedFifteen =
                previousSeconds > 15 &&
                    currentSeconds <= 15

            if (
                latestVoiceEnabled &&
                (crossedSixty || crossedFifteen)
            ) {
                DashPilotStateHolder.speak(
                    "Quedan $currentSeconds segundos " +
                        "en el temporizador"
                )
            }

            previousSeconds = currentSeconds
        }
    }

    val tenMinSec =
        timerSnapshot.remainingSeconds(timerNowMs)

    val tenMinActive =
        timerSnapshot.stage ==
            TenMinuteTimerStage.RUNNING &&
            tenMinSec > 0

    val tenMinPaused =
        timerSnapshot.stage ==
            TenMinuteTimerStage.PAUSED

    val tenMinExpiredAlerting =
        timerSnapshot.stage ==
            TenMinuteTimerStage.FINISHED

    LaunchedEffect(
        alarmToken,
        tenMinAlarmEnabled,
        timerSnapshot.stage
    ) {

        if (alarmToken == 0L) {
            return@LaunchedEffect
        }

        if (!tenMinAlarmEnabled) {
            alarmToken = 0L
            return@LaunchedEffect
        }

        if (
            timerSnapshot.stage !=
                TenMinuteTimerStage.FINISHED
        ) {
            alarmToken = 0L
            return@LaunchedEffect
        }

        val repetitions =
            if (tenMinLoopForever) 3 else 1

        repeat(repetitions) { index ->

            playTenMinExpiredTone()

            if (index < repetitions - 1) {
                delay(
                    tenMinRepeatSec
                        .coerceIn(2, 15) * 1000L
                )
            }
        }

        alarmToken = 0L
    }

    val bubblePill: @Composable () -> Unit = {

        val currentDecisionTag = when {
            isAcceptedDecision -> "ACCEPT"
            isRejectedDecision -> "REJECT"
            else -> ""
        }
        var timedVerdictSymbol by remember { mutableStateOf<String?>(null) }
        var timedVerdictAccept by remember { mutableStateOf(false) }
        LaunchedEffect(currentDecisionTag) {
            if (currentDecisionTag == "ACCEPT") {
                timedVerdictSymbol = "✓"; timedVerdictAccept = true; delay(3000L); timedVerdictSymbol = null
            } else if (currentDecisionTag == "REJECT") {
                timedVerdictSymbol = "✕"; timedVerdictAccept = false; delay(3000L); timedVerdictSymbol = null
            }
        }

        val payoutStr = when {

            freshness.hideMetrics -> "—"

            else -> telemetry.payout?.let {
                "$" + String.format(Locale.US, "%.2f", it)
            } ?: if (state.hasOffer) "—" else "DP"
        }
        val metricsStr = when {

            freshness.stage == BubbleReadingStage.STALE ->
                "Antigua"

            freshness.hideMetrics ->
                "Revisar"

            state.hasOffer ->
                hudConfig.compactText(
                    telemetry = telemetry,
                    showTime = showTime
                )

            else -> "10m"
        }

        UnTimeCircleTenMinBubble(
            payoutText = payoutStr,
            metricsText = metricsStr,
            design = activeDesign,
            nightDim = isNightDim,
            hasActiveOffer =
                hasActiveOffer && !freshness.hideMetrics,

            verdictSymbol =
                if (freshness.hideMetrics) null
                else timedVerdictSymbol,
            verdictIsAccept = timedVerdictAccept,
            tenMinActive = tenMinActive,
            tenMinPaused = tenMinPaused,
            tenMinRemainingSec = tenMinSec,
            tenMinExpiredAlerting = tenMinExpiredAlerting,
            ringColorHex = ringColorHex,
            bubbleSizeDp = bubbleSizeDp.coerceIn(48, 92),
            miniBarEnabled = miniBarEnabled,
            showCloseBadge = closeBtnEnabled && !state.expanded,
            onToggleExpand = onToggleExpand,
            onToggleTenMin = {

                alarmToken = 0L

                AppPrefs.toggleTenMinuteTimer(
                    bubbleCtx
                )
            },

            onResetTenMin = {

                alarmToken = 0L

                AppPrefs.resetTenMinuteTimer(
                    bubbleCtx
                )
            },

            onCloseBubble = {
                alarmToken = 0L
                onDisableBubble()
            },
            modifier = dragModifier
        )
    }

    val expandedPanel: @Composable () -> Unit = {
        val effectiveExpandEffect =
            if (panelLayout.vertical) {
                BubbleExpandEffect.EXPAND_DOWN
            } else {
                expandEffect
            }

        val enterAnim = when (effectiveExpandEffect) {
            BubbleExpandEffect.RIGHT_BANNER -> expandHorizontally(expandFrom = Alignment.Start) + fadeIn()
            BubbleExpandEffect.EXPAND_DOWN -> expandVertically(expandFrom = Alignment.Top) + fadeIn()
            BubbleExpandEffect.COMPACT_PANEL -> fadeIn()
        }
        val exitAnim = when (effectiveExpandEffect) {
            BubbleExpandEffect.RIGHT_BANNER -> shrinkHorizontally(shrinkTowards = Alignment.Start) + fadeOut()
            BubbleExpandEffect.EXPAND_DOWN -> shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut()
            BubbleExpandEffect.COMPACT_PANEL -> fadeOut()
        }

        AnimatedVisibility(visible = state.expanded, enter = enterAnim, exit = exitAnim) {
            BubbleThemeWrapper(
                theme = activeDesign,
                panelWidthDp = panelLayout.panelWidthDp,
                panelHeightDp = panelLayout.panelHeightDp,
                nightDim = isNightDim
            ) {
                val panelRingColor = Color(ringColorHex)
                val ringPalette = listOf(0xFFFBBF24L, 0xFF00E5FFL, 0xFF22C55EL, 0xFFF43F5EL, 0xFFA855F7L)
                val reasonGlowPulse = 0.85f

                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(scaledDp(8f, cardScale))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                color = structStyle.boxBg,
                                border = BorderStroke(1.dp, structStyle.borderColor),
                                shape = CircleShape,
                                modifier = Modifier.size(scaledDp(28f, buttonScale)).clickable { onMinimize() }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("−", fontSize = scaledSp(15f, fontScale), fontWeight = FontWeight.Black)
                                }
                            }
                            if (closeBtnEnabled) {
                                Surface(
                                    color = Color(0xFF7F1D1D),
                                    border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                                    shape = CircleShape,
                                    modifier = Modifier.size(scaledDp(28f, buttonScale)).clickable { onDisableBubble() }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text("✕", color = Color(0xFFFCA5A5), fontSize = scaledSp(13f, fontScale), fontWeight = FontWeight.Black)
                                    }
                                }
                            }
                        }
                    }

                    BubbleProOfferCard(
                        state = state,
                        design = activeDesign,
                        freshness = freshness,
                        privacyMode = privacyMode,
                        nightDim = isNightDim,
                        showTime = showTime,
                        showDpm = showDpm,
                        showMpm = showMpm,
                        hudConfig = hudConfig,
                        showDetails =
                            bubbleTab == 0 || !cmdQuickMsg,
                        profileName = activeProfileName,
                        cardScale = cardScale,
                        fontScale = fontScale
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(scaledDp(6f, cardScale)),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        DynamicSumStatBox(
                            label = "ACEPTADAS",
                            amountText = "$" + String.format(Locale.US, "%.2f", acceptedSum),
                            countText = "$acceptedCount órd.",
                            baseColor = neonGreen,
                            textHighlightColor = if (isLightDesign) Color(0xFF14532D) else Color(0xFF86EFAC),
                            cardBg = structStyle.boxBg,
                            cornerDp = structStyle.cardCornerDp,
                            cardScale = cardScale,
                            fontScale = fontScale,
                            modifier = Modifier.weight(1f)
                        )
                        DynamicSumStatBox(
                            label = "RECHAZADAS",
                            amountText = "$" + String.format(Locale.US, "%.2f", rejectedSum),
                            countText = "$rejectedCount órd.",
                            baseColor = neonRed,
                            textHighlightColor = if (isLightDesign) Color(0xFF7F1D1D) else Color(0xFFFCA5A5),
                            cardBg = structStyle.boxBg,
                            cornerDp = structStyle.cardCornerDp,
                            cardScale = cardScale,
                            fontScale = fontScale,
                            modifier = Modifier.weight(1f)
                        )
                        DynamicSumStatBox(
                            label = "AR100",
                            amountText = "$ar100Percent%",
                            countText = null,
                            baseColor = arColor,
                            textHighlightColor = arColor,
                            cardBg = structStyle.boxBg,
                            cornerDp = structStyle.cardCornerDp,
                            cardScale = cardScale,
                            fontScale = fontScale,
                            modifier = Modifier.weight(0.95f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(structStyle.pillCornerDp)).background(structStyle.boxBg).padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Surface(
                            color = if (bubbleTab == 0) structStyle.tabActiveColor else Color.Transparent,
                            shape = RoundedCornerShape(structStyle.pillCornerDp),
                            modifier = Modifier.weight(1f).clickable { bubbleTab = 0 }
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = scaledDp(6f, buttonScale))) {
                                Text("Oferta", color = if (bubbleTab == 0) Color.White else LocalContentColor.current, fontSize = scaledSp(12f, fontScale), fontWeight = FontWeight.Bold)
                            }
                        }
                        if (cmdQuickMsg) {
                            Surface(
                                color = if (bubbleTab == 1) structStyle.tabActiveColor else Color.Transparent,
                                shape = RoundedCornerShape(structStyle.pillCornerDp),
                                modifier = Modifier.weight(1f).clickable { bubbleTab = 1 }
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = scaledDp(6f, buttonScale))) {
                                    Text("Mensajes", color = if (bubbleTab == 1) Color.White else LocalContentColor.current, fontSize = scaledSp(12f, fontScale), fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    if (bubbleTab == 1 && cmdQuickMsg) {
                        BubbleMessagesTabPanel(
                            isLightSurface = isLightDesign,
                            privacyMode = privacyMode,
                            templates = templates,
                            autoMsgOn = autoMessagesEnabled,
                            dynVarsOn = dynamicVarsEnabled,
                            ringColorHex = ringColorHex,
                            buttonScale = buttonScale,
                            cardScale = cardScale,
                            fontScale = fontScale,
                            onToggleAutoMsg = onToggleAutoMessages,
                            onToggleDynVars = onToggleDynamicVars,
                            onSendQuickTemplate = onSendQuickMessage
                        )
                    } else {
                        com.dashpilotauto.app.ui
                            .RouteIntelligenceHudCard(
                                isLightSurface = isLightDesign,
                                accentColor = Color(ringColorHex),
                                payout = state.payout,
                                miles = state.miles,
                                minutes = state.minutes,
                                hasOffer = state.hasOffer,
                                capturedAtMs = state.capturedAtMs,
                                fontScale = fontScale
                            )

                        val neonFrameColor = verdictBarColor.copy(alpha = (0.45f + reasonGlowPulse * 0.55f).coerceIn(0.45f, 1f))
                        val autoStatusLabel = if (pause5mRemainingSec > 0) {
                            "PAUSA ${pause5mRemainingSec / 60}:${String.format(Locale.US, "%02d", pause5mRemainingSec % 60)}"
                        } else if (autoclickActive) "AUTO ON" else "AUTO OFF"

                        Surface(
                            color = structStyle.boxBg,
                            shape = RoundedCornerShape(structStyle.cardCornerDp),
                            border = BorderStroke(1.6.dp, neonFrameColor),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(scaledDp(10f, cardScale)),
                                verticalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        color = ruleBadgeBg,
                                        shape = RoundedCornerShape(7.dp),
                                        border = BorderStroke(1.2.dp, ruleBadgeTextColor.copy(alpha = reasonGlowPulse))
                                    ) {
                                        Text(
                                            text = ruleBadgeText,
                                            color = ruleBadgeTextColor,
                                            style = TextStyle(
                                                fontSize = scaledSp(10f, fontScale),
                                                fontWeight = FontWeight.Black,
                                                shadow = Shadow(ruleBadgeTextColor.copy(alpha = 0.7f), Offset.Zero, 8f)
                                            ),
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }

                                    Surface(
                                        color = if (autoclickActive) Color(0x3316A34A) else Color(0x33DC2626),
                                        shape = RoundedCornerShape(7.dp),
                                        border = BorderStroke(1.2.dp, if (autoclickActive) neonGreen else neonRed)
                                    ) {
                                        Text(
                                            text = autoStatusLabel,
                                            color = if (autoclickActive) Color(0xFF86EFAC) else Color(0xFFFCA5A5),
                                            style = TextStyle(
                                                fontSize = scaledSp(10.5f, fontScale),
                                                fontWeight = FontWeight.Black,
                                                shadow = Shadow(if (autoclickActive) neonGreen else neonRed, Offset.Zero, 8f)
                                            ),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }

                                if (
                                    !privacyMode &&
                                    !freshness.hideMetrics &&
                                    state.hasOffer &&
                                    showCustomer
                                ) {
                                    Surface(
                                        color = Color(0x2200E5FF),
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, Color(0x8800E5FF)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            if (showCustomer) {
                                                Text(
                                                    text = "Cliente: $customerDisplay",
                                                    color = Color(0xFF7DD3FC),
                                                    fontSize = scaledSp(11f, fontScale),
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            if (state.address.isNotBlank()) {
                                                Text(
                                                    text = state.address,
                                                    color = Color(0xFFE0F2FE),
                                                    fontSize = scaledSp(11f, fontScale),
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }

                                Surface(
                                    color = neonFrameColor.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.2.dp, neonFrameColor),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = if (privacyMode) {
                                            "Detalle oculto por privacidad"
                                        } else {
                                            "Motivo: $reasonText"
                                        },
                                        color = LocalContentColor.current,
                                        style = TextStyle(
                                            fontSize = scaledSp(11f, fontScale),
                                            fontWeight = FontWeight.Bold,
                                            shadow = Shadow(neonFrameColor.copy(alpha = 0.55f), Offset.Zero, 6f)
                                        ),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        if (undoBlacklistStoreName != null) {
                            Surface(color = Color(0xFF450A0A), border = BorderStroke(1.dp, neonRed), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        if (privacyMode)
                                            "Comercio bloqueado"
                                        else
                                            "Bloqueada: $undoBlacklistStoreName", color = Color(0xFFFCA5A5), fontSize = scaledSp(10.5f, fontScale), fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 6.dp))
                                    Text("DESHACER", color = Color(0xFFFDE047), fontSize = scaledSp(10.5f, fontScale), fontWeight = FontWeight.Black, modifier = Modifier.clickable { onUndoBlacklistStore(undoBlacklistStoreName) })
                                }
                            }
                        }

                        Surface(color = structStyle.boxBg, border = BorderStroke(1.dp, structStyle.boxBorder), shape = RoundedCornerShape(structStyle.pillCornerDp), modifier = Modifier.fillMaxWidth().clickable { onToggleQuickControlsExpanded(!quickControlsExpanded) }) {
                            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = scaledDp(10f, cardScale), vertical = scaledDp(6f, buttonScale)), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("4 Controles (Tiempo · AutoVoz · Pausar · Lista Negra)", color = LocalContentColor.current, fontSize = scaledSp(10.5f, fontScale), fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 6.dp))
                                Text(if (quickControlsExpanded) "Ocultar ▲" else "Mostrar ▼", color = structStyle.subTextColor, fontSize = scaledSp(10.5f, fontScale), fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
                            }
                        }

                        AnimatedVisibility(visible = quickControlsExpanded, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                            Column(verticalArrangement = Arrangement.spacedBy(scaledDp(6f, cardScale))) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    val collapseStateLabel = when (autoCollapseSeconds) {
                                        COLLAPSE_NO_EXPAND -> "No expandir"
                                        COLLAPSE_NEVER -> "Nunca"
                                        else -> "${autoCollapseSeconds}s"
                                    }
                                    val collapseLabel = "Ocultar ($collapseContextLabel): $collapseStateLabel ↻"
                                    Surface(color = structStyle.tabActiveColor, border = BorderStroke(1.dp, structStyle.borderColor), shape = RoundedCornerShape(structStyle.pillCornerDp), modifier = Modifier.weight(1f).clickable { onCycleCollapseSeconds() }) {
                                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = scaledDp(8f, buttonScale), horizontal = scaledDp(8f, buttonScale))) {
                                            Text(collapseLabel, color = Color.White, fontSize = scaledSp(10.5f, fontScale), fontWeight = FontWeight.ExtraBold, maxLines = 1)
                                        }
                                    }
                                    Surface(
                                        color = if (autoReadVoiceEnabled) Color(0x2622C55E) else structStyle.boxBg,
                                        border = BorderStroke(1.dp, if (autoReadVoiceEnabled) neonGreen else structStyle.boxBorder),
                                        shape = RoundedCornerShape(structStyle.pillCornerDp),
                                        modifier = Modifier.clickable { onToggleAutoReadVoice(!autoReadVoiceEnabled) }
                                    ) {
                                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = scaledDp(10f, buttonScale), vertical = scaledDp(8f, buttonScale))) {
                                            Text(if (autoReadVoiceEnabled) "AutoVoz: ON" else "AutoVoz: OFF", color = if (autoReadVoiceEnabled) neonGreen else structStyle.subTextColor, fontSize = scaledSp(10.5f, fontScale), fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Surface(color = if (autoclickActive) Color(0xFF14532D) else Color(0xFF450A0A), shape = RoundedCornerShape(structStyle.pillCornerDp), modifier = Modifier.weight(1f).clickable { onToggleAutoclick(!autoclickActive) }) {
                                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = scaledDp(8f, buttonScale))) {
                                            Text(if (autoclickActive) "Pausar" else "Activar", color = Color.White, fontSize = scaledSp(10.5f, fontScale), fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    Surface(
                                        color = if (rainNightModeActive) Color(0xFF7F1D1D) else structStyle.boxBg,
                                        border = BorderStroke(1.dp, if (rainNightModeActive) neonRed else structStyle.boxBorder),
                                        shape = RoundedCornerShape(structStyle.pillCornerDp),
                                        modifier = Modifier.weight(1f).clickable { onToggleRainNightMode() }
                                    ) {
                                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = scaledDp(8f, buttonScale), horizontal = scaledDp(4f, buttonScale))) {
                                            Text(if (rainNightModeActive) "Lista Negra ✓" else "Lista Negra", color = if (rainNightModeActive) Color(0xFFFCA5A5) else LocalContentColor.current, fontSize = scaledSp(10.5f, fontScale), fontWeight = FontWeight.Bold, maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }

                        Surface(
                            color = if (silentAll) Color(0xFF450A0A) else structStyle.boxBg,
                            border = BorderStroke(1.dp, if (silentAll) neonRed else structStyle.boxBorder),
                            shape = RoundedCornerShape(structStyle.pillCornerDp),
                            modifier = Modifier.fillMaxWidth().clickable { onToggleSilentAll(!silentAll) }
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = scaledDp(7f, buttonScale))) {
                                Text(
                                    text = if (silentAll) "Silencio Total: ON (Toca para restaurar)" else "Silencio Total: OFF",
                                    color = if (silentAll) Color(0xFFFCA5A5) else structStyle.subTextColor,
                                    fontSize = scaledSp(10.5f, fontScale),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        if (hasActiveOffer || !compactIdleMode) {
                            Surface(color = structStyle.boxBg, shape = RoundedCornerShape(structStyle.cardCornerDp), modifier = Modifier.fillMaxWidth().border(1.dp, structStyle.boxBorder, RoundedCornerShape(structStyle.cardCornerDp))) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = scaledDp(10f, cardScale), vertical = scaledDp(7f, cardScale)),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Anillo 10m", color = panelRingColor, fontSize = scaledSp(11f, fontScale), fontWeight = FontWeight.Bold)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        ringPalette.forEach { hexItem ->
                                            val activeSw = ringColorHex == hexItem
                                            Box(
                                                modifier = Modifier
                                                    .size(scaledDp(if (activeSw) 20f else 16f, buttonScale))
                                                    .clip(CircleShape)
                                                    .background(Color(hexItem))
                                                    .border(if (activeSw) 2.dp else 1.dp, if (activeSw) LocalContentColor.current else Color(0x66888888), CircleShape)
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

    Column(horizontalAlignment = Alignment.Start, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (panelLayout.vertical) {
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
    privacyMode: Boolean = false,
    templates: List<QuickMessageTemplate>,
    autoMsgOn: Boolean,
    dynVarsOn: Boolean,
    ringColorHex: Long = 0xFF38BDF8L,
    buttonScale: Float = 1.0f,
    cardScale: Float = 1.0f,
    fontScale: Float = 1.0f,
    onToggleAutoMsg: (Boolean) -> Unit,
    onToggleDynVars: (Boolean) -> Unit,
    onSendQuickTemplate: (QuickMessageTemplate) -> Unit
) {
    val textColor = if (isLightSurface) Color(0xFF0F172A) else Color.White
    val cardBg = if (isLightSurface) Color(0xFFCBD5E1) else Color(0x440F172A)
    val accentColor = Color(ringColorHex)

    Column(verticalArrangement = Arrangement.spacedBy(scaledDp(8f, cardScale)), modifier = Modifier.fillMaxWidth()) {

        com.dashpilotauto.app.ui
            .SmartChatBubbleStatusCard(
                isLightSurface = isLightSurface,
                accentColor = accentColor,
                fontScale = fontScale
            )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Surface(
                onClick = { onToggleAutoMsg(!autoMsgOn) },
                shape = RoundedCornerShape(10.dp),
                color = if (autoMsgOn) Color(0x3322C55E) else Color(0x22EF4444),
                border = BorderStroke(1.dp, if (autoMsgOn) Color(0xFF22C55E) else Color(0xFFEF4444)),
                modifier = Modifier.weight(1f)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = scaledDp(6f, buttonScale), horizontal = scaledDp(4f, buttonScale))) {
                    Text(if (autoMsgOn) "Reglas: ON" else "Reglas: OFF", color = if (autoMsgOn) Color(0xFF15803D) else Color(0xFFEF4444), fontSize = scaledSp(11f, fontScale), fontWeight = FontWeight.Bold)
                }
            }
            Surface(
                onClick = { onToggleDynVars(!dynVarsOn) },
                shape = RoundedCornerShape(10.dp),
                color = if (dynVarsOn) accentColor.copy(alpha = 0.22f) else Color(0x2264748B),
                border = BorderStroke(1.dp, if (dynVarsOn) accentColor else Color(0xFF64748B)),
                modifier = Modifier.weight(1f)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = scaledDp(6f, buttonScale), horizontal = scaledDp(4f, buttonScale))) {
                    Text(if (dynVarsOn) "Vars: ON" else "Vars: OFF", color = if (dynVarsOn) accentColor else textColor, fontSize = scaledSp(11f, fontScale), fontWeight = FontWeight.Bold)
                }
            }
        }

        if (privacyMode) {

            Text(
                "Plantillas ocultas por privacidad. " +
                    "Desactiva este modo para consultarlas.",
                color = textColor,
                fontSize = scaledSp(
                    12f,
                    fontScale
                )
            )

        } else if (templates.isEmpty()) {
            Text("Sin plantillas guardadas", color = textColor.copy(alpha = 0.75f), fontSize = scaledSp(12f, fontScale))
        } else {
            templates.filter { it.enabled }.take(4).forEach { tpl ->
                Surface(
                    onClick = { onSendQuickTemplate(tpl) },
                    shape = RoundedCornerShape(10.dp),
                    color = cardBg,
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = scaledDp(10f, cardScale), vertical = scaledDp(7f, cardScale))) {
                        Text(tpl.title.ifBlank { "Mensaje rápido" }, color = if (isLightSurface) Color(0xFF0369A1) else accentColor, fontWeight = FontWeight.Bold, fontSize = scaledSp(12f, fontScale), maxLines = 1)
                        Text(tpl.body, color = textColor.copy(alpha = 0.88f), fontSize = scaledSp(11f, fontScale), maxLines = 1)
                    }
                }
            }
        }
    }
}

// DASHPILOT_EXPANDED_PANEL_PRO

@Composable
fun BubbleProOfferCard(
    state: BubbleLiveOfferState,
    design: BubbleDesign,
    nightDim: Boolean = false,
    showTime: Boolean = true,
    showDpm: Boolean = true,
    showMpm: Boolean = true,
    showDetails: Boolean = true,
    profileName: String = "",
    cardScale: Float = 1f,
    fontScale: Float = 1f,
    hudConfig: BubbleHudConfig = BubbleHudConfig(),
    freshness: BubbleDisplayFreshness? = null,
    privacyMode: Boolean = false
) {

    val telemetry = remember(
        state.hasOffer,
        state.payout,
        state.miles,
        state.minutes
    ) {
        BubbleOfferTelemetry.from(state)
    }

    val style = resolveBubbleStructuralStyle(design)

    val textPrimary =
        if (nightDim) Color(0xFFCBD5E1)
        else style.contentColor

    val textSecondary =
        if (nightDim) Color(0xFF94A3B8)
        else style.subTextColor

    val surfaceColor =
        if (nightDim) Color(0xFF18232E)
        else style.boxBg

    val cellColor =
        if (nightDim) Color(0xFF202E3A)
        else style.tabActiveColor.copy(alpha = 0.14f)

    val borderColor = style.borderColor.copy(
        alpha = if (nightDim) 0.45f else 0.8f
    )

    fun money(value: Double?): String {
        return value?.let {
            "$" + String.format(Locale.US, "%.2f", it)
        } ?: "Sin dato"
    }

    fun number(value: Double?): String {
        return value?.let {
            String.format(Locale.US, "%.1f", it)
        } ?: "Sin dato"
    }

    val merchant = state.merchant.takeIf {
        state.hasOffer &&
            it.isNotBlank() &&
            it != "Sin oferta activa"
    } ?: "Comercio sin identificar"

    val economics = remember(
        telemetry,
        hudConfig.costPerMile
    ) {
        hudConfig.economics(telemetry)
    }

    val metrics = buildList<Pair<String, String>> {

        if (hudConfig.showDistance) {
            add(
                "DISTANCIA" to (
                    telemetry.miles?.let {
                        number(it) + " mi"
                    } ?: "Sin dato"
                )
            )
        }

        if (showTime) {
            add(
                "TIEMPO" to (
                    telemetry.minutes?.let {
                        "$it min"
                    } ?: "Sin dato"
                )
            )
        }

        if (showDpm) {
            add(
                "$/MILLA" to money(
                    telemetry.dollarsPerMile
                )
            )
        }

        if (hudConfig.showHourly) {
            add(
                "$/HORA BRUTO" to money(
                    telemetry.dollarsPerHour
                )
            )
        }

        if (showMpm) {
            add(
                "MIN/MI" to number(
                    telemetry.minutesPerMile
                )
            )
        }

        if (hudConfig.showOperatingCost) {
            add(
                "COSTO EST." to money(
                    economics.estimatedOperatingCost
                )
            )
        }

        if (hudConfig.showEstimatedNet) {
            add(
                "NETO EST." to money(
                    economics.estimatedNet
                )
            )
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = surfaceColor,
        contentColor = textPrimary,
        shape = RoundedCornerShape(style.cardCornerDp),
        border = BorderStroke(1.dp, borderColor)
    ) {

        Column(
            modifier = Modifier.padding(
                scaledDp(12f, cardScale)
            ),
            verticalArrangement =
                Arrangement.spacedBy(
                    scaledDp(8f, cardScale)
                )
        ) {

            if (freshness?.hideMetrics == true) {

                Text(
                    text = freshness.stage.label,
                    color = textPrimary,
                    fontWeight = FontWeight.Black,
                    fontSize = scaledSp(
                        17f,
                        fontScale
                    )
                )

                Text(
                    text = "Los datos necesitan una nueva lectura.",
                    color = textSecondary,
                    fontSize = scaledSp(
                        12f,
                        fontScale
                    )
                )

                freshness.ageSeconds?.let { age ->
                    Text(
                        text = "Capturada hace $age segundos",
                        color = textSecondary,
                        fontSize = scaledSp(
                            10f,
                            fontScale
                        )
                    )
                }

            } else if (!state.hasOffer) {

                Text(
                    text = "SIN OFERTA ACTIVA",
                    color = textPrimary,
                    fontSize = scaledSp(15f, fontScale),
                    fontWeight = FontWeight.Black
                )

                Text(
                    text = if (profileName.isNotBlank()) {
                        "Perfil: $profileName"
                    } else {
                        "Esperando datos de una oferta"
                    },
                    color = textSecondary,
                    fontSize = scaledSp(11f, fontScale)
                )

            } else {

                Text(
                    text = freshness?.stage?.label
                        ?: "OFERTA CAPTURADA",
                    color = textSecondary,
                    fontSize = scaledSp(10f, fontScale),
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = money(telemetry.payout),
                    color = textPrimary,
                    style = TextStyle(
                        fontSize = scaledSp(
                            30f,
                            fontScale
                        ),
                        fontWeight = FontWeight.Black,
                        fontFeatureSettings = "tnum"
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = if (privacyMode) {
                        "Comercio oculto"
                    } else {
                        merchant
                    },
                    color = textPrimary,
                    fontSize = scaledSp(14f, fontScale),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (showDetails) {

                    HorizontalDivider(
                        color = borderColor.copy(
                            alpha = 0.40f
                        )
                    )

                    metrics.chunked(2).forEach { cells ->

                        Row(
                            modifier =
                                Modifier.fillMaxWidth(),
                            horizontalArrangement =
                                Arrangement.spacedBy(6.dp)
                        ) {

                            cells.forEach { metric ->

                                Surface(
                                    modifier =
                                        Modifier.weight(1f),
                                    color = cellColor,
                                    shape =
                                        RoundedCornerShape(10.dp)
                                ) {

                                    Column(
                                        modifier =
                                            Modifier.padding(8.dp),
                                        verticalArrangement =
                                            Arrangement.spacedBy(
                                                3.dp
                                            )
                                    ) {

                                        Text(
                                            text = metric.first,
                                            color = textSecondary,
                                            fontSize =
                                                scaledSp(
                                                    9f,
                                                    fontScale
                                                ),
                                            fontWeight =
                                                FontWeight.Bold,
                                            maxLines = 1,
                                            overflow =
                                                TextOverflow.Ellipsis
                                        )

                                        Text(
                                            text = metric.second,
                                            color = textPrimary,
                                            style = TextStyle(
                                                fontSize =
                                                    scaledSp(
                                                        15f,
                                                        fontScale
                                                    ),
                                                fontWeight =
                                                    FontWeight.ExtraBold,
                                                fontFeatureSettings =
                                                    "tnum"
                                            ),
                                            maxLines = 1,
                                            overflow =
                                                TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            if (cells.size == 1) {
                                Spacer(
                                    modifier =
                                        Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    if (
                        hudConfig.showOperatingCost ||
                        hudConfig.showEstimatedNet
                    ) {
                        Text(
                            text = hudConfig.costPerMile?.let {
                                "Costo configurado: " +
                                    money(it) + "/mi"
                            } ?: "Configura tu costo por milla",
                            color = textSecondary,
                            fontSize = scaledSp(
                                10f,
                                fontScale
                            )
                        )
                    }

                    Text(
                        text = "Datos disponibles: " +
                            "${telemetry.availableFields}/3" +
                            " - Sin verificar",
                        color = textSecondary,
                        fontSize = scaledSp(
                            10f,
                            fontScale
                        )
                    )
                }
            }
        }
    }
}


// DASHPILOT_BUBBLE_VISUAL_PRO
@OptIn(ExperimentalFoundationApi::class)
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
    modifier: Modifier = Modifier,
    design: BubbleDesign = BubbleDesign.GLASSMORPHISM,
    nightDim: Boolean = false,
    tenMinPaused: Boolean = false,
    onResetTenMin: (() -> Unit)? = null
) {

    val safeSize = bubbleSizeDp.coerceIn(48, 92)

    val palette = resolveBubbleStructuralStyle(design)

    val ringColor = Color(ringColorHex)

    val isLight = design == BubbleDesign.NEUMORPHISM &&
        !nightDim

    val progress =
        if (tenMinActive || tenMinPaused) {
            (tenMinRemainingSec.toFloat() / 600f)
                .coerceIn(0f, 1f)
        } else {
            0f
        }

    val activeBorder = when {
        verdictSymbol != null && verdictIsAccept ->
            Color(0xFF22C55E)

        verdictSymbol != null && !verdictIsAccept ->
            Color(0xFFEF4444)

        tenMinExpiredAlerting ->
            Color(0xFFF87171)

        tenMinPaused ->
            Color(0xFFF59E0B)

        tenMinActive ->
            ringColor

        else ->
            palette.borderColor
    }

    val priceColor = when {
        nightDim ->
            Color(0xFFB6C9D2)

        isLight && hasActiveOffer ->
            Color(0xFF166534)

        isLight ->
            Color(0xFF1E293B)

        hasActiveOffer ->
            Color(0xFF86EFAC)

        else ->
            palette.contentColor
    }

    val metricColor = when {
        nightDim ->
            Color(0xFF9CA3AF)

        else ->
            palette.subTextColor
    }

    val backgroundBrush = if (nightDim) {

        val nightColors = when (design) {

            BubbleDesign.GLASSMORPHISM -> listOf(
                Color(0xFF15283A),
                Color(0xFF08111D)
            )

            BubbleDesign.NEUMORPHISM -> listOf(
                Color(0xFF394552),
                Color(0xFF202933)
            )

            BubbleDesign.NEON_CYBERPUNK -> listOf(
                Color(0xFF321A43),
                Color(0xFF10091D)
            )

            BubbleDesign.MATERIAL_YOU -> listOf(
                Color(0xFF1D3931),
                Color(0xFF0C1C18)
            )
        }

        Brush.verticalGradient(nightColors)

    } else {
        palette.bgBrush
    }

    val priceSize = when {
        payoutText.length >= 8 ->
            (safeSize * 0.17f).coerceIn(9f, 15f)

        payoutText.length >= 6 ->
            (safeSize * 0.22f).coerceIn(11f, 20f)

        else ->
            (safeSize * 0.26f).coerceIn(12f, 23f)
    }

    val metricSize =
        (safeSize * 0.135f).coerceIn(8f, 12f)

    val displayMetrics = if (safeSize <= 60) {
        metricsText.replace("·", "\n")
    } else {
        metricsText
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
        modifier = modifier
    ) {

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size((safeSize + 16).dp)
                .clickable { onToggleExpand() }
        ) {

            if (miniBarEnabled) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(4.dp)
                ) {
                    drawCircle(
                        color = ringColor.copy(
                            alpha = if (nightDim) 0.18f else 0.28f
                        ),
                        style = Stroke(
                            width = 2.dp.toPx()
                        )
                    )

                    if (tenMinActive || tenMinPaused) {
                        drawArc(
                            color = if (tenMinPaused) {
                                Color(0xFFF59E0B)
                            } else if (nightDim) {
                                ringColor.copy(alpha = 0.60f)
                            } else {
                                ringColor
                            },
                            startAngle = -90f,
                            sweepAngle = 360f * progress,
                            useCenter = false,
                            style = Stroke(
                                width = 4.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        )
                    }
                }
            }

            Surface(
                shape = CircleShape,
                color = Color.Transparent,
                border = BorderStroke(
                    1.5.dp,
                    activeBorder.copy(
                        alpha = if (nightDim) 0.55f else 1f
                    )
                ),
                modifier = Modifier.size(safeSize.dp)
            ) {

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(backgroundBrush)
                        .padding(4.dp),
                    contentAlignment = Alignment.Center
                ) {

                    if (verdictSymbol != null) {

                        Text(
                            text = verdictSymbol,
                            color = if (verdictIsAccept) {
                                if (isLight) Color(0xFF166534)
                                else Color(0xFF4ADE80)
                            } else {
                                if (isLight) Color(0xFFB91C1C)
                                else Color(0xFFF87171)
                            },
                            fontSize =
                                (safeSize * 0.46f)
                                    .coerceIn(20f, 38f).sp,
                            fontWeight = FontWeight.Black
                        )

                    } else {

                        Column(
                            horizontalAlignment =
                                Alignment.CenterHorizontally,
                            verticalArrangement =
                                Arrangement.Center
                        ) {

                            Text(
                                text = payoutText,
                                color = priceColor,
                                style = TextStyle(
                                    fontSize = priceSize.sp,
                                    fontWeight = FontWeight.Black,
                                    fontFeatureSettings = "tnum"
                                ),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )

                            Text(
                                text = displayMetrics,
                                color = metricColor,
                                style = TextStyle(
                                    fontSize = metricSize.sp,
                                    lineHeight = (metricSize + 1f).sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum",
                                    textAlign =
                                        androidx.compose.ui.text.style.TextAlign.Center
                                ),
                                maxLines = if (safeSize <= 60) 2 else 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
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
                        .background(Color(0xFF7F1D1D))
                        .border(
                            1.dp,
                            Color(0xFFFCA5A5),
                            CircleShape
                        )
                        .clickable { onCloseBubble() }
                ) {
                    Text(
                        "✕",
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        val remaining =
            tenMinRemainingSec.coerceIn(0, 600)

        val timerText = when {
            tenMinExpiredAlerting ->
                "FINALIZADO"

            tenMinPaused ->
                String.format(
                    Locale.US,
                    "II %02d:%02d",
                    remaining / 60,
                    remaining % 60
                )

            tenMinActive ->
                String.format(
                    Locale.US,
                    "%02d:%02d",
                    remaining / 60,
                    remaining % 60
                )

            else ->
                "10 min"
        }

        val timerBackground = when {
            tenMinExpiredAlerting ->
                Color(0xFF7F1D1D)

            tenMinPaused ->
                Color(0xFF493719)

            nightDim ->
                Color(0xFF121C25)

            else ->
                palette.boxBg
        }

        val timerTextColor = when {
            tenMinExpiredAlerting ->
                Color.White

            tenMinPaused ->
                Color(0xFFFDE68A)

            nightDim ->
                Color(0xFFB6C9D2)

            else ->
                palette.contentColor
        }

        Surface(
            shape = RoundedCornerShape(50),
            color = timerBackground,
            border = BorderStroke(
                1.dp,
                if (tenMinExpiredAlerting)
                    Color(0xFFF87171)
                else
                    ringColor.copy(
                        alpha = if (nightDim) 0.5f else 0.9f
                    )
            ),
            modifier = Modifier
                .defaultMinSize(
                    minWidth = 74.dp,
                    minHeight = 30.dp
                )
                .combinedClickable(
                    onClick = onToggleTenMin,
                    onLongClick = onResetTenMin,
                    onLongClickLabel =
                        if (onResetTenMin != null) {
                            "Reiniciar temporizador"
                        } else {
                            null
                        }
                )
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.padding(
                    horizontal = 10.dp,
                    vertical = 6.dp
                )
            ) {
                Text(
                    text = timerText,
                    color = timerTextColor,
                    style = TextStyle(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
