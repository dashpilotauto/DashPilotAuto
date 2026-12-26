package com.dashpilotauto.app.data

import android.os.SystemClock
import com.dashpilotauto.app.engine.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class RouteHudSnapshot(
    val telemetry: RouteTelemetrySnapshot =
        RouteTelemetrySnapshot(),
    val lastRequestLeg: String = "",
    val lastRequestAccepted: Boolean? = null,
    val lastRequestAtMs: Long = 0L
)

object RouteTelemetryProRuntime {

    private var tracker =
        RouteTelemetryProEngine()

    private val _state =
        MutableStateFlow(RouteHudSnapshot())

    val state = _state.asStateFlow()

    @Synchronized
    fun observe(
        stage: String,
        ambiguous: Boolean
    ) {

        val telemetry = tracker.observe(
            stage = stage,
            ambiguous = ambiguous,
            nowMs = SystemClock.elapsedRealtime()
        )

        _state.value = _state.value.copy(
            telemetry = telemetry
        )
    }

    @Synchronized
    fun recordRequest(
        leg: String,
        accepted: Boolean
    ) {

        _state.value = _state.value.copy(
            lastRequestLeg = leg,
            lastRequestAccepted = accepted,
            lastRequestAtMs =
                SystemClock.elapsedRealtime()
        )
    }

    @Synchronized
    fun clear() {
        tracker = RouteTelemetryProEngine()
        _state.value = RouteHudSnapshot()
    }
}
