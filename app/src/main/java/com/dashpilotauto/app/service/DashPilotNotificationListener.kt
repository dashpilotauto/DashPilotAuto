package com.dashpilotauto.app.service

import android.app.Notification
import android.content.Context
import android.content.Intent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.dashpilotauto.app.data.DashPilotStateHolder
import java.util.Locale

class DashPilotNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        DashPilotStateHolder.initContext(this)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName?.lowercase(Locale.US).orEmpty()
        if (!pkg.contains("doordash")) return

        DashPilotStateHolder.initContext(this)
        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        val combined = "$title $text $bigText".trim()

        com.dashpilotauto.app.engine.PromoTrackerEngine.tryCaptureFromNotification(this, combined)
        if (isNewDeliveryNotification(combined)) {
            DashPilotStateHolder.onDoorDashNewDeliveryNotification(this, pkg, combined)
        }
    }

    companion object {
        private val deliveryKeywords = listOf(
            "nueva entrega",
            "new delivery",
            "new order",
            "nueva orden",
            "nuevo pedido",
            "oferta",
            "incl. propinas",
            "incl. tips"
        )

        fun isNewDeliveryNotification(text: String): Boolean {
            val lower = text.lowercase(Locale.US)
            return deliveryKeywords.any { lower.contains(it) }
        }

        fun launchDoorDashApp(context: Context, detectedPkg: String? = null) {
            val pm = context.packageManager
            val candidates = listOfNotNull(
                detectedPkg?.takeIf { it.contains("doordash") },
                "com.doordash.driverapp",
                "com.doordash.dasher"
            ).distinct()

            for (pkgName in candidates) {
                val launchIntent = pm.getLaunchIntentForPackage(pkgName)
                if (launchIntent != null) {
                    launchIntent.addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP
                    )
                    runCatching {
                        context.startActivity(launchIntent)
                        return
                    }
                }
            }
        }
    }
}
