package com.dashpilotauto.app

import com.dashpilotauto.app.engine.*
import org.junit.Assert.*
import org.junit.Test

class RealRecovery18Test {
    @Test fun resumeRequiresExplicitEligibleConfiguration() {
        assertFalse(RealOperationConfig().canArm)
        assertFalse(RealOperationConfig(master = true, route = true, simulatorEnabled = true).canArm)
        assertFalse(RealOperationConfig(master = true, offersRequested = true).canArm)
        assertTrue(RealOperationConfig(master = true, offersRequested = true, fullAdapterOptIn = true).canArm)
        assertFalse(RealOperationConfig(master = true, route = true).routeAllowed)
    }

    @Test fun failedChatOpenCanRetryOnceWithCooldown() {
        val policy = RealChatOpeningPolicy()
        assertTrue(policy.recordOpen("order|recipient|ARRIVAL", 1000))
        assertFalse(policy.canOpen("order|recipient|ARRIVAL", 3499))
        assertTrue(policy.recordOpen("order|recipient|ARRIVAL", 3500))
        assertFalse(policy.canOpen("order|recipient|ARRIVAL", 9000))
        assertTrue(policy.canOpen("other|recipient|ARRIVAL", 9000))
    }

    @Test fun draftOrSendTerminalDoesNotPermitRetry() {
        val policy = RealChatOpeningPolicy()
        assertTrue(policy.recordOpen("A", 1000))
        policy.terminal("A", 1200)
        assertFalse(policy.canOpen("A", 100000))
        assertTrue(policy.canOpen("B", 100000))
    }

    @Test fun explicitOrderSeparatesIdenticalOffers() {
        val a = RealActionEvidence.offerReservationKey("same", listOf("Order ID: DD-12345"))
        val b = RealActionEvidence.offerReservationKey("same", listOf("Order ID: DD-23456"))
        assertNotEquals(a, b)
        assertEquals("same", RealActionEvidence.offerReservationKey("same", emptyList()))
    }

    @Test fun explicitOrderCountCanEstablishSingleVisit() {
        assertTrue(RealActionEvidence.singleVisitVerified(null, 1, false))
        assertTrue(RealActionEvidence.singleVisitVerified(2, null, false))
        assertFalse(RealActionEvidence.singleVisitVerified(null, null, false))
        assertFalse(RealActionEvidence.singleVisitVerified(2, 2, false))
        assertFalse(RealActionEvidence.singleVisitVerified(2, 1, true))
        assertFalse(RealActionEvidence.singleVisitVerified(4, 1, false))
    }

    @Test fun routeKeySeparatesDifferentOrdersAtSameRestaurant() {
        val a = RealRouteReservationPolicy.key("sameDestination", null, listOf("Order ID: DD-12345"))
        val b = RealRouteReservationPolicy.key("sameDestination", null, listOf("Order ID: DD-23456"))
        assertNotEquals(a, b)
        assertEquals("sameDestination", RealRouteReservationPolicy.key("sameDestination", null, emptyList()))
    }

    @Test fun receiptIdPreservedBackAtRestaurantOnlyForSameRecipient() {
        val flow = RealOrderContinuity()
        flow.resolve(OrderIdentityEvidence("dd-12345", "cliente uno"), "RECEIPT_SCAN", 1000)
        assertEquals("dd-12345", flow.resolve(OrderIdentityEvidence(null, "cliente uno"), "ARRIVED_STORE", 2000).orderKey)
        assertEquals("order:dd-12345", flow.routeScope())
        assertNull(flow.resolve(OrderIdentityEvidence(null, "cliente dos"), "ARRIVED_STORE", 3000).orderKey)
        assertNull(flow.routeScope())
    }

    @Test fun explicitArrivalOnDeliveryCardIsNotPickup() {
        val stage = DeliveryStageDetectionEngine.detect(listOf("Entregar a Cliente Uno",
            "Continuar", "Indicaciones", "Mensaje", "Has llegado al destino"), true)
        assertEquals(DeliveryObservedStage.ARRIVED_DESTINATION, stage.stage)
    }

    @Test fun deliveryCardWithoutArrivalIsNotCompletion() {
        val stage = DeliveryStageDetectionEngine.detect(listOf("Entregar a Cliente Uno",
            "Continuar", "Indicaciones", "Mensaje"), true)
        assertEquals(DeliveryObservedStage.DELIVERY_CONTEXT, stage.stage)
    }

    @Test fun navigationTakesPrecedenceOverUnderlyingDeliveryCard() {
        val stage = DeliveryStageDetectionEngine.detect(listOf("Entregar a Cliente Uno",
            "Continuar", "Indicaciones", "Mensaje", "Has llegado al destino",
            "Llegando pronto", "Salir"), true)
        assertEquals(DeliveryObservedStage.NAVIGATION, stage.stage)
    }

    @Test fun protectedReceiptTakesPrecedenceOverArrival() {
        val stage = DeliveryStageDetectionEngine.detect(listOf("Escanear el nombre del cliente",
            "Entregar a Cliente Uno", "Continuar", "Indicaciones", "Has llegado al destino"), true)
        assertEquals(DeliveryObservedStage.RECEIPT_SCAN, stage.stage)
    }

    @Test fun briefObservationGapDoesNotRestartVerifiedStoreWait() {
        val engine = RealDeliveryPreviewEngine()
        val rules = AutoMessageProStage.values().associateWith { AutoMessageStageRule(true, 2, null) }
        val controls = listOf("Orden para Cliente Uno", "Escanear recibo", "Llegaste a tiempo",
            "Mensaje", "Order ID: DD-12345").map { SmartChatControl(text = it, clickable = true) }
        val probe = RealScreenProbeEngine.inspect(controls, true, false)
        fun observe(now: Long) = engine.observe(probe, controls, rules, emptyMap(), true, true,
            true, true, 5, now)
        for (n in 0..15) observe(1000L + n * 20000L)
        assertTrue(observe(302000L).waitingReady)
        assertFalse(observe(340000L).waitingReady)
    }
}
