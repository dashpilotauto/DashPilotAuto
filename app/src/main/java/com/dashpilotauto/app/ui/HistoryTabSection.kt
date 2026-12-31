package com.dashpilotauto.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import com.dashpilotauto.app.engine.CommandCenterSummaryEngine
import com.dashpilotauto.app.engine.HistoryPeriod
import java.time.ZoneId
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.data.AppThemeStyle
import com.dashpilotauto.app.data.DailyEarningsEntry
import com.dashpilotauto.app.data.DailyExpenseEntry
import com.dashpilotauto.app.data.OrderHistoryRecord
import com.dashpilotauto.app.data.WeeklyEarningsEntry
import com.dashpilotauto.app.util.DashPilotAdvancedStore
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

private enum class HistoryTabFilterMode(val label: String) {
    ACEPTADAS("Aceptadas"),
    TODAS("Todas"),
    RECHAZADAS("Rechazadas"),
    GASTOS("Gastos")
}

private enum class SaveModalTab(val title: String) {
    ORDEN("Orden"),
    DIARIO("Diario"),
    SEMANA("Semana")
}

@Composable
private fun dialogFieldColors(theme: AppThemeStyle): TextFieldColors =
    OutlinedTextFieldDefaults.colors(
        focusedTextColor = theme.textPrimary,
        unfocusedTextColor = theme.textPrimary,
        disabledTextColor = theme.textSecondary,
        cursorColor = theme.secondaryAccent,
        focusedContainerColor = theme.elevatedSurface.copy(alpha = 0.65f),
        unfocusedContainerColor = theme.elevatedSurface.copy(alpha = 0.45f),
        focusedBorderColor = theme.secondaryAccent,
        unfocusedBorderColor = theme.borderColor,
        focusedLabelColor = theme.secondaryAccent,
        unfocusedLabelColor = theme.textSecondary
    )

@Composable
private fun HighContrastField(
    value: String,
    onValueChange: (String) -> Unit,
    labelText: String,
    theme: AppThemeStyle,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(labelText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
        textStyle = TextStyle(
            color = theme.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        ),
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        colors = dialogFieldColors(theme),
        modifier = modifier.fillMaxWidth()
    )
}

private fun startOfDayMillis(ms: Long): Long {
    val cal = Calendar.getInstance().apply {
        timeInMillis = ms
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return cal.timeInMillis
}

private fun endOfDayMillis(dayStartMs: Long): Long {
    val cal = Calendar.getInstance().apply {
        timeInMillis = dayStartMs
        set(Calendar.HOUR_OF_DAY, 23)
        set(Calendar.MINUTE, 59)
        set(Calendar.SECOND, 59)
        set(Calendar.MILLISECOND, 999)
    }
    return cal.timeInMillis
}

private fun startOfTodayMs(): Long = startOfDayMillis(System.currentTimeMillis())

private fun formatSpanishFullDate(dateMillis: Long): String {
    val cal = Calendar.getInstance().apply { timeInMillis = dateMillis }
    val days = listOf("domingo", "lunes", "martes", "miércoles", "jueves", "viernes", "sábado")
    val months = listOf(
        "enero", "febrero", "marzo", "abril", "mayo", "junio",
        "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre"
    )
    val dName = days.getOrElse(cal.get(Calendar.DAY_OF_WEEK) - 1) { "día" }
    val dayNum = "%02d".format(Locale.US, cal.get(Calendar.DAY_OF_MONTH))
    val mName = months.getOrElse(cal.get(Calendar.MONTH)) { "mes" }
    val yearNum = cal.get(Calendar.YEAR)
    return "$dName, $dayNum, $mName, $yearNum"
}

private fun formatDayMonthRange(startMillis: Long, endMillis: Long): String {
    val months = listOf(
        "enero", "febrero", "marzo", "abril", "mayo", "junio",
        "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre"
    )
    val c1 = Calendar.getInstance().apply { timeInMillis = startMillis }
    val c2 = Calendar.getInstance().apply { timeInMillis = endMillis }
    val d1 = "%02d".format(Locale.US, c1.get(Calendar.DAY_OF_MONTH))
    val m1 = months.getOrElse(c1.get(Calendar.MONTH)) { "" }
    val d2 = "%02d".format(Locale.US, c2.get(Calendar.DAY_OF_MONTH))
    val m2 = months.getOrElse(c2.get(Calendar.MONTH)) { "" }
    return "$d1 $m1 hasta $d2 $m2"
}

private fun mondayOfWeekMillis(referenceMillis: Long): Long {
    val cal = Calendar.getInstance().apply {
        timeInMillis = referenceMillis
        firstDayOfWeek = Calendar.MONDAY
        set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return cal.timeInMillis
}

private fun sundayOfWeekMillis(mondayMillis: Long): Long {
    val cal = Calendar.getInstance().apply {
        timeInMillis = mondayMillis
        add(Calendar.DAY_OF_YEAR, 6)
        set(Calendar.HOUR_OF_DAY, 23)
        set(Calendar.MINUTE, 59)
        set(Calendar.SECOND, 59)
        set(Calendar.MILLISECOND, 999)
    }
    return cal.timeInMillis
}

private fun round2(value: Double): Double = (value * 100.0).roundToLong() / 100.0

private fun parseDecimalAmount(raw: String): Double? {
    val cleaned = raw.replace("$", "").replace(",", ".").trim()
    if (cleaned.isEmpty()) return null
    val parsed = cleaned.toDoubleOrNull() ?: return null
    if (!parsed.isFinite() || parsed < 0.0) return null
    return round2(parsed)
}

@Composable
fun HistoryTabSection(theme: AppThemeStyle) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        AppPrefs.rolloverDailyExpensesIfNewDay(context)
    }

    val historyList by AppPrefs.historyRecords.collectAsState()
    val simHistory by AppPrefs.simHistoryRecords.collectAsState()
    val operation by com.dashpilotauto.app.data.RealOperationSettings.state.collectAsState()
    val dailyList by AppPrefs.dailyEarningsFlow.collectAsState()
    val dailyExpensesList by AppPrefs.dailyExpensesFlow.collectAsState()
    val weeklyList by AppPrefs.weeklyEarningsFlow.collectAsState()
    val manualExpensesAndWear by AppPrefs.manualExpensesAndWearFlow.collectAsState()
    val netClearedOffset by AppPrefs.netClearedOffsetFlow.collectAsState()

    var filterMode by remember { mutableStateOf(HistoryTabFilterMode.ACEPTADAS) }
    var editingRecord by remember { mutableStateOf<OrderHistoryRecord?>(null) }
    var editingDaily by remember { mutableStateOf<DailyEarningsEntry?>(null) }
    var editingWeekly by remember { mutableStateOf<WeeklyEarningsEntry?>(null) }
    var editingDailyExpense by remember { mutableStateOf<DailyExpenseEntry?>(null) }
    var showAddExpenseDialog by remember { mutableStateOf(false) }
    var showEditExpenseDialog by remember { mutableStateOf(false) }
    var showSaveDailyExpenseDialog by remember { mutableStateOf(false) }

    var showSaveModal by remember { mutableStateOf(false) }
    var initialSaveTab by remember { mutableStateOf(SaveModalTab.ORDEN) }

    val nowMs = rememberHistorySummaryNow(historyList)
    val zone = ZoneId.systemDefault()
    val todaySummary = remember(historyList, nowMs, zone) {
        CommandCenterSummaryEngine.calculate(historyList, nowMs, zone)
    }
    val weekSummary = remember(historyList, nowMs, zone) {
        CommandCenterSummaryEngine.calculate(historyList, nowMs, zone, HistoryPeriod.WEEK)
    }
    val acceptedOrders = remember(historyList) { historyList.filter { it.accepted } }
    val dayAcceptedSum = todaySummary.acceptedPayout
    val dayAcceptedCount = todaySummary.acceptedCount
    val weekAcceptedSum = weekSummary.acceptedPayout
    val weekAcceptedCount = weekSummary.acceptedCount
    val totalAcceptedEarnings = remember(acceptedOrders) {
        CommandCenterSummaryEngine.sumPayout(acceptedOrders)
    }
    val totalAcceptedMiles = remember(acceptedOrders) {
        acceptedOrders.filter { it.miles.isFinite() && it.miles > 0.0 }.sumOf { it.miles }
    }
    val totalAcceptedMinutes = remember(acceptedOrders) {
        acceptedOrders.sumOf { it.minutes.coerceAtLeast(0) }
    }
    val avgDollarsPerMile = remember(totalAcceptedEarnings, totalAcceptedMiles) {
        if (totalAcceptedMiles > 0.05) totalAcceptedEarnings / totalAcceptedMiles else 0.0
    }
    val avgDollarsPerHour = remember(totalAcceptedEarnings, totalAcceptedMinutes) {
        if (totalAcceptedMinutes > 0) totalAcceptedEarnings / (totalAcceptedMinutes.toDouble() / 60.0) else 0.0
    }

    var dailyGoal by remember { mutableStateOf(AppPrefs.getDailyEarningsGoal(context)) }
    var weeklyGoal by remember { mutableStateOf(AppPrefs.getWeeklyEarningsGoal(context)) }
    var showGoalsEditor by remember { mutableStateOf(false) }

    val visibleRecords = remember(historyList, filterMode) {
        when (filterMode) {
            HistoryTabFilterMode.ACEPTADAS -> historyList.filter { it.accepted }
            HistoryTabFilterMode.TODAS -> historyList
            HistoryTabFilterMode.RECHAZADAS -> historyList.filter { !it.accepted }
            HistoryTabFilterMode.GASTOS -> emptyList()
        }
    }

    val formatter = remember { SimpleDateFormat("EEE HH:mm", Locale.getDefault()) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (operation.simulatorEnabled || simHistory.isNotEmpty()) SimulatorHistorySummary(simHistory, theme)
        val rejectedOrders = remember(historyList) { historyList.filterNot { it.accepted } }
        Card(colors = CardDefaults.cardColors(containerColor = theme.cardSurface), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Ofertas registradas", color = theme.textPrimary, fontWeight = FontWeight.Bold)
                Text("Aceptadas: ${acceptedOrders.size} · ${String.format(Locale.US, "$%.2f", totalAcceptedEarnings)}",
                    color = Color(0xFF22C55E), fontWeight = FontWeight.Bold)
                Text("Rechazadas: ${rejectedOrders.size} · ${String.format(Locale.US, "$%.2f", CommandCenterSummaryEngine.sumPayout(rejectedOrders))}",
                    color = Color(0xFFF87171), fontWeight = FontWeight.Bold)
                Text("Importes de ofertas, no pagos liquidados.", color = theme.textSecondary, fontSize = 11.sp)
            }
        }
        Card(
            colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, Color(0xFF22C55E).copy(alpha = 0.7f), RoundedCornerShape(18.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Control de ofertas aceptadas",
                        color = Color(0xFF4ADE80),
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp
                    )
                    Button(
                        onClick = {
                            initialSaveTab = SaveModalTab.ORDEN
                            showSaveModal = true
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Guardar", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = theme.elevatedSurface),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text("HOY ($dayAcceptedCount)", color = theme.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text("$${"%.2f".format(Locale.US, dayAcceptedSum)}", color = Color(0xFF4ADE80), fontSize = 16.sp, fontWeight = FontWeight.Black)
                        }
                    }
                    Card(
                        colors = CardDefaults.cardColors(containerColor = theme.elevatedSurface),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text("SEMANA LUN-DOM ($weekAcceptedCount)", color = theme.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text("$${"%.2f".format(Locale.US, weekAcceptedSum)}", color = theme.secondaryAccent, fontSize = 16.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        color = theme.elevatedSurface,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                            Text("PROMEDIO $/MI", color = theme.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text("$${"%.2f".format(Locale.US, avgDollarsPerMile)}/mi", color = Color(0xFF38BDF8), fontSize = 14.sp, fontWeight = FontWeight.Black)
                        }
                    }
                    Surface(
                        color = theme.elevatedSurface,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                            Text("PROMEDIO $/H", color = theme.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text("$${"%.2f".format(Locale.US, avgDollarsPerHour)}/h", color = Color(0xFFFBBF24), fontSize = 14.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }

                val dailyProgress = (dayAcceptedSum / dailyGoal.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)
                val weeklyProgress = (weekAcceptedSum / weeklyGoal.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Meta Hoy: $${"%.2f".format(Locale.US, dayAcceptedSum)} / $${"%.0f".format(Locale.US, dailyGoal)} (${(dailyProgress * 100).toInt()}%)",
                            color = theme.textPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        TextButton(
                            onClick = { showGoalsEditor = true },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                        ) {
                            Text("Metas", color = theme.secondaryAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    LinearProgressIndicator(
                        progress = { dailyProgress },
                        modifier = Modifier.fillMaxWidth().height(8.dp),
                        color = Color(0xFF22C55E),
                        trackColor = theme.elevatedSurface
                    )

                    Text(
                        text = "Meta Semana (Lun-Dom): $${"%.2f".format(Locale.US, weekAcceptedSum)} / $${"%.0f".format(Locale.US, weeklyGoal)} (${(weeklyProgress * 100).toInt()}%)",
                        color = theme.textPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    LinearProgressIndicator(
                        progress = { weeklyProgress },
                        modifier = Modifier.fillMaxWidth().height(8.dp),
                        color = Color(0xFF38BDF8),
                        trackColor = theme.elevatedSurface
                    )
                }

                Surface(
                    color = theme.elevatedSurface,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Total aceptadas (${acceptedOrders.size})", color = theme.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text("$${"%.2f".format(Locale.US, totalAcceptedEarnings)}", color = Color(0xFF22C55E), fontSize = 15.sp, fontWeight = FontWeight.Black)
                    }
                }
            }
        }

        var expensesRefresh by remember { mutableIntStateOf(0) }
        val totalExpensesAndWear = remember(manualExpensesAndWear, expensesRefresh) {
            round2(manualExpensesAndWear.coerceAtLeast(0.0))
        }
        val netRealEarnings = remember(totalAcceptedEarnings, totalExpensesAndWear, netClearedOffset) {
            round2((totalAcceptedEarnings - totalExpensesAndWear - netClearedOffset).coerceAtLeast(0.0))
        }
        val irsEstimatedDeduction = remember(totalAcceptedMiles) {
            round2(totalAcceptedMiles * 0.70)
        }
        val hotspotSlots = remember(historyList) { DashPilotAdvancedStore.computeHourlyHotspotSummary(historyList) }
        val rejectRanking = remember(historyList) { DashPilotAdvancedStore.computeMerchantRejectRanking(historyList) }

        fun executeClearExpenses() {
            AppPrefs.clearManualExpensesAndWear(context)
            runCatching {
                context.getSharedPreferences("dashpilot_adv_suite_v3210", Context.MODE_PRIVATE)
                    .edit().remove("route_expenses_json").apply()
            }
            expensesRefresh++
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, theme.borderColor, RoundedCornerShape(18.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Ganancia Neta y Analítica", color = Color(0xFF38BDF8), fontWeight = FontWeight.Black, fontSize = 14.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(
                            onClick = {
                                AppPrefs.addManualExpensesAndWear(context, 20.0)
                                expensesRefresh++
                            },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                        ) {
                            Text("+$20 Gas", color = Color(0xFFFBBF24), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        TextButton(
                            onClick = {
                                AppPrefs.addManualExpensesAndWear(context, 5.0)
                                expensesRefresh++
                            },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                        ) {
                            Text("+$5 Peaje", color = theme.secondaryAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        TextButton(
                            onClick = {
                                val acceptedList = historyList.filter { it.accepted }
                                val grossSum = acceptedList.sumOf { it.payout }
                                val milesSum = acceptedList.sumOf { it.miles }
                                val minsSum = acceptedList.sumOf { it.minutes }
                                val dpmVal = if (milesSum > 0.0) grossSum / milesSum else 0.0
                                val dphVal = if (minsSum > 0) (grossSum / (minsSum / 60.0)) else 0.0
                                val irsVal = milesSum * 0.70
                                val report = "Bruto (${acceptedList.size}): $${"%.2f".format(Locale.US, grossSum)} | Neto: $${"%.2f".format(Locale.US, netRealEarnings)} | Gastos: $${"%.2f".format(Locale.US, totalExpensesAndWear)} | IRS est.: $${"%.2f".format(Locale.US, irsVal)} | $/mi: ${"%.2f".format(Locale.US, dpmVal)} | $/h: ${"%.2f".format(Locale.US, dphVal)}"
                                runCatching {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("Reporte", report))
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                        ) {
                            Text("Copiar", color = Color(0xFF4ADE80), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Text(
                    text = "Deducción IRS estimada (${String.format(Locale.US, "%.1f", totalAcceptedMiles)} mi): $${String.format(Locale.US, "%.2f", irsEstimatedDeduction)}",
                    color = Color(0xFFFBBF24),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(color = theme.elevatedSurface, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f)) {
                        Column(modifier = Modifier.padding(9.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("GANANCIA NETA", color = theme.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                TextButton(
                                    onClick = {
                                        val nextOffset = round2((totalAcceptedEarnings - totalExpensesAndWear).coerceAtLeast(0.0))
                                        AppPrefs.setNetClearedOffset(context, nextOffset)
                                    },
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                    modifier = Modifier.height(22.dp)
                                ) {
                                    Text("Limpiar", color = Color(0xFF38BDF8), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            Text("$${"%.2f".format(Locale.US, netRealEarnings)}", color = Color(0xFF4ADE80), fontSize = 15.sp, fontWeight = FontWeight.Black)
                        }
                    }
                    Surface(
                        color = theme.elevatedSurface,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(9.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("GASTOS HOY", color = theme.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                TextButton(
                                    onClick = { showSaveDailyExpenseDialog = true },
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                    modifier = Modifier.height(22.dp)
                                ) {
                                    Text("Guardar Día", color = Color(0xFFFBBF24), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            Text(
                                text = "$${"%.2f".format(Locale.US, totalExpensesAndWear)}",
                                color = if (totalExpensesAndWear > 0.0) Color(0xFFF87171) else theme.textPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Black
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = { showAddExpenseDialog = true },
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                    modifier = Modifier.height(22.dp)
                                ) {
                                    Text("Agregar", color = Color(0xFF4ADE80), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                                TextButton(
                                    onClick = { showEditExpenseDialog = true },
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                    modifier = Modifier.height(22.dp)
                                ) {
                                    Text("Editar", color = Color(0xFF38BDF8), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                                TextButton(
                                    onClick = { executeClearExpenses() },
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                    modifier = Modifier.height(22.dp)
                                ) {
                                    Text("Limpiar", color = Color(0xFFF87171), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                if (hotspotSlots.isNotEmpty()) {
                    Text("Mapa de Calor por Horario:", color = theme.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    hotspotSlots.take(3).forEach { (slot, stats) ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(slot, color = theme.textSecondary, fontSize = 11.sp)
                            Text(stats, color = Color(0xFF4ADE80), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                com.dashpilotauto.app.ui.GpsHeatmapCard(
                    textPrimary = theme.textPrimary,
                    textSecondary = theme.textSecondary,
                    accentColor = theme.secondaryAccent
                )

                if (rejectRanking.isNotEmpty()) {
                    Text("Tiendas más rechazadas (toca para bloquear):", color = theme.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    rejectRanking.take(4).forEach { (storeName, count) ->
                        val isBlocked = DashPilotAdvancedStore.isMerchantBlocked(context, storeName)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("$storeName ($count rech.)", color = if (isBlocked) Color(0xFFF87171) else theme.textSecondary, fontSize = 11.sp)
                            TextButton(
                                onClick = {
                                    DashPilotAdvancedStore.toggleBlockedMerchant(context, storeName)
                                    expensesRefresh++
                                },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                            ) {
                                Text(if (isBlocked) "Bloqueada" else "Bloquear", color = if (isBlocked) Color(0xFFF87171) else theme.secondaryAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        if (weeklyList.isNotEmpty()) {
            Text("Totales Semanales Guardados (${weeklyList.size})", color = theme.secondaryAccent, fontWeight = FontWeight.Black, fontSize = 13.sp)
            weeklyList.forEach { wEntry ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.2.dp, theme.secondaryAccent.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("TOTAL SEMANAL (LUN-DOM)", color = theme.secondaryAccent, fontWeight = FontWeight.Black, fontSize = 11.sp)
                            Text("$${"%.2f".format(Locale.US, wEntry.totalAmount)}", color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 15.sp)
                        }
                        Text(wEntry.rangeLabel, color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text("Días sumados: ${wEntry.daysIncluded}", color = theme.textSecondary, fontSize = 11.sp)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { editingWeekly = wEntry }) {
                                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp), tint = theme.primaryAccent)
                                Spacer(Modifier.width(4.dp))
                                Text("Editar", color = theme.textPrimary, fontSize = 12.sp)
                            }
                            TextButton(onClick = { AppPrefs.deleteWeeklyEarnings(context, wEntry.id) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color(0xFFF87171))
                                Spacer(Modifier.width(4.dp))
                                Text("Eliminar", color = Color(0xFFF87171), fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        if (dailyList.isNotEmpty()) {
            Text("Totales Diarios Guardados (${dailyList.size})", color = Color(0xFFFBBF24), fontWeight = FontWeight.Black, fontSize = 13.sp)
            dailyList.forEach { dEntry ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.2.dp, Color(0xFFFBBF24).copy(alpha = 0.65f), RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("TOTAL DIARIO", color = Color(0xFFFBBF24), fontWeight = FontWeight.Black, fontSize = 11.sp)
                            Text("$${"%.2f".format(Locale.US, dEntry.totalAmount)}", color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 15.sp)
                        }
                        Text(dEntry.dateLabel, color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { editingDaily = dEntry }) {
                                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp), tint = theme.primaryAccent)
                                Spacer(Modifier.width(4.dp))
                                Text("Editar", color = theme.textPrimary, fontSize = 12.sp)
                            }
                            TextButton(onClick = { AppPrefs.deleteDailyEarnings(context, dEntry.id) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color(0xFFF87171))
                                Spacer(Modifier.width(4.dp))
                                Text("Eliminar", color = Color(0xFFF87171), fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HistoryTabFilterMode.entries.forEach { mode ->
                val selected = filterMode == mode
                Button(
                    onClick = { filterMode = mode },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (selected) {
                            if (mode == HistoryTabFilterMode.GASTOS) Color(0xFFDC2626) else theme.primaryAccent
                        } else {
                            theme.elevatedSurface
                        }
                    )
                ) {
                    Text(
                        text = mode.label,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (selected) Color.White else theme.textPrimary,
                        maxLines = 1
                    )
                }
            }
            if (filterMode != HistoryTabFilterMode.GASTOS && historyList.isNotEmpty()) {
                IconButton(onClick = { AppPrefs.clearHistory(context) }) {
                    Icon(Icons.Rounded.DeleteSweep, contentDescription = "Borrar todo", tint = Color(0xFFF87171))
                }
            }
        }

        if (filterMode == HistoryTabFilterMode.GASTOS) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Gastos por Fecha (${dailyExpensesList.size})",
                    color = Color(0xFFF87171),
                    fontWeight = FontWeight.Black,
                    fontSize = 13.sp
                )
                Button(
                    onClick = { showSaveDailyExpenseDialog = true },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(15.dp), tint = Color.White)
                    Spacer(Modifier.width(4.dp))
                    Text("Guardar Fecha", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }

            if (dailyExpensesList.isEmpty()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Aún no hay tarjetas de gastos guardadas por fecha. Al cambiar de día con gastos > $0.00 se guardan automáticamente o puedes guardarlos aquí.",
                        color = theme.textSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                dailyExpensesList.forEach { expEntry ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.2.dp, Color(0xFFEF4444).copy(alpha = 0.7f), RoundedCornerShape(16.dp))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("GASTO DEL DÍA", color = Color(0xFFF87171), fontWeight = FontWeight.Black, fontSize = 11.sp)
                                Text(
                                    text = "$${"%.2f".format(Locale.US, expEntry.totalAmount)}",
                                    color = Color(0xFFF87171),
                                    fontWeight = FontWeight.Black,
                                    fontSize = 15.sp
                                )
                            }
                            Text(expEntry.dateLabel, color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            if (expEntry.note.isNotBlank()) {
                                Text(expEntry.note, color = theme.textSecondary, fontSize = 11.sp)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                TextButton(onClick = { editingDailyExpense = expEntry }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp), tint = theme.primaryAccent)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Editar", color = theme.textPrimary, fontSize = 12.sp)
                                }
                                TextButton(onClick = { AppPrefs.deleteDailyExpense(context, expEntry.id) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color(0xFFF87171))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Eliminar", color = Color(0xFFF87171), fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        } else if (visibleRecords.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Aún no hay órdenes guardadas en este filtro.",
                    color = theme.textSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            visibleRecords.forEach { record ->
                val accent = if (record.accepted) Color(0xFF22C55E) else Color(0xFFEF4444)
                val lineAddress = record.customerAddress.ifBlank { record.address }.ifBlank { "Sin dirección" }
                val customerLabel = record.customerName.ifBlank { "Cliente no detectado" }

                Card(
                    colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                text = if (record.accepted) "ACEPTADA" else "RECHAZADA",
                                color = accent,
                                fontWeight = FontWeight.Black,
                                fontSize = 11.sp
                            )
                            Text(
                                text = formatter.format(Date(record.timestampMs)),
                                color = theme.textSecondary,
                                fontSize = 11.sp
                            )
                        }

                        Text(record.merchant, color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)

                        if (record.accepted) {
                            Text(
                                text = "Cliente: $customerLabel",
                                color = theme.secondaryAccent,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                            Text(
                                text = lineAddress,
                                color = theme.textSecondary,
                                fontSize = 12.sp,
                                maxLines = 1
                            )
                        } else if (record.address.isNotBlank() && record.address != "Sin dirección") {
                            Text(record.address, color = theme.textSecondary, fontSize = 12.sp, maxLines = 1)
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("$${"%.2f".format(Locale.US, record.payout)}", color = accent, fontWeight = FontWeight.Black, fontSize = 14.sp)
                            Text("${"%.1f".format(Locale.US, record.miles)} mi", color = theme.secondaryAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text("${record.minutes} min", color = Color(0xFFFBBF24), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(onClick = { editingRecord = record }) {
                                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp), tint = theme.primaryAccent)
                                Spacer(Modifier.width(4.dp))
                                Text("Editar", color = theme.textPrimary, fontSize = 12.sp)
                            }
                            TextButton(onClick = { AppPrefs.deleteHistoryRecord(context, record.id) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color(0xFFF87171))
                                Spacer(Modifier.width(4.dp))
                                Text("Eliminar", color = Color(0xFFF87171), fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        if (showSaveDailyExpenseDialog) {
            var chosenDayMs by remember { mutableStateOf(startOfTodayMs()) }
            val dayStartSelected = remember(chosenDayMs) { startOfDayMillis(chosenDayMs) }
            val formattedSelectedDay = remember(dayStartSelected) { formatSpanishFullDate(dayStartSelected) }
            var dayExpenseAmount by remember(totalExpensesAndWear) {
                mutableStateOf("%.2f".format(Locale.US, totalExpensesAndWear))
            }
            var dayExpenseNote by remember { mutableStateOf("Gastos registrados en historial") }
            var resetTodayAfterSave by remember { mutableStateOf(false) }

            AlertDialog(
                onDismissRequest = { showSaveDailyExpenseDialog = false },
                containerColor = theme.cardSurface,
                title = { Text("Guardar Gastos por Fecha", color = theme.textPrimary, fontWeight = FontWeight.Black, fontSize = 16.sp) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Fecha:", color = theme.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Surface(
                            color = theme.elevatedSurface,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = { chosenDayMs -= 86_400_000L }) {
                                    Icon(Icons.Rounded.ChevronLeft, contentDescription = "Día anterior", tint = theme.textPrimary)
                                }
                                Text(
                                    text = formattedSelectedDay,
                                    color = theme.textPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { chosenDayMs += 86_400_000L }) {
                                    Icon(Icons.Rounded.ChevronRight, contentDescription = "Día siguiente", tint = theme.textPrimary)
                                }
                            }
                        }
                        HighContrastField(
                            value = dayExpenseAmount,
                            onValueChange = { dayExpenseAmount = it },
                            labelText = "Monto de gastos de esa fecha ($)",
                            theme = theme,
                            keyboardType = KeyboardType.Decimal
                        )
                        HighContrastField(
                            value = dayExpenseNote,
                            onValueChange = { dayExpenseNote = it },
                            labelText = "Nota (opcional)",
                            theme = theme
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Dejar gastos de hoy en $0.00 al guardar", color = theme.textSecondary, fontSize = 11.sp, modifier = Modifier.weight(1f))
                            Switch(
                                checked = resetTodayAfterSave,
                                onCheckedChange = { resetTodayAfterSave = it }
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val amt = parseDecimalAmount(dayExpenseAmount) ?: 0.0
                            AppPrefs.addOrUpdateDailyExpense(
                                context = context,
                                entry = DailyExpenseEntry(
                                    id = dayStartSelected,
                                    dateMillis = dayStartSelected,
                                    dateLabel = formattedSelectedDay,
                                    totalAmount = amt,
                                    note = dayExpenseNote.trim()
                                )
                            )
                            if (resetTodayAfterSave) {
                                AppPrefs.clearManualExpensesAndWear(context)
                                expensesRefresh++
                            }
                            showSaveDailyExpenseDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                    ) {
                        Text("Guardar Tarjeta", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showSaveDailyExpenseDialog = false }) {
                        Text("Cancelar", color = theme.textSecondary)
                    }
                }
            )
        }

        val currentEditExpense = editingDailyExpense
        if (currentEditExpense != null) {
            var editDateLabel by remember(currentEditExpense.id) { mutableStateOf(currentEditExpense.dateLabel) }
            var editAmountText by remember(currentEditExpense.id) {
                mutableStateOf("%.2f".format(Locale.US, currentEditExpense.totalAmount))
            }
            var editNoteText by remember(currentEditExpense.id) { mutableStateOf(currentEditExpense.note) }

            AlertDialog(
                onDismissRequest = { editingDailyExpense = null },
                containerColor = theme.cardSurface,
                title = { Text("Editar Tarjeta de Gastos", color = theme.textPrimary, fontWeight = FontWeight.Black, fontSize = 16.sp) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        HighContrastField(editDateLabel, { editDateLabel = it }, "Fecha", theme)
                        HighContrastField(editAmountText, { editAmountText = it }, "Monto ($)", theme, keyboardType = KeyboardType.Decimal)
                        HighContrastField(editNoteText, { editNoteText = it }, "Nota", theme)
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val amt = parseDecimalAmount(editAmountText) ?: currentEditExpense.totalAmount
                            AppPrefs.addOrUpdateDailyExpense(
                                context = context,
                                entry = currentEditExpense.copy(
                                    dateLabel = editDateLabel.trim().ifBlank { currentEditExpense.dateLabel },
                                    totalAmount = amt,
                                    note = editNoteText.trim()
                                )
                            )
                            editingDailyExpense = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                    ) {
                        Text("Guardar", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { editingDailyExpense = null }) {
                        Text("Cancelar", color = theme.textSecondary)
                    }
                }
            )
        }

        if (showAddExpenseDialog) {
            var newExpenseText by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { showAddExpenseDialog = false },
                containerColor = theme.cardSurface,
                title = { Text("Agregar Nuevo Gasto", color = theme.textPrimary, fontWeight = FontWeight.Black, fontSize = 16.sp) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Gastos actuales: $${"%.2f".format(Locale.US, totalExpensesAndWear)}",
                            color = theme.textSecondary,
                            fontSize = 12.sp
                        )
                        HighContrastField(
                            value = newExpenseText,
                            onValueChange = { newExpenseText = it },
                            labelText = "Monto a sumar ($)",
                            theme = theme,
                            keyboardType = KeyboardType.Decimal
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val addVal = parseDecimalAmount(newExpenseText)
                            if (addVal != null && addVal > 0.0) {
                                AppPrefs.addManualExpensesAndWear(context, addVal)
                                expensesRefresh++
                            }
                            showAddExpenseDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                    ) {
                        Text("Agregar", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showAddExpenseDialog = false }) {
                        Text("Cancelar", color = theme.textSecondary)
                    }
                }
            )
        }

        if (showEditExpenseDialog) {
            var editExpenseText by remember(totalExpensesAndWear) {
                mutableStateOf("%.2f".format(Locale.US, totalExpensesAndWear))
            }
            AlertDialog(
                onDismissRequest = { showEditExpenseDialog = false },
                containerColor = theme.cardSurface,
                title = { Text("Editar Valor de Gastos", color = theme.textPrimary, fontWeight = FontWeight.Black, fontSize = 16.sp) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Reemplaza directamente el valor de gastos:",
                            color = theme.textSecondary,
                            fontSize = 12.sp
                        )
                        HighContrastField(
                            value = editExpenseText,
                            onValueChange = { editExpenseText = it },
                            labelText = "Nuevo valor de gastos ($)",
                            theme = theme,
                            keyboardType = KeyboardType.Decimal
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val directVal = parseDecimalAmount(editExpenseText) ?: totalExpensesAndWear
                            AppPrefs.setManualExpensesAndWear(context, directVal)
                            expensesRefresh++
                            showEditExpenseDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = theme.primaryAccent)
                    ) {
                        Text("Guardar Edición", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showEditExpenseDialog = false }) {
                        Text("Cancelar", color = theme.textSecondary)
                    }
                }
            )
        }

        if (showGoalsEditor) {
            var dText by remember(dailyGoal) { mutableStateOf("%.2f".format(Locale.US, dailyGoal)) }
            var wText by remember(weeklyGoal) { mutableStateOf("%.2f".format(Locale.US, weeklyGoal)) }
            AlertDialog(
                onDismissRequest = { showGoalsEditor = false },
                containerColor = theme.cardSurface,
                title = { Text("Metas de Ganancias", color = theme.textPrimary, fontWeight = FontWeight.Black, fontSize = 16.sp) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        HighContrastField(dText, { dText = it }, "Meta diaria ($)", theme, keyboardType = KeyboardType.Decimal)
                        HighContrastField(wText, { wText = it }, "Meta semanal Lun-Dom ($)", theme, keyboardType = KeyboardType.Decimal)
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val nextD = (parseDecimalAmount(dText) ?: dailyGoal).coerceAtLeast(1.0)
                            val nextW = (parseDecimalAmount(wText) ?: weeklyGoal).coerceAtLeast(1.0)
                            AppPrefs.setDailyEarningsGoal(context, nextD)
                            AppPrefs.setWeeklyEarningsGoal(context, nextW)
                            dailyGoal = nextD
                            weeklyGoal = nextW
                            showGoalsEditor = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                    ) {
                        Text("Guardar", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showGoalsEditor = false }) {
                        Text("Cancelar", color = theme.textSecondary)
                    }
                }
            )
        }
    }

    if (showSaveModal) {
        SaveThreeTabsDialog(
            theme = theme,
            initialTab = initialSaveTab,
            acceptedOrders = acceptedOrders,
            dailyEntries = dailyList,
            onDismiss = { showSaveModal = false },
            onSaveOrder = { created ->
                AppPrefs.addHistoryRecord(context, created.copy(accepted = true))
                showSaveModal = false
            },
            onSaveDaily = { dailyEntry ->
                AppPrefs.addDailyEarnings(context, dailyEntry)
                showSaveModal = false
            },
            onSaveWeekly = { weeklyEntry ->
                AppPrefs.addWeeklyEarnings(context, weeklyEntry)
                showSaveModal = false
            }
        )
    }

    val currentEditOrder = editingRecord
    if (currentEditOrder != null) {
        HistoryOrderEditorDialog(
            theme = theme,
            title = "Editar orden",
            initial = currentEditOrder,
            onDismiss = { editingRecord = null },
            onSave = { saved ->
                AppPrefs.updateHistoryRecord(context, saved)
                editingRecord = null
            }
        )
    }

    val currentEditDaily = editingDaily
    if (currentEditDaily != null) {
        DailyEditorDialog(
            theme = theme,
            entry = currentEditDaily,
            onDismiss = { editingDaily = null },
            onSave = { updated ->
                AppPrefs.updateDailyEarnings(context, updated)
                editingDaily = null
            }
        )
    }

    val currentEditWeekly = editingWeekly
    if (currentEditWeekly != null) {
        WeeklyEditorDialog(
            theme = theme,
            entry = currentEditWeekly,
            onDismiss = { editingWeekly = null },
            onSave = { updated ->
                AppPrefs.updateWeeklyEarnings(context, updated)
                editingWeekly = null
            }
        )
    }
}

@Composable
private fun SaveThreeTabsDialog(
    theme: AppThemeStyle,
    initialTab: SaveModalTab,
    acceptedOrders: List<OrderHistoryRecord>,
    dailyEntries: List<DailyEarningsEntry>,
    onDismiss: () -> Unit,
    onSaveOrder: (OrderHistoryRecord) -> Unit,
    onSaveDaily: (DailyEarningsEntry) -> Unit,
    onSaveWeekly: (WeeklyEarningsEntry) -> Unit
) {
    var selectedTab by remember { mutableStateOf(initialTab) }

    var merchant by remember { mutableStateOf("") }
    var customerName by remember { mutableStateOf("") }
    var customerAddress by remember { mutableStateOf("") }
    var payoutText by remember { mutableStateOf("0.00") }
    var milesText by remember { mutableStateOf("0.0") }
    var minutesText by remember { mutableStateOf("0") }

    var selectedDayMillis by remember { mutableStateOf(startOfTodayMs()) }
    val dayRangeStart = remember(selectedDayMillis) { startOfDayMillis(selectedDayMillis) }
    val dayRangeEnd = remember(dayRangeStart) { endOfDayMillis(dayRangeStart) }
    val acceptedOrdersForDay = remember(acceptedOrders, dayRangeStart, dayRangeEnd) {
        acceptedOrders.filter { it.timestampMs in dayRangeStart..dayRangeEnd }
    }
    val autoDaySum = remember(acceptedOrdersForDay) {
        CommandCenterSummaryEngine.sumPayout(acceptedOrdersForDay)
    }
    var dailyAmountText by remember(dayRangeStart, autoDaySum) {
        mutableStateOf("%.2f".format(Locale.US, autoDaySum))
    }
    val formattedDay = remember(dayRangeStart) { formatSpanishFullDate(dayRangeStart) }

    val defaultMonday = remember { mondayOfWeekMillis(System.currentTimeMillis()) }
    val defaultSunday = remember { sundayOfWeekMillis(defaultMonday) }
    var weekStartMillis by remember { mutableStateOf(defaultMonday) }
    var weekEndMillis by remember { mutableStateOf(defaultSunday) }

    val summedDaysInWeek = remember(dailyEntries, weekStartMillis, weekEndMillis) {
        dailyEntries.filter { entry ->
            val dMs = startOfDayMillis(entry.dateMillis)
            dMs in weekStartMillis..weekEndMillis
        }
    }
    val autoWeekSum = remember(summedDaysInWeek) {
        round2(summedDaysInWeek.sumOf { it.totalAmount })
    }
    var weeklyAmountText by remember(autoWeekSum) {
        mutableStateOf("%.2f".format(Locale.US, autoWeekSum))
    }
    val weekRangeLabel = remember(weekStartMillis, weekEndMillis) {
        formatDayMonthRange(weekStartMillis, weekEndMillis)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = theme.cardSurface,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Guardar en Control", color = theme.textPrimary, fontWeight = FontWeight.Black, fontSize = 16.sp)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SaveModalTab.entries.forEach { tab ->
                        val active = selectedTab == tab
                        Button(
                            onClick = { selectedTab = tab },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (active) theme.primaryAccent else theme.elevatedSurface
                            )
                        ) {
                            Text(tab.title, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = theme.textPrimary)
                        }
                    }
                }
            }
        },
        text = {
            when (selectedTab) {
                SaveModalTab.ORDEN -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        HighContrastField(merchant, { merchant = it }, "Tienda / Restaurante", theme)
                        HighContrastField(customerName, { customerName = it }, "Nombre del cliente", theme)
                        HighContrastField(customerAddress, { customerAddress = it }, "Dirección del cliente", theme)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            HighContrastField(payoutText, { payoutText = it }, "Pago ($)", theme, Modifier.weight(1f), KeyboardType.Decimal)
                            HighContrastField(milesText, { milesText = it }, "Millas", theme, Modifier.weight(1f), KeyboardType.Decimal)
                            HighContrastField(minutesText, { minutesText = it }, "Min", theme, Modifier.weight(1f), KeyboardType.Number)
                        }
                    }
                }

                SaveModalTab.DIARIO -> {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Fecha elegida:", color = theme.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Surface(
                            color = theme.elevatedSurface,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = { selectedDayMillis -= 86_400_000L }) {
                                    Icon(Icons.Rounded.ChevronLeft, contentDescription = "Día anterior", tint = theme.textPrimary)
                                }
                                Text(
                                    text = formattedDay,
                                    color = theme.textPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { selectedDayMillis += 86_400_000L }) {
                                    Icon(Icons.Rounded.ChevronRight, contentDescription = "Día siguiente", tint = theme.textPrimary)
                                }
                            }
                        }
                        Text(
                            text = "Órdenes aceptadas en fecha: ${acceptedOrdersForDay.size} • Detectado: $${"%.2f".format(Locale.US, autoDaySum)}",
                            color = theme.secondaryAccent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        HighContrastField(dailyAmountText, { dailyAmountText = it }, "Monto total del día ($)", theme, keyboardType = KeyboardType.Decimal)
                    }
                }

                SaveModalTab.SEMANA -> {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Rango (Lunes a Domingo):", color = theme.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Surface(
                            color = theme.elevatedSurface,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = {
                                    weekStartMillis = Calendar.getInstance().apply { timeInMillis = weekStartMillis; add(Calendar.WEEK_OF_YEAR, -1) }.timeInMillis
                                    weekEndMillis = sundayOfWeekMillis(weekStartMillis)
                                }) {
                                    Icon(Icons.Rounded.ChevronLeft, contentDescription = "Semana anterior", tint = theme.textPrimary)
                                }
                                Text(
                                    text = weekRangeLabel,
                                    color = theme.textPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = {
                                    weekStartMillis = Calendar.getInstance().apply { timeInMillis = weekStartMillis; add(Calendar.WEEK_OF_YEAR, 1) }.timeInMillis
                                    weekEndMillis = sundayOfWeekMillis(weekStartMillis)
                                }) {
                                    Icon(Icons.Rounded.ChevronRight, contentDescription = "Semana siguiente", tint = theme.textPrimary)
                                }
                            }
                        }
                        Text(
                            text = "Días guardados (Lun-Dom): ${summedDaysInWeek.size} • Total días: $${"%.2f".format(Locale.US, autoWeekSum)}",
                            color = theme.secondaryAccent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        HighContrastField(weeklyAmountText, { weeklyAmountText = it }, "Monto total semanal ($)", theme, keyboardType = KeyboardType.Decimal)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when (selectedTab) {
                        SaveModalTab.ORDEN -> {
                            val pVal = parseDecimalAmount(payoutText) ?: 0.0
                            val mVal = parseDecimalAmount(milesText) ?: 0.0
                            val minVal = minutesText.trim().toIntOrNull() ?: 0
                            onSaveOrder(
                                OrderHistoryRecord(
                                    id = System.currentTimeMillis(),
                                    timestampMs = System.currentTimeMillis(),
                                    merchant = merchant.trim().ifBlank { "Orden DoorDash" },
                                    address = customerAddress.trim().ifBlank { "Sin dirección" },
                                    payout = pVal,
                                    miles = mVal,
                                    minutes = minVal,
                                    accepted = true,
                                    reason = "Guardada manualmente en control",
                                    customerName = customerName.trim(),
                                    customerAddress = customerAddress.trim()
                                )
                            )
                        }

                        SaveModalTab.DIARIO -> {
                            val amt = parseDecimalAmount(dailyAmountText) ?: 0.0
                            onSaveDaily(
                                DailyEarningsEntry(
                                    id = System.currentTimeMillis(),
                                    dateMillis = dayRangeStart,
                                    dateLabel = formattedDay,
                                    totalAmount = amt,
                                    ordersCount = acceptedOrdersForDay.size
                                )
                            )
                        }

                        SaveModalTab.SEMANA -> {
                            val amt = parseDecimalAmount(weeklyAmountText) ?: autoWeekSum
                            onSaveWeekly(
                                WeeklyEarningsEntry(
                                    id = System.currentTimeMillis(),
                                    rangeLabel = weekRangeLabel,
                                    startMillis = weekStartMillis,
                                    endMillis = weekEndMillis,
                                    totalAmount = amt,
                                    daysIncluded = summedDaysInWeek.size
                                )
                            )
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
            ) {
                Text("Guardar", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar", color = theme.textSecondary)
            }
        }
    )
}

@Composable
private fun DailyEditorDialog(
    theme: AppThemeStyle,
    entry: DailyEarningsEntry,
    onDismiss: () -> Unit,
    onSave: (DailyEarningsEntry) -> Unit
) {
    var dateLabel by remember(entry.id) { mutableStateOf(entry.dateLabel) }
    var amountText by remember(entry.id) { mutableStateOf("%.2f".format(Locale.US, entry.totalAmount)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = theme.cardSurface,
        title = { Text("Editar Total Diario", color = theme.textPrimary, fontWeight = FontWeight.Black, fontSize = 16.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                HighContrastField(dateLabel, { dateLabel = it }, "Fecha", theme)
                HighContrastField(amountText, { amountText = it }, "Monto total ($)", theme, keyboardType = KeyboardType.Decimal)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = parseDecimalAmount(amountText) ?: entry.totalAmount
                    onSave(entry.copy(dateLabel = dateLabel.trim().ifBlank { entry.dateLabel }, totalAmount = amt))
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
            ) {
                Text("Guardar", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar", color = theme.textSecondary) }
        }
    )
}

@Composable
private fun WeeklyEditorDialog(
    theme: AppThemeStyle,
    entry: WeeklyEarningsEntry,
    onDismiss: () -> Unit,
    onSave: (WeeklyEarningsEntry) -> Unit
) {
    var rangeLabel by remember(entry.id) { mutableStateOf(entry.rangeLabel) }
    var amountText by remember(entry.id) { mutableStateOf("%.2f".format(Locale.US, entry.totalAmount)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = theme.cardSurface,
        title = { Text("Editar Total Semanal", color = theme.textPrimary, fontWeight = FontWeight.Black, fontSize = 16.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                HighContrastField(rangeLabel, { rangeLabel = it }, "Rango de fechas", theme)
                HighContrastField(amountText, { amountText = it }, "Monto total semanal ($)", theme, keyboardType = KeyboardType.Decimal)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = parseDecimalAmount(amountText) ?: entry.totalAmount
                    onSave(entry.copy(rangeLabel = rangeLabel.trim().ifBlank { entry.rangeLabel }, totalAmount = amt))
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
            ) {
                Text("Guardar", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar", color = theme.textSecondary) }
        }
    )
}

@Composable
private fun HistoryOrderEditorDialog(
    theme: AppThemeStyle,
    title: String,
    initial: OrderHistoryRecord,
    onDismiss: () -> Unit,
    onSave: (OrderHistoryRecord) -> Unit
) {
    var merchant by remember(initial.id) { mutableStateOf(initial.merchant) }
    var customerName by remember(initial.id) { mutableStateOf(initial.customerName) }
    var customerAddress by remember(initial.id) {
        mutableStateOf(initial.customerAddress.ifBlank { initial.address })
    }
    var payoutText by remember(initial.id) { mutableStateOf("%.2f".format(Locale.US, initial.payout)) }
    var milesText by remember(initial.id) { mutableStateOf("%.1f".format(Locale.US, initial.miles)) }
    var minutesText by remember(initial.id) { mutableStateOf(initial.minutes.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = theme.cardSurface,
        title = { Text(title, color = theme.textPrimary, fontWeight = FontWeight.Black, fontSize = 16.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                HighContrastField(merchant, { merchant = it }, "Tienda / Restaurante", theme)
                HighContrastField(customerName, { customerName = it }, "Nombre del cliente", theme)
                HighContrastField(customerAddress, { customerAddress = it }, "Dirección del cliente", theme)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    HighContrastField(payoutText, { payoutText = it }, "Pago ($)", theme, Modifier.weight(1f), KeyboardType.Decimal)
                    HighContrastField(milesText, { milesText = it }, "Millas", theme, Modifier.weight(1f), KeyboardType.Decimal)
                    HighContrastField(minutesText, { minutesText = it }, "Min", theme, Modifier.weight(1f), KeyboardType.Number)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val pVal = parseDecimalAmount(payoutText) ?: 0.0
                    val mVal = parseDecimalAmount(milesText) ?: 0.0
                    val minVal = minutesText.trim().toIntOrNull() ?: 0
                    onSave(
                        initial.copy(
                            merchant = merchant.trim().ifBlank { "Orden DoorDash" },
                            customerName = customerName.trim(),
                            customerAddress = customerAddress.trim(),
                            address = customerAddress.trim().ifBlank { initial.address.ifBlank { "Sin dirección" } },
                            payout = pVal,
                            miles = mVal,
                            minutes = minVal
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
            ) {
                Text("Guardar", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar", color = theme.textSecondary)
            }
        }
    )
}

internal fun formatDollarsPerMile(payout: Double, miles: Double): String {
    if (miles <= 0.01 || payout <= 0.0) return "— $/mi"
    return String.format(Locale.US, "$%.2f/mi", payout / miles)
}

internal fun formatMinutesPerMile(minutes: Double, miles: Double): String {
    if (miles <= 0.01 || minutes <= 0.0) return "— min/mi"
    return String.format(Locale.US, "%.1f min/mi", minutes / miles)
}

@Composable
private fun SimulatorHistorySummary(records: List<OrderHistoryRecord>, theme: AppThemeStyle) {
    var expanded by remember { mutableStateOf(false) }
    val nowMs = rememberHistorySummaryNow(records)
    val zone = ZoneId.systemDefault()
    val today = remember(records, nowMs, zone) { CommandCenterSummaryEngine.calculate(records, nowMs, zone) }
    val accepted = remember(records) { records.filter { it.accepted } }
    val rejected = remember(records) { records.filterNot { it.accepted } }
    Card(colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
        modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Historial del simulador · No son ganancias reales", color = theme.textPrimary, fontWeight = FontWeight.Bold)
            Text("Hoy: ${today.acceptedCount} aceptadas · ${String.format(Locale.US, "$%.2f", today.acceptedPayout)} | ${today.rejectedCount} rechazadas", color = theme.textSecondary, fontSize = 12.sp)
            Text("Aceptadas: ${accepted.size} · ${String.format(Locale.US, "$%.2f", accepted.sumOf { it.payout })}", color = theme.textPrimary)
            Text("Rechazadas: ${rejected.size} · ${String.format(Locale.US, "$%.2f", rejected.sumOf { it.payout })}", color = theme.textPrimary)
            TextButton(onClick = { expanded = !expanded }) {
                Text(if (expanded) "Ocultar pruebas" else "Ver pruebas", color = theme.textPrimary)
            }
            if (expanded) records.forEach { record ->
                Text("${if (record.accepted) "Aceptada" else "Rechazada"} · ${record.merchant} · ${String.format(Locale.US, "$%.2f", record.payout)}",
                    color = theme.textPrimary, fontSize = 12.sp)
            }
        }
    }
}
