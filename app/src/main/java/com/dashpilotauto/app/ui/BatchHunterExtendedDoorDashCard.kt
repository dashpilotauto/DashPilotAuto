package com.dashpilotauto.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.engine.BatchHunterExtendedDoorDashModule
import com.dashpilotauto.app.theme.DesignSystemThemeEngine
import java.util.Locale

@Composable
fun BatchHunterExtendedDoorDashCard(
    acceptedCount: Int = 0,
    skippedCount: Int = 0
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        BatchHunterExtendedDoorDashModule.init(context)
        DesignSystemThemeEngine.init(context)
    }

    val tokens = DesignSystemThemeEngine.rememberTokens()
    val settings by BatchHunterExtendedDoorDashModule.settings.collectAsState()
    val rules by BatchHunterExtendedDoorDashModule.customFilters.collectAsState()

    val totalEvaluated = acceptedCount + skippedCount
    val successRateText = if (totalEvaluated > 0) {
        String.format(Locale.US, "%.0f%%", (acceptedCount.toFloat() / totalEvaluated.toFloat()) * 100f)
    } else {
        "—"
    }

    Surface(
        shape = tokens.cardShape,
        color = tokens.cardBackground,
        border = tokens.cardBorder,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Resumen de Actividad y Reglas DoorDash",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = tokens.titleColor
            )

            // Resumen estilo Recientes: Tasa de éxito | Aceptados | Omitidos
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                MetricCol("Tasa de éxito", successRateText, tokens.titleColor, tokens.bodyColor)
                MetricCol("Aceptados", "$acceptedCount", tokens.acceptGreen, tokens.bodyColor)
                MetricCol("Omitidos", "$skippedCount", tokens.rejectRed, tokens.bodyColor)
            }

            HorizontalDivider(color = tokens.bodyColor.copy(alpha = 0.2f))

            // Etiquetas de entrega: Solo entrega / Comprar y entregar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Solo entrega", fontSize = 13.sp, color = tokens.titleColor, modifier = Modifier.weight(1f))
                Switch(
                    checked = settings.deliveryOnlyEnabled,
                    onCheckedChange = { BatchHunterExtendedDoorDashModule.updateSettings(context, deliveryOnlyEnabled = it) }
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Comprar y entregar", fontSize = 13.sp, color = tokens.titleColor, modifier = Modifier.weight(1f))
                Switch(
                    checked = settings.shopAndDeliverEnabled,
                    onCheckedChange = { BatchHunterExtendedDoorDashModule.updateSettings(context, shopAndDeliverEnabled = it) }
                )
            }

            // Lista dinámica de filtros con + Añadir filtro
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("FILTROS (${rules.size})", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = tokens.bodyColor)
                OutlinedButton(
                    onClick = {
                        val idx = rules.size + 1
                        BatchHunterExtendedDoorDashModule.addCustomFilter(
                            title = "Filtro DFW #$idx",
                            conditionSummary = String.format(Locale.US, "Mín $%.2f • Máx %.1f mi", 7.0 + idx, 5.0 + idx),
                            minPay = 7.0 + idx,
                            maxMiles = 5.0 + idx
                        )
                    },
                    shape = tokens.buttonShape,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = tokens.primaryAccent)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Añadir filtro", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = tokens.primaryAccent, maxLines = 1, softWrap = false)
                }
            }

            rules.forEach { rule ->
                Surface(
                    shape = tokens.buttonShape,
                    color = tokens.primaryAccent.copy(alpha = 0.06f),
                    border = BorderStroke(1.dp, tokens.bodyColor.copy(alpha = 0.2f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = rule.title,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = tokens.titleColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = rule.conditionSummary,
                                fontSize = 11.sp,
                                color = tokens.bodyColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Switch(
                            checked = rule.enabled,
                            onCheckedChange = { BatchHunterExtendedDoorDashModule.toggleCustomFilter(rule.id, it) }
                        )
                        if (rules.size > 1) {
                            IconButton(onClick = { BatchHunterExtendedDoorDashModule.removeCustomFilter(rule.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = null, tint = tokens.rejectRed)
                            }
                        }
                    }
                }
            }

            // Tiempos y alertas
            Text(
                text = "Retardo pulsación: ${settings.tapDelayMs}ms • Desplazamiento: ${settings.scrollSpeedMs}ms • Límite eventos: ${settings.eventLimitMs}ms",
                fontSize = 11.sp,
                color = tokens.bodyColor
            )
            Slider(
                value = settings.tapDelayMs.toFloat(),
                onValueChange = { BatchHunterExtendedDoorDashModule.updateSettings(context, tapDelayMs = it.toLong()) },
                valueRange = 0f..1000f
            )
        }
    }
}

@Composable
private fun MetricCol(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color,
    labelColor: androidx.compose.ui.graphics.Color
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = value, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = valueColor)
        Text(text = label, fontSize = 11.sp, color = labelColor)
    }
}
