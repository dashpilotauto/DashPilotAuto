package com.dashpilotauto.app.engine

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class DeliveryRuntimeSample(
    val observation: DeliveryStageObservation,
    val source: String,
    val observedAtMs: Long
)

object DeliveryStageRuntime {

    private val _sample =
        MutableStateFlow<DeliveryRuntimeSample?>(null)

    val sample = _sample.asStateFlow()

    @Synchronized
    fun observe(
        texts: List<String>,
        packageName: String,
        nowMs: Long
    ) {

        val source = when (packageName) {
            "com.doordash.driverapp" -> "DoorDash"
            "com.dashersim.pro" -> "Simulador externo"
            else -> return
        }

        val observation =
            DeliveryStageDetectionEngine.detect(texts)

        val previous = _sample.value

        if (
            previous != null &&
            previous.source == source &&
            previous.observation == observation &&
            nowMs >= previous.observedAtMs &&
            nowMs - previous.observedAtMs < 1000L
        ) return

        _sample.value = DeliveryRuntimeSample(
            observation, source, nowMs
        )
    }

    @Synchronized
    fun clear() {
        _sample.value = null
    }
}
