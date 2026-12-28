package com.dashpilotauto.app
import com.dashpilotauto.app.engine.*
import org.junit.Test
import org.junit.Assert.*

class RealMessageVisibility2086Test {
    @Test fun onlyExplicitOutgoingCounts() {
        val body = "Hola, ya llegué."
        assertEquals(0, RealMessageVisibility.explicitOutgoingCount(listOf(body, "Cliente: $body", "Texto $body"), body))
        assertEquals(1, RealMessageVisibility.explicitOutgoingCount(listOf("Tú: $body", body), body))
    }
    @Test fun firstNameAndMessageMentionDoNotVerifyChat() {
        val f = RealOrderContinuity()
        val id = OrderIdentityEvidence("dd-12345", "cliente uno")
        assertFalse(f.conversationMatches(id, listOf("Chat con Cliente Dos", "Cliente Uno")))
        assertFalse(f.conversationMatches(id, listOf("Cliente", "Hola cliente uno")))
        assertTrue(f.conversationMatches(id, listOf("Chat con Cliente Uno", "Order ID: DD-12345")))
    }
}
