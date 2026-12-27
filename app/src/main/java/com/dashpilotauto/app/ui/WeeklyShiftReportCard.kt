package com.dashpilotauto.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.data.AppPrefs
import java.util.Calendar
import kotlin.math.abs

private const val IRS_RATE_PER_MILE = 0.70

private data class WeeklyReportStats(
    val curEarnings: Double,
    val prevEarnings: Double,
    val deltaPct: Double?,
    val curOrders: Int,
    val curTotalSeen: Int,
    val curMiles: Double,
    val curDph: Double,
    val irsDeduction: Double,
    val netAfterIrs: Double,
    val avgPerOrder: Double,
    val bestDayLabel: String,
    val bestSlotLabel: String
)

@Composable
fun WeeklyShiftReportCard(
    cardSurface: Color,
    primaryAccent: Color,
    textPrimary: Color,
    textSecondary: Color
) {
    val history by AppPrefs.historyRecords.collectAsState()

    val stats = remember(history) {
        val now = System.currentTimeMillis()
        val weekMs = 7L * 24L * 3600L * 1000L
        val curStart = now - weekMs
        val prevStart = now - (2L * weekMs)

        val curAll = history.filter { it.timestampMs in curStart..now }
        val curAccepted = curAll.filter { it.accepted }
        val prevAccepted = history.filter { it.accepted && it.timestampMs in prevStart until curStart }

        val curEarn = curAccepted.sumOf { it.payout }
        val prevEarn = prevAccepted.sumOf { it.payout }
        val deltaPct = if (prevEarn > 0.01) ((curEarn - prevEarn) / prevEarn) * 100.0 else null

        val curMiles = curAccepted.sumOf { it.miles.coerceAtLeast(0.0) }
        val curMins = curAccepted.sumOf { it.minutes.coerceAtLeast(1) }
        val curDph = if (curMins > 0) curEarn / (curMins / 60.0) else 0.0
        val irsDed = curMiles * IRS_RATE_PER_MILE
        val netIrs = (curEarn - irsDed).coerceAtLeast(0.0)
        val avgOrder = if (curAccepted.isNotEmpty()) curEarn / curAccepted.size else 0.0

        val dayNames = mapOf(
            Calendar.SUNDAY to "Domingo",
            Calendar.MONDAY to "Lunes",
            Calendar.TUESDAY to "Martes",
            Calendar.WEDNESDAY to "Miércoles",
            Calendar.THURSDAY to "Jueves",
            Calendar.FRIDAY to "Viernes",
            Calendar.SATURDAY to "Sábado"
        )
        val dayTotals = mutableMapOf<Int, Double>()
        val slotTotals = mutableMapOf<String, Double>()

        curAccepted.forEach { rec ->
            val cal = Calendar.getInstance().apply { timeInMillis = rec.timestampMs }
            val dow = cal.get(Calendar.DAY_OF_WEEK)
            dayTotals[dow] = (dayTotals[dow] ?: 0.0) + rec.payout

            val hr = cal.get(Calendar.HOUR_OF_DAY)
            val slot = when (hr) {
                in 5..10 -> "Desayuno (5–11h)"
                in 11..15 -> "Almuerzo (11–16h)"
                in 16..21 -> "Cena (16–22h)"
                else -> "Madrugada (22–5h)"
            }
            slotTotals[slot] = (slotTotals[slot] ?: 0.0) + rec.payout
        }

        val bestDayEntry = dayTotals.maxByOrNull { it.value }
        val bestDayLabel = if (bestDayEntry != null) {
            "${dayNames[bestDayEntry.key] ?: "Día"} ($${"%.0f".format(bestDayEntry.value)})"
        } else "Sin datos aún"

        val bestSlotEntry = slotTotals.maxByOrNull { it.value }
        val bestSlotLabel = if (bestSlotEntry != null) {
            "${bestSlotEntry.key} ($${"%.0f".format(bestSlotEntry.value)})"
        } else "Sin datos aún"

        WeeklyReportStats(
            curEarnings = curEarn,
            prevEarnings = prevEarn,
            deltaPct = deltaPct,
            curOrders = curAccepted.size,
            curTotalSeen = curAll.size,
            curMiles = curMiles,
            curDph = curDph,
            irsDeduction = irsDed,
            netAfterIrs = netIrs,
            avgPerOrder = avgOrder,
            bestDayLabel = bestDayLabel,
            bestSlotLabel = bestSlotLabel
        )
    }

    val deltaColor = when {
        stats.deltaPct == null -> Color(0xFF38BDF8)
        stats.deltaPct >= 0.0 -> Color(0xFF22C55E)
        else -> Color(0xFFEF4444)
    }
    val deltaText = when {
        stats.deltaPct == null -> "Primera semana registrada"
        stats.deltaPct >= 0.0 -> "+${"%.1f".format(stats.deltaPct)}% vs. semana pasada ($${"%.2f".format(stats.prevEarnings)})"
        else -> "-${"%.1f".format(abs(stats.deltaPct))}% vs. semana pasada ($${"%.2f".format(stats.prevEarnings)})"
    }
    val arPct = if (stats.curTotalSeen > 0) (stats.curOrders * 100.0 / stats.curTotalSeen) else 0.0

    Surface(
        color = cardSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, primaryAccent.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Inteligencia de Turnos (7 días)", color = textPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text("$${"%.2f".format(stats.curEarnings)}", color = Color(0xFF22C55E), fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            }

            Surface(
                color = deltaColor.copy(alpha = 0.14f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    deltaText,
                    color = deltaColor,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                )
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricMiniBox("Ritmo Semanal", "$${"%.2f".format(stats.curDph)}/h", Color(0xFF38BDF8), Modifier.weight(1f))
                MetricMiniBox("Promedio/Orden", "$${"%.2f".format(stats.avgPerOrder)}", Color(0xFFA78BFA), Modifier.weight(1f))
                MetricMiniBox("Aceptación", "${"%.0f".format(arPct)}%", Color(0xFFF59E0B), Modifier.weight(1f))
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricMiniBox("Deducción IRS", "-$${"%.2f".format(stats.irsDeduction)}", Color(0xFF94A3B8), Modifier.weight(1f))
                MetricMiniBox("Neto Est. IRS", "$${"%.2f".format(stats.netAfterIrs)}", Color(0xFF22C55E), Modifier.weight(1f))
            }

            HorizontalDivider(color = textSecondary.copy(alpha = 0.18f))

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Mejor día: ${stats.bestDayLabel}", color = textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text("Mejor horario: ${stats.bestSlotLabel}", color = textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "Resumen: ${stats.curOrders} órdenes aceptadas • ${"%.1f".format(stats.curMiles)} millas",
                    color = textSecondary,
                    fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
private fun MetricMiniBox(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Surface(
        color = Color(0xFF0B1222),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, color = Color(0xFF94A3B8), fontSize = 10.sp)
            Text(value, color = accent, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
        }
    }
}
