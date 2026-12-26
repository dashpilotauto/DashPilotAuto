package com.dashpilotauto.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.dashpilotauto.app.engine.PromoTrackerEngine

class PromoReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val title = intent?.getStringExtra("promo_title") ?: "🔥 Promoción DoorDash próxima"
        val body = intent?.getStringExtra("promo_body") ?: "Tu horario de Peak Pay está por comenzar."
        PromoTrackerEngine.sendPromoNotification(context.applicationContext, title, body)
        PromoTrackerEngine.checkAndNotifyDueReminders(context.applicationContext)
    }
}
