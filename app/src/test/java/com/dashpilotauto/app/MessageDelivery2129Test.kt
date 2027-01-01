package com.dashpilotauto.app

import com.dashpilotauto.app.data.DynamicMessageResolver
import com.dashpilotauto.app.engine.RealMessageVisibility
import org.junit.Assert.*
import org.junit.Test

class MessageDelivery2129Test {
    private fun text(body: String, store: String? = null) = DynamicMessageResolver.resolve(body, true, "Ashley B", store)

    @Test fun unknownStoreStillReadsAsASentence() {
        assertEquals("Hola Ashley, ya llegué al restaurante y estoy esperando tu orden.",
            text("Hola {cliente}, ya llegué a {tienda} y estoy esperando tu orden."))
        assertEquals("Ya recogí tu pedido en el restaurante y voy en camino.", text("Ya recogí tu pedido en {tienda} y voy en camino."))
        assertEquals("I arrived at the restaurant.", text("I arrived at {tienda}."))
        assertEquals("Ya llegué a Chipotle.", text("Ya llegué a {tienda}.", "Chipotle"))
    }

    private val body = "Hola Ashley, ya llegué."
    @Test fun draftThatBecomesABubbleIsSent() {
        assertTrue(RealMessageVisibility.appearedAfterSend(0, listOf("Ashley B", body, "04:53 PM", "Enviar"), body))
        assertTrue(RealMessageVisibility.appearedAfterSend(0, listOf("$body 04:53 PM"), body))
    }
    @Test fun historyFailureOrNoSendIsNotEvidence() {
        assertFalse(RealMessageVisibility.appearedAfterSend(-1, listOf(body), body))
        assertFalse(RealMessageVisibility.appearedAfterSend(1, listOf(body), body))
        assertFalse(RealMessageVisibility.appearedAfterSend(0, listOf("Ashley B", "Enviar"), body))
        listOf("No enviado", "Not delivered", "Error al enviar el mensaje", "Tap to retry", "No se pudo enviar").forEach {
            assertFalse(it, RealMessageVisibility.appearedAfterSend(0, listOf(body, it), body))
        }
    }
}
