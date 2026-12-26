package com.dashpilotauto.app

import com.dashpilotauto.app.engine.*
import org.junit.Assert.*
import org.junit.Test

class RealFlow17Test {
    @Test fun singleAcceptedVisitCanLinkRecipientAfterStoreScreen() {
        val flow = RealOrderContinuity()
        flow.accepted("offer-1", true, 1000L)
        val raw = OrderIdentityEvidence(null, "cliente uno")
        assertNull(flow.resolve(raw, "ARRIVED_STORE", 1100L).orderKey)
        flow.resolve(OrderIdentityEvidence(null, null), "TO_STORE", 1200L)
        val linked = flow.resolve(raw, "ARRIVED_STORE", 1300L)
        assertEquals("visit:offer-1", linked.orderKey)
        assertTrue(flow.conversationMatches(linked, listOf("Chat con Cliente Uno")))
        assertFalse(flow.conversationMatches(linked, listOf("Chat con Cliente Dos")))
        assertFalse(flow.conversationMatches(linked, listOf("Chat con Cliente Uno", "Order ID: DD-99999")))
    }
    @Test fun stackedOrUnknownVisitDoesNotInventIdentity() {
        val flow = RealOrderContinuity()
        flow.accepted("offer-2", false, 1000L)
        flow.resolve(OrderIdentityEvidence(null, null), "TO_STORE", 1200L)
        assertNull(flow.resolve(OrderIdentityEvidence(null, "cliente uno"), "ARRIVED_STORE", 1300L).orderKey)
    }
    @Test fun receiptIdCanCarryOnlyToSameRecipient() {
        val flow = RealOrderContinuity()
        flow.resolve(OrderIdentityEvidence("dd-12345", "cliente uno"), "RECEIPT_SCAN", 1000L)
        assertEquals("dd-12345", flow.resolve(OrderIdentityEvidence(null, "cliente uno"), "DELIVERY_CONTEXT", 2000L).orderKey)
        assertNull(flow.resolve(OrderIdentityEvidence(null, "cliente dos"), "DELIVERY_CONTEXT", 3000L).orderKey)
        assertNull(flow.resolve(OrderIdentityEvidence(null, "cliente uno"), "DELIVERY_CONTEXT", 4000L).orderKey)
    }
    @Test fun conflictingChatIdsAreNotAccepted() {
        val evidence = OrderIdentityEvidence("dd-12345", "cliente uno")
        val flow = RealOrderContinuity()
        assertFalse(flow.conversationMatches(evidence, listOf("Chat con Cliente Uno", "Order ID: DD-12345", "Order ID: DD-45678")))
        assertTrue(flow.conversationMatches(evidence, listOf("Chat con Cliente Uno", "Order ID: DD-12345")))
    }
    @Test fun roleIdsAreSpecific() {
        assertTrue(RealButtonSemantics.isEntryId("com.doordash.driverapp:id/customerChatButton"))
        assertTrue(RealButtonSemantics.isSendId("com.doordash.driverapp:id/send_button"))
        assertFalse(RealButtonSemantics.isEntryId("com.doordash.driverapp:id/message_list"))
        assertFalse(RealButtonSemantics.isSendId("com.doordash.driverapp:id/resend_receipt"))
    }
    @Test fun protectedScreenAndAdditionalPickupLabel() {
        assertEquals(DeliveryObservedStage.ARRIVED_STORE, DeliveryStageDetectionEngine.detect(
            listOf("Orden para Cliente Uno", "Confirmar pedido", "Llegaste a tiempo"), true).stage)
        assertEquals(DeliveryObservedStage.RECEIPT_SCAN, DeliveryStageDetectionEngine.detect(
            listOf("Escanear el nombre del cliente", "Orden para Cliente Uno", "Confirmar pedido"), true).stage)
    }
    @Test fun directionalSuffixAddressAccepted() {
        assertNotNull(RouteLaunchProEngine.createPlan("TO_STORE",
            listOf("Indicaciones", "123 Main St NE")))
        assertNull(RouteLaunchProEngine.createPlan("TO_STORE",
            listOf("Indicaciones", "123 Main St NE", "321 Oak Ave")))
    }
    @Test fun secondRejectionNeedsDialogContext() {
        assertTrue(RealRejectConfirmation.dialog(listOf("¿Estás seguro de rechazar esta entrega?", "Rechazar", "Cancelar")))
        assertFalse(RealRejectConfirmation.dialog(listOf("Rechazar", "Aceptar")))
    }
}
