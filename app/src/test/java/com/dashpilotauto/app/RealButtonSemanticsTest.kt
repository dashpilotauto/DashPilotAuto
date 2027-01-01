package com.dashpilotauto.app

import com.dashpilotauto.app.engine.RealButtonSemantics
import org.junit.Assert.*
import org.junit.Test

class RealButtonSemanticsTest {
    private data class Node(val id: Int, val label: String = "", val clickable: Boolean = false, val parentId: Int? = null)

    private fun targets(nodes: List<Node>, role: (String) -> Boolean) =
        RealButtonSemantics.targets(nodes, { role(it.label) },
            { n -> nodes.firstOrNull { it.id == n.parentId } }, { it.clickable })

    @Test fun chatRolesDoNotCrossEntryAndSend() {
        val shared = listOf("Enviar mensaje")
        assertTrue(RealButtonSemantics.chatRoleMatches(shared, "chat_icon", false, true))
        assertFalse(RealButtonSemantics.chatRoleMatches(shared, "chat_icon", true, false))
        assertTrue(RealButtonSemantics.chatRoleMatches(shared, "send_button", true, false))
        assertFalse(RealButtonSemantics.chatRoleMatches(shared, "send_button", false, true))
        assertTrue(RealButtonSemantics.chatRoleMatches(shared, "", false, true))
        assertTrue(RealButtonSemantics.chatRoleMatches(shared, "", true, false))
    }
    @Test fun acceptsCountdownAndLineBreak() {
        assertTrue(RealButtonSemantics.isAccept("Aceptar\n0:40"))
        assertTrue(RealButtonSemantics.isAccept("Accept 0:40"))
        assertFalse(RealButtonSemantics.isAccept("Aceptar otra oferta"))
    }
    @Test fun nestedAndDuplicatedLabelsResolveOneButton() {
        val nodes = listOf(Node(0), Node(1, clickable=true, parentId=0),
            Node(2, parentId=1), Node(3, "Aceptar", parentId=2), Node(4,"Aceptar 0:40",parentId=1))
        assertEquals(listOf(nodes[1]), targets(nodes, RealButtonSemantics::isAccept))
    }
    @Test fun twoDifferentButtonsRemainAmbiguous() {
        val nodes = listOf(Node(0), Node(1, "Accept", true, 0), Node(2, "Accept", true, 0))
        assertEquals(2, targets(nodes, RealButtonSemantics::isAccept).size)
    }
    @Test fun neverClicksRoot() {
        val nodes = listOf(Node(0, clickable=true), Node(1, "Rechazar", parentId=0))
        assertTrue(targets(nodes, RealButtonSemantics::isDecline).isEmpty())
    }
}
