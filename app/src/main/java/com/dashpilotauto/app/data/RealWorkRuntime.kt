package com.dashpilotauto.app.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Session-only, no text, customer names, order identifiers, amounts or addresses. */
data class RealWorkSnapshot(
    val stage: String = "UNKNOWN",
    val treeComplete: Boolean = false,
    val ambiguous: Boolean = false,
    val chatEntryCount: Int = 0,
    val directionsCount: Int = 0,
    val offerStatus: String = "Sin oferta observada",
    val routeStatus: String = "Sin evaluación",
    val messageStatus: String = "Sin evaluación",
    val observedAtMs: Long = 0L
)

object RealWorkRuntime {
    private val _state = MutableStateFlow(RealWorkSnapshot())
    val state = _state.asStateFlow()
    // Last observation is deliberately retained for diagnostics after opening this app.
    fun publish(snapshot: RealWorkSnapshot) { _state.value = snapshot }
    fun clear() { _state.value = RealWorkSnapshot() }
}
