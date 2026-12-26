package com.dashpilotauto.app.engine

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class OtaBackgroundCheckReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val pendingResult = goAsync()
        OtaAutoUpdaterEngine.checkInBackground(context.applicationContext) {
            pendingResult.finish()
        }
    }
}
