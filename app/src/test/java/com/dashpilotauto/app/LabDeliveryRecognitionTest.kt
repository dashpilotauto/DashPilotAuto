package com.dashpilotauto.app

import com.dashpilotauto.app.engine.*
import org.junit.Assert.*
import org.junit.Test

class LabDeliveryRecognitionTest {
    private fun ids(vararg values: String) =
        values.map { LabDeliveryRecognition.id(it) }.toSet()

    @Test fun routeStore() {
        assertEquals(DeliveryObservedStage.TO_STORE,
            LabDeliveryRecognition.stage(ids("arrived_store", "directions", "chat_entry"), emptyList()).stage)
    }

    @Test fun routeCustomer() {
        assertEquals(DeliveryObservedStage.DELIVERY_CONTEXT,
            LabDeliveryRecognition.stage(ids("continue_delivery", "directions", "chat_entry"), emptyList()).stage)
    }

    @Test fun arrivalUsesObservedControls() {
        assertEquals(DeliveryObservedStage.ARRIVED_STORE,
            LabDeliveryRecognition.stage(ids("chat_entry", "scan_receipt", "store_problem"), emptyList()).stage)
    }

    @Test fun physicalVerificationAlwaysProtected() {
        val cases = mapOf("receipt_camera" to DeliveryObservedStage.RECEIPT_SCAN,
            "verify_order" to DeliveryObservedStage.DELIVERY_CHECKLIST,
            "real_camera" to DeliveryObservedStage.PHOTO_PENDING,
            "complete_delivery" to DeliveryObservedStage.FINALIZATION_PENDING)
        cases.forEach { (id, stage) ->
            assertEquals(stage, LabDeliveryRecognition.stage(ids(id, "chat_entry"), listOf("access code required")).stage)
        }
    }

    @Test fun chatEntryNotConfusedWithDecorativeLabels() {
        val controls = listOf(
            SmartChatControl(resourceId = LabDeliveryRecognition.id("chat_entry"), clickable = true),
            SmartChatControl(text = "Chat", clickable = true),
            SmartChatControl(resourceId = LabDeliveryRecognition.id("call_customer"), clickable = true)
        )
        val result = LabDeliveryRecognition.chat(controls, "ARRIVED_STORE", true)
        assertEquals(1, result.entryCount)
        assertEquals(SmartChatState.ENTRY_CANDIDATE, result.state)
    }

    @Test fun chatBackIsNotAnEntryAndDisabledSendIsStillRecognized() {
        val controls = listOf(
            SmartChatControl(resourceId = LabDeliveryRecognition.id("chat_back"), clickable = true),
            SmartChatControl(resourceId = LabDeliveryRecognition.id("chat_input"), editable = true),
            SmartChatControl(resourceId = LabDeliveryRecognition.id("send_message"), enabled = false),
            SmartChatControl(text = "Enviar", clickable = true)
        )
        val result = LabDeliveryRecognition.chat(controls, "UNKNOWN", true)
        assertEquals(0, result.entryCount)
        assertEquals(1, result.inputCount)
        assertEquals(1, result.sendCount)
        assertEquals(0, result.enabledSendCount)
        assertEquals(SmartChatState.CHAT_CANDIDATE, result.state)
    }

    @Test fun incompleteTreeOrDuplicateTargetIsAmbiguous() {
        val control = SmartChatControl(resourceId = LabDeliveryRecognition.id("chat_entry"), clickable = true)
        assertEquals(SmartChatState.AMBIGUOUS, LabDeliveryRecognition.chat(listOf(control), "UNKNOWN", false).state)
        assertEquals(SmartChatState.AMBIGUOUS, LabDeliveryRecognition.chat(listOf(control, control), "UNKNOWN", true).state)
    }

    @Test fun incidentRequiresExplicitEvidenceAndConflictsBlock() {
        val route = ids("chat_entry", "continue_delivery", "directions")
        assertEquals(DeliveryObservedStage.DELIVERY_CONTEXT,
            LabDeliveryRecognition.stage(route, listOf("access code required")).stage)
        val arrival = listOf("Entrega para", "Chat con el cliente", "Déjalo en la puerta", "Confirmar")
        assertEquals(DeliveryObservedStage.ARRIVED_DESTINATION,
            LabDeliveryRecognition.stage(emptySet(), arrival + "Código de portón: 1234").stage)
        assertEquals(DeliveryObservedStage.ACCESS_NOTICE,
            LabDeliveryRecognition.stage(emptySet(), arrival + "Se requiere código de acceso").stage)
        assertEquals(DeliveryObservedStage.LOCATION_ISSUE,
            LabDeliveryRecognition.stage(emptySet(), arrival + "Problema de ubicación reportado").stage)
        assertTrue(LabDeliveryRecognition.stage(emptySet(),
            arrival + listOf("access code required", "location issue reported")).ambiguous)
    }

    @Test fun noIncidentMessageOnUnknownOrNavigationScreen() {
        listOf(listOf("Chat con el cliente"), listOf("Salir", "10 min", "3.4 mi")).forEach { lines ->
            val stage = LabDeliveryRecognition.stage(emptySet(), lines + "gate code required").stage
            assertFalse(stage == DeliveryObservedStage.ACCESS_NOTICE ||
                stage == DeliveryObservedStage.LOCATION_ISSUE)
        }
    }

    @Test fun resolveIncidentRestoresFinalMessageWindow() {
        val arrival = listOf("Entrega para", "Chat con el cliente", "Déjalo en la puerta", "Confirmar")
        val problem = LabDeliveryRecognition.stage(emptySet(), arrival + "location issue reported")
        assertFalse(LabDeliveryRecognition.isFinalMessageWindow(problem.stage.name))
        assertTrue(LabDeliveryRecognition.isFinalMessageWindow(
            LabDeliveryRecognition.stage(emptySet(), arrival).stage.name))
    }

    @Test fun realPackageIdsDoNotMatchLab() {
        val real = SmartChatControl(resourceId = "com.doordash.driverapp:id/chat_entry", clickable = true)
        assertEquals(SmartChatState.UNKNOWN, LabDeliveryRecognition.chat(listOf(real), "UNKNOWN", true).state)
    }

    @Test fun defaultMessagesAreValidPlainText() {
        AutoMessageProStage.values().forEach {
            val body = LabDeliveryRecognition.defaultBody(it)
            assertTrue(body.isNotBlank() && body.length <= 500 && '{' !in body && '}' !in body)
        }
    }

    @Test fun restoredSimulatorStoreArrival() {
        val lines = listOf("Volver", "Orden para", "Cliente de prueba",
            "Artículos de la orden (DD-12345)", "Chat con el cliente", "Comenzar retiro")
        assertEquals(DeliveryObservedStage.ARRIVED_STORE,
            LabDeliveryRecognition.stage(emptySet(), lines).stage)
    }

    @Test fun restoredSimulatorCustomerRoute() {
        val lines = listOf("Para entregar antes de...", "Entrega para",
            "Cliente de prueba", "Indicaciones", "Llegué al destinatario", "Chat con el cliente")
        assertEquals(DeliveryObservedStage.DELIVERY_CONTEXT,
            LabDeliveryRecognition.stage(emptySet(), lines).stage)
    }

    @Test fun restoredSimulatorStoreRouteIsNotArrival() {
        val lines = listOf("Recoger desde", "Restaurante de prueba", "Indicaciones",
            "Llegué a la tienda", "Chat con el cliente")
        assertEquals(DeliveryObservedStage.TO_STORE,
            LabDeliveryRecognition.stage(emptySet(), lines).stage)
    }

    @Test fun restoredSimulatorReceiptAndPickupVerificationProtected() {
        listOf("Tomar foto del recibo", "Confirmar para llevar").forEach { label ->
            assertEquals(DeliveryObservedStage.RECEIPT_SCAN,
                LabDeliveryRecognition.stage(emptySet(), listOf(label, "Volver")).stage)
        }
    }

    @Test fun restoredSimulatorNavigationAndCustomerArrival() {
        assertEquals(DeliveryObservedStage.NAVIGATION,
            LabDeliveryRecognition.stage(emptySet(), listOf("Salir", "10 min", "3.4 mi")).stage)
        assertEquals(DeliveryObservedStage.ARRIVED_DESTINATION,
            LabDeliveryRecognition.stage(emptySet(), listOf("Entrega para",
                "Chat con el cliente", "Déjalo en la puerta", "Confirmar")).stage)
    }

    @Test fun restoredSimulatorChatLabelsAndIdle() {
        assertTrue("chat con el cliente" in LabDeliveryRecognition.semanticLabels("chat_entry"))
        assertTrue("escribir mensaje al cliente" in LabDeliveryRecognition.semanticLabels("chat_input"))
        assertTrue("volver" in LabDeliveryRecognition.semanticLabels("chat_back"))
        assertFalse("volver" in LabDeliveryRecognition.semanticLabels("chat_entry"))
        assertTrue(LabDeliveryRecognition.isPlaceholder("Escribe un mensaje al cliente..."))
        assertTrue(LabDeliveryRecognition.isIdle(listOf("Lanzar orden ahora", "Buscando ofertas.")))
        assertFalse(LabDeliveryRecognition.isIdle(listOf("Buscando ofertas.")))
        assertEquals(DeliveryObservedStage.UNKNOWN,
            LabDeliveryRecognition.stage(emptySet(), listOf("Escribir mensaje al cliente", "Enviar", "Volver")).stage)
    }

    @Test fun finalMessageOnlyAtConfirmedDestinationBeforeClose() {
        val arrival = LabDeliveryRecognition.stage(emptySet(), listOf(
            "Entrega para", "Cliente de prueba", "Chat con el cliente",
            "Déjalo en la puerta", "Confirmar"))
        assertEquals(DeliveryObservedStage.ARRIVED_DESTINATION, arrival.stage)
        assertFalse(arrival.ambiguous)
        assertTrue(LabDeliveryRecognition.isFinalMessageWindow(arrival.stage.name))
        DeliveryObservedStage.values().filter { it != DeliveryObservedStage.ARRIVED_DESTINATION }.forEach {
            assertFalse("Unexpected final message for $it",
                LabDeliveryRecognition.isFinalMessageWindow(it.name))
        }
    }

    @Test fun routeExitDoesNotProveArrival() {
        val route = LabDeliveryRecognition.stage(emptySet(), listOf(
            "Entrega para", "Cliente de prueba", "Indicaciones",
            "Llegué al destinatario", "Chat con el cliente"))
        assertEquals(DeliveryObservedStage.DELIVERY_CONTEXT, route.stage)
        assertFalse(LabDeliveryRecognition.isFinalMessageWindow(route.stage.name))
    }

    @Test fun protectedFinalizationDoesNotTriggerMessage() {
        val photo = LabDeliveryRecognition.stage(emptySet(), listOf("Completar entrega", "Tomar foto"))
        assertEquals(DeliveryObservedStage.FINALIZATION_PENDING, photo.stage)
        assertFalse(LabDeliveryRecognition.isFinalMessageWindow(photo.stage.name))
    }

    @Test fun finalDefaultMessageDoesNotClaimDeliveryCompletion() {
        val body = LabDeliveryRecognition.defaultBody(AutoMessageProStage.COMPLETED)
        assertTrue(body.contains("llegue", ignoreCase = true))
        assertFalse(body.contains("entregado", ignoreCase = true))
    }
}
