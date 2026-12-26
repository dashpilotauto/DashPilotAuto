package com.dashpilotauto.app.engine

import java.text.Normalizer
import java.util.Locale

enum class SmartChatState {
    UNKNOWN,
    ENTRY_CANDIDATE,
    CHAT_CANDIDATE,
    AMBIGUOUS,
    PROTECTED_SCREEN
}

data class SmartChatControl(
    val text: String = "",
    val description: String = "",
    val resourceId: String = "",
    val clickable: Boolean = false,
    val editable: Boolean = false,
    val enabled: Boolean = true,
    val visible: Boolean = true
)

data class SmartChatRecognition(
    val state: SmartChatState,
    val entryCount: Int,
    val inputCount: Int,
    val sendCount: Int,
    val enabledSendCount: Int
)

object SmartChatRecognitionEngine {

    private val entryLabels = setOf(
        "mensaje",
        "mensajes",
        "message",
        "messages",
        "chat",
        "contactar cliente",
        "mensaje al cliente",
        "message customer",
        "chat with customer"
    )

    private val sendLabels = setOf(
        "enviar",
        "send",
        "enviar mensaje",
        "send message",
        "enviar chat",
        "send chat"
    )

    private val phoneLabels = setOf(
        "llamar",
        "llamada",
        "call",
        "phone",
        "call customer",
        "llamar al cliente"
    )

    private val protectedStages = setOf(
        "RECEIPT_SCAN",
        "DELIVERY_CHECKLIST",
        "PHOTO_PENDING",
        "FINALIZATION_PENDING"
    )

    private fun normalize(value: String): String {
        return Normalizer.normalize(
            value,
            Normalizer.Form.NFD
        )
            .replace(Regex("\\p{M}+"), "")
            .trim()
            .lowercase(Locale.ROOT)
    }

    fun analyze(
        controls: List<SmartChatControl>,
        stage: String = "UNKNOWN",
        completeTree: Boolean = true
    ): SmartChatRecognition {

        val visible = controls.filter { it.visible }

        val inputs = visible.filter {
            it.editable && it.enabled
        }

        val buttons = visible.filter { it.clickable }

        fun labels(node: SmartChatControl): Set<String> {
            return setOf(
                normalize(node.text),
                normalize(node.description)
            )
        }

        fun idTokens(node: SmartChatControl): Set<String> {
            val id = node.resourceId.substringAfterLast("/")
            val split = id.replace(
                Regex("([a-z])([A-Z])"),
                "$1_$2"
            )

            return normalize(split)
                .split(Regex("[^a-z0-9]+"))
                .filter { it.isNotBlank() }
                .toSet()
        }

        fun isPhone(node: SmartChatControl): Boolean {
            return labels(node).any { it in phoneLabels } ||
                idTokens(node).any {
                    it in setOf("phone", "call", "dial")
                }
        }

        val send = buttons.filter { node ->
            !isPhone(node) && (
                labels(node).any { it in sendLabels } ||
                    "send" in idTokens(node)
                )
        }

        val entries = buttons.filter { node ->

            val ids = idTokens(node)

            !isPhone(node) && node !in send && (
                labels(node).any { it in entryLabels } ||
                    ids.any {
                        it in setOf(
                            "chat",
                            "message",
                            "messages",
                            "conversation",
                            "sms"
                        )
                    }
                )
        }

        val state = when {

            stage in protectedStages ->
                SmartChatState.PROTECTED_SCREEN

            !completeTree ->
                SmartChatState.AMBIGUOUS

            inputs.size > 1 || send.size > 1 ->
                SmartChatState.AMBIGUOUS

            inputs.size == 1 && send.size == 1 ->
                SmartChatState.CHAT_CANDIDATE

            inputs.isEmpty() && entries.size > 1 ->
                SmartChatState.AMBIGUOUS

            inputs.isEmpty() && entries.size == 1 ->
                SmartChatState.ENTRY_CANDIDATE

            else -> SmartChatState.UNKNOWN
        }

        return SmartChatRecognition(
            state = state,
            entryCount = entries.size,
            inputCount = inputs.size,
            sendCount = send.size,
            enabledSendCount = send.count { it.enabled }
        )
    }
}
