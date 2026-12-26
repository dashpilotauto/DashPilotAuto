package com.dashpilotauto.app

import com.dashpilotauto.app.engine.*
import org.junit.Assert.*
import org.junit.Test

class DeliveryStageDetectionEngineTest {

    private fun detect(vararg text: String) =
        DeliveryStageDetectionEngine.detect(text.toList())

    @Test
    fun detectsSevenStages() {
        val cases = mapOf(
            "Llegaste a la tienda" to
                DeliveryObservedStage.ARRIVED_STORE,
            "Pedido en preparacion" to
                DeliveryObservedStage.WAITING_ORDER,
            "Pickup confirmed" to
                DeliveryObservedStage.PICKED_UP,
            "En camino al cliente" to
                DeliveryObservedStage.EN_ROUTE,
            "Access code required" to
                DeliveryObservedStage.ACCESS_NOTICE,
            "Location issue reported" to
                DeliveryObservedStage.LOCATION_ISSUE,
            "Delivery completed" to
                DeliveryObservedStage.DELIVERED
        )

        cases.forEach { (text, expected) ->
            assertEquals(expected, detect(text).stage)
        }
    }

    @Test
    fun recognizesSharedDirectionsVocabularyOnKnownRouteScreens() {
        assertEquals(DeliveryObservedStage.TO_STORE,
            detect("Recoger desde", "Llegué a la tienda", "Navegar").stage)
        assertEquals(DeliveryObservedStage.DELIVERY_CONTEXT,
            detect("Entregar a", "Continuar", "Start navigation").stage)
        assertEquals(DeliveryObservedStage.UNKNOWN, detect("Navegar").stage)
    }

    @Test
    fun acceptsCompositeOrderHeadersAndKnownVariants() {
        fun realDetect(vararg text: String) = DeliveryStageDetectionEngine.detect(text.toList(), realVariants = true)
        assertEquals(DeliveryObservedStage.TO_STORE,
            realDetect("Recoger en\nRestaurante de prueba", "Llegué al restaurante").stage)
        assertEquals(DeliveryObservedStage.ARRIVED_STORE,
            realDetect("Pedido para\nCliente ficticio", "Mensaje", "Escanear el recibo").stage)
        assertEquals(DeliveryObservedStage.DELIVERY_CONTEXT,
            realDetect("Entrega para\nCliente ficticio", "Continuar", "Mensaje").stage)
        assertEquals(DeliveryObservedStage.UNKNOWN,
            realDetect("Pedido para", "Confirm pickup").stage)
    }

    @Test
    fun pickupButtonDoesNotConfirmPickup() {
        assertEquals(
            DeliveryObservedStage.UNKNOWN,
            detect("Confirm pickup").stage
        )
    }

    @Test
    fun deliveryButtonDoesNotConfirmDelivery() {
        assertEquals(
            DeliveryObservedStage.UNKNOWN,
            detect("Complete delivery").stage
        )
    }

    @Test
    fun chatDoesNotProveStage() {
        val result = detect("Message")
        assertTrue(result.chatHint)
        assertEquals(
            DeliveryObservedStage.UNKNOWN,
            result.stage
        )
    }

    @Test
    fun contradictoryStagesAreUnknown() {
        val result = detect(
            "Pickup confirmed",
            "Delivery completed"
        )

        assertTrue(result.ambiguous)

        assertEquals(
            DeliveryObservedStage.UNKNOWN,
            result.stage
        )
    }

    @Test
    fun offerScreenIsNotDelivery() {
        assertEquals(
            DeliveryObservedStage.UNKNOWN,
            detect(
                "Accept",
                "Decline",
                "Pickup confirmed"
            ).stage
        )
    }
}
