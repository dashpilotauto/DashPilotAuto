package com.dashpilotauto.app.engine

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class BubbleRuntimeInfo(
    val design: String,
    val nightMode: Boolean,
    val privacyMode: Boolean,
    val layout: BubbleAdaptiveLayout
)

object BubbleRuntimeDiagnostics {

    private val _runtime =
        MutableStateFlow<BubbleRuntimeInfo?>(null)

    val runtime: StateFlow<BubbleRuntimeInfo?> =
        _runtime.asStateFlow()

    fun report(info: BubbleRuntimeInfo) {
        _runtime.value = info
    }

    fun clear() {
        _runtime.value = null
    }
}
