package com.dashpilotauto.app.service

import com.dashpilotauto.app.ui.MicroHudPillView
import com.dashpilotauto.app.ui.rememberHistorySummaryNow
import com.dashpilotauto.app.engine.CommandCenterSummaryEngine
import java.time.ZoneId


import android.animation.ValueAnimator
import android.app.Notification
import android.view.animation.DecelerateInterpolator
import kotlin.math.roundToInt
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
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import com.dashpilotauto.app.engine.BubbleAdaptiveLayout
import com.dashpilotauto.app.engine.BubbleMetricMotionGate
import com.dashpilotauto.app.engine.BubbleMetricBounceMotion
import com.dashpilotauto.app.engine.BubbleRuntimeDiagnostics
import com.dashpilotauto.app.engine.BubbleRuntimeInfo
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import java.util.Locale
import kotlin.math.abs

enum class BubbleDesign { GLASSMORPHISM, NEUMORPHISM, NEON_CYBERPUNK, MATERIAL_YOU, STEALTH_OLED, HYPER_RACING }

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
    BubbleDesign.STEALTH_OLED -> BubbleStructuralStyle(
        panelCornerDp = 18.dp,
        cardCornerDp = 12.dp,
        pillCornerDp = 10.dp,
        bgBrush = Brush.verticalGradient(listOf(Color(0xFA000000), Color(0xFA04070D))),
        borderColor = Color(0xFF00E5FF),
        borderWidthDp = 1.8.dp,
        contentColor = Color.White,
        subTextColor = Color(0xFF67E8F9),
        boxBg = Color(0xEE080C14),
        boxBorder = Color(0x8800E5FF),
        tabActiveColor = Color(0xFF0284C7),
        headerBrush = Brush.horizontalGradient(listOf(Color(0xFF000000), Color(0xFF0B1F2E))),
        shadowElevation = 10.dp
    )
    BubbleDesign.HYPER_RACING -> BubbleStructuralStyle(
        panelCornerDp = 14.dp,
        cardCornerDp = 10.dp,
        pillCornerDp = 8.dp,
        bgBrush = Brush.verticalGradient(listOf(Color(0xF8140609), Color(0xFA080305))),
        borderColor = Color(0xFFEF4444),
        borderWidthDp = 2.0.dp,
        contentColor = Color(0xFFFFF5F5),
        subTextColor = Color(0xFFFACC15),
        boxBg = Color(0xEE1F0B10),
        boxBorder = Color(0x99EF4444),
        tabActiveColor = Color(0xFFDC2626),
        headerBrush = Brush.horizontalGradient(listOf(Color(0xFF450A0A), Color(0xFFB91C1C), Color(0xFFD97706))),
        shadowElevation = 12.dp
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

        BubbleDesign.STEALTH_OLED -> listOf(
            Color(0xFF000000),
            Color(0xFF020408)
        )

        BubbleDesign.HYPER_RACING -> listOf(
            Color(0xFF1C0A0E),
            Color(0xFF0A0405)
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

            BubbleDesign.STEALTH_OLED ->
                Color(0xFF0E3A4D)

            BubbleDesign.HYPER_RACING ->
                Color(0xFF7F1D1D)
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
        verdict == "RECHAZO_REAL_PENDIENTE" ->
            Triple("RECHAZO · CONFIRMAR", Color(0xFFFCA5A5), Color(0xFF450A0A))
        verdict == "ANALISIS_REAL_OPERATIVO" ->
            Triple("REAL · VERIFICAR", Color(0xFF7DD3FC), Color(0xFF0F172A))
        verdict == "ANALISIS_REAL" ->
            Triple("SOLO LECTURA", Color(0xFF7DD3FC), Color(0xFF0F172A))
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

// BUBBLE_TIMING_PRO_1
private fun nextCollapsePreset(current: Int, offerMode: Boolean): Int {
    val presets = (AppPrefs.bubbleCollapsePresets(true) + AppPrefs.BUBBLE_COLLAPSE_NO_EXPAND).distinct()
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

    val style = remember(theme, nightDim) { resolveBubbleDisplayStyle(theme, nightDim) }
    Surface(
        color = Color.Transparent,
        contentColor = style.contentColor,
        shape = theme.facetShape(true),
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
                    .drawBehind {
                        val c = style.borderColor.copy(alpha=if(nightDim) .32f else .72f)
                        val w=size.width
                        val h=size.height
                        val d=3.dp.toPx()
                        when(theme) {
                            BubbleDesign.GLASSMORPHISM -> drawCircle(Color.White.copy(alpha=.055f),w*.68f,Offset(.24f*w,-.35f*w))
                            BubbleDesign.NEUMORPHISM -> drawLine(Color.White.copy(alpha=.38f),Offset(w*.11f,d),Offset(w*.89f,d),d)
                            BubbleDesign.NEON_CYBERPUNK -> for(i in 0..8) drawLine(c,Offset(d,d*(9+i*2)),Offset(d,d*(10+i*2)),d)
                            BubbleDesign.MATERIAL_YOU -> drawCircle(c.copy(alpha=.13f),w*.46f,Offset(w,h))
                            BubbleDesign.STEALTH_OLED -> drawLine(c,Offset(w*.39f,d),Offset(w*.61f,d),d,StrokeCap.Round)
                            BubbleDesign.HYPER_RACING -> for(i in 0..6) drawLine(c,Offset(w*.22f+i*d*2,0f),Offset(w*.22f+(i*2-1)*d,d*2),d)
                        }
                    }
                    .padding(horizontal=if(theme==BubbleDesign.STEALTH_OLED) 8.dp else 12.dp,vertical=12.dp)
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
    private var microHudView: MicroHudPillView? = null
    private val microHudScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var microHudJob: kotlinx.coroutines.Job? = null

    private fun observeMicroHud() {
        microHudJob?.cancel()
        microHudJob = microHudScope.launch {
            combine(AppPrefs.microHudEnabledFlow, AppPrefs.bubbleState) { enabled, state -> enabled to state }
                .collect { (enabled, state) ->
                    val live = state.hasOffer && BubbleDisplayFreshness.isPendingPhase(state.phase) && state.payout.isFinite() && state.payout > 0.0 && state.minutes > 0
                    if (!enabled || !live || state.expanded) {
                        val existing = microHudView
                        if (existing != null) {
                            runCatching { windowManager?.removeView(existing) }
                                .onSuccess { microHudView = null }
                                .onFailure { android.util.Log.w("DashPilotBubblePRO", "HUD_REMOVE " + it.javaClass.simpleName) }
                        }
                    } else {
                        if (microHudView == null) runCatching {
                            val wm = windowManager ?: return@runCatching
                            val pill = MicroHudPillView(this@FloatingOfferBubbleService)
                            val params = WindowManager.LayoutParams(
                                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                                android.graphics.PixelFormat.TRANSLUCENT
                            ).apply {
                                gravity = android.view.Gravity.TOP or android.view.Gravity.CENTER_HORIZONTAL
                                y = 72
                            }
                            wm.addView(pill, params)
                            microHudView = pill
                        }
                        val rate = if (live) String.format(java.util.Locale.US, "$%.2f/h", state.payout * 60.0 / state.minutes) else "—"
                        microHudView?.updateHud(rate, if (live) "OFERTA" else "LISTO", live)
                    }
                }
        }
    }
    private var bubbleLayoutParams: WindowManager.LayoutParams? = null
    private var lastPassthroughApplied: Boolean? = null
    private var exactX: Float = 0f
    private var exactY: Float = 260f
    private var snapAnimator: ValueAnimator? = null
    private var lastExclusionUpdateMs: Long = 0L
    private var anchoredRightState by mutableStateOf(false)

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
            .setContentTitle("DashPilotAuto Burbuja Activa")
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
            val savedRight = AppPrefs.isBubbleAnchoredRight(applicationContext)
            val savedY = AppPrefs.getBubbleSavedY(applicationContext)
            anchoredRightState = savedRight
            exactY = savedY.toFloat()
            x = if (savedRight) (resources.displayMetrics.widthPixels - (96 * resources.displayMetrics.density).toInt()).coerceAtLeast(0) else 0
            exactX = x.toFloat()
            y = savedY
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
            lastPassthroughApplied = passthrough
            publishExclusionZone(AppPrefs.bubbleState.value.expanded)
        } catch (_: Exception) {}
    }

    private fun moveBubbleBy(dx: Float, dy: Float) {
        val params = bubbleLayoutParams ?: return
        val view = bubbleView ?: return
        snapAnimator?.cancel()
        val maxW = resources.displayMetrics.widthPixels
        val maxH = resources.displayMetrics.heightPixels
        val viewW = if (view.width > 0) view.width else (96 * resources.displayMetrics.density).toInt()
        val viewH = if (view.height > 0) view.height else (120 * resources.displayMetrics.density).toInt()
        exactX = (exactX + dx).coerceIn(0f, (maxW - viewW).coerceAtLeast(0).toFloat())
        exactY = (exactY + dy).coerceIn(32f, (maxH - viewH).coerceAtLeast(64).toFloat())
        val nextX = exactX.roundToInt()
        val nextY = exactY.roundToInt()
        if (nextX == params.x && nextY == params.y) return
        params.x = nextX
        params.y = nextY
        try {
            windowManager?.updateViewLayout(view, params)
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - lastExclusionUpdateMs >= 120L) {
                lastExclusionUpdateMs = now
                publishExclusionZone(AppPrefs.bubbleState.value.expanded)
            }
        } catch (_: Exception) {}
    }

    private fun snapBubbleToEdge(animate: Boolean = true) {
        val params = bubbleLayoutParams ?: return
        val view = bubbleView ?: return
        snapAnimator?.cancel()
        val screenWidth = resources.displayMetrics.widthPixels
        val viewW = if (view.width > 0) view.width else (96 * resources.displayMetrics.density).toInt()
        val centerX = params.x + (viewW / 2)
        val snapRight = centerX >= (screenWidth / 2)
        anchoredRightState = snapRight
        AppPrefs.setBubbleAnchoredRight(applicationContext, snapRight)
        AppPrefs.setBubbleSavedY(applicationContext, params.y)
        val targetX = if (snapRight) (screenWidth - viewW).coerceAtLeast(0) else 0
        if (!animate || params.x == targetX) {
            params.x = targetX
            exactX = targetX.toFloat()
            try {
                windowManager?.updateViewLayout(view, params)
                publishExclusionZone(AppPrefs.bubbleState.value.expanded)
            } catch (_: Exception) {}
            return
        }
        val startX = params.x
        snapAnimator = ValueAnimator.ofInt(startX, targetX).apply {
            duration = 200L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                val v = anim.animatedValue as Int
                params.x = v
                exactX = v.toFloat()
                try {
                    windowManager?.updateViewLayout(view, params)
                } catch (_: Exception) {}
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    publishExclusionZone(AppPrefs.bubbleState.value.expanded)
                }
            })
            start()
        }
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
                // Performance R3: observe only fields consumed by this overlay.
                val holderVisualFlow = remember {
                    DashPilotStateHolder.state.distinctUntilChanged { a, b ->
                        a.lastDecisionReason == b.lastDecisionReason &&
                            a.acceptedCount == b.acceptedCount && a.declinedCount == b.declinedCount &&
                            a.decisionHistory == b.decisionHistory &&
                            a.lastArCurrentPercent == b.lastArCurrentPercent &&
                            a.gateRecords.firstOrNull()?.gateCode == b.gateRecords.firstOrNull()?.gateCode &&
                            a.bubbleSizeDp == b.bubbleSizeDp &&
                            a.activeProfile.arFloorPercent == b.activeProfile.arFloorPercent &&
                            a.activeProfile.minDollarsPerMile == b.activeProfile.minDollarsPerMile &&
                            a.activeProfile.name == b.activeProfile.name
                    }
                }
                val holderUi by holderVisualFlow.collectAsState(initial = DashPilotStateHolder.state.value)
                val realHistory by AppPrefs.historyRecords.collectAsState()
                val simHistory by AppPrefs.simHistoryRecords.collectAsState()
                val operation by com.dashpilotauto.app.data.RealOperationSettings.state.collectAsState()
                val mainHost = packageName == "com.dashpilotauto.app"
                val showingSimHistory = mainHost && operation.simulatorEnabled
                val appHistory = if (showingSimHistory) simHistory else realHistory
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
                val currentTheme = com.dashpilotauto.app.ui.rememberActiveTheme()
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
                        if (!noAutoExpandForOffer) {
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

                // BUBBLE_IDLE_NO_EXPAND_V1: idle and offer policies are independent.
                LaunchedEffect(hasActiveOffer, collapseIdleSec) {
                    if (!hasActiveOffer && collapseIdleSec == AppPrefs.BUBBLE_COLLAPSE_NO_EXPAND) {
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
                            if (effectiveVoiceOn && com.dashpilotauto.app.engine.VoiceCommandEngine.shouldSpeakOutLoud(this@FloatingOfferBubbleService, true)) DashPilotStateHolder.speak("Pausa de 5 minutos terminada, piloto activo")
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

                val nowMs = rememberHistorySummaryNow(appHistory)
                val zone = ZoneId.systemDefault()
                val cut = if (mainHost) com.dashpilotauto.app.ui.panelCutoff(showingSimHistory) else 0L
                val panelSession = cut >= CommandCenterSummaryEngine.startOfPeriod(nowMs, zone)
                val summary = remember(appHistory, nowMs, zone, cut) {
                    com.dashpilotauto.app.engine.PanelPeriod.summary(appHistory, nowMs, zone, cut)
                }
                // LAB fallback stays separate; real and simulated ledgers are never mixed.
                val useLabFallback = !mainHost && summary.acceptedCount + summary.rejectedCount == 0
                val legacyToday = remember(useLabFallback, holderUi.decisionHistory, nowMs, zone) {
                    if (!useLabFallback) emptyList() else {
                        val start = CommandCenterSummaryEngine.startOfPeriod(nowMs, zone)
                        holderUi.decisionHistory.filter {
                            CommandCenterSummaryEngine.inPeriod(it.timestampMillis, nowMs, start)
                        }
                    }
                }
                val labAccepted = remember(legacyToday) { legacyToday.filter { it.actionLabel == "ACEPTADA" } }
                val labRejected = remember(legacyToday) { legacyToday.filter { it.actionLabel == "RECHAZADA" } }
                val acceptedTodayCount = if (useLabFallback) labAccepted.size else summary.acceptedCount
                val rejectedTodayCount = if (useLabFallback) labRejected.size else summary.rejectedCount
                val labAcceptedSum = remember(labAccepted) { labAccepted.sumOf {
                    it.payout?.takeIf(CommandCenterSummaryEngine::validPayout) ?: 0.0
                } }
                val labRejectedSum = remember(labRejected) { labRejected.sumOf {
                    it.payout?.takeIf(CommandCenterSummaryEngine::validPayout) ?: 0.0
                } }
                val acceptedTodaySum = if (useLabFallback) labAcceptedSum else summary.acceptedPayout
                val rejectedTodaySum = if (useLabFallback) labRejectedSum else summary.rejectedPayout
                val topGateCode = holderUi.gateRecords.firstOrNull()?.gateCode?.takeIf { it.isNotBlank() && it != "N/A" }

                val motionAllowed = rememberCoreMotionAllowed()
                CompositionLocalProvider(LocalCoreMotionAllowed provides motionAllowed) {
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
                    simulatorHistory = showingSimHistory,
                    panelSession = panelSession,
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
                    isAnchoredRight = anchoredRightState,
                    onDragStart = {
                        snapAnimator?.cancel()
                        bubbleLayoutParams?.let { lp ->
                            exactX = lp.x.toFloat()
                            exactY = lp.y.toFloat()
                        }
                        isDraggingBubble = true
                        nearDiscardZone = false
                    },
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
                        val nextVal = nextCollapsePreset(activeCollapseSec, hasActiveOffer)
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
                        val blocked = AppPrefs.manualOfferBlock(applicationContext)
                        if (blocked == null) {
                            AppPrefs.queueManualBubbleAction("ACCEPT")
                            AppPrefs.requestImmediateScan()
                        }
                        mainHandler.post { Toast.makeText(applicationContext, blocked ?: "Comando: Aceptar orden", Toast.LENGTH_SHORT).show() }
                    },
                    onManualRejectOffer = {
                        val blocked = AppPrefs.manualOfferBlock(applicationContext)
                        if (blocked == null) {
                            AppPrefs.queueManualBubbleAction("REJECT")
                            AppPrefs.requestImmediateScan()
                        }
                        mainHandler.post { Toast.makeText(applicationContext, blocked ?: "Comando: Rechazar orden", Toast.LENGTH_SHORT).show() }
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
                        val nextExp = !AppPrefs.bubbleState.value.expanded
                        AppPrefs.setBubbleExpanded(nextExp)
                        mainHandler.postDelayed({
                            snapBubbleToEdge(animate = false)
                            publishExclusionZone(nextExp)
                        }, 60L)
                        if (nextExp && activeCollapseSec > 0) expandedAutoCloseNonce += 1
                    },
                    onMinimize = {
                        AppPrefs.setBubbleExpanded(false)
                        mainHandler.postDelayed({
                            snapBubbleToEdge(animate = false)
                            publishExclusionZone(false)
                        }, 60L)
                    },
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

            val attachStarted = android.os.SystemClock.elapsedRealtime()
            windowManager?.addView(view, params)
            com.dashpilotauto.app.engine.RealActionDiagnostics.sample("bubbleAttach",
                android.os.SystemClock.elapsedRealtime() - attachStarted, view.isAttachedToWindow)
            observeMicroHud()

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
        snapAnimator?.cancel()
        snapAnimator = null
        mainHandler.removeCallbacksAndMessages(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
        try { bubbleView?.let { windowManager?.removeView(it) } } catch (_: Exception) {}
        microHudScope.cancel()
        try { microHudView?.let { windowManager?.removeView(it) } } catch (_: Exception) {}
        microHudView = null
        runCatching { bubbleView?.disposeComposition() }
        bubbleView = null
        bubbleLayoutParams = null
        windowManager = null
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
    simulatorHistory: Boolean = false,
    panelSession: Boolean = false,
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
    isAnchoredRight: Boolean = false,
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
    val gamifState by com.dashpilotauto.app.engine.DriverGamificationEngine.state.collectAsState()
    val authSync by com.dashpilotauto.app.billing.AuthManager.state.collectAsState()
    val syncedBubbleLevel = if (authSync.isLoggedIn) authSync.userLevel.coerceAtLeast(1) else gamifState.level
    val prismTier = com.dashpilotauto.app.engine.DriverDiamondTier.forLevel(syncedBubbleLevel)
    val syncedBubbleRank = prismTier.title.replace("Diamante ", "")
    val diamondColor = Color(prismTier.primaryHex)
    val pendingCountdown by AppPrefs.pendingActionCountdownFlow.collectAsState()
    // R3: la vista representa la fase del motor, no el ajuste global de voz.
    fun remainingCountdownMs(): Long = pendingCountdown.remainingMs(
        android.os.SystemClock.elapsedRealtime(), System.currentTimeMillis()
    )
    var countdownSecLeft by remember(pendingCountdown) {
        mutableIntStateOf(((remainingCountdownMs() + 999L) / 1000L).toInt())
    }

    LaunchedEffect(pendingCountdown) {
        while (pendingCountdown.active) {
            val remMs = remainingCountdownMs()
            countdownSecLeft = ((remMs + 999L) / 1000L).toInt()
            if (remMs <= 0L) break
            // Wake at the next visible second; never mutate the engine's flow.
            delay((remMs % 1000L).let { if (it == 0L) 1000L else it })
        }
    }

    val showCountdownNow = pendingCountdown.active && countdownSecLeft > 0
    val countdownDisplay = if (pendingCountdown.isVoiceReading) "VOZ" else "${countdownSecLeft}s"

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

    LaunchedEffect(nightGuardEnabled) {
        if (!nightGuardEnabled) return@LaunchedEffect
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

    LaunchedEffect(state.hasOffer, state.phase, state.capturedAtMs, ttlSeconds, state.expanded) {
        displayNowMs = System.currentTimeMillis()
        while (BubbleDisplayFreshness.evaluate(state, displayNowMs, ttlSeconds).stage == BubbleReadingStage.RECENT) {
            val next = com.dashpilotauto.app.engine.VisualRefreshPolicy.nextOfferRefresh(
                displayNowMs, state.capturedAtMs, ttlSeconds, state.expanded
            ) ?: break
            delay(next)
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
        4 -> BubbleDesign.STEALTH_OLED
        5 -> BubbleDesign.HYPER_RACING
        else -> BubbleDesign.GLASSMORPHISM
    }
    val structStyle = remember(activeDesign, isNightDim) {
        resolveBubbleDisplayStyle(activeDesign, isNightDim)
    }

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
    val liveAutoStep by com.dashpilotauto.app.service.AutoclickVisualAndRouteGuard.liveStep.collectAsState()
    val liveAutoDetail by com.dashpilotauto.app.service.AutoclickVisualAndRouteGuard.liveDetail.collectAsState()
    val reasonText = if (liveAutoStep != com.dashpilotauto.app.service.AutomationLiveStep.IDLE) {
        liveAutoDetail.ifBlank { liveAutoStep.label }
    } else if (freshness.hideMetrics) {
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

    val live2129 by com.dashpilotauto.app.data.RealOperationSettings.state.collectAsState()
    val paused2129 by AppPrefs.botPausedFlow.collectAsState()
    val master2129 by AppPrefs.masterAppActiveFlow.collectAsState()
    val animateLive2129 = master2129 && !paused2129 &&
        (live2129.offersAllowed || live2129.messagesAllowed || live2129.routeAllowed)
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

    
    val cdEffectCtx = androidx.compose.ui.platform.LocalContext.current
    val cdConfiguredSec by com.dashpilotauto.app.engine.CountdownEffectsManager.durationSecondsFlow.collectAsState()
    LaunchedEffect(Unit) {
        com.dashpilotauto.app.engine.CountdownEffectsManager.init(cdEffectCtx)
    }
    var prevTenMinActive by remember { mutableStateOf(false) }
    LaunchedEffect(tenMinActive) {
        if (tenMinActive && !prevTenMinActive) {
            com.dashpilotauto.app.engine.CountdownEffectsManager.playStartSound(cdEffectCtx)
        }
        prevTenMinActive = tenMinActive
    }

    val tenMinExpiredAlerting =
        timerSnapshot.stage ==
            TenMinuteTimerStage.FINISHED
    var prevTenMinExpired by remember { mutableStateOf(false) }
    LaunchedEffect(tenMinExpiredAlerting) {
        if (tenMinExpiredAlerting && !prevTenMinExpired) {
            com.dashpilotauto.app.engine.CountdownEffectsManager.playFinishSound(cdEffectCtx)
        }
        prevTenMinExpired = tenMinExpiredAlerting
    }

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

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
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
            modifier = dragModifier,
            metricMotionEnabled = !isDragging && !nearDiscard && LocalCoreMotionAllowed.current,
            limitIdleDecorations = !animateLive2129
        )
            if (liveAutoStep != com.dashpilotauto.app.service.AutomationLiveStep.IDLE) {
                val shortStatus = when (liveAutoStep) {
                    com.dashpilotauto.app.service.AutomationLiveStep.READING_ORDER -> "Leyendo"
                    com.dashpilotauto.app.service.AutomationLiveStep.ACCEPTING_ORDER -> "Aceptando"
                    com.dashpilotauto.app.service.AutomationLiveStep.REJECTING_ORDER -> "Rechazando"
                    com.dashpilotauto.app.service.AutomationLiveStep.STARTING_STORE_ROUTE -> "Ruta tienda"
                    com.dashpilotauto.app.service.AutomationLiveStep.STARTING_CUSTOMER_ROUTE -> "Ruta cliente"
                    com.dashpilotauto.app.service.AutomationLiveStep.SENDING_STAGE_MESSAGE -> "Mensaje"
                    com.dashpilotauto.app.service.AutomationLiveStep.PAUSED_BY_HUMAN_TOUCH -> "Pausa"
                    else -> ""
                }
                Surface(color = Color(0xE6121822), shape = RoundedCornerShape(8.dp)) {
                    Text(shortStatus, color = Color(0xFFDBF4FF), fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp))
                }
            }
        }
    }

    val expandedPanel: @Composable () -> Unit = {
        val effectiveExpandEffect =
            if (panelLayout.vertical) {
                BubbleExpandEffect.EXPAND_DOWN
            } else {
                expandEffect
            }

        val enterAnim = when (effectiveExpandEffect) {
            BubbleExpandEffect.RIGHT_BANNER -> expandHorizontally(
                expandFrom = Alignment.Start,
                animationSpec = spring(dampingRatio = 0.68f, stiffness = 360f)
            ) + fadeIn(tween(220))
            BubbleExpandEffect.EXPAND_DOWN -> expandVertically(
                expandFrom = Alignment.Top,
                animationSpec = spring(dampingRatio = 0.68f, stiffness = 360f)
            ) + fadeIn(tween(220))
            BubbleExpandEffect.COMPACT_PANEL -> fadeIn(tween(200))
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
                    val panelMotionAllowed = LocalCoreMotionAllowed.current
                    var panelMotionWindow by remember(state.expanded, hasActiveOffer, syncedBubbleLevel, prismTier, panelMotionAllowed) { mutableStateOf(true) }
                    LaunchedEffect(state.expanded, hasActiveOffer, syncedBubbleLevel, prismTier, panelMotionAllowed) {
                        if (state.expanded && !hasActiveOffer && panelMotionAllowed) {
                            delay(8_000L)
                            panelMotionWindow = false
                        }
                    }
                    val panelGemMoving = panelMotionAllowed && state.expanded && (animateLive2129 || hasActiveOffer || panelMotionWindow)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            modifier = Modifier.weight(1f, fill = false),
                            color = Color(0xFF091326),
                            border = BorderStroke(1.dp, diamondColor),
                            shape = activeDesign.facetShape(true)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                RotatingFacetedDiamond(diamondColor, Color(prismTier.secondaryHex), 26.dp, panelGemMoving)
                                Text(
                                    text = "Nv.$syncedBubbleLevel · $syncedBubbleRank",
                                    color = diamondColor,
                                    fontSize = scaledSp(10.5f, fontScale),
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }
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

                    if (showCountdownNow) {
                        val cdAccent = if (pendingCountdown.isVoiceReading) Color(0xFF38BDF8)
                            else if (pendingCountdown.isAccept) neonGreen else neonRed
                        Surface(
                            color = cdAccent.copy(alpha = 0.18f),
                            border = BorderStroke(1.4.dp, cdAccent),
                            shape = RoundedCornerShape(structStyle.pillCornerDp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (pendingCountdown.isVoiceReading) "🔊 ${pendingCountdown.label} · Esperando voz"
                                    else "⏱ ${pendingCountdown.label}: $countdownDisplay",
                                    color = LocalContentColor.current,
                                    fontSize = scaledSp(11.5f, fontScale),
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    color = Color(0xFF7F1D1D),
                                    border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.clickable {
                                        AppPrefs.requestCancelPendingAutoAccept()
                                        DashPilotStateHolder.stopSpeaking()
                                        com.dashpilotauto.app.util.DashPilotVoiceCopilot.stopSpeaking()
                                    }
                                ) {
                                    Text(
                                        text = "Cancelar",
                                        color = Color.White,
                                        fontSize = scaledSp(10.5f, fontScale),
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }

                    val offerMotivationHint = remember(state.hasOffer, state.payout, state.miles, state.minutes, gamifState.quests) {
                        if (state.hasOffer && state.payout > 0.0 && !freshness.hideMetrics) {
                            com.dashpilotauto.app.engine.DriverGamificationEngine.evaluateOfferMotivation(
                                state.payout, state.miles, state.minutes
                            )
                        } else null
                    }
                    if (!offerMotivationHint.isNullOrBlank()) {
                        Surface(
                            color = diamondColor.copy(alpha = 0.16f),
                            border = BorderStroke(1.2.dp, diamondColor),
                            shape = RoundedCornerShape(structStyle.pillCornerDp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = offerMotivationHint,
                                color = diamondColor,
                                fontSize = scaledSp(10.5f, fontScale),
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                            )
                        }
                    }

                    val orderAssistSignals = remember(state.hasOffer, state.merchant, state.address, state.miles) {
                        if (state.hasOffer && state.payout > 0.0 && !freshness.hideMetrics) {
                            com.dashpilotauto.app.engine.OrderIntelligenceProEngine.evaluateOfferSignals(
                                state.merchant, state.address, state.miles
                            )
                        } else null
                    }
                    orderAssistSignals?.storeBadgeText?.let { storeTxt ->
                        val stCol = Color(orderAssistSignals.storeBadgeColorHex)
                        Surface(
                            color = stCol.copy(alpha = 0.16f),
                            border = BorderStroke(1.2.dp, stCol),
                            shape = RoundedCornerShape(structStyle.pillCornerDp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = storeTxt,
                                color = stCol,
                                fontSize = scaledSp(10.5f, fontScale),
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                            )
                        }
                    }
                    orderAssistSignals?.homeReturnText?.let { homeTxt ->
                        Surface(
                            color = Color(0x2622C55E),
                            border = BorderStroke(1.3.dp, Color(0xFF22C55E)),
                            shape = RoundedCornerShape(structStyle.pillCornerDp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = homeTxt,
                                color = Color(0xFF4ADE80),
                                fontSize = scaledSp(10.5f, fontScale),
                                fontWeight = FontWeight.Black,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                            )
                        }
                    }

                    val masterCfg by com.dashpilotauto.app.engine.MasterConfigAndBackupEngine.state.collectAsState()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        masterCfg.presets.forEach { preset ->
                            val isSel = masterCfg.activePresetId == preset.id
                            Surface(
                                onClick = { com.dashpilotauto.app.engine.MasterConfigAndBackupEngine.selectPreset(bubbleCtx, preset.id) },
                                color = if (isSel) structStyle.tabActiveColor else structStyle.boxBg,
                                border = BorderStroke(1.dp, if (isSel) Color(0xFF00E5FF) else structStyle.boxBorder),
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "${preset.emoji} ${preset.label}",
                                    color = if (isSel) Color.White else structStyle.subTextColor,
                                    fontSize = scaledSp(9.5f, fontScale),
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                    val worryFreeReady by com.dashpilotauto.app.engine.AutoclickPowerEngines.worryFreeAvailableFlow.collectAsState()
                    if (worryFreeReady) {
                        Surface(
                            color = Color(0x33F59E0B),
                            border = BorderStroke(1.5.dp, Color(0xFFFACC15)),
                            shape = RoundedCornerShape(structStyle.pillCornerDp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "🔓 Worry-Free Unassign detectado en pantalla (sin penalización)",
                                color = Color(0xFFFDE047),
                                fontSize = scaledSp(10.5f, fontScale),
                                fontWeight = FontWeight.Black,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                            )
                        }
                    }

                    val routeHudEval = remember(state.hasOffer, state.payout, state.miles, state.merchant, state.address) {
                        if (state.hasOffer && state.payout > 0.0 && !freshness.hideMetrics) {
                            com.dashpilotauto.app.engine.RouteIntelligenceHudEngine.evaluate(
                                state.payout, state.miles, state.merchant, state.address
                            )
                        } else null
                    }
                    if (routeHudEval != null && (routeHudEval.netPayout != null || routeHudEval.likelyHiddenTip || routeHudEval.isApartment)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            routeHudEval.netPayout?.let { netVal ->
                                val netCol = if (netVal >= 5.0) Color(0xFF4ADE80) else Color(0xFFFBBF24)
                                Surface(
                                    color = netCol.copy(alpha = 0.16f),
                                    border = BorderStroke(1.1.dp, netCol),
                                    shape = RoundedCornerShape(structStyle.pillCornerDp)
                                ) {
                                    Text(
                                        text = "💵 Neto ~$" + String.format(Locale.US, "%.2f", netVal),
                                        color = netCol,
                                        fontSize = scaledSp(10f, fontScale),
                                        fontWeight = FontWeight.Black,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            if (routeHudEval.likelyHiddenTip) {
                                Surface(
                                    color = Color(0x2EA855F7),
                                    border = BorderStroke(1.2.dp, Color(0xFFC084FC)),
                                    shape = RoundedCornerShape(structStyle.pillCornerDp)
                                ) {
                                    Text(
                                        text = "💎 PROPINA OCULTA?",
                                        color = Color(0xFFE9D5FF),
                                        fontSize = scaledSp(9.5f, fontScale),
                                        fontWeight = FontWeight.Black,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            if (routeHudEval.isApartment) {
                                val gate = routeHudEval.matchedGateCode
                                Surface(
                                    onClick = {
                                        if (gate != null) {
                                            com.dashpilotauto.app.engine.RouteIntelligenceHudEngine.copyGateCodeToClipboard(bubbleCtx, gate)
                                        }
                                    },
                                    color = if (gate != null) Color(0x330EA5E9) else Color(0x33F97316),
                                    border = BorderStroke(1.2.dp, if (gate != null) Color(0xFF38BDF8) else Color(0xFFFB923C)),
                                    shape = RoundedCornerShape(structStyle.pillCornerDp)
                                ) {
                                    Text(
                                        text = if (gate != null) "🔑 ${gate.code}" else "🏢 APT",
                                        color = if (gate != null) Color(0xFF7DD3FC) else Color(0xFFFDBA74),
                                        fontSize = scaledSp(9.5f, fontScale),
                                        fontWeight = FontWeight.Black,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }

                    LaunchedEffect(state.hasOffer, state.payout) {
                        if (state.hasOffer && state.payout > 0.0) {
                            com.dashpilotauto.app.engine.SamsungHealthAndAutoEngine.markOfferActivity()
                        }
                    }
                    val deadTimeMsg = remember(state.hasOffer, state.payout) {
                        if (!state.hasOffer || freshness.hideMetrics) {
                            com.dashpilotauto.app.engine.SamsungHealthAndAutoEngine.evaluateDeadTimeAlert(bubbleCtx)
                        } else null
                    }
                    deadTimeMsg?.let { dtTxt ->
                        Surface(
                            color = Color(0x2EF59E0B),
                            border = BorderStroke(1.2.dp, Color(0xFFFBBF24)),
                            shape = RoundedCornerShape(structStyle.pillCornerDp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = dtTxt,
                                color = Color(0xFFFDE047),
                                fontSize = scaledSp(9.8f, fontScale),
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                        }
                    }
                    val autoNightBadge = com.dashpilotauto.app.engine.SamsungHealthAndAutoEngine.isAutoNightActive()
                    val quickWaitEnabled = com.dashpilotauto.app.engine.SamsungHealthAndAutoEngine.config.collectAsState().value.quickWaitLogEnabled
                    if (quickWaitEnabled && state.merchant.isNotBlank() && !state.merchant.equals("Oferta DoorDash", ignoreCase = true)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                onClick = { com.dashpilotauto.app.engine.SamsungHealthAndAutoEngine.quickLogStoreWait(bubbleCtx, state.merchant, 3.0) },
                                color = Color(0x2622C55E),
                                border = BorderStroke(1.dp, Color(0xFF22C55E)),
                                shape = RoundedCornerShape(structStyle.pillCornerDp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("🟢 Rápida", color = Color(0xFF4ADE80), fontSize = scaledSp(9.5f, fontScale), fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp))
                            }
                            Surface(
                                onClick = { com.dashpilotauto.app.engine.SamsungHealthAndAutoEngine.quickLogStoreWait(bubbleCtx, state.merchant, 8.0) },
                                color = Color(0x26F59E0B),
                                border = BorderStroke(1.dp, Color(0xFFF59E0B)),
                                shape = RoundedCornerShape(structStyle.pillCornerDp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("🟡 Normal", color = Color(0xFFFBBF24), fontSize = scaledSp(9.5f, fontScale), fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp))
                            }
                            Surface(
                                onClick = { com.dashpilotauto.app.engine.SamsungHealthAndAutoEngine.quickLogStoreWait(bubbleCtx, state.merchant, 15.0) },
                                color = Color(0x26EF4444),
                                border = BorderStroke(1.dp, Color(0xFFEF4444)),
                                shape = RoundedCornerShape(structStyle.pillCornerDp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("🔴 Lenta", color = Color(0xFFF87171), fontSize = scaledSp(9.5f, fontScale), fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp))
                            }
                        }
                    } else if (autoNightBadge) {
                        Text(
                            text = "🌙 Modo Nocturno Automático activo",
                            color = Color(0xFF67E8F9),
                            fontSize = scaledSp(9.2f, fontScale),
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                        val rollUpAccepted by animateFloatAsState(
                            targetValue = acceptedSum.toFloat(),
                            animationSpec = tween(durationMillis = if (LocalCoreMotionAllowed.current) 650 else 0),
                            label = "rollUpAcceptedSum"
                        )
                        val rollUpRejected by animateFloatAsState(
                            targetValue = rejectedSum.toFloat(),
                            animationSpec = tween(durationMillis = if (LocalCoreMotionAllowed.current) 550 else 0),
                            label = "rollUpRejectedSum"
                        )
                    if (hasActiveOffer && !freshness.hideMetrics && !isAcceptedDecision && !isRejectedDecision &&
                        (cmdAccept || cmdReject)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (cmdReject) BubbleDecisionButton("Rechazar", Color(0xFFB91C1C),
                                structStyle.pillCornerDp, fontScale, buttonScale, Modifier.weight(1f), onManualRejectOffer)
                            if (cmdAccept) BubbleDecisionButton("Aceptar", Color(0xFF15803D),
                                structStyle.pillCornerDp, fontScale, buttonScale, Modifier.weight(1f), onManualAcceptOffer)
                        }
                    }
                    PrismDashboard(activeDesign, offer = {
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
                        fontScale = fontScale,
                        metricMotionEnabled = !isDragging && !nearDiscard && state.expanded && LocalCoreMotionAllowed.current
                    )
                    }, accepted = {
                        DynamicSumStatBox(
                            label = if (simulatorHistory) "ACEPT. SIM" else if (panelSession) "ACEPT. TURNO" else "ACEPT. HOY",
                            amountText = "$" + String.format(Locale.US, "%.2f", rollUpAccepted.toDouble()),
                            countText = "$acceptedCount órd.",
                            baseColor = neonGreen,
                            textHighlightColor = if (isLightDesign) Color(0xFF14532D) else Color(0xFF86EFAC),
                            cardBg = structStyle.boxBg,
                            cornerDp = structStyle.cardCornerDp,
                            cardScale = cardScale,
                            fontScale = fontScale,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }, rejected = {
                        DynamicSumStatBox(
                            label = if (simulatorHistory) "RECH. SIM" else if (panelSession) "RECH. TURNO" else "RECH. HOY",
                            amountText = "$" + String.format(Locale.US, "%.2f", rollUpRejected.toDouble()),
                            countText = "$rejectedCount órd.",
                            baseColor = neonRed,
                            textHighlightColor = if (isLightDesign) Color(0xFF7F1D1D) else Color(0xFFFCA5A5),
                            cardBg = structStyle.boxBg,
                            cornerDp = structStyle.cardCornerDp,
                            cardScale = cardScale,
                            fontScale = fontScale,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }, rate = {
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
                            modifier = Modifier.fillMaxWidth()
                        )
                    })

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

    val topCountdownMiniBubble: @Composable () -> Unit = {
        AnimatedVisibility(
            visible = showCountdownNow && !state.expanded,
            enter = expandVertically(expandFrom = Alignment.Bottom, animationSpec = tween(260)) + fadeIn(tween(220)),
            exit = shrinkVertically(shrinkTowards = Alignment.Bottom, animationSpec = tween(240)) + fadeOut(tween(200))
        ) {
            val cdAccent = if (pendingCountdown.isVoiceReading) Color(0xFF38BDF8)
                else if (pendingCountdown.isAccept) neonGreen else neonRed
            val tickScale = remember { Animatable(1f) }
            LaunchedEffect(countdownSecLeft, pendingCountdown.isVoiceReading) {
                if (pendingCountdown.isVoiceReading) {
                    tickScale.snapTo(1f)
                } else if (countdownSecLeft > 0) {
                    tickScale.snapTo(1.12f)
                    tickScale.animateTo(
                        1f,
                        animationSpec = spring(dampingRatio = 0.42f, stiffness = 420f)
                    )
                }
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 5.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color(0xF20B172A),
                    border = BorderStroke(2.dp, cdAccent),
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .size(56.dp)
                        .scale(tickScale.value)
                        .clickable {
                            AppPrefs.requestCancelPendingAutoAccept()
                            DashPilotStateHolder.stopSpeaking()
                            com.dashpilotauto.app.util.DashPilotVoiceCopilot.stopSpeaking()
                        }
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxSize().padding(3.dp)
                    ) {
                        Text(
                            text = if (pendingCountdown.isVoiceReading) "🔊" else "⏱",
                            fontSize = 10.sp,
                            lineHeight = 10.sp
                        )
                        Text(
                            text = countdownDisplay,
                            color = cdAccent,
                            style = TextStyle(
                                fontSize = if (pendingCountdown.isVoiceReading) 13.sp else 18.sp,
                                fontWeight = FontWeight.Black,
                                fontFeatureSettings = "tnum",
                                shadow = Shadow(cdAccent.copy(alpha = 0.78f), Offset.Zero, 10f)
                            ),
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = "✕",
                            color = Color(0xFFFCA5A5),
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Black,
                            lineHeight = 8.5.sp
                        )
                    }
                }
            }
        }
    }

    val bubbleWithTopCountdown: @Composable () -> Unit = {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            topCountdownMiniBubble()
            bubblePill()
        }
    }

    Column(
        horizontalAlignment = if (isAnchoredRight) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (panelLayout.vertical) {
            Column(
                horizontalAlignment = if (isAnchoredRight) Alignment.End else Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                bubbleWithTopCountdown()
                expandedPanel()
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (isAnchoredRight) {
                    expandedPanel()
                    bubbleWithTopCountdown()
                } else {
                    bubbleWithTopCountdown()
                    expandedPanel()
                }
            }
        }

        AnimatedVisibility(visible = isDragging) {
            Surface(
                color = if (nearDiscard) Color(0xFFDC2626) else Color(0xCC1E293B),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.5.dp, if (nearDiscard) Color.White else Color(0xFFEF4444)),
                modifier = Modifier.padding(top = 2.dp)
            ) {
                Text(
                    text = if (nearDiscard) "✕ Soltar" else "✕ Quitar",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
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
    val enabledTemplates = remember(templates) { templates.filter { it.enabled } }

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

        } else if (enabledTemplates.isEmpty()) {
            Text("Sin plantillas guardadas. Importa la biblioteca desde Mensajes.", color = textColor.copy(alpha = 0.75f), fontSize = scaledSp(12f, fontScale))
        } else {
            Text("${enabledTemplates.size} plantillas activas · Desliza la lista",
                color = textColor.copy(alpha = 0.75f), fontSize = scaledSp(11f, fontScale))
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp),
                verticalArrangement = Arrangement.spacedBy(scaledDp(6f, cardScale))
            ) {
                items(enabledTemplates) { tpl ->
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
}

// BUBBLE_METRIC_MOTION_18_2_BOUNCE
// Shared finite timeline: squash, bounce, float, settle. The graphics layer
// updates only while the displayed data is animating; text/layout stay fixed.
@Composable
private fun rememberBubbleMetricMotion(
    readingKey: Any?,
    enabled: Boolean,
    settleMs: Long = 0L,
    replayToken: Int = 0
): State<Float> {
    val gate = remember { BubbleMetricMotionGate() }
    val phase = remember { Animatable(0f) }
    var lastReplayToken by remember { mutableStateOf(replayToken) }

    LaunchedEffect(readingKey, enabled, replayToken) {
        val manualReplay = replayToken != lastReplayToken
        lastReplayToken = replayToken
        val animatorsOn = enabled && android.animation.ValueAnimator.areAnimatorsEnabled()
        if (!animatorsOn || readingKey == null) {
            phase.snapTo(0f)
            return@LaunchedEffect
        }
        val animateEntrance = gate.shouldAnimate(
            readingKey,
            true,
            android.os.SystemClock.elapsedRealtime(),
            forceReplay = manualReplay
        )
        if (animateEntrance) {
            if (settleMs > 0L) delay(settleMs)
            phase.snapTo(0f)
            phase.animateTo(
                1f,
                animationSpec = tween(BubbleMetricBounceMotion.DURATION_MS, easing = LinearEasing)
            )
        }
        while (true) {
            phase.snapTo(1f)
            phase.animateTo(
                2f,
                animationSpec = tween(BubbleMetricBounceMotion.LOOP_DURATION_MS, easing = LinearEasing)
            )
        }
    }
    return phase.asState()
}

private data class DynamicMetricPalette(
    val primary: Color,
    val secondary: Color
)

private fun resolveMetricPalette(
    label: String,
    isLight: Boolean,
    nightDim: Boolean
): DynamicMetricPalette {
    val key = label.uppercase(Locale.US)
    val base = when {
        key.contains("PRECIO") || key.contains("PAGO") || key.contains("NETO") ->
            if (isLight) DynamicMetricPalette(Color(0xFF15803D), Color(0xFFD97706))
            else DynamicMetricPalette(Color(0xFF4ADE80), Color(0xFFFACC15))
        key.contains("DISTANCIA") || key.contains("MILLA") && !key.contains("$") && !key.contains("MIN") ->
            if (isLight) DynamicMetricPalette(Color(0xFF0284C7), Color(0xFF2563EB))
            else DynamicMetricPalette(Color(0xFF38BDF8), Color(0xFF00E5FF))
        key.contains("TIEMPO") ->
            if (isLight) DynamicMetricPalette(Color(0xFFD97706), Color(0xFFEA580C))
            else DynamicMetricPalette(Color(0xFFFBBF24), Color(0xFFFB923C))
        key.contains("$/MILLA") ->
            if (isLight) DynamicMetricPalette(Color(0xFF059669), Color(0xFF0D9488))
            else DynamicMetricPalette(Color(0xFF34D399), Color(0xFF2DD4BF))
        key.contains("$/HORA") ->
            if (isLight) DynamicMetricPalette(Color(0xFF7C3AED), Color(0xFFC026D3))
            else DynamicMetricPalette(Color(0xFFC084FC), Color(0xFFE879F9))
        key.contains("MIN/MI") ->
            if (isLight) DynamicMetricPalette(Color(0xFFE11D48), Color(0xFFEA580C))
            else DynamicMetricPalette(Color(0xFFFB7185), Color(0xFFFDBA74))
        else ->
            if (isLight) DynamicMetricPalette(Color(0xFF334155), Color(0xFF0284C7))
            else DynamicMetricPalette(Color(0xFF93C5FD), Color(0xFF38BDF8))
    }
    return if (nightDim) {
        DynamicMetricPalette(base.primary.copy(alpha = 0.80f), base.secondary.copy(alpha = 0.72f))
    } else base
}

private fun animatedMetricColor(
    pulse: State<Float>,
    palette: DynamicMetricPalette,
    slotIndex: Int = 0
): Color {
    val phase = BubbleMetricBounceMotion.phaseForSlot(pulse.value, slotIndex)
    val mix = BubbleMetricBounceMotion.colorWave(phase).coerceIn(0f, 1f)
    return lerp(palette.primary, palette.secondary, mix)
}

private fun resolveHudFontFamily(fontStyleIdx: Int): FontFamily = when (fontStyleIdx) {
    1 -> FontFamily.Monospace
    2 -> FontFamily.SansSerif
    3 -> FontFamily.SansSerif
    else -> FontFamily.Default
}

private fun resolveHudLetterSpacing(fontStyleIdx: Int): TextUnit = when (fontStyleIdx) {
    1 -> 0.5.sp
    2 -> 1.0.sp
    3 -> (-0.7).sp
    else -> 0.sp
}

@Composable
private fun rememberMetallicShimmerBrush(primary: Color, secondary: Color): Brush {
    val progress = if (LocalCoreMotionAllowed.current) {
        val inf = rememberInfiniteTransition(label = "hudMetallicShimmer")
        inf.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(1900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "hudShimmerShift"
        ).value
    } else 0.5f
    val startX = progress * 420f
    return Brush.linearGradient(
        colors = listOf(
            primary,
            secondary,
            Color.White,
            secondary,
            primary
        ),
        start = Offset(startX - 140f, 0f),
        end = Offset(startX + 140f, 110f)
    )
}

@Composable
private fun OdometerPriceText(
    text: String,
    color: Color,
    style: TextStyle,
    modifier: Modifier = Modifier
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        text.forEachIndexed { idx, ch ->
            key(idx) {
                AnimatedContent(
                    targetState = ch,
                    transitionSpec = {
                        (slideInVertically(tween(260)) { it } + fadeIn(tween(200))) togetherWith
                            (slideOutVertically(tween(220)) { -it } + fadeOut(tween(180)))
                    },
                    label = "odoDigit_$idx"
                ) { digit ->
                    Text(
                        text = digit.toString(),
                        style = if (style.brush != null) style else style.copy(color = color),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

private fun Modifier.bubbleMetricMotion(
    pulse: State<Float>,
    accent: Color,
    secondaryAccent: Color = accent,
    compact: Boolean = false,
    hero: Boolean = false,
    nightDim: Boolean = false,
    slotIndex: Int = 0,
    animStyle: Int = 0
): Modifier = this
    .graphicsLayer {
        val phase = if (slotIndex > 0) {
            BubbleMetricBounceMotion.phaseForSlot(pulse.value, slotIndex)
        } else {
            BubbleMetricBounceMotion.phaseForMetric(pulse.value, compact, hero)
        }
        val strength = if (nightDim) 0.48f else 1f
        val stretch = BubbleMetricBounceMotion.stretch(phase) * strength
        val lift = BubbleMetricBounceMotion.lift(phase, slotIndex) * strength
        val tilt = BubbleMetricBounceMotion.tilt(phase, slotIndex) * strength
        when (animStyle) {
            2 -> { // Pulso Neón
                val wave = BubbleMetricBounceMotion.colorWave(phase)
                val s = 1f + wave * if (hero) 0.10f else 0.05f
                scaleX = s
                scaleY = s
                rotationZ = 0f
                translationY = 0f
            }
            3 -> { // Glitch Cyberpunk
                val jitter = kotlin.math.sin((phase * 28f).toDouble()).toFloat() * strength
                scaleX = 1f + stretch * 0.06f
                scaleY = 1f + stretch * 0.08f
                rotationZ = jitter * if (hero) 2.8f else 1.5f
                translationX = jitter * if (compact) 2.dp.toPx() else 3.dp.toPx()
                translationY = -2.dp.toPx() * lift
            }
            else -> { // 0 = Rebote Elástico, 1 = Odómetro + rebote suave
                scaleX = if (compact) 1f + stretch * 0.04f else 1f + stretch * if (hero) 0.14f else 0.08f
                scaleY = 1f + stretch * if (compact) 0.14f else if (hero) 0.20f else 0.13f
                rotationZ = tilt * if (compact) 3.2f else if (hero) 4.2f else 2.6f
                val rise = if (compact) 4.dp else if (hero) 7.dp else 4.5.dp
                translationY = -rise.toPx() * lift
            }
        }
    }
    .drawBehind {
        val phase = if (slotIndex > 0) {
            BubbleMetricBounceMotion.phaseForSlot(pulse.value, slotIndex)
        } else {
            BubbleMetricBounceMotion.phaseForMetric(pulse.value, compact, hero)
        }
        val strength = BubbleMetricBounceMotion.glow(phase) * if (nightDim) 0.45f else 1f
        if (strength > 0f) {
            val mix = BubbleMetricBounceMotion.colorWave(phase).coerceIn(0f, 1f)
            val dynamicColor = lerp(accent, secondaryAccent, mix)
            val radius = CornerRadius(7.dp.toPx())
            drawRoundRect(
                color = dynamicColor.copy(alpha = strength * if (hero) 0.36f else 0.26f),
                cornerRadius = radius
            )
            drawRoundRect(
                color = dynamicColor.copy(alpha = strength * if (hero) 0.72f else 0.55f),
                cornerRadius = radius,
                style = Stroke(width = if (hero) 1.6.dp.toPx() else 1.2.dp.toPx())
            )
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
    privacyMode: Boolean = false,
    metricMotionEnabled: Boolean = true,
    metricReplayToken: Int = 0
) {

    val telemetry = remember(
        state.hasOffer,
        state.payout,
        state.miles,
        state.minutes
    ) {
        BubbleOfferTelemetry.from(state)
    }

    val style = remember(design) { resolveBubbleStructuralStyle(design) }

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

    val metricReading: List<String>? = if (state.hasOffer &&
        freshness?.hideMetrics != true && telemetry.availableFields > 0) {
        val values = mutableListOf<String>(
            money(telemetry.payout), state.merchant, state.address, metricReplayToken.toString()
        )
        if (showDetails) {
            for ((label, value) in metrics) {
                values.add(label)
                values.add(value)
            }
        }
        values
    } else null
    val metricPulse = rememberBubbleMetricMotion(metricReading, metricMotionEnabled, settleMs = 160L, replayToken = metricReplayToken)
    val metricAccent = if (nightDim) textSecondary else style.tabActiveColor

    val isEliteOfferCard = state.hasOffer &&
        freshness?.hideMetrics != true &&
        ((telemetry.payout ?: 0.0) >= 20.0 || (telemetry.dollarsPerMile ?: 0.0) >= 2.50)
    val eliteBorderStroke = if (isEliteOfferCard && !nightDim && LocalCoreMotionAllowed.current) {
        val eliteInf = rememberInfiniteTransition(label = "eliteNeonBorder")
        val eliteAngle by eliteInf.animateFloat(
            initialValue = 0f,
            targetValue = (Math.PI * 2.0).toFloat(),
            animationSpec = infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Restart),
            label = "eliteAngle"
        )
        val cx = 220f
        val cy = 140f
        val rx = kotlin.math.cos(eliteAngle.toDouble()).toFloat() * 260f
        val ry = kotlin.math.sin(eliteAngle.toDouble()).toFloat() * 260f
        val eliteBrush = Brush.linearGradient(
            colors = listOf(Color(0xFFFACC15), Color(0xFF00E5FF), Color(0xFF22C55E), Color(0xFFFACC15)),
            start = Offset(cx + rx, cy + ry),
            end = Offset(cx - rx, cy - ry)
        )
        BorderStroke(2.4.dp, eliteBrush)
    } else {
        BorderStroke(1.dp, borderColor)
    }

    Surface(
        modifier = Modifier.fillMaxWidth().prismEntrance(design,metricPulse,metricMotionEnabled && !nightDim && LocalCoreMotionAllowed.current),
        color = surfaceColor,
        contentColor = textPrimary,
        shape = design.facetShape(true),
        border = eliteBorderStroke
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

                val animStyle by AppPrefs.bubbleAnimStyleFlow.collectAsState()
                val fontStyleIdx by AppPrefs.bubbleFontStyleFlow.collectAsState()
                val shimmerEnabled by AppPrefs.bubbleShimmerEnabledFlow.collectAsState()
                val cardTtlSec by AppPrefs.offerTtlSecFlow.collectAsState()
                val offerSecLeft = if (freshness?.stage == BubbleReadingStage.RECENT && freshness.ageSeconds != null) {
                    (cardTtlSec.toLong() - freshness.ageSeconds).coerceAtLeast(0L)
                } else null
                val isUrgentOffer = offerSecLeft != null && offerSecLeft in 1L..10L

                val isLightCard = design == BubbleDesign.NEUMORPHISM && !nightDim
                val isUnicornOffer = (telemetry.payout ?: 0.0) >= 20.0 || (telemetry.dollarsPerMile ?: 0.0) >= 3.0
                val isStrongOffer = (telemetry.dollarsPerMile ?: 0.0) >= 2.0
                val pricePalette = when {
                    isLightCard -> resolveMetricPalette("PRECIO", true, false)
                    isUnicornOffer -> DynamicMetricPalette(Color(0xFFFACC15), Color(0xFFFEF08A))
                    isStrongOffer -> DynamicMetricPalette(Color(0xFF4ADE80), Color(0xFF00E5FF))
                    else -> resolveMetricPalette("PRECIO", isLightCard, nightDim)
                }
                val animatedPriceColor = if (telemetry.payout != null) {
                    animatedMetricColor(metricPulse, pricePalette, slotIndex = 0)
                } else textPrimary
                val shimmerBrush = if (shimmerEnabled && telemetry.payout != null && !nightDim) {
                    rememberMetallicShimmerBrush(pricePalette.primary, pricePalette.secondary)
                } else null
                val hudFamily = resolveHudFontFamily(fontStyleIdx)
                val hudSpacing = resolveHudLetterSpacing(fontStyleIdx)
                val heroPriceStyle = if (shimmerBrush != null) {
                    TextStyle(
                        brush = shimmerBrush,
                        fontSize = scaledSp(31f, fontScale),
                        fontWeight = FontWeight.Black,
                        fontFamily = hudFamily,
                        letterSpacing = hudSpacing,
                        fontFeatureSettings = "tnum",
                        shadow = Shadow(pricePalette.primary.copy(alpha = 0.72f), Offset.Zero, 12f)
                    )
                } else {
                    TextStyle(
                        color = animatedPriceColor,
                        fontSize = scaledSp(30f, fontScale),
                        fontWeight = FontWeight.Black,
                        fontFamily = hudFamily,
                        letterSpacing = hudSpacing,
                        fontFeatureSettings = "tnum",
                        shadow = Shadow(pricePalette.primary.copy(alpha = 0.65f), Offset.Zero, 10f)
                    )
                }
                val heroPriceMod = if (telemetry.payout != null) Modifier.bubbleMetricMotion(
                    metricPulse, pricePalette.primary, pricePalette.secondary, hero = true, nightDim = nightDim, animStyle = animStyle
                ) else Modifier
                val shop: @Composable () -> Unit = {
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
                }
                val merchantFirst = design == BubbleDesign.NEUMORPHISM || design == BubbleDesign.STEALTH_OLED || design == BubbleDesign.NEON_CYBERPUNK
                if (merchantFirst) shop()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (animStyle == 1 && telemetry.payout != null) {
                        OdometerPriceText(
                            text = money(telemetry.payout),
                            color = animatedPriceColor,
                            style = heroPriceStyle,
                            modifier = heroPriceMod
                        )
                    } else {
                        Text(
                            text = money(telemetry.payout),
                            modifier = heroPriceMod,
                            style = heroPriceStyle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (isUrgentOffer) {
                        val urgScale = if (LocalCoreMotionAllowed.current) {
                            val urgInf = rememberInfiniteTransition(label = "offerUrgency")
                            urgInf.animateFloat(
                            initialValue = 0.94f,
                            targetValue = 1.14f,
                            animationSpec = infiniteRepeatable(tween(340, easing = LinearEasing), RepeatMode.Reverse),
                            label = "urgScale"
                            ).value
                        } else 1f
                        Surface(
                            color = Color(0xFF7F1D1D),
                            border = BorderStroke(1.4.dp, Color(0xFFFF1744)),
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.scale(urgScale)
                        ) {
                            Text(
                                text = "🔥 ${offerSecLeft}s",
                                color = Color(0xFFFF8A80),
                                fontFamily = hudFamily,
                                fontSize = scaledSp(11.5f, fontScale),
                                fontWeight = FontWeight.Black,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                if (!merchantFirst) shop()

                if (showDetails) {

                    HorizontalDivider(
                        color = borderColor.copy(
                            alpha = 0.40f
                        )
                    )

                    val lanes = if (design == BubbleDesign.STEALTH_OLED || design == BubbleDesign.NEON_CYBERPUNK) 1 else 2
                    metrics.chunked(lanes).forEachIndexed { rowIdx, cells ->

                        Row(
                            modifier =
                                Modifier.fillMaxWidth(),
                            horizontalArrangement =
                                Arrangement.spacedBy(6.dp)
                        ) {

                            cells.forEachIndexed { colIdx, metric ->
                                val slotIdx = rowIdx * lanes + colIdx + 1
                                val mPalette = resolveMetricPalette(metric.first, isLightCard, nightDim)
                                val mDynamicColor = if (metric.second != "Sin dato") {
                                    animatedMetricColor(metricPulse, mPalette, slotIndex = slotIdx)
                                } else textPrimary

                                Surface(
                                    modifier =
                                        Modifier.weight(1f),
                                    color = cellColor,
                                    border = BorderStroke(1.dp, mDynamicColor.copy(alpha = 0.45f)),
                                    shape =
                                        when(design) {
                                            BubbleDesign.NEON_CYBERPUNK -> androidx.compose.foundation.shape.CutCornerShape(6.dp)
                                            BubbleDesign.MATERIAL_YOU -> RoundedCornerShape(15.dp,5.dp,15.dp,5.dp)
                                            BubbleDesign.HYPER_RACING -> androidx.compose.foundation.shape.CutCornerShape(0.dp,9.dp,0.dp,9.dp)
                                            BubbleDesign.STEALTH_OLED -> RoundedCornerShape(2.dp)
                                            else -> RoundedCornerShape(12.dp)
                                        }
                                ) {

                                    PrismMetricLayout(design) {

                                        Text(
                                            text = metric.first,
                                            color = mPalette.primary.copy(alpha = 0.88f),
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
                                            modifier = if (metric.second != "Sin dato") Modifier.bubbleMetricMotion(
                                                metricPulse, mPalette.primary, mPalette.secondary, nightDim = nightDim, slotIndex = slotIdx
                                            ) else Modifier,
                                            color = mDynamicColor,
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


@Composable
private fun RotatingFacetedDiamond(
    primaryColor: Color,
    secondaryColor: Color,
    sizeDp: Dp,
    animateDecorations: Boolean = true
) {
    // Rotate a convex brilliant mesh around its vertical axis. Read phase in draw only.
    val phase = if (animateDecorations && LocalCoreMotionAllowed.current)
        rememberInfiniteTransition(label = "brilliant").animateFloat(
            0f, 6.2831855f, infiniteRepeatable(tween(5400, easing = LinearEasing)),
            label = "azimuth"
        ) else null
    val facet = remember { Path() }
    val p = remember { FloatArray(52) }
    Canvas(Modifier.size(sizeDp)) {
        val a = phase?.value ?: 0.24f
        val r = size.minDimension * .47f
        val tilt = .24f + .08f * kotlin.math.sin(a)
        val ct = kotlin.math.cos(tilt)
        val st = kotlin.math.sin(tilt)
        val y0 = center.y - .025f*r*kotlin.math.sin(2f*a)
        fun vertex(i:Int, x:Float, y:Float, z:Float) {
            p[i*2] = center.x + r*x
            p[i*2+1] = y0 + r*(y*ct + z*st)
        }
        for(i in 0..7) {
            val t = a + i*.7853982f
            val x = kotlin.math.cos(t)
            val z = kotlin.math.sin(t)
            vertex(i, .58f*x, -.68f, .58f*z)
            vertex(8+i, x, -.23f, z)
            vertex(16+i, .98f*x, -.15f, .98f*z)
        }
        vertex(24,0f,.97f,0f)
        vertex(25,0f,-.68f,0f)
        val shadow = lerp(Color(0xFF040717),primaryColor,.39f)
        val rim = Stroke(width = (r*.018f).coerceAtLeast(.55f))
        fun face(i:Int,j:Int,k:Int,light:Float) {
            val x=p[2*i]; val y=p[2*i+1]
            val u=p[2*j]; val v=p[2*j+1]
            val m=p[2*k]; val n=p[2*k+1]
            if ((u-x)*(n-y)-(v-y)*(m-x) <= 0f) return
            facet.reset()
            facet.moveTo(x,y); facet.lineTo(u,v); facet.lineTo(m,n); facet.close()
            val l=light.coerceIn(0f,1f)
            val tint=when {
                l<.42f -> lerp(shadow,primaryColor,l/.42f)
                l<.78f -> lerp(primaryColor,secondaryColor,(l-.42f)/.36f)
                else -> lerp(secondaryColor,Color.White,(l-.78f)/.22f)
            }
            drawPath(facet,tint)
            drawPath(facet,Color.White.copy(alpha=.18f+.34f*l),style=rim)
        }
        for(i in 0..7) {
            val j=(i+1)%8
            val t=a+(i+.5f)*.7853982f
            val shine=.5f+.5f*kotlin.math.cos(t*2f+1.4f)
            val flash=shine*shine*shine*shine
            face(25,i,j,.68f+.31f*shine)
            face(i,8+i,8+j,.24f+.75f*shine)
            face(i,8+j,j,.88f-.54f*shine)
            face(8+i,16+i,16+j,.74f+.26f*flash)
            face(8+i,16+j,8+j,.48f+.50f*shine)
            face(16+i,24,16+j,.09f+.38f*shine+.52f*flash)
        }
        if (phase!=null && sizeDp.value>=20f) {
            val f=(kotlin.math.cos(3f*a)*6f-5f).coerceAtLeast(0f)
            val o=Offset(center.x-.46f*r,y0-.55f*r)
            val d=r*.24f*f
            drawLine(Color.White.copy(alpha=f),o-Offset(d,0f),o+Offset(d,0f),r*.036f)
            drawLine(Color.White.copy(alpha=f),o-Offset(0f,d),o+Offset(0f,d),r*.036f)
        }
    }
}

private fun BubbleDesign.facetShape(panel:Boolean=false): androidx.compose.ui.graphics.Shape = when(this) {
    BubbleDesign.GLASSMORPHISM -> if(panel) RoundedCornerShape(26.dp) else CircleShape
    BubbleDesign.NEUMORPHISM -> RoundedCornerShape(if(panel) 18.dp else 15.dp)
    BubbleDesign.NEON_CYBERPUNK -> androidx.compose.foundation.shape.CutCornerShape(13.dp,3.dp,13.dp,3.dp)
    BubbleDesign.MATERIAL_YOU -> RoundedCornerShape(24.dp,8.dp,24.dp,8.dp)
    BubbleDesign.STEALTH_OLED -> RoundedCornerShape(7.dp)
    BubbleDesign.HYPER_RACING -> androidx.compose.foundation.shape.CutCornerShape(2.dp,14.dp,2.dp,14.dp)
}

@Composable
private fun PrismTrim(design:BubbleDesign, accent:Color, moving:Boolean, modifier:Modifier) {
    val phase=if(moving && LocalCoreMotionAllowed.current)
        rememberInfiniteTransition(label="trim").animateFloat(0f,1f,
            infiniteRepeatable(tween(3200,easing=LinearEasing)),label="glint") else null
    Canvas(modifier) {
        val w=size.width
        val h=size.height
        val t=phase?.value ?: .4f
        val c=accent.copy(alpha=.72f)
        val thin=1.dp.toPx()
        when(design) {
            BubbleDesign.GLASSMORPHISM -> {
                drawArc(Color.White.copy(alpha=.48f),360f*t,62f,false,style=Stroke(thin*2))
                drawArc(c,360f*t+180f,32f,false,style=Stroke(thin*2))
            }
            BubbleDesign.NEUMORPHISM -> {
                drawRoundRect(Color.White.copy(alpha=.56f),cornerRadius=androidx.compose.ui.geometry.CornerRadius(12.dp.toPx()),style=Stroke(thin*2))
                drawLine(c,Offset(.29f*w,.1f*h),Offset(.71f*w,.1f*h),thin*2,StrokeCap.Round)
                drawCircle(c,thin*1.8f,Offset(w*(.5f+.18f*kotlin.math.sin(t*6.283f)),.1f*h))
            }
            BubbleDesign.NEON_CYBERPUNK -> {
                for(i in 0..5) {
                    val x=w*(.28f+i*.078f)
                    drawLine(if(i==(6*t).toInt()) Color.White else c,Offset(x,.1f*h),Offset(x+.04f*w,.1f*h),thin*2)
                }
                drawLine(c,Offset(.04f*w,h*.30f),Offset(.04f*w,h*.69f),thin*2)
            }
            BubbleDesign.MATERIAL_YOU -> for(i in 0..2)
                drawCircle(c,thin*(1.8f+.6f*kotlin.math.sin(t*6.283f+i*2)),Offset(w*(.4f+i*.10f),h*.12f))
            BubbleDesign.STEALTH_OLED -> {
                drawCircle(c,thin*(1.5f+.45f*kotlin.math.sin(t*6.283f)),Offset(.12f*w,.12f*h))
                drawLine(c,Offset(w*.23f,h*.12f),Offset(w*.48f,h*.12f),thin)
            }
            BubbleDesign.HYPER_RACING -> for(i in 0..7) {
                val x=w*(.09f+i*.078f)
                drawLine(if(i==(8*t).toInt()) Color.White else c,Offset(x,.16f*h),Offset(x+.05f*w,.06f*h),thin*2)
            }
        }
    }
}

@Composable
private fun PrismDashboard(design:BubbleDesign, offer:@Composable ()->Unit,
    accepted:@Composable ()->Unit, rejected:@Composable ()->Unit, rate:@Composable ()->Unit) {
    val gap=Arrangement.spacedBy(6.dp)
    val pair: @Composable ()->Unit = {
        Row(Modifier.fillMaxWidth(),horizontalArrangement=gap) {
            Box(Modifier.weight(1f)) { accepted() }
            Box(Modifier.weight(1f)) { rejected() }
        }
    }
    val trio: @Composable ()->Unit = {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if(maxWidth<250.dp) Column(verticalArrangement=gap) { pair(); rate() }
            else Row(Modifier.fillMaxWidth(),horizontalArrangement=gap) {
                Box(Modifier.weight(1f)) { accepted() }
                Box(Modifier.weight(1f)) { rejected() }
                Box(Modifier.weight(.88f)) { rate() }
            }
        }
    }
    Column(Modifier.fillMaxWidth(),verticalArrangement=gap) {
        when(design) {
            BubbleDesign.GLASSMORPHISM -> { offer(); trio() }
            BubbleDesign.NEUMORPHISM -> { pair(); offer(); rate() }
            BubbleDesign.NEON_CYBERPUNK -> { rate(); offer(); pair() }
            BubbleDesign.MATERIAL_YOU -> { offer(); pair(); rate() }
            BubbleDesign.STEALTH_OLED -> { trio(); offer() }
            BubbleDesign.HYPER_RACING -> {
                offer()
                Row(Modifier.fillMaxWidth(),horizontalArrangement=gap,verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1.35f),verticalArrangement=gap) { accepted(); rejected() }
                    Box(Modifier.weight(1f)) { rate() }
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
    onResetTenMin: (() -> Unit)? = null,
    metricMotionEnabled: Boolean = true,
    metricReplayToken: Int = 0,
    limitIdleDecorations: Boolean = false
) {

    val safeSize = bubbleSizeDp.coerceIn(48, 92)
    // R2: only decorative motion is bounded in the real compact overlay.
    // Preview callers retain their existing continuous animation behavior.
    val rankState by com.dashpilotauto.app.engine.DriverGamificationEngine.state.collectAsState()
    val prismAccount by com.dashpilotauto.app.billing.AuthManager.state.collectAsState()
    val prismLevel = if (prismAccount.isLoggedIn) prismAccount.userLevel.coerceAtLeast(1) else rankState.level
    val prismTier = com.dashpilotauto.app.engine.DriverDiamondTier.forLevel(prismLevel)
    val motionAllowed = LocalCoreMotionAllowed.current
    var idleMotionWindow by remember(hasActiveOffer, verdictSymbol, prismLevel, prismTier, motionAllowed, limitIdleDecorations) {
        mutableStateOf(true)
    }
    LaunchedEffect(hasActiveOffer, verdictSymbol, prismLevel, prismTier, motionAllowed, limitIdleDecorations) {
        if (limitIdleDecorations && !hasActiveOffer && motionAllowed) {
            delay(8_000L)
            idleMotionWindow = false
        }
    }
    val animateDecorations = motionAllowed && (!limitIdleDecorations || hasActiveOffer || idleMotionWindow)
    val metricReading: List<String>? = if (hasActiveOffer && payoutText.startsWith("$"))
        listOf<String>(payoutText, metricsText, metricReplayToken.toString()) else null
    val metricPulse = rememberBubbleMetricMotion(metricReading, metricMotionEnabled, replayToken = metricReplayToken)

    val palette = resolveBubbleStructuralStyle(design)

    val ringColor = Color(ringColorHex)

    val isLight = design == BubbleDesign.NEUMORPHISM &&
        !nightDim

    val progress =
        if (tenMinActive || tenMinPaused) {
            (tenMinRemainingSec.toFloat() / com.dashpilotauto.app.engine.CountdownEffectsManager.currentDurationSeconds.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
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

            BubbleDesign.STEALTH_OLED -> listOf(
                Color(0xFF000000),
                Color(0xFF020408)
            )

            BubbleDesign.HYPER_RACING -> listOf(
                Color(0xFF1C0A0E),
                Color(0xFF0A0405)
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



            Surface(
                shape = design.facetShape(),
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
                    PrismTrim(design, activeBorder, animateDecorations && !nightDim, Modifier.matchParentSize())
                    if (verdictSymbol != null) {
                        val shockProgress = remember { Animatable(0f) }
                        LaunchedEffect(verdictSymbol, verdictIsAccept) {
                            shockProgress.snapTo(0f)
                            shockProgress.animateTo(1f, animationSpec = tween(750, easing = LinearEasing))
                        }
                        val shockColor = if (verdictIsAccept) Color(0xFF22C55E) else Color(0xFFEF4444)
                        val shakeX = if (!verdictIsAccept) {
                            kotlin.math.sin((shockProgress.value * 24f).toDouble()).toFloat() * (1f - shockProgress.value) * 6f
                        } else 0f
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val r = (size.minDimension * 0.48f) * (0.35f + shockProgress.value * 0.65f)
                                drawCircle(
                                    color = shockColor.copy(alpha = (1f - shockProgress.value) * 0.85f),
                                    radius = r,
                                    style = Stroke(width = (3.5f * (1f - shockProgress.value * 0.6f)).dp.toPx())
                                )
                            }
                            Text(
                                text = verdictSymbol,
                                modifier = Modifier.graphicsLayer { translationX = shakeX },
                                color = if (verdictIsAccept) {
                                    if (isLight) Color(0xFF166534) else Color(0xFF4ADE80)
                                } else {
                                    if (isLight) Color(0xFFB91C1C) else Color(0xFFF87171)
                                },
                                fontSize = (safeSize * 0.48f).coerceIn(20f, 38f).sp,
                                fontWeight = FontWeight.Black
                            )
                        }

                    } else if (!hasActiveOffer && payoutText == "DP") {
                        val idleOpacity by AppPrefs.bubbleIdleOpacityFlow.collectAsState()
                        val dPrimary = Color(prismTier.primaryHex)
                        val dSecondary = Color(prismTier.secondaryHex)
                        Box(modifier = Modifier.graphicsLayer { alpha = idleOpacity }) {
                            RotatingFacetedDiamond(
                                primaryColor = dPrimary,
                                secondaryColor = dSecondary,
                                sizeDp = (safeSize * 0.71f).dp,
                                animateDecorations = animateDecorations
                            )
                        }
                    } else {

                        Box(Modifier.fillMaxWidth().prismEntrance(design,metricPulse,metricMotionEnabled && !nightDim && motionAllowed), contentAlignment=Alignment.Center) {

                            val compactPricePalette = resolveMetricPalette("PRECIO", isLight, nightDim)
                            val compactMilesPalette = resolveMetricPalette("DISTANCIA", isLight, nightDim)
                            val compactTimePalette = resolveMetricPalette("TIEMPO", isLight, nightDim)
                            val compactPriceColor = if (hasActiveOffer) {
                                animatedMetricColor(metricPulse, compactPricePalette, slotIndex = 0)
                            } else priceColor
                            val compactMilesColor = animatedMetricColor(metricPulse, compactMilesPalette, slotIndex = 1)
                            val compactTimeColor = animatedMetricColor(metricPulse, compactTimePalette, slotIndex = 2)

                            val compactFontIdx by AppPrefs.bubbleFontStyleFlow.collectAsState()
                            val compactAnimIdx by AppPrefs.bubbleAnimStyleFlow.collectAsState()
                            val amountSlot: @Composable () -> Unit = {
                            Text(
                                text = payoutText,
                                modifier = Modifier.bubbleMetricMotion(
                                    metricPulse, compactPricePalette.primary, compactPricePalette.secondary,
                                    compact = true, hero = true, nightDim = nightDim, animStyle = compactAnimIdx
                                ),
                                color = compactPriceColor,
                                style = TextStyle(
                                    fontSize = priceSize.sp,
                                    fontWeight = FontWeight.Black,
                                    fontFamily = resolveHudFontFamily(compactFontIdx),
                                    letterSpacing = resolveHudLetterSpacing(compactFontIdx),
                                    fontFeatureSettings = "tnum"
                                ),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                            }
                            val styledCompactMetrics = buildAnnotatedString {
                                val sep = if (displayMetrics.contains("·")) "·" else if (displayMetrics.contains("\n")) "\n" else null
                                if (hasActiveOffer && sep != null) {
                                    val parts = displayMetrics.split(sep, limit = 2)
                                    withStyle(SpanStyle(color = compactMilesColor, fontWeight = FontWeight.ExtraBold)) {
                                        append(parts[0])
                                    }
                                    withStyle(SpanStyle(color = metricColor)) {
                                        append(sep)
                                    }
                                    if (parts.size > 1) {
                                        withStyle(SpanStyle(color = compactTimeColor, fontWeight = FontWeight.ExtraBold)) {
                                            append(parts[1])
                                        }
                                    }
                                } else {
                                    val singleColor = when {
                                        !hasActiveOffer -> metricColor
                                        displayMetrics.contains("mi", true) -> compactMilesColor
                                        displayMetrics.contains("m", true) -> compactTimeColor
                                        else -> animatedMetricColor(metricPulse, resolveMetricPalette("$/HORA", isLight, nightDim), slotIndex = 1)
                                    }
                                    withStyle(SpanStyle(color = singleColor, fontWeight = FontWeight.Bold)) {
                                        append(displayMetrics)
                                    }
                                }
                            }

                            val detailsSlot: @Composable () -> Unit = {
                            Text(
                                text = styledCompactMetrics,
                                modifier = if (displayMetrics.isNotBlank() && displayMetrics != "Sin datos")
                                    Modifier.bubbleMetricMotion(
                                        metricPulse, compactMilesPalette.primary, compactTimePalette.primary,
                                        compact = true, nightDim = nightDim, slotIndex = 1
                                    ) else Modifier,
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
                            PrismReadout(design,activeBorder,amountSlot,detailsSlot)
                        }
                    }
                }
            }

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
            val compactDiamondColor = Color(prismTier.primaryHex)
            Surface(
                shape = if (design == BubbleDesign.GLASSMORPHISM) RoundedCornerShape(99.dp) else design.facetShape(true),
                color = Color(0xF00B172A),
                border = BorderStroke(1.5.dp, compactDiamondColor),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    RotatingFacetedDiamond(compactDiamondColor,Color(prismTier.secondaryHex),14.dp,animateDecorations && hasActiveOffer)
                    Text(
                        text = prismLevel.toString(),
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black
                    )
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
            tenMinRemainingSec.coerceIn(0, com.dashpilotauto.app.engine.CountdownEffectsManager.currentDurationSeconds.coerceAtLeast(1))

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
                com.dashpilotauto.app.engine.CountdownEffectsManager.formatDurationLabel(com.dashpilotauto.app.engine.CountdownEffectsManager.currentDurationSeconds)
        }

        val isTimerUrgent = tenMinActive && remaining in 1..10
        val timerUrgScale = if (isTimerUrgent && LocalCoreMotionAllowed.current) {
            val timerUrgInf = rememberInfiniteTransition(label = "tenMinUrgency")
            timerUrgInf.animateFloat(
            initialValue = 1.0f,
            targetValue = if (isTimerUrgent) 1.12f else 1.0f,
            animationSpec = infiniteRepeatable(tween(340, easing = LinearEasing), RepeatMode.Reverse),
            label = "timerUrgScale"
            ).value
        } else 1f
        val timerBackground = when {
            tenMinExpiredAlerting || isTimerUrgent ->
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
                if (isTimerUrgent) 1.6.dp else 1.dp,
                if (tenMinExpiredAlerting || isTimerUrgent)
                    Color(0xFFFF1744)
                else
                    ringColor.copy(
                        alpha = if (nightDim) 0.5f else 0.9f
                    )
            ),
            modifier = Modifier
                .scale(timerUrgScale)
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


private val LocalCoreMotionAllowed = compositionLocalOf { true }

@Composable
private fun rememberCoreMotionAllowed(): Boolean {
    val context = LocalContext.current
    val remoteFeatures by com.dashpilotauto.app.billing.RemoteFeatureManager.features.collectAsState()
    val policy = remember(remoteFeatures) {
        com.dashpilotauto.app.billing.RemoteFeatureManager.isFeatureEnabled("core_adaptive_motion")
    }
    val power = remember(context) { context.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager }
    var interactive by remember(power) { mutableStateOf(power?.isInteractive != false) }
    DisposableEffect(context, power) {
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                interactive = power?.isInteractive != false
            }
        }
        val filter = android.content.IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        val registered = runCatching {
            androidx.core.content.ContextCompat.registerReceiver(context, receiver, filter, androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
        }.isSuccess
        onDispose { if (registered) runCatching { context.unregisterReceiver(receiver) } }
    }
    var allowed by remember { mutableStateOf(true) }
    LaunchedEffect(context, policy, interactive) {
        if (!policy) { allowed = false; return@LaunchedEffect }
        val power = context.getSystemService(android.content.Context.POWER_SERVICE) as? android.os.PowerManager
        while (true) {
            val severe = if (android.os.Build.VERSION.SDK_INT >= 29)
                (power?.currentThermalStatus ?: 0) >= android.os.PowerManager.THERMAL_STATUS_MODERATE else false
            interactive = power?.isInteractive != false
            allowed = power?.isPowerSaveMode != true && interactive && !severe
            delay(15_000L)
        }
    }
    return allowed && policy && interactive
}

@Composable
private fun PrismMetricLayout(design:BubbleDesign, content:@Composable ()->Unit) {
    when(design) {
        BubbleDesign.STEALTH_OLED, BubbleDesign.NEON_CYBERPUNK ->
            Row(Modifier.fillMaxWidth().padding(8.dp),horizontalArrangement=Arrangement.SpaceBetween,
                verticalAlignment=Alignment.CenterVertically) { content() }
        else -> Column(Modifier.fillMaxWidth().padding(8.dp),
            horizontalAlignment=when(design) {
                BubbleDesign.HYPER_RACING -> Alignment.End
                BubbleDesign.NEUMORPHISM -> Alignment.CenterHorizontally
                else -> Alignment.Start
            }, verticalArrangement=Arrangement.spacedBy(3.dp)) { content() }
    }
}

@Composable
private fun PrismReadout(design:BubbleDesign, accent:Color, price:@Composable ()->Unit, details:@Composable ()->Unit) {
    val align=when(design) {
        BubbleDesign.STEALTH_OLED -> Alignment.Start
        BubbleDesign.HYPER_RACING -> Alignment.End
        else -> Alignment.CenterHorizontally
    }
    Column(Modifier.fillMaxWidth(),horizontalAlignment=align) {
        when(design) {
            BubbleDesign.GLASSMORPHISM -> { price(); details() }
            BubbleDesign.NEUMORPHISM -> {
                details()
                Box(Modifier.clip(RoundedCornerShape(8.dp)).background(accent.copy(alpha=.12f))) { price() }
            }
            BubbleDesign.NEON_CYBERPUNK -> {
                price()
                Spacer(Modifier.fillMaxWidth(.7f).height(1.dp).background(accent))
                details()
            }
            BubbleDesign.MATERIAL_YOU -> {
                price()
                Box(Modifier.clip(CircleShape).background(accent.copy(alpha=.18f))) { details() }
            }
            BubbleDesign.STEALTH_OLED -> { details(); price() }
            BubbleDesign.HYPER_RACING -> { Box(Modifier.rotate(-5f)) { price() }; details() }
        }
    }
}

private fun Modifier.prismEntrance(design: BubbleDesign, pulse: State<Float>, enabled:Boolean): Modifier =
    if (!enabled) this else graphicsLayer {
        val f = kotlin.math.sin(pulse.value.coerceIn(0f,1f)*3.1415927f)
        when (design) {
            BubbleDesign.GLASSMORPHISM -> translationY = -3.dp.toPx()*f
            BubbleDesign.NEUMORPHISM -> { scaleX=1f-.028f*f; scaleY=1f-.028f*f }
            BubbleDesign.NEON_CYBERPUNK -> translationX = 2.dp.toPx()*f*kotlin.math.sin(18f*pulse.value)
            BubbleDesign.MATERIAL_YOU -> { rotationZ = 1.1f*f; translationY = -2.dp.toPx()*f }
            BubbleDesign.STEALTH_OLED -> alpha = 1f-.12f*f
            BubbleDesign.HYPER_RACING -> translationX = 4.dp.toPx()*f
        }
    }

@Composable
private fun BubbleDecisionButton(
    label: String, color: Color, corner: androidx.compose.ui.unit.Dp,
    fontScale: Float, buttonScale: Float, modifier: Modifier, onClick: () -> Unit
) {
    Surface(onClick = onClick, color = color, shape = RoundedCornerShape(corner), modifier = modifier) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = scaledDp(9f, buttonScale))) {
            Text(label, color = Color.White, fontSize = scaledSp(12f, fontScale), fontWeight = FontWeight.Bold)
        }
    }
}
