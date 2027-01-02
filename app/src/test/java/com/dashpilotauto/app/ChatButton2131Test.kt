package com.dashpilotauto.app

import com.dashpilotauto.app.engine.RealButtonSemantics
import com.dashpilotauto.app.engine.RealChatDiagnostics
import org.junit.Assert.*
import org.junit.Test

class ChatButton2131Test {
    private fun opens(id: String, vararg labels: String) =
        RealButtonSemantics.chatIdFallback(labels.toList(), id, send = false, orderScreen = true)

    @Test fun unlistedChatNamesOpenTheChat() {
        listOf("app:id/order_chat_fab", "app:id/imageViewChatAction", "app:id/customerMessagingEntry")
            .forEach { assertTrue(it, opens(it)) }
    }

    @Test fun unrelatedButtonsAreNeverUsed() {
        listOf("app:id/call_chat_group", "app:id/support_chat", "app:id/nav_messages", "app:id/chatTab",
            "app:id/inbox_message", "app:id/dasher_chat", "app:id/send_chat", "app:id/order_details",
            "app:id/chatty", "").forEach { assertFalse(it, opens(it)) }
        assertFalse(opens("app:id/order_chat_fab", "Llamar al cliente"))
        assertFalse(RealButtonSemantics.chatIdFallback(emptyList(), "app:id/order_chat_fab", true, true))
        assertFalse(RealButtonSemantics.chatIdFallback(emptyList(), "app:id/order_chat_fab", false, false))
    }

    @Test fun diagnosticsCarryNoScreenText() {
        val line = RealChatDiagnostics.describe(listOf(
            RealChatDiagnostics.Button("app:id/fab_12345", "Evelyn F", "Chat con Evelyn, 6441 Lavendale Ave"),
            RealChatDiagnostics.Button("", "", "")))
        assertEquals("fab_#[t=1,d=1,w=chat] -[t=0,d=0]", line)
    }
}
