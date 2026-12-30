package com.dashpilotauto.app

import com.dashpilotauto.app.engine.RealButtonSemantics
import com.dashpilotauto.app.engine.RouteLaunchProEngine
import com.dashpilotauto.app.engine.RouteLegPro
import com.dashpilotauto.app.service.AutoclickVisualAndRouteGuard
import com.dashpilotauto.app.service.AutomationLiveStep
import com.dashpilotauto.app.service.TapActionType
import org.junit.Assert.*
import org.junit.Test

class AutoclickVisualAndRouteGuardTest {

    @Test
    fun humanTouchPausesTemporarilyWithoutCanceling() {
        AutoclickVisualAndRouteGuard.resetForTests()
        AutoclickVisualAndRouteGuard.registerHumanTouch(nowElapsedMs = 10_000L)
        assertTrue(AutoclickVisualAndRouteGuard.isPausedByHumanTouch(nowElapsedMs = 12_000L))
        assertEquals(AutomationLiveStep.PAUSED_BY_HUMAN_TOUCH, AutoclickVisualAndRouteGuard.liveStep.value)
        assertFalse(AutoclickVisualAndRouteGuard.isPausedByHumanTouch(nowElapsedMs = 14_000L))
    }

    @Test
    fun routeNavigationDetectionAndRealDoorDashPlanFallback() {
        AutoclickVisualAndRouteGuard.resetForTests()
        assertTrue(AutoclickVisualAndRouteGuard.isDoorDashNavigationActive(listOf("Salir", "23 mph", "hacia N Plano Rd")))
        assertFalse(AutoclickVisualAndRouteGuard.isDoorDashNavigationActive(listOf("Recoger desde Sonic", "Indicaciones")))

        val storePlan = RouteLaunchProEngine.createRealDoorDashPlan(
            "TO_STORE",
            listOf("Recoger desde Sonic Drive-In", "Indicaciones", "Llegué a la tienda")
        )
        assertNotNull(storePlan)
        assertEquals(RouteLegPro.TO_STORE, storePlan?.leg)

        val custPlan = RouteLaunchProEngine.createRealDoorDashPlan(
            "DELIVERY_CONTEXT",
            listOf("Entregar a Adam B", "Indicaciones", "Mensaje")
        )
        assertNotNull(custPlan)
        assertEquals(RouteLegPro.TO_CUSTOMER, custPlan?.leg)

        // Navegación activa no debe volver a generar plan de ruta
        val activeNavPlan = RouteLaunchProEngine.createRealDoorDashPlan(
            "TO_STORE",
            listOf("Recoger desde Sonic", "Indicaciones", "Salir", "28 mph")
        )
        assertNull(activeNavPlan)
    }

    @Test
    fun realAcceptVariantsAndColorResolution() {
        assertTrue(RealButtonSemantics.isAccept("Aceptar"))
        assertTrue(RealButtonSemantics.isAccept("Aceptar 0:34"))
        assertTrue(RealButtonSemantics.isAccept("Aceptar 34s"))
        assertTrue(RealButtonSemantics.isAccept("Aceptar (34)"))
        assertNotEquals(
            AutoclickVisualAndRouteGuard.resolveColorFor(TapActionType.ACCEPT),
            AutoclickVisualAndRouteGuard.resolveColorFor(TapActionType.REJECT)
        )
    }

    @Test
    fun realMessageVisibilityAndLabDirectionsDetection() {
        val sent = com.dashpilotauto.app.engine.RealMessageVisibility.outgoingOrSentInChatCount(
            listOf("Hola, ya llegue al restaurante."),
            "Hola, ya llegue al restaurante."
        )
        assertEquals(1, sent)

        val simStoreStage = com.dashpilotauto.app.engine.LabDeliveryRecognition.stage(
            setOf(com.dashpilotauto.app.engine.LabDeliveryRecognition.id("directions")),
            listOf("Recoger desde Sonic Drive-In", "Indicaciones")
        )
        assertEquals(com.dashpilotauto.app.engine.DeliveryObservedStage.TO_STORE, simStoreStage.stage)

        val simCustStage = com.dashpilotauto.app.engine.LabDeliveryRecognition.stage(
            setOf(com.dashpilotauto.app.engine.LabDeliveryRecognition.id("directions")),
            listOf("Entregar a Adam B", "Indicaciones")
        )
        assertEquals(com.dashpilotauto.app.engine.DeliveryObservedStage.DELIVERY_CONTEXT, simCustStage.stage)
    }

    @Test
    fun popupDismissProtectsPickupAndDeliveryScreens() {
        assertTrue(
            com.dashpilotauto.app.engine.PopupDismissEngine.isProtectedWorkflowScreen(
                listOf("Cerrar", "Pasos para el retiro", "1", "Tomar foto del recibo", "Sin recibo")
            )
        )
        assertTrue(
            com.dashpilotauto.app.engine.PopupDismissEngine.isProtectedWorkflowScreen(
                listOf("Cerrar", "Verificar artículos para Kevin P", "Continuar")
            )
        )
        assertTrue(
            com.dashpilotauto.app.engine.PopupDismissEngine.isProtectedWorkflowScreen(
                listOf("Cerrar", "Dejarla en la puerta", "Tomar foto")
            )
        )
        assertFalse(
            com.dashpilotauto.app.engine.PopupDismissEngine.isProtectedWorkflowScreen(
                listOf("Activa notificaciones promocionales", "Ahora no")
            )
        )
    }

    @Test
    fun multiStoreAndMultiCustomerContinuityAndFinalMessage() {
        AutoclickVisualAndRouteGuard.resetForTests()
        val continuity = com.dashpilotauto.app.engine.RealOrderContinuity()
        continuity.accepted("stack-2stores-2cust", single = false, now = 1000L, verifiedStoreScreen = true)

        // Tienda 1 y Tienda 2 generan planes de ruta distintos
        val store1 = com.dashpilotauto.app.engine.RouteLaunchProEngine.createRealDoorDashPlan(
            "TO_STORE", listOf("Recoger desde Sonic Drive-In", "Indicaciones")
        )
        val store2 = com.dashpilotauto.app.engine.RouteLaunchProEngine.createRealDoorDashPlan(
            "TO_STORE", listOf("Recoger desde Chick-fil-A", "Indicaciones")
        )
        assertNotNull(store1)
        assertNotNull(store2)
        assertNotEquals(store1?.destinationKey, store2?.destinationKey)

        // Cliente 1 y Cliente 2 mantienen identidades independientes dentro del mismo stack
        val idCust1 = continuity.resolveMultiStop(
            com.dashpilotauto.app.engine.OrderIdentityEvidence(null, "Adam B"),
            "ARRIVED_STORE", 5000L
        )
        val idCust2 = continuity.resolveMultiStop(
            com.dashpilotauto.app.engine.OrderIdentityEvidence(null, "Evelyn F"),
            "ARRIVED_STORE", 7000L
        )
        assertNotNull(idCust1.orderKey)
        assertNotNull(idCust2.orderKey)
        assertNotEquals(idCust1.orderKey, idCust2.orderKey)

        // Navegación al Cliente 1 -> al salir de indicaciones se marca listo para mensaje final COMPLETED sin repetir
        assertFalse(AutoclickVisualAndRouteGuard.hasCustomerNavigated("Adam B"))
        AutoclickVisualAndRouteGuard.markCustomerNavigated("Adam B")
        assertTrue(AutoclickVisualAndRouteGuard.hasCustomerNavigated("Adam B"))
        assertFalse(AutoclickVisualAndRouteGuard.hasCustomerNavigated("Evelyn F"))

        assertTrue(AutoclickVisualAndRouteGuard.markStageMessageSent("Adam B", "COMPLETED"))
        assertFalse(AutoclickVisualAndRouteGuard.markStageMessageSent("Adam B", "COMPLETED"))
        assertTrue(AutoclickVisualAndRouteGuard.markStageMessageSent("Evelyn F", "COMPLETED"))
    }

    @Test
    fun twoLineStoreDetectionAndSameStoreMultiCustomerAndManualSession() {
        AutoclickVisualAndRouteGuard.resetForTests()

        // 1. Tienda 1 y Tienda 2 con "Recoger desde" en 2 líneas y SIN "Llegué a la tienda"
        val store1Texts = listOf("Recoger desde", "Sonic Drive-In", "3400 N Plano Rd", "Indicaciones", "Indicaciones")
        val store2Texts = listOf("Recoger desde", "Chick-fil-A", "2201 N Central Expy", "Indicaciones", "Indicaciones")
        assertEquals(
            com.dashpilotauto.app.engine.DeliveryObservedStage.TO_STORE,
            com.dashpilotauto.app.engine.DeliveryStageDetectionEngine.detect(store1Texts, realVariants = true).stage
        )
        assertEquals(
            com.dashpilotauto.app.engine.DeliveryObservedStage.TO_STORE,
            com.dashpilotauto.app.engine.DeliveryStageDetectionEngine.detect(store2Texts, realVariants = true).stage
        )
        val plan1 = com.dashpilotauto.app.engine.RouteLaunchProEngine.createRealDoorDashPlan("TO_STORE", store1Texts)
        val plan2 = com.dashpilotauto.app.engine.RouteLaunchProEngine.createRealDoorDashPlan("TO_STORE", store2Texts)
        assertNotNull(plan1)
        assertNotNull(plan2)
        assertNotEquals(plan1?.destinationKey, plan2?.destinationKey)

        // 2. En la tienda con "Comenzar retiro" -> ARRIVED_STORE
        val atStoreTexts = listOf("Orden para", "Adam B", "Mensaje", "Comenzar retiro")
        assertEquals(
            com.dashpilotauto.app.engine.DeliveryObservedStage.ARRIVED_STORE,
            com.dashpilotauto.app.engine.DeliveryStageDetectionEngine.detect(atStoreTexts, realVariants = true).stage
        )

        // 3. Camino al cliente con "Indicaciones" (antes de "Continuar") -> DELIVERY_CONTEXT
        val custTexts = listOf("Entregar a Evelyn F", "Llamar", "Mensaje", "Indicaciones")
        assertEquals(
            com.dashpilotauto.app.engine.DeliveryObservedStage.DELIVERY_CONTEXT,
            com.dashpilotauto.app.engine.DeliveryStageDetectionEngine.detect(custTexts, realVariants = true).stage
        )

        // 4. Dos clientes en la misma tienda sin aceptación automática (orden aceptada manual)
        val continuity = com.dashpilotauto.app.engine.RealOrderContinuity()
        val c1 = continuity.resolveMultiStop(com.dashpilotauto.app.engine.OrderIdentityEvidence(null, "adam b"), "ARRIVED_STORE", 2000L)
        val c2 = continuity.resolveMultiStop(com.dashpilotauto.app.engine.OrderIdentityEvidence(null, "evelyn f"), "ARRIVED_STORE", 3000L)
        assertEquals("session:adam b", c1.orderKey)
        assertEquals("session:evelyn f", c2.orderKey)
        assertTrue(continuity.conversationMatches(c1, listOf("Adam B", "Escribe un mensaje")))
        assertTrue(continuity.conversationMatches(c2, listOf("Evelyn F", "Escribe un mensaje")))
        assertFalse(continuity.conversationMatches(c1, listOf("Evelyn F", "Escribe un mensaje")))

        // 5. LabOrderLedger.selectStop permite 2 tiendas / 2 clientes en el mismo stack
        val ledger = com.dashpilotauto.app.engine.LabOrderLedger()
        assertTrue(ledger.selectStop(com.dashpilotauto.app.engine.LabOrderIdentity("DD-48219", "Adam B", "Sonic")))
        assertTrue(ledger.selectStop(com.dashpilotauto.app.engine.LabOrderIdentity("DD-48219", "Evelyn F", "Chick-fil-A")))
    }

    @Test
    fun labPersistentHistorySupportsMultiStoreStopsAndNavigationRecognition() {
        val storeMap = mutableMapOf<String, String>()
        val backend = object : com.dashpilotauto.app.engine.LabHistoryBackend {
            override fun read(key: String): String? = storeMap[key]
            override fun commit(key: String, value: String): Boolean {
                storeMap[key] = value
                return true
            }
        }
        val history = com.dashpilotauto.app.engine.LabPersistentHistory(backend)
        val stop1 = com.dashpilotauto.app.engine.LabOrderIdentity("DD-62568", "Adam B", "Sonic Drive-In")
        val stop2 = com.dashpilotauto.app.engine.LabOrderIdentity("DD-62568", "Evelyn F", "Chick-fil-A")

        // Parada 1: abre y reserva ruta a Tienda 1 + mensaje ARRIVAL
        assertNotNull(history.openStop(stop1))
        assertTrue(history.recordStop(stop1, history.routeAction("TO_STORE"), com.dashpilotauto.app.engine.LabHistoryEvent.RESERVED, 1000L))
        assertTrue(history.recordStop(stop1, history.messageAction(com.dashpilotauto.app.engine.AutoMessageProStage.ARRIVAL), com.dashpilotauto.app.engine.LabHistoryEvent.RESERVED, 1500L))

        // Parada 2 bajo el mismo DD-62568: NO se bloquea y tiene sus rutas/mensajes limpios
        val snap2 = history.openStop(stop2)
        assertNotNull(snap2)
        assertTrue(snap2!!.routeAttempts.isEmpty())
        assertTrue(snap2.messageAttempts.isEmpty())
        assertTrue(history.recordStop(stop2, history.routeAction("TO_STORE"), com.dashpilotauto.app.engine.LabHistoryEvent.RESERVED, 2000L))

        // Reabrir Parada 1 conserva sus registros y bloquea duplicados
        val snap1Again = history.openStop(stop1)
        assertNotNull(snap1Again)
        assertTrue("TO_STORE" in snap1Again!!.routeAttempts)
        assertTrue(com.dashpilotauto.app.engine.AutoMessageProStage.ARRIVAL in snap1Again.messageAttempts)

        // Navegación real con exit_navigation o formato "3.4 mi • 4:25 PM" + "30 mph"
        val navById = com.dashpilotauto.app.engine.LabDeliveryRecognition.stage(
            setOf(com.dashpilotauto.app.engine.LabDeliveryRecognition.id("exit_navigation")),
            listOf("hacia 3400 N Plano Rd", "30", "mph", "6 min", "3.4 mi • 4:25 PM", "Salir")
        )
        assertEquals(com.dashpilotauto.app.engine.DeliveryObservedStage.NAVIGATION, navById.stage)
    }
}
