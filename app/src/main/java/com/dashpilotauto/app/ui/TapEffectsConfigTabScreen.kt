package com.dashpilotauto.app.ui

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.data.AppThemeStyle
import com.dashpilotauto.app.service.AutoclickVisualAndRouteGuard
import com.dashpilotauto.app.service.TapActionType
import com.dashpilotauto.app.service.TapEffectStyle
import com.dashpilotauto.app.service.TapSoundPreset
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private val TAP_COLOR_PALETTE = listOf(
    AndroidColor.parseColor("#22C55E"), // Verde Neón
    AndroidColor.parseColor("#38BDF8"), // Cian HUD
    AndroidColor.parseColor("#EF4444"), // Rojo Alerta
    AndroidColor.parseColor("#F59E0B"), // Ámbar Oro
    AndroidColor.parseColor("#A855F7"), // Violeta PRO
    AndroidColor.parseColor("#EC4899"), // Magenta
    AndroidColor.parseColor("#FFFFFF")  // Blanco Puro
)

@Composable
fun TapEffectsConfigTabScreen(theme: AppThemeStyle) {
    val context = LocalContext.current
    LaunchedEffect(context) { AutoclickVisualAndRouteGuard.init(context) }
    val cfg by AutoclickVisualAndRouteGuard.config.collectAsState()
    val effectStatus by AutoclickVisualAndRouteGuard.lastEffectStatus.collectAsState()
    val effectCount by AutoclickVisualAndRouteGuard.effectCount.collectAsState()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Cabecera + interruptor maestro
        Surface(
            color = theme.cardSurface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.2.dp, theme.primaryAccent.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("🎯 Efectos de Pulsación PRO", color = theme.textPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                        Text("Visible sobre DoorDash real y Dash Sim Pro cada vez que pulsa el autoclick.", color = theme.textSecondary, fontSize = 11.sp)
                    }
                    Switch(
                        checked = cfg.showTapPulseEnabled,
                        onCheckedChange = { AutoclickVisualAndRouteGuard.setShowTapPulseEnabled(context, it) }
                    )
                }

                // Botón de vista previa en vivo sobre la pantalla
                Button(
                    onClick = {
                        val dm = context.resources.displayMetrics
                        val cx = dm.widthPixels * 0.5f
                        val cy = dm.heightPixels * 0.42f
                        AutoclickVisualAndRouteGuard.showTapIndicator(context, cx, cy, TapActionType.ACCEPT, "PRUEBA ACEPTAR")
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Probar efecto en pantalla ahora", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                Text("Estado (#$effectCount): $effectStatus", color = theme.secondaryAccent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Text("Probar cada acción (color + sonido):", color = theme.textSecondary, fontSize = 11.sp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        TapActionType.ACCEPT to "Aceptar",
                        TapActionType.REJECT to "Rechazar",
                        TapActionType.ROUTE to "Ruta",
                        TapActionType.MESSAGE to "Mensaje"
                    ).forEach { (act, lbl) ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(AutoclickVisualAndRouteGuard.resolveColorFor(act, cfg)).copy(alpha = 0.22f))
                                .border(1.dp, Color(AutoclickVisualAndRouteGuard.resolveColorFor(act, cfg)), RoundedCornerShape(10.dp))
                                .clickable {
                                    val dm = context.resources.displayMetrics
                                    AutoclickVisualAndRouteGuard.showTapIndicator(context, dm.widthPixels * 0.5f, dm.heightPixels * 0.42f, act, lbl.uppercase())
                                }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(lbl, color = theme.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Estilo de animación
        Surface(
            color = theme.cardSurface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, theme.borderColor),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Estilo visual del toque", color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TapEffectStyle.entries.forEach { style ->
                        val sel = cfg.effectStyle == style
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (sel) theme.primaryAccent else theme.elevatedSurface)
                                .clickable { AutoclickVisualAndRouteGuard.updateConfig(context) { it.copy(effectStyle = style) } }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(style.title, color = if (sel) Color.White else theme.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Colores por tipo de acción
        Surface(
            color = theme.cardSurface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, theme.borderColor),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Colores por acción del autoclick", color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                ColorRowSelector("Aceptar orden", cfg.colorAcceptHex, theme) { c ->
                    AutoclickVisualAndRouteGuard.updateConfig(context) { it.copy(colorAcceptHex = c) }
                }
                ColorRowSelector("Rechazar orden", cfg.colorRejectHex, theme) { c ->
                    AutoclickVisualAndRouteGuard.updateConfig(context) { it.copy(colorRejectHex = c) }
                }
                ColorRowSelector("Indicaciones / Ruta", cfg.colorRouteHex, theme) { c ->
                    AutoclickVisualAndRouteGuard.updateConfig(context) { it.copy(colorRouteHex = c) }
                }
                ColorRowSelector("Auto-Mensajes", cfg.colorMessageHex, theme) { c ->
                    AutoclickVisualAndRouteGuard.updateConfig(context) { it.copy(colorMessageHex = c) }
                }
            }
        }

        // Tamaño, duración, opacidad y etiquetas
        Surface(
            color = theme.cardSurface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, theme.borderColor),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Tamaño: ${cfg.sizeDp} dp · Duración: ${cfg.durationMs} ms · Opacidad: ${(cfg.opacity * 100).roundToInt()}%", color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Slider(
                    value = cfg.sizeDp.toFloat(),
                    onValueChange = { v -> AutoclickVisualAndRouteGuard.updateConfig(context) { it.copy(sizeDp = v.roundToInt()) } },
                    valueRange = 40f..110f
                )
                Slider(
                    value = cfg.durationMs.toFloat(),
                    onValueChange = { v -> AutoclickVisualAndRouteGuard.updateConfig(context) { it.copy(durationMs = v.roundToLong()) } },
                    valueRange = 250f..1400f
                )
                Slider(
                    value = cfg.opacity,
                    onValueChange = { v -> AutoclickVisualAndRouteGuard.updateConfig(context) { it.copy(opacity = v) } },
                    valueRange = 0.3f..1.0f
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Mostrar etiqueta (ACEPTAR, INDICACIONES…)", color = theme.textPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Switch(checked = cfg.showActionLabel, onCheckedChange = { on -> AutoclickVisualAndRouteGuard.updateConfig(context) { it.copy(showActionLabel = on) } })
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Mostrar coordenadas exactas (x, y)", color = theme.textPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Switch(checked = cfg.showCoordinates, onCheckedChange = { on -> AutoclickVisualAndRouteGuard.updateConfig(context) { it.copy(showCoordinates = on) } })
                }
            }
        }

        // Sonido y volumen
        Surface(
            color = theme.cardSurface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, theme.borderColor),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Sonido al pulsar (${cfg.soundPreset.title} · Vol ${cfg.soundVolume}%)", color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TapSoundPreset.entries.forEach { preset ->
                        val sel = cfg.soundPreset == preset
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (sel) theme.primaryAccent else theme.elevatedSurface)
                                .clickable { AutoclickVisualAndRouteGuard.updateConfig(context) { it.copy(soundPreset = preset) } }
                                .padding(horizontal = 11.dp, vertical = 7.dp)
                        ) {
                            Text(preset.title, color = if (sel) Color.White else theme.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Slider(
                    value = cfg.soundVolume.toFloat(),
                    onValueChange = { v -> AutoclickVisualAndRouteGuard.updateConfig(context) { it.copy(soundVolume = v.roundToInt()) } },
                    valueRange = 10f..100f
                )
            }
        }
    }
}

@Composable
private fun ColorRowSelector(
    label: String,
    selectedHex: Int,
    theme: AppThemeStyle,
    onSelect: (Int) -> Unit
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = theme.textSecondary, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TAP_COLOR_PALETTE.forEach { hex ->
                val sel = hex == selectedHex
                Box(
                    modifier = Modifier
                        .size(if (sel) 26.dp else 22.dp)
                        .clip(CircleShape)
                        .background(Color(hex))
                        .border(if (sel) 2.dp else 1.dp, if (sel) Color.White else Color.Gray.copy(alpha = 0.4f), CircleShape)
                        .clickable { onSelect(hex) }
                )
            }
        }
    }
}
