package com.dashpilotauto.app.billing

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.dashpilotauto.app.MainActivity
import java.util.Locale

object BlitzNotificationHelper {
    private const val CHANNEL_ID = "dp_blitz_alerts"
    private const val PREFS_NAME = "dp_blitz_notif_prefs"
    private const val KEY_NOTIFIED_SET = "notified_events"
    private const val BASE_NOTIFICATION_ID = 42000
    private const val ENDING_SOON_MS = 6 * 3_600_000L
    private const val MAX_STORED_EVENTS = 80

    @Synchronized
    fun evaluateAndNotify(context: Context, state: ClansBlitzUiState) {
        if (state.challenges.isEmpty()) return
        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val auth = AuthManager.state.value
        if (!auth.isLoggedIn || auth.email.isBlank()) return
        val owner = java.security.MessageDigest.getInstance("SHA-256")
            .digest(auth.email.lowercase().toByteArray()).joinToString("") { "%02x".format(it) }
        val accountKey = "${KEY_NOTIFIED_SET}_$owner"
        val notified = prefs.getStringSet(accountKey, emptySet()).orEmpty().toMutableList()
        if (!prefs.getBoolean("legacy_migrated", false)) {
            notified.addAll(prefs.getStringSet(KEY_NOTIFIED_SET, emptySet()).orEmpty())
            prefs.edit().putStringSet(accountKey, notified.toSet()).putBoolean("legacy_migrated", true).apply()
        }
        val now = System.currentTimeMillis()
        var changed = false

        state.challenges.forEach { ch ->
            if (ch.claimed) return@forEach

            val eventKey: String
            val title: String
            val body: String
            val idOffset: Int

            when {
                ch.canClaim -> {
                    eventKey = "claim_${ch.id}"
                    idOffset = 3
                    title = "Reto Weekend Blitz listo para reclamar"
                    body = "Completaste \"${ch.title}\". Toca para reclamar tu recompensa en Clanes."
                }
                !ch.completed && ch.endsAtMs > now && (ch.endsAtMs - now) <= ENDING_SOON_MS && now >= ch.startsAtMs -> {
                    val remHrs = ((ch.endsAtMs - now) / 3_600_000L).coerceAtLeast(1L)
                    eventKey = "soon_${ch.id}"
                    idOffset = 2
                    title = "Quedan ${remHrs}h: ${ch.title}"
                    body = "El reto está por cerrar (${(ch.progressPct * 100).toInt()}%). Toca para ver tu avance."
                }
                now >= ch.startsAtMs && now <= ch.endsAtMs -> {
                    val scopeTxt = if (ch.scope == "clan") "Clan" else "Individual"
                    val targetTxt = when (ch.metric) {
                        "earnings" -> String.format(Locale.US, "$%.0f", ch.targetValue)
                        "xp" -> "${ch.targetValue.toInt()} XP"
                        else -> "${ch.targetValue.toInt()} ord"
                    }
                    val rewards = buildList {
                        if (ch.rewardXp > 0) add("+${ch.rewardXp} XP")
                        if (ch.rewardDiamonds > 0) add("${ch.rewardDiamonds} diamantes")
                        if (ch.rewardHours > 0) add("+${ch.rewardHours}h PRO")
                    }.joinToString(" • ")
                    eventKey = "new_${ch.id}"
                    idOffset = 1
                    title = "Nuevo Weekend Blitz: ${ch.title}"
                    body = "$scopeTxt • Meta: $targetTxt • ${rewards.ifBlank { "Premio especial" }}"
                }
                else -> return@forEach
            }

            if (eventKey in notified) return@forEach

            if (showNotification(appCtx, BASE_NOTIFICATION_ID + (ch.id % 500) * 10 + idOffset, title, body)) {
                notified.add(eventKey)
                changed = true
            }
        }

        if (changed) {
            while (notified.size > MAX_STORED_EVENTS) {
                notified.removeAt(0)
            }
            prefs.edit().putStringSet(accountKey, notified.toSet()).apply()
        }
    }

    private fun showNotification(
        context: Context,
        notifId: Int,
        title: String,
        body: String
    ): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Retos Weekend Blitz y Clanes",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Avisos de nuevos retos, cierres cercanos y recompensas listas"
                enableVibration(true)
            }
            nm.createNotificationChannel(channel)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_LAUNCHER)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("open_clans_tab", true)
        }
        val pi = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        return CoreNotificationRouter.deliver(context, "blitz", notifId, notif)
    }
}
