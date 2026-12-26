package com.dashpilotauto.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.dashpilotauto.app.engine.*
import java.util.Locale

@Composable
fun SmartProfitAnalysisCard(
    profile: FilterProfile,
    features: IndependentFeatureToggles,
    economics: OfferEconomics,
    originalDecision: String?
) {
    var presetIndex by rememberSaveable {
        mutableIntStateOf(0)
    }

    var extraMiles by rememberSaveable {
        mutableFloatStateOf(0f)
    }

    var extraWait by rememberSaveable {
        mutableFloatStateOf(0f)
    }

    var minimumNet by rememberSaveable {
        mutableFloatStateOf(0f)
    }

    var expanded by rememberSaveable {
        mutableStateOf(true)
    }

    val currentTargets = SmartProfitTargets(
        name = "Filtros actuales del laboratorio",

        minimumPay = profile.minPayoutDollars
            .takeIf { profile.minPayoutEnabled },

        minimumDpm = profile.minDollarsPerMile
            .takeIf { profile.minDollarsPerMileEnabled },

        minimumDph = profile.minDollarsPerHour
            .takeIf { profile.minDollarsPerHourEnabled },

        maximumMiles = profile.maxMiles
            .takeIf { profile.milesRangeEnabled },

        minimumMiles = profile.minMiles
            .takeIf { profile.milesRangeEnabled },

        maximumMinutes = profile.maxMinutes
            .takeIf { profile.minutesRangeEnabled },

        minimumMinutes = profile.minMinutes
            .takeIf { profile.minutesRangeEnabled },

        maximumMinutesPerMile = profile.maxMinutesPerMile
            .takeIf { features.bottleneckDetectorEnabled &&
                features.bottleneckMaxMinPerMileEnabled }
    )

    val profiles = listOf(currentTargets) +
        SmartProfitScoreEngine.presets

    val selected = profiles[
        presetIndex.coerceIn(0, profiles.lastIndex)
    ].copy(
        minimumNet = minimumNet.toDouble()
            .takeIf { it > 0.0 }
    )

    val originalCost = economics.estimatedOperatingCost
    val originalDistance = economics.projectedMiles

    val rate = if (
        originalCost != null &&
        originalDistance != null &&
        originalDistance > 0
    ) {
        (originalCost / originalDistance)
            .takeIf { it.isFinite() && it >= 0 }
    } else null

    val report = remember(
        economics, selected, rate, extraMiles, extraWait
    ) {
        SmartProfitScoreEngine.analyze(
            payout = economics.grossPayout,
            miles = economics.offerMiles,
            minutes = economics.offerMinutes,
            costPerMile = rate,
            targets = selected,
            extraMiles = extraMiles.toDouble(),
            extraMinutes = extraWait.toInt()
        )
    }

    val green = Color(0xFF20B981)

    val scoreColor = when {
        report.score == null ->
            MaterialTheme.colorScheme.onSurfaceVariant
        report.failed > 0 ->
            MaterialTheme.colorScheme.error
        report.score >= 85 -> green
        else -> MaterialTheme.colorScheme.primary
    }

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
                        "Smart Profit Intelligence PRO",
                        style = MaterialTheme.typography.titleMedium
                    )

                    Text(
                        "Análisis de escenarios",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                TextButton(
                    onClick = { expanded = !expanded }
                ) {
                    Text(if (expanded) "Ocultar" else "Ver")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Box(
                    modifier = Modifier.size(94.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        progress = {
                            (report.score ?: 0) / 100f
                        },
                        modifier = Modifier.fillMaxSize(),
                        color = scoreColor,
                        strokeWidth = 7.dp,
                        trackColor =
                            MaterialTheme.colorScheme.outlineVariant
                    )

                    Column(
                        horizontalAlignment =
                            Alignment.CenterHorizontally
                    ) {
                        Text(
                            report.score?.toString() ?: "--",
                            style = MaterialTheme.typography.headlineLarge,
                            color = scoreColor
                        )

                        Text(
                            "de 100",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }

                Column(Modifier.weight(1f)) {

                    Text(
                        profitMoney(report.estimatedNet),
                        style = MaterialTheme.typography.headlineMedium,
                        color = green
                    )

                    Text(
                        "Neto estimado",
                        style = MaterialTheme.typography.bodySmall
                    )

                    Text(
                        profitMoney(report.dollarsPerMile) + "/mi"
                    )

                    Text(
                        profitMoney(report.dollarsPerHour) + "/h"
                    )
                }
            }

            Text(
                report.verdict,
                color = scoreColor,
                style = MaterialTheme.typography.titleSmall
            )

            if (expanded) {

                HorizontalDivider()

                Text(
                    "Perfil de análisis",
                    style = MaterialTheme.typography.titleSmall
                )

                profiles.forEachIndexed { index, item ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = presetIndex == index,
                            onClick = { presetIndex = index }
                        )

                        Text(
                            item.name,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }

                HorizontalDivider()

                Text(
                    "Simulación de ruta",
                    style = MaterialTheme.typography.titleSmall
                )

                Text(
                    "Millas adicionales: " +
                        String.format(Locale.US, "%.1f mi", extraMiles)
                )

                Slider(
                    value = extraMiles,
                    onValueChange = { extraMiles = it },
                    valueRange = 0f..15f,
                    steps = 29
                )

                Text(
                    "Espera adicional: ${extraWait.toInt()} min"
                )

                Slider(
                    value = extraWait,
                    onValueChange = { extraWait = it },
                    valueRange = 0f..40f,
                    steps = 39
                )

                Text(
                    if (minimumNet == 0f) {
                        "Filtro de beneficio neto: desactivado"
                    } else {
                        "Beneficio neto mínimo: " +
                            profitMoney(minimumNet.toDouble())
                    }
                )

                Slider(
                    value = minimumNet,
                    onValueChange = { minimumNet = it },
                    valueRange = 0f..25f,
                    steps = 49
                )

                OutlinedButton(
                    onClick = {
                        presetIndex = 0
                        extraMiles = 0f
                        extraWait = 0f
                        minimumNet = 0f
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Restablecer análisis")
                }

                HorizontalDivider()

                Text(
                    "Distancia total: " +
                        profitNumber(report.projectedMiles) + " mi"
                )

                Text(
                    "Tiempo total: " +
                        (report.projectedMinutes?.toString() ?: "--") +
                        " min"
                )

                Text(
                    "Costo estimado: " +
                        profitMoney(report.operatingCost)
                )

                HorizontalDivider()

                Text(
                    "Evaluación detallada",
                    style = MaterialTheme.typography.titleMedium
                )

                Text(
                    "${report.passed} cumplidos · " +
                        "${report.failed} incumplidos · " +
                        "${report.unknown} sin datos"
                )

                report.rules.forEach { rule ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement =
                            Arrangement.spacedBy(10.dp)
                    ) {

                        Column(Modifier.weight(1f)) {
                            Text(
                                rule.label,
                                style = MaterialTheme.typography.bodyMedium
                            )

                            Text(
                                profitNumber(rule.actual) +
                                    " / objetivo " +
                                    profitNumber(rule.target),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }

                        Text(
                            when (rule.passed) {
                                true -> "Cumple"
                                false -> "No cumple"
                                null -> "Sin datos"
                            },
                            color = when (rule.passed) {
                                true -> green
                                false ->
                                    MaterialTheme.colorScheme.error
                                null ->
                                    MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }

                HorizontalDivider()

                Text(
                    "Resultado del motor central original",
                    style = MaterialTheme.typography.titleSmall
                )

                Text(
                    originalDecision
                        ?: "Sin evaluación central disponible"
                )

                Text(
                    "La puntuación mide el cumplimiento económico " +
                        "de los objetivos seleccionados. " +
                        "No representa una probabilidad de ganancia. " +
                        "Los escenarios no modifican las reglas activas " +
                        "ni ejecutan acciones en DoorDash.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun profitMoney(value: Double?): String =
    value?.takeIf { it.isFinite() }
        ?.let { String.format(Locale.US, "$%.2f", it) }
        ?: "--"

private fun profitNumber(value: Double?): String =
    value?.takeIf { it.isFinite() }
        ?.let { String.format(Locale.US, "%.2f", it) }
        ?: "--"
