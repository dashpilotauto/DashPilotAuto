package com.dashpilotauto.app.engine

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.util.concurrent.atomic.AtomicBoolean

class OtaBackgroundCheckReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val pendingResult = goAsync()
        val finished = AtomicBoolean(false)
        OtaAutoUpdaterEngine.checkInBackground(context.applicationContext) {
            if (finished.compareAndSet(false, true)) {
                pendingResult.finish()
            }
        }
    }
}
