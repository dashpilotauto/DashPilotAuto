package com.dashpilotauto.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.engine.BatchHunterStyleDoorDashEngine
import com.dashpilotauto.app.theme.DesignSystemThemeEngine
import java.util.Locale

@Composable
fun BatchHunterStyleFiltersCard() {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        BatchHunterStyleDoorDashEngine.init(context)
        DesignSystemThemeEngine.init(context)
    }

    val tokens = DesignSystemThemeEngine.rememberTokens()
    val cfg by BatchHunterStyleDoorDashEngine.config.collectAsState()

    Surface(
        shape = tokens.cardShape,
        color = tokens.cardBackground,
        border = tokens.cardBorder,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Filtros y Límites de Evento (Estilo Batch Hunter)",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = tokens.titleColor
            )

            // Varios filtros (Coincidencia O vs Y)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Varios filtros",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = tokens.titleColor
                    )
                    Text(
                        text = if (cfg.multiFilterMatchOr) "Coincidencia O entre los filtros activos" else "Coincidencia Y (debe cumplir todos los filtros)",
                        fontSize = 11.sp,
                        color = tokens.bodyColor
                    )
                }
                Switch(
                    checked = cfg.multiFilterMatchOr,
                    onCheckedChange = { BatchHunterStyleDoorDashEngine.update(context, multiFilterMatchOr = it) }
                )
            }

            // Avisar sin pulsar vs pulsar automáticamente
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Avisar sin pulsar automáticamente",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = tokens.titleColor
                    )
                    Text(
                        text = if (cfg.notifyWithoutAutoTap) "Te avisa al coincidir sin tocar la pantalla" else "Ejecuta la acción al coincidir la oferta",
                        fontSize = 11.sp,
                        color = tokens.bodyColor
                    )
                }
                Switch(
                    checked = cfg.notifyWithoutAutoTap,
                    onCheckedChange = { BatchHunterStyleDoorDashEngine.update(context, notifyWithoutAutoTap = it) }
                )
            }

            // Rejilla de 2 columnas estilo Batch Hunter
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                FilterGridTile(
                    title = "Pago mínimo",
                    value = String.format(Locale.US, "$%.2f+", cfg.minPayDollars),
                    tokens = tokens,
                    modifier = Modifier.weight(1f)
                )
                FilterGridTile(
                    title = "Distancia máx.",
                    value = String.format(Locale.US, "%.1f mi", cfg.maxDistanceMiles),
                    tokens = tokens,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                FilterGridTile(
                    title = "Máx. paradas",
                    value = "${cfg.maxStopsOrCustomers} entregas",
                    tokens = tokens,
                    modifier = Modifier.weight(1f)
                )
                FilterGridTile(
                    title = "Zona DFW",
                    value = cfg.zoneFilterText,
                    tokens = tokens,
                    modifier = Modifier.weight(1f)
                )
            }

            Text(
                text = "Límite entre eventos: ${cfg.eventCooldownMs} ms",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = tokens.primaryAccent
            )
            Slider(
                value = cfg.eventCooldownMs.toFloat(),
                onValueChange = { BatchHunterStyleDoorDashEngine.update(context, eventCooldownMs = it.toLong()) },
                valueRange = 100f..2000f
            )
        }
    }
}

@Composable
private fun FilterGridTile(
    title: String,
    value: String,
    tokens: com.dashpilotauto.app.theme.ResolvedDesignTokens,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = tokens.buttonShape,
        color = tokens.primaryAccent.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, tokens.primaryAccent.copy(alpha = 0.28f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = tokens.titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                fontSize = 11.sp,
                color = tokens.bodyColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
