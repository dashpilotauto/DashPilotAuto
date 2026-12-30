package com.dashpilotauto.app

import com.dashpilotauto.app.service.AutoclickVisualAndRouteGuard
import com.dashpilotauto.app.service.AutomationLiveStep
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
    fun routeNavigationDetectionAndNoRepeatGuard() {
        AutoclickVisualAndRouteGuard.resetForTests()
        assertTrue(AutoclickVisualAndRouteGuard.isDoorDashNavigationActive(listOf("Salir", "23 mph", "hacia N Plano Rd")))
        assertFalse(AutoclickVisualAndRouteGuard.isDoorDashNavigationActive(listOf("Recoger desde Sonic", "Indicaciones")))

        assertFalse(AutoclickVisualAndRouteGuard.hasRouteAlreadyStarted("ord-99", "store", "Sonic"))
        AutoclickVisualAndRouteGuard.markRouteStarted("ord-99", "store", "Sonic")
        assertTrue(AutoclickVisualAndRouteGuard.hasRouteAlreadyStarted("ord-99", "store", "Sonic"))
        assertFalse(AutoclickVisualAndRouteGuard.hasRouteAlreadyStarted("ord-99", "customer", "Adam B"))
    }
}
