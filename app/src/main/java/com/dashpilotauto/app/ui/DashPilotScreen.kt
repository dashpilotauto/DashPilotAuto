package com.dashpilotauto.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ListAlt
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.data.OrderHistoryRecord
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class ClassicSection(val title: String) {
    INICIO("Inicio"),
    FILTROS_AR("Filtros y AR"),
    HISTORIAL("Historial"),
    SIMULADOR("Simulador")
}

@Composable
fun DashPilotScreen(
    onOpenAccessibilitySettings: () -> Unit,
    onRequestOverlayAndStartBubble: () -> Unit
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        AppPrefs.init(context)
    }

    var section by remember { mutableStateOf(ClassicSection.FILTROS_AR) }
    var menuExpanded by remember { mutableStateOf(false) }

    val bubbleState by AppPrefs.bubbleState.collectAsState()
    val historyList by AppPrefs.historyRecords.collectAsState()

    val acceptedSum = remember(historyList) {
        historyList.filter { it.accepted }.sumOf { it.payout }
    }
    val rejectedSum = remember(historyList) {
        historyList.filter { !it.accepted }.sumOf { it.payout }
    }
    val acceptedCount = remember(historyList) { historyList.count { it.accepted } }
    val rejectedCount = remember(historyList) { historyList.count { !it.accepted } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0E17))
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Encabezado clásico con selector de sección y accesos rápidos
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "DashPilotAuto • v3.3.0",
                            color = Color.White,
                            fontWeight = FontWeight.Black,
                            fontSize = 18.sp
                        )
                        Text(
                            text = "Sección: ${section.title}",
                            color = Color(0xFF60A5FA),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Box {
                        Button(
                            onClick = { menuExpanded = true },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Menu, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Secciones", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                            ClassicSection.entries.forEach { item ->
                                DropdownMenuItem(
                                    text = { Text(item.title) },
                                    onClick = {
                                        section = item
                                        menuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                // Selector rápido en píldoras/cuadros
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ClassicSection.entries.forEach { tab ->
                        val active = section == tab
                        Button(
                            onClick = { section = tab },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (active) Color(0xFF2563EB) else Color(0xFF1E293B),
                                contentColor = Color.White
                            )
                        ) {
                            Text(tab.title, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onOpenAccessibilitySettings,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                    ) {
                        Text("Accesibilidad", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = onRequestOverlayAndStartBubble,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                    ) {
                        Text("Burbuja / Permiso", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Menú desplegable de la burbuja: muestra información de la orden antes y después del autoclick
        BubbleExpandableCard(
            state = bubbleState,
            onToggleExpand = { AppPrefs.setBubbleExpanded(!bubbleState.expanded) },
            onClearOffer = { AppPrefs.clearBubbleOffer() }
        )

        when (section) {
            ClassicSection.FILTROS_AR -> FiltersAndArCoupledSection()
            ClassicSection.HISTORIAL -> OrderHistorySection(
                records = historyList,
                acceptedSum = acceptedSum,
                rejectedSum = rejectedSum,
                acceptedCount = acceptedCount,
                rejectedCount = rejectedCount,
                onClear = { AppPrefs.clearHistory(context) }
            )
            ClassicSection.SIMULADOR -> NativeDasherSimulatorTab()
            ClassicSection.INICIO -> {
                SummaryTotalsBanner(acceptedSum, rejectedSum, acceptedCount, rejectedCount)
                FiltersAndArCoupledSection()
            }
        }
    }
}

@Composable
private fun BubbleExpandableCard(
    state: com.dashpilotauto.app.data.BubbleLiveOfferState,
    onToggleExpand: () -> Unit,
    onClearOffer: () -> Unit
) {
    val verdictColor = when {
        state.verdict.contains("ACEPT", true) -> Color(0xFF16A34A)
        state.verdict.contains("RECHAZ", true) -> Color(0xFFDC2626)
        else -> Color(0xFF2563EB)
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, verdictColor.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleExpand() },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(verdictColor)
                    )
                    Text(
                        text = "Burbuja • ${state.phase} • ${state.verdict}",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
                Icon(
                    imageVector = if (state.expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = "Desplegar",
                    tint = Color.White
                )
            }

            AnimatedVisibility(visible = state.expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HorizontalDivider(color = Color(0xFF1F2937))
                    Text("Tienda: ${state.merchant}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text("Dirección: ${state.address}", color = Color(0xFFD1D5DB), fontSize = 12.sp)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Precio: $${"%.2f".format(state.payout)}", color = Color(0xFF4ADE80), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text("Millas: ${"%.1f".format(state.miles)} mi", color = Color(0xFF93C5FD), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text("Tiempo: ${state.minutes} min", color = Color(0xFFFBBF24), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                    Text(
                        text = "Estado del autoclick: ${state.statusSummary}",
                        color = Color(0xFFE5E7EB),
                        fontSize = 12.sp
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = onClearOffer) {
                            Text("Limpiar lectura", color = Color(0xFF9CA3AF), fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FiltersAndArCoupledSection() {
    val context = LocalContext.current

    var autoAccept by remember { mutableStateOf(AppPrefs.isAutoAcceptEnabled(context)) }
    var autoReject by remember { mutableStateOf(AppPrefs.isAutoRejectEnabled(context)) }
    var autoNav by remember { mutableStateOf(AppPrefs.isAutoNavEnabled(context)) }

    var minPayout by remember { mutableStateOf(AppPrefs.getMinPayout(context)) }
    var minDpm by remember { mutableStateOf(AppPrefs.getMinDpm(context)) }
    var maxMiles by remember { mutableStateOf(AppPrefs.getMaxMiles(context)) }
    var maxTime by remember { mutableStateOf(AppPrefs.getMaxTime(context).toFloat()) }
    var actionDelay by remember { mutableStateOf(AppPrefs.getActionDelay(context).toFloat()) }
    var step2Delay by remember { mutableStateOf(AppPrefs.getStep2Delay(context).toFloat()) }
    var minAr by remember { mutableStateOf(AppPrefs.getMinAr(context).toFloat()) }

    fun syncAll() {
        AppPrefs.setAutoAcceptEnabled(context, autoAccept)
        AppPrefs.setAutoRejectEnabled(context, autoReject)
        AppPrefs.setAutoNavEnabled(context, autoNav)
        AppPrefs.setMinPayout(context, minPayout)
        AppPrefs.setMinDpm(context, minDpm)
        AppPrefs.setMaxMiles(context, maxMiles)
        AppPrefs.setMaxTime(context, maxTime.toInt())
        AppPrefs.setActionDelay(context, actionDelay.toInt())
        AppPrefs.setStep2Delay(context, step2Delay.toInt())
        AppPrefs.setMinAr(context, minAr.toInt())
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = "Filtros y AR • Automatización de Autoclick",
                color = Color.White,
                fontWeight = FontWeight.Black,
                fontSize = 16.sp
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Auto-Aceptar órdenes", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Switch(
                    checked = autoAccept,
                    onCheckedChange = { autoAccept = it; syncAll() },
                    colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF16A34A))
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Auto-Rechazar (2 capas)", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Switch(
                    checked = autoReject,
                    onCheckedChange = { autoReject = it; syncAll() },
                    colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFFDC2626))
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Auto-Navegación (Maps al aceptar)", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Switch(
                    checked = autoNav,
                    onCheckedChange = { autoNav = it; syncAll() },
                    colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF2563EB))
                )
            }

            HorizontalDivider(color = Color(0xFF1F2937))

            CoupledSlider("Pago mínimo", "$${"%.2f".format(minPayout)}", minPayout, 1f..25f) {
                minPayout = (it * 4f).toInt() / 4f
                syncAll()
            }
            CoupledSlider("Mínimo $/milla", "$${"%.2f".format(minDpm)}/mi", minDpm, 0.5f..5f) {
                minDpm = (it * 4f).toInt() / 4f
                syncAll()
            }
            CoupledSlider("Millas máximas", "${"%.1f".format(maxMiles)} mi", maxMiles, 1f..25f) {
                maxMiles = (it * 2f).toInt() / 2f
                syncAll()
            }
            CoupledSlider("Tiempo máximo de orden", "${maxTime.toInt()} min", maxTime, 5f..75f) {
                maxTime = it.toInt().toFloat()
                syncAll()
            }
            CoupledSlider("Espera tras llegar orden (Capa 1)", "${actionDelay.toInt()} seg", actionDelay, 0f..10f) {
                actionDelay = it.toInt().toFloat()
                syncAll()
            }
            CoupledSlider("Espera confirmar rechazo (Capa 2)", "${step2Delay.toInt()} seg", step2Delay, 0f..5f) {
                step2Delay = it.toInt().toFloat()
                syncAll()
            }
            CoupledSlider("AR mínimo de referencia", "${minAr.toInt()}%", minAr, 0f..100f) {
                minAr = it.toInt().toFloat()
                syncAll()
            }
        }
    }
}

@Composable
private fun CoupledSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = Color(0xFFD1D5DB), fontSize = 13.sp)
            Text(valueText, color = Color(0xFF60A5FA), fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = Color(0xFF2563EB), activeTrackColor = Color(0xFF2563EB))
        )
    }
}

@Composable
private fun SummaryTotalsBanner(
    acceptedSum: Double,
    rejectedSum: Double,
    acceptedCount: Int,
    rejectedCount: Int
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF052E16)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .weight(1f)
                .border(1.dp, Color(0xFF16A34A), RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("ACEPTADAS ($acceptedCount)", color = Color(0xFF4ADE80), fontSize = 12.sp, fontWeight = FontWeight.Black)
                Text("$${"%.2f".format(acceptedSum)}", color = Color(0xFF22C55E), fontSize = 22.sp, fontWeight = FontWeight.Black)
            }
        }
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF450A0A)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .weight(1f)
                .border(1.dp, Color(0xFFDC2626), RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("RECHAZADAS ($rejectedCount)", color = Color(0xFFF87171), fontSize = 12.sp, fontWeight = FontWeight.Black)
                Text("$${"%.2f".format(rejectedSum)}", color = Color(0xFFEF4444), fontSize = 22.sp, fontWeight = FontWeight.Black)
            }
        }
    }
}

@Composable
private fun OrderHistorySection(
    records: List<OrderHistoryRecord>,
    acceptedSum: Double,
    rejectedSum: Double,
    acceptedCount: Int,
    rejectedCount: Int,
    onClear: () -> Unit
) {
    val formatter = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SummaryTotalsBanner(acceptedSum, rejectedSum, acceptedCount, rejectedCount)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.AutoMirrored.Rounded.ListAlt, contentDescription = null, tint = Color.White)
                Text("Historial del Automatizador (${records.size})", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
            if (records.isNotEmpty()) {
                TextButton(onClick = onClear) {
                    Text("Borrar historial", color = Color(0xFFF87171), fontSize = 12.sp)
                }
            }
        }

        if (records.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Aún no hay órdenes procesadas por el autoclick.",
                    color = Color(0xFF9CA3AF),
                    fontSize = 13.sp,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            records.forEach { item ->
                val accent = if (item.accepted) Color(0xFF22C55E) else Color(0xFFEF4444)
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                text = if (item.accepted) "ACEPTADA" else "RECHAZADA",
                                color = accent,
                                fontWeight = FontWeight.Black,
                                fontSize = 12.sp
                            )
                            Text(
                                text = formatter.format(Date(item.timestampMs)),
                                color = Color(0xFF9CA3AF),
                                fontSize = 11.sp
                            )
                        }
                        Text(item.merchant, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(item.address, color = Color(0xFFD1D5DB), fontSize = 12.sp)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("$${"%.2f".format(item.payout)}", color = accent, fontWeight = FontWeight.Black, fontSize = 14.sp)
                            Text("${"%.1f".format(item.miles)} mi", color = Color(0xFF93C5FD), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text("${item.minutes} min", color = Color(0xFFFBBF24), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                        if (item.reason.isNotBlank()) {
                            Text(item.reason, color = Color(0xFF9CA3AF), fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}
