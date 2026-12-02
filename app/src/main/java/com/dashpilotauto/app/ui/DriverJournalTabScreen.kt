package com.dashpilotauto.app.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class DailyJournalEntry(
    val id: Long,
    val dateStr: String,
    val earnings: Double,
    val miles: Double,
    val hoursWorked: Double,
    val gasPrice: Double,
    val mpg: Double,
    val acceptedOrders: Int,
    val rejectedOrders: Int,
    val mood: String,
    val note: String
)

object DriverJournalManager {
    private const val PREFS_NAME = "dashpilot_driver_journal_v2"
    private const val KEY_ENTRIES = "journal_entries_json"
    private const val KEY_AUTO_SYNC_ORDERS = "auto_sync_orders"
    private const val KEY_DAILY_GOAL = "daily_goal_usd"
    private const val KEY_LAST_DETECTED_NAME = "last_detected_customer_name"

    private val _entries = MutableStateFlow<List<DailyJournalEntry>>(emptyList())
    val entries: StateFlow<List<DailyJournalEntry>> = _entries

    private val _autoSyncOrders = MutableStateFlow(true)
    val autoSyncOrders: StateFlow<Boolean> = _autoSyncOrders

    private val _dailyGoal = MutableStateFlow(180.0)
    val dailyGoal: StateFlow<Double> = _dailyGoal

    private val _detectedCustomerName = MutableStateFlow("")
    val detectedCustomerName: StateFlow<String> = _detectedCustomerName

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _autoSyncOrders.value = prefs.getBoolean(KEY_AUTO_SYNC_ORDERS, true)
        _dailyGoal.value = prefs.getFloat(KEY_DAILY_GOAL, 180f).toDouble()
        _detectedCustomerName.value = prefs.getString(KEY_LAST_DETECTED_NAME, "") ?: ""
        _entries.value = loadEntries(prefs.getString(KEY_ENTRIES, "[]") ?: "[]")
    }

    fun updateDetectedCustomerName(context: Context, rawText: String) {
        val cleaned = extractCustomerName(rawText)
        if (cleaned.isNotBlank()) {
            _detectedCustomerName.value = cleaned
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putString(KEY_LAST_DETECTED_NAME, cleaned).apply()
        }
    }

    fun extractCustomerName(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return ""
        val patterns = listOf(
            Regex("""(?i)(?:cliente|customer|para|drop\s*off|entregar\s+a|recoger\s+de)[:\s-]+([A-ZÁÉÍÓÚÑ][a-záéíóúñ]+(?:\s+[A-ZÁÉÍÓÚÑ][a-záéíóúñ]+)?)"""),
            Regex("""(?i)\b([A-Z][a-z]{2,15})\s+(?:dejó|pidió|espera|orden|order)\b""")
        )
        for (rx in patterns) {
            val m = rx.find(trimmed)
            if (m != null && m.groupValues.size > 1) {
                return m.groupValues[1].trim()
            }
        }
        val words = trimmed.split(Regex("""[^A-Za-zÁÉÍÓÚáéíóúÑñ]+""")).filter { it.length >= 2 }
        return if (words.size in 1..2) words.joinToString(" ") else ""
    }

    fun setAutoSyncOrders(context: Context, enabled: Boolean) {
        _autoSyncOrders.value = enabled
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_AUTO_SYNC_ORDERS, enabled).apply()
    }

    fun setDailyGoal(context: Context, goal: Double) {
        val safe = goal.coerceAtLeast(10.0)
        _dailyGoal.value = safe
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putFloat(KEY_DAILY_GOAL, safe.toFloat()).apply()
    }

    fun recordOrderEvent(context: Context, accepted: Boolean, payout: Double = 0.0, miles: Double = 0.0, customerHint: String = "") {
        if (customerHint.isNotBlank()) {
            updateDetectedCustomerName(context, customerHint)
        }
        if (!_autoSyncOrders.value) return
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val current = _entries.value.toMutableList()
        val idx = current.indexOfFirst { it.dateStr == today }
        if (idx >= 0) {
            val item = current[idx]
            current[idx] = item.copy(
                earnings = if (accepted) item.earnings + payout else item.earnings,
                miles = if (accepted) item.miles + miles else item.miles,
                acceptedOrders = if (accepted) item.acceptedOrders + 1 else item.acceptedOrders,
                rejectedOrders = if (!accepted) item.rejectedOrders + 1 else item.rejectedOrders,
                note = if (item.note.isBlank()) "Auto-conectado con órdenes" else item.note
            )
        } else {
            current.add(
                0,
                DailyJournalEntry(
                    id = System.currentTimeMillis(),
                    dateStr = today,
                    earnings = if (accepted) payout else 0.0,
                    miles = if (accepted) miles else 0.0,
                    hoursWorked = 1.0,
                    gasPrice = 2.89,
                    mpg = 32.0,
                    acceptedOrders = if (accepted) 1 else 0,
                    rejectedOrders = if (!accepted) 1 else 0,
                    mood = "Enfocado 🔥",
                    note = "Auto-conectado con órdenes"
                )
            )
        }
        saveEntries(context, current)
    }

    fun saveDayEntry(context: Context, entry: DailyJournalEntry) {
        val current = _entries.value.toMutableList()
        val idx = current.indexOfFirst { it.dateStr == entry.dateStr }
        if (idx >= 0) {
            current[idx] = entry.copy(id = current[idx].id)
        } else {
            current.add(0, entry)
        }
        saveEntries(context, current)
    }

    fun deleteEntry(context: Context, id: Long) {
        val updated = _entries.value.filterNot { it.id == id }
        saveEntries(context, updated)
    }

    private fun saveEntries(context: Context, list: List<DailyJournalEntry>) {
        _entries.value = list
        val arr = JSONArray()
        list.forEach { e ->
            arr.put(JSONObject().apply {
                put("id", e.id)
                put("dateStr", e.dateStr)
                put("earnings", e.earnings)
                put("miles", e.miles)
                put("hoursWorked", e.hoursWorked)
                put("gasPrice", e.gasPrice)
                put("mpg", e.mpg)
                put("acceptedOrders", e.acceptedOrders)
                put("rejectedOrders", e.rejectedOrders)
                put("mood", e.mood)
                put("note", e.note)
            })
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_ENTRIES, arr.toString()).apply()
    }

    private fun loadEntries(raw: String): List<DailyJournalEntry> {
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                DailyJournalEntry(
                    id = o.optLong("id", i.toLong()),
                    dateStr = o.optString("dateStr", ""),
                    earnings = o.optDouble("earnings", 0.0),
                    miles = o.optDouble("miles", 0.0),
                    hoursWorked = o.optDouble("hoursWorked", 1.0),
                    gasPrice = o.optDouble("gasPrice", 2.89),
                    mpg = o.optDouble("mpg", 32.0),
                    acceptedOrders = o.optInt("acceptedOrders", 0),
                    rejectedOrders = o.optInt("rejectedOrders", 0),
                    mood = o.optString("mood", "Enfocado 🔥"),
                    note = o.optString("note", "")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}

@Composable
fun DriverJournalTabScreen() {
    val context = LocalContext.current
    LaunchedEffect(Unit) { DriverJournalManager.init(context) }

    val entries by DriverJournalManager.entries.collectAsState()
    val autoSync by DriverJournalManager.autoSyncOrders.collectAsState()
    val dailyGoal by DriverJournalManager.dailyGoal.collectAsState()
    val detectedName by DriverJournalManager.detectedCustomerName.collectAsState()

    val dark = isSystemInDarkTheme()
    val titleColor = if (dark) Color.White else Color(0xE61C1C1E)
    val subColor = if (dark) Color(0xFFB0BEC5) else Color(0xFF4B5563)
    val cardBg = if (dark) Color(0xFF1C1C1E) else Color.White

    val moods = listOf(
        "Enfocado 🔥" to "Mantén el filtro de $/mi estricto y evita esperas largas en cocina.",
        "Tranquilo 😎" to "Buen ritmo. Revisa portones y notas de entrega para ahorrar tiempo.",
        "Cansado 🪫" to "Activa pausa de descanso o cierre al cumplir tu meta diaria.",
        "Frustrado por tráfico 😤" to "Prioriza rutas cortas; evita cuellos de botella en hora pico.",
        "A tope de ganancias 💸" to "Excelente racha: registra qué zona o comercio rindió mejor."
    )

    val todayStr = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    val todaySaved = entries.firstOrNull { it.dateStr == todayStr }

    var earningsText by remember(todaySaved) {
        mutableStateOf(if ((todaySaved?.earnings ?: 0.0) > 0.0) String.format(Locale.US, "%.2f", todaySaved!!.earnings) else "")
    }
    var milesText by remember(todaySaved) {
        mutableStateOf(if ((todaySaved?.miles ?: 0.0) > 0.0) String.format(Locale.US, "%.1f", todaySaved!!.miles) else "")
    }
    var hoursText by remember(todaySaved) {
        mutableStateOf(String.format(Locale.US, "%.1f", todaySaved?.hoursWorked ?: 4.0))
    }
    var gasText by remember(todaySaved) {
        mutableStateOf(String.format(Locale.US, "%.2f", todaySaved?.gasPrice ?: 2.89))
    }
    var mpgText by remember(todaySaved) {
        mutableStateOf(String.format(Locale.US, "%.0f", todaySaved?.mpg ?: 32.0))
    }
    var acceptedCount by remember(todaySaved) { mutableIntStateOf(todaySaved?.acceptedOrders ?: 0) }
    var rejectedCount by remember(todaySaved) { mutableIntStateOf(todaySaved?.rejectedOrders ?: 0) }
    var selectedMood by remember(todaySaved) { mutableStateOf(todaySaved?.mood ?: moods.first().first) }
    var noteText by remember(todaySaved) { mutableStateOf(todaySaved?.note ?: "") }
    var goalText by remember(dailyGoal) { mutableStateOf(String.format(Locale.US, "%.0f", dailyGoal)) }
    var savedBanner by remember { mutableStateOf<String?>(null) }

    val earnVal = earningsText.toDoubleOrNull() ?: 0.0
    val milesVal = milesText.toDoubleOrNull() ?: 0.0
    val hoursVal = (hoursText.toDoubleOrNull() ?: 1.0).coerceAtLeast(0.1)
    val gasVal = gasText.toDoubleOrNull() ?: 2.89
    val mpgVal = (mpgText.toDoubleOrNull() ?: 32.0).coerceAtLeast(1.0)

    val fuelCost = (milesVal / mpgVal) * gasVal
    val irsDeduction = milesVal * 0.70
    val netProfit = earnVal - fuelCost
    val perMile = if (milesVal > 0.0) earnVal / milesVal else 0.0
    val perHour = earnVal / hoursVal
    val totalOffers = acceptedCount + rejectedCount
    val acceptRate = if (totalOffers > 0) (acceptedCount * 100.0) / totalOffers else 0.0
    val goalProgress = ((earnVal / dailyGoal.coerceAtLeast(1.0)) * 100.0).coerceIn(0.0, 100.0)
    val moodAdvice = moods.firstOrNull { it.first == selectedMood }?.second ?: ""

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Diario del Driver • Historial y Ánimo",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = titleColor
        )
        Text(
            text = "Fecha: $todayStr • Aceptadas: $acceptedCount | Rechazadas: $rejectedCount (AR ${String.format(Locale.US, "%.0f", acceptRate)}%)",
            fontSize = 13.sp,
            color = subColor
        )
        if (detectedName.isNotBlank()) {
            Text(
                text = "Cliente detectado automáticamente: $detectedName",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF0A84FF)
            )
        }

        // Interruptor iOS 27 para sumar órdenes aceptadas/rechazadas automáticamente
        Card(
            colors = CardDefaults.cardColors(containerColor = cardBg),
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(
                        text = "Auto-sumar Órdenes Aceptadas / Rechazadas",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = titleColor
                    )
                    Text(
                        text = "Conecta cada orden aceptada o rechazada con el historial diario.",
                        fontSize = 12.sp,
                        color = subColor
                    )
                }
                Ios27Switch(
                    checked = autoSync,
                    onCheckedChange = { DriverJournalManager.setAutoSyncOrders(context, it) }
                )
            }
        }

        // Asistente de ánimo emocional
        Card(
            colors = CardDefaults.cardColors(containerColor = cardBg),
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Asistente de Ánimo Emocional",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = titleColor
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    moods.take(3).forEach { (moodLabel, _) ->
                        val active = selectedMood == moodLabel
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(
                                    if (active) Color(0xFF0A84FF) else Color.Gray.copy(alpha = 0.14f),
                                    RoundedCornerShape(999.dp)
                                )
                                .clickable { selectedMood = moodLabel }
                                .padding(vertical = 8.dp, horizontal = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = moodLabel,
                                color = if (active) Color.White else titleColor,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    moods.drop(3).forEach { (moodLabel, _) ->
                        val active = selectedMood == moodLabel
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(
                                    if (active) Color(0xFF0A84FF) else Color.Gray.copy(alpha = 0.14f),
                                    RoundedCornerShape(999.dp)
                                )
                                .clickable { selectedMood = moodLabel }
                                .padding(vertical = 8.dp, horizontal = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = moodLabel,
                                color = if (active) Color.White else titleColor,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                Text(
                    text = "Coach: $moodAdvice",
                    fontSize = 12.sp,
                    color = Color(0xFF34C759),
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // Métricas e instrumentos del turno
        Card(
            colors = CardDefaults.cardColors(containerColor = cardBg),
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Instrumentos de Jornada, Gasolina e IRS",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = titleColor
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = earningsText,
                        onValueChange = { earningsText = it },
                        label = { Text("Ganado ($)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = milesText,
                        onValueChange = { milesText = it },
                        label = { Text("Millas") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = hoursText,
                        onValueChange = { hoursText = it },
                        label = { Text("Horas") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = gasText,
                        onValueChange = { gasText = it },
                        label = { Text("Galón ($)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = mpgText,
                        onValueChange = { mpgText = it },
                        label = { Text("MPG") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = goalText,
                        onValueChange = {
                            goalText = it
                            it.toDoubleOrNull()?.let { g -> DriverJournalManager.setDailyGoal(context, g) }
                        },
                        label = { Text("Meta ($)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            acceptedCount += 1
                            val nextEarn = earnVal + 8.5
                            val nextMiles = milesVal + 3.2
                            earningsText = String.format(Locale.US, "%.2f", nextEarn)
                            milesText = String.format(Locale.US, "%.1f", nextMiles)
                            DriverJournalManager.recordOrderEvent(context, accepted = true, payout = 8.5, miles = 3.2)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF34C759)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("+1 Auto-Aceptada", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    Button(
                        onClick = {
                            rejectedCount += 1
                            DriverJournalManager.recordOrderEvent(context, accepted = false)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF453A)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("+1 Rechazada", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }

                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Bitácora de turno (zonas, propinas, tiempos de espera)") },
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = String.format(
                        Locale.US,
                        "$/mi: $%.2f • $/h: $%.2f • Gas: -$%.2f • Neto: $%.2f • IRS: $%.2f",
                        perMile, perHour, fuelCost, netProfit, irsDeduction
                    ),
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = Color(0xFF34C759)
                )

                Text(
                    text = String.format(Locale.US, "Meta diaria ($%.0f): %.0f%%", dailyGoal, goalProgress),
                    fontSize = 12.sp,
                    color = subColor
                )
                LinearProgressIndicator(
                    progress = { (goalProgress / 100.0).toFloat() },
                    modifier = Modifier.fillMaxWidth().height(8.dp),
                    color = Color(0xFF0A84FF)
                )

                Button(
                    onClick = {
                        DriverJournalManager.saveDayEntry(
                            context,
                            DailyJournalEntry(
                                id = System.currentTimeMillis(),
                                dateStr = todayStr,
                                earnings = earnVal,
                                miles = milesVal,
                                hoursWorked = hoursVal,
                                gasPrice = gasVal,
                                mpg = mpgVal,
                                acceptedOrders = acceptedCount,
                                rejectedOrders = rejectedCount,
                                mood = selectedMood,
                                note = noteText.trim()
                            )
                        )
                        savedBanner = "Guardado en historial por día ($todayStr)"
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0A84FF)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Guardar Día en Historial", color = Color.White, fontWeight = FontWeight.Bold)
                }

                savedBanner?.let {
                    Text(text = it, color = Color(0xFF34C759), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Historial por día
        Text(
            text = "Historial por Día (${entries.size})",
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            color = titleColor
        )

        if (entries.isEmpty()) {
            Text(
                text = "Aún no hay jornadas guardadas. Usa +1 Auto-Aceptada o guarda tu día.",
                fontSize = 13.sp,
                color = subColor
            )
        } else {
            entries.forEach { day ->
                val dayGas = (day.miles / day.mpg.coerceAtLeast(1.0)) * day.gasPrice
                val dayNet = day.earnings - dayGas
                Card(
                    colors = CardDefaults.cardColors(containerColor = cardBg),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, Color.Gray.copy(alpha = 0.2f), RoundedCornerShape(999.dp))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${day.dateStr} • ${day.mood}",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = titleColor
                            )
                            Text(
                                text = "Borrar",
                                color = Color(0xFFFF453A),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.clickable { DriverJournalManager.deleteEntry(context, day.id) }
                            )
                        }
                        Text(
                            text = String.format(
                                Locale.US,
                                "Ganado: $%.2f • Neto: $%.2f • %.1f mi • Acept: %d / Rech: %d",
                                day.earnings, dayNet, day.miles, day.acceptedOrders, day.rejectedOrders
                            ),
                            fontSize = 12.sp,
                            color = Color(0xFF34C759),
                            fontWeight = FontWeight.SemiBold
                        )
                        if (day.note.isNotBlank()) {
                            Text(text = day.note, fontSize = 12.sp, color = subColor)
                        }
                    }
                }
            }
        }

        // Espacio inferior generoso para que la barra del sistema nunca tape elementos
        Spacer(modifier = Modifier.height(104.dp).navigationBarsPadding())
    }
}
