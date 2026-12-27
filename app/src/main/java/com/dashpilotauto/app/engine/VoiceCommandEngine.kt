package com.dashpilotauto.app.engine

import android.content.Context
import android.media.AudioManager

/**
 * Comandos de voz, auto-silencio en llamadas, mensajes en espera y pánico.
 */
object VoiceCommandEngine {

    enum class VoiceAction {
        ACCEPT_ORDER,
        REJECT_ORDER,
        PAUSE_ENGINE,
        RESUME_ENGINE,
        RETURN_HOME_TOGGLE,
        SEND_WAITING_MESSAGE,
        PANIC_ALERT,
        UNKNOWN
    }

    fun parseCommand(rawSpeech: String): VoiceAction {
        val text = rawSpeech.trim().lowercase()
        return when {
            text.contains("aceptar") || text.contains("accept") -> VoiceAction.ACCEPT_ORDER
            text.contains("rechazar") || text.contains("decline") || text.contains("reject") -> VoiceAction.REJECT_ORDER
            text.contains("pausar") || text.contains("pause") -> VoiceAction.PAUSE_ENGINE
            text.contains("reanudar") || text.contains("resume") -> VoiceAction.RESUME_ENGINE
            text.contains("casa") || text.contains("home") -> VoiceAction.RETURN_HOME_TOGGLE
            text.contains("espera") || text.contains("waiting") -> VoiceAction.SEND_WAITING_MESSAGE
            text.contains("pánico") || text.contains("panico") || text.contains("emergencia") || text.contains("panic") -> VoiceAction.PANIC_ALERT
            else -> VoiceAction.UNKNOWN
        }
    }

    fun isInPhoneCall(context: Context): Boolean {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        return am.mode == AudioManager.MODE_IN_CALL || am.mode == AudioManager.MODE_IN_COMMUNICATION
    }

    fun shouldSpeakOutLoud(context: Context, autoMuteOnCall: Boolean = true): Boolean {
        if (!autoMuteOnCall) return true
        return !isInPhoneCall(context)
    }

    fun defaultWaitingMessage(restaurantName: String = "el restaurante"): String =
        "Hola, ya estoy en $restaurantName esperando tu orden. Apenas me la entreguen salgo en camino."

    fun defaultPanicMessage(locationText: String = "ubicación actual"): String =
        "ALERTA DE EMERGENCIA DashPilotAuto: necesito ayuda en $locationText."
}
