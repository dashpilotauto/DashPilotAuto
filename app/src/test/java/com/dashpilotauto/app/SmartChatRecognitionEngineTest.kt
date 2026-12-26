package com.dashpilotauto.app

import com.dashpilotauto.app.engine.*
import org.junit.Assert.assertEquals
import org.junit.Test

class SmartChatRecognitionEngineTest {

    private fun analyze(
        vararg nodes: SmartChatControl
    ) = SmartChatRecognitionEngine.analyze(nodes.toList())

    @Test
    fun detectsSpanishChat() {
        val result = analyze(
            SmartChatControl(
                text = "Mensaje",
                clickable = true
            )
        )
        assertEquals(
            SmartChatState.ENTRY_CANDIDATE,
            result.state
        )
    }

    @Test
    fun detectsEnglishChatDescription() {
        val result = analyze(
            SmartChatControl(
                description = "Message customer",
                clickable = true
            )
        )
        assertEquals(
            SmartChatState.ENTRY_CANDIDATE,
            result.state
        )
    }

    @Test
    fun detectsIconCandidateById() {
        val result = analyze(
            SmartChatControl(
                resourceId = "example:id/customer_chat_button",
                clickable = true
            )
        )
        assertEquals(
            SmartChatState.ENTRY_CANDIDATE,
            result.state
        )
    }

    @Test
    fun phoneDoesNotCountAsChat() {
        val result = analyze(
            SmartChatControl(
                text = "Llamar",
                clickable = true
            )
        )
        assertEquals(
            SmartChatState.UNKNOWN,
            result.state
        )
    }

    @Test
    fun detectsChatWithDisabledSend() {
        val result = analyze(
            SmartChatControl(editable = true),
            SmartChatControl(
                text = "Enviar",
                clickable = true,
                enabled = false
            )
        )

        assertEquals(
            SmartChatState.CHAT_CANDIDATE,
            result.state
        )

        assertEquals(0, result.enabledSendCount)
    }

    @Test
    fun rejectsMultipleInputs() {
        val result = analyze(
            SmartChatControl(editable = true),
            SmartChatControl(editable = true)
        )

        assertEquals(
            SmartChatState.AMBIGUOUS,
            result.state
        )
    }

    @Test
    fun protectsReceiptScanner() {
        val result = SmartChatRecognitionEngine.analyze(
            controls = listOf(
                SmartChatControl(
                    text = "Mensaje",
                    clickable = true
                )
            ),
            stage = "RECEIPT_SCAN"
        )

        assertEquals(
            SmartChatState.PROTECTED_SCREEN,
            result.state
        )
    }

    @Test
    fun rejectsIncompleteTree() {
        val result = SmartChatRecognitionEngine.analyze(
            controls = emptyList(),
            completeTree = false
        )

        assertEquals(
            SmartChatState.AMBIGUOUS,
            result.state
        )
    }
}
