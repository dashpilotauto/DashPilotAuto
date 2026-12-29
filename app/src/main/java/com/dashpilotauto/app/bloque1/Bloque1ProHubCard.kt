package com.dashpilotauto.app.bloque1

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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

@Composable
fun Bloque1ProHubCard(theme: AppThemeStyle) {
    val context = LocalContext.current
    LaunchedEffect(context) { AdaptiveVisualEnginePro.init(context) }
    val hudState by AdaptiveVisualEnginePro.state.collectAsState()
    var activeTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("HUD PRO", "Mapa & Voz", "Finanzas & SOS", "Multi-App")

    Surface(
        color = theme.cardSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.2.dp, theme.borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Suite Driver Intelligence PRO (Bloque 1)", color = theme.textPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                tabs.forEachIndexed { i, label ->
                    val sel = activeTab == i
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (sel) theme.primaryAccent else theme.elevatedSurface)
                            .clickable { activeTab = i }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(label, color = if (sel) Color.White else theme.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            when (activeTab) {
                0 -> {
                    Text("Estructura de Burbuja Flotante", color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    BubbleStructurePro.entries.forEach { st ->
                        val active = hudState.structure == st
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) theme.primaryAccent.copy(alpha = 0.2f) else theme.elevatedSurface)
                                .clickable { AdaptiveVisualEnginePro.update(context) { it.copy(structure = st) } }
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(st.title, color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                Text(st.subtitle, color = theme.textSecondary, fontSize = 10.sp)
                            }
                            Text(if (active) "Activo ✓" else "Usar", color = theme.secondaryAccent, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Candado posición burbuja", color = theme.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Switch(checked = hudState.positionLocked, onCheckedChange = { v -> AdaptiveVisualEnginePro.update(context) { it.copy(positionLocked = v) } })
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Modo nocturno adaptativo", color = theme.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Switch(checked = hudState.autoNightModeEnabled, onCheckedChange = { v -> AdaptiveVisualEnginePro.update(context) { it.copy(autoNightModeEnabled = v) } })
                    }
                    Text(Bloque2BridgeRegistry.current.statusMessage, color = theme.secondaryAccent, fontSize = 10.sp)
                }
                1 -> {
                    Text("Navegación externa y Audio Ducking", color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text("• Mapa de calor por $/hr, $/mi y neto + Back-to-Home + códigos cifrados AES-GCM listos.", color = theme.textSecondary, fontSize = 11.sp)
                    Text("• Comandos de voz ES/EN (Aceptar, Rechazar, Pausar radar, ¿Cómo voy?) y Audio Ducking nativo.", color = theme.textSecondary, fontSize = 11.sp)
                    OutlinedButton(
                        onClick = {
                            val duck = AudioDuckingController(context)
                            val ok = duck.requestDucking()
                            duck.releaseDucking()
                            Toast.makeText(context, if (ok) "Audio Ducking operativo ✓" else "Audio Focus ocupado por otra app", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Probar Audio Ducking", color = theme.textPrimary, fontSize = 12.sp) }
                }
                2 -> {
                    Text("Finanzas Netas, Mantenimiento y SOS", color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text("• Motor de ganancia neta real (MPG, desgaste, IRS sin doble deducción), OCR de recibos y CSV/PDF.", color = theme.textSecondary, fontSize = 11.sp)
                    Text("• Scam & Tip-Bait Shield con clasificación neutral (Bajo / Moderado / Elevado).", color = theme.textSecondary, fontSize = 11.sp)
                    Button(
                        onClick = { SecurityAndMultiAppProEngine.openEmergencyDialer(context) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Abrir Marcador de Emergencia (911)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                }
                else -> {
                    Text("Multi-App, Shift Planner y Respaldo Cifrado", color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text("• Comparador DoorDash, Uber Eats, Instacart, Spark, Amazon Flex y Roadie.", color = theme.textSecondary, fontSize = 11.sp)
                    Text("• Perfiles automáticos con prioridad, Shift Planner 30 días y Backup cifrado selectivo.", color = theme.textSecondary, fontSize = 11.sp)
                }
            }
        }
    }
}
