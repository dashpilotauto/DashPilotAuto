package com.dashpilotauto.app.ui

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.data.AppThemeStyle
import com.dashpilotauto.app.engine.CrossAppMutex
import com.dashpilotauto.app.engine.DelicateItemsAlertEngine
import com.dashpilotauto.app.engine.SamsungOneUiWatchdog

@Composable
fun StreetProtection218Card(theme: AppThemeStyle) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        CrossAppMutex.init(context)
        SamsungOneUiWatchdog.refreshStatus(context)
    }

    var delicateOn by remember { mutableStateOf(DelicateItemsAlertEngine.isEnabled(context)) }
    var delicateVoice by remember { mutableStateOf(DelicateItemsAlertEngine.isVoiceEnabled(context)) }
    var kwInput by remember { mutableStateOf(DelicateItemsAlertEngine.getKeywords(context).joinToString(", ")) }
    val lastDelicate by DelicateItemsAlertEngine.lastAlertText.collectAsState()
    val mutexState by CrossAppMutex.state.collectAsState()
    val health by SamsungOneUiWatchdog.health.collectAsState()

    val cyan = Color(0xFF38BDF8)
    val green = Color(0xFF22C55E)
    val amber = Color(0xFFF59E0B)
    val red = Color(0xFFF87171)

    Surface(
        color = theme.cardSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, cyan.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Protección en Calle PRO (v2.1.8)", color = theme.textPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)

            // 1. Alerta de bebidas, sopas y fragiles
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0B1220), RoundedCornerShape(12.dp))
                    .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(12.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Alerta Bebidas, Sopas y Frágiles", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text("Avisa en recogida para revisar portavasos y bolsa térmica.", color = Color(0xFF94A3B8), fontSize = 11.sp)
                    }
                    Switch(checked = delicateOn, onCheckedChange = {
                        delicateOn = it
                        DelicateItemsAlertEngine.setEnabled(context, it)
                    })
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Aviso hablado (TTS)", color = Color(0xFFCBD5E1), fontSize = 12.sp)
                    Switch(checked = delicateVoice, onCheckedChange = {
                        delicateVoice = it
                        DelicateItemsAlertEngine.setVoiceEnabled(context, it)
                    })
                }
                OutlinedTextField(
                    value = kwInput,
                    onValueChange = { kwInput = it },
                    label = { Text("Palabras clave (separadas por coma)", fontSize = 11.sp) },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val saved = DelicateItemsAlertEngine.saveKeywords(context, kwInput)
                            kwInput = saved.joinToString(", ")
                            Toast.makeText(context, "Palabras clave guardadas (${saved.size})", Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = cyan),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) {
                        Text("Guardar", color = Color(0xFF04111F), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            DelicateItemsAlertEngine.resetDedupeForTest()
                            DelicateItemsAlertEngine.notifyPickupIfMatched(context, listOf("Pickup order: 2 Large Soda Drink, Hot Soup, Pizza"))
                        },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) {
                        Text("Probar alerta", color = cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                if (lastDelicate.isNotBlank()) {
                    Text("Último aviso: $lastDelicate", color = amber, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            // 2. CrossAppMutex Multi-App
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0B1220), RoundedCornerShape(12.dp))
                    .border(1.dp, if (mutexState.activePackage.isNotBlank()) amber else Color(0xFF1E293B), RoundedCornerShape(12.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("CrossAppMutex (Anti-Doble Aceptación)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text(
                            if (mutexState.activePackage.isNotBlank()) "Bloqueo activo por: ${mutexState.activePlatformLabel}"
                            else "Libre — coordina DoorDash, Uber Eats, Spark, Instacart y Flex",
                            color = if (mutexState.activePackage.isNotBlank()) amber else Color(0xFF94A3B8),
                            fontSize = 11.sp
                        )
                    }
                    Switch(checked = mutexState.enabled, onCheckedChange = { CrossAppMutex.setEnabled(context, it) })
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Permitir Add-On de la misma app", color = Color(0xFFCBD5E1), fontSize = 12.sp)
                    Switch(checked = mutexState.allowSameAppAddOn, onCheckedChange = { CrossAppMutex.setAllowSameAppAddOn(context, it) })
                }
                if (mutexState.lastConflictWarning.isNotBlank()) {
                    Text(mutexState.lastConflictWarning, color = red, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                if (mutexState.activePackage.isNotBlank()) {
                    Button(
                        onClick = { CrossAppMutex.release() },
                        colors = ButtonDefaults.buttonColors(containerColor = amber),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Liberar entrega activa (${mutexState.activePlatformLabel})", color = Color(0xFF111827), fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                    }
                }
            }

            // 3. Watchdog Samsung One UI
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0B1220), RoundedCornerShape(12.dp))
                    .border(1.dp, if (!health.batteryUnrestricted || health.isHeartbeatStale()) red else green.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    if (health.isSamsungOneUi) "Watchdog Samsung One UI" else "Watchdog de Accesibilidad (${health.manufacturer})",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
                val beatTxt = if (health.lastEventAtMs <= 0L) "Sin eventos aún (abre tu app de delivery)"
                else {
                    val sec = ((System.currentTimeMillis() - health.lastEventAtMs).coerceAtLeast(0L) / 1000L)
                    "Último latido hace ${sec}s (${health.lastPackage.ifBlank { "sistema" }})"
                }
                Text(
                    "Batería: ${if (health.batteryUnrestricted) "Sin restricciones ✓" else "Restringida (riesgo de cierre)"} • $beatTxt",
                    color = if (health.batteryUnrestricted && !health.isHeartbeatStale()) green else amber,
                    fontSize = 11.sp
                )
                if (health.isSamsungOneUi && !health.batteryUnrestricted) {
                    Text(
                        "En One UI: Batería → Sin restricciones y agrega DashPilotAuto a 'Apps nunca en suspensión'.",
                        color = Color(0xFFFDE68A),
                        fontSize = 11.sp
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { SamsungOneUiWatchdog.openBatterySettings(context) },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) {
                        Text("Batería Sin Restr.", color = cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { SamsungOneUiWatchdog.openAccessibilitySettings(context) },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) {
                        Text("Accesibilidad", color = green, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
