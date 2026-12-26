package com.dashpilotauto.app.service

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

object DeadTimeMonitor {
    @Volatile
    private var lastOfferTimestampMs: Long = System.currentTimeMillis()

    @Volatile
    private var alertTriggeredForCurrentStreak: Boolean = false

    fun recordOfferActivity(nowMs: Long = System.currentTimeMillis()) {
        lastOfferTimestampMs = nowMs
        alertTriggeredForCurrentStreak = false
    }

    fun resetStreak(nowMs: Long = System.currentTimeMillis()) {
        lastOfferTimestampMs = nowMs
        alertTriggeredForCurrentStreak = false
    }

    fun elapsedMinutes(nowMs: Long = System.currentTimeMillis()): Long {
        val diffMs = (nowMs - lastOfferTimestampMs).coerceAtLeast(0L)
        return diffMs / 60_000L
    }

    fun checkAndNotifyColdZone(
        context: Context,
        enabled: Boolean,
        thresholdMinutes: Int,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (!enabled) {
            alertTriggeredForCurrentStreak = false
            return false
        }
        val safeThreshold = thresholdMinutes.coerceIn(1, 180)
        val elapsed = elapsedMinutes(nowMs)
        if (elapsed >= safeThreshold && !alertTriggeredForCurrentStreak) {
            alertTriggeredForCurrentStreak = true
            vibrateColdZoneAlert(context)
            if (com.dashpilotauto.app.data.AppPrefs.deadTimeVoiceAlertEnabled) {
                com.dashpilotauto.app.voice.VoiceCommandEngine.speakConfirmation(
                    context,
                    "Llevas $elapsed minutos sin ofertas. Considera moverte de zona.",
                    "No offers for $elapsed minutes. Consider moving to another zone."
                )
            }
            return true
        }
        return false
    }

    private fun vibrateColdZoneAlert(context: Context) {
        try {
            val pattern = longArrayOf(0L, 280L, 140L, 280L)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                val vibrator = vm?.defaultVibrator
                vibrator?.vibrate(VibrationEffect.createWaveform(pattern, -1))
            } else {
                @Suppress("DEPRECATION")
                val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator?.vibrate(VibrationEffect.createWaveform(pattern, -1))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator?.vibrate(pattern, -1)
                }
            }
        } catch (_: Throwable) {
        }
    }
}
