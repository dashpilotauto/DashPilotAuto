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
}
