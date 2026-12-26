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
import com.dashpilotauto.app.data.AppThemeStyle
import com.dashpilotauto.app.engine.PromoEntry
import com.dashpilotauto.app.engine.PromoTrackerEngine
import kotlinx.coroutines.delay

@Composable
fun PromosTabScreen(theme: AppThemeStyle) {
    val context = LocalContext.current
    LaunchedEffect(context) {
        PromoTrackerEngine.init(context)
        while (true) {
            PromoTrackerEngine.checkAndNotifyDueReminders(context)
            delay(60_000L)
        }
    }

    val promos by PromoTrackerEngine.promos.collectAsState()
    val todayKey = remember { PromoTrackerEngine.todayDateKey() }
    val todayPromos = promos.filter { it.dateKey == todayKey }
    val upcomingPromos = promos.filter { it.dateKey > todayKey }

    var title by remember { mutableStateOf("Peak Pay Cena") }
    var zone by remember { mutableStateOf("Plano / Richardson") }
    var bonus by remember { mutableStateOf("+$2.50") }
    var dayOffset by remember { mutableIntStateOf(0) } // 0=Hoy, 1=Mañana, 2=+2 días
    var startHourText by remember { mutableStateOf("17") }
    var endHourText by remember { mutableStateOf("21") }
    var remindHours by remember { mutableIntStateOf(2) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        Card(
            colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.5.dp, Color(0xFFF59E0B)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Seguimiento de Promociones y Peak Pay", color = Color(0xFFFBBF24), fontWeight = FontWeight.Black, fontSize = 15.sp)
                Text(
                    "Captura automática desde notificaciones de DoorDash (sin abrir la app) + agenda diaria con recordatorios horas antes.",
                    color = theme.textSecondary,
                    fontSize = 11.5.sp
                )
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Nombre de la promoción") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = zone, onValueChange = { zone = it }, label = { Text("Zona") }, singleLine = true, modifier = Modifier.weight(1.3f))
                    OutlinedTextField(value = bonus, onValueChange = { bonus = it }, label = { Text("Bono (ej. +$2.50)") }, singleLine = true, modifier = Modifier.weight(0.9f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0 to "Hoy", 1 to "Mañana", 2 to "En 2 días").forEach { (off, lbl) ->
                        Button(
                            onClick = { dayOffset = off },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(4.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = if (dayOffset == off) Color(0xFFF59E0B) else theme.elevatedSurface)
                        ) { Text(lbl, color = if (dayOffset == off) Color.Black else theme.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = startHourText, onValueChange = { startHourText = it }, label = { Text("Hora inicio (0-23)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = endHourText, onValueChange = { endHourText = it }, label = { Text("Hora fin (0-23)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Avisar antes:", color = theme.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    listOf(1, 2, 3).forEach { h ->
                        Button(
                            onClick = { remindHours = h },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = if (remindHours == h) Color(0xFF38BDF8) else theme.elevatedSurface)
                        ) { Text("${h}h", color = if (remindHours == h) Color.Black else theme.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            if (title.isNotBlank()) {
                                val sh = startHourText.toIntOrNull()?.coerceIn(0, 23) ?: 17
                                val eh = endHourText.toIntOrNull()?.coerceIn(0, 23) ?: 21
                                PromoTrackerEngine.addPromo(
                                    context,
                                    PromoEntry(
                                        id = "promo_${System.currentTimeMillis()}",
                                        title = title.trim(),
                                        zone = zone.trim().ifBlank { "DFW" },
                                        bonusText = bonus.trim().ifBlank { "+$2.00" },
                                        dateKey = PromoTrackerEngine.dateKeyOffset(dayOffset),
                                        startHour = sh,
                                        startMinute = 0,
                                        endHour = eh,
                                        endMinute = 0,
                                        remindHoursBefore = remindHours,
                                        reminderEnabled = true,
                                        source = "MANUAL"
                                    )
                                )
                                Toast.makeText(context, "Promoción guardada con aviso ${remindHours}h antes", Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                        modifier = Modifier.weight(1f)
                    ) { Text("Guardar Promoción", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp) }

                    OutlinedButton(
                        onClick = {
                            PromoTrackerEngine.sendPromoNotification(
                                context,
                                "🔥 Recordatorio de Promoción ($bonus)",
                                "$title en $zone comienza pronto. ¡Prepárate para salir!"
                            )
                        }
                    ) { Text("Probar aviso", fontSize = 11.sp, color = Color(0xFF38BDF8)) }
                }
            }
        }

        Text("Promociones de Hoy (${todayPromos.size})", color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 15.sp)
        if (todayPromos.isEmpty()) {
            Text("Sin promociones registradas para hoy. Se agregarán solas si DoorDash envía notificación o puedes añadirlas arriba.", color = theme.textSecondary, fontSize = 12.sp)
        } else {
            todayPromos.forEach { p -> PromoItemCard(theme, p) }
        }

        if (upcomingPromos.isNotEmpty()) {
            Text("Próximos Días (${upcomingPromos.size})", color = Color(0xFF38BDF8), fontWeight = FontWeight.Black, fontSize = 15.sp)
            upcomingPromos.forEach { p -> PromoItemCard(theme, p) }
        }
    }
}

@Composable
private fun PromoItemCard(theme: AppThemeStyle, promo: PromoEntry) {
    val context = LocalContext.current
    val accent = if (promo.source == "AUTO_NOTIF") Color(0xFF38BDF8) else Color(0xFFF59E0B)
    Card(
        colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.2.dp, accent.copy(alpha = 0.65f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("${promo.bonusText} · ${promo.title}", color = theme.textPrimary, fontWeight = FontWeight.Black, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Text(if (promo.source == "AUTO_NOTIF") "AUTO" else "AGENDA", color = accent, fontSize = 10.sp, fontWeight = FontWeight.Black)
            }
            Text("${promo.dateKey} · ${promo.timeRangeLabel()} · ${promo.zone}", color = theme.textSecondary, fontSize = 12.sp)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Aviso ${promo.remindHoursBefore}h antes: ${if (promo.reminderEnabled) "ACTIVO" else "OFF"}", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row {
                    TextButton(onClick = { PromoTrackerEngine.toggleReminder(context, promo.id, !promo.reminderEnabled) }) {
                        Text(if (promo.reminderEnabled) "Silenciar" else "Activar", fontSize = 11.sp)
                    }
                    TextButton(onClick = { PromoTrackerEngine.deletePromo(context, promo.id) }) {
                        Text("Borrar", color = Color(0xFFF87171), fontSize = 11.sp)
                    }
                }
            }
        }
    }
}
