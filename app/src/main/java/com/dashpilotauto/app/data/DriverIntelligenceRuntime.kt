package com.dashpilotauto.app.data

import android.content.Context
import android.os.SystemClock
import com.dashpilotauto.app.billing.AuthManager
import com.dashpilotauto.app.engine.DeliveryPlatform
import com.dashpilotauto.app.engine.MultiPlatformOfferReview
import com.dashpilotauto.app.engine.PlatformObservation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class DriverObservation(val account: String, val report: PlatformObservation, val observedAt: Long)

object DriverIntelligenceRuntime {
    private val _observation = MutableStateFlow<DriverObservation?>(null)
    val observation = _observation.asStateFlow()
    private val _enabled = MutableStateFlow(false)
    val enabled = _enabled.asStateFlow()
    @Volatile private var configuredOwner = ""
    fun enabledForAccount(): Boolean {
        val a = AuthManager.state.value
        return _enabled.value && a.isLoggedIn && a.email.isNotBlank() && a.email == configuredOwner
    }
    fun setEnabled(context: Context, enable: Boolean) {
        val a = AuthManager.state.value
        configuredOwner = if (enable && a.isLoggedIn) a.email else ""
        _enabled.value = configuredOwner.isNotBlank()
        clear()
    }
    fun publish(context: Context, platform: DeliveryPlatform, lines: List<String>) {
        if (!enabledForAccount()) { clear(); return }
        val owner = configuredOwner
        val result = MultiPlatformOfferReview.inspect(platform, lines, com.dashpilotauto.app.billing.RemoteOcrRulesManager.reviewCues(context, platform))
        if (!enabledForAccount() || configuredOwner != owner) return
        _observation.value = if (result.offerCue) DriverObservation(owner, result, SystemClock.elapsedRealtime()) else null
    }
    fun clear() { _observation.value = null }
    fun reset() { configuredOwner = ""; _enabled.value = false; clear() }
}
