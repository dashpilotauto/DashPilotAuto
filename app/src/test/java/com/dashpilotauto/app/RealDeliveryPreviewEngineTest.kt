package com.dashpilotauto.app

import com.dashpilotauto.app.engine.*
import org.junit.Assert.*
import org.junit.Test

class RealDeliveryPreviewEngineTest {
    private val engine = RealDeliveryPreviewEngine()
    private val rules = AutoMessageProStage.values().associateWith { AutoMessageStageRule(true, 2, 1L) }
    private val templates = AutoMessageProStage.values().associateWith { "Mensaje de prueba" }
    private fun observe(vararg labels: String, now: Long = 1000L, complete: Boolean = true,
                        master: Boolean = true, ime: Boolean = false): RealDeliveryPreview {
        val nodes = labels.map { SmartChatControl(text = it, clickable = true) }
        val probe = RealScreenProbeEngine.inspect(nodes, complete, ime)
        return engine.observe(probe, nodes, rules, templates, master, true, true, true, 5, now)
    }

    @Test fun noActiveOrder() {
        val result = observe("Dash ahora")
        assertNull(result.candidate)
        assertFalse(result.routeReady)
        assertEquals("UNVERIFIED", result.identity)
    }
    @Test fun offerDoesNotProduceActions() {
        val result = observe("Aceptar", "Rechazar", "Indicaciones")
        assertNull(result.candidate)
        assertFalse(result.routeReady)
    }
    @Test fun routeCandidateWithOneAddress() {
        val result = observe("Recoger desde", "Llegué a la tienda", "Indicaciones", "123 Main Street")
        assertEquals("TO_STORE", result.routeLeg)
        assertTrue(result.routeReady)
        assertTrue(result.reason.startsWith("SOLO OBSERVACION"))
    }
    @Test fun twoAddressesBlockRoute() {
        assertFalse(observe("Recoger desde", "Llegué a la tienda", "Indicaciones",
            "123 Main Street", "456 Oak Avenue").routeReady)
    }
    @Test fun identityNeedsOrderId() {
        val result = observe("Orden para Cliente Uno", "Llegaste a tiempo", "Escanear recibo", "Mensaje")
        assertEquals(AutoMessageProStage.ARRIVAL, result.candidate)
        assertEquals("UNVERIFIED", result.identity)
    }
    @Test fun identityConflictAndSeparation() {
        fun order(id: String, name: String, now: Long) =
            observe("Orden para $name", "Llegaste a tiempo", "Escanear recibo", "Mensaje",
                "Order ID: $id", now = now)
        assertEquals("IDENTIFIED", order("DD-12345", "Cliente Uno", 1000).identity)
        assertEquals(2, order("DD-23456", "Cliente Dos", 2000).sessions)
        assertEquals("CONFLICT", order("DD-12345", "Cliente Tres", 3000).identity)
    }
    @Test fun waitingRequiresContinuousObservation() {
        fun order(now: Long) = observe("Orden para Cliente Uno", "Llegaste a tiempo",
            "Escanear recibo", "Mensaje", "Order ID: DD-12345", now = now)
        var result = order(1000)
        for (n in 1..100) result = order(1000 + n * 3000L)
        assertTrue(result.waitingReady)
        assertEquals(AutoMessageProStage.WAITING, result.candidate)
        engine.interrupt()
        assertFalse(order(305000).waitingReady)
    }
    @Test fun noCompletionFromDeliveryContext() {
        val result = observe("Entregar a Cliente Uno", "Continuar", "Indicaciones", "Mensaje")
        assertEquals(AutoMessageProStage.PICKUP, result.candidate)
        assertNotEquals(AutoMessageProStage.COMPLETED, result.candidate)
    }
    @Test fun finalScreenAndIncompleteTreeProtected() {
        assertNull(observe("Verificar que sea la orden correcta", "Completar entrega").candidate)
        assertNull(observe("Pedido recogido", complete = false).candidate)
    }
    @Test fun noCandidateWhenKeyboardVisible() {
        assertNull(observe("Pedido recogido", ime = true).candidate)
    }
    @Test fun noPrivateDataInPreview() {
        val result = observe("Orden para Cliente Privado", "Llegaste a tiempo", "Escanear recibo",
            "Order ID: DD-98765", "Mensaje")
        assertFalse(result.toString().contains("Cliente Privado"))
        assertFalse(result.toString().contains("DD-98765"))
        assertFalse(result.toString().contains("Mensaje de prueba"))
    }
    @Test fun disabledMasterReported() {
        val result = observe("Orden para Cliente Uno", "Llegaste a tiempo", "Escanear recibo", master = false)
        assertTrue(result.reason.contains("Mensajes desactivados"))
    }
}
