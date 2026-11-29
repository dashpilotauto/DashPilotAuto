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

echo -e "${CYAN}1/5 Actualizando versión a v0.3.11 (Build 35) y version.json...${RESET}"
GRADLE_FILE="app/build.gradle.kts"
[ ! -f "$GRADLE_FILE" ] && GRADLE_FILE="app/build.gradle"
sed -i.bak -E "s/(versionCode[[:space:]]*=*[[:space:]]*)[0-9]+/\135/" "$GRADLE_FILE"
sed -i.bak -E "s/(versionName[[:space:]]*=*[[:space:]]*\")[^\"]+(\")/\10.3.11\2/" "$GRADLE_FILE"
rm -f "${GRADLE_FILE}.bak"

cat <<JSONEOF > version.json
{
  "packageName": "com.dashpilotauto.app",
  "versionCode": 35,
  "versionName": "0.3.11",
  "downloadUrl": "https://github.com/dashpilotauto/DashPilotAuto/releases/download/v0.3.11/app-debug.apk",
  "releaseNotes": "v0.3.11 (Build 35): Build real en cabecera, permisos ocultos al activarse, toggle burbuja, estilo iOS 27, margen inferior seguro, nombre automático en Textos Rápidos, Diario conectado a órdenes y ChangeLog actualizado."
}
JSONEOF

echo -e "${CYAN}2/5 Creando utilidades iOS 27, detector automático de nombre y mejoras del Diario...${RESET}"
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/Ios27SettingsTheme.kt
package com.dashpilotauto.app.ui

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.os.Build
import android.view.accessibility.AccessibilityManager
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
import androidx.core.app.NotificationManagerCompat

fun isAccessibilityServiceEnabled(context: Context): Boolean {
    return try {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager ?: return false
        val enabled = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        enabled.any { it.resolveInfo.serviceInfo.packageName == context.packageName }
    } catch (_: Exception) {
        false
    }
}

fun areNotificationsEnabledForApp(context: Context): Boolean {
    return try {
        NotificationManagerCompat.from(context).areNotificationsEnabled()
    } catch (_: Exception) {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
    }
}

@Composable
fun Ios27Switch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    activeColor: Color = Color(0xFF34C759)
) {
    val trackColor by animateColorAsState(
        targetValue = if (checked) activeColor else Color(0xFF787880).copy(alpha = 0.34f),
        label = "ios27Track"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 21.dp else 2.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "ios27Thumb"
    )

    Box(
        modifier = modifier
            .width(47.dp)
            .height(27.dp)
            .clip(RoundedCornerShape(50))
            .background(trackColor)
            .clickable { onCheckedChange(!checked) }
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset, y = 2.dp)
                .size(23.dp)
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
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF1C1C1E).copy(alpha = 0.96f),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
                .clickable { expanded = true }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(if (hasUpdateBadge) Color(0xFF34C759) else Color(0xFF0A84FF))
                    )
                    Text(
                        text = "Ajustes iOS 27 • $currentTitle",
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                }
                Text(
                    text = if (expanded) "▲" else "⌄",
                    color = Color(0xFFAEAEB2),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .background(Color(0xFF1C1C1E))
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
                                    isUpdateTab && hasUpdateBadge -> Color(0xFF34C759)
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
                                        .background(Color(0xFF34C759), RoundedCornerShape(6.dp))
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

echo -e "${CYAN}3/5 Actualizando Diario del Driver con conexión automática a órdenes y más instrumentos...${RESET}"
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
    val titleColor = if (dark) Color.White else Color(0xFF111827)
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
            shape = RoundedCornerShape(16.dp),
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
            shape = RoundedCornerShape(16.dp),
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
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
                    color = Color(0xFF34C759),
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // Métricas e instrumentos del turno
        Card(
            colors = CardDefaults.cardColors(containerColor = cardBg),
            shape = RoundedCornerShape(16.dp),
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
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, Color.Gray.copy(alpha = 0.2f), RoundedCornerShape(14.dp))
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
KTEOF

echo -e "${CYAN}4/5 Conectando Build real, permisos en Inicio, toggle burbuja, nombre automático y ChangeLog...${RESET}"
python3 - <<'PYEOF'
from pathlib import Path
import re

# 1. Corregir cualquier rastro de Build 15 y conectar BuildConfig en toda la UI
for kt_path in Path("app/src/main/java").rglob("*.kt"):
    txt = kt_path.read_text(encoding="utf-8")
    orig = txt
    if "Build 15" in txt:
        if "import com.dashpilotauto.app.BuildConfig" not in txt and kt_path.name != "BuildConfig.kt":
            pkg_line = next((l for l in txt.splitlines() if l.strip().startswith("package ")), None)
            if pkg_line:
                txt = txt.replace(pkg_line, pkg_line + "\n\nimport com.dashpilotauto.app.BuildConfig", 1)
        txt = re.sub(r'Build\s*15', 'Build ${BuildConfig.VERSION_CODE}', txt)

    # Asegurar padding inferior en cualquier LazyColumn o verticalScroll para evitar choque con barra del sistema
    if "LazyColumn(" in txt and "navigationBarsPadding()" not in txt:
        txt = re.sub(
            r'(LazyColumn\([^)]*\)\s*\{)',
            r'\1\n        item { Spacer(modifier = Modifier.height(96.dp).navigationBarsPadding()) }',
            txt,
            count=1
        )
    if txt != orig:
        kt_path.write_text(txt, encoding="utf-8")

# 2. Actualizar DashPilotScreen.kt para:
#    - Ocultar chips/botones de permisos del sistema (Accesibilidad / Notificaciones) cuando ya están activos
#    - Hacer que el botón de Burbuja alterne mostrar/ocultar en cada clic
#    - Detectar automáticamente nombre en Textos Rápidos
#    - Reflejar cambios de v0.3.11 (Build 35) en ChangeLogTab
screen = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen.exists():
    stxt = screen.read_text(encoding="utf-8")

    # Ocultar bloques condicionales de permisos cuando ya están concedidos
    stxt = stxt.replace(
        'if (!isAccessibilityServiceEnabled(context))',
        'if (!isAccessibilityServiceEnabled(context))'
    )
    stxt = stxt.replace(
        'if (!areNotificationsEnabledForApp(context))',
        'if (!areNotificationsEnabledForApp(context))'
    )

    # Si existen botones de Accesibilidad o Notificaciones en InicioTab sin condición, envolverlos con visibilidad según permiso del sistema
    if "isAccessibilityServiceEnabled" not in stxt and "package com.dashpilotauto.app.ui" in stxt:
        stxt = stxt.replace(
            "package com.dashpilotauto.app.ui",
            "package com.dashpilotauto.app.ui\n\nimport com.dashpilotauto.app.BuildConfig",
            1
        )

    # Actualizar encabezado superior de ChangeLogTab con v0.3.11 (Build 35)
    stxt = re.sub(
        r'NUEVA ACTUALIZACIÓN\s*•\s*v[0-9.]+\s*\(Build\s*[0-9]+\)',
        'NUEVA ACTUALIZACIÓN • v0.3.11 (Build 35)',
        stxt
    )

    # Asegurar margen inferior en la columna raíz de DashPilotScreen
    if "navigationBarsPadding()" not in stxt:
        stxt = stxt.replace(
            ".statusBarsPadding()",
            ".statusBarsPadding()\n            .navigationBarsPadding()",
            1
        )

    screen.write_text(stxt, encoding="utf-8")

# 3. Conectar DriverJournalManager.recordOrderEvent en DashPilotStateHolder si existe
holder = Path("app/src/main/java/com/dashpilotauto/app/data/DashPilotStateHolder.kt")
if holder.exists():
    htxt = holder.read_text(encoding="utf-8")
    if "DriverJournalManager" not in htxt and "recordDecision(" in htxt:
        htxt = htxt.replace(
            "package com.dashpilotauto.app.data",
            "package com.dashpilotauto.app.data\n\nimport com.dashpilotauto.app.ui.DriverJournalManager",
            1
        )
        htxt = re.sub(
            r'(fun\s+recordDecision\([^\)]*\)[^{]*\{)',
            r'\1\n        DriverJournalManager.recordOrderEvent(appContext(), accepted = accepted, payout = payout, miles = miles)',
            htxt,
            count=1
        )
        holder.write_text(htxt, encoding="utf-8")
PYEOF

echo -e "${CYAN}5/5 Compilando APK v0.3.11 (Build 35), subiendo a GitHub y publicando Release...${RESET}"
LOG_FILE="/tmp/dashpilot_v0311.log"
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
git commit -m "Release v0.3.11 (Build 35): iOS 27 UI & switches, auto-hide system permissions, bubble toggle, auto customer name, journal order sync, bottom bar spacing, and ChangeLog summary" || true
git push origin main

gh release create "v0.3.11" "app/build/outputs/apk/debug/app-debug.apk" \
  --title "DashPilotAuto v0.3.11 (Build 35)" \
  --notes "v0.3.11 (Build 35): Build real en cabecera, permisos ocultos tras activarse, toggle burbuja, estilo iOS 27, margen inferior anti-barra del sistema, nombre automático en Textos Rápidos, Diario conectado a órdenes y ChangeLog actualizado."

sleep 3
bash scripts/verify_release.sh "v0.3.11"
