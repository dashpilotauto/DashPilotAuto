package com.dashpilotauto.app.bloque1

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import java.util.Locale

enum class HandsFreeCommand {
    ACCEPT,
    REJECT,
    PAUSE_RADAR,
    RESUME_RADAR,
    READ_TOTALS,
    HOW_AM_I_DOING,
    READ_OFFER,
    SEND_ARRIVAL_MESSAGE
}

data class ShiftSpokenSnapshot(
    val grossEarnings: Double,
    val netEarnings: Double,
    val dollarsPerHour: Double,
    val dollarsPerMile: Double,
    val miles: Double,
    val completedOrders: Int,
    val dailyGoal: Double
)

object VoiceHandsFreeProEngine {
    private val lastCommandTs = mutableMapOf<HandsFreeCommand, Long>()
    private val spokenAlertsHistory = mutableMapOf<String, Long>()

    fun parseCommand(rawTranscript: String, nowMs: Long = System.currentTimeMillis(), cooldownMs: Long = 1500L): HandsFreeCommand? {
        val norm = rawTranscript.trim().lowercase(Locale.ROOT)
        if (norm.length < 4) return null
        val cmd = when {
            norm.contains("aceptar") || norm == "accept" || norm.contains("accept order") -> HandsFreeCommand.ACCEPT
            norm.contains("rechazar") || norm == "reject" || norm.contains("decline") -> HandsFreeCommand.REJECT
            norm.contains("pausar radar") || norm.contains("pause radar") -> HandsFreeCommand.PAUSE_RADAR
            norm.contains("reanudar radar") || norm.contains("resume radar") -> HandsFreeCommand.RESUME_RADAR
            norm.contains("leer totales") || norm.contains("read totals") -> HandsFreeCommand.READ_TOTALS
            norm.contains("como voy") || norm.contains("cómo voy") || norm.contains("how am i doing") -> HandsFreeCommand.HOW_AM_I_DOING
            norm.contains("leer oferta") || norm.contains("read offer") -> HandsFreeCommand.READ_OFFER
            norm.contains("mensaje de llegada") || norm.contains("arrival message") -> HandsFreeCommand.SEND_ARRIVAL_MESSAGE
            else -> null
        } ?: return null

        val prev = lastCommandTs[cmd]
        if (prev != null && nowMs - prev < cooldownMs) return null
        lastCommandTs[cmd] = nowMs
        return cmd
    }

    fun buildSpokenShiftSummary(s: ShiftSpokenSnapshot, english: Boolean = false): String {
        val remaining = (s.dailyGoal - s.grossEarnings).coerceAtLeast(0.0)
        return if (english) {
            String.format(
                Locale.US,
                "Shift update: %.2f dollars gross, %.2f estimated net. %.2f per hour, %.2f per mile across %.1f miles and %d orders. %.2f remaining to reach your daily goal.",
                s.grossEarnings, s.netEarnings, s.dollarsPerHour, s.dollarsPerMile, s.miles, s.completedOrders, remaining
            )
        } else {
            String.format(
                Locale.US,
                "Resumen del turno: llevas %.2f dólares brutos y %.2f netos estimados. Promedio de %.2f por hora y %.2f por milla en %.1f millas con %d órdenes. Te faltan %.2f para tu meta diaria.",
                s.grossEarnings, s.netEarnings, s.dollarsPerHour, s.dollarsPerMile, s.miles, s.completedOrders, remaining
            )
        }
    }

    fun shouldSpeakContextualAlert(alertKey: String, nowMs: Long = System.currentTimeMillis(), dedupWindowMs: Long = 120_000L): Boolean {
        val prev = spokenAlertsHistory[alertKey]
        if (prev != null && nowMs - prev < dedupWindowMs) return false
        spokenAlertsHistory[alertKey] = nowMs
        return true
    }

    fun resetDeduplication() {
        lastCommandTs.clear()
        spokenAlertsHistory.clear()
    }
}

class AudioDuckingController(context: Context) {
    private val audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var currentRequest: AudioFocusRequest? = null

    fun requestDucking(): Boolean {
        val am = audioManager ?: return false
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attrs)
            .setAcceptsDelayedFocusGain(false)
            .setWillPauseWhenDucked(false)
            .build()
        currentRequest = req
        return am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    fun releaseDucking() {
        val am = audioManager ?: return
        currentRequest?.let { am.abandonAudioFocusRequest(it) }
        currentRequest = null
    }
}
