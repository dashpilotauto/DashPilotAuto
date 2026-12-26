package com.dashpilotauto.app.data

import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SmartChatProSnapshot(
    val stage: String = "UNKNOWN",
    val chatState: String = "UNKNOWN",
    val identityState: String = "UNVERIFIED",
    val activeSessions: Int = 0,
    val entryCount: Int = 0,
    val inputCount: Int = 0,
    val sendCount: Int = 0,
    val enabledSendCount: Int = 0,
    val ambiguousStage: Boolean = false,
    val configuredStageCount: Int = 0,
    val candidateStage: String = "",
    val dispatchReason: String = "Sin evaluacion",
    val dispatchDelaySeconds: Int = 0,
    val observedAtMs: Long = 0L
)

object SmartChatProRuntime {

    private val _state =
        MutableStateFlow(SmartChatProSnapshot())

    val state: StateFlow<SmartChatProSnapshot> =
        _state.asStateFlow()

    fun publish(
        stage: String,
        chatState: String,
        identityState: String,
        activeSessions: Int,
        entryCount: Int,
        inputCount: Int,
        sendCount: Int,
        enabledSendCount: Int,
        ambiguousStage: Boolean,
        configuredStageCount: Int = 0,
        candidateStage: String = "",
        dispatchReason: String = "Sin evaluacion",
        dispatchDelaySeconds: Int = 0
    ) {
        val next = SmartChatProSnapshot(
            stage = stage,
            chatState = chatState,
            identityState = identityState,
            activeSessions = activeSessions,
            entryCount = entryCount,
            inputCount = inputCount,
            sendCount = sendCount,
            enabledSendCount = enabledSendCount,
            ambiguousStage = ambiguousStage,
            configuredStageCount = configuredStageCount,
            candidateStage = candidateStage,
            dispatchReason = dispatchReason,
            dispatchDelaySeconds = dispatchDelaySeconds,
            observedAtMs = SystemClock.elapsedRealtime()
        )
        val previous = _state.value
        if (previous.copy(observedAtMs = next.observedAtMs) != next ||
            next.observedAtMs - previous.observedAtMs !in 0L..1999L) {
            _state.value = next
        }
    }

    fun clear() {
        _state.value = SmartChatProSnapshot()
    }
}
