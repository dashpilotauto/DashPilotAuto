set -euo pipefail

export PATH="$HOME/.local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

GREEN="\033[1;32m"
CYAN="\033[1;36m"
RED="\033[1;31m"
RESET="\033[0m"

draw_bar() {
  local pct="$1"
  local label="$2"
  local width=28
  [ "$pct" -gt 100 ] && pct=100
  local filled=$(( pct * width / 100 ))
  local empty=$(( width - filled ))
  local done_str=""
  local todo_str=""
  for ((i=0; i<filled; i++)); do done_str="${done_str}#"; done
  for ((i=0; i<empty; i++)); do todo_str="${todo_str}-"; done
  printf "\r${GREEN}[%s${RESET}\033[0;90m%s${RESET}${GREEN}] %3d%%${RESET} %s" "$done_str" "$todo_str" "$pct" "$label"
}

echo -e "${CYAN}1/5 Creando componente iOS 27.2 (Menú desplegable + Interruptores)...${RESET}"
mkdir -p app/src/main/java/com/dashpilotauto/app/ui
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/Ios27MenuComponents.kt
package com.dashpilotauto.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun Ios27Switch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    activeColor: Color = Color(0xFF34C759)
) {
    val trackColor by animateColorAsState(
        targetValue = if (checked) activeColor else Color(0xFF787880).copy(alpha = 0.36f),
        label = "ios27Track"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 2.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "ios27Thumb"
    )

    Box(
        modifier = modifier
            .width(46.dp)
            .height(26.dp)
            .clip(RoundedCornerShape(50))
            .background(trackColor)
            .clickable { onCheckedChange(!checked) }
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset, y = 2.dp)
                .size(22.dp)
                .shadow(2.dp, CircleShape)
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

@Composable
fun Ios27DropdownTabSelector(
    tabs: List<String>,
    selectedIndex: Int,
    onSelectTab: (Int) -> Unit,
    hasUpdateBadge: Boolean = false,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val currentTitle = tabs.getOrElse(selectedIndex) { tabs.firstOrNull() ?: "Inicio" }

    Box(modifier = modifier.fillMaxWidth()) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF161A22).copy(alpha = 0.94f),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(16.dp))
                .clickable { expanded = true }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (hasUpdateBadge) Color(0xFF00E676) else Color(0xFF0A84FF))
                    )
                    Text(
                        text = "iOS 27.2 • $currentTitle",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
                Text(
                    text = if (expanded) "▲" else "▼",
                    color = Color(0xFF8E8E93),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .background(Color(0xFF1C212B))
        ) {
            tabs.forEachIndexed { idx, label ->
                val isSelected = idx == selectedIndex
                val isUpdateTab = label.equals("Actualización", ignoreCase = true)
                DropdownMenuItem(
                    text = {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = label,
                                color = when {
                                    isSelected -> Color(0xFF0A84FF)
                                    isUpdateTab && hasUpdateBadge -> Color(0xFF00E676)
                                    else -> Color.White
                                },
                                fontWeight = if (isSelected || (isUpdateTab && hasUpdateBadge)) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 14.sp
                            )
                            if (isUpdateTab && hasUpdateBadge) {
                                Text(
                                    text = "NUEVA",
                                    color = Color.Black,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier
                                        .background(Color(0xFF00E676), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            } else if (isSelected) {
                                Text("✓", color = Color(0xFF0A84FF), fontWeight = FontWeight.Bold)
                            }
                        }
                    },
                    onClick = {
                        expanded = false
                        onSelectTab(idx)
                    }
                )
            }
        }
    }
}
KTEOF

echo -e "${CYAN}2/5 Creando pestaña individual 'Diario' con historial diario, asistente emocional y órdenes auto...${RESET}"
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/DriverJournalTabScreen.kt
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
    private const val PREFS_NAME = "dashpilot_driver_journal_v1"
    private const val KEY_ENTRIES = "journal_entries_json"
    private const val KEY_AUTO_SYNC_ORDERS = "auto_sync_orders"
    private const val KEY_DAILY_GOAL = "daily_goal_usd"

    private val _entries = MutableStateFlow<List<DailyJournalEntry>>(emptyList())
    val entries: StateFlow<List<DailyJournalEntry>> = _entries

    private val _autoSyncOrders = MutableStateFlow(true)
    val autoSyncOrders: StateFlow<Boolean> = _autoSyncOrders

    private val _dailyGoal = MutableStateFlow(180.0)
    val dailyGoal: StateFlow<Double> = _dailyGoal

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _autoSyncOrders.value = prefs.getBoolean(KEY_AUTO_SYNC_ORDERS, true)
        _dailyGoal.value = prefs.getFloat(KEY_DAILY_GOAL, 180f).toDouble()
        _entries.value = loadEntries(prefs.getString(KEY_ENTRIES, "[]") ?: "[]")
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

    fun recordOrderEvent(context: Context, accepted: Boolean, payout: Double = 0.0, miles: Double = 0.0) {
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
                rejectedOrders = if (!accepted) item.rejectedOrders + 1 else item.rejectedOrders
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
                    note = "Sincronizado automáticamente desde órdenes"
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

    val dark = isSystemInDarkTheme()
    val titleColor = if (dark) Color.White else Color(0xFF111827)
    val subColor = if (dark) Color(0xFFB0BEC5) else Color(0xFF4B5563)
    val cardBg = if (dark) Color(0xFF1A222D) else Color.White

    val moods = listOf(
        "Enfocado 🔥" to "Mantén el filtro de $/mi estricto y evita esperas largas en cocina.",
        "Tranquilo 😎" to "Buen ritmo. Revisa portones y notas de entrega para ahorrar tiempo.",
        "Cansado 🪫" to "Considera una pausa de 15 min, hidratarte o cerrar cuando alcances tu meta.",
        "Frustrado por tráfico 😤" to "Prioriza rutas cortas y locales; no persigas órdenes en zonas saturadas.",
        "A tope de ganancias 💸" to "Excelente racha: capitaliza picos y anota qué zona rindió mejor hoy."
    )

    val todayStr = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    val todaySaved = entries.firstOrNull { it.dateStr == todayStr }

    var earningsText by remember(todaySaved) { mutableStateOf(if ((todaySaved?.earnings ?: 0.0) > 0.0) String.format(Locale.US, "%.2f", todaySaved!!.earnings) else "") }
    var milesText by remember(todaySaved) { mutableStateOf(if ((todaySaved?.miles ?: 0.0) > 0.0) String.format(Locale.US, "%.1f", todaySaved!!.miles) else "") }
    var hoursText by remember(todaySaved) { mutableStateOf(String.format(Locale.US, "%.1f", todaySaved?.hoursWorked ?: 4.0)) }
    var gasText by remember(todaySaved) { mutableStateOf(String.format(Locale.US, "%.2f", todaySaved?.gasPrice ?: 2.89)) }
    var mpgText by remember(todaySaved) { mutableStateOf(String.format(Locale.US, "%.0f", todaySaved?.mpg ?: 32.0)) }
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
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Diario del Driver • Historial y Ánimo",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = titleColor
        )
        Text(
            text = "Fecha activa: $todayStr • Aceptadas: $acceptedCount | Rechazadas: $rejectedCount (AR ${String.format(Locale.US, "%.0f", acceptRate)}%)",
            fontSize = 13.sp,
            color = subColor
        )

        // Interruptor iOS 27.2 para sincronización automática con órdenes aceptadas/rechazadas
        Card(
            colors = CardDefaults.cardColors(containerColor = cardBg),
            shape = RoundedCornerShape(14.dp),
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
                        text = "Auto-combinar Órdenes Aceptadas / Rechazadas",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = titleColor
                    )
                    Text(
                        text = "Suma automáticamente órdenes y ganancias al historial de hoy.",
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
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Asistente de Ánimo Emocional",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = titleColor
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    moods.take(3).forEach { (moodLabel, _) ->
                        val active = selectedMood == moodLabel
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(
                                    if (active) Color(0xFF0A84FF) else Color.Gray.copy(alpha = 0.14f),
                                    RoundedCornerShape(10.dp)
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    moods.drop(3).forEach { (moodLabel, _) ->
                        val active = selectedMood == moodLabel
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(
                                    if (active) Color(0xFF0A84FF) else Color.Gray.copy(alpha = 0.14f),
                                    RoundedCornerShape(10.dp)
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
                    color = Color(0xFF00A859),
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // Registro de turno, meta diaria y métricas del driver
        Card(
            colors = CardDefaults.cardColors(containerColor = cardBg),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Métricas y Registro del Día",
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

                // Botones rápidos para combinar órdenes aceptadas / rechazadas
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            acceptedCount += 1
                            DriverJournalManager.recordOrderEvent(context, accepted = true, payout = 8.5, miles = 3.2)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF34C759)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("+1 Aceptada", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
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
                    label = { Text("Nota de jornada (zonas, propinas, restaurantes rápidos/lentos)") },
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
                    color = Color(0xFF00A859)
                )

                Text(
                    text = String.format(Locale.US, "Progreso meta diaria ($%.0f): %.0f%%", dailyGoal, goalProgress),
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
                        savedBanner = "Guardado en historial del día ($todayStr)"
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
                text = "Aún no hay días guardados. Guarda tu jornada o acepta/rechaza órdenes para iniciar el historial.",
                fontSize = 13.sp,
                color = subColor
            )
        } else {
            entries.forEach { day ->
                val dayGas = (day.miles / day.mpg.coerceAtLeast(1.0)) * day.gasPrice
                val dayNet = day.earnings - dayGas
                Card(
                    colors = CardDefaults.cardColors(containerColor = cardBg),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, Color.Gray.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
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
                            color = Color(0xFF00A859),
                            fontWeight = FontWeight.SemiBold
                        )
                        if (day.note.isNotBlank()) {
                            Text(text = day.note, fontSize = 12.sp, color = subColor)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(84.dp).navigationBarsPadding())
    }
}
KTEOF

echo -e "${CYAN}3/5 Mejorando AppUpdateManager: descarga en tiempo real (%), instalación automática y clic en notificación -> pestaña Actualización...${RESET}"
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/update/AppUpdateManager.kt
package com.dashpilotauto.app.update

import android.Manifest
import android.app.DownloadManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.dashpilotauto.app.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

data class RemoteUpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val downloadUrl: String,
    val releaseNotes: String
)

object AppUpdateManager {
    private const val VERSION_JSON_URL =
        "https://raw.githubusercontent.com/dashpilotauto/DashPilotAuto/main/version.json"
    private const val PREFS_NAME = "dashpilot_update_prefs"
    private const val KEY_SKIPPED_CODE = "skipped_version_code"
    private const val KEY_NOTIFIED_CODE = "notified_version_code"
    private const val CHANNEL_ID = "dashpilot_updates_channel_v2"
    private const val NOTIFICATION_ID = 9040

    private val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitorStarted = false

    private val _availableUpdate = MutableStateFlow<RemoteUpdateInfo?>(null)
    val availableUpdate: StateFlow<RemoteUpdateInfo?> = _availableUpdate

    private val _isChecking = MutableStateFlow(false)
    val isChecking: StateFlow<Boolean> = _isChecking

    private val _isDownloading = MutableStateFlow(false)
    val isDownloading: StateFlow<Boolean> = _isDownloading

    private val _downloadProgress = MutableStateFlow(0f)
    val downloadProgress: StateFlow<Float> = _downloadProgress

    private val _downloadDetail = MutableStateFlow("")
    val downloadDetail: StateFlow<String> = _downloadDetail

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage

    fun startBackgroundMonitor(context: Context) {
        if (monitorStarted) return
        monitorStarted = true
        val appCtx = context.applicationContext
        bgScope.launch {
            while (isActive) {
                checkForUpdates(appCtx, manualTrigger = false)
                delay(15 * 60 * 1000L)
            }
        }
    }

    fun getInstalledVersion(context: Context): Pair<Int, String> {
        return try {
            val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pInfo.longVersionCode.toInt()
            } else {
                @Suppress("DEPRECATION")
                pInfo.versionCode
            }
            Pair(code, pInfo.versionName ?: "0.0.0")
        } catch (_: Exception) {
            Pair(1, "0.0.0")
        }
    }

    suspend fun checkForUpdates(context: Context, manualTrigger: Boolean = false) {
        _isChecking.value = true
        if (manualTrigger) _statusMessage.value = "Comprobando actualizaciones en GitHub..."
        try {
            val info = withContext(Dispatchers.IO) {
                val url = URL("$VERSION_JSON_URL?t=${System.currentTimeMillis()}")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8000
                    readTimeout = 8000
                    requestMethod = "GET"
                }
                if (conn.responseCode == 200) {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val json = JSONObject(body)
                    RemoteUpdateInfo(
                        versionCode = json.optInt("versionCode", 0),
                        versionName = json.optString("versionName", ""),
                        downloadUrl = json.optString("downloadUrl", ""),
                        releaseNotes = json.optString("releaseNotes", "")
                    )
                } else {
                    null
                }
            }

            val (installedCode, installedName) = getInstalledVersion(context)
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val skippedCode = prefs.getInt(KEY_SKIPPED_CODE, -1)

            if (info != null && info.versionCode > installedCode) {
                if (manualTrigger || info.versionCode != skippedCode) {
                    _availableUpdate.value = info
                    _statusMessage.value = "Nueva versión disponible: v${info.versionName} (Build ${info.versionCode})"
                    showSystemNotification(context, info)
                } else {
                    _availableUpdate.value = null
                }
            } else {
                _availableUpdate.value = null
                if (manualTrigger) {
                    _statusMessage.value = "Ya está actualizada (v$installedName - Build $installedCode)"
                }
            }
        } catch (e: Exception) {
            if (manualTrigger) {
                _statusMessage.value = "Error al comprobar: ${e.localizedMessage ?: "sin conexión"}"
            }
        } finally {
            _isChecking.value = false
        }
    }

    private fun showSystemNotification(context: Context, info: RemoteUpdateInfo) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getInt(KEY_NOTIFIED_CODE, -1) == info.versionCode) return

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Actualizaciones DashPilotAuto",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Avisos de nueva versión de DashPilotAuto"
                enableVibration(true)
            }
            nm.createNotificationChannel(channel)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            _statusMessage.value = "Concede permiso de Notificaciones en Ajustes para ver avisos con la app cerrada."
            return
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_LAUNCHER)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("open_update_tab", true)
            putExtra("target_tab_name", "Actualización")
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            9040,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("Nueva actualización DashPilotAuto v${info.versionName}")
            .setContentText("Toca aquí para ir a Actualización y descargar e instalar.")
            .setStyle(NotificationCompat.BigTextStyle().bigText(
                "Nueva versión v${info.versionName} (Build ${info.versionCode}) disponible. Toca para abrir Actualización y descargar e instalar."
            ))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        prefs.edit().putInt(KEY_NOTIFIED_CODE, info.versionCode).apply()
    }

    fun skipUpdate(context: Context, versionCode: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_SKIPPED_CODE, versionCode)
            .apply()
        _availableUpdate.value = null
        _statusMessage.value = "Actualización omitida."
    }

    fun downloadAndInstall(context: Context, info: RemoteUpdateInfo) {
        if (info.downloadUrl.isBlank()) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            _statusMessage.value = "Activa 'Instalar apps desconocidas' para DashPilotAuto y vuelve a pulsar Actualizar."
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            context.startActivity(permIntent)
            return
        }

        _isDownloading.value = true
        _downloadProgress.value = 0.02f
        _downloadDetail.value = "Iniciando descarga de v${info.versionName}..."
        _statusMessage.value = "Descargando APK v${info.versionName}..."

        val fileName = "DashPilotAuto-v${info.versionName}.apk"
        val destFile = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), fileName)
        if (destFile.exists()) destFile.delete()

        val request = DownloadManager.Request(Uri.parse(info.downloadUrl))
            .setTitle("DashPilotAuto v${info.versionName}")
            .setDescription("Descargando actualización...")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, fileName)
            .setMimeType("application/vnd.android.package-archive")

        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val downloadId = dm.enqueue(request)

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
                if (id == downloadId) {
                    try { ctx.unregisterReceiver(this) } catch (_: Exception) {}
                    _downloadProgress.value = 1f
                    _downloadDetail.value = "100% • Descarga completa"
                    _isDownloading.value = false
                    _statusMessage.value = "Instalando actualización automáticamente..."
                    installApk(ctx, destFile)
                }
            }
        }
        ContextCompat.registerReceiver(
            context.applicationContext,
            receiver,
            IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
            ContextCompat.RECEIVER_EXPORTED
        )

        bgScope.launch {
            while (_isDownloading.value) {
                val q = DownloadManager.Query().setFilterById(downloadId)
                dm.query(q)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                        val total = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                        val downloaded = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                        if (total > 0L) {
                            val frac = (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                            val pct = (frac * 100f).toInt()
                            val dlMb = downloaded / (1024.0 * 1024.0)
                            val totMb = total / (1024.0 * 1024.0)
                            _downloadProgress.value = frac
                            _downloadDetail.value = String.format(Locale.US, "%d%% (%.1f / %.1f MB)", pct, dlMb, totMb)
                        } else if (downloaded > 0L) {
                            val dlMb = downloaded / (1024.0 * 1024.0)
                            _downloadDetail.value = String.format(Locale.US, "Descargando... %.1f MB", dlMb)
                        }
                        if (status == DownloadManager.STATUS_SUCCESSFUL) {
                            _downloadProgress.value = 1f
                            _downloadDetail.value = "100% • Abriendo instalador..."
                            _isDownloading.value = false
                            withContext(Dispatchers.Main) {
                                installApk(context.applicationContext, destFile)
                            }
                        } else if (status == DownloadManager.STATUS_FAILED) {
                            _isDownloading.value = false
                            _statusMessage.value = "Falló la descarga del APK."
                        }
                    }
                }
                delay(250L)
            }
        }
    }

    private fun installApk(context: Context, apkFile: File) {
        if (!apkFile.exists()) {
            _statusMessage.value = "No se encontró el APK descargado."
            return
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
    }
}

@Composable
fun NewUpdateAlertTag(onNavigateToUpdateTab: () -> Unit) {
    val update by AppUpdateManager.availableUpdate.collectAsState()
    val info = update ?: return
    Surface(
        color = Color(0xFF00E676),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.clickable { onNavigateToUpdateTab() }
    ) {
        Text(
            text = "NUEVA ACTUALIZACIÓN v${info.versionName}",
            color = Color.Black,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun UpdateTabScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val update by AppUpdateManager.availableUpdate.collectAsState()
    val checking by AppUpdateManager.isChecking.collectAsState()
    val downloading by AppUpdateManager.isDownloading.collectAsState()
    val progress by AppUpdateManager.downloadProgress.collectAsState()
    val detail by AppUpdateManager.downloadDetail.collectAsState()
    val status by AppUpdateManager.statusMessage.collectAsState()
    val (installedCode, installedName) = remember { AppUpdateManager.getInstalledVersion(context) }

    val dark = isSystemInDarkTheme()
    val titleColor = if (dark) Color.White else Color(0xFF111827)
    val subColor = if (dark) Color(0xFFB0BEC5) else Color(0xFF4B5563)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Actualizaciones de DashPilotAuto",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = titleColor
        )
        Text(
            text = "Versión instalada: v$installedName (Build $installedCode)",
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = subColor
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { scope.launch { AppUpdateManager.checkForUpdates(context, manualTrigger = true) } },
                enabled = !checking && !downloading,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF))
            ) {
                Text(
                    text = if (checking) "Comprobando..." else "Buscar actualizaciones ahora",
                    color = Color.Black,
                    fontWeight = FontWeight.Bold
                )
            }
            OutlinedButton(
                onClick = {
                    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                }
            ) {
                Text("Notificaciones", color = titleColor, fontSize = 12.sp)
            }
        }

        status?.let {
            Text(
                text = it,
                color = Color(0xFF00A859),
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp
            )
        }

        if (downloading || progress > 0f) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF14241B)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Progreso de descarga del APK",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().height(10.dp),
                        color = Color(0xFF00E676)
                    )
                    Text(
                        text = detail.ifBlank { "${(progress * 100).toInt()}%" },
                        color = Color(0xFF00E676),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        update?.let { info ->
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF14241B)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Nueva versión disponible: v${info.versionName} (Build ${info.versionCode})",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = Color(0xFF00E676)
                    )
                    if (info.releaseNotes.isNotBlank()) {
                        Text(text = info.releaseNotes, color = Color.White, fontSize = 13.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { AppUpdateManager.downloadAndInstall(context, info) },
                            enabled = !downloading,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E676))
                        ) {
                            Text(
                                text = if (downloading) "Descargando..." else "Actualizar",
                                color = Color.Black,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        OutlinedButton(
                            onClick = { AppUpdateManager.skipUpdate(context, info.versionCode) }
                        ) {
                            Text("Omitir", color = Color.White)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(80.dp).navigationBarsPadding())
    }
}
KTEOF

echo -e "${CYAN}4/5 Conectando menú desplegable iOS 27.2, pestaña 'Diario', Build real y clic en notificación -> Actualización...${RESET}"
python3 - <<'PYEOF'
from pathlib import Path
import re

# 1. MainActivity: manejar open_update_tab desde notificación
main_act = Path("app/src/main/java/com/dashpilotauto/app/MainActivity.kt")
if main_act.exists():
    mtxt = main_act.read_text(encoding="utf-8")
    if "open_update_tab" not in mtxt:
        mtxt = mtxt.replace(
            "setContent {",
            'val openUpdateFromNotif = intent?.getBooleanExtra("open_update_tab", false) == true\n        setContent {',
            1
        )
        mtxt = mtxt.replace(
            "DashPilotScreen(",
            "DashPilotScreen(\n                    initialTabName = if (openUpdateFromNotif) \"Actualización\" else null,",
            1
        )
        main_act.write_text(mtxt, encoding="utf-8")

# 2. DashPilotScreen.kt: reemplazar Build 15 por BuildConfig.VERSION_CODE, quitar ScrollableTabRow/TabRow de arriba
# y usar Ios27DropdownTabSelector + pestaña "Diario"
screen = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen.exists():
    stxt = screen.read_text(encoding="utf-8")

    # Eliminar cualquier resto literal de Build 15
    stxt = re.sub(r'Build\s*15', 'Build ${BuildConfig.VERSION_CODE}', stxt)
    stxt = re.sub(r'v0\.2\.4', 'v${BuildConfig.VERSION_NAME}', stxt)

    # Asegurar que "Diario" esté en la lista de pestañas
    if '"Diario"' not in stxt:
        if '"Actualización"' in stxt:
            stxt = stxt.replace('"Actualización"', '"Diario",\n        "Actualización"', 1)
        elif '"ChangeLog"' in stxt:
            stxt = stxt.replace('"ChangeLog"', '"ChangeLog",\n        "Diario",\n        "Actualización"', 1)

    # Reemplazar ScrollableTabRow / TabRow por Ios27DropdownTabSelector
    stxt = re.sub(
        r'(ScrollableTabRow|TabRow)\s*\([^\{]*\{.*?\n\s*\}',
        'Ios27DropdownTabSelector(\n                tabs = tabs,\n                selectedIndex = selectedTab,\n                onSelectTab = { selectedTab = it },\n                hasUpdateBadge = availableUpdate != null\n            )',
        stxt,
        flags=re.DOTALL
    )

    # Conectar rama de "Diario" y "Actualización" dentro del when (tabs.getOrElse(selectedTab))
    if 'DriverJournalTabScreen()' not in stxt:
        stxt = re.sub(
            r'(9\s*->\s*UpdateTabScreen\(\))',
            '8 -> ChangeLogTab(\n                colors = colors,\n                onGoToInicio = {\n                    DashPilotStateHolder.dismissLaunchChangelog()\n                    selectedTab = 0\n                }\n            )\n            9 -> DriverJournalTabScreen()\n            10 -> UpdateTabScreen()',
            stxt,
            count=1
        )
        if 'DriverJournalTabScreen()' not in stxt and 'UpdateTabScreen()' in stxt:
            stxt = stxt.replace('UpdateTabScreen()', 'DriverJournalTabScreen()\n            "Actualización" -> UpdateTabScreen()', 1)

    screen.write_text(stxt, encoding="utf-8")
PYEOF

echo -e "${CYAN}5/5 Publicando versión v0.3.10 (Build 34) para disparar aviso en la v0.3.9 actual...${RESET}"
GRADLE_FILE="app/build.gradle.kts"
[ ! -f "$GRADLE_FILE" ] && GRADLE_FILE="app/build.gradle"
sed -i.bak -E "s/(versionCode[[:space:]]*=*[[:space:]]*)[0-9]+/\134/" "$GRADLE_FILE"
sed -i.bak -E "s/(versionName[[:space:]]*=*[[:space:]]*\")[^\"]+(\")/\10.3.10\2/" "$GRADLE_FILE"
rm -f "${GRADLE_FILE}.bak"

cat <<JSONEOF > version.json
{
  "packageName": "com.dashpilotauto.app",
  "versionCode": 34,
  "versionName": "0.3.10",
  "downloadUrl": "https://github.com/dashpilotauto/DashPilotAuto/releases/download/v0.3.10/app-debug.apk",
  "releaseNotes": "v0.3.10 (Build 34): Menú desplegable iOS 27.2 con switches, pestaña Diario con historial diario y asistente emocional, barra de descarga en tiempo real y notificación directa a Actualización."
}
JSONEOF

LOG_FILE="/tmp/dashpilot_v0310.log"
rm -f "$LOG_FILE"
./gradlew :app:assembleDebug --console=plain >"$LOG_FILE" 2>&1 &
GPID=$!

pct=5
draw_bar "$pct" "Iniciando compilación..."
while kill -0 "$GPID" 2>/dev/null; do
  if [ -f "$LOG_FILE" ]; then
    tasks=$(grep -c "^> Task " "$LOG_FILE" 2>/dev/null || true)
    tasks=${tasks:-0}
    last=$(grep "^> Task " "$LOG_FILE" 2>/dev/null | tail -n 1 | sed 's/^> Task //' || true)
    if [ "$tasks" -gt 0 ]; then
      pct=$(( 10 + (tasks * 85) / 45 ))
      [ "$pct" -gt 95 ] && pct=95
    fi
    draw_bar "$pct" "${last:-Compilando...}"
  fi
  sleep 0.25
done

wait "$GPID" || true
if grep -q "BUILD SUCCESSFUL" "$LOG_FILE"; then
  draw_bar 100 "BUILD SUCCESSFUL"
  echo ""
else
  draw_bar "$pct" "BUILD FAILED"
  echo -e "\n${RED}Error de compilación:${RESET}"
  tail -n 35 "$LOG_FILE"
  exit 1
fi

git add -A
git commit -m "Release v0.3.10 (Build 34): iOS 27.2 dropdown menu, Driver Journal tab, real-time APK download bar, and update notification routing" || true
git push origin main

gh release create "v0.3.10" "app/build/outputs/apk/debug/app-debug.apk" \
  --title "DashPilotAuto v0.3.10 (Build 34)" \
  --notes "Menú desplegable iOS 27.2, pestaña Diario con historial y asistente emocional, barra de descarga en tiempo real y notificación directa a Actualización."

sleep 3
bash scripts/verify_release.sh "v0.3.10"
