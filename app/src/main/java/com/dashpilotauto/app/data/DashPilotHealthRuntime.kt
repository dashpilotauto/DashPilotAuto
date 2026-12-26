package com.dashpilotauto.app.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class DashPilotHealthSnapshot(
    val accessibilityConnected: Boolean = false,
    val bubbleAttached: Boolean = false
)

object DashPilotHealthRuntime {

    private val _state =
        MutableStateFlow(DashPilotHealthSnapshot())

    val state = _state.asStateFlow()

    @Synchronized
    fun setAccessibilityConnected(value: Boolean) {

        _state.value = _state.value.copy(
            accessibilityConnected = value
        )
    }

    @Synchronized
    fun setBubbleAttached(value: Boolean) {

        _state.value = _state.value.copy(
            bubbleAttached = value
        )
    }
}
