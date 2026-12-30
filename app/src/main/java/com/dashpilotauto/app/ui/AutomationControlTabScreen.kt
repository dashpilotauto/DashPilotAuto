package com.dashpilotauto.app.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import java.util.Locale
import kotlin.math.roundToLong

@Composable
fun AutomationControlTabScreen(theme: AppThemeStyle) {
    val context = LocalContext.current
    LaunchedEffect(context) { AutoclickVisualAndRouteGuard.init(context) }

    val cfg by AutoclickVisualAndRouteGuard.config.collectAsState()
    val liveStep by AutoclickVisualAndRouteGuard.liveStep.collectAsState()
    val liveDetail by AutoclickVisualAndRouteGuard.liveDetail.collectAsState()
    val prefs = remember(context) { context.getSharedPreferences("dashpilot_prefs", Context.MODE_PRIVATE) }
    var showMicroPill by remember { mutableStateOf(prefs.getBoolean("show_micro_hud_pill", false)) }

    val realCfg by com.dashpilotauto.app.data.RealOperationSettings.state.collectAsState()
    val effectStatus by AutoclickVisualAndRouteGuard.lastEffectStatus.collectAsState()
    val effectCount by AutoclickVisualAndRouteGuard.effectCount.collectAsState()
    val a11yOk = AutoclickVisualAndRouteGuard.isAccessibilityAttached()
    val overlayOk = android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.M ||
        android.provider.Settings.canDrawOverlays(context)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Panel de verificación real en vivo
        Surface(
            color = theme.cardSurface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.2.dp, (if (a11yOk && realCfg.armed) Color(0xFF22C55E) else Color(0xFFF59E0B)).copy(alpha = 0.65f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("✅ Verificación Real en Vivo", color = theme.textPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                Text("• Servicio Accesibilidad: ${if (a11yOk) "CONECTADO ✓" else "INACTIVO ✗"}", color = if (a11yOk) Color(0xFF22C55E) else Color(0xFFEF4444), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text("• Permiso Overlay pantalla: ${if (overlayOk) "ACTIVO ✓" else "FALTA PERMISO ✗"}", color = if (overlayOk) Color(0xFF22C55E) else Color(0xFFEF4444), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text("• Motor Real DoorDash: ${if (realCfg.armed && realCfg.offersAllowed && realCfg.routeAllowed) "ARMADO 100% ✓" else "PENDIENTE DE ARMAR"}", color = if (realCfg.armed) Color(0xFF22C55E) else Color(0xFFF59E0B), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text("• Último efecto visual (#$effectCount): $effectStatus", color = theme.textSecondary, fontSize = 11.sp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            com.dashpilotauto.app.data.RealOperationSettings.enableAllReal(context)
                            Toast.makeText(context, "Modo Real DoorDash armado al 100% ✓", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Armar Modo Real", color = theme.textPrimary, fontSize = 11.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            val dm = context.resources.displayMetrics
                            AutoclickVisualAndRouteGuard.showTapIndicator(
                                context,
                                dm.widthPixels * 0.5f,
                                dm.heightPixels * 0.45f,
                                com.dashpilotauto.app.service.TapActionType.ACCEPT,
                                "PRUEBA OK"
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Probar Efecto", color = theme.textPrimary, fontSize = 11.sp)
                    }
                }
            }
        }
        // Estado en vivo del motor
        Surface(
            color = theme.cardSurface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.2.dp, theme.primaryAccent.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("⚡ Estado en Vivo de Automatización", color = theme.textPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                Text(
                    text = liveDetail.ifBlank { liveStep.label },
                    color = theme.secondaryAccent,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
                Text(
                    "Muestra en tiempo real cuando lee una orden, acepta/rechaza, inicia Indicaciones o pausa por toque manual.",
                    color = theme.textSecondary,
                    fontSize = 11.sp
                )
            }
        }

        // Configuración de pausa por toque humano
        Surface(
            color = theme.cardSurface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, theme.borderColor),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val secLabel = String.format(Locale.US, "%.1f s", cfg.humanTouchPauseMs / 1000.0)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Pausa tras toque manual", color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text(secLabel, color = theme.primaryAccent, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                }
                Text(
                    "Si tocas la pantalla manualmente, el autoclick NO se cancela: espera este tiempo y reintenta solo lo que siga pendiente.",
                    color = theme.textSecondary,
                    fontSize = 11.sp
                )
                Slider(
                    value = cfg.humanTouchPauseMs.toFloat(),
                    onValueChange = { v ->
                        val snapped = ((v / 500f).roundToLong() * 500L).coerceIn(1000L, 10000L)
                        AutoclickVisualAndRouteGuard.setHumanTouchPauseMs(context, snapped)
                    },
                    valueRange = 1000f..10000f,
                    steps = 17
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(2000L to "2.0s", 3500L to "3.5s", 5000L to "5.0s", 7000L to "7.0s").forEach { (ms, txt) ->
                        val sel = cfg.humanTouchPauseMs == ms
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (sel) theme.primaryAccent else theme.elevatedSurface)
                                .clickable { AutoclickVisualAndRouteGuard.setHumanTouchPauseMs(context, ms) }
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(txt, color = if (sel) Color.White else theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                    }
                }
            }
        }

        // Pulso visual y píldora superior
        Surface(
            color = theme.cardSurface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, theme.borderColor),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Mostrar anillo visual donde pulsa el autoclick", color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text("Dibuja un pulso verde breve en las coordenadas exactas del toque.", color = theme.textSecondary, fontSize = 11.sp)
                    }
                    Switch(
                        checked = cfg.showTapPulseEnabled,
                        onCheckedChange = { AutoclickVisualAndRouteGuard.setShowTapPulseEnabled(context, it) }
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Píldora superior \$0.00/h LISTO", color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text("Desactivada por defecto para no tapar la navegación de DoorDash.", color = theme.textSecondary, fontSize = 11.sp)
                    }
                    Switch(
                        checked = showMicroPill,
                        onCheckedChange = { enabled ->
                            showMicroPill = enabled
                            prefs.edit().putBoolean("show_micro_hud_pill", enabled).apply()
                            Toast.makeText(context, "Reinicia la burbuja para aplicar", Toast.LENGTH_SHORT).show()
                        }
                    )
                }
                OutlinedButton(
                    onClick = {
                        AutoclickVisualAndRouteGuard.clearSessionGuards()
                        Toast.makeText(context, "Memoria de rutas y mensajes de esta sesión reiniciada ✓", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Reiniciar memoria de rutas/etapas de esta sesión", color = theme.textPrimary, fontSize = 12.sp)
                }
            }
        }
    }
}
