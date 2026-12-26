package com.dashpilotauto.app

import com.dashpilotauto.app.data.BubbleLiveOfferState
import com.dashpilotauto.app.engine.*
import org.junit.Assert.*
import org.junit.Test

class BubbleHudConfigTest {

    private val telemetry = BubbleOfferTelemetry.from(
        BubbleLiveOfferState(
            hasOffer = true,
            payout = 14.50,
            miles = 4.0,
            minutes = 20
        )
    )

    @Test
    fun compactDpmMode() {

        val config = BubbleHudConfig(
            compactMode =
                CompactMetricMode.DOLLARS_PER_MILE
        )

        assertEquals(
            "$3.63/mi",
            config.compactText(telemetry)
        )
    }

    @Test
    fun compactHourlyMode() {

        val config = BubbleHudConfig(
            compactMode =
                CompactMetricMode.DOLLARS_PER_HOUR
        )

        assertEquals(
            "$43.50/h",
            config.compactText(telemetry)
        )
    }

    @Test
    fun missingCostDoesNotInventNet() {

        val result = BubbleHudConfig()
            .economics(telemetry)

        assertNull(result.estimatedOperatingCost)
        assertNull(result.estimatedNet)
    }

    @Test
    fun validCostCalculatesNet() {

        val result = BubbleHudConfig(
            costPerMile = 0.22
        ).economics(telemetry)

        assertEquals(
            0.88,
            result.estimatedOperatingCost!!,
            0.001
        )

        assertEquals(
            13.62,
            result.estimatedNet!!,
            0.001
        )
    }

    @Test
    fun invalidCostIsRejected() {

        assertNull(
            BubbleHudConfig.parseCost("-1")
        )

        assertNull(
            BubbleHudConfig.parseCost("NaN")
        )

        assertNull(
            BubbleHudConfig.parseCost("Infinity")
        )

        assertNull(
            BubbleHudConfig.parseCost("abc")
        )
    }

    @Test
    fun decimalCommaIsSupported() {

        assertEquals(
            0.22,
            BubbleHudConfig.parseCost("0,22")!!,
            0.001
        )
    }

    @Test
    fun priceOnlyModeHidesSecondaryMetrics() {

        val config = BubbleHudConfig(
            compactMode = CompactMetricMode.PRICE_ONLY
        )

        assertEquals(
            "",
            config.compactText(telemetry)
        )
    }
}
