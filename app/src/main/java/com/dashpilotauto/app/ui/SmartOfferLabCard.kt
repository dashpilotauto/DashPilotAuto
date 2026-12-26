package com.dashpilotauto.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.data.AppThemeStyle
import com.dashpilotauto.app.data.AppPrefs
import androidx.compose.ui.platform.LocalContext
import com.dashpilotauto.app.engine.*
import java.util.Locale

private object SmartLabSamples {

    val profitable = listOf(
        "New offer",
        "\$14.50",
        "4.0 mi",
        "20 min",
        "Store: Restaurante de prueba",
        "1 order",
        "1 stop",
        "Accept",
        "Decline"
    ).joinToString("\n")

    val unprofitable = listOf(
        "New offer",
        "\$4.25",
        "7.8 mi",
        "34 min",
        "Store: Comercio de prueba",
        "1 order",
        "1 stop",
        "Accept",
        "Decline"
    ).joinToString("\n")

    val incomplete = listOf(
        "New offer",
        "\$12.50",
        "4.5 mi",
        "Accept",
        "Decline"
    ).joinToString("\n")

    val conflicting = listOf(
        "New offer",
        "\$12.50",
        "\$18.50",
        "4.5 mi",
        "24 min",
        "Accept",
        "Decline"
    ).joinToString("\n")
}

private fun labMoney(value: Double?): String {
    return value?.let {
        String.format(Locale.US, "\$%.2f", it)
    } ?: "Sin dato"
}

private fun labNumber(value: Double?): String {
    return value?.let {
        String.format(Locale.US, "%.2f", it)
    } ?: "Sin dato"
}

@Composable
fun SmartOfferLabCard(theme: AppThemeStyle) {

    val context = LocalContext.current

    var savedBasic by remember {
        mutableStateOf<BasicFilterSnapshot?>(null)
    }

    fun loadSavedFilters() {
        savedBasic = BasicFilterSnapshot(

            minimumPayout =
                if (AppPrefs.isMinPayoutFilterEnabled(context))
                    AppPrefs.getMinPayout(context).toDouble()
                else null,

            minimumDpm =
                if (AppPrefs.isMinDpmFilterEnabled(context))
                    AppPrefs.getMinDpm(context).toDouble()
                else null,

            maximumMiles =
                if (AppPrefs.isMaxMilesFilterEnabled(context))
                    AppPrefs.getMaxMiles(context).toDouble()
                else null,

            maximumMinutes =
                if (AppPrefs.isMaxTimeFilterEnabled(context))
                    AppPrefs.getMaxTime(context)
                else null,

            maximumMinutesPerMile =
                if (AppPrefs.isMaxMinPerMileEnabled(context))
                    AppPrefs.getMaxMinPerMile(context).toDouble()
                else null
        )
    }


    var rawText by rememberSaveable {
        mutableStateOf(SmartLabSamples.profitable)
    }

    var showFilters by rememberSaveable {
        mutableStateOf(false)
    }

    var minimumPay by rememberSaveable {
        mutableStateOf(7.50f)
    }

    var minimumDpm by rememberSaveable {
        mutableStateOf(1.85f)
    }

    var minimumDph by rememberSaveable {
        mutableStateOf(20f)
    }

    var maximumMiles by rememberSaveable {
        mutableStateOf(12f)
    }

    var maximumMinutes by rememberSaveable {
        mutableStateOf(40f)
    }

    var vehicleCost by rememberSaveable {
        mutableStateOf(0.22f)
    }

    val reading = remember(rawText) {
        OfferConfidenceEngine.analyze(rawText.lines())
    }

    val metrics = reading.metrics

    val economics = remember(metrics, vehicleCost) {
        OfferEconomicsEngine.calculate(
            payout = metrics?.payout,
            miles = metrics?.miles,
            minutes = metrics?.estimatedMinutes,
            costPerMile = vehicleCost.toDouble()
        )
    }

    val localProfile = FilterProfile(
        id = "smart_lab",
        name = "SMART LAB PRO",
        minPayoutDollars = minimumPay.toDouble(),
        minDollarsPerMile = minimumDpm.toDouble(),
        minDollarsPerHour = minimumDph.toDouble(),
        minMiles = 0.0,
        maxMiles = maximumMiles.toDouble(),
        minMinutes = 1,
        maxMinutes = maximumMinutes.toInt(),
        maxStopsEnabled = false,
        stackMinPayoutEnabled = false,
        rejectBadStackLegs = false,
        vehicleCostPerMile = vehicleCost.toDouble()
    )

    val localFeatures = IndependentFeatureToggles(
        noTipShieldEnabled = false,
        highValueOrderRescueEnabled = false,
        instantUnicornEnabled = false,
        hiddenTipDetectorEnabled = false,
        homeReturnRescueEnabled = false,
        perStopAuditorEnabled = false,
        shopAndDeliverFilterEnabled = false,
        vehicleCostDeductionEnabled = true
    )

    val profile = savedBasic?.applyTo(localProfile)
        ?: localProfile

    val features = savedBasic?.applyTo(localFeatures)
        ?: localFeatures

    val offer = reading.parsedOffer

    val evaluation = remember(reading, profile, features) {
        if (
            reading.status ==
                OfferReadingStatus.COMPLETE_UNVERIFIED &&
            offer != null
        ) {
            FilterEngine.evaluateOffer(
                offer = offer,
                profile = profile,
                toggles = features
            )
        } else {
            null
        }
    }

    val decisionTitle = when (evaluation?.decision) {
        DecisionAction.AUTO_ACCEPT ->
            "OFERTA RECOMENDADA"

        DecisionAction.AUTO_DECLINE_DOUBLE_TAP ->
            "NO CUMPLE LOS FILTROS"

        DecisionAction.HOLD_PROTECTED_AR ->
            "PROTECCION AR"

        else ->
            "REVISION MANUAL"
    }

    val decisionColor = when (evaluation?.decision) {
        DecisionAction.AUTO_ACCEPT ->
            Color(0xFF22C55E)

        DecisionAction.AUTO_DECLINE_DOUBLE_TAP ->
            Color(0xFFEF4444)

        else ->
            Color(0xFFF59E0B)
    }

    val explanation = evaluation?.reason ?: when (
        reading.status
    ) {
        OfferReadingStatus.NOT_OFFER ->
            "El texto no corresponde a una oferta."

        OfferReadingStatus.INCOMPLETE_OR_AMBIGUOUS ->
            "Faltan datos o existen valores ambiguos."

        OfferReadingStatus.CONFLICTING ->
            "Los motores de lectura detectaron una contradiccion."

        else ->
            "No hay informacion suficiente para recomendar una accion."
    }

    val coverage = reading.coveragePercent
        .toFloat()
        .coerceIn(0f, 100f)


    SmartProfitAnalysisCard(
        profile = profile,
        features = features,
        economics = economics,
        originalDecision = evaluation?.reason
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(theme.cardCornerDp.dp),
        colors = CardDefaults.cardColors(
            containerColor = theme.cardSurface
        ),
        border = BorderStroke(
            1.dp,
            theme.primaryAccent.copy(alpha = 0.65f)
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            Text(
                "Smart Offer Lab PRO",
                color = theme.textPrimary,
                fontSize = 22.sp,
                fontWeight = FontWeight.Black
            )

            Text(
                "Simulacion local. No genera acciones reales.",
                color = theme.textSecondary,
                fontSize = 12.sp
            )

            Surface(
                color = theme.elevatedSurface,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {

                    Text(
                        if (savedBasic == null)
                            "FILTROS DEL LABORATORIO"
                        else
                            "FILTROS GUARDADOS",
                        color = theme.textPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )

                    OutlinedButton(
                        onClick = { loadSavedFilters() },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            if (savedBasic == null)
                                "Cargar filtros de mi app"
                            else
                                "Recargar filtros guardados",
                            color = theme.textPrimary
                        )
                    }

                    savedBasic?.let { saved ->

                        val summaries = listOf(
                            "Pago minimo: " +
                                (saved.minimumPayout?.let {
                                    labMoney(it)
                                } ?: "Desactivado"),

                            "Minimo por milla: " +
                                (saved.minimumDpm?.let {
                                    labMoney(it)
                                } ?: "Desactivado"),

                            "Distancia maxima: " +
                                (saved.maximumMiles?.let {
                                    labNumber(it) + " mi"
                                } ?: "Desactivado"),

                            "Tiempo maximo: " +
                                (saved.maximumMinutes?.let {
                                    "$it min"
                                } ?: "Desactivado"),

                            "Maximo minutos por milla: " +
                                (saved.maximumMinutesPerMile?.let {
                                    labNumber(it)
                                } ?: "Desactivado")
                        )

                        summaries.forEach { summary ->
                            Text(
                                summary,
                                color = theme.textSecondary,
                                fontSize = 12.sp
                            )
                        }

                        Text(
                            "Prueba de cinco filtros basicos. " +
                                "No incluye reglas de AR, stacks, " +
                                "rescates ni listas negras.",
                            color = theme.textSecondary,
                            fontSize = 11.sp
                        )

                        OutlinedButton(
                            onClick = { savedBasic = null },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "Volver al laboratorio",
                                color = theme.textPrimary
                            )
                        }
                    }
                }
            }

            Surface(
                color = theme.elevatedSurface,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement =
                        Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "PAGO DE LA OFERTA",
                        color = theme.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        labMoney(metrics?.payout),
                        color = theme.textPrimary,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Black
                    )

                    Row(
                        horizontalArrangement =
                            Arrangement.spacedBy(8.dp)
                    ) {
                        SmartLabMetric(
                            theme,
                            "DISTANCIA",
                            metrics?.miles?.let {
                                "${labNumber(it)} mi"
                            } ?: "Sin dato",
                            Modifier.weight(1f)
                        )

                        SmartLabMetric(
                            theme,
                            "DURACION",
                            metrics?.estimatedMinutes?.let {
                                "$it min"
                            } ?: "Sin dato",
                            Modifier.weight(1f)
                        )
                    }

                    Row(
                        horizontalArrangement =
                            Arrangement.spacedBy(8.dp)
                    ) {
                        SmartLabMetric(
                            theme,
                            "POR MILLA",
                            labMoney(economics.grossDollarsPerMile),
                            Modifier.weight(1f)
                        )

                        SmartLabMetric(
                            theme,
                            "POR HORA",
                            labMoney(economics.grossDollarsPerHour),
                            Modifier.weight(1f)
                        )
                    }

                    Row(
                        horizontalArrangement =
                            Arrangement.spacedBy(8.dp)
                    ) {
                        SmartLabMetric(
                            theme,
                            "COSTO EST.",
                            labMoney(economics.estimatedOperatingCost),
                            Modifier.weight(1f)
                        )

                        SmartLabMetric(
                            theme,
                            "NETO EST.",
                            labMoney(economics.estimatedNet),
                            Modifier.weight(1f)
                        )
                    }
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = decisionColor.copy(alpha = 0.12f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, decisionColor)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        decisionTitle,
                        color = theme.textPrimary,
                        fontWeight = FontWeight.Black
                    )

                    Text(
                        explanation,
                        fontSize = 13.sp,
                        color = theme.textPrimary
                    )

                    if (reading.missingFields.isNotEmpty()) {
                        Text(
                            "Datos faltantes: " +
                                reading.missingFields.joinToString(", "),
                            fontSize = 12.sp,
                            color = theme.textSecondary
                        )
                    }
                }
            }

            Text(
                "Cobertura de datos: ${coverage.toInt()}%",
                color = theme.textSecondary,
                fontSize = 12.sp
            )

            LinearProgressIndicator(
                progress = { coverage / 100f },
                modifier = Modifier.fillMaxWidth().height(8.dp),
                color = decisionColor,
                trackColor = theme.elevatedSurface
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        rawText = SmartLabSamples.profitable
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Rentable", color = theme.textPrimary)
                }

                OutlinedButton(
                    onClick = {
                        rawText = SmartLabSamples.unprofitable
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("No rentable", color = theme.textPrimary)
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        rawText = SmartLabSamples.incomplete
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Incompleta", color = theme.textPrimary)
                }

                OutlinedButton(
                    onClick = {
                        rawText = SmartLabSamples.conflicting
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Conflicto", color = theme.textPrimary)
                }
            }

            OutlinedTextField(
                value = rawText,
                onValueChange = { rawText = it },
                label = { Text("Texto de oferta simulada") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 4,
                maxLines = 9,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = theme.textPrimary,
                    unfocusedTextColor = theme.textPrimary,
                    focusedBorderColor = theme.primaryAccent,
                    unfocusedBorderColor = theme.borderColor,
                    focusedLabelColor = theme.textSecondary,
                    unfocusedLabelColor = theme.textSecondary,
                    cursorColor = theme.primaryAccent
                )
            )

            OutlinedButton(
                onClick = { showFilters = !showFilters },
                enabled = savedBasic == null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (showFilters && savedBasic == null) {
                        "Ocultar filtros de prueba"
                    } else {
                        "Configurar filtros de prueba"
                    },
                    color = theme.textPrimary
                )
            }

            if (showFilters) {

                SmartLabSlider(
                    theme, "Pago minimo",
                    minimumPay, 0f..30f,
                    { minimumPay = it },
                    "$"
                )

                SmartLabSlider(
                    theme, "Minimo por milla",
                    minimumDpm, 0f..5f,
                    { minimumDpm = it },
                    "$"
                )

                SmartLabSlider(
                    theme, "Minimo por hora",
                    minimumDph, 0f..60f,
                    { minimumDph = it },
                    "$"
                )

                SmartLabSlider(
                    theme, "Distancia maxima",
                    maximumMiles, 1f..50f,
                    { maximumMiles = it },
                    "",
                    " mi"
                )

                SmartLabSlider(
                    theme, "Tiempo maximo",
                    maximumMinutes, 5f..120f,
                    { maximumMinutes = it.toInt().toFloat() },
                    "",
                    " min"
                )

                SmartLabSlider(
                    theme, "Costo estimado por milla",
                    vehicleCost, 0f..1f,
                    { vehicleCost = it },
                    "$"
                )

                TextButton(
                    onClick = {
                        minimumPay = 7.50f
                        minimumDpm = 1.85f
                        minimumDph = 20f
                        maximumMiles = 12f
                        maximumMinutes = 40f
                        vehicleCost = 0.22f
                    }
                ) {
                    Text(
                        "Restablecer parametros",
                        color = theme.textPrimary
                    )
                }
            }

            Text(
                "Los filtros del laboratorio son independientes " +
                    "de la configuracion de operaciones reales.",
                fontSize = 11.sp,
                color = theme.textSecondary
            )
        }
    }
}

@Composable
private fun SmartLabMetric(
    theme: AppThemeStyle,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = theme.cardSurface,
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                label,
                color = theme.textSecondary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )

            Text(
                value,
                color = theme.textPrimary,
                fontSize = 19.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}

@Composable
private fun SmartLabSlider(
    theme: AppThemeStyle,
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    prefix: String = "",
    suffix: String = ""
) {
    Column {
        Text(
            "$label: $prefix${labNumber(value.toDouble())}$suffix",
            color = theme.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )

        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = theme.primaryAccent,
                activeTrackColor = theme.primaryAccent,
                inactiveTrackColor = theme.borderColor
            )
        )
    }
}
