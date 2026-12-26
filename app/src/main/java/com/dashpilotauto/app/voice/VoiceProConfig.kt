package com.dashpilotauto.app.voice

import java.util.Locale

enum class VoiceProStyle(
    val label: String,
    val rate: Float,
    val pitch: Float
) {
    ORIGINAL("Configuración original", 1.0f, 1.0f),
    SPORT("Deportivo", 1.15f, 1.04f),
    PROFESSIONAL("Profesional", 1.0f, 0.95f),
    CALM("Tranquilo", 0.90f, 0.98f),
    FAST("Rápido", 1.22f, 1.0f),
    CUSTOM("Personalizado", 1.0f, 1.0f)
}

data class VoiceProConfig(
    val style: VoiceProStyle = VoiceProStyle.ORIGINAL,
    val rate: Float = 1.0f,
    val pitch: Float = 1.0f,
    val readPay: Boolean = true,
    val readMiles: Boolean = true,
    val readMinutes: Boolean = false,
    val readDpm: Boolean = true,
    val readDph: Boolean = false
)

object VoiceBriefingEngine {

    private fun valid(value: Double?): Double? =
        value?.takeIf {
            it.isFinite() && it > 0.0
        }

    private fun decimal(
        value: Double,
        digits: Int = 2
    ): String =
        String.format(
            Locale.US, "%." + digits + "f", value
        ).trimEnd('0').trimEnd('.')

    fun build(
        config: VoiceProConfig,
        payout: Double?,
        miles: Double?,
        minutes: Int?
    ): String {

        val pay = valid(payout)
        val distance = valid(miles)
        val time = minutes?.takeIf { it > 0 }

        val parts = mutableListOf<String>()

        if (config.readPay) {
            parts.add(
                pay?.let { decimal(it) + " dólares" }
                    ?: "Pago no disponible"
            )
        }

        if (config.readMiles) {
            parts.add(
                distance?.let {
                    decimal(it, 1) + " millas"
                } ?: "Distancia no disponible"
            )
        }

        if (config.readMinutes) {
            parts.add(
                time?.let { "$it minutos" }
                    ?: "Tiempo no disponible"
            )
        }

        if (config.readDpm) {
            val ratio = if (
                pay != null && distance != null
            ) {
                valid(pay / distance)
            } else null

            parts.add(
                ratio?.let {
                    decimal(it) + " dólares por milla"
                } ?: "Pago por milla no disponible"
            )
        }

        if (config.readDph) {
            val hourly = if (
                pay != null && time != null
            ) {
                valid(pay / time * 60.0)
            } else null

            parts.add(
                hourly?.let {
                    decimal(it) +
                        " dólares por hora estimados"
                } ?: "Pago por hora no disponible"
            )
        }

        if (parts.isEmpty()) {
            return "No hay datos seleccionados para lectura."
        }

        val prefix = when (config.style) {
            VoiceProStyle.SPORT -> "¡Tenemos una oferta!"
            VoiceProStyle.PROFESSIONAL -> "Nueva oferta."
            VoiceProStyle.CALM -> "Oferta disponible."
            VoiceProStyle.FAST -> "Oferta."
            else -> "Nueva oferta."
        }

        return prefix + " " + parts.joinToString(". ") + "."
    }

    fun canPreview(
        nowMs: Long,
        lastPreviewMs: Long?
    ): Boolean {
        if (lastPreviewMs == null) return true
        return nowMs >= lastPreviewMs &&
            nowMs - lastPreviewMs >= 3000L
    }
}
