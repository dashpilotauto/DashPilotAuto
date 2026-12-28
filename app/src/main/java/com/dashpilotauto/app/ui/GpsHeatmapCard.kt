package com.dashpilotauto.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.engine.GeoGateManager
import com.dashpilotauto.app.engine.GpsHeatmapEngine
import com.dashpilotauto.app.engine.HeatmapTimeFilter
import com.dashpilotauto.app.engine.HeatmapZone
import java.util.Locale

@Composable
fun GpsHeatmapCard(
    textPrimary: Color,
    textSecondary: Color,
    accentColor: Color,
    cardSurface: Color = Color(0xFF0B1220)
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        GpsHeatmapEngine.init(context)
    }

    val allPoints by GpsHeatmapEngine.points.collectAsState()
    val currentLoc by GpsHeatmapEngine.lastLocation.collectAsState()
    var selectedFilter by remember { mutableStateOf(HeatmapTimeFilter.ALL) }
    var selectedCellKey by remember { mutableStateOf<String?>(null) }
    var manualLabel by remember { mutableStateOf("") }
    var savingPin by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf("") }
    var statusIsError by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }

    val zones = remember(allPoints, selectedFilter) {
        GpsHeatmapEngine.aggregateZones(allPoints, selectedFilter)
    }
    val maxDph = remember(zones) {
        zones.filter { it.hasOrders }.maxOfOrNull { it.dollarsPerHour }?.coerceAtLeast(1.0) ?: 1.0
    }

    val neonGreen = Color(0xFF22C55E)
    val amber = Color(0xFFF59E0B)
    val coralRed = Color(0xFFEF4444)
    val hudCyan = Color(0xFF38BDF8)

    Surface(
        color = cardSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, hudCyan.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Radar GPS de Mejores Zonas ($/hr)",
                        color = textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Cuadrantes reales (~1 km) • ${allPoints.size} reg.",
                        color = textSecondary,
                        fontSize = 10.sp
                    )
                }
                if (allPoints.isNotEmpty()) {
                    if (confirmClear) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(
                                onClick = {
                                    GpsHeatmapEngine.clearAll(context)
                                    selectedCellKey = null
                                    confirmClear = false
                                    statusIsError = false
                                    statusMsg = "Mapa reiniciado."
                                },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                modifier = Modifier.height(26.dp)
                            ) {
                                Text("Sí, borrar", color = coralRed, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                            TextButton(
                                onClick = { confirmClear = false },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                modifier = Modifier.height(26.dp)
                            ) {
                                Text("No", color = textSecondary, fontSize = 10.sp)
                            }
                        }
                    } else {
                        TextButton(
                            onClick = { confirmClear = true },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            modifier = Modifier.height(26.dp)
                        ) {
                            Text("Limpiar", color = coralRed, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Filtros por franja horaria
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                HeatmapTimeFilter.values().forEach { f ->
                    val active = selectedFilter == f
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) hudCyan.copy(alpha = 0.22f) else Color(0xFF111827))
                            .border(
                                1.dp,
                                if (active) hudCyan else Color(0xFF263349),
                                RoundedCornerShape(10.dp)
                            )
                            .clickable {
                                selectedFilter = f
                                selectedCellKey = null
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            f.label,
                            color = if (active) Color.White else textSecondary,
                            fontSize = 10.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }

            // Radar visual táctico HUD
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF050A14))
                    .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(14.dp))
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val center = Offset(w / 2f, h / 2f)
                    val maxR = (minOf(w, h) / 2f - 10f).coerceAtLeast(10f)

                    // Anillos concéntricos y cruceta
                    listOf(0.33f, 0.66f, 1.0f).forEach { ring ->
                        drawCircle(
                            color = hudCyan.copy(alpha = 0.14f),
                            radius = maxR * ring,
                            center = center,
                            style = Stroke(width = 1f)
                        )
                    }
                    drawLine(hudCyan.copy(alpha = 0.12f), Offset(0f, h / 2f), Offset(w, h / 2f), strokeWidth = 1f)
                    drawLine(hudCyan.copy(alpha = 0.12f), Offset(w / 2f, 0f), Offset(w / 2f, h), strokeWidth = 1f)

                    val allLats = ArrayList<Double>()
                    val allLngs = ArrayList<Double>()
                    zones.forEach {
                        allLats.add(it.centerLat)
                        allLngs.add(it.centerLng)
                    }
                    currentLoc?.let {
                        allLats.add(it.first)
                        allLngs.add(it.second)
                    }

                    if (allLats.isNotEmpty()) {
                        val minLat = allLats.minOrNull() ?: 0.0
                        val maxLat = allLats.maxOrNull() ?: 0.0
                        val minLng = allLngs.minOrNull() ?: 0.0
                        val maxLng = allLngs.maxOrNull() ?: 0.0
                        val spanLat = maxOf(maxLat - minLat, 0.018)
                        val spanLng = maxOf(maxLng - minLng, 0.018)
                        val midLat = (minLat + maxLat) / 2.0
                        val midLng = (minLng + maxLng) / 2.0
                        val pad = 26f

                        fun toOffset(lat: Double, lng: Double): Offset {
                            val nx = ((lng - midLng) / spanLng).coerceIn(-0.46, 0.46).toFloat()
                            val ny = (-(lat - midLat) / spanLat).coerceIn(-0.46, 0.46).toFloat()
                            return Offset(
                                x = w / 2f + nx * (w - pad * 2f),
                                y = h / 2f + ny * (h - pad * 2f)
                            )
                        }

                        zones.forEach { z ->
                            val pt = toOffset(z.centerLat, z.centerLng)
                            val intensity = if (z.hasOrders) (z.dollarsPerHour / maxDph).coerceIn(0.15, 1.0).toFloat() else 0.55f
                            val haloColor = when {
                                !z.hasOrders -> hudCyan
                                intensity >= 0.70f -> neonGreen
                                intensity >= 0.40f -> amber
                                else -> coralRed
                            }
                            val isSelected = selectedCellKey == z.cellKey
                            val haloRadius = (20f + 26f * intensity + if (isSelected) 10f else 0f).coerceAtLeast(10f)

                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        haloColor.copy(alpha = if (isSelected) 0.85f else 0.65f),
                                        haloColor.copy(alpha = 0.22f),
                                        Color.Transparent
                                    ),
                                    center = pt,
                                    radius = haloRadius
                                ),
                                radius = haloRadius,
                                center = pt
                            )
                            drawCircle(
                                color = if (isSelected) Color.White else haloColor,
                                radius = if (isSelected) 6.5f else 4.5f,
                                center = pt
                            )
                        }

                        currentLoc?.let { (lat, lng) ->
                            val me = toOffset(lat, lng)
                            drawCircle(
                                color = hudCyan.copy(alpha = 0.35f),
                                radius = 10f,
                                center = me
                            )
                            drawCircle(
                                color = Color.White,
                                radius = 3.8f,
                                center = me
                            )
                        }
                    }
                }

                // Leyenda compacta
                Row(
                    modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LegendDot(neonGreen, "Top $/hr")
                    LegendDot(amber, "Media")
                    LegendDot(coralRed, "Fría")
                    LegendDot(hudCyan, "Pin")
                }

                if (zones.isEmpty()) {
                    Text(
                        "Sin puntos GPS en esta franja.\nAcepta ofertas o guarda una zona manual.",
                        color = textSecondary,
                        fontSize = 11.sp,
                        modifier = Modifier.align(Alignment.Center).padding(horizontal = 16.dp)
                    )
                }
            }

            // Guardado manual de zona caliente en 1 toque
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = manualLabel,
                    onValueChange = { manualLabel = it.take(36) },
                    label = { Text("Etiqueta opcional (ej. Plaza Norte)", fontSize = 10.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    enabled = !savingPin,
                    onClick = {
                        savingPin = true
                        statusMsg = "Leyendo GPS..."
                        statusIsError = false
                        GpsHeatmapEngine.saveManualZone(context, manualLabel) { ok, msg ->
                            savingPin = false
                            statusIsError = !ok
                            statusMsg = msg
                            if (ok) manualLabel = ""
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = hudCyan),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(
                        if (savingPin) "..." else "+ Zona",
                        color = Color(0xFF04111F),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            if (statusMsg.isNotBlank()) {
                Text(
                    statusMsg,
                    color = if (statusIsError) Color(0xFFF87171) else neonGreen,
                    fontSize = 10.sp
                )
            }

            // Ranking Top Zonas con navegación a Google Maps
            if (zones.isNotEmpty()) {
                Text(
                    "Top Zonas (${selectedFilter.label}):",
                    color = textPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                zones.take(5).forEachIndexed { idx, zone ->
                    val isSelected = selectedCellKey == zone.cellKey
                    val distKm = currentLoc?.let { (lat, lng) ->
                        GeoGateManager.distanceMeters(lat, lng, zone.centerLat, zone.centerLng) / 1609.34
                    }
                    val metricColor = when {
                        !zone.hasOrders -> hudCyan
                        (zone.dollarsPerHour / maxDph) >= 0.70 -> neonGreen
                        (zone.dollarsPerHour / maxDph) >= 0.40 -> amber
                        else -> coralRed
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) Color(0xFF172554) else Color(0xFF0F172A))
                            .border(
                                1.dp,
                                if (isSelected) hudCyan else Color(0xFF1E293B),
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { selectedCellKey = if (isSelected) null else zone.cellKey }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                "#${idx + 1} ${zone.label}",
                                color = textPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val sub = if (zone.hasOrders) {
                                val distTxt = distKm?.let { " • ${String.format(Locale.US, "%.1f", it)} mi" }.orEmpty()
                                "${zone.ordersCount} ord • $${String.format(Locale.US, "%.2f", zone.dollarsPerMile)}/mi • ${zone.dominantSlot}$distTxt"
                            } else {
                                val distTxt = distKm?.let { " • ${String.format(Locale.US, "%.1f", it)} mi" }.orEmpty()
                                "Pin manual • ${zone.dominantSlot}$distTxt"
                            }
                            Text(sub, color = textSecondary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                if (zone.hasOrders && zone.dollarsPerHour > 0.0)
                                    "$${String.format(Locale.US, "%.0f", zone.dollarsPerHour)}/h"
                                else "PIN",
                                color = metricColor,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            TextButton(
                                onClick = { openZoneInMaps(context, zone) },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                modifier = Modifier.height(26.dp)
                            ) {
                                Text("Navegar", color = accentColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                            if (!zone.hasOrders) {
                                TextButton(
                                    onClick = {
                                        GpsHeatmapEngine.removeZone(context, zone.cellKey)
                                        if (selectedCellKey == zone.cellKey) selectedCellKey = null
                                    },
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                    modifier = Modifier.height(26.dp)
                                ) {
                                    Text("×", color = coralRed, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(color))
        Text(label, color = Color(0xFFCBD5E1), fontSize = 9.sp)
    }
}

private fun openZoneInMaps(context: Context, zone: HeatmapZone) {
    val latStr = String.format(Locale.US, "%.6f", zone.centerLat)
    val lngStr = String.format(Locale.US, "%.6f", zone.centerLng)
    val geoUri = Uri.parse("geo:$latStr,$lngStr?q=$latStr,$lngStr(${Uri.encode(zone.label)})")
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, geoUri))
    }.onFailure {
        val webUri = Uri.parse("https://www.google.com/maps/search/?api=1&query=$latStr,$lngStr")
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, webUri))
        }.onFailure {
            Toast.makeText(context, "No hay app de mapas disponible.", Toast.LENGTH_SHORT).show()
        }
    }
}
