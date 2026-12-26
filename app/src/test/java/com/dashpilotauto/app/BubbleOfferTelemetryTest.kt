package com.dashpilotauto.app

import com.dashpilotauto.app.data.BubbleLiveOfferState
import com.dashpilotauto.app.engine.BubbleOfferTelemetry
import org.junit.Assert.*
import org.junit.Test

class BubbleOfferTelemetryTest {

    @Test
    fun completeOfferCalculatesAllMetrics() {

        val telemetry = BubbleOfferTelemetry.from(
            BubbleLiveOfferState(
                hasOffer = true,
                payout = 14.50,
                miles = 4.0,
                minutes = 20
            )
        )

        assertEquals(
            3.625,
            telemetry.dollarsPerMile!!,
            0.001
        )

        assertEquals(
            43.50,
            telemetry.dollarsPerHour!!,
            0.001
        )

        assertEquals(
            5.0,
            telemetry.minutesPerMile!!,
            0.001
        )

        assertEquals(3, telemetry.availableFields)
        assertTrue(telemetry.hasCompleteMetrics)
    }

    @Test
    fun missingTimeDoesNotGenerateHourlyRate() {

        val telemetry = BubbleOfferTelemetry.from(
            BubbleLiveOfferState(
                hasOffer = true,
                payout = 12.0,
                miles = 4.0,
                minutes = 0
            )
        )

        assertNull(telemetry.dollarsPerHour)
        assertEquals(3.0, telemetry.dollarsPerMile!!, 0.001)
        assertEquals(2, telemetry.availableFields)
        assertFalse(telemetry.hasCompleteMetrics)
    }

    @Test
    fun zeroDistanceDoesNotCauseDivisionByZero() {

        val telemetry = BubbleOfferTelemetry.from(
            BubbleLiveOfferState(
                hasOffer = true,
                payout = 12.0,
                miles = 0.0,
                minutes = 20
            )
        )

        assertNull(telemetry.dollarsPerMile)
        assertNull(telemetry.minutesPerMile)
    }

    @Test
    fun inactiveOfferDiscardsOldMetrics() {

        val telemetry = BubbleOfferTelemetry.from(
            BubbleLiveOfferState(
                hasOffer = false,
                payout = 25.0,
                miles = 8.0,
                minutes = 30
            )
        )

        assertEquals(0, telemetry.availableFields)
        assertNull(telemetry.payout)
        assertNull(telemetry.dollarsPerMile)
        assertNull(telemetry.dollarsPerHour)
    }

    @Test
    fun invalidNumbersAreRejected() {

        val telemetry = BubbleOfferTelemetry.from(
            BubbleLiveOfferState(
                hasOffer = true,
                payout = Double.NaN,
                miles = Double.POSITIVE_INFINITY,
                minutes = -10
            )
        )

        assertEquals(0, telemetry.availableFields)
        assertFalse(telemetry.hasCompleteMetrics)
        assertNull(telemetry.dollarsPerMile)
        assertNull(telemetry.dollarsPerHour)
    }
}
