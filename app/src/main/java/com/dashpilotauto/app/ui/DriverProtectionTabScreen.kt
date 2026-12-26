package com.dashpilotauto.app.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.data.AppThemeStyle
import com.dashpilotauto.app.engine.DriverProtectionEngine
import com.dashpilotauto.app.service.DeliveryEvidenceManager
import java.util.Calendar
import java.util.Locale

@Composable
fun DriverProtectionTabScreen(theme: AppThemeStyle) {
    val context = LocalContext.current
    LaunchedEffect(context) { DriverProtectionEngine.init(context) }
    val state by DriverProtectionEngine.state.collectAsState()
    val history by AppPrefs.historyRecords.collectAsState()
    val activeStore by AppPrefs.activeStoreName.collectAsState()
    val activeCustomer by AppPrefs.activeCustomerName.collectAsState()

    var subTab by remember { mutableIntStateOf(0) } // 0=Evidencia GPS, 1=Auto, 2=Multi-App

    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("📸 Evidencia", "🔧 Auto", "📱 Multi-App").forEachIndexed { idx, label ->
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
            0 -> EvidenceGpsGallerySection(theme, state.evidenceList, activeStore, activeCustomer)
            1 -> CarMaintenanceSection(theme, state)
            2 -> MultiAppDailySummarySection(theme, state, history)
        }
    }
}

@Composable
private fun EvidenceGpsGallerySection(
    theme: AppThemeStyle,
    records: List<com.dashpilotauto.app.service.EvidenceRecord>,
    activeStore: String,
    activeCustomer: String
) {
    val context = LocalContext.current
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            val saved = DeliveryEvidenceManager.stampAndSaveEvidence(
                context = context,
                sourceBitmap = bitmap,
                storeName = activeStore,
                customerName = activeCustomer
            )
            if (saved != null) {
                DriverProtectionEngine.addEvidenceRecord(context, saved)
                Toast.makeText(context, "Evidencia sellada con GPS guardada en Galería", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "No se pudo guardar la foto de evidencia", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card(
            colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.5.dp, Color(0xFF38BDF8)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Galería de Evidencia con Sello GPS", color = Color(0xFF38BDF8), fontWeight = FontWeight.Black, fontSize = 15.sp)
                Text(
                    "Toma una foto de respaldo al entregar: se estampa automáticamente fecha, hora, coordenadas GPS, tienda y cliente para protegerte ante reclamos.",
                    color = theme.textSecondary,
                    fontSize = 11.5.sp
                )
                Button(
                    onClick = { cameraLauncher.launch(null) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("📸 Tomar Foto de Evidencia con GPS", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
            }
        }

        if (records.isEmpty()) {
            Text("Aún no hay fotos de evidencia registradas en la app.", color = theme.textSecondary, fontSize = 12.sp)
        } else {
            records.forEach { rec ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, theme.borderColor),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(rec.timestampText, color = Color(0xFF38BDF8), fontWeight = FontWeight.Black, fontSize = 13.sp)
                        Text(rec.gpsText, color = theme.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        Text(rec.labelText, color = theme.textSecondary, fontSize = 11.sp)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = {
                                runCatching {
                                    val share = Intent(Intent.ACTION_SEND).apply {
                                        type = "image/jpeg"
                                        putExtra(Intent.EXTRA_STREAM, Uri.parse(rec.uriString))
                                        putExtra(Intent.EXTRA_TEXT, "Evidencia de entrega • ${rec.timestampText} • ${rec.gpsText}")
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(share, "Compartir evidencia"))
                                }
                            }) { Text("Compartir", color = Color(0xFF4ADE80), fontWeight = FontWeight.Bold, fontSize = 11.sp) }
                            TextButton(onClick = { DriverProtectionEngine.deleteEvidenceRecord(context, rec.uriString) }) {
                                Text("Quitar", color = Color(0xFFF87171), fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CarMaintenanceSection(
    theme: AppThemeStyle,
    state: com.dashpilotauto.app.engine.DriverProtectionState
) {
    val context = LocalContext.current
    var manualMilesText by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card(
            colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.5.dp, Color(0xFFF59E0B)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Control de Mantenimiento del Auto", color = Color(0xFFFBBF24), fontWeight = FontWeight.Black, fontSize = 15.sp)
                Text(
                    text = String.format(Locale.US, "Millas acumuladas en ruta: %.1f mi", state.totalTrackedMiles),
                    color = theme.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                Text(
                    text = String.format(Locale.US, "Fondo recomendado de mantenimiento: ~$%.2f / día", state.recommendedDailyReserveUsd),
                    color = Color(0xFF4ADE80),
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = manualMilesText,
                        onValueChange = { manualMilesText = it },
                        label = { Text("Sumar millas manuales") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            val mi = manualMilesText.replace(",", ".").toDoubleOrNull()
                            if (mi != null && mi > 0.0) {
                                DriverProtectionEngine.recordAcceptedMiles(context, mi)
                                manualMilesText = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                    ) { Text("+ Sumar", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                }
            }
        }

        state.maintenanceItems.forEach { item ->
            val accent = if (item.isDueSoon) Color(0xFFEF4444) else Color(0xFF22C55E)
            Card(
                colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.2.dp, accent.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(item.title, color = theme.textPrimary, fontWeight = FontWeight.Black, fontSize = 14.sp)
                        Text(
                            text = if (item.isDueSoon) "⚠ Faltan ${String.format(Locale.US, "%.0f", item.remainingMiles)} mi"
                            else "Faltan ${String.format(Locale.US, "%.0f", item.remainingMiles)} mi",
                            color = accent,
                            fontWeight = FontWeight.Black,
                            fontSize = 12.sp
                        )
                    }
                    LinearProgressIndicator(
                        progress = { item.progress },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(999.dp)),
                        color = accent,
                        trackColor = theme.elevatedSurface
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = String.format(Locale.US, "%.1f / %.0f mi (Est. $%.0f)", item.milesSinceService, item.intervalMiles, item.estimatedCostUsd),
                            color = theme.textSecondary,
                            fontSize = 11.sp
                        )
                        TextButton(onClick = { DriverProtectionEngine.resetMaintenanceItem(context, item.id) }) {
                            Text("Reiniciar servicio", color = Color(0xFF38BDF8), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MultiAppDailySummarySection(
    theme: AppThemeStyle,
    state: com.dashpilotauto.app.engine.DriverProtectionState,
    history: List<com.dashpilotauto.app.data.OrderHistoryRecord>
) {
    val context = LocalContext.current
    val todayStartMs = remember {
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    val doorDashToday = remember(history, todayStartMs) {
        history.filter { it.accepted && it.timestampMs >= todayStartMs }.sumOf { it.payout }
    }
    val grandTotal = doorDashToday + state.totalOtherAppsToday

    var selectedPlatform by remember { mutableStateOf("Amazon Flex") }
    var amountText by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }
    val platforms = listOf("Amazon Flex", "Instacart", "Uber Eats", "Roadie", "Walmart / Spark")

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card(
            colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.8.dp, Color(0xFF22C55E)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("RESUMEN MULTI-APP DE HOY", color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 12.sp)
                Text(
                    text = String.format(Locale.US, "$%.2f", grandTotal),
                    color = theme.textPrimary,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Black
                )
                Text(
                    text = String.format(Locale.US, "DoorDash: $%.2f  ·  Otras Apps: $%.2f", doorDashToday, state.totalOtherAppsToday),
                    color = theme.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, theme.borderColor),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Agregar Ganancia de Otra Plataforma", color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                platforms.chunked(3).forEach { rowItems ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        rowItems.forEach { plat ->
                            val active = selectedPlatform == plat
                            Button(
                                onClick = { selectedPlatform = plat },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = if (active) Color(0xFF0284C7) else theme.elevatedSurface)
                            ) { Text(plat, color = if (active) Color.White else theme.textPrimary, fontSize = 10.sp, maxLines = 1) }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = { Text("Monto ($)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(0.9f)
                    )
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { noteText = it },
                        label = { Text("Nota (opcional)") },
                        singleLine = true,
                        modifier = Modifier.weight(1.3f)
                    )
                }
                Button(
                    onClick = {
                        val amt = amountText.replace(",", ".").toDoubleOrNull()
                        if (amt != null && amt > 0.0) {
                            DriverProtectionEngine.addMultiAppEarning(context, selectedPlatform, amt, noteText)
                            amountText = ""; noteText = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Sumar a Total de Hoy", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
            }
        }

        state.todayMultiAppEntries.forEach { entry ->
            Surface(color = theme.elevatedSurface, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(entry.platform, color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        if (entry.note.isNotBlank()) Text(entry.note, color = theme.textSecondary, fontSize = 11.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(String.format(Locale.US, "$%.2f", entry.amount), color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 14.sp)
                        TextButton(onClick = { DriverProtectionEngine.deleteMultiAppEarning(context, entry.id) }) {
                            Text("✕", color = Color(0xFFF87171), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
