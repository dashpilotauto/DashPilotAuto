package com.dashpilotauto.app.engine

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.PendingIntent
import android.content.Intent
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
        schedulePromoAlarm(context, entry)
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
            com.dashpilotauto.app.billing.CoreNotificationRouter.deliver(context, "promotions", (System.currentTimeMillis() % 10000).toInt() + 5000, notif)
        }
    }

    fun schedulePromoAlarm(context: Context, promo: PromoEntry) {
        if (!promo.reminderEnabled) return
        val triggerAtMs = promo.startMillis() - (promo.remindHoursBefore.coerceIn(1, 6) * 3_600_000L)
        if (triggerAtMs <= System.currentTimeMillis()) return
        runCatching {
            val am = context.applicationContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(context.applicationContext, com.dashpilotauto.app.service.PromoReminderReceiver::class.java).apply {
                putExtra("promo_title", "🔥 Promoción en ${promo.remindHoursBefore}h: ${promo.bonusText}")
                putExtra("promo_body", "${promo.title} (${promo.zone}) inicia ${promo.timeRangeLabel()}")
            }
            val reqCode = (promo.id.hashCode() and 0x7FFFFFFF)
            val pi = PendingIntent.getBroadcast(
                context.applicationContext,
                reqCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
        }
    }
}
