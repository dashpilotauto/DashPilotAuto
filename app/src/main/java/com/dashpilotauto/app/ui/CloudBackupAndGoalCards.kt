package com.dashpilotauto.app.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.billing.AuthManager
import com.dashpilotauto.app.billing.LicenseManager
import com.dashpilotauto.app.data.AppPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private const val PREFS_FILE = "dashpilot_prefs_v1"
private const val KEY_MIN_DPH_ALERT = "min_dph_alert_v1"

@Composable
fun DynamicGoalPaceCard(
    cardSurface: Color,
    primaryAccent: Color,
    textPrimary: Color,
    textSecondary: Color
) {
    val context = LocalContext.current
    val prefs = remember { context.applicationContext.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE) }
    val history by AppPrefs.historyRecords.collectAsState()
    val dailyGoal = remember(history) { AppPrefs.getDailyEarningsGoal(context).coerceAtLeast(10.0) }
    var minDph by remember { mutableFloatStateOf(prefs.getFloat(KEY_MIN_DPH_ALERT, 18.0f)) }

    val todayStats = remember(history) {
        val nowCal = Calendar.getInstance()
        val y = nowCal.get(Calendar.YEAR)
        val d = nowCal.get(Calendar.DAY_OF_YEAR)
        val todayAccepted = history.filter { rec ->
            if (!rec.accepted) return@filter false
            val c = Calendar.getInstance().apply { timeInMillis = rec.timestampMs }
            c.get(Calendar.YEAR) == y && c.get(Calendar.DAY_OF_YEAR) == d
        }
        val earned = todayAccepted.sumOf { it.payout }
        val mins = todayAccepted.sumOf { it.minutes.coerceAtLeast(1) }
        val dph = if (mins > 0) earned / (mins / 60.0) else 0.0
        Triple(earned, mins, dph)
    }

    val earnedToday = todayStats.first
    val minsToday = todayStats.second
    val currentDph = todayStats.third
    val remaining = (dailyGoal - earnedToday).coerceAtLeast(0.0)
    val progress = (earnedToday / dailyGoal).toFloat().coerceIn(0f, 1f)

    val (bannerText, bannerColor) = when {
        earnedToday >= dailyGoal -> "Meta diaria alcanzada ($${"%.2f".format(earnedToday)} / $${"%.0f".format(dailyGoal)})" to Color(0xFF22C55E)
        minsToday >= 15 && currentDph < minDph -> "Alerta de ritmo bajo: $${"%.2f".format(currentDph)}/h (mínimo $${"%.0f".format(minDph)}/h)" to Color(0xFFEF4444)
        remaining <= dailyGoal * 0.2 -> "Casi cierras tu meta: te faltan solo $${"%.2f".format(remaining)}" to Color(0xFFF59E0B)
        else -> "En camino: te faltan $${"%.2f".format(remaining)} • Ritmo actual $${"%.2f".format(currentDph)}/h" to Color(0xFF38BDF8)
    }

    Surface(
        color = cardSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, bannerColor.copy(alpha = 0.65f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Meta Diaria Dinámica y Ritmo $/h", color = textPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text("${(progress * 100).toInt()}%", color = bannerColor, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
            }

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(8.dp),
                color = bannerColor,
                trackColor = textSecondary.copy(alpha = 0.2f)
            )

            Surface(
                color = bannerColor.copy(alpha = 0.14f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    bannerText,
                    color = bannerColor,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Alerta si $/h baja de: $${"%.0f".format(minDph)}/h", color = textSecondary, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = {
                            minDph = (minDph - 1f).coerceAtLeast(10f)
                            prefs.edit().putFloat(KEY_MIN_DPH_ALERT, minDph).apply()
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                    ) { Text("-1", fontSize = 12.sp) }
                    OutlinedButton(
                        onClick = {
                            minDph = (minDph + 1f).coerceAtMost(60f)
                            prefs.edit().putFloat(KEY_MIN_DPH_ALERT, minDph).apply()
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                    ) { Text("+1", fontSize = 12.sp) }
                }
            }
        }
    }
}

@Composable
fun CloudBackupCard(
    cardSurface: Color,
    primaryAccent: Color,
    textPrimary: Color,
    textSecondary: Color
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val auth by AuthManager.state.collectAsState()
    var busy by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf("Guarda tus filtros, metas, horarios y tiendas bloqueadas en tu cuenta.") }

    Surface(
        color = cardSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, primaryAccent.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Respaldo en la Nube (Filtros, Metas y Tiendas)", color = textPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text(statusMsg, color = textSecondary, fontSize = 12.sp)

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    enabled = !busy && auth.email.isNotBlank(),
                    onClick = {
                        busy = true
                        scope.launch {
                            val res = uploadPrefsBackup(context, auth.email)
                            busy = false
                            statusMsg = res.second
                            Toast.makeText(context, res.second, Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (busy) "..." else "Guardar en Nube", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }

                OutlinedButton(
                    enabled = !busy && auth.email.isNotBlank(),
                    onClick = {
                        busy = true
                        scope.launch {
                            val res = restorePrefsBackup(context, auth.email)
                            busy = false
                            statusMsg = res.second
                            Toast.makeText(context, res.second, Toast.LENGTH_LONG).show()
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (busy) "..." else "Restaurar Nube", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }
    }
}

private suspend fun uploadPrefsBackup(context: Context, email: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
    runCatching {
        val auth = com.dashpilotauto.app.billing.AuthManager.state.value
        if (!auth.isLoggedIn || !auth.email.equals(email, ignoreCase = true) || auth.sessionToken.isBlank())
            return@withContext false to "Vuelve a iniciar sesión."
        val prefs = context.applicationContext.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
        val root = JSONObject()
        prefs.all.forEach { (k, v) ->
            if (k.contains("history", ignoreCase = true)) return@forEach
            when (v) {
                is Boolean -> root.put(k, JSONObject().put("t", "b").put("v", v))
                is Int -> root.put(k, JSONObject().put("t", "i").put("v", v))
                is Long -> root.put(k, JSONObject().put("t", "l").put("v", v))
                is Float -> root.put(k, JSONObject().put("t", "f").put("v", v.toDouble()))
                is String -> root.put(k, JSONObject().put("t", "s").put("v", v))
                is Set<*> -> {
                    val arr = JSONArray()
                    v.forEach { item -> if (item is String) arr.put(item) }
                    root.put(k, JSONObject().put("t", "ss").put("v", arr))
                }
            }
        }

        val body = JSONObject().put("email", email.trim().lowercase()).put("payload", root.toString()).toString()
        val conn = (URL("${LicenseManager.BACKEND_BASE_URL}/user/backup-settings").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Authorization", "Bearer ${auth.sessionToken}")
            doOutput = true
            connectTimeout = 8000
            readTimeout = 10000
            setRequestProperty("Content-Type", "application/json")
        }
        conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        conn.disconnect()
        if (code in 200..299) {
            val stamp = SimpleDateFormat("dd/MM HH:mm", Locale.US).format(Date())
            true to "Respaldo guardado en la nube ($stamp)."
        } else {
            false to "Error del servidor ($code) al guardar respaldo."
        }
    }.getOrElse { false to "Error de red: ${it.message}" }
}

private suspend fun restorePrefsBackup(context: Context, email: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
    runCatching {
        val auth = com.dashpilotauto.app.billing.AuthManager.state.value
        if (!auth.isLoggedIn || !auth.email.equals(email, ignoreCase = true) || auth.sessionToken.isBlank())
            return@withContext false to "Vuelve a iniciar sesión."
        val q = URLEncoder.encode(email.trim().lowercase(), "UTF-8")
        val conn = (URL("${LicenseManager.BACKEND_BASE_URL}/user/backup-settings?email=$q").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("Authorization", "Bearer ${auth.sessionToken}")
            connectTimeout = 8000
            readTimeout = 10000
        }
        val code = conn.responseCode
        val raw = if (code in 200..299) conn.inputStream.bufferedReader().use { it.readText() } else ""
        conn.disconnect()
        if (code !in 200..299) return@withContext false to "Error del servidor ($code) al restaurar."

        val resp = JSONObject(raw)
        if (!resp.optBoolean("found", false)) {
            return@withContext false to "No hay respaldo guardado para esta cuenta todavía."
        }
        val payloadStr = resp.optString("payload", "")
        if (payloadStr.isBlank()) return@withContext false to "El respaldo estaba vacío."

        if (com.dashpilotauto.app.billing.AuthManager.state.value.sessionToken != auth.sessionToken)
            return@withContext false to "La sesión cambió."
        val data = JSONObject(payloadStr)
        val editor = context.applicationContext.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE).edit()
        var restoredCount = 0
        val keys = data.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            if (k.contains("history", ignoreCase = true)) continue
            val entry = data.optJSONObject(k) ?: continue
            when (entry.optString("t")) {
                "b" -> { editor.putBoolean(k, entry.optBoolean("v")); restoredCount++ }
                "i" -> { editor.putInt(k, entry.optInt("v")); restoredCount++ }
                "l" -> { editor.putLong(k, entry.optLong("v")); restoredCount++ }
                "f" -> { editor.putFloat(k, entry.optDouble("v").toFloat()); restoredCount++ }
                "s" -> { editor.putString(k, entry.optString("v")); restoredCount++ }
                "ss" -> {
                    val arr = entry.optJSONArray("v")
                    val set = mutableSetOf<String>()
                    if (arr != null) for (i in 0 until arr.length()) set.add(arr.optString(i))
                    editor.putStringSet(k, set)
                    restoredCount++
                }
            }
        }
        editor.apply()
        true to "Restaurados $restoredCount ajustes desde la nube. Reinicia la app para aplicar todos los cambios."
    }.getOrElse { false to "Error de red: ${it.message}" }
}
