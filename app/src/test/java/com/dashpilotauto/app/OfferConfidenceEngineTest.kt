package com.dashpilotauto.app

import com.dashpilotauto.app.engine.OfferConfidenceEngine
import com.dashpilotauto.app.engine.OfferReadingStatus
import com.dashpilotauto.app.engine.ScreenContextType
import org.junit.Assert.*
import org.junit.Test

class OfferConfidenceEngineTest {

    @Test
    fun completeOfferHasFullCoverage() {
        val result = OfferConfidenceEngine.analyze(
            listOf(
                "Nueva oferta",
                "\$18.50",
                "7.2 mi",
                "25 minutos"
            )
        )

        assertEquals(
            OfferReadingStatus.COMPLETE_UNVERIFIED,
            result.status
        )

        assertEquals(100, result.coveragePercent)
        assertTrue(result.canEvaluateFinancialMetrics)
    }

    @Test
    fun missingDistanceRequiresReview() {
        val result = OfferConfidenceEngine.analyze(
            listOf(
                "Nueva oferta",
                "\$18.50",
                "25 min"
            )
        )

        assertEquals(
            OfferReadingStatus.INCOMPLETE_OR_AMBIGUOUS,
            result.status
        )

        assertTrue(result.missingFields.contains("Millas"))
        assertFalse(result.canEvaluateFinancialMetrics)
        assertEquals(66, result.coveragePercent)
    }

    @Test
    fun ambiguousPayoutRequiresReview() {
        val result = OfferConfidenceEngine.analyze(
            listOf(
                "New offer",
                "\$18.50",
                "\$30.00",
                "7.2 mi",
                "25 min"
            )
        )

        assertEquals(
            OfferReadingStatus.INCOMPLETE_OR_AMBIGUOUS,
            result.status
        )

        assertTrue(result.missingFields.contains("Pago"))
        assertFalse(result.canEvaluateFinancialMetrics)
    }

    @Test
    fun pickupIsNotAnOffer() {
        val result = OfferConfidenceEngine.analyze(
            listOf(
                "Orden para",
                "Comenzar retiro",
                "\$18.50",
                "7.2 mi",
                "25 min"
            )
        )

        assertEquals(
            ScreenContextType.STORE_PICKUP,
            result.context
        )

        assertEquals(
            OfferReadingStatus.NOT_OFFER,
            result.status
        )

        assertFalse(result.canEvaluateFinancialMetrics)
    }

    @Test
    fun shoppingItemsDoNotImplyPickup() {
        val result = OfferConfidenceEngine.analyze(
            listOf(
                "Nueva oferta",
                "Shop & Deliver",
                "10 artículos",
                "\$24.00",
                "8 mi",
                "35 min"
            )
        )

        assertEquals(
            ScreenContextType.INCOMING_OFFER,
            result.context
        )

        assertTrue(result.canEvaluateFinancialMetrics)
    }

    @Test
    fun numbersAloneDoNotEstablishOfferContext() {
        val result = OfferConfidenceEngine.analyze(
            listOf(
                "\$18.50",
                "7.2 mi",
                "25 min"
            )
        )

        assertEquals(
            OfferReadingStatus.NOT_OFFER,
            result.status
        )

        assertFalse(result.canEvaluateFinancialMetrics)
    }

    @Test
    fun customerChatIsNotAnOffer() {
        val result = OfferConfidenceEngine.analyze(
            listOf(
                "Escribe un mensaje",
                "\$18.50",
                "7.2 mi"
            )
        )

        assertEquals(
            ScreenContextType.CUSTOMER_CHAT,
            result.context
        )

        assertFalse(result.canEvaluateFinancialMetrics)
    }

    @Test
    fun confirmationHasPriorityOverOfferHeading() {
        val result = OfferConfidenceEngine.analyze(
            listOf(
                "Nueva oferta",
                "Confirmar rechazo",
                "\$18.50",
                "7.2 mi",
                "25 min"
            )
        )

        assertEquals(
            ScreenContextType.DECLINE_CONFIRMATION,
            result.context
        )

        assertFalse(result.canEvaluateFinancialMetrics)
    }
}