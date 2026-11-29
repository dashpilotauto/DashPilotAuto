package com.dashpilotauto.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.engine.BubbleVisibilityMode
import com.dashpilotauto.app.engine.FlexToDoorDashAdapterEngine
import com.dashpilotauto.app.theme.DesignSystemThemeEngine
import java.util.Locale

@Composable
fun FlexSubFiltersAndActivityCard() {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        FlexToDoorDashAdapterEngine.init(context)
        DesignSystemThemeEngine.init(context)
    }

    val tokens = DesignSystemThemeEngine.rememberTokens()
    val useSubFilters by FlexToDoorDashAdapterEngine.useSubFilters.collectAsState()
    val immediateAccept by FlexToDoorDashAdapterEngine.immediateAcceptEnabled.collectAsState()
    val visibilityMode by FlexToDoorDashAdapterEngine.visibilityMode.collectAsState()
    val tiers by FlexToDoorDashAdapterEngine.subFilterTiers.collectAsState()
    val logs by FlexToDoorDashAdapterEngine.activityLogs.collectAsState()

    Surface(
        shape = tokens.cardShape,
        color = tokens.cardBackground,
        border = tokens.cardBorder,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Subfiltros Prioritarios, Visibilidad y Registro DoorDash",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = tokens.titleColor
            )

            // Modo de visibilidad estilo SHOW / ALWAYS SHOW / HIDE
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
            ) {
                BubbleVisibilityMode.entries.forEach { mode ->
                    val selected = visibilityMode == mode
                    OutlinedButton(
                        onClick = { FlexToDoorDashAdapterEngine.setVisibilityMode(context, mode) },
                        shape = tokens.buttonShape,
                        border = BorderStroke(
                            if (selected) 2.dp else 1.dp,
                            if (selected) tokens.acceptGreen else tokens.bodyColor.copy(alpha = 0.35f)
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = mode.label,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) tokens.acceptGreen else tokens.titleColor,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // Alternar entre filtros generales y subfiltros por prioridad
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Usar Subfiltros Prioritarios (Prioridad 1, 2, 3)",
                    fontSize = 12.sp,
                    color = tokens.titleColor,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = useSubFilters,
                    onCheckedChange = { FlexToDoorDashAdapterEngine.setUseSubFilters(context, it) }
                )
            }

            // Aceptación inmediata al detectar oferta válida
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Aceptación Inmediata al cumplir filtro",
                    fontSize = 12.sp,
                    color = tokens.titleColor,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = immediateAccept,
                    onCheckedChange = { FlexToDoorDashAdapterEngine.setImmediateAcceptEnabled(context, it) }
                )
            }

            if (useSubFilters) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                ) {
                    tiers.forEach { tier ->
                        Surface(
                            shape = tokens.buttonShape,
                            color = tokens.primaryAccent.copy(alpha = 0.10f),
                            border = BorderStroke(1.dp, tokens.primaryAccent.copy(alpha = 0.35f)),
                            modifier = Modifier.width(190.dp)
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = tier.title,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = tokens.titleColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text("Zona: ${tier.zoneHint}", fontSize = 11.sp, color = tokens.bodyColor)
                                Text(
                                    text = String.format(Locale.US, "Mín: $%.2f • $%.2f/mi", tier.minPay, tier.minDollarsPerMile),
                                    fontSize = 11.sp,
                                    color = tokens.bodyColor
                                )
                                Text(
                                    text = String.format(Locale.US, "Ritmo: $%.0f/h • Máx %.1f mi", tier.minDollarsPerHour, tier.maxMiles),
                                    fontSize = 11.sp,
                                    color = tokens.bodyColor
                                )
                            }
                        }
                    }
                }
            }

            if (logs.isNotEmpty()) {
                Text(
                    text = "Registro de Órdenes (${logs.size}):",
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = tokens.titleColor
                )
                logs.take(3).forEach { item ->
                    Text(
                        text = String.format(
                            Locale.US,
                            "[%s] %s • $%.2f • %.1f mi • %s",
                            item.timestampLabel,
                            item.merchantAndZone,
                            item.payoutDollars,
                            item.distanceMiles,
                            item.outcomeLabel
                        ),
                        fontSize = 11.sp,
                        color = tokens.bodyColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
