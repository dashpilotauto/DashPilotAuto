package com.dashpilotauto.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.dashpilotauto.app.data.OrderHistoryRecord
import com.dashpilotauto.app.engine.DriverAnalyticsProEngine
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun DriverAnalyticsProCard(
    history: List<OrderHistoryRecord>,
    nowMs: Long
) {
    val zone = ZoneId.systemDefault()

    val report = remember(history, nowMs, zone) {
        DriverAnalyticsProEngine.calculate(
            records = history,
            nowMs = nowMs,
            zoneId = zone
        )
    }

    var expanded by remember { mutableStateOf(true) }

    val green = Color(0xFF20B881)

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Intelligence Analytics PRO",
                        style = MaterialTheme.typography.titleMedium
                    )

                    Text(
                        "Últimos 7 días",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                TextButton(
                    onClick = { expanded = !expanded }
                ) {
                    Text(if (expanded) "Ocultar" else "Ver")
                }
            }

            Text(
                analyticsMoney(report.gross),
                style = MaterialTheme.typography.headlineLarge,
                color = green
            )

            Text(
                "Importe registrado en ofertas aceptadas",
                style = MaterialTheme.typography.bodySmall
            )

            if (expanded) {

                val maxGross = report.days
                    .mapNotNull { it.gross }
                    .maxOrNull()
                    ?.takeIf { it > 0.0 } ?: 1.0

                val formatter = DateTimeFormatter.ofPattern(
                    "EEE",
                    Locale("es", "US")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(130.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    report.days.forEach { day ->

                        val fraction = ((day.gross ?: 0.0) / maxGross)
                            .coerceIn(0.0, 1.0)

                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {

                            Text(
                                day.gross?.let {
                                    String.format(Locale.US, "$%.0f", it)
                                } ?: "--",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(
                                        if (day.gross == null) 2.dp
                                        else (fraction * 85.0)
                                            .coerceAtLeast(2.0).dp
                                    )
                                    .background(
                                        color = if (day.gross == null) {
                                            MaterialTheme.colorScheme.outline
                                        } else {
                                            green
                                        },
                                        shape = RoundedCornerShape(6.dp)
                                    )
                            )

                            Text(
                                day.date.format(formatter),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                        }
                    }
                }

                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(Modifier.weight(1f)) {
                        AnalyticsMetric(
                            "Pago promedio",
                            analyticsMoney(report.averagePayment)
                        )

                        Spacer(Modifier.height(12.dp))

                        AnalyticsMetric(
                            "Aceptadas",
                            report.accepted.toString()
                        )

                        Spacer(Modifier.height(12.dp))

                        AnalyticsMetric(
                            "Valor rechazado",
                            analyticsMoney(report.rejectedValue)
                        )
                    }

                    Column(Modifier.weight(1f)) {
                        AnalyticsMetric(
                            "Pago por milla",
                            report.dollarsPerMile?.let {
                                analyticsMoney(it) + "/mi"
                            } ?: "Sin datos"
                        )

                        Spacer(Modifier.height(12.dp))

                        AnalyticsMetric(
                            "Rechazadas",
                            report.rejected.toString()
                        )

                        Spacer(Modifier.height(12.dp))

                        AnalyticsMetric(
                            "Aceptación local",
                            report.acceptanceRate?.let {
                                String.format(Locale.US, "%.1f%%", it)
                            } ?: "Sin datos"
                        )
                    }
                }

                HorizontalDivider()

                Text(
                    "Restaurantes destacados",
                    style = MaterialTheme.typography.titleMedium
                )

                if (report.stores.isEmpty()) {
                    Text(
                        "Se necesitan al menos dos ofertas con pago y millas " +
                            "válidos de un mismo restaurante.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                report.stores.forEachIndexed { index, store ->

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            "#${index + 1}",
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.titleMedium
                        )

                        Column(Modifier.weight(1f)) {
                            Text(
                                store.merchant,
                                style = MaterialTheme.typography.bodyMedium
                            )

                            Text(
                                "${store.measuredOrders} ofertas medidas",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }

                        Text(
                            analyticsMoney(store.dollarsPerMile) + "/mi",
                            color = green,
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                }

                HorizontalDivider()

                Text(
                    "Actividad por horario",
                    style = MaterialTheme.typography.titleMedium
                )

                val maxSlot = report.timeSlots
                    .maxOfOrNull { it.total }
                    ?.coerceAtLeast(1) ?: 1

                report.timeSlots.forEach { slot ->
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                slot.label,
                                style = MaterialTheme.typography.bodySmall
                            )

                            Text(
                                "${slot.total} ofertas",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }

                        LinearProgressIndicator(
                            progress = {
                                slot.total.toFloat() / maxSlot.toFloat()
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                report.busiestSlot?.let { slot ->

                    Text(
                        "Mayor actividad registrada: ${slot.label}",
                        color = green,
                        style = MaterialTheme.typography.titleSmall
                    )
                }

                Text(
                    "Estadísticas del historial local disponible. " +
                        "La aceptación local no es el AR oficial de DoorDash. " +
                        "Las ofertas no equivalen a entregas completadas " +
                        "ni a pagos confirmados.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun AnalyticsMetric(label: String, value: String) {
    Text(
        label,
        style = MaterialTheme.typography.bodySmall
    )

    Text(
        value,
        style = MaterialTheme.typography.titleMedium
    )
}

private fun analyticsMoney(value: Double?): String =
    value?.takeIf { it.isFinite() }
        ?.let { String.format(Locale.US, "$%.2f", it) }
        ?: "Sin datos"
