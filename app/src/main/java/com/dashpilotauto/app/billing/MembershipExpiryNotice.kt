package com.dashpilotauto.app.billing

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/** At most one reminder per account, expiry and threshold; only on a successful license refresh. */
object MembershipExpiryNotice {
    @Synchronized
    fun maybeNotify(context: Context, expiry: Long) {
        val auth = AuthManager.state.value
        if (!auth.isLoggedIn || auth.email.isBlank() || auth.isMainAdmin || expiry <= 0) return
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!manager.areNotificationsEnabled()) return
        val remaining = expiry - System.currentTimeMillis()
        val threshold = when {
            remaining <= 0L -> 0
            remaining <= 86400000L -> 1
            remaining <= 3 * 86400000L -> 3
            remaining <= 7 * 86400000L -> 7
            else -> return
        }
        val prefs = context.getSharedPreferences("dp_membership_notice_v1", Context.MODE_PRIVATE)
        val key = java.security.MessageDigest.getInstance("SHA-256").digest(auth.email.lowercase().toByteArray()).joinToString("") { "%02x".format(it) }
        val marker = "$expiry:$threshold"
        if (prefs.getString(key, "") == marker) return
        val channel = "dp_membership"
        manager.createNotificationChannel(NotificationChannel(channel, "Membresía DashPilotAuto", NotificationManager.IMPORTANCE_DEFAULT))
        val text = if (threshold == 0) "Tu membresía ha vencido." else "Tu membresía vence en menos de $threshold día(s)."
        val notification = Notification.Builder(context, channel)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("DashPilotAuto PRO").setContentText(text)
            .setVisibility(Notification.VISIBILITY_PRIVATE).setAutoCancel(true).build()
        manager.notify(2087, notification)
        prefs.edit().putString(key, marker).apply()
    }
}
