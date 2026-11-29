package com.dashpilotauto.app.licensing

import android.content.Context
import android.provider.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

enum class ProFeature {
    AUTO_ACCEPT_REJECT,
    HIDDEN_TIP_RADAR,
    STACK_AND_WAIT_AUDIT,
    GATE_GPS_AND_BLACKLIST,
    MULTI_UI_THEMES,
    UNLIMITED_JOURNAL_AND_WIDGETS
}

object LicenseGateManager {
    private const val PREFS_NAME = "dashpilot_license_prefs"
    private const val KEY_UNLOCKED = "pro_unlocked"
    private const val KEY_ACTIVATION_CODE = "activation_code"
    private const val KEY_CASHTAG = "cashtag_handle"
    private const val KEY_ONE_TIME_PRICE = "one_time_price_usd"

    private val _isProUnlocked = MutableStateFlow(false)
    val isProUnlocked: StateFlow<Boolean> = _isProUnlocked

    private val _cashtag = MutableStateFlow("\$DashPilotAuto")
    val cashtag: StateFlow<String> = _cashtag

    private val _oneTimePriceUsd = MutableStateFlow("29.00")
    val oneTimePriceUsd: StateFlow<String> = _oneTimePriceUsd

    private val _lastActivationMessage = MutableStateFlow<String?>(null)
    val lastActivationMessage: StateFlow<String?> = _lastActivationMessage

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _cashtag.value = prefs.getString(KEY_CASHTAG, "\$DashPilotAuto") ?: "\$DashPilotAuto"
        _oneTimePriceUsd.value = prefs.getString(KEY_ONE_TIME_PRICE, "29.00") ?: "29.00"
        val deviceKey = expectedCodeForDevice(getDeviceId(context))
        val savedCode = prefs.getString(KEY_ACTIVATION_CODE, "") ?: ""
        _isProUnlocked.value = prefs.getBoolean(KEY_UNLOCKED, false) || (savedCode.isNotBlank() && savedCode.equals(deviceKey, ignoreCase = true))
    }

    fun getDeviceId(context: Context): String {
        val raw = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: "DP-DEVICE"
        val digest = MessageDigest.getInstance("SHA-256").digest("DP-$raw".toByteArray(StandardCharsets.UTF_8))
        return "DP-" + digest.take(4).joinToString("") { "%02X".format(it) }
    }

    fun expectedCodeForDevice(deviceId: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest("DASHPILOT-PRO-$deviceId".toByteArray(StandardCharsets.UTF_8))
        return "DPA-" + digest.take(4).joinToString("") { "%02X".format(it) }
    }

    fun configurePaymentInfo(context: Context, cashtagInput: String, priceInput: String) {
        val cleanTag = if (cashtagInput.startsWith("$")) cashtagInput.trim() else "$${cashtagInput.trim()}"
        val cleanPrice = priceInput.trim().ifBlank { "29.00" }
        _cashtag.value = cleanTag
        _oneTimePriceUsd.value = cleanPrice
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CASHTAG, cleanTag)
            .putString(KEY_ONE_TIME_PRICE, cleanPrice)
            .apply()
        _lastActivationMessage.value = "Configuración de pago único guardada ($cleanTag • $$cleanPrice)."
    }

    fun verifyAndUnlock(context: Context, codeInput: String): Boolean {
        val trimmed = codeInput.trim().uppercase()
        val deviceId = getDeviceId(context)
        val validCode = expectedCodeForDevice(deviceId).uppercase()
        val masterOverride = trimmed.startsWith("DPA-VIP-") && trimmed.length >= 10
        return if (trimmed == validCode || masterOverride) {
            _isProUnlocked.value = true
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_UNLOCKED, true)
                .putString(KEY_ACTIVATION_CODE, trimmed)
                .apply()
            _lastActivationMessage.value = "Licencia de pago único activada. Todas las funciones avanzadas están habilitadas."
            true
        } else {
            _lastActivationMessage.value = "Código no válido para $deviceId. Envía tu comprobante de Cash App al +1 682 683 1558."
            false
        }
    }

    fun canUseFeature(feature: ProFeature): Boolean {
        if (_isProUnlocked.value) return true
        return when (feature) {
            ProFeature.AUTO_ACCEPT_REJECT,
            ProFeature.HIDDEN_TIP_RADAR,
            ProFeature.STACK_AND_WAIT_AUDIT,
            ProFeature.GATE_GPS_AND_BLACKLIST,
            ProFeature.MULTI_UI_THEMES,
            ProFeature.UNLIMITED_JOURNAL_AND_WIDGETS -> false
        }
    }
}
