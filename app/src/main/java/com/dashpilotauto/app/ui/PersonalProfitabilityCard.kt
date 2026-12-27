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

private data class MerchantProfitStat(
    val merchant: String,
    val orders: Int,
    val totalPay: Double,
    val totalMiles: Double,
    val totalMinutes: Int
) {
    val dollarsPerHour: Double get() = if (totalMinutes > 0) totalPay / (totalMinutes / 60.0) else 0.0
    val dollarsPerMile: Double get() = if (totalMiles > 0.05) totalPay / totalMiles else 0.0
}

@Composable
fun PersonalProfitabilityCard(
    cardSurface: Color,
    primaryAccent: Color,
    textPrimary: Color,
    textSecondary: Color
) {
    val history by AppPrefs.historyRecords.collectAsState()
    val accepted = remember(history) { history.filter { it.accepted && it.payout > 0.0 } }

    val merchantStats = remember(accepted) {
        accepted
            .filter { it.merchant.isNotBlank() }
            .groupBy { it.merchant.trim() }
            .map { (name, list) ->
                MerchantProfitStat(
                    merchant = name,
                    orders = list.size,
                    totalPay = list.sumOf { it.payout },
                    totalMiles = list.sumOf { it.miles },
                    totalMinutes = list.sumOf { it.minutes.coerceAtLeast(1) }
                )
            }
            .sortedByDescending { it.dollarsPerHour }
    }

    val bestHourBlock = remember(accepted) {
        val blocks = mapOf(
            "Desayuno (6am-11am)" to (6..10),
            "Almuerzo (11am-3pm)" to (11..14),
            "Tarde (3pm-5pm)" to (15..16),
            "Cena Pico (5pm-10pm)" to (17..21),
            "Madrugada (10pm-6am)" to listOf(22, 23, 0, 1, 2, 3, 4, 5)
        )
        blocks.mapNotNull { (label, hours) ->
            val items = accepted.filter { rec ->
                val cal = Calendar.getInstance().apply { timeInMillis = rec.timestampMs }
                cal.get(Calendar.HOUR_OF_DAY) in hours
            }
            if (items.isEmpty()) null else {
                val mins = items.sumOf { it.minutes.coerceAtLeast(1) }
                val pay = items.sumOf { it.payout }
                Triple(label, if (mins > 0) pay / (mins / 60.0) else 0.0, items.size)
            }
        }.maxByOrNull { it.second }
    }

    Surface(
        color = cardSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, primaryAccent.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "Tus Tiendas y Horarios Más Rentables",
                color = textPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )

            if (accepted.isEmpty()) {
                Text(
                    "Aún no hay entregas aceptadas en tu historial. En cuanto completes tus primeras órdenes, aquí verás tus tiendas top en $/h y $/mi.",
                    color = textSecondary,
                    fontSize = 12.sp
                )
            } else {
                bestHourBlock?.let { (label, dph, count) ->
                    Surface(
                        color = primaryAccent.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Mejor Franja Horaria Personal", color = primaryAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Text(label, color = textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("$${"%.2f".format(dph)}/h", color = Color(0xFF4ADE80), fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                                Text("$count órdenes", color = textSecondary, fontSize = 11.sp)
                            }
                        }
                    }
                }

                Text("Top 5 Tiendas Más Rentables", color = Color(0xFF4ADE80), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                merchantStats.take(5).forEachIndexed { idx, st ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("${idx + 1}. ${st.merchant}", color = textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text("${st.orders} ord • Total $${"%.2f".format(st.totalPay)} • $${"%.2f".format(st.dollarsPerMile)}/mi", color = textSecondary, fontSize = 11.sp)
                        }
                        Text("$${"%.2f".format(st.dollarsPerHour)}/h", color = Color(0xFF4ADE80), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }

                val slowest = merchantStats.filter { it.orders >= 2 }.takeLast(3).reversed()
                if (slowest.isNotEmpty() && merchantStats.size > 3) {
                    HorizontalDivider(color = textSecondary.copy(alpha = 0.2f))
                    Text("Tiendas Menos Rentables (Evitar en horas pico)", color = Color(0xFFF87171), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    slowest.forEach { st ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${st.merchant} (${st.orders} ord)", color = textSecondary, fontSize = 12.sp)
                            Text("$${"%.2f".format(st.dollarsPerHour)}/h", color = Color(0xFFF87171), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}
