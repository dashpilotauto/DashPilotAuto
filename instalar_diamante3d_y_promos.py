from pathlib import Path
import shutil

root = Path.cwd()
base = root / "app/src/main/java/com/dashpilotauto/app"

def backup_and_read(rel_path: str):
    p = base / rel_path
    if not p.is_file():
        raise FileNotFoundError(f"No se encontró: {p}")
    shutil.copy2(p, p.with_suffix(p.suffix + ".bak_3d_promos"))
    return p, p.read_text(encoding="utf-8")

def replace_exact(src: str, old: str, new: str, label: str) -> str:
    if old not in src:
        raise RuntimeError(f"No se encontró el bloque esperado en {label}")
    return src.replace(old, new, 1)

# 1. Crear engine/PromoTrackerEngine.kt
promo_engine = '''package com.dashpilotauto.app.engine

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class PromoEntry(
    val id: String,
    val title: String,
    val zone: String,
    val bonusText: String,
    val dateKey: String,          // yyyy-MM-dd
    val startHour: Int,           // 0..23
    val startMinute: Int,         // 0..59
    val endHour: Int,             // 0..23
    val endMinute: Int,           // 0..59
    val remindHoursBefore: Int = 2,
    val reminderEnabled: Boolean = true,
    val reminderSent: Boolean = false,
    val source: String = "MANUAL" // MANUAL o AUTO_NOTIF
) {
    fun startMillis(): Long {
        val parts = dateKey.split("-")
        val cal = Calendar.getInstance()
        if (parts.size == 3) {
            cal.set(Calendar.YEAR, parts[0].toIntOrNull() ?: cal.get(Calendar.YEAR))
            cal.set(Calendar.MONTH, (parts[1].toIntOrNull() ?: 1) - 1)
            cal.set(Calendar.DAY_OF_MONTH, parts[2].toIntOrNull() ?: cal.get(Calendar.DAY_OF_MONTH))
        }
        cal.set(Calendar.HOUR_OF_DAY, startHour.coerceIn(0, 23))
        cal.set(Calendar.MINUTE, startMinute.coerceIn(0, 59))
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun timeRangeLabel(): String = String.format(
        Locale.US, "%02d:%02d - %02d:%02d",
        startHour.coerceIn(0, 23), startMinute.coerceIn(0, 59),
        endHour.coerceIn(0, 23), endMinute.coerceIn(0, 59)
    )

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("zone", zone)
        put("bonusText", bonusText)
        put("dateKey", dateKey)
        put("startHour", startHour)
        put("startMinute", startMinute)
        put("endHour", endHour)
        put("endMinute", endMinute)
        put("remindHoursBefore", remindHoursBefore)
        put("reminderEnabled", reminderEnabled)
        put("reminderSent", reminderSent)
        put("source", source)
    }

    companion object {
        fun fromJson(o: JSONObject): PromoEntry? {
            val id = o.optString("id", "").trim()
            val title = o.optString("title", "").trim()
            if (id.isBlank() || title.isBlank()) return null
            return PromoEntry(
                id = id,
                title = title,
                zone = o.optString("zone", "Plano / Dallas"),
                bonusText = o.optString("bonusText", "+$2.00"),
                dateKey = o.optString("dateKey", PromoTrackerEngine.todayDateKey()),
                startHour = o.optInt("startHour", 17),
                startMinute = o.optInt("startMinute", 0),
                endHour = o.optInt("endHour", 20),
                endMinute = o.optInt("endMinute", 0),
                remindHoursBefore = o.optInt("remindHoursBefore", 2).coerceIn(1, 6),
                reminderEnabled = o.optBoolean("reminderEnabled", true),
                reminderSent = o.optBoolean("reminderSent", false),
                source = o.optString("source", "MANUAL")
            )
        }
    }
}

object PromoTrackerEngine {
    private const val PREFS_NAME = "dashpilot_promos_v1"
    private const val CHANNEL_ID = "dashpilot_promo_reminders"
    private val _promos = MutableStateFlow<List<PromoEntry>>(emptyList())
    val promos: StateFlow<List<PromoEntry>> = _promos.asStateFlow()

    @Volatile private var initialized = false

    fun todayDateKey(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun dateKeyOffset(daysFromToday: Int): String {
        val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, daysFromToday) }
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }

    @Synchronized
    fun init(context: Context) {
        if (initialized) return
        val p = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = p.getString("promos_json", null)
        _promos.value = if (raw.isNullOrBlank()) emptyList() else runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let(PromoEntry::fromJson) }
        }.getOrDefault(emptyList())
        initialized = true
    }

    private fun persist(context: Context, list: List<PromoEntry>) {
        val sorted = list.sortedBy { it.startMillis() }
        val arr = JSONArray()
        sorted.forEach { arr.put(it.toJson()) }
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString("promos_json", arr.toString()).apply()
        _promos.value = sorted
    }

    @Synchronized
    fun addPromo(context: Context, entry: PromoEntry) {
        init(context)
        val updated = _promos.value.filterNot { it.id == entry.id } + entry
        persist(context, updated)
    }

    @Synchronized
    fun toggleReminder(context: Context, id: String, enabled: Boolean) {
        init(context)
        persist(context, _promos.value.map { if (it.id == id) it.copy(reminderEnabled = enabled) else it })
    }

    @Synchronized
    fun deletePromo(context: Context, id: String) {
        init(context)
        persist(context, _promos.value.filterNot { it.id == id })
    }

    fun tryCaptureFromNotification(context: Context, rawText: String): Boolean {
        val lower = rawText.lowercase(Locale.US)
        val isPromo = listOf("peak pay", "promo", "promoción", "promocion", "extra por entrega", "extra per delivery", "mucha demanda", "+$")
            .any { lower.contains(it) }
        if (!isPromo) return false
        init(context)
        val bonus = Regex("""\+\s*\$\s*\d+(?:\.\d{1,2})?""").find(rawText)?.value?.replace(" ", "") ?: "+$2.00"
        val nowCal = Calendar.getInstance()
        val startH = nowCal.get(Calendar.HOUR_OF_DAY)
        val endH = (startH + 2).coerceAtMost(23)
        val today = todayDateKey()
        val duplicate = _promos.value.any { it.dateKey == today && it.bonusText == bonus && it.source == "AUTO_NOTIF" }
        if (duplicate) return false
        addPromo(
            context,
            PromoEntry(
                id = "auto_${System.currentTimeMillis()}",
                title = "Peak Pay detectado ($bonus)",
                zone = "Notificación DoorDash",
                bonusText = bonus,
                dateKey = today,
                startHour = startH,
                startMinute = nowCal.get(Calendar.MINUTE),
                endHour = endH,
                endMinute = 0,
                remindHoursBefore = 1,
                reminderEnabled = true,
                reminderSent = true,
                source = "AUTO_NOTIF"
            )
        )
        return true
    }

    fun checkAndNotifyDueReminders(context: Context) {
        init(context)
        val now = System.currentTimeMillis()
        var changed = false
        val updated = _promos.value.map { promo ->
            val startMs = promo.startMillis()
            val remindAtMs = startMs - (promo.remindHoursBefore.coerceIn(1, 6) * 3_600_000L)
            if (promo.reminderEnabled && !promo.reminderSent && now in remindAtMs..startMs) {
                sendPromoNotification(
                    context,
                    "🔥 Promoción en ${promo.remindHoursBefore}h: ${promo.bonusText}",
                    "${promo.title} (${promo.zone}) inicia ${promo.timeRangeLabel()}"
                )
                changed = true
                promo.copy(reminderSent = true)
            } else promo
        }
        if (changed) persist(context, updated)
    }

    fun sendPromoNotification(context: Context, title: String, body: String) {
        runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val ch = NotificationChannel(CHANNEL_ID, "Recordatorios de Promociones", NotificationManager.IMPORTANCE_HIGH)
                nm.createNotificationChannel(ch)
            }
            val notif = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(body)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .build()
            nm.notify((System.currentTimeMillis() % 10000).toInt() + 5000, notif)
        }
    }
}
'''
(base / "engine/PromoTrackerEngine.kt").write_text(promo_engine, encoding="utf-8")

# 2. Crear ui/PromosTabScreen.kt
promo_ui = '''package com.dashpilotauto.app.ui

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import com.dashpilotauto.app.data.AppThemeStyle
import com.dashpilotauto.app.engine.PromoEntry
import com.dashpilotauto.app.engine.PromoTrackerEngine
import kotlinx.coroutines.delay

@Composable
fun PromosTabScreen(theme: AppThemeStyle) {
    val context = LocalContext.current
    LaunchedEffect(context) {
        PromoTrackerEngine.init(context)
        while (true) {
            PromoTrackerEngine.checkAndNotifyDueReminders(context)
            delay(60_000L)
        }
    }

    val promos by PromoTrackerEngine.promos.collectAsState()
    val todayKey = remember { PromoTrackerEngine.todayDateKey() }
    val todayPromos = promos.filter { it.dateKey == todayKey }
    val upcomingPromos = promos.filter { it.dateKey > todayKey }

    var title by remember { mutableStateOf("Peak Pay Cena") }
    var zone by remember { mutableStateOf("Plano / Richardson") }
    var bonus by remember { mutableStateOf("+$2.50") }
    var dayOffset by remember { mutableIntStateOf(0) } // 0=Hoy, 1=Mañana, 2=+2 días
    var startHourText by remember { mutableStateOf("17") }
    var endHourText by remember { mutableStateOf("21") }
    var remindHours by remember { mutableIntStateOf(2) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        Card(
            colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.5.dp, Color(0xFFF59E0B)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Seguimiento de Promociones y Peak Pay", color = Color(0xFFFBBF24), fontWeight = FontWeight.Black, fontSize = 15.sp)
                Text(
                    "Captura automática desde notificaciones de DoorDash (sin abrir la app) + agenda diaria con recordatorios horas antes.",
                    color = theme.textSecondary,
                    fontSize = 11.5.sp
                )
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Nombre de la promoción") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = zone, onValueChange = { zone = it }, label = { Text("Zona") }, singleLine = true, modifier = Modifier.weight(1.3f))
                    OutlinedTextField(value = bonus, onValueChange = { bonus = it }, label = { Text("Bono (ej. +$2.50)") }, singleLine = true, modifier = Modifier.weight(0.9f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0 to "Hoy", 1 to "Mañana", 2 to "En 2 días").forEach { (off, lbl) ->
                        Button(
                            onClick = { dayOffset = off },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(4.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = if (dayOffset == off) Color(0xFFF59E0B) else theme.elevatedSurface)
                        ) { Text(lbl, color = if (dayOffset == off) Color.Black else theme.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = startHourText, onValueChange = { startHourText = it }, label = { Text("Hora inicio (0-23)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = endHourText, onValueChange = { endHourText = it }, label = { Text("Hora fin (0-23)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Avisar antes:", color = theme.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    listOf(1, 2, 3).forEach { h ->
                        Button(
                            onClick = { remindHours = h },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = if (remindHours == h) Color(0xFF38BDF8) else theme.elevatedSurface)
                        ) { Text("${h}h", color = if (remindHours == h) Color.Black else theme.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            if (title.isNotBlank()) {
                                val sh = startHourText.toIntOrNull()?.coerceIn(0, 23) ?: 17
                                val eh = endHourText.toIntOrNull()?.coerceIn(0, 23) ?: 21
                                PromoTrackerEngine.addPromo(
                                    context,
                                    PromoEntry(
                                        id = "promo_${System.currentTimeMillis()}",
                                        title = title.trim(),
                                        zone = zone.trim().ifBlank { "DFW" },
                                        bonusText = bonus.trim().ifBlank { "+$2.00" },
                                        dateKey = PromoTrackerEngine.dateKeyOffset(dayOffset),
                                        startHour = sh,
                                        startMinute = 0,
                                        endHour = eh,
                                        endMinute = 0,
                                        remindHoursBefore = remindHours,
                                        reminderEnabled = true,
                                        source = "MANUAL"
                                    )
                                )
                                Toast.makeText(context, "Promoción guardada con aviso ${remindHours}h antes", Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                        modifier = Modifier.weight(1f)
                    ) { Text("Guardar Promoción", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp) }

                    OutlinedButton(
                        onClick = {
                            PromoTrackerEngine.sendPromoNotification(
                                context,
                                "🔥 Recordatorio de Promoción ($bonus)",
                                "$title en $zone comienza pronto. ¡Prepárate para salir!"
                            )
                        }
                    ) { Text("Probar aviso", fontSize = 11.sp, color = Color(0xFF38BDF8)) }
                }
            }
        }

        Text("Promociones de Hoy (${todayPromos.size})", color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 15.sp)
        if (todayPromos.isEmpty()) {
            Text("Sin promociones registradas para hoy. Se agregarán solas si DoorDash envía notificación o puedes añadirlas arriba.", color = theme.textSecondary, fontSize = 12.sp)
        } else {
            todayPromos.forEach { p -> PromoItemCard(theme, p) }
        }

        if (upcomingPromos.isNotEmpty()) {
            Text("Próximos Días (${upcomingPromos.size})", color = Color(0xFF38BDF8), fontWeight = FontWeight.Black, fontSize = 15.sp)
            upcomingPromos.forEach { p -> PromoItemCard(theme, p) }
        }
    }
}

@Composable
private fun PromoItemCard(theme: AppThemeStyle, promo: PromoEntry) {
    val context = LocalContext.current
    val accent = if (promo.source == "AUTO_NOTIF") Color(0xFF38BDF8) else Color(0xFFF59E0B)
    Card(
        colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.2.dp, accent.copy(alpha = 0.65f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("${promo.bonusText} · ${promo.title}", color = theme.textPrimary, fontWeight = FontWeight.Black, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Text(if (promo.source == "AUTO_NOTIF") "AUTO" else "AGENDA", color = accent, fontSize = 10.sp, fontWeight = FontWeight.Black)
            }
            Text("${promo.dateKey} · ${promo.timeRangeLabel()} · ${promo.zone}", color = theme.textSecondary, fontSize = 12.sp)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Aviso ${promo.remindHoursBefore}h antes: ${if (promo.reminderEnabled) "ACTIVO" else "OFF"}", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row {
                    TextButton(onClick = { PromoTrackerEngine.toggleReminder(context, promo.id, !promo.reminderEnabled) }) {
                        Text(if (promo.reminderEnabled) "Silenciar" else "Activar", fontSize = 11.sp)
                    }
                    TextButton(onClick = { PromoTrackerEngine.deletePromo(context, promo.id) }) {
                        Text("Borrar", color = Color(0xFFF87171), fontSize = 11.sp)
                    }
                }
            }
        }
    }
}
'''
(base / "ui/PromosTabScreen.kt").write_text(promo_ui, encoding="utf-8")

# 3. Conectar captura automática en DashPilotNotificationListener.kt
p_notif, s_notif = backup_and_read("service/DashPilotNotificationListener.kt")
s_notif = replace_exact(
    s_notif,
    '''        if (isNewDeliveryNotification(combined)) {
            DashPilotStateHolder.onDoorDashNewDeliveryNotification(this, pkg, combined)
        }''',
    '''        com.dashpilotauto.app.engine.PromoTrackerEngine.tryCaptureFromNotification(this, combined)
        if (isNewDeliveryNotification(combined)) {
            DashPilotStateHolder.onDoorDashNewDeliveryNotification(this, pkg, combined)
        }''',
    "DashPilotNotificationListener.kt (promo capture)"
)
p_notif.write_text(s_notif, encoding="utf-8")

# 4. Conectar pestaña Promociones en DashPilotScreen.kt
p_ui, s_ui = backup_and_read("ui/DashPilotScreen.kt")
s_ui = replace_exact(
    s_ui,
    '''    OFFER_LAB(ProArea.OFFERS, "Laboratorio de ofertas", "Prueba de lectura y filtros", Icons.Rounded.Science),''',
    '''    PROMOS(ProArea.OFFERS, "Promociones y Peak Pay", "Seguimiento diario y recordatorios previos", Icons.Rounded.LocalOffer),
    OFFER_LAB(ProArea.OFFERS, "Laboratorio de ofertas", "Prueba de lectura y filtros", Icons.Rounded.Science),''',
    "DashPilotScreen.kt (ProPage.PROMOS)"
)
s_ui = replace_exact(
    s_ui,
    '''    val defaults = remember { setOf("FILTERS", "GAMIFICATION", "MESSAGES", "ROUTES", "BUBBLE", "PERMISSIONS") }''',
    '''    val defaults = remember { setOf("FILTERS", "GAMIFICATION", "PROMOS", "MESSAGES", "ROUTES", "BUBBLE", "PERMISSIONS") }''',
    "DashPilotScreen.kt (defaults PROMOS)"
)
s_ui = replace_exact(
    s_ui,
    '''                            ProPage.OFFER_LAB -> item { SmartOfferLabCard(theme) }''',
    '''                            ProPage.PROMOS -> item { PromosTabScreen(theme) }
                            ProPage.OFFER_LAB -> item { SmartOfferLabCard(theme) }''',
    "DashPilotScreen.kt (when PROMOS)"
)
p_ui.write_text(s_ui, encoding="utf-8")

# 5. Actualizar RotatingFacetedDiamond a un diamante 3D volumétrico real en FloatingOfferBubbleService.kt
p_bub, s_bub = backup_and_read("service/FloatingOfferBubbleService.kt")
start_marker = "@Composable\nprivate fun RotatingFacetedDiamond("
end_marker = "// DASHPILOT_BUBBLE_VISUAL_PRO"
i1 = s_bub.find(start_marker)
i2 = s_bub.find(end_marker)
if i1 == -1 or i2 == -1 or i2 <= i1:
    raise RuntimeError("No se encontró RotatingFacetedDiamond en FloatingOfferBubbleService.kt")

diamond_3d = '''@Composable
private fun RotatingFacetedDiamond(
    primaryColor: Color,
    secondaryColor: Color,
    sizeDp: Dp
) {
    val inf = rememberInfiniteTransition(label = "realDiamond3D")
    val angleRad by inf.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2.0).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "diamondAngle3D"
    )
    val tiltWave by inf.animateFloat(
        initialValue = -0.22f,
        targetValue = 0.22f,
        animationSpec = infiniteRepeatable(
            animation = tween(2400, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "diamondTilt3D"
    )

    Canvas(modifier = Modifier.size(sizeDp)) {
        val w = size.width
        val h = size.height
        val cx = w * 0.5f
        val cy = h * 0.48f
        val scale = minOf(w, h) * 0.44f
        val sides = 8

        data class Vec3(val x: Float, val y: Float, val z: Float)
        fun project(v: Vec3): Pair<Offset, Float> {
            val cosY = kotlin.math.cos(angleRad.toDouble()).toFloat()
            val sinY = kotlin.math.sin(angleRad.toDouble()).toFloat()
            val x1 = v.x * cosY - v.z * sinY
            val z1 = v.x * sinY + v.z * cosY
            val cosX = kotlin.math.cos((0.36f + tiltWave).toDouble()).toFloat()
            val sinX = kotlin.math.sin((0.36f + tiltWave).toDouble()).toFloat()
            val y2 = v.y * cosX - z1 * sinX
            val z2 = v.y * sinX + z1 * cosX
            val persp = 3.2f / (3.2f - z2)
            return Offset(cx + x1 * scale * persp, cy + y2 * scale * persp) to z2
        }

        val crown = (0 until sides).map { i ->
            val a = (i * 2.0 * Math.PI / sides).toFloat()
            Vec3(kotlin.math.cos(a.toDouble()).toFloat() * 0.54f, -0.72f, kotlin.math.sin(a.toDouble()).toFloat() * 0.54f)
        }
        val girdle = (0 until sides).map { i ->
            val a = ((i + 0.5f) * 2.0 * Math.PI / sides).toFloat()
            Vec3(kotlin.math.cos(a.toDouble()).toFloat() * 0.98f, -0.22f, kotlin.math.sin(a.toDouble()).toFloat() * 0.98f)
        }
        val apex = Vec3(0f, 1.05f, 0f)

        data class Face(val pts: List<Offset>, val depth: Float, val light: Float)
        val faces = mutableListOf<Face>()

        fun addFace(verts: List<Vec3>, lightBias: Float) {
            val projected = verts.map(::project)
            val avgZ = projected.map { it.second }.average().toFloat()
            val light = ((avgZ + 1.1f) / 2.2f + lightBias).coerceIn(0.15f, 1f)
            faces.add(Face(projected.map { it.first }, avgZ, light))
        }

        // Tabla superior
        addFace(crown, 0.25f)
        // Facetas de corona y pabellón inferior
        for (i in 0 until sides) {
            val next = (i + 1) % sides
            addFace(listOf(crown[i], crown[next], girdle[i]), 0.12f)
            addFace(listOf(crown[next], girdle[next], girdle[i]), 0.05f)
            addFace(listOf(girdle[i], girdle[next], apex), -0.08f)
        }

        // Ordenar de atrás hacia adelante (Painter's algorithm)
        faces.sortedBy { it.depth }.forEach { face ->
            val path = Path().apply {
                moveTo(face.pts.first().x, face.pts.first().y)
                for (k in 1 until face.pts.size) lineTo(face.pts[k].x, face.pts[k].y)
                close()
            }
            val faceColor = lerp(primaryColor.copy(alpha = 0.85f), secondaryColor, face.light)
            drawPath(path, color = faceColor)
            drawPath(path, color = Color.White.copy(alpha = 0.25f + face.light * 0.45f), style = Stroke(width = 1.dp.toPx()))
        }
    }
}

'''

s_bub = s_bub[:i1] + diamond_3d + s_bub[i2:]
p_bub.write_text(s_bub, encoding="utf-8")

print("✅ Diamante 3D volumétrico + Pestaña Promociones + Captura automática de notificaciones instalados.")
