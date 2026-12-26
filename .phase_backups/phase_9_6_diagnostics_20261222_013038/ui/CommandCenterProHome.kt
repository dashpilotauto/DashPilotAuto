package com.dashpilotauto.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.data.AppThemeStyle
import com.dashpilotauto.app.data.OrderHistoryRecord
import com.dashpilotauto.app.engine.CommandCenterSummaryEngine
import com.dashpilotauto.app.engine.BubbleRuntimeDiagnostics
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class CommandCenterShortcut(
    val label: String,
    val icon: ImageVector,
    val accent: Color,
    val onClick: () -> Unit
)

private fun proMoney(value: Double?): String {

    return value?.let {
        String.format(Locale.US, "$%.2f", it)
    } ?: "Sin datos"
}

private fun proNumber(value: Double?): String {

    return value?.let {
        String.format(Locale.US, "%.1f", it)
    } ?: "Sin datos"
}

@Composable
fun CommandCenterProHome(
    theme: AppThemeStyle,
    history: List<OrderHistoryRecord>,
    masterActive: Boolean,
    botPaused: Boolean,
    bubbleEnabled: Boolean,
    shortcuts: List<CommandCenterShortcut>,
    onOpenClassicMenu: () -> Unit
) {

    val context = LocalContext.current

    val bubbleRuntime by BubbleRuntimeDiagnostics
        .runtime.collectAsState()

    var nowMs by remember {
        mutableStateOf(
            System.currentTimeMillis()
        )
    }

    var goal by remember {
        mutableStateOf(
            AppPrefs.getDailyEarningsGoal(
                context
            )
        )
    }

    var editGoal by remember {
        mutableStateOf(false)
    }

    var goalText by remember {
        mutableStateOf("")
    }

    var goalError by remember {
        mutableStateOf(false)
    }

    LaunchedEffect(Unit) {

        while (true) {

            nowMs = System.currentTimeMillis()

            delay(60_000L)
        }
    }

    val zone = ZoneId.systemDefault()

    val summary = remember(
        history,
        nowMs,
        zone
    ) {

        CommandCenterSummaryEngine.calculate(
            records = history,
            nowMs = nowMs,
            zoneId = zone
        )
    }

    val dateText = Instant
        .ofEpochMilli(nowMs)
        .atZone(zone)
        .format(
            DateTimeFormatter.ofPattern(
                "EEEE, d MMMM",
                Locale("es", "US")
            )
        )

    val progress = summary.goalProgress(goal)

    LazyColumn(

        modifier = Modifier
            .fillMaxSize()
            .background(theme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),

        contentPadding = PaddingValues(
            horizontal = 16.dp,
            vertical = 16.dp
        ),

        verticalArrangement =
            Arrangement.spacedBy(12.dp)
    ) {

        item {

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment =
                    Alignment.CenterVertically
            ) {

                Column(
                    modifier = Modifier.weight(1f)
                ) {

                    Text(
                        "DashPilotAuto PRO",
                        color = theme.secondaryAccent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        "Centro de Mando",
                        color = theme.textPrimary,
                        fontSize = 25.sp,
                        fontWeight = FontWeight.Black
                    )

                    Text(
                        dateText,
                        color = theme.textSecondary,
                        fontSize = 12.sp
                    )
                }

                TextButton(
                    onClick = onOpenClassicMenu
                ) {
                    Text(
                        "Clasico",
                        color = theme.textPrimary,
                        fontSize = 12.sp
                    )
                }
            }
        }

        item {

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = theme.cardSurface,
                border = BorderStroke(
                    1.dp,
                    theme.borderColor
                ),
                modifier = Modifier.fillMaxWidth()
            ) {

                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement =
                        Arrangement.spacedBy(10.dp),
                    verticalAlignment =
                        Alignment.CenterVertically
                ) {

                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .background(
                                if (
                                    masterActive &&
                                    !botPaused
                                ) {
                                    Color(0xFF22C55E)
                                } else {
                                    Color(0xFFF59E0B)
                                },
                                RoundedCornerShape(50)
                            )
                    )

                    Column(
                        modifier = Modifier.weight(1f)
                    ) {

                        Text(
                            when {
                                !masterActive ->
                                    "Motor deshabilitado"

                                botPaused ->
                                    "Configuracion en pausa"

                                else ->
                                    "Motor habilitado"
                            },
                            color = theme.textPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )

                        Text(
                            when {
                                bubbleRuntime != null ->
                                    "Interfaz flotante PRO detectada"

                                bubbleEnabled ->
                                    "Burbuja configurada como activa"

                                else ->
                                    "Burbuja desactivada"
                            },
                            color = theme.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }

        item {

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = theme.cardSurface
                ),
                border = BorderStroke(
                    1.dp,
                    theme.primaryAccent.copy(
                        alpha = 0.65f
                    )
                )
            ) {

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    theme.primaryAccent.copy(
                                        alpha = 0.12f
                                    ),
                                    Color.Transparent
                                )
                            )
                        )
                        .padding(18.dp),

                    verticalArrangement =
                        Arrangement.spacedBy(10.dp)
                ) {

                    Text(
                        "OFERTAS ACEPTADAS HOY",
                        color = theme.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        proMoney(
                            summary.acceptedPayout
                        ),
                        color = theme.textPrimary,
                        fontSize = 40.sp,
                        fontWeight = FontWeight.Black
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment =
                            Alignment.CenterVertically,
                        horizontalArrangement =
                            Arrangement.SpaceBetween
                    ) {

                        Text(
                            "Meta: " + proMoney(goal),
                            color = theme.textPrimary,
                            fontSize = 13.sp,
                            fontWeight =
                                FontWeight.SemiBold
                        )

                        TextButton(
                            onClick = {

                                goalText =
                                    goal.toString()

                                goalError = false
                                editGoal = true
                            }
                        ) {
                            Text(
                                "Editar meta",
                                color =
                                    theme.secondaryAccent
                            )
                        }
                    }

                    LinearProgressIndicator(
                        progress = { progress },

                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp),

                        color = theme.secondaryAccent,

                        trackColor =
                            theme.elevatedSurface
                    )

                    Text(
                        "${(progress * 100).toInt()}% " +
                            "de la meta",
                        color = theme.textSecondary,
                        fontSize = 12.sp
                    )

                    Text(
                        "Restante: " + proMoney(
                            summary.remainingGoal(goal)
                        ),
                        color = theme.textPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )

                    Text(
                        "Importes registrados localmente. " +
                            "No son pagos confirmados.",
                        color = theme.textSecondary,
                        fontSize = 11.sp
                    )

                    if (
                        summary.acceptedKnownPayoutCount <
                        summary.acceptedCount
                    ) {
                        Text(
                            "Existen registros aceptados " +
                                "sin un pago valido.",
                            color = theme.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }

        item {

            val metrics = listOf(

                "ACEPTADAS" to
                    summary.acceptedCount.toString(),

                "RECHAZADAS" to
                    summary.rejectedCount.toString(),

                "MILLAS REG." to
                    proNumber(summary.miles),

                "$/MILLA" to
                    proMoney(
                        summary.dollarsPerMile
                    ),

                "BRUTO/H EST." to
                    proMoney(
                        summary.estimatedDollarsPerHour
                    ),

                "MONTO RECHAZADO" to
                    proMoney(
                        summary.rejectedPayout
                    )
            )

            Column(
                verticalArrangement =
                    Arrangement.spacedBy(8.dp)
            ) {

                metrics.chunked(2).forEach { row ->

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement =
                            Arrangement.spacedBy(8.dp)
                    ) {

                        row.forEach { metric ->

                            Surface(
                                modifier =
                                    Modifier.weight(1f),

                                shape =
                                    RoundedCornerShape(16.dp),

                                color =
                                    theme.cardSurface,

                                border = BorderStroke(
                                    1.dp,
                                    theme.borderColor
                                )
                            ) {

                                Column(
                                    modifier =
                                        Modifier.padding(
                                            13.dp
                                        ),
                                    verticalArrangement =
                                        Arrangement.spacedBy(
                                            5.dp
                                        )
                                ) {

                                    Text(
                                        metric.first,
                                        color =
                                            theme.textSecondary,
                                        fontSize = 10.sp,
                                        fontWeight =
                                            FontWeight.Bold
                                    )

                                    Text(
                                        metric.second,
                                        color =
                                            theme.textPrimary,
                                        fontWeight =
                                            FontWeight.Black,
                                        fontSize = 21.sp,
                                        maxLines = 1,
                                        overflow =
                                            TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                Text(
                    "Cobertura para $/mi: " +
                        "${summary.mileageCoverageCount}/" +
                        "${summary.acceptedCount}. " +
                        "Para $/h: " +
                        "${summary.timeCoverageCount}/" +
                        "${summary.acceptedCount}.",
                    color = theme.textSecondary,
                    fontSize = 11.sp
                )

                Text(
                    "La tarifa por hora se calcula con " +
                        "la duracion registrada de las " +
                        "ofertas, no con la jornada real.",
                    color = theme.textSecondary,
                    fontSize = 11.sp
                )
            }
        }

        item {
            DriverAnalyticsProCard(
                history = history,
                nowMs = nowMs
            )
        }

        item {
            VoiceStudioProCard(initiallyExpanded = false)
        }

        item {
            MessageStudioProCard(initiallyExpanded = false)
        }

        item {
            AutoMessageStageConfigCard()
        }

        item {
            DeliveryIntelligenceCard()
        }

        item {
            CommandCenterFinanceCard(
                summary = summary,
                nowMs = nowMs
            )
        }

        item {
            Text(
                "Accesos rapidos",
                color = theme.textPrimary,
                fontSize = 19.sp,
                fontWeight = FontWeight.Black
            )
        }

        items(shortcuts.chunked(3)) { row ->

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement =
                    Arrangement.spacedBy(8.dp)
            ) {

                row.forEach { shortcut ->

                    Surface(
                        onClick = shortcut.onClick,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(18.dp),
                        color = theme.cardSurface,
                        border = BorderStroke(
                            1.dp,
                            theme.borderColor
                        )
                    ) {

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 88.dp)
                                .padding(10.dp),

                            horizontalAlignment =
                                Alignment.CenterHorizontally,

                            verticalArrangement =
                                Arrangement.Center
                        ) {

                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .background(
                                        shortcut.accent.copy(
                                            alpha = 0.12f
                                        ),
                                        RoundedCornerShape(
                                            12.dp
                                        )
                                    ),

                                contentAlignment =
                                    Alignment.Center
                            ) {

                                Icon(
                                    imageVector =
                                        shortcut.icon,

                                    contentDescription = null,

                                    tint =
                                        shortcut.accent,

                                    modifier =
                                        Modifier.size(22.dp)
                                )
                            }

                            Spacer(
                                Modifier.height(7.dp)
                            )

                            Text(
                                shortcut.label,
                                color = theme.textPrimary,
                                fontSize = 12.sp,
                                fontWeight =
                                    FontWeight.Bold,
                                maxLines = 1,
                                overflow =
                                    TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                repeat(3 - row.size) {

                    Spacer(
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        item {

            Text(
                "Resumen basado en el historial local " +
                    "disponible de DashPilotAuto.",
                color = theme.textSecondary,
                fontSize = 11.sp
            )
        }
    }

    if (editGoal) {

        AlertDialog(

            onDismissRequest = {
                editGoal = false
            },

            title = {
                Text("Meta diaria")
            },

            text = {

                OutlinedTextField(
                    value = goalText,

                    onValueChange = {
                        goalText = it
                        goalError = false
                    },

                    label = {
                        Text("Meta en dolares")
                    },

                    singleLine = true,

                    isError = goalError,

                    supportingText = {
                        if (goalError) {
                            Text(
                                "Introduce entre 10 y 2000."
                            )
                        }
                    }
                )
            },

            confirmButton = {

                TextButton(
                    onClick = {

                        val amount = goalText
                            .trim()
                            .replace(",", ".")
                            .toDoubleOrNull()

                        if (
                            amount != null &&
                            amount.isFinite() &&
                            amount in 10.0..2000.0
                        ) {

                            AppPrefs
                                .setDailyEarningsGoal(
                                    context,
                                    amount
                                )

                            goal = AppPrefs
                                .getDailyEarningsGoal(
                                    context
                                )

                            editGoal = false

                        } else {

                            goalError = true
                        }
                    }
                ) {
                    Text("Guardar")
                }
            },

            dismissButton = {

                TextButton(
                    onClick = {
                        editGoal = false
                    }
                ) {
                    Text("Cancelar")
                }
            }
        )
    }
}
