package com.dashpilotauto.app.ui

import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BubbleChart
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.util.DashPilotAdvancedStore
import com.dashpilotauto.app.data.AppThemeStyle
import com.dashpilotauto.app.service.BubbleDesign
import com.dashpilotauto.app.service.BubbleProOfferCard
import com.dashpilotauto.app.data.BubbleLiveOfferState
import com.dashpilotauto.app.engine.BubbleHudConfig
import com.dashpilotauto.app.engine.BubbleRuntimeDiagnostics
import com.dashpilotauto.app.engine.BubbleOfferTelemetry
import com.dashpilotauto.app.engine.CompactMetricMode
import com.dashpilotauto.app.service.UnTimeCircleTenMinBubble
import com.dashpilotauto.app.data.BubbleExpandEffect
import com.dashpilotauto.app.voice.VoiceCommandEngine
import java.util.Locale

private val previewHandler = Handler(Looper.getMainLooper())
private var activePreviewGenerator: ToneGenerator? = null

private fun playPreviewSequence(streamType: Int, volume: Int, steps: List<Pair<Int, Long>>) {
    previewHandler.removeCallbacksAndMessages(null)
    runCatching { activePreviewGenerator?.release() }
    val tg = runCatching { ToneGenerator(streamType, volume) }.getOrNull() ?: return
    activePreviewGenerator = tg
    var elapsed = 0L
    steps.forEachIndexed { idx, (tone, durationMs) ->
        previewHandler.postDelayed({
            runCatching { tg.startTone(tone, durationMs.toInt()) }
        }, elapsed)
        elapsed += durationMs + 45L
        if (idx == steps.lastIndex) {
            previewHandler.postDelayed({
                runCatching { tg.release() }
                if (activePreviewGenerator === tg) activePreviewGenerator = null
            }, elapsed + 90L)
        }
    }
}

private fun previewBubbleTone(isAccept: Boolean, style: Int) {
    if (isAccept) {
        when (style) {
            1 -> playPreviewSequence(AudioManager.STREAM_NOTIFICATION, 85, listOf(ToneGenerator.TONE_PROP_BEEP2 to 180L))
            2 -> playPreviewSequence(AudioManager.STREAM_NOTIFICATION, 85, listOf(ToneGenerator.TONE_PROP_ACK to 120L))
            else -> playPreviewSequence(
                AudioManager.STREAM_NOTIFICATION,
                85,
                listOf(ToneGenerator.TONE_PROP_BEEP to 110L, ToneGenerator.TONE_PROP_ACK to 150L)
            )
        }
    } else {
        when (style) {
            1 -> playPreviewSequence(
                AudioManager.STREAM_NOTIFICATION,
                85,
                listOf(ToneGenerator.TONE_PROP_NACK to 140L, ToneGenerator.TONE_PROP_NACK to 140L)
            )
            2 -> playPreviewSequence(
                AudioManager.STREAM_NOTIFICATION,
                85,
                listOf(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD to 160L)
            )
            else -> playPreviewSequence(AudioManager.STREAM_NOTIFICATION, 85, listOf(ToneGenerator.TONE_PROP_NACK to 200L))
        }
    }
}

private fun previewTenMinTone() {
    playPreviewSequence(
        AudioManager.STREAM_ALARM,
        90,
        listOf(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD to 180L, ToneGenerator.TONE_PROP_BEEP2 to 180L)
    )
}

// BUBBLE_TIMING_PRO_1
// BUBBLE_IDLE_NO_EXPAND_V1
private fun formatCollapseLabel(sec: Int): String = when (sec) {
    AppPrefs.BUBBLE_COLLAPSE_NO_EXPAND -> "No expandir"
    AppPrefs.BUBBLE_COLLAPSE_NEVER -> "Nunca"
    else -> "${sec}s"
}

@Composable
private fun BubbleCollapseChooser(
    label: String,
    current: Int,
    offerMode: Boolean,
    theme: AppThemeStyle,
    onSelected: (Int) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    val choices = (AppPrefs.bubbleCollapsePresets(true) + AppPrefs.BUBBLE_COLLAPSE_NO_EXPAND).distinct()
    val shown = current
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = theme.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Box {
            OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
                Text(formatCollapseLabel(shown) + "  ▾", color = theme.textPrimary)
            }
            DropdownMenu(
                expanded = open,
                onDismissRequest = { open = false },
                modifier = Modifier.heightIn(max = 360.dp)
            ) {
                choices.forEach { value ->
                    DropdownMenuItem(
                        text = { Text(formatCollapseLabel(value) + if (shown == value) "  ✓" else "") },
                        onClick = {
                            open = false
                            onSelected(value)
                        }
                    )
                }
            }
        }
        Text(
            if (offerMode) "No expandir: permanece minimizada al llegar ofertas. Puedes abrirla manualmente."
            else "No expandir: minimiza al entrar en espera. Puedes abrirla manualmente.",
            color = theme.textSecondary, fontSize = 11.sp
        )
    }
}

@Composable
private fun BubbleSectionCard(
    theme: AppThemeStyle,
    title: String,
    accent: Color,
    icon: ImageVector? = null,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
        shape = RoundedCornerShape(theme.cardCornerDp.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.5.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(theme.cardCornerDp.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (icon != null) Icon(icon, contentDescription = null, tint = accent)
                    Text(title, color = theme.textPrimary, fontWeight = FontWeight.Black, fontSize = 15.sp)
                }
                trailing?.invoke()
            }
            HorizontalDivider(color = theme.borderColor.copy(alpha = 0.4f))
            content()
        }
    }
}

@Composable
fun BubbleTabSection(theme: AppThemeStyle? = null) {
    val context = LocalContext.current
    val flowTheme by AppPrefs.themeStyleFlow.collectAsState()
    val uiTheme = theme ?: flowTheme
    val selectedEffect by AppPrefs.bubbleEffectFlow.collectAsState()
    val bFeatures by VoiceCommandEngine.bubbleFeatures.collectAsState()
    val silentMic by VoiceCommandEngine.silentMicEnabled.collectAsState()

    val silentAll by AppPrefs.bubbleSilentAllFlow.collectAsState()
    val compactIdleMode by AppPrefs.bubbleCompactIdleModeFlow.collectAsState()
    val microHudEnabled by AppPrefs.microHudEnabledFlow.collectAsState()
    val collapseOfferSec by AppPrefs.bubbleCollapseOfferSecFlow.collectAsState()
    val collapseIdleSec by AppPrefs.bubbleCollapseIdleSecFlow.collectAsState()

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

    var showTime by remember { mutableStateOf(AppPrefs.isBubbleShowTimeEnabled(context)) }
    var showDpm by remember { mutableStateOf(AppPrefs.isBubbleShowDpmEnabled(context)) }
    var showMpm by remember { mutableStateOf(AppPrefs.isBubbleShowMpmEnabled(context)) }
    var showCustomer by remember { mutableStateOf(AppPrefs.isBubbleShowCustomerEnabled(context)) }

    var cmdQuickMsg by remember { mutableStateOf(AppPrefs.isBubbleCmdQuickMsgEnabled(context)) }
    var cmdAccept by remember { mutableStateOf(AppPrefs.isBubbleCmdAcceptEnabled(context)) }
    var cmdReject by remember { mutableStateOf(AppPrefs.isBubbleCmdRejectEnabled(context)) }
    var cmdSaveSnap by remember { mutableStateOf(AppPrefs.isBubbleCmdSaveSnapEnabled(context)) }
    var cmdScanNow by remember { mutableStateOf(AppPrefs.isBubbleCmdScanNowEnabled(context)) }
    var miniBarOn by remember { mutableStateOf(AppPrefs.isBubbleMiniBarEnabled(context)) }
    var closeBtnOn by remember { mutableStateOf(AppPrefs.isBubbleCloseBtnEnabled(context)) }
    var cmdPause5m by remember { mutableStateOf(AppPrefs.isBubbleCmdPause5mEnabled(context)) }
    var cmdGas15 by remember { mutableStateOf(AppPrefs.isBubbleCmdGas15Enabled(context)) }
    var cmdVoice by remember { mutableStateOf(AppPrefs.isBubbleCmdVoiceEnabled(context)) }
    var cmdColdZone by remember { mutableStateOf(AppPrefs.isBubbleCmdColdZoneEnabled(context)) }
    var cmdCopyAll by remember { mutableStateOf(AppPrefs.isBubbleCmdCopyAllEnabled(context)) }
    var cmdOpenApp by remember { mutableStateOf(AppPrefs.isBubbleCmdOpenAppEnabled(context)) }

    val acceptStyles = listOf(0 to "Doble ascendente", 1 to "Campana suave", 2 to "Pulso rápido")
    val rejectStyles = listOf(0 to "Grave descendente", 1 to "Doble grave", 2 to "Alerta corta")

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BubbleSectionCard(uiTheme, "Controles Rápidos de Voz y Silencio", uiTheme.primaryAccent) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Comandos de voz en burbuja", color = uiTheme.textPrimary, fontSize = 12.sp)
                ThemedSwitch(
                    checked = bFeatures.voiceCommandsEnabled,
                    onCheckedChange = { v ->
                        VoiceCommandEngine.updateBubbleFeatures(context, bFeatures.copy(voiceCommandsEnabled = v))
                        AppPrefs.notifyBubbleConfigChanged()
                    },
                    theme = uiTheme
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Micrófono silencioso (sin pitido)", color = uiTheme.textPrimary, fontSize = 12.sp)
                ThemedSwitch(
                    checked = silentMic,
                    onCheckedChange = { v ->
                        VoiceCommandEngine.setSilentMicEnabled(context, v)
                        AppPrefs.notifyBubbleConfigChanged()
                    },
                    theme = uiTheme
                )
            }
            BubbleIndividualSwitch("Silencio total (apaga AutoVoz y tonos en burbuja)", silentAll, uiTheme) { v ->
                AppPrefs.setBubbleSilentAll(context, v)
                AppPrefs.notifyBubbleConfigChanged()
            }
        }

        BubbleSectionCard(uiTheme, "Auto-Ocultado por Contexto y Modo 1 Mano", uiTheme.secondaryAccent, Icons.Rounded.Timer) {
            BubbleCollapseChooser("Auto-ocultar con OFERTA activa", collapseOfferSec, true, uiTheme) { value ->
                AppPrefs.setBubbleCollapseOfferSec(context, value)
                AppPrefs.setBubbleAutoExpandOnOfferEnabled(context, value != AppPrefs.BUBBLE_COLLAPSE_NO_EXPAND)
                if (value == AppPrefs.BUBBLE_COLLAPSE_NO_EXPAND) AppPrefs.setBubbleExpanded(false)
                AppPrefs.notifyBubbleConfigChanged()
            }
            BubbleCollapseChooser("Auto-ocultar en ESPERA (sin oferta)", collapseIdleSec, false, uiTheme) { value ->
                AppPrefs.setBubbleCollapseIdleSec(context, value)
                AppPrefs.notifyBubbleConfigChanged()
            }
            BubbleIndividualSwitch("Modo compacto en espera (oculta extras sin oferta)", compactIdleMode, uiTheme) { v ->
                AppPrefs.setBubbleCompactIdleMode(context, v)
                AppPrefs.notifyBubbleConfigChanged()
            }
        }

        BubbleSectionCard(uiTheme, "Sonidos de Autoclick y 10 Minutos", uiTheme.primaryAccent, Icons.Rounded.VolumeUp) {
            Text(
                "Los sonidos de aceptada y rechazada suenan al ejecutar el autoclick solo cuando AutoVoz está apagado para no interferir.",
                color = uiTheme.textSecondary, fontSize = 11.sp
            )
            BubbleIndividualSwitch("Sonido al ACEPTAR (solo con AutoVoz apagado)", acceptSoundEnabled, uiTheme) { next ->
                AppPrefs.setBubbleAcceptSoundEnabled(context, next); AppPrefs.notifyBubbleConfigChanged()
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                acceptStyles.forEach { (styleId, styleLabel) ->
                    val active = acceptSoundStyle == styleId
                    Surface(
                        onClick = { AppPrefs.setBubbleAcceptSoundStyle(context, styleId); AppPrefs.notifyBubbleConfigChanged(); previewBubbleTone(true, styleId) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (active) Color(0xFF14532D) else uiTheme.elevatedSurface,
                        border = BorderStroke(1.dp, if (active) Color(0xFF22C55E) else uiTheme.borderColor),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 7.dp, horizontal = 4.dp)) {
                            Text(styleLabel, color = if (active) Color(0xFF86EFAC) else uiTheme.textPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
                Surface(onClick = { previewBubbleTone(true, acceptSoundStyle) }, shape = RoundedCornerShape(10.dp), color = uiTheme.primaryAccent) {
                    Text("Probar ✓", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp))
                }
            }
            BubbleIndividualSwitch("Sonido al RECHAZAR (solo con AutoVoz apagado)", rejectSoundEnabled, uiTheme) { next ->
                AppPrefs.setBubbleRejectSoundEnabled(context, next); AppPrefs.notifyBubbleConfigChanged()
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                rejectStyles.forEach { (styleId, styleLabel) ->
                    val active = rejectSoundStyle == styleId
                    Surface(
                        onClick = { AppPrefs.setBubbleRejectSoundStyle(context, styleId); AppPrefs.notifyBubbleConfigChanged(); previewBubbleTone(false, styleId) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (active) Color(0xFF7F1D1D) else uiTheme.elevatedSurface,
                        border = BorderStroke(1.dp, if (active) Color(0xFFEF4444) else uiTheme.borderColor),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 7.dp, horizontal = 4.dp)) {
                            Text(styleLabel, color = if (active) Color(0xFFFCA5A5) else uiTheme.textPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
                Surface(onClick = { previewBubbleTone(false, rejectSoundStyle) }, shape = RoundedCornerShape(10.dp), color = uiTheme.primaryAccent) {
                    Text("Probar ✕", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp))
                }
            }
            HorizontalDivider(color = uiTheme.borderColor.copy(alpha = 0.4f))
            Text(
                "Smart Timer PRO",
                color = uiTheme.textPrimary,
                fontWeight = FontWeight.Black,
                fontSize = 15.sp
            )

            Text(
                "Toca el temporizador para iniciar, pausar " +
                    "o continuar. Mantener pulsado lo reinicia. " +
                    "La cuenta se conserva al cerrar la burbuja.",
                color = uiTheme.textSecondary,
                fontSize = 12.sp
            )

            
            val cdCtx = androidx.compose.ui.platform.LocalContext.current
            val cdDurationSec by com.dashpilotauto.app.engine.CountdownEffectsManager.durationSecondsFlow.collectAsState()
            var cdStartSound by remember { mutableStateOf(com.dashpilotauto.app.engine.CountdownEffectsManager.isStartSoundEnabled(cdCtx)) }
            LaunchedEffect(Unit) {
                com.dashpilotauto.app.engine.CountdownEffectsManager.init(cdCtx)
            }

            BubbleScaleAdjusterRow(
                "Duración de cuenta regresiva",
                com.dashpilotauto.app.engine.CountdownEffectsManager.formatDurationLabel(cdDurationSec),
                uiTheme,
                onStepDown = {
                    val step = if (cdDurationSec > 60) 60 else 15
                    com.dashpilotauto.app.engine.CountdownEffectsManager.setDurationSeconds(cdCtx, cdDurationSec - step)
                },
                onStepUp = {
                    val step = if (cdDurationSec >= 60) 60 else 15
                    com.dashpilotauto.app.engine.CountdownEffectsManager.setDurationSeconds(cdCtx, cdDurationSec + step)
                }
            )
            androidx.compose.foundation.layout.Row(
                modifier = androidx.compose.ui.Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)
            ) {
                listOf(180 to "3m", 300 to "5m", 600 to "10m", 900 to "15m", 1200 to "20m").forEach { (secVal, lbl) ->
                    val selected = cdDurationSec == secVal
                    androidx.compose.material3.Surface(
                        color = if (selected) uiTheme.secondaryAccent.copy(alpha = 0.25f) else androidx.compose.ui.graphics.Color(0xFF1E293B),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (selected) uiTheme.secondaryAccent else androidx.compose.ui.graphics.Color(0xFF334155)
                        ),
                        modifier = androidx.compose.ui.Modifier
                            .weight(1f)
                            .clickable {
                                com.dashpilotauto.app.engine.CountdownEffectsManager.setDurationSeconds(cdCtx, secVal)
                            }
                    ) {
                        Text(
                            text = lbl,
                            color = if (selected) uiTheme.secondaryAccent else androidx.compose.ui.graphics.Color.White,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = androidx.compose.ui.Modifier.padding(vertical = 6.dp)
                        )
                    }
                }
            }
            BubbleIndividualSwitch("Sonido al activar cuenta regresiva", cdStartSound, uiTheme) { next ->
                cdStartSound = next
                com.dashpilotauto.app.engine.CountdownEffectsManager.setStartSoundEnabled(cdCtx, next)
                if (next) com.dashpilotauto.app.engine.CountdownEffectsManager.playStartSound(cdCtx)
            }
            
            BubbleIndividualSwitch("Sonido al terminar los 10 minutos", tenMinAlarmEnabled, uiTheme) { next ->
                AppPrefs.setBubbleTenMinAlarmEnabled(context, next); AppPrefs.notifyBubbleConfigChanged()
            }
            BubbleIndividualSwitch("Repetir alarma hasta tres veces", tenMinLoopForever, uiTheme) { next ->
                AppPrefs.setBubbleTenMinLoopForever(context, next); AppPrefs.notifyBubbleConfigChanged()
            }
            BubbleScaleAdjusterRow("Repetir aviso de 10 min cada", "${tenMinRepeatSec}s", uiTheme,
                onStepDown = { AppPrefs.setBubbleTenMinRepeatIntervalSec(context, tenMinRepeatSec - 1); AppPrefs.notifyBubbleConfigChanged() },
                onStepUp = { AppPrefs.setBubbleTenMinRepeatIntervalSec(context, tenMinRepeatSec + 1); AppPrefs.notifyBubbleConfigChanged() })
            Surface(
                onClick = { previewTenMinTone() },
                shape = RoundedCornerShape(10.dp),
                color = uiTheme.elevatedSurface,
                border = BorderStroke(1.dp, uiTheme.secondaryAccent),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp)) {
                    Text("Probar sonido de fin de 10 minutos", color = uiTheme.secondaryAccent, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        BubbleSectionCard(
            uiTheme, "Tamaños y Bloque Rápido", uiTheme.primaryAccent, Icons.Rounded.FormatSize,
            trailing = {
                TextButton(onClick = {
                    AppPrefs.setBubbleButtonScale(context, 1.0f); AppPrefs.setBubbleCardScale(context, 1.0f)
                    AppPrefs.setBubbleFontScale(context, 1.0f); AppPrefs.setBubbleExpandedWidthDp(context, 320)
                    AppPrefs.setBubbleQuickControlsExpanded(context, true); AppPrefs.setBubbleCollapseOfferSec(context, 15)
                    AppPrefs.setBubbleCollapseIdleSec(context, 10); AppPrefs.setBubbleCompactIdleMode(context, false)
                    AppPrefs.setBubbleSilentAll(context, false); AppPrefs.notifyBubbleConfigChanged()
                }) { Text("Restablecer", color = uiTheme.secondaryAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            }
        ) {
            BubbleIndividualSwitch("Mostrar 4 controles (Tiempo, AutoVoz, Pausar, Lista Negra)", quickControlsExpanded, uiTheme) { nextExp ->
                AppPrefs.setBubbleQuickControlsExpanded(context, nextExp); AppPrefs.notifyBubbleConfigChanged()
            }
            BubbleScaleAdjusterRow("Tamaño de botones del panel", String.format(Locale.US, "%.2fx", buttonScale), uiTheme,
                onStepDown = { AppPrefs.setBubbleButtonScale(context, buttonScale - 0.05f); AppPrefs.notifyBubbleConfigChanged() },
                onStepUp = { AppPrefs.setBubbleButtonScale(context, buttonScale + 0.05f); AppPrefs.notifyBubbleConfigChanged() })
            BubbleScaleAdjusterRow("Tamaño de tarjetas del panel", String.format(Locale.US, "%.2fx", cardScale), uiTheme,
                onStepDown = { AppPrefs.setBubbleCardScale(context, cardScale - 0.05f); AppPrefs.notifyBubbleConfigChanged() },
                onStepUp = { AppPrefs.setBubbleCardScale(context, cardScale + 0.05f); AppPrefs.notifyBubbleConfigChanged() })
            BubbleScaleAdjusterRow("Tamaño de letras (opciones y panel)", String.format(Locale.US, "%.2fx", fontScale), uiTheme,
                onStepDown = { AppPrefs.setBubbleFontScale(context, fontScale - 0.05f); AppPrefs.notifyBubbleConfigChanged() },
                onStepUp = { AppPrefs.setBubbleFontScale(context, fontScale + 0.05f); AppPrefs.notifyBubbleConfigChanged() })
            BubbleScaleAdjusterRow("Ancho del panel extendido", "${expandedWidthDp}dp", uiTheme,
                onStepDown = { AppPrefs.setBubbleExpandedWidthDp(context, expandedWidthDp - 15); AppPrefs.notifyBubbleConfigChanged() },
                onStepUp = { AppPrefs.setBubbleExpandedWidthDp(context, expandedWidthDp + 15); AppPrefs.notifyBubbleConfigChanged() })
        }

        BubbleDesignModelSelectorCard()
        BubbleAnimStyleSelectorCard(uiTheme)
        BubbleTypographyAndEffectsCard(uiTheme)
        BubbleIdleOpacityCard(uiTheme)
        TenMinRingColorSelectorCard()

        BubbleSectionCard(uiTheme, "Datos Visibles en la Burbuja", uiTheme.primaryAccent, Icons.Rounded.BubbleChart) {
            BubbleIndividualSwitch("HUD adicional de tarifa por hora", microHudEnabled, uiTheme) {
                AppPrefs.setMicroHudEnabled(context, it)
            }
            Text("Solo aparece con una oferta pendiente y la burbuja minimizada.", color = uiTheme.textSecondary, fontSize = 11.sp)
            BubbleIndividualSwitch("Mostrar tiempo (min)", showTime, uiTheme) { showTime = it; AppPrefs.setBubbleShowTimeEnabled(context, it); AppPrefs.notifyBubbleConfigChanged() }
            BubbleIndividualSwitch("Mostrar precio por milla ($/mi)", showDpm, uiTheme) { showDpm = it; AppPrefs.setBubbleShowDpmEnabled(context, it); AppPrefs.notifyBubbleConfigChanged() }
            BubbleIndividualSwitch("Mostrar minutos por milla (min/mi)", showMpm, uiTheme) { showMpm = it; AppPrefs.setBubbleShowMpmEnabled(context, it); AppPrefs.notifyBubbleConfigChanged() }
            BubbleIndividualSwitch("Mostrar cliente y datos de entrega", showCustomer, uiTheme) { showCustomer = it; AppPrefs.setBubbleShowCustomerEnabled(context, it); AppPrefs.notifyBubbleConfigChanged() }
        }

        BubbleHudCustomizationCard(uiTheme)

        BubbleHealthMonitorCard(uiTheme)

        BubbleSectionCard(uiTheme, "Comandos Ejecutables desde la Burbuja", uiTheme.secondaryAccent, Icons.Rounded.Tune) {
            BubbleIndividualSwitch("Comando: Mensaje Rápido", cmdQuickMsg, uiTheme) { cmdQuickMsg = it; AppPrefs.setBubbleCmdQuickMsgEnabled(context, it); AppPrefs.notifyBubbleConfigChanged() }
            BubbleIndividualSwitch("Comando: Aceptar orden", cmdAccept, uiTheme) { cmdAccept = it; AppPrefs.setBubbleCmdAcceptEnabled(context, it); AppPrefs.notifyBubbleConfigChanged() }
            BubbleIndividualSwitch("Comando: Rechazar orden", cmdReject, uiTheme) { cmdReject = it; AppPrefs.setBubbleCmdRejectEnabled(context, it); AppPrefs.notifyBubbleConfigChanged() }
            BubbleIndividualSwitch("Comando: Guardar lectura", cmdSaveSnap, uiTheme) { cmdSaveSnap = it; AppPrefs.setBubbleCmdSaveSnapEnabled(context, it); AppPrefs.notifyBubbleConfigChanged() }
            BubbleIndividualSwitch("Comando: Escanear pantalla ahora", cmdScanNow, uiTheme) { cmdScanNow = it; AppPrefs.setBubbleCmdScanNowEnabled(context, it); AppPrefs.notifyBubbleConfigChanged() }
            BubbleIndividualSwitch("Barra diminuta alrededor de la burbuja", miniBarOn, uiTheme) { miniBarOn = it; AppPrefs.setBubbleMiniBarEnabled(context, it); AppPrefs.notifyBubbleConfigChanged() }
            BubbleIndividualSwitch("Botón X para quitar burbuja de pantalla", closeBtnOn, uiTheme) { closeBtnOn = it; AppPrefs.setBubbleCloseBtnEnabled(context, it); AppPrefs.notifyBubbleConfigChanged() }
            BubbleIndividualSwitch("Botón: Pausa rápida 5 min", cmdPause5m, uiTheme) { cmdPause5m = it; AppPrefs.setBubbleCmdPause5mEnabled(context, it); AppPrefs.notifyBubbleConfigChanged() }
            BubbleIndividualSwitch("Botón: Registrar +$15 Gas", cmdGas15, uiTheme) { cmdGas15 = it; AppPrefs.setBubbleCmdGas15Enabled(context, it); AppPrefs.notifyBubbleConfigChanged() }
            BubbleIndividualSwitch("Botón: Comandos de Voz (Mic)", cmdVoice, uiTheme) { cmdVoice = it; AppPrefs.setBubbleCmdVoiceEnabled(context, it); AppPrefs.notifyBubbleConfigChanged() }
            BubbleIndividualSwitch("Botón: Reiniciar Zona Fría", cmdColdZone, uiTheme) { cmdColdZone = it; AppPrefs.setBubbleCmdColdZoneEnabled(context, it); AppPrefs.notifyBubbleConfigChanged() }
            BubbleIndividualSwitch("Botón: Copiar Todo", cmdCopyAll, uiTheme) { cmdCopyAll = it; AppPrefs.setBubbleCmdCopyAllEnabled(context, it); AppPrefs.notifyBubbleConfigChanged() }
            BubbleIndividualSwitch("Botón: Abrir App principal", cmdOpenApp, uiTheme) { cmdOpenApp = it; AppPrefs.setBubbleCmdOpenAppEnabled(context, it); AppPrefs.notifyBubbleConfigChanged() }
        }

        BubbleSectionCard(uiTheme, "Efecto de Desplegamiento", uiTheme.borderColor) {
        BubbleExpandEffect.entries.forEach { effect ->
                val active = selectedEffect == effect
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { AppPrefs.setBubbleExpandEffect(context, effect); AppPrefs.notifyBubbleConfigChanged() }.padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(effect.title, color = uiTheme.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text(effect.description, color = uiTheme.textSecondary, fontSize = 11.sp)
                    }
                    RadioButton(selected = active, onClick = { AppPrefs.setBubbleExpandEffect(context, effect); AppPrefs.notifyBubbleConfigChanged() })
                }
            }
        }
    }
}

@Composable
private fun BubbleScaleAdjusterRow(label: String, valueText: String, theme: AppThemeStyle, onStepDown: () -> Unit, onStepUp: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(label, color = theme.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            Text(valueText, color = theme.secondaryAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = RoundedCornerShape(10.dp), color = theme.elevatedSurface, border = BorderStroke(1.dp, theme.borderColor), modifier = Modifier.size(34.dp).clickable { onStepDown() }) {
                Box(contentAlignment = Alignment.Center) { Text("−", color = theme.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Black) }
            }
            Surface(shape = RoundedCornerShape(10.dp), color = theme.primaryAccent, border = BorderStroke(1.dp, theme.secondaryAccent), modifier = Modifier.size(34.dp).clickable { onStepUp() }) {
                Box(contentAlignment = Alignment.Center) { Text("+", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black) }
            }
        }
    }
}

@Composable
private fun BubbleDesignModelSelectorCard() {
    val context = LocalContext.current
    val flowTheme by AppPrefs.themeStyleFlow.collectAsState()
    val selectedIdx = AppPrefs.bubbleThemeIndex

    val previewConfigVersion =
        AppPrefs.bubbleConfigVersion

    val previewPrivacy =
        remember(previewConfigVersion) {
            AppPrefs.isBubblePrivacyModeEnabled(
                context
            )
        }

    val previewHudConfig =
        remember(previewConfigVersion) {
            AppPrefs.getBubbleHudConfig(context)
        }

    val previewShowTime =
        remember(previewConfigVersion) {
            AppPrefs.isBubbleShowTimeEnabled(context)
        }

    val previewShowDpm =
        remember(previewConfigVersion) {
            AppPrefs.isBubbleShowDpmEnabled(context)
        }

    val previewShowMpm =
        remember(previewConfigVersion) {
            AppPrefs.isBubbleShowMpmEnabled(context)
        }

    val previewTelemetry = remember {
        BubbleOfferTelemetry.from(
            BubbleLiveOfferState(
                hasOffer = true,
                payout = 14.50,
                miles = 4.0,
                minutes = 20
            )
        )
    }

    val previewRing by AppPrefs.tenMinRingColorHex.collectAsState()

    var metricReplayToken by remember { mutableStateOf(0) }
    var previewOffer by remember {
        mutableStateOf(true)
    }

    var previewTimer by remember {
        mutableStateOf(false)
    }

    var previewNight by remember {
        mutableStateOf(false)
    }

    var automaticNightGuard by remember {
        mutableStateOf(
            DashPilotAdvancedStore.isNightGlareGuardEnabled(
                context
            )
        )
    }

    val previewDesign = when (selectedIdx) {
        1 -> BubbleDesign.NEUMORPHISM
        2 -> BubbleDesign.NEON_CYBERPUNK
        3 -> BubbleDesign.MATERIAL_YOU
        4 -> BubbleDesign.STEALTH_OLED
        5 -> BubbleDesign.HYPER_RACING
        else -> BubbleDesign.GLASSMORPHISM
    }
    val previews = listOf(
        Triple("Glassmorphism (Clásico)", 0, Brush.horizontalGradient(listOf(Color(0xFF0F172A), Color(0xFF0284C7)))),
        Triple("Neumorphism (Ejecutivo)", 1, Brush.horizontalGradient(listOf(Color(0xFFE2E8F0), Color(0xFF94A3B8)))),
        Triple("Cyberpunk (HUD Táctico)", 2, Brush.horizontalGradient(listOf(Color(0xFF1E0B36), Color(0xFF00E5FF)))),
        Triple("Material You (Dock)", 3, Brush.horizontalGradient(listOf(Color(0xFF064E3B), Color(0xFF34D399)))),
        Triple("Stealth OLED (AMOLED)", 4, Brush.horizontalGradient(listOf(Color(0xFF000000), Color(0xFF00E5FF)))),
        Triple("Hyper Racing (Turbo)", 5, Brush.horizontalGradient(listOf(Color(0xFF450A0A), Color(0xFFFACC15))))
    )

    Card(
        colors = CardDefaults.cardColors(containerColor = flowTheme.cardSurface),
        shape = RoundedCornerShape(flowTheme.cardCornerDp.dp),
        modifier = Modifier.fillMaxWidth().border(flowTheme.borderWidthDp.dp, flowTheme.borderColor, RoundedCornerShape(flowTheme.cardCornerDp.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Diseño Estructural de la Burbuja", color = flowTheme.textPrimary, fontWeight = FontWeight.Black, fontSize = 15.sp)
            Surface(
                color = flowTheme.elevatedSurface,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalAlignment =
                        Alignment.CenterHorizontally,
                    verticalArrangement =
                        Arrangement.spacedBy(8.dp)
                ) {

                    Text(
                        "Vista previa PRO",
                        color = flowTheme.textPrimary,
                        fontWeight = FontWeight.Bold
                    )

                    UnTimeCircleTenMinBubble(
                        payoutText =
                            if (previewOffer) "$14.50" else "DP",
                        metricsText =
                            if (previewOffer) {
                                previewHudConfig.compactText(
                                    previewTelemetry,
                                    previewShowTime
                                )
                            } else {
                                "En espera"
                            },
                        hasActiveOffer = previewOffer,
                        metricReplayToken = metricReplayToken,
                        verdictSymbol = null,
                        verdictIsAccept = true,
                        tenMinActive = previewTimer,
                        tenMinRemainingSec = 504,
                        ringColorHex = previewRing,
                        bubbleSizeDp = 80,
                        showCloseBadge = false,
                        design = previewDesign,
                        nightDim = previewNight,
                        onToggleExpand = {
                            previewOffer = !previewOffer
                        },
                        onToggleTenMin = {
                            previewTimer = !previewTimer
                        }
                    )

                    TextButton(onClick = { previewOffer = true; metricReplayToken++ }) {
                        Text("Repetir rebote y flotación", color = flowTheme.textPrimary)
                    }
                    if (!android.animation.ValueAnimator.areAnimatorsEnabled()) {
                        Text("Android tiene las animaciones desactivadas.", color = flowTheme.textSecondary)
                    }
                    Text(
                        "Toca la muestra para alternar oferta y espera. " +
                            "El temporizador es una vista de ejemplo.",
                        color = flowTheme.textSecondary,
                        fontSize = 11.sp
                    )

                    Row(
                        verticalAlignment =
                            Alignment.CenterVertically
                    ) {
                        Text(
                            "Simular vista nocturna",
                            color = flowTheme.textPrimary,
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f)
                        )

                        Switch(
                            checked = previewNight,
                            onCheckedChange = {
                                previewNight = it
                            }
                        )
                    }
                }
            }

            Surface(
                color = flowTheme.elevatedSurface,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement =
                        Arrangement.spacedBy(6.dp)
                ) {

                    Row(
                        verticalAlignment =
                            Alignment.CenterVertically
                    ) {

                        Column(
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                "Modo nocturno automatico",
                                color = flowTheme.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )

                            Text(
                                "Activo entre 8 PM y 6 AM",
                                color = flowTheme.textSecondary,
                                fontSize = 11.sp
                            )
                        }

                        Switch(
                            checked = automaticNightGuard,
                            onCheckedChange = { enabled ->

                                automaticNightGuard = enabled

                                DashPilotAdvancedStore
                                    .setNightGlareGuardEnabled(
                                        context,
                                        enabled
                                    )

                                AppPrefs
                                    .notifyBubbleConfigChanged()
                            }
                        )
                    }

                    Text(
                        if (automaticNightGuard) {
                            "El brillo se reduce durante la noche."
                        } else {
                            "Se conserva el estilo seleccionado " +
                                "sin ajuste nocturno."
                        },
                        color = flowTheme.textSecondary,
                        fontSize = 11.sp
                    )
                }
            }

            var showExpandedPreview by remember {
                mutableStateOf(false)
            }

            OutlinedButton(
                onClick = {
                    showExpandedPreview =
                        !showExpandedPreview
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (showExpandedPreview) {
                        "Ocultar panel expandido PRO"
                    } else {
                        "Vista previa del panel expandido PRO"
                    },
                    color = flowTheme.textPrimary
                )
            }

            if (showExpandedPreview) {

                Text(
                    "Oferta de ejemplo. Solo vista previa.",
                    color = flowTheme.textSecondary,
                    fontSize = 11.sp
                )

                TextButton(onClick = { metricReplayToken++ }) {
                    Text("Repetir rebote y flotación del panel", color = flowTheme.textPrimary)
                }

                BubbleProOfferCard(
                    state = BubbleLiveOfferState(
                        hasOffer = true,
                        merchant = "Restaurante de prueba",
                        payout = 14.50,
                        miles = 4.0,
                        minutes = 20
                    ),
                    design = previewDesign,
                    nightDim = previewNight,
                    showTime = previewShowTime,
                    showDpm = previewShowDpm,
                    showMpm = previewShowMpm,
                    hudConfig = previewHudConfig,
                    privacyMode = previewPrivacy,
                    metricReplayToken = metricReplayToken
                )
            }

            previews.chunked(2).forEach { rowOpts ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rowOpts.forEach { (label, idx, brush) ->
                        val active = selectedIdx == idx
                        Surface(
                            onClick = { AppPrefs.saveBubbleThemeIndex(context, idx) },
                            shape = RoundedCornerShape(12.dp),
                            color = Color.Transparent,
                            modifier = Modifier.weight(1f).background(brush, RoundedCornerShape(12.dp)).border(
                                if (active) 2.dp else 1.dp,
                                if (active) Color(0xFFFDE047) else flowTheme.borderColor.copy(alpha = 0.5f),
                                RoundedCornerShape(12.dp)
                            )
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp)) {
                                Text(label, color = if (idx == 1) Color(0xFF0F172A) else Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BubbleIndividualSwitch(label: String, checked: Boolean, theme: AppThemeStyle, onCheckedChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().clickable { onCheckedChange(!checked) }.padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = theme.textPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f).padding(end = 8.dp))
        ThemedSwitch(checked = checked, onCheckedChange = onCheckedChange, theme = theme)
    }
}

@Composable
fun TenMinRingColorSelectorCard() {
    val ctx = LocalContext.current
    val selectedHex by AppPrefs.tenMinRingColorHex.collectAsState()
    val colors = listOf(0xFFFBBF24L to "Ámbar", 0xFF00E5FFL to "Cian", 0xFF22C55EL to "Esmeralda", 0xFFF43F5EL to "Coral", 0xFFA855F7L to "Violeta")
    Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Color de barra diminutiva de 10 minutos", fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                colors.forEach { (hex, _) ->
                    val isSelected = selectedHex == hex
                    Surface(
                        shape = CircleShape, color = Color(hex),
                        border = if (isSelected) BorderStroke(2.5.dp, Color.White) else null,
                        modifier = Modifier.size(34.dp).clickable { AppPrefs.setTenMinRingColorHex(ctx, hex); AppPrefs.notifyBubbleConfigChanged() }
                    ) {
                        Box(contentAlignment = Alignment.Center) { if (isSelected) Text("✓", color = Color.Black, fontWeight = FontWeight.Black) }
                    }
                }
            }
        }
    }
}


@Composable
private fun BubbleHudCustomizationCard(
    theme: AppThemeStyle
) {

    val context = LocalContext.current

    var config by remember {
        mutableStateOf(
            AppPrefs.getBubbleHudConfig(context)
        )
    }

    var privacyMode by remember {
        mutableStateOf(
            AppPrefs.isBubblePrivacyModeEnabled(
                context
            )
        )
    }

    var costText by remember {
        mutableStateOf(
            config.costPerMile?.toString().orEmpty()
        )
    }

    var ttlDraft by remember {
        mutableStateOf(
            AppPrefs.getOfferTtlSec(context)
        )
    }

    var status by remember {
        mutableStateOf("")
    }

    fun update(next: BubbleHudConfig) {
        config = next
        AppPrefs.saveBubbleHudConfig(
            context,
            next
        )
    }

    BubbleSectionCard(
        theme,
        "Bubble Customization Studio PRO",
        theme.primaryAccent
    ) {

        BubbleIndividualSwitch(
            "Modo privacidad PRO",
            privacyMode,
            theme
        ) { enabled ->

            privacyMode = enabled

            AppPrefs.setBubblePrivacyMode(
                context,
                enabled
            )
        }

        Text(
            "Oculta comercio, cliente, direccion, " +
                "motivo y contenido de plantillas " +
                "en el panel flotante.",
            color = theme.textSecondary,
            fontSize = 11.sp
        )

        HorizontalDivider(
            color = theme.borderColor
        )

        Text(
            "Contenido de la burbuja compacta",
            color = theme.textPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp
        )

        CompactMetricMode.entries.forEach { mode ->

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        update(
                            config.copy(
                                compactMode = mode
                            )
                        )
                    },
                verticalAlignment =
                    Alignment.CenterVertically
            ) {

                RadioButton(
                    selected = config.compactMode == mode,
                    onClick = {
                        update(
                            config.copy(
                                compactMode = mode
                            )
                        )
                    }
                )

                Text(
                    mode.label,
                    color = theme.textPrimary,
                    fontSize = 13.sp
                )
            }
        }

        HorizontalDivider(
            color = theme.borderColor
        )

        Text(
            "Contenido del panel expandido",
            color = theme.textPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp
        )

        BubbleIndividualSwitch(
            "Mostrar distancia",
            config.showDistance,
            theme
        ) {
            update(
                config.copy(showDistance = it)
            )
        }

        BubbleIndividualSwitch(
            "Mostrar pago bruto por hora",
            config.showHourly,
            theme
        ) {
            update(
                config.copy(showHourly = it)
            )
        }

        BubbleIndividualSwitch(
            "Mostrar costo de operacion estimado",
            config.showOperatingCost,
            theme
        ) {
            update(
                config.copy(showOperatingCost = it)
            )
        }

        BubbleIndividualSwitch(
            "Mostrar ganancia neta estimada",
            config.showEstimatedNet,
            theme
        ) {
            update(
                config.copy(showEstimatedNet = it)
            )
        }

        HorizontalDivider(
            color = theme.borderColor
        )

        Text(
            "Vigencia visual de la lectura",
            color = theme.textPrimary,
            fontWeight = FontWeight.Bold
        )

        Text(
            "$ttlDraft segundos",
            color = theme.textPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold
        )

        Slider(
            value = ttlDraft.toFloat(),
            onValueChange = {
                ttlDraft = it.toInt()
            },
            valueRange = 10f..180f
        )

        Button(
            onClick = {
                AppPrefs.setOfferTtlSec(
                    context,
                    ttlDraft
                )
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Guardar vigencia")
        }

        Text(
            "Oculta lecturas antiguas. No representa " +
                "el tiempo restante oficial de DoorDash.",
            color = theme.textSecondary,
            fontSize = 11.sp
        )

        HorizontalDivider(
            color = theme.borderColor
        )

        Text(
            "Costo de operacion por milla",
            color = theme.textPrimary,
            fontWeight = FontWeight.Bold
        )

        OutlinedTextField(
            value = costText,
            onValueChange = {
                costText = it
                status = ""
            },
            label = {
                Text("Costo en dolares por milla")
            },
            placeholder = {
                Text("Ejemplo: 0.22")
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = theme.textPrimary,
                unfocusedTextColor = theme.textPrimary,
                focusedBorderColor = theme.primaryAccent,
                unfocusedBorderColor = theme.borderColor,
                focusedLabelColor = theme.textSecondary,
                unfocusedLabelColor = theme.textSecondary
            )
        )

        Button(
            onClick = {

                val cost =
                    BubbleHudConfig.parseCost(costText)

                if (cost == null) {
                    status =
                        "Introduce un costo valido no negativo."
                } else {

                    update(
                        config.copy(
                            costPerMile = cost
                        )
                    )

                    status = "Costo guardado."
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Guardar costo por milla")
        }

        OutlinedButton(
            onClick = {
                costText = ""
                update(
                    config.copy(costPerMile = null)
                )
                status =
                    "Costo eliminado. Neto no disponible."
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                "Eliminar costo configurado",
                color = theme.textPrimary
            )
        }

        if (status.isNotBlank()) {
            Text(
                status,
                color = theme.textSecondary,
                fontSize = 12.sp
            )
        }

        Text(
            "Neto estimado = pago menos costo por millas " +
                "de la oferta. No considera otros gastos " +
                "ni impuestos.",
            color = theme.textSecondary,
            fontSize = 11.sp
        )
    }
}


@Composable
private fun BubbleHealthMonitorCard(
    theme: AppThemeStyle
) {

    val runtime by BubbleRuntimeDiagnostics
        .runtime.collectAsState()

    BubbleSectionCard(
        theme,
        "Bubble Health Monitor",
        theme.primaryAccent
    ) {

        Text(
            if (runtime != null) {
                "INTERFAZ PRO EN EJECUCION"
            } else {
                "INTERFAZ PRO NO DETECTADA"
            },
            color = theme.textPrimary,
            fontWeight = FontWeight.Black,
            fontSize = 14.sp
        )

        runtime?.let { info ->

            val lines = listOf(

                "Motor visual" to "PRO 3.9",

                "Servicio" to
                    "FloatingOfferBubbleService",

                "Diseno aplicado" to
                    info.design,

                "Modo nocturno" to
                    if (info.nightMode)
                        "Activo"
                    else
                        "Inactivo",

                "Privacidad" to
                    if (info.privacyMode)
                        "Activa"
                    else
                        "Inactiva",

                "Ancho del panel" to
                    "${info.layout.panelWidthDp} dp",

                "Altura maxima" to
                    "${info.layout.panelHeightDp} dp",

                "Despliegue" to
                    if (info.layout.vertical)
                        "Vertical"
                    else
                        "Horizontal"
            )

            lines.forEach { entry ->

                Column(
                    modifier = Modifier.fillMaxWidth()
                ) {

                    Text(
                        entry.first,
                        color = theme.textSecondary,
                        fontSize = 11.sp
                    )

                    Text(
                        entry.second,
                        color = theme.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                }
            }
        }

        Text(
            "Este diagnostico informa sobre el renderizado " +
                "del servicio PRO. No verifica acciones " +
                "externas ni registra datos de clientes.",
            color = theme.textSecondary,
            fontSize = 11.sp
        )
    }
}

@Composable
private fun BubbleAnimStyleSelectorCard(theme: AppThemeStyle) {
    val context = LocalContext.current
    val selectedAnim by AppPrefs.bubbleAnimStyleFlow.collectAsState()
    val styles = listOf(
        0 to "Rebote Elástico",
        1 to "Odómetro Digital",
        2 to "Pulso Neón",
        3 to "Glitch Cyberpunk"
    )
    BubbleSectionCard(theme, "Estilo de Animación (Letras y Números)", theme.secondaryAccent) {
        styles.chunked(2).forEach { rowItems ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowItems.forEach { (id, label) ->
                    val active = selectedAnim == id
                    Surface(
                        onClick = { AppPrefs.setBubbleAnimStyle(context, id) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (active) theme.primaryAccent.copy(alpha = 0.25f) else theme.elevatedSurface,
                        border = BorderStroke(if (active) 1.8.dp else 1.dp, if (active) theme.secondaryAccent else theme.borderColor),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp)) {
                            Text(label, color = if (active) theme.secondaryAccent else theme.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BubbleTypographyAndEffectsCard(theme: AppThemeStyle) {
    val context = LocalContext.current
    val selectedFont by AppPrefs.bubbleFontStyleFlow.collectAsState()
    val shimmerOn by AppPrefs.bubbleShimmerEnabledFlow.collectAsState()
    val fonts = listOf(
        0 to "Clásica",
        1 to "Monospace Táctico",
        2 to "Deportiva Ultra-Bold",
        3 to "Condensada HUD"
    )
    BubbleSectionCard(theme, "Tipografía HUD y Barrido Metálico", theme.primaryAccent) {
        BubbleIndividualSwitch("Barrido metálico / Shimmer holográfico en precios", shimmerOn, theme) { v ->
            AppPrefs.setBubbleShimmerEnabled(context, v)
        }
        fonts.chunked(2).forEach { rowItems ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowItems.forEach { (id, label) ->
                    val active = selectedFont == id
                    Surface(
                        onClick = { AppPrefs.setBubbleFontStyle(context, id) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (active) theme.primaryAccent.copy(alpha = 0.25f) else theme.elevatedSurface,
                        border = BorderStroke(if (active) 1.8.dp else 1.dp, if (active) theme.secondaryAccent else theme.borderColor),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp)) {
                            Text(label, color = if (active) theme.secondaryAccent else theme.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BubbleIdleOpacityCard(theme: AppThemeStyle) {
    val context = LocalContext.current
    val opacity by AppPrefs.bubbleIdleOpacityFlow.collectAsState()
    BubbleSectionCard(theme, "Opacidad de Burbuja en Espera (${(opacity * 100).toInt()}%)", theme.secondaryAccent) {
        Text(
            "Reduce la opacidad del diamante cuando no hay oferta para no tapar el mapa. Al entrar una orden vuelve al 100%.",
            color = theme.textSecondary,
            fontSize = 11.5.sp
        )
        Slider(
            value = opacity,
            onValueChange = { AppPrefs.setBubbleIdleOpacity(context, it) },
            valueRange = 0.30f..1.0f
        )
    }
}
