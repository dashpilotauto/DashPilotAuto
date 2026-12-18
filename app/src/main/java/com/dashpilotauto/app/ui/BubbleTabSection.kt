package com.dashpilotauto.app.ui

import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.data.AppThemeStyle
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

private fun formatCollapseLabel(sec: Int): String = if (sec < 0) "Nunca" else "${sec}s"

private fun nextCollapsePreset(current: Int): Int {
    val presets = listOf(5, 10, 15, 20, 35, 50, -1)
    val idx = presets.indexOf(current)
    return presets[(if (idx >= 0) idx + 1 else 0) % presets.size]
}

private fun prevCollapsePreset(current: Int): Int {
    val presets = listOf(5, 10, 15, 20, 35, 50, -1)
    val idx = presets.indexOf(current)
    return presets[(if (idx >= 0) idx - 1 + presets.size else 0) % presets.size]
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

    val acceptStyles = listOf(
        0 to "Doble ascendente",
        1 to "Campana suave",
        2 to "Pulso rápido"
    )
    val rejectStyles = listOf(
        0 to "Grave descendente",
        1 to "Doble grave",
        2 to "Alerta corta"
    )

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            colors = CardDefaults.cardColors(containerColor = uiTheme.cardSurface),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, uiTheme.borderColor, RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Controles Rápidos de Voz y Silencio",
                    color = uiTheme.primaryAccent,
                    fontWeight = FontWeight.Black,
                    fontSize = 13.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Comandos de voz en burbuja", color = uiTheme.textPrimary, fontSize = 12.sp)
                    Switch(
                        checked = bFeatures.voiceCommandsEnabled,
                        onCheckedChange = { v ->
                            VoiceCommandEngine.updateBubbleFeatures(context, bFeatures.copy(voiceCommandsEnabled = v))
                            AppPrefs.notifyBubbleConfigChanged()
                        }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Micrófono silencioso (sin pitido)", color = uiTheme.textPrimary, fontSize = 12.sp)
                    Switch(
                        checked = silentMic,
                        onCheckedChange = { v ->
                            VoiceCommandEngine.setSilentMicEnabled(context, v)
                            AppPrefs.notifyBubbleConfigChanged()
                        }
                    )
                }
                BubbleIndividualSwitch(
                    label = "Silencio total (apaga AutoVoz y tonos en burbuja)",
                    checked = silentAll,
                    theme = uiTheme
                ) { v ->
                    AppPrefs.setBubbleSilentAll(context, v)
                    AppPrefs.notifyBubbleConfigChanged()
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = uiTheme.cardSurface),
            shape = RoundedCornerShape(uiTheme.cardCornerDp.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, uiTheme.borderColor, RoundedCornerShape(uiTheme.cardCornerDp.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Timer, contentDescription = null, tint = uiTheme.secondaryAccent)
                    Text(
                        text = "Auto-Ocultado por Contexto y Modo 1 Mano",
                        color = uiTheme.textPrimary,
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp
                    )
                }
                BubbleScaleAdjusterRow(
                    label = "Auto-ocultar con OFERTA activa",
                    valueText = formatCollapseLabel(collapseOfferSec),
                    theme = uiTheme,
                    onStepDown = {
                        AppPrefs.setBubbleCollapseOfferSec(context, prevCollapsePreset(collapseOfferSec))
                        AppPrefs.notifyBubbleConfigChanged()
                    },
                    onStepUp = {
                        AppPrefs.setBubbleCollapseOfferSec(context, nextCollapsePreset(collapseOfferSec))
                        AppPrefs.notifyBubbleConfigChanged()
                    }
                )
                BubbleScaleAdjusterRow(
                    label = "Auto-ocultar en ESPERA (sin oferta)",
                    valueText = formatCollapseLabel(collapseIdleSec),
                    theme = uiTheme,
                    onStepDown = {
                        AppPrefs.setBubbleCollapseIdleSec(context, prevCollapsePreset(collapseIdleSec))
                        AppPrefs.notifyBubbleConfigChanged()
                    },
                    onStepUp = {
                        AppPrefs.setBubbleCollapseIdleSec(context, nextCollapsePreset(collapseIdleSec))
                        AppPrefs.notifyBubbleConfigChanged()
                    }
                )
                BubbleIndividualSwitch(
                    label = "Modo compacto en espera (oculta extras sin oferta)",
                    checked = compactIdleMode,
                    theme = uiTheme
                ) { v ->
                    AppPrefs.setBubbleCompactIdleMode(context, v)
                    AppPrefs.notifyBubbleConfigChanged()
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = uiTheme.cardSurface),
            shape = RoundedCornerShape(uiTheme.cardCornerDp.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, uiTheme.borderColor, RoundedCornerShape(uiTheme.cardCornerDp.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.VolumeUp, contentDescription = null, tint = uiTheme.primaryAccent)
                    Text(
                        text = "Sonidos de Autoclick y 10 Minutos",
                        color = uiTheme.textPrimary,
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp
                    )
                }
                Text(
                    text = "Los sonidos de aceptada y rechazada suenan al ejecutar el autoclick solo cuando AutoVoz está apagado para no interferir.",
                    color = uiTheme.textSecondary,
                    fontSize = 11.sp
                )

                BubbleIndividualSwitch(
                    label = "Sonido al ACEPTAR (solo con AutoVoz apagado)",
                    checked = acceptSoundEnabled,
                    theme = uiTheme
                ) { next ->
                    AppPrefs.setBubbleAcceptSoundEnabled(context, next)
                    AppPrefs.notifyBubbleConfigChanged()
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    acceptStyles.forEach { (styleId, styleLabel) ->
                        val active = acceptSoundStyle == styleId
                        Surface(
                            onClick = {
                                AppPrefs.setBubbleAcceptSoundStyle(context, styleId)
                                AppPrefs.notifyBubbleConfigChanged()
                                previewBubbleTone(isAccept = true, style = styleId)
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) Color(0xFF14532D) else uiTheme.elevatedSurface,
                            border = BorderStroke(1.dp, if (active) Color(0xFF22C55E) else uiTheme.borderColor),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 7.dp, horizontal = 4.dp)) {
                                Text(
                                    text = styleLabel,
                                    color = if (active) Color(0xFF86EFAC) else uiTheme.textPrimary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    Surface(
                        onClick = { previewBubbleTone(isAccept = true, style = acceptSoundStyle) },
                        shape = RoundedCornerShape(10.dp),
                        color = uiTheme.primaryAccent
                    ) {
                        Text(
                            text = "Probar ✓",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)
                        )
                    }
                }

                BubbleIndividualSwitch(
                    label = "Sonido al RECHAZAR (solo con AutoVoz apagado)",
                    checked = rejectSoundEnabled,
                    theme = uiTheme
                ) { next ->
                    AppPrefs.setBubbleRejectSoundEnabled(context, next)
                    AppPrefs.notifyBubbleConfigChanged()
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    rejectStyles.forEach { (styleId, styleLabel) ->
                        val active = rejectSoundStyle == styleId
                        Surface(
                            onClick = {
                                AppPrefs.setBubbleRejectSoundStyle(context, styleId)
                                AppPrefs.notifyBubbleConfigChanged()
                                previewBubbleTone(isAccept = false, style = styleId)
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) Color(0xFF7F1D1D) else uiTheme.elevatedSurface,
                            border = BorderStroke(1.dp, if (active) Color(0xFFEF4444) else uiTheme.borderColor),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 7.dp, horizontal = 4.dp)) {
                                Text(
                                    text = styleLabel,
                                    color = if (active) Color(0xFFFCA5A5) else uiTheme.textPrimary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    Surface(
                        onClick = { previewBubbleTone(isAccept = false, style = rejectSoundStyle) },
                        shape = RoundedCornerShape(10.dp),
                        color = uiTheme.primaryAccent
                    ) {
                        Text(
                            text = "Probar ✕",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)
                        )
                    }
                }

                HorizontalDivider(color = uiTheme.borderColor.copy(alpha = 0.4f))

                BubbleIndividualSwitch(
                    label = "Sonido al terminar los 10 minutos",
                    checked = tenMinAlarmEnabled,
                    theme = uiTheme
                ) { next ->
                    AppPrefs.setBubbleTenMinAlarmEnabled(context, next)
                    AppPrefs.notifyBubbleConfigChanged()
                }

                BubbleIndividualSwitch(
                    label = "Repetir sonido para siempre al terminar 10m",
                    checked = tenMinLoopForever,
                    theme = uiTheme
                ) { next ->
                    AppPrefs.setBubbleTenMinLoopForever(context, next)
                    AppPrefs.notifyBubbleConfigChanged()
                }

                BubbleScaleAdjusterRow(
                    label = "Repetir aviso de 10 min cada",
                    valueText = "${tenMinRepeatSec}s",
                    theme = uiTheme,
                    onStepDown = {
                        AppPrefs.setBubbleTenMinRepeatIntervalSec(context, tenMinRepeatSec - 1)
                        AppPrefs.notifyBubbleConfigChanged()
                    },
                    onStepUp = {
                        AppPrefs.setBubbleTenMinRepeatIntervalSec(context, tenMinRepeatSec + 1)
                        AppPrefs.notifyBubbleConfigChanged()
                    }
                )

                Surface(
                    onClick = { previewTenMinTone() },
                    shape = RoundedCornerShape(10.dp),
                    color = uiTheme.elevatedSurface,
                    border = BorderStroke(1.dp, uiTheme.secondaryAccent),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp)) {
                        Text(
                            text = "Probar sonido de fin de 10 minutos",
                            color = uiTheme.secondaryAccent,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = uiTheme.cardSurface),
            shape = RoundedCornerShape(uiTheme.cardCornerDp.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, uiTheme.borderColor, RoundedCornerShape(uiTheme.cardCornerDp.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.FormatSize, contentDescription = null, tint = uiTheme.primaryAccent)
                        Text(
                            text = "Tamaños y Bloque Rápido",
                            color = uiTheme.textPrimary,
                            fontWeight = FontWeight.Black,
                            fontSize = 15.sp
                        )
                    }
                    TextButton(
                        onClick = {
                            AppPrefs.setBubbleButtonScale(context, 1.0f)
                            AppPrefs.setBubbleCardScale(context, 1.0f)
                            AppPrefs.setBubbleFontScale(context, 1.0f)
                            AppPrefs.setBubbleExpandedWidthDp(context, 320)
                            AppPrefs.setBubbleQuickControlsExpanded(context, true)
                            AppPrefs.setBubbleCollapseOfferSec(context, 15)
                            AppPrefs.setBubbleCollapseIdleSec(context, 10)
                            AppPrefs.setBubbleCompactIdleMode(context, false)
                            AppPrefs.setBubbleSilentAll(context, false)
                            AppPrefs.notifyBubbleConfigChanged()
                        }
                    ) {
                        Text("Restablecer", color = uiTheme.secondaryAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }

                BubbleIndividualSwitch(
                    label = "Mostrar 4 controles (Tiempo, AutoVoz, Pausar, Lista Negra)",
                    checked = quickControlsExpanded,
                    theme = uiTheme
                ) { nextExp ->
                    AppPrefs.setBubbleQuickControlsExpanded(context, nextExp)
                    AppPrefs.notifyBubbleConfigChanged()
                }

                BubbleScaleAdjusterRow(
                    label = "Tamaño de botones del panel",
                    valueText = String.format(Locale.US, "%.2fx", buttonScale),
                    theme = uiTheme,
                    onStepDown = {
                        AppPrefs.setBubbleButtonScale(context, buttonScale - 0.05f)
                        AppPrefs.notifyBubbleConfigChanged()
                    },
                    onStepUp = {
                        AppPrefs.setBubbleButtonScale(context, buttonScale + 0.05f)
                        AppPrefs.notifyBubbleConfigChanged()
                    }
                )

                BubbleScaleAdjusterRow(
                    label = "Tamaño de tarjetas del panel",
                    valueText = String.format(Locale.US, "%.2fx", cardScale),
                    theme = uiTheme,
                    onStepDown = {
                        AppPrefs.setBubbleCardScale(context, cardScale - 0.05f)
                        AppPrefs.notifyBubbleConfigChanged()
                    },
                    onStepUp = {
                        AppPrefs.setBubbleCardScale(context, cardScale + 0.05f)
                        AppPrefs.notifyBubbleConfigChanged()
                    }
                )

                BubbleScaleAdjusterRow(
                    label = "Tamaño de letras (opciones y panel)",
                    valueText = String.format(Locale.US, "%.2fx", fontScale),
                    theme = uiTheme,
                    onStepDown = {
                        AppPrefs.setBubbleFontScale(context, fontScale - 0.05f)
                        AppPrefs.notifyBubbleConfigChanged()
                    },
                    onStepUp = {
                        AppPrefs.setBubbleFontScale(context, fontScale + 0.05f)
                        AppPrefs.notifyBubbleConfigChanged()
                    }
                )

                BubbleScaleAdjusterRow(
                    label = "Ancho del panel extendido",
                    valueText = "${expandedWidthDp}dp",
                    theme = uiTheme,
                    onStepDown = {
                        AppPrefs.setBubbleExpandedWidthDp(context, expandedWidthDp - 15)
                        AppPrefs.notifyBubbleConfigChanged()
                    },
                    onStepUp = {
                        AppPrefs.setBubbleExpandedWidthDp(context, expandedWidthDp + 15)
                        AppPrefs.notifyBubbleConfigChanged()
                    }
                )
            }
        }

        BubbleDesignModelSelectorCard()
        TenMinRingColorSelectorCard()

        Card(
            colors = CardDefaults.cardColors(containerColor = uiTheme.cardSurface),
            shape = RoundedCornerShape(uiTheme.cardCornerDp.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, uiTheme.borderColor, RoundedCornerShape(uiTheme.cardCornerDp.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.BubbleChart, contentDescription = null, tint = uiTheme.primaryAccent)
                    Text("Datos Visibles en la Burbuja", color = uiTheme.textPrimary, fontWeight = FontWeight.Black, fontSize = 15.sp)
                }

                BubbleIndividualSwitch("Mostrar tiempo (min)", showTime, uiTheme) {
                    showTime = it; AppPrefs.setBubbleShowTimeEnabled(context, it); AppPrefs.notifyBubbleConfigChanged()
                }
                BubbleIndividualSwitch("Mostrar precio por milla ($/mi)", showDpm, uiTheme) {
                    showDpm = it; AppPrefs.setBubbleShowDpmEnabled(context, it); AppPrefs.notifyBubbleConfigChanged()
                }
                BubbleIndividualSwitch("Mostrar minutos por milla (min/mi)", showMpm, uiTheme) {
                    showMpm = it; AppPrefs.setBubbleShowMpmEnabled(context, it); AppPrefs.notifyBubbleConfigChanged()
                }
                BubbleIndividualSwitch("Mostrar nombre del cliente", showCustomer, uiTheme) {
                    showCustomer = it; AppPrefs.setBubbleShowCustomerEnabled(context, it); AppPrefs.notifyBubbleConfigChanged()
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = uiTheme.cardSurface),
            shape = RoundedCornerShape(uiTheme.cardCornerDp.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, uiTheme.borderColor, RoundedCornerShape(uiTheme.cardCornerDp.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Tune, contentDescription = null, tint = uiTheme.secondaryAccent)
                    Text("Comandos Ejecutables desde la Burbuja", color = uiTheme.textPrimary, fontWeight = FontWeight.Black, fontSize = 15.sp)
                }

                BubbleIndividualSwitch("Comando: Mensaje Rápido", cmdQuickMsg, uiTheme) {
                    cmdQuickMsg = it; AppPrefs.setBubbleCmdQuickMsgEnabled(context, it); AppPrefs.notifyBubbleConfigChanged()
                }
                BubbleIndividualSwitch("Comando: Aceptar orden", cmdAccept, uiTheme) {
                    cmdAccept = it; AppPrefs.setBubbleCmdAcceptEnabled(context, it); AppPrefs.notifyBubbleConfigChanged()
                }
                BubbleIndividualSwitch("Comando: Rechazar orden", cmdReject, uiTheme) {
                    cmdReject = it; AppPrefs.setBubbleCmdRejectEnabled(context, it); AppPrefs.notifyBubbleConfigChanged()
                }
                BubbleIndividualSwitch("Comando: Guardar lectura", cmdSaveSnap, uiTheme) {
                    cmdSaveSnap = it; AppPrefs.setBubbleCmdSaveSnapEnabled(context, it); AppPrefs.notifyBubbleConfigChanged()
                }
                BubbleIndividualSwitch("Comando: Escanear pantalla ahora", cmdScanNow, uiTheme) {
                    cmdScanNow = it; AppPrefs.setBubbleCmdScanNowEnabled(context, it); AppPrefs.notifyBubbleConfigChanged()
                }
                BubbleIndividualSwitch("Barra diminuta alrededor de la burbuja", miniBarOn, uiTheme) {
                    miniBarOn = it; AppPrefs.setBubbleMiniBarEnabled(context, it); AppPrefs.notifyBubbleConfigChanged()
                }
                BubbleIndividualSwitch("Botón X para quitar burbuja de pantalla", closeBtnOn, uiTheme) {
                    closeBtnOn = it; AppPrefs.setBubbleCloseBtnEnabled(context, it); AppPrefs.notifyBubbleConfigChanged()
                }
                BubbleIndividualSwitch("Botón: Pausa rápida 5 min", cmdPause5m, uiTheme) {
                    cmdPause5m = it; AppPrefs.setBubbleCmdPause5mEnabled(context, it); AppPrefs.notifyBubbleConfigChanged()
                }
                BubbleIndividualSwitch("Botón: Registrar +$15 Gas", cmdGas15, uiTheme) {
                    cmdGas15 = it; AppPrefs.setBubbleCmdGas15Enabled(context, it); AppPrefs.notifyBubbleConfigChanged()
                }
                BubbleIndividualSwitch("Botón: Comandos de Voz (Mic)", cmdVoice, uiTheme) {
                    cmdVoice = it; AppPrefs.setBubbleCmdVoiceEnabled(context, it); AppPrefs.notifyBubbleConfigChanged()
                }
                BubbleIndividualSwitch("Botón: Reiniciar Zona Fría", cmdColdZone, uiTheme) {
                    cmdColdZone = it; AppPrefs.setBubbleCmdColdZoneEnabled(context, it); AppPrefs.notifyBubbleConfigChanged()
                }
                BubbleIndividualSwitch("Botón: Copiar Todo", cmdCopyAll, uiTheme) {
                    cmdCopyAll = it; AppPrefs.setBubbleCmdCopyAllEnabled(context, it); AppPrefs.notifyBubbleConfigChanged()
                }
                BubbleIndividualSwitch("Botón: Abrir App principal", cmdOpenApp, uiTheme) {
                    cmdOpenApp = it; AppPrefs.setBubbleCmdOpenAppEnabled(context, it); AppPrefs.notifyBubbleConfigChanged()
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = uiTheme.cardSurface),
            shape = RoundedCornerShape(uiTheme.cardCornerDp.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, uiTheme.borderColor, RoundedCornerShape(uiTheme.cardCornerDp.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Efecto de Desplegamiento", color = uiTheme.textPrimary, fontWeight = FontWeight.Black, fontSize = 15.sp)
                BubbleExpandEffect.entries.forEach { effect ->
                    val active = selectedEffect == effect
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                AppPrefs.setBubbleExpandEffect(context, effect)
                                AppPrefs.notifyBubbleConfigChanged()
                            }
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
                            onClick = {
                                AppPrefs.setBubbleExpandEffect(context, effect)
                                AppPrefs.notifyBubbleConfigChanged()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BubbleScaleAdjusterRow(
    label: String,
    valueText: String,
    theme: AppThemeStyle,
    onStepDown: () -> Unit,
    onStepUp: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(label, color = theme.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            Text(valueText, color = theme.secondaryAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = theme.elevatedSurface,
                border = BorderStroke(1.dp, theme.borderColor),
                modifier = Modifier
                    .size(34.dp)
                    .clickable { onStepDown() }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("−", color = theme.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Black)
                }
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = theme.primaryAccent,
                border = BorderStroke(1.dp, theme.secondaryAccent),
                modifier = Modifier
                    .size(34.dp)
                    .clickable { onStepUp() }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("+", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black)
                }
            }
        }
    }
}

@Composable
private fun BubbleDesignModelSelectorCard() {
    val context = LocalContext.current
    val flowTheme by AppPrefs.themeStyleFlow.collectAsState()
    val selectedIdx = AppPrefs.bubbleThemeIndex

    Card(
        colors = CardDefaults.cardColors(containerColor = flowTheme.cardSurface),
        shape = RoundedCornerShape(flowTheme.cardCornerDp.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(flowTheme.borderWidthDp.dp, flowTheme.borderColor, RoundedCornerShape(flowTheme.cardCornerDp.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Diseño Estructural de la Burbuja",
                color = flowTheme.textPrimary,
                fontWeight = FontWeight.Black,
                fontSize = 15.sp
            )
            val options = listOf(
                "Glassmorphism (Clásico)" to 0,
                "Neumorphism (Ejecutivo)" to 1,
                "Cyberpunk (HUD Táctico)" to 2,
                "Material You (Dock)" to 3
            )
            options.chunked(2).forEach { rowOpts ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rowOpts.forEach { (label, idx) ->
                        val active = selectedIdx == idx
                        Surface(
                            onClick = {
                                AppPrefs.bubbleThemeIndex = idx
                                AppPrefs.notifyBubbleConfigChanged()
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) flowTheme.primaryAccent else flowTheme.elevatedSurface,
                            modifier = Modifier
                                .weight(1f)
                                .border(
                                    1.dp,
                                    if (active) flowTheme.secondaryAccent else flowTheme.borderColor.copy(alpha = 0.5f),
                                    RoundedCornerShape(12.dp)
                                )
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = label,
                                    color = if (active) Color.White else flowTheme.textPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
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
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = theme.textPrimary,
            fontSize = 13.sp,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        )
        ThemedSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            theme = theme
        )
    }
}

@Composable
fun TenMinRingColorSelectorCard() {
    val ctx = LocalContext.current
    val selectedHex by AppPrefs.tenMinRingColorHex.collectAsState()
    val colors = listOf(
        0xFFFBBF24L to "Ámbar",
        0xFF00E5FFL to "Cian",
        0xFF22C55EL to "Esmeralda",
        0xFFF43F5EL to "Coral",
        0xFFA855F7L to "Violeta"
    )
    Card(
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Color de barra diminutiva de 10 minutos",
                fontWeight = FontWeight.Bold
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                colors.forEach { (hex, _) ->
                    val isSelected = selectedHex == hex
                    Surface(
                        shape = CircleShape,
                        color = Color(hex),
                        border = if (isSelected) BorderStroke(2.5.dp, Color.White) else null,
                        modifier = Modifier
                            .size(34.dp)
                            .clickable {
                                AppPrefs.setTenMinRingColorHex(ctx, hex)
                                AppPrefs.notifyBubbleConfigChanged()
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (isSelected) {
                                Text("✓", color = Color.Black, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                }
            }
        }
    }
}