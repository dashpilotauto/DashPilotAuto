package com.dashpilotauto.app

import com.dashpilotauto.app.engine.RealScreenProbeEngine
import com.dashpilotauto.app.engine.SmartChatControl
import org.junit.Assert.*
import org.junit.Test

class RealScreenProbeEngineTest {
    private fun probe(vararg labels: String) = RealScreenProbeEngine.inspect(
        labels.map { SmartChatControl(text = it, clickable = true) }, true, false
    )

    @Test fun offer() {
        assertEquals("OFFER", probe("Aceptar", "Rechazar").stage)
    }
    @Test fun storeRoute() {
        val result = probe("Recoger desde", "Llegué a la tienda", "Indicaciones")
        assertEquals("TO_STORE", result.stage)
        assertEquals(1, result.directions)
    }
    @Test fun deliveryContextIsNotArrival() {
        val result = probe("Entregar a Cliente ficticio", "Continuar", "Indicaciones", "Mensaje")
        assertEquals("DELIVERY_CONTEXT", result.stage)
        assertEquals(1, result.chat.entryCount)
    }
    @Test fun privateStringsNotInResult() {
        val result = RealScreenProbeEngine.inspect(listOf(
            SmartChatControl(text = "Cliente Privado 123"),
            SmartChatControl(description = "Mensaje", resourceId = "sample:id/chat_private987", clickable = true),
            SmartChatControl(text = "BORRADOR_PRIVADO", editable = true)
        ), true, true)
        assertFalse(result.toString().contains("Privado"))
        assertFalse(result.toString().contains("private987"))
        assertFalse(result.toString().contains("BORRADOR"))
        assertTrue(result.imeVisible)
        assertTrue("chat" in result.roleTokens)
    }
    @Test fun incompleteTree() {
        val result = RealScreenProbeEngine.inspect(listOf(SmartChatControl(text = "Pedido recogido")), false, false)
        assertTrue(result.ambiguous)
        assertEquals("UNKNOWN", result.stage)
    }
    @Test fun phoneNotChat() {
        assertEquals(0, probe("Llamar").chat.entryCount)
    }
}
