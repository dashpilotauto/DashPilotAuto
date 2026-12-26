package com.dashpilotauto.app.ui

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.data.AppThemeStyle
import com.dashpilotauto.app.engine.OrderIntelligenceProEngine
import com.dashpilotauto.app.engine.ProfitSlotMetric
import java.util.Locale

@Composable
fun OrderAssistantTabScreen(theme: AppThemeStyle) {
    val context = LocalContext.current
    LaunchedEffect(context) { OrderIntelligenceProEngine.init(context) }
    val state by OrderIntelligenceProEngine.state.collectAsState()
    val history by AppPrefs.historyRecords.collectAsState()

    var subTab by remember { mutableIntStateOf(0) } // 0=Tiendas, 1=Horarios, 2=Vuelta a Casa

    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("🚦 Tiendas", "📊 Horarios", "🏠 A Casa").forEachIndexed { idx, label ->
                val active = subTab == idx
                Button(
                    onClick = { subTab = idx },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = if (active) theme.primaryAccent else theme.elevatedSurface)
                ) {
                    Text(label, color = if (active) Color.White else theme.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }

        when (subTab) {
            0 -> StoreSpeedSemaphoreSection(theme, state.storeProfiles)
            1 -> ProfitableHoursAndZonesSection(theme, history)
            2 -> HomeReturnModeSection(theme, state.homeConfig)
        }
    }
}

@Composable
private fun StoreSpeedSemaphoreSection(
    theme: AppThemeStyle,
    profiles: List<com.dashpilotauto.app.engine.StoreWaitProfile>
) {
    val context = LocalContext.current
    var storeInput by remember { mutableStateOf("") }
    var waitMinInput by remember { mutableStateOf("5") }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card(
            colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.5.dp, Color(0xFF38BDF8)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Semáforo de Velocidad de Tiendas", color = Color(0xFF38BDF8), fontWeight = FontWeight.Black, fontSize = 15.sp)
                Text(
                    "Registra tu tiempo real de espera por tienda. La burbuja expandida te avisará con 🟢 Rápida, 🟡 Normal o 🔴 Lenta antes de aceptar.",
                    color = theme.textSecondary,
                    fontSize = 11.5.sp
                )
                OutlinedTextField(
                    value = storeInput,
                    onValueChange = { storeInput = it },
                    label = { Text("Restaurante (ej. Wingstop, Chipotle)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = waitMinInput,
                    onValueChange = { waitMinInput = it },
                    label = { Text("Minutos de espera observados") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        val mins = waitMinInput.replace(",", ".").toDoubleOrNull()
                        if (storeInput.isNotBlank() && mins != null) {
                            OrderIntelligenceProEngine.recordStoreWait(context, storeInput, mins)
                            Toast.makeText(context, "Tiempo guardado para $storeInput", Toast.LENGTH_SHORT).show()
                            storeInput = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Registrar Espera", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
            }
        }

        profiles.forEach { item ->
            val lvl = item.speedLevel
            val accent = Color(lvl.colorHex)
            Card(
                colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.2.dp, accent.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${lvl.emoji} ${item.storeName}", color = theme.textPrimary, fontWeight = FontWeight.Black, fontSize = 14.sp)
                        Text(
                            text = "${lvl.label} · Promedio ${String.format(Locale.US, "%.1f", item.avgWaitMinutes)} min (${item.samples} reg.)",
                            color = accent,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    TextButton(onClick = { OrderIntelligenceProEngine.deleteStoreProfile(context, item.storeName) }) {
                        Text("Borrar", color = Color(0xFFF87171), fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfitableHoursAndZonesSection(
    theme: AppThemeStyle,
    history: List<com.dashpilotauto.app.data.OrderHistoryRecord>
) {
    val bestSlots = remember(history) { OrderIntelligenceProEngine.computeBestTimeSlots(history) }
    val bestDays = remember(history) { OrderIntelligenceProEngine.computeBestDays(history) }
    val bestStores = remember(history) { OrderIntelligenceProEngine.computeBestStores(history) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card(
            colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.2.dp, Color(0xFF22C55E)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Mejores Franjas Horarias", color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 15.sp)
                if (bestSlots.isEmpty()) {
                    Text("Acepta órdenes en tu historial para descubrir tus mejores horas de $/mi y $/h.", color = theme.textSecondary, fontSize = 12.sp)
                } else {
                    bestSlots.forEach { slot -> ProfitRowItem(theme, slot, Color(0xFF4ADE80)) }
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.2.dp, Color(0xFF38BDF8)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Mejores Días de la Semana", color = Color(0xFF38BDF8), fontWeight = FontWeight.Black, fontSize = 15.sp)
                if (bestDays.isEmpty()) {
                    Text("Sin datos suficientes todavía.", color = theme.textSecondary, fontSize = 12.sp)
                } else {
                    bestDays.forEach { d -> ProfitRowItem(theme, d, Color(0xFF38BDF8)) }
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.2.dp, Color(0xFFF59E0B)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Top Restaurantes más Rentables", color = Color(0xFFFBBF24), fontWeight = FontWeight.Black, fontSize = 15.sp)
                if (bestStores.isEmpty()) {
                    Text("Sin restaurantes registrados en historial aún.", color = theme.textSecondary, fontSize = 12.sp)
                } else {
                    bestStores.forEach { st -> ProfitRowItem(theme, st, Color(0xFFFBBF24)) }
                }
            }
        }
    }
}

@Composable
private fun ProfitRowItem(theme: AppThemeStyle, item: ProfitSlotMetric, accent: Color) {
    Surface(color = theme.elevatedSurface, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(item.label, color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                Text("${item.ordersCount} órd. · Total $${String.format(Locale.US, "%.2f", item.totalPayout)}", color = theme.textSecondary, fontSize = 10.5.sp)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("$${String.format(Locale.US, "%.2f", item.avgDpm)}/mi", color = accent, fontWeight = FontWeight.Black, fontSize = 12.5.sp)
                Text("$${String.format(Locale.US, "%.0f", item.avgDph)}/h", color = theme.textSecondary, fontSize = 10.5.sp)
            }
        }
    }
}

@Composable
private fun HomeReturnModeSection(theme: AppThemeStyle, config: com.dashpilotauto.app.engine.HomeReturnConfig) {
    val context = LocalContext.current
    var enabled by remember(config.enabled) { mutableStateOf(config.enabled) }
    var keywords by remember(config.homeKeywordsCsv) { mutableStateOf(config.homeKeywordsCsv) }
    var maxMilesText by remember(config.maxHomeMiles) { mutableStateOf(String.format(Locale.US, "%.1f", config.maxHomeMiles)) }

    Card(
        colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.5.dp, if (enabled) Color(0xFF22C55E) else theme.borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("🏠 Modo Cierre de Turno (Vuelta a Casa)", color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 15.sp)
                    Text("Resalta en la burbuja las órdenes que te acercan a tu zona.", color = theme.textSecondary, fontSize = 11.5.sp)
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = {
                        enabled = it
                        val m = maxMilesText.replace(",", ".").toDoubleOrNull() ?: config.maxHomeMiles
                        OrderIntelligenceProEngine.updateHomeConfig(context, it, keywords, m)
                    }
                )
            }

            OutlinedTextField(
                value = keywords,
                onValueChange = { keywords = it },
                label = { Text("Zonas, calles o códigos postales de casa (separados por coma)") },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = maxMilesText,
                onValueChange = { maxMilesText = it },
                label = { Text("Distancia máxima para vuelta a casa (mi)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    val m = maxMilesText.replace(",", ".").toDoubleOrNull() ?: 8.0
                    OrderIntelligenceProEngine.updateHomeConfig(context, enabled, keywords, m)
                    Toast.makeText(context, "Modo Vuelta a Casa guardado", Toast.LENGTH_SHORT).show()
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Guardar Configuración Vuelta a Casa", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
        }
    }
}
