package com.dashpilotauto.app.engine

enum class RouteObservedPhase(
    val label: String
) {
    UNKNOWN("Sin etapa reconocida"),
    STORE_TRAVEL_CONTEXT("Hacia restaurante"),
    STORE_WAIT("En restaurante"),
    RECEIPT("Escaneo de recibo"),
    NAVIGATION("Navegacion visible"),
    DELIVERY("Contexto de entrega"),
    VERIFICATION("Verificacion de entrega"),
    PHOTO("Fotografia"),
    FINALIZATION("Finalizacion")
}

data class RouteTelemetrySnapshot(
    val phase: RouteObservedPhase =
        RouteObservedPhase.UNKNOWN,
    val currentPhaseMs: Long = 0L,
    val storeWaitMs: Long = 0L,
    val navigationMs: Long = 0L,
    val receiptMs: Long = 0L,
    val deliveryContextMs: Long = 0L,
    val observedAtMs: Long = 0L
)

class RouteTelemetryProEngine(
    private val maxObservationGapMs: Long = 5000L
) {

    private var previousAt: Long? = null

    private var snapshot =
        RouteTelemetrySnapshot()

    @Synchronized
    fun observe(
        stage: String,
        ambiguous: Boolean,
        nowMs: Long
    ): RouteTelemetrySnapshot {

        val phase = if (ambiguous) {

            RouteObservedPhase.UNKNOWN

        } else {

            when (stage) {

                "TO_STORE" ->
                    RouteObservedPhase.STORE_TRAVEL_CONTEXT

                "ARRIVED_STORE",
                "WAITING_ORDER" ->
                    RouteObservedPhase.STORE_WAIT

                "RECEIPT_SCAN" ->
                    RouteObservedPhase.RECEIPT

                "NAVIGATION" ->
                    RouteObservedPhase.NAVIGATION

                "DELIVERY_CONTEXT",
                "ARRIVED_DESTINATION" ->
                    RouteObservedPhase.DELIVERY

                "DELIVERY_CHECKLIST" ->
                    RouteObservedPhase.VERIFICATION

                "PHOTO_PENDING" ->
                    RouteObservedPhase.PHOTO

                "FINALIZATION_PENDING" ->
                    RouteObservedPhase.FINALIZATION

                else ->
                    RouteObservedPhase.UNKNOWN
            }
        }

        val previous = previousAt

        val rawGap = if (previous == null) {
            0L
        } else {
            nowMs - previous
        }

        val continuous =
            previous != null &&
            phase == snapshot.phase &&
            phase != RouteObservedPhase.UNKNOWN &&
            rawGap in 0L..maxObservationGapMs

        val gap = if (continuous) rawGap else 0L

        snapshot = snapshot.copy(
            phase = phase,
            currentPhaseMs = if (continuous) {
                snapshot.currentPhaseMs + gap
            } else {
                0L
            },
            storeWaitMs = snapshot.storeWaitMs +
                if (phase == RouteObservedPhase.STORE_WAIT) {
                    gap
                } else 0L,
            navigationMs = snapshot.navigationMs +
                if (phase == RouteObservedPhase.NAVIGATION) {
                    gap
                } else 0L,
            receiptMs = snapshot.receiptMs +
                if (phase == RouteObservedPhase.RECEIPT) {
                    gap
                } else 0L,
            deliveryContextMs =
                snapshot.deliveryContextMs +
                if (phase == RouteObservedPhase.DELIVERY) {
                    gap
                } else 0L,
            observedAtMs = nowMs
        )

        previousAt = nowMs

        return snapshot
    }
}

data class RouteEconomicsProResult(
    val totalMiles: Double,
    val totalMinutes: Double,
    val grossPerMile: Double,
    val grossPerHour: Double,
    val estimatedNet: Double?
)

object RouteEconomicsProCalculator {

    fun calculate(
        payout: Double,
        miles: Double,
        minutes: Double,
        additionalMiles: Double = 0.0,
        additionalMinutes: Double = 0.0,
        costPerMile: Double? = null
    ): RouteEconomicsProResult? {

        val values = listOf(
            payout,
            miles,
            minutes,
            additionalMiles,
            additionalMinutes
        )

        if (
            values.any { !it.isFinite() } ||
            payout < 0.0 ||
            miles <= 0.0 ||
            minutes <= 0.0 ||
            additionalMiles < 0.0 ||
            additionalMinutes < 0.0
        ) {
            return null
        }

        if (
            costPerMile != null &&
            (
                !costPerMile.isFinite() ||
                costPerMile < 0.0
            )
        ) {
            return null
        }

        val totalMiles =
            miles + additionalMiles

        val totalMinutes =
            minutes + additionalMinutes

        val grossPerMile = payout / totalMiles

        val grossPerHour =
            payout * 60.0 / totalMinutes

        val net = costPerMile?.let {
            payout - totalMiles * it
        }

        if (
            !totalMiles.isFinite() ||
            !totalMinutes.isFinite() ||
            !grossPerMile.isFinite() ||
            !grossPerHour.isFinite() ||
            (net != null && !net.isFinite())
        ) {
            return null
        }

        return RouteEconomicsProResult(
            totalMiles = totalMiles,
            totalMinutes = totalMinutes,
            grossPerMile = grossPerMile,
            grossPerHour = grossPerHour,
            estimatedNet = net
        )
    }
}
