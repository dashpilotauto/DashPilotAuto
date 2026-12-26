package com.dashpilotauto.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.engine.CommandCenterSummary
import com.dashpilotauto.app.engine.DailyCostMode
import com.dashpilotauto.app.engine.DailyFinanceEngine
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

@Composable
fun CommandCenterFinanceCard(
    summary: CommandCenterSummary,
    nowMs: Long
) {
    val context = LocalContext.current

    val expenses by AppPrefs.dailyExpensesFlow.collectAsState()
    val manual by AppPrefs.manualExpensesAndWearFlow.collectAsState()

    var selected by remember(context) {
        mutableStateOf(AppPrefs.getDailyCostMode(context))
    }

    val cfgVersion = AppPrefs.bubbleConfigVersion

    val rate = remember(context, cfgVersion) {
        AppPrefs.getBubbleHudConfig(context).costPerMile
    }

    val zone = ZoneId.systemDefault()
    val today = Instant.ofEpochMilli(nowMs)
        .atZone(zone).toLocalDate()

    val todayExpenses = expenses.filter {
        Instant.ofEpochMilli(it.dateMillis)
            .atZone(zone).toLocalDate() == today
    }

    val journal = if (
        todayExpenses.size == 1 &&
        todayExpenses.first().totalAmount.isFinite() &&
        todayExpenses.first().totalAmount >= 0.0
    ) {
        todayExpenses.first().totalAmount
    } else {
        null
    }

    val todayManual = manual.takeIf {
        AppPrefs.isManualExpenseForDay(context, nowMs)
    }

    val result = DailyFinanceEngine.calculate(
        acceptedPayout = summary.acceptedPayout,
        acceptedCount = summary.acceptedCount,
        knownPayoutCount = summary.acceptedKnownPayoutCount,
        miles = summary.miles,
        mileageCoverageCount = summary.mileageCoverageCount,
        mode = selected,
        manualExpenses = todayManual,
        journalExpenses = journal,
        costPerMile = rate
    )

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

            Text(
                "Financial Intelligence PRO",
                style = MaterialTheme.typography.titleMedium
            )

            Text(
                financeMoney(result.estimatedNet),
                style = MaterialTheme.typography.headlineLarge,
                color = when {
                    result.estimatedNet == null ->
                        MaterialTheme.colorScheme.onSurfaceVariant
                    result.estimatedNet < 0 ->
                        MaterialTheme.colorScheme.error
                    else -> Color(0xFF20B881)
                }
            )

            Text(
                "Neto estimado de ofertas aceptadas",
                style = MaterialTheme.typography.bodySmall
            )

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(Modifier.weight(1f)) {
                    FinanceMetric(
                        "Bruto registrado",
                        financeMoney(result.gross)
                    )
                    Spacer(Modifier.height(12.dp))
                    FinanceMetric(
                        "Gasto manual",
                        financeMoney(todayManual)
                    )
                }

                Column(Modifier.weight(1f)) {
                    FinanceMetric(
                        "Costo aplicado",
                        financeMoney(result.appliedCost)
                    )
                    Spacer(Modifier.height(12.dp))
                    FinanceMetric(
                        "Diario de gastos",
                        financeMoney(journal)
                    )
                }
            }

            Text(
                "Margen estimado: " +
                    (result.marginPercent?.let {
                        String.format(Locale.US, "%.1f%%", it)
                    } ?: "Sin datos"),
                style = MaterialTheme.typography.bodyMedium
            )

            result.marginPercent?.let { margin ->
                LinearProgressIndicator(
                    progress = {
                        (margin / 100.0)
                            .coerceIn(0.0, 1.0).toFloat()
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            HorizontalDivider()

            Text(
                "Método de cálculo",
                style = MaterialTheme.typography.titleSmall
            )

            val options = listOf(
                DailyCostMode.UNCONFIGURED to
                    "Sin método configurado",
                DailyCostMode.MANUAL to
                    "Gastos manuales de hoy",
                DailyCostMode.JOURNAL to
                    "Gastos guardados en diario",
                DailyCostMode.DISTANCE to
                    "Estimación por milla"
            )

            options.forEach { (mode, label) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment =
                        androidx.compose.ui.Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = selected == mode,
                        onClick = {
                            selected = mode
                            AppPrefs.setDailyCostMode(context, mode)
                        }
                    )
                    Text(
                        label,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            Text(
                "Costo configurado por milla: " +
                    financeMoney(rate),
                style = MaterialTheme.typography.bodySmall
            )

            val explanation = when (selected) {
                DailyCostMode.UNCONFIGURED ->
                    "Selecciona un método para calcular el neto."
                DailyCostMode.MANUAL ->
                    "Solo se descuentan los gastos manuales del día."
                DailyCostMode.JOURNAL ->
                    "Solo se utiliza el total diario guardado."
                DailyCostMode.DISTANCE ->
                    "Utiliza el costo por milla definido en Burbuja PRO."
            }

            Text(
                explanation,
                style = MaterialTheme.typography.bodySmall
            )

            if (result.estimatedNet == null) {
                Text(
                    "No hay información suficiente para calcular el neto.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Text(
                "Se aplica un solo método para evitar duplicar gastos. " +
                    "Las ofertas aceptadas no equivalen a pagos confirmados.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun FinanceMetric(label: String, value: String) {
    Text(
        label,
        style = MaterialTheme.typography.bodySmall
    )
    Text(
        value,
        style = MaterialTheme.typography.titleMedium
    )
}

private fun financeMoney(value: Double?): String =
    value?.takeIf { it.isFinite() }
        ?.let { String.format(Locale.US, "$%.2f", it) }
        ?: "Sin datos"
