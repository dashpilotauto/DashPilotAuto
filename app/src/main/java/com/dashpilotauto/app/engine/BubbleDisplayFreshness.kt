package com.dashpilotauto.app.engine

import com.dashpilotauto.app.data.BubbleLiveOfferState
import java.util.Locale

enum class BubbleReadingStage(
    val label: String
) {
    IDLE("SIN OFERTA ACTIVA"),
    RECENT("LECTURA RECIENTE"),
    STALE("LECTURA ANTIGUA"),
    UNTIMED("LECTURA SIN FECHA"),
    RESULT("ULTIMA EVALUACION"),
    ROUTE("ETAPA DE RUTA"),
    UNKNOWN("ESTADO NO IDENTIFICADO")
}

data class BubbleDisplayFreshness(
    val stage: BubbleReadingStage,
    val ageSeconds: Long? = null
) {

    val hideMetrics: Boolean
        get() =
            stage == BubbleReadingStage.STALE ||
                stage == BubbleReadingStage.UNTIMED ||
                stage == BubbleReadingStage.UNKNOWN

    companion object {

        fun isPendingPhase(phase: String): Boolean {

            return when (
                phase.trim().uppercase(Locale.US)
            ) {
                "ANTES",
                "ANTES_CAPA_2" -> true

                else -> false
            }
        }

        fun evaluate(
            state: BubbleLiveOfferState,
            nowMs: Long,
            ttlSeconds: Int = 45
        ): BubbleDisplayFreshness {

            if (!state.hasOffer) {
                return BubbleDisplayFreshness(
                    BubbleReadingStage.IDLE
                )
            }

            val phase = state.phase
                .trim()
                .uppercase(Locale.US)

            if (phase.startsWith("INDICACIONES_")) {
                return BubbleDisplayFreshness(
                    BubbleReadingStage.ROUTE
                )
            }

            if (phase.startsWith("DESPUES")) {
                return BubbleDisplayFreshness(
                    BubbleReadingStage.RESULT
                )
            }

            if (!isPendingPhase(phase)) {
                return BubbleDisplayFreshness(
                    BubbleReadingStage.UNKNOWN
                )
            }

            if (
                state.capturedAtMs <= 0 ||
                nowMs < state.capturedAtMs
            ) {
                return BubbleDisplayFreshness(
                    BubbleReadingStage.UNTIMED
                )
            }

            val ageMs = nowMs - state.capturedAtMs
            if (phase == "ANTES_CAPA_2" && state.verdict == "RECHAZO_REAL_PENDIENTE" &&
                state.realRejectUntilMs > nowMs && state.realRejectUntilMs - nowMs <= 30000L) {
                return BubbleDisplayFreshness(BubbleReadingStage.RECENT, ageMs / 1000L)
            }

            if (state.verdict == "RECHAZO_REAL_PENDIENTE") {
                return BubbleDisplayFreshness(BubbleReadingStage.STALE, ageMs / 1000L)
            }

            val ttlMs =
                ttlSeconds.coerceIn(10, 180) * 1000L

            return BubbleDisplayFreshness(
                stage = if (ageMs >= ttlMs) {
                    BubbleReadingStage.STALE
                } else {
                    BubbleReadingStage.RECENT
                },
                ageSeconds = ageMs / 1000L
            )
        }
    }
}
