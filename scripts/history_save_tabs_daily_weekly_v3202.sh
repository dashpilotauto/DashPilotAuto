#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/4] Actualizando versión a v3.20.2..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}3202", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.20.2{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/4] Creando modelos y persistencia para Totales Diarios y Semanales en AppPrefs.kt..."
python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt")
txt = p.read_text(encoding="utf-8")

summary_models = """
data class DailyEarningsEntry(
    val id: Long,
    val dateMillis: Long,
    val dateLabel: String,
    val totalAmount: Double,
    val ordersCount: Int = 0
)

data class WeeklyEarningsEntry(
    val id: Long,
    val rangeLabel: String,
    val startMillis: Long,
    val endMillis: Long,
    val totalAmount: Double,
    val daysIncluded: Int = 0
)
"""

if "data class DailyEarningsEntry" not in txt:
    txt = txt.replace("object AppPrefs {", summary_models + "\nobject AppPrefs {")

if "_dailyEarningsFlow" not in txt:
    txt = txt.replace(
        "private val _historyRecords = MutableStateFlow<List<OrderHistoryRecord>>(emptyList())\n    val historyRecords: StateFlow<List<OrderHistoryRecord>> = _historyRecords.asStateFlow()",
        """private val _historyRecords = MutableStateFlow<List<OrderHistoryRecord>>(emptyList())
    val historyRecords: StateFlow<List<OrderHistoryRecord>> = _historyRecords.asStateFlow()

    private val _dailyEarningsFlow = MutableStateFlow<List<DailyEarningsEntry>>(emptyList())
    val dailyEarningsFlow: StateFlow<List<DailyEarningsEntry>> = _dailyEarningsFlow.asStateFlow()

    private val _weeklyEarningsFlow = MutableStateFlow<List<WeeklyEarningsEntry>>(emptyList())
    val weeklyEarningsFlow: StateFlow<List<WeeklyEarningsEntry>> = _weeklyEarningsFlow.asStateFlow()"""
    )

crud_daily_weekly = """
    private fun loadDailyWeeklyFromPrefs(context: Context) {
        try {
            val dRaw = prefs(context).getString("daily_earnings_json_v3202", "[]") ?: "[]"
            val dArr = org.json.JSONArray(dRaw)
            val dList = ArrayList<DailyEarningsEntry>(dArr.length())
            for (i in 0 until dArr.length()) {
                val o = dArr.getJSONObject(i)
                dList.add(
                    DailyEarningsEntry(
                        id = o.optLong("id", System.currentTimeMillis() + i),
                        dateMillis = o.optLong("dateMillis", System.currentTimeMillis()),
                        dateLabel = o.optString("dateLabel", ""),
                        totalAmount = o.optDouble("totalAmount", 0.0),
                        ordersCount = o.optInt("ordersCount", 0)
                    )
                )
            }
            _dailyEarningsFlow.value = dList
        } catch (_: Exception) {}

        try {
            val wRaw = prefs(context).getString("weekly_earnings_json_v3202", "[]") ?: "[]"
            val wArr = org.json.JSONArray(wRaw)
            val wList = ArrayList<WeeklyEarningsEntry>(wArr.length())
            for (i in 0 until wArr.length()) {
                val o = wArr.getJSONObject(i)
                wList.add(
                    WeeklyEarningsEntry(
                        id = o.optLong("id", System.currentTimeMillis() + i),
                        rangeLabel = o.optString("rangeLabel", ""),
                        startMillis = o.optLong("startMillis", System.currentTimeMillis()),
                        endMillis = o.optLong("endMillis", System.currentTimeMillis()),
                        totalAmount = o.optDouble("totalAmount", 0.0),
                        daysIncluded = o.optInt("daysIncluded", 0)
                    )
                )
            }
            _weeklyEarningsFlow.value = wList
        } catch (_: Exception) {}
    }

    private fun saveDailyList(context: Context, list: List<DailyEarningsEntry>) {
        _dailyEarningsFlow.value = list
        try {
            val arr = org.json.JSONArray()
            list.forEach { e ->
                val o = org.json.JSONObject()
                o.put("id", e.id)
                o.put("dateMillis", e.dateMillis)
                o.put("dateLabel", e.dateLabel)
                o.put("totalAmount", e.totalAmount)
                o.put("ordersCount", e.ordersCount)
                arr.put(o)
            }
            prefs(context).edit().putString("daily_earnings_json_v3202", arr.toString()).apply()
        } catch (_: Exception) {}
    }

    private fun saveWeeklyList(context: Context, list: List<WeeklyEarningsEntry>) {
        _weeklyEarningsFlow.value = list
        try {
            val arr = org.json.JSONArray()
            list.forEach { e ->
                val o = org.json.JSONObject()
                o.put("id", e.id)
                o.put("rangeLabel", e.rangeLabel)
                o.put("startMillis", e.startMillis)
                o.put("endMillis", e.endMillis)
                o.put("totalAmount", e.totalAmount)
                o.put("daysIncluded", e.daysIncluded)
                arr.put(o)
            }
            prefs(context).edit().putString("weekly_earnings_json_v3202", arr.toString()).apply()
        } catch (_: Exception) {}
    }

    fun addDailyEarnings(context: Context, entry: DailyEarningsEntry) {
        if (_dailyEarningsFlow.value.isEmpty()) loadDailyWeeklyFromPrefs(context)
        val next = listOf(entry) + _dailyEarningsFlow.value.filterNot { it.id == entry.id }
        saveDailyList(context, next)
    }

    fun updateDailyEarnings(context: Context, updated: DailyEarningsEntry) {
        val next = _dailyEarningsFlow.value.map { if (it.id == updated.id) updated else it }
        saveDailyList(context, next)
    }

    fun deleteDailyEarnings(context: Context, id: Long) {
        val next = _dailyEarningsFlow.value.filterNot { it.id == id }
        saveDailyList(context, next)
    }

    fun addWeeklyEarnings(context: Context, entry: WeeklyEarningsEntry) {
        if (_weeklyEarningsFlow.value.isEmpty()) loadDailyWeeklyFromPrefs(context)
        val next = listOf(entry) + _weeklyEarningsFlow.value.filterNot { it.id == entry.id }
        saveWeeklyList(context, next)
    }

    fun updateWeeklyEarnings(context: Context, updated: WeeklyEarningsEntry) {
        val next = _weeklyEarningsFlow.value.map { if (it.id == updated.id) updated else it }
        saveWeeklyList(context, next)
    }

    fun deleteWeeklyEarnings(context: Context, id: Long) {
        val next = _weeklyEarningsFlow.value.filterNot { it.id == id }
        saveWeeklyList(context, next)
    }
"""

if "addDailyEarnings" not in txt:
    txt = txt.replace(
        "    fun updateHistoryRecord(context: Context, updated: OrderHistoryRecord)",
        crud_daily_weekly + "\n    fun updateHistoryRecord(context: Context, updated: OrderHistoryRecord)"
    )

if "loadDailyWeeklyFromPrefs(context)" not in txt:
    txt = txt.replace(
        "    fun init(context: Context) {",
        "    fun init(context: Context) {\n        loadDailyWeeklyFromPrefs(context)"
    )

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[3/4] Actualizando HistoryTabSection.kt con botón Guardar (Orden / Diario / Semana) y tarjetas editables/eliminables..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/HistoryTabSection.kt
package com.dashpilotauto.app.ui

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.data.AppThemeStyle
import com.dashpilotauto.app.data.DailyEarningsEntry
import com.dashpilotauto.app.data.OrderHistoryRecord
import com.dashpilotauto.app.data.WeeklyEarningsEntry
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class HistoryTabFilterMode(val label: String) {
    ACEPTADAS("Aceptadas"),
    TODAS("Todas"),
    RECHAZADAS("Rechazadas")
}

private enum class SaveModalTab(val title: String) {
    ORDEN("Orden"),
    DIARIO("Diario"),
    SEMANA("Semana")
}

private fun formatSpanishFullDate(dateMillis: Long): String {
    val cal = Calendar.getInstance().apply { timeInMillis = dateMillis }
    val days = listOf("domingo", "lunes", "martes", "miércoles", "jueves", "viernes", "sábado")
    val months = listOf(
        "enero", "febrero", "marzo", "abril", "mayo", "junio",
        "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre"
    )
    val dName = days.getOrElse(cal.get(Calendar.DAY_OF_WEEK) - 1) { "día" }
    val dayNum = "%02d".format(cal.get(Calendar.DAY_OF_MONTH))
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
    val d1 = "%02d".format(c1.get(Calendar.DAY_OF_MONTH))
    val m1 = months.getOrElse(c1.get(Calendar.MONTH)) { "" }
    val d2 = "%02d".format(c2.get(Calendar.DAY_OF_MONTH))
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

private fun startOfTodayMs(): Long {
    val cal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return cal.timeInMillis
}

@Composable
fun HistoryTabSection(theme: AppThemeStyle) {
    val context = LocalContext.current
    val historyList by AppPrefs.historyRecords.collectAsState()
    val dailyList by AppPrefs.dailyEarningsFlow.collectAsState()
    val weeklyList by AppPrefs.weeklyEarningsFlow.collectAsState()

    var filterMode by remember { mutableStateOf(HistoryTabFilterMode.ACEPTADAS) }
    var editingRecord by remember { mutableStateOf<OrderHistoryRecord?>(null) }
    var editingDaily by remember { mutableStateOf<DailyEarningsEntry?>(null) }
    var editingWeekly by remember { mutableStateOf<WeeklyEarningsEntry?>(null) }

    var showSaveModal by remember { mutableStateOf(false) }
    var initialSaveTab by remember { mutableStateOf(SaveModalTab.ORDEN) }

    val dayStart = remember { startOfTodayMs() }
    val weekStart = remember { mondayOfWeekMillis(System.currentTimeMillis()) }

    val acceptedOrders = remember(historyList) { historyList.filter { it.accepted } }
    val dayAcceptedSum = remember(acceptedOrders, dayStart) {
        acceptedOrders.filter { it.timestampMs >= dayStart }.sumOf { it.payout }
    }
    val dayAcceptedCount = remember(acceptedOrders, dayStart) {
        acceptedOrders.count { it.timestampMs >= dayStart }
    }
    val weekAcceptedSum = remember(acceptedOrders, weekStart) {
        acceptedOrders.filter { it.timestampMs >= weekStart }.sumOf { it.payout }
    }
    val weekAcceptedCount = remember(acceptedOrders, weekStart) {
        acceptedOrders.count { it.timestampMs >= weekStart }
    }
    val totalAcceptedEarnings = remember(acceptedOrders) {
        acceptedOrders.sumOf { it.payout }
    }

    val visibleRecords = remember(historyList, filterMode) {
        when (filterMode) {
            HistoryTabFilterMode.ACEPTADAS -> historyList.filter { it.accepted }
            HistoryTabFilterMode.TODAS -> historyList
            HistoryTabFilterMode.RECHAZADAS -> historyList.filter { !it.accepted }
        }
    }

    val formatter = remember { SimpleDateFormat("EEE HH:mm", Locale.getDefault()) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Panel de control de ganancias + botón Guardar con 3 pestañas (Orden / Diario / Semana)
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
                        text = "Control de Ganancias (Aceptadas)",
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
                            Text("$${"%.2f".format(dayAcceptedSum)}", color = Color(0xFF4ADE80), fontSize = 16.sp, fontWeight = FontWeight.Black)
                        }
                    }
                    Card(
                        colors = CardDefaults.cardColors(containerColor = theme.elevatedSurface),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text("SEMANA LUN-DOM ($weekAcceptedCount)", color = theme.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text("$${"%.2f".format(weekAcceptedSum)}", color = theme.secondaryAccent, fontSize = 16.sp, fontWeight = FontWeight.Black)
                        }
                    }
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
                        Text("$${"%.2f".format(totalAcceptedEarnings)}", color = Color(0xFF22C55E), fontSize = 15.sp, fontWeight = FontWeight.Black)
                    }
                }
            }
        }

        // Tarjetas de Totales Semanales guardados (editables y eliminables)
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
                            Text("$${"%.2f".format(wEntry.totalAmount)}", color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 15.sp)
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

        // Tarjetas de Totales Diarios guardados (editables y eliminables)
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
                            Text("$${"%.2f".format(dEntry.totalAmount)}", color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 15.sp)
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

        // Selector de vista de órdenes
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HistoryTabFilterMode.entries.forEach { mode ->
                val selected = filterMode == mode
                Button(
                    onClick = { filterMode = mode },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (selected) theme.primaryAccent else theme.elevatedSurface
                    )
                ) {
                    Text(mode.label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = theme.textPrimary)
                }
            }
            if (historyList.isNotEmpty()) {
                IconButton(onClick = { AppPrefs.clearHistory(context) }) {
                    Icon(Icons.Rounded.DeleteSweep, contentDescription = "Borrar todo", tint = Color(0xFFF87171))
                }
            }
        }

        if (visibleRecords.isEmpty()) {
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
                            Text("$${"%.2f".format(record.payout)}", color = accent, fontWeight = FontWeight.Black, fontSize = 14.sp)
                            Text("${"%.1f".format(record.miles)} mi", color = theme.secondaryAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
    }

    if (showSaveModal) {
        SaveThreeTabsDialog(
            theme = theme,
            initialTab = initialSaveTab,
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
    dailyEntries: List<DailyEarningsEntry>,
    onDismiss: () -> Unit,
    onSaveOrder: (OrderHistoryRecord) -> Unit,
    onSaveDaily: (DailyEarningsEntry) -> Unit,
    onSaveWeekly: (WeeklyEarningsEntry) -> Unit
) {
    var selectedTab by remember { mutableStateOf(initialTab) }

    // Estado pestaña ORDEN
    var merchant by remember { mutableStateOf("") }
    var customerName by remember { mutableStateOf("") }
    var customerAddress by remember { mutableStateOf("") }
    var payoutText by remember { mutableStateOf("0.00") }
    var milesText by remember { mutableStateOf("0.0") }
    var minutesText by remember { mutableStateOf("0") }

    // Estado pestaña DIARIO
    var selectedDayMillis by remember { mutableStateOf(startOfTodayMs()) }
    var dailyAmountText by remember { mutableStateOf("0.00") }
    val formattedDay = remember(selectedDayMillis) { formatSpanishFullDate(selectedDayMillis) }

    // Estado pestaña SEMANA (Lunes a Domingo)
    val defaultMonday = remember { mondayOfWeekMillis(System.currentTimeMillis()) }
    val defaultSunday = remember(defaultMonday) { sundayOfWeekMillis(defaultMonday) }
    var weekStartMillis by remember { mutableStateOf(defaultMonday) }
    var weekEndMillis by remember { mutableStateOf(defaultSunday) }

    val summedDaysInWeek = remember(dailyEntries, weekStartMillis, weekEndMillis) {
        dailyEntries.filter { it.dateMillis in weekStartMillis..weekEndMillis }
    }
    val autoWeekSum = remember(summedDaysInWeek) {
        summedDaysInWeek.sumOf { it.totalAmount }
    }
    var weeklyAmountText by remember(autoWeekSum) {
        mutableStateOf("%.2f".format(autoWeekSum))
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
                        OutlinedTextField(
                            value = merchant,
                            onValueChange = { merchant = it },
                            label = { Text("Tienda / Restaurante", fontSize = 11.sp) },
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = customerName,
                            onValueChange = { customerName = it },
                            label = { Text("Nombre del cliente", fontSize = 11.sp) },
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = customerAddress,
                            onValueChange = { customerAddress = it },
                            label = { Text("Dirección del cliente", fontSize = 11.sp) },
                            singleLine = true
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = payoutText,
                                onValueChange = { payoutText = it },
                                label = { Text("Pago ($)", fontSize = 11.sp) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = milesText,
                                onValueChange = { milesText = it },
                                label = { Text("Millas", fontSize = 11.sp) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = minutesText,
                                onValueChange = { minutesText = it },
                                label = { Text("Min", fontSize = 11.sp) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f)
                            )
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
                        OutlinedTextField(
                            value = dailyAmountText,
                            onValueChange = { dailyAmountText = it },
                            label = { Text("Monto total del día ($)", fontSize = 11.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                        )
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
                                    weekStartMillis -= 7L * 86_400_000L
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
                                    weekStartMillis += 7L * 86_400_000L
                                    weekEndMillis = sundayOfWeekMillis(weekStartMillis)
                                }) {
                                    Icon(Icons.Rounded.ChevronRight, contentDescription = "Semana siguiente", tint = theme.textPrimary)
                                }
                            }
                        }
                        Text(
                            text = "Días guardados en rango: ${summedDaysInWeek.size} • Suma automática: $${"%.2f".format(autoWeekSum)}",
                            color = theme.secondaryAccent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        OutlinedTextField(
                            value = weeklyAmountText,
                            onValueChange = { weeklyAmountText = it },
                            label = { Text("Monto total semanal ($)", fontSize = 11.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when (selectedTab) {
                        SaveModalTab.ORDEN -> {
                            val pVal = payoutText.replace(",", ".").toDoubleOrNull() ?: 0.0
                            val mVal = milesText.replace(",", ".").toDoubleOrNull() ?: 0.0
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
                            val amt = dailyAmountText.replace(",", ".").toDoubleOrNull() ?: 0.0
                            onSaveDaily(
                                DailyEarningsEntry(
                                    id = System.currentTimeMillis(),
                                    dateMillis = selectedDayMillis,
                                    dateLabel = formattedDay,
                                    totalAmount = amt,
                                    ordersCount = 0
                                )
                            )
                        }

                        SaveModalTab.SEMANA -> {
                            val amt = weeklyAmountText.replace(",", ".").toDoubleOrNull() ?: autoWeekSum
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
    var amountText by remember(entry.id) { mutableStateOf("%.2f".format(entry.totalAmount)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = theme.cardSurface,
        title = { Text("Editar Total Diario", color = theme.textPrimary, fontWeight = FontWeight.Black, fontSize = 16.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = dateLabel,
                    onValueChange = { dateLabel = it },
                    label = { Text("Fecha", fontSize = 11.sp) },
                    singleLine = true
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Monto total ($)", fontSize = 11.sp) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountText.replace(",", ".").toDoubleOrNull() ?: entry.totalAmount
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
    var amountText by remember(entry.id) { mutableStateOf("%.2f".format(entry.totalAmount)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = theme.cardSurface,
        title = { Text("Editar Total Semanal", color = theme.textPrimary, fontWeight = FontWeight.Black, fontSize = 16.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = rangeLabel,
                    onValueChange = { rangeLabel = it },
                    label = { Text("Rango de fechas", fontSize = 11.sp) },
                    singleLine = true
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Monto total semanal ($)", fontSize = 11.sp) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountText.replace(",", ".").toDoubleOrNull() ?: entry.totalAmount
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
    var payoutText by remember(initial.id) { mutableStateOf("%.2f".format(initial.payout)) }
    var milesText by remember(initial.id) { mutableStateOf("%.1f".format(initial.miles)) }
    var minutesText by remember(initial.id) { mutableStateOf(initial.minutes.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = theme.cardSurface,
        title = { Text(title, color = theme.textPrimary, fontWeight = FontWeight.Black, fontSize = 16.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = merchant,
                    onValueChange = { merchant = it },
                    label = { Text("Tienda / Restaurante", fontSize = 11.sp) },
                    singleLine = true
                )
                OutlinedTextField(
                    value = customerName,
                    onValueChange = { customerName = it },
                    label = { Text("Nombre del cliente", fontSize = 11.sp) },
                    singleLine = true
                )
                OutlinedTextField(
                    value = customerAddress,
                    onValueChange = { customerAddress = it },
                    label = { Text("Dirección del cliente", fontSize = 11.sp) },
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = payoutText,
                        onValueChange = { payoutText = it },
                        label = { Text("Pago ($)", fontSize = 11.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = milesText,
                        onValueChange = { milesText = it },
                        label = { Text("Millas", fontSize = 11.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = minutesText,
                        onValueChange = { minutesText = it },
                        label = { Text("Min", fontSize = 11.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val pVal = payoutText.replace(",", ".").toDoubleOrNull() ?: 0.0
                    val mVal = milesText.replace(",", ".").toDoubleOrNull() ?: 0.0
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
KTEOF

log_green "[4/4] Actualizando versión en DashPilotScreen.kt a v3.20.2 y compilando..."
python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if p.exists():
    txt = p.read_text(encoding="utf-8")
    txt = txt.replace("DashPilotAuto • v3.20.1", "DashPilotAuto • v3.20.2")
    p.write_text(txt, encoding="utf-8")
PYEOF

./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ -x "$HOME/Library/Android/sdk/platform-tools/adb" ]; then
  "$HOME/Library/Android/sdk/platform-tools/adb" -d install -r -d "$APK_PATH" || log_green "Usa el botón RUN en Android Studio."
elif command -v adb >/dev/null 2>&1; then
  adb -d install -r -d "$APK_PATH" || log_green "Usa el botón RUN en Android Studio."
else
  log_green "APK compilado. Usa el botón RUN en Android Studio para instalar."
fi

git add -A
git commit -m "V3.20.2: Add 3-tab Save modal (Orden, Diario, Semana) with editable/deletable daily and weekly earnings cards" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.20.2 COMPILADO"
log_green "=========================================================="
