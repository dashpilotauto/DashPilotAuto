package com.dashpilotauto.app.engine

import java.text.Normalizer
import java.util.Locale

// Diagnostic only: never returns customer text, raw view IDs or coordinates.
data class RealScreenProbe(
    val stage: String,
    val ambiguous: Boolean,
    val chat: SmartChatRecognition,
    val directions: Int,
    val unlabeledButtons: Int,
    val roleTokens: List<String>,
    val completeTree: Boolean,
    val imeVisible: Boolean
)

object RealScreenProbeEngine {
    private fun normalize(value: String): String =
        Normalizer.normalize(value, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .trim().lowercase(Locale.ROOT)

    private val roleVocabulary = setOf(
        "chat", "message", "messages", "conversation", "sms", "send",
        "direction", "directions", "navigate", "navigation", "back",
        "close", "phone", "call", "pickup", "delivery", "arrive", "arrival"
    )

    private fun tokens(control: SmartChatControl): Set<String> =
        normalize(control.resourceId.substringAfterLast("/")
            .replace(Regex("([a-z])([A-Z])"), "$1_$2"))
            .split(Regex("[^a-z0-9]+")).toSet()

    fun inspect(
        controls: List<SmartChatControl>,
        completeTree: Boolean,
        imeVisible: Boolean
    ): RealScreenProbe {
        val visible = controls.filter { it.visible }
        // Editable drafts are deliberately excluded from stage recognition.
        val texts = visible.filterNot { it.editable }
            .flatMap { listOf(it.text, it.description) }
        val stageTexts = if (visible.any { it.enabled && !it.editable &&
            (RealButtonSemantics.isEntryId(it.resourceId) || RealButtonSemantics.isChatEntry(it.text) ||
                RealButtonSemantics.isChatEntry(it.description)) }) texts + "Mensaje" else texts
        val raw = DeliveryStageDetectionEngine.detect(stageTexts, realVariants = true)
        val plainAccept = texts.any {
            RouteLaunchProEngine.normalize(it) in setOf("accept", "aceptar")
        }
        val actionableAccept = visible.any {
            it.clickable && it.enabled && !it.editable &&
                (RealButtonSemantics.isAccept(it.text) || RealButtonSemantics.isAccept(it.description))
        }
        val offer = (plainAccept || actionableAccept) &&
            texts.any(RealButtonSemantics::isDecline)
        val stage = if (!completeTree || raw.ambiguous) "UNKNOWN"
            else if (offer) "OFFER" else raw.stage.name
        val chat = SmartChatRecognitionEngine.analyze(visible, stage, completeTree)
        val buttons = visible.filter { it.clickable && it.enabled }
        val directions = buttons.count {
            RouteLaunchProEngine.isDirectionsLabel(it.text) ||
                RouteLaunchProEngine.isDirectionsLabel(it.description) ||
                tokens(it).any { token -> token in setOf("direction", "directions", "navigate") }
        }
        return RealScreenProbe(
            stage, raw.ambiguous || !completeTree, chat, directions,
            buttons.count { it.text.isBlank() && it.description.isBlank() },
            buttons.flatMap { tokens(it).intersect(roleVocabulary) }.distinct().sorted(),
            completeTree, imeVisible
        )
    }
}
