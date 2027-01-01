package com.dashpilotauto.app.util

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.content.FileProvider
import com.dashpilotauto.app.data.OrderHistoryRecord
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

data class RouteExpenseEntry(
    val id: Long,
    val timestampMs: Long,
    val category: String,
    val amount: Double,
    val note: String = ""
)

data class SavedGatePin(
    val addressKey: String,
    val displayAddress: String,
    val pinCode: String,
    val updatedAtMs: Long
)

data class SpecialDeliveryFlags(
    val hasDrinksOrFragile: Boolean = false,
    val isHighValueCatering: Boolean = false,
    val requiresPinOrHandToMe: Boolean = false,
    val requiresIdScan: Boolean = false,
    val detectedPin: String = "",
    val exactAddressWithUnit: String = ""
)

data class ApkReleaseInfo(
    val latestVersionName: String,
    val latestVersionCode: Int,
    val apkUrl: String,
    val changelog: String
)

object DashPilotVoiceCopilot {
    @Volatile private var tts: TextToSpeech? = null
    @Volatile private var ready: Boolean = false
    @Volatile var isSpeaking: Boolean = false
        private set
    @Volatile private var lastSpokenText: String = ""
    @Volatile private var lastSpokenMs: Long = 0L
    @Volatile private var activeUtteranceId: String = ""

    private val utteranceSeq = AtomicLong(0L)
    private val pendingCallbacks = ConcurrentHashMap<String, () -> Unit>()
    private val verifiedCallbacks = ConcurrentHashMap<String, (Boolean) -> Unit>()
    private val activeUtterances = ConcurrentHashMap.newKeySet<String>()
    private val mainHandler = Handler(Looper.getMainLooper())

    private fun attachProgressListener(engine: TextToSpeech) {
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                val id = utteranceId ?: activeUtteranceId
                if (id.isNotBlank()) {
                    activeUtteranceId = id
                    activeUtterances.add(id)
                }
                isSpeaking = true
            }

            override fun onDone(utteranceId: String?) {
                finishUtterance(utteranceId, verified = true)
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                finishUtterance(utteranceId)
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                finishUtterance(utteranceId)
            }

            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                finishUtterance(utteranceId)
            }
        })
    }

    private fun finishUtterance(utteranceId: String?, verified: Boolean = false) {
        val explicitId = utteranceId?.takeIf { it.isNotBlank() }
        val targetId = explicitId ?: activeUtteranceId
        val verifiedCallback = verifiedCallbacks.remove(targetId)
        if (verifiedCallback != null) mainHandler.post { verifiedCallback(verified && explicitId != null) }
        val cb = if (targetId.isNotBlank()) {
            activeUtterances.remove(targetId)
            pendingCallbacks.remove(targetId)
        } else {
            val drained = pendingCallbacks.values.toList()
            pendingCallbacks.clear()
            activeUtterances.clear()
            if (drained.isNotEmpty()) {
                { drained.forEach { fn -> runCatching { fn() } } }
            } else {
                null
            }
        }

        if (targetId == activeUtteranceId) {
            activeUtteranceId = activeUtterances.firstOrNull().orEmpty()
        }
        isSpeaking = activeUtterances.isNotEmpty()

        if (cb != null) {
            mainHandler.post { runCatching { cb() } }
        }
    }

    fun init(context: Context) {
        if (tts != null) return
        try {
            var createdEngine: TextToSpeech? = null
            val engine = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val target = createdEngine ?: tts
                    val res = target?.setLanguage(Locale("es", "US"))
                    if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                        target?.setLanguage(Locale.getDefault())
                    }
                    target?.setSpeechRate(1.08f)
                    target?.let { attachProgressListener(it) }
                    ready = true
                }
            }
            createdEngine = engine
            attachProgressListener(engine)
            tts = engine
        } catch (_: Exception) {}
    }

    fun speak(
        context: Context,
        message: String,
        force: Boolean = false,
        verifiedResult: ((Boolean) -> Unit)? = null,
        onDone: (() -> Unit)? = null
    ) {
        if (message.isBlank()) {
            verifiedResult?.invoke(false)
            onDone?.invoke()
            return
        }
        if (tts == null) init(context)
        val now = System.currentTimeMillis()
        if (!force && message == lastSpokenText && now - lastSpokenMs < 6000L) {
            onDone?.invoke()
            return
        }
        if (force && (pendingCallbacks.isNotEmpty() || verifiedCallbacks.isNotEmpty())) {
            val interrupted = verifiedCallbacks.values.toList()
            verifiedCallbacks.clear()
            interrupted.forEach { fn -> mainHandler.post { fn(false) } }
            pendingCallbacks.clear()
            activeUtterances.clear()
        }
        lastSpokenText = message
        lastSpokenMs = now

        val utteranceId = "dp_tts_${now}_${utteranceSeq.incrementAndGet()}"
        activeUtteranceId = utteranceId
        if (verifiedResult != null) {
            verifiedCallbacks[utteranceId] = verifiedResult
            activeUtterances.add(utteranceId)
            isSpeaking = true
        }
        if (onDone != null) {
            pendingCallbacks[utteranceId] = onDone
        }

        fun dispatchNow(engine: TextToSpeech): Boolean {
            if (verifiedResult != null && !verifiedCallbacks.containsKey(utteranceId)) return false
            activeUtterances.add(utteranceId)
            isSpeaking = true
            com.dashpilotauto.app.voice.VoiceProPreferences.apply(context, engine, 1.08f)
            val queued = engine.speak(message, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
            if (queued != TextToSpeech.SUCCESS) {
                finishUtterance(utteranceId)
                return false
            }
            val fallbackMs = (message.trim().split(Regex("\\s+")).size * 500L + 3500L).coerceIn(4500L, 16000L)
            mainHandler.postDelayed({
                if (verifiedCallbacks.containsKey(utteranceId)) {
                    if (activeUtteranceId == utteranceId) runCatching { engine.stop() }
                    finishUtterance(utteranceId)
                } else if (pendingCallbacks.containsKey(utteranceId)) {
                    finishUtterance(utteranceId)
                }
            }, fallbackMs)
            return true
        }

        try {
            val engine = tts
            if (engine != null && ready) {
                dispatchNow(engine)
            } else {
                val waitStarted = android.os.SystemClock.elapsedRealtime()
                fun awaitEngine() {
                    if (verifiedResult != null && !verifiedCallbacks.containsKey(utteranceId)) return
                    runCatching {
                        val delayedEngine = tts
                        if (delayedEngine != null && ready) {
                            dispatchNow(delayedEngine)
                        } else if (android.os.SystemClock.elapsedRealtime() - waitStarted < 3000L) {
                            mainHandler.postDelayed({ awaitEngine() }, 200L)
                        } else {
                            finishUtterance(utteranceId)
                        }
                    }.onFailure { finishUtterance(utteranceId) }
                }
                mainHandler.postDelayed({ awaitEngine() }, 200L)
            }
        } catch (_: Exception) {
            finishUtterance(utteranceId)
        }
    }

    fun stopSpeaking() {
        val interrupted = verifiedCallbacks.values.toList()
        verifiedCallbacks.clear()
        interrupted.forEach { fn -> mainHandler.post { fn(false) } }
        runCatching { tts?.stop() }
        val drained = pendingCallbacks.values.toList()
        pendingCallbacks.clear()
        activeUtterances.clear()
        activeUtteranceId = ""
        isSpeaking = false
        if (drained.isNotEmpty()) {
            mainHandler.post { drained.forEach { fn -> runCatching { fn() } } }
        }
    }

    // Voice Studio: prueba manual sin callbacks de órdenes.
    fun previewPro(
        context: Context,
        phrase: String
    ): String {

        val appPrefs = com.dashpilotauto.app.data.AppPrefs

        if (
            appPrefs.masterAppActiveFlow.value &&
            !appPrefs.botPausedFlow.value
        ) {
            return "Pausa el piloto antes de probar."
        }

        if (appPrefs.bubbleSilentAllFlow.value) {
            return "El silencio general está activado."
        }

        if (
            com.dashpilotauto.app.voice.VoiceCommandEngine
                .isListening.value
        ) {
            return "Detén el reconocimiento de voz."
        }

        if (
            isSpeaking ||
            activeUtterances.isNotEmpty() ||
            pendingCallbacks.isNotEmpty()
        ) {
            return "El motor de voz está ocupado."
        }

        if (tts == null) init(context)

        val engine = tts

        if (engine == null || !ready) {
            return "Motor iniciándose. Intenta nuevamente."
        }

        if (phrase.isBlank()) {
            return "No hay un anuncio disponible."
        }

        val id = "dp_studio_" +
            utteranceSeq.incrementAndGet()

        return runCatching {

            com.dashpilotauto.app.voice.VoiceProPreferences
                .apply(context, engine, 1.08f)

            activeUtterances.add(id)
            isSpeaking = true

            val response = engine.speak(
                phrase,
                TextToSpeech.QUEUE_ADD,
                null,
                id
            )

            if (response == TextToSpeech.SUCCESS) {
                "Anuncio enviado al motor."
            } else {
                finishUtterance(id)
                "El motor rechazó la prueba."
            }

        }.getOrElse {
            finishUtterance(id)
            "No se pudo iniciar la prueba de voz."
        }
    }

    fun speakAcceptedOfferWithAccumulated(
        context: Context,
        payout: Double,
        miles: Double,
        minutes: Int,
        accumulatedTotal: Double,
        english: Boolean = false
    ) {
        val phrase = if (english) {
            String.format(
                Locale.US,
                "Order accepted for %.2f dollars, %.1f miles, %d minutes. Total accumulated: %.2f dollars.",
                payout,
                miles,
                minutes,
                accumulatedTotal
            )
        } else {
            String.format(
                Locale("es", "US"),
                "Orden aceptada de %.2f dólares, %.1f millas, %d minutos. Dinero acumulado: %.2f dólares.",
                payout,
                miles,
                minutes,
                accumulatedTotal
            )
        }
        speak(context, phrase, force = true)
    }

    fun shutdown() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {}
        tts = null
        ready = false
        pendingCallbacks.clear()
        activeUtterances.clear()
        activeUtteranceId = ""
        isSpeaking = false
    }
}

object DashPilotAdvancedStore {
    private const val PREF_NAME = "dashpilot_adv_suite_v3210"

    private fun p(c: Context) = c.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun isAutoDirectionsEnabled(c: Context) = p(c).getBoolean("auto_directions_enabled", true)
    fun setAutoDirectionsEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("auto_directions_enabled", v).apply()

    fun isAntiFalseTouchEnabled(c: Context) = p(c).getBoolean("anti_false_touch", true)
    fun setAntiFalseTouchEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("anti_false_touch", v).apply()

    fun isFastSniperEnabled(c: Context) = p(c).getBoolean("fast_sniper_on", true)
    fun setFastSniperEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("fast_sniper_on", v).apply()
    fun getFastSniperMinPayout(c: Context) = p(c).getFloat("fast_sniper_payout", 18.0f)
    fun setFastSniperMinPayout(c: Context, v: Float) = p(c).edit().putFloat("fast_sniper_payout", v).apply()
    fun getFastSniperMinDpm(c: Context) = p(c).getFloat("fast_sniper_dpm", 3.5f)
    fun setFastSniperMinDpm(c: Context, v: Float) = p(c).edit().putFloat("fast_sniper_dpm", v).apply()

    fun isDoubleCheckDelayEnabled(c: Context) = p(c).getBoolean("double_check_on", true)
    fun setDoubleCheckDelayEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("double_check_on", v).apply()
    fun getDoubleCheckDelaySec(c: Context) = p(c).getFloat("double_check_sec", 1.5f)
    fun setDoubleCheckDelaySec(c: Context, v: Float) = p(c).edit().putFloat("double_check_sec", v.coerceIn(0.3f, 8.0f)).apply()

    fun isAutoDeclineReasonEnabled(c: Context) = p(c).getBoolean("auto_decline_reason", true)
    fun setAutoDeclineReasonEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("auto_decline_reason", v).apply()

    fun isOnlyAutoRejectMode(c: Context) = p(c).getBoolean("only_auto_reject_mode", false)
    fun setOnlyAutoRejectMode(c: Context, v: Boolean) = p(c).edit().putBoolean("only_auto_reject_mode", v).apply()

    fun isDynamicArFloorEnabled(c: Context) = p(c).getBoolean("dynamic_ar_floor", false)
    fun setDynamicArFloorEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("dynamic_ar_floor", v).apply()
    fun getCurrentArPercent(c: Context) = p(c).getInt("current_ar_pct", 74)
    fun setCurrentArPercent(c: Context, v: Int) {
        val prefs = p(c)
        val value = v.coerceIn(0, 100)
        if (prefs.getInt("current_ar_pct", -1) != value) {
            prefs.edit().putInt("current_ar_pct", value).apply()
        }
    }
    fun getCriticalArThreshold(c: Context) = p(c).getInt("critical_ar_pct", 70)
    fun setCriticalArThreshold(c: Context, v: Int) = p(c).edit().putInt("critical_ar_pct", v.coerceIn(1, 99)).apply()

    fun isMidRouteAddOnEnabled(c: Context) = p(c).getBoolean("mid_route_addon", true)
    fun setMidRouteAddOnEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("mid_route_addon", v).apply()
    fun getAddOnMaxExtraMiles(c: Context) = p(c).getFloat("addon_max_miles", 2.5f)
    fun setAddOnMaxExtraMiles(c: Context, v: Float) = p(c).edit().putFloat("addon_max_miles", v).apply()

    fun isHumanJitterEnabled(c: Context) = p(c).getBoolean("human_jitter", true)
    fun setHumanJitterEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("human_jitter", v).apply()

    fun isVoiceTtsEnabled(c: Context) = p(c).getBoolean("voice_tts_on", true)
    fun setVoiceTtsEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("voice_tts_on", v).apply()

    fun isStoreWaitTimerEnabled(c: Context) = p(c).getBoolean("store_wait_timer_on", true)
    fun setStoreWaitTimerEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("store_wait_timer_on", v).apply()
    fun getStoreWaitMinutes(c: Context) = p(c).getInt("store_wait_mins", 8)
    fun setStoreWaitMinutes(c: Context, v: Int) = p(c).edit().putInt("store_wait_mins", v.coerceIn(2, 30)).apply()

    fun isAppSwitchCooldownEnabled(c: Context) = p(c).getBoolean("app_switch_cooldown_on", true)
    fun setAppSwitchCooldownEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("app_switch_cooldown_on", v).apply()
    fun getAppSwitchCooldownSec(c: Context) = p(c).getInt("app_switch_cooldown_sec", 6)
    fun setAppSwitchCooldownSec(c: Context, v: Int) = p(c).edit().putInt("app_switch_cooldown_sec", v.coerceIn(2, 30)).apply()

    fun isAutoStopOnGoalEnabled(c: Context) = p(c).getBoolean("auto_stop_on_goal", false)
    fun setAutoStopOnGoalEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("auto_stop_on_goal", v).apply()

    fun isNightGlareGuardEnabled(c: Context) = p(c).getBoolean("night_glare_guard", true)
    fun setNightGlareGuardEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("night_glare_guard", v).apply()

    fun isAutoDockBubbleEnabled(c: Context) = p(c).getBoolean("auto_dock_bubble", true)
    fun setAutoDockBubbleEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("auto_dock_bubble", v).apply()

    fun isEdgeSnapSafeZoneEnabled(c: Context) = p(c).getBoolean("edge_snap_safe", true)
    fun setEdgeSnapSafeZoneEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("edge_snap_safe", v).apply()

    fun isThermalBatteryGuardEnabled(c: Context) = p(c).getBoolean("thermal_battery_guard", true)
    fun setThermalBatteryGuardEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("thermal_battery_guard", v).apply()

    fun getVehicleCostPerMile(c: Context) = p(c).getFloat("vehicle_cost_per_mile", 0.16f)
    fun setVehicleCostPerMile(c: Context, v: Float) = p(c).edit().putFloat("vehicle_cost_per_mile", v.coerceIn(0f, 2f)).apply()

    fun getUiLayoutPreset(c: Context): String = p(c).getString("ui_layout_preset", "SPLIT_COMMAND") ?: "SPLIT_COMMAND"
    fun setUiLayoutPreset(c: Context, preset: String) = p(c).edit().putString("ui_layout_preset", preset).apply()

    fun getVisualSkinPreset(c: Context): String = p(c).getString("visual_skin_preset", "TACTICAL_DARK_GLASS") ?: "TACTICAL_DARK_GLASS"
    fun setVisualSkinPreset(c: Context, skin: String) = p(c).edit().putString("visual_skin_preset", skin).apply()

    fun isBubblePinButtonEnabled(c: Context) = p(c).getBoolean("bubble_show_pin_btn", true)
    fun setBubblePinButtonEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("bubble_show_pin_btn", v).apply()

    fun isBubbleSnoozeButtonEnabled(c: Context) = p(c).getBoolean("bubble_show_snooze_btn", true)
    fun setBubbleSnoozeButtonEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("bubble_show_snooze_btn", v).apply()

    fun isBubbleExpenseButtonEnabled(c: Context) = p(c).getBoolean("bubble_show_expense_btn", true)
    fun setBubbleExpenseButtonEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("bubble_show_expense_btn", v).apply()

    fun isBubbleSwipeGesturesEnabled(c: Context) = p(c).getBoolean("bubble_swipe_gestures", true)
    fun setBubbleSwipeGesturesEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("bubble_swipe_gestures", v).apply()

    fun isBubbleStageLedsEnabled(c: Context) = p(c).getBoolean("bubble_stage_leds", true)
    fun setBubbleStageLedsEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("bubble_stage_leds", v).apply()

    fun isBubbleSmartPayoutTintEnabled(c: Context) = p(c).getBoolean("bubble_smart_payout_tint", true)
    fun setBubbleSmartPayoutTintEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("bubble_smart_payout_tint", v).apply()

    fun getBubbleSnoozeUntilMs(c: Context): Long = p(c).getLong("bubble_snooze_until", 0L)
    fun setBubbleSnoozeUntilMs(c: Context, ts: Long) = p(c).edit().putLong("bubble_snooze_until", ts).apply()
    fun isBubbleSnoozedNow(c: Context): Boolean = System.currentTimeMillis() < getBubbleSnoozeUntilMs(c)

    fun saveGatePinForAddress(c: Context, address: String, pin: String) {
        val cleanAddr = address.trim()
        val cleanPin = pin.trim()
        if (cleanAddr.isBlank() || cleanPin.isBlank()) return
        val key = cleanAddr.lowercase().take(48)
        val list = getAllSavedGatePins(c).filterNot { it.addressKey == key }.toMutableList()
        list.add(0, SavedGatePin(key, cleanAddr, cleanPin, System.currentTimeMillis()))
        val arr = JSONArray()
        list.take(60).forEach {
            val o = JSONObject()
            o.put("k", it.addressKey)
            o.put("a", it.displayAddress)
            o.put("p", it.pinCode)
            o.put("t", it.updatedAtMs)
            arr.put(o)
        }
        p(c).edit().putString("gate_vault_json", arr.toString()).putString("last_detected_pin", cleanPin).apply()
    }

    fun deleteGatePinByKey(c: Context, addressKey: String) {
        val list = getAllSavedGatePins(c).filterNot { it.addressKey == addressKey }
        val arr = JSONArray()
        list.forEach {
            val o = JSONObject()
            o.put("k", it.addressKey)
            o.put("a", it.displayAddress)
            o.put("p", it.pinCode)
            o.put("t", it.updatedAtMs)
            arr.put(o)
        }
        val latest = list.firstOrNull()?.pinCode.orEmpty()
        p(c).edit().putString("gate_vault_json", arr.toString()).putString("last_detected_pin", latest).apply()
    }

    fun updateGatePin(c: Context, oldKey: String, newAddr: String, newPin: String) {
        if (oldKey.isNotBlank()) {
            deleteGatePinByKey(c, oldKey)
        }
        saveGatePinForAddress(c, newAddr, newPin)
    }

    fun getLastDetectedPin(c: Context): String = p(c).getString("last_detected_pin", "") ?: ""

    fun findGatePinForAddress(c: Context, address: String): String {
        val low = address.trim().lowercase()
        if (low.isBlank()) return ""
        return getAllSavedGatePins(c).firstOrNull {
            low.contains(it.addressKey.take(20)) || it.addressKey.contains(low.take(20))
        }?.pinCode.orEmpty()
    }

    fun getAllSavedGatePins(c: Context): List<SavedGatePin> {
        val raw = p(c).getString("gate_vault_json", "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                SavedGatePin(
                    addressKey = o.optString("k"),
                    displayAddress = o.optString("a"),
                    pinCode = o.optString("p"),
                    updatedAtMs = o.optLong("t")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun addRouteExpense(c: Context, category: String, amount: Double, note: String = "") {
        if (amount <= 0.0) return
        val list = getRouteExpenses(c).toMutableList()
        list.add(0, RouteExpenseEntry(System.currentTimeMillis(), System.currentTimeMillis(), category, amount, note))
        val arr = JSONArray()
        list.take(150).forEach {
            val o = JSONObject()
            o.put("id", it.id)
            o.put("ts", it.timestampMs)
            o.put("cat", it.category)
            o.put("amt", it.amount)
            o.put("note", it.note)
            arr.put(o)
        }
        p(c).edit().putString("route_expenses_json", arr.toString()).apply()
    }

    fun getRouteExpenses(c: Context): List<RouteExpenseEntry> {
        val raw = p(c).getString("route_expenses_json", "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                RouteExpenseEntry(
                    id = o.optLong("id"),
                    timestampMs = o.optLong("ts"),
                    category = o.optString("cat", "Gasolina"),
                    amount = o.optDouble("amt", 0.0),
                    note = o.optString("note", "")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun toggleBlockedMerchant(c: Context, merchant: String) {
        val clean = merchant.trim()
        if (clean.isBlank()) return
        val set = getBlockedMerchants(c).toMutableSet()
        if (set.any { it.equals(clean, true) }) {
            set.removeAll { it.equals(clean, true) }
        } else {
            set.add(clean)
        }
        p(c).edit().putStringSet("blocked_merchants_set", set).apply()
    }

    fun getBlockedMerchants(c: Context): Set<String> =
        p(c).getStringSet("blocked_merchants_set", emptySet()) ?: emptySet()

    fun isMerchantBlocked(c: Context, merchant: String): Boolean {
        val m = merchant.trim()
        if (m.isBlank()) return false
        return getBlockedMerchants(c).any { m.contains(it, ignoreCase = true) || it.contains(m, ignoreCase = true) }
    }

    fun analyzeScreenSpecialFlags(texts: List<String>, addressHint: String): SpecialDeliveryFlags {
        val joined = texts.joinToString(" • ")
        val hasDrinks = Regex(
            """\b(bebida|bebidas|drink|drinks|soda|sodas|shake|shakes|coffee|café|soup|sopa|smoothie|frappe|refresco|\d+x\s*bebida)\b""",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(joined)

        val subtotalMatch = Regex("""subtotal\s*[:\$]?\s*(\d+(?:\.\d+)?)""", RegexOption.IGNORE_CASE).find(joined)
        val subtotalVal = subtotalMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 0.0
        val itemsMatch = Regex("""(\d+)\s*(items|artículos|productos)""", RegexOption.IGNORE_CASE).find(joined)
        val itemsCount = itemsMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        val isCatering = joined.contains("catering", true) ||
                joined.contains("large order", true) ||
                joined.contains("pedido grande", true) ||
                subtotalVal >= 80.0 ||
                itemsCount >= 12

        val explicitGateRegex = Regex(
            """(?:código de portón|codigo de porton|gate code|gate|pin|código|codigo|code|clave|acceso|buzón)\s*[:#\-]?\s*([#*0-9A-Za-z]{3,10})""",
            RegexOption.IGNORE_CASE
        )
        val explicitMatch = explicitGateRegex.find(joined)
        val extractedPin = (explicitMatch?.groupValues?.getOrNull(1) ?: "").trim()

        val requiresPinOrHand = extractedPin.isNotBlank() ||
                joined.contains("entregar en mano", true) ||
                joined.contains("hand it to me", true) ||
                joined.contains("solicitar pin", true) ||
                joined.contains("firma requerida", true) ||
                joined.contains("signature required", true)

        val requiresId = Regex(
            """\b(escanear id|escaneo de id|identificación|identificacion|scan id|verify id|check id|21\+|alcohol|id required|requiere id)\b""",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(joined)

        val unitLine = texts.firstOrNull { line ->
            Regex("""\b(apt|apartamento|suite|ste|bldg|edificio|unit|unidad|piso|floor|#\s*\d+)\b""", RegexOption.IGNORE_CASE)
                .containsMatchIn(line) && line.length in 4..80
        }.orEmpty()

        val fullAddr = listOf(addressHint.trim(), unitLine.trim())
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" • ")

        return SpecialDeliveryFlags(
            hasDrinksOrFragile = hasDrinks,
            isHighValueCatering = isCatering,
            requiresPinOrHandToMe = requiresPinOrHand,
            requiresIdScan = requiresId,
            detectedPin = extractedPin,
            exactAddressWithUnit = fullAddr
        )
    }

    fun isNightHoursNow(): Boolean {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return hour >= 20 || hour < 6
    }

    fun getRecommendedScanIntervalMs(c: Context, baseMs: Long): Long {
        if (!isThermalBatteryGuardEnabled(c)) return baseMs
        return try {
            val intent = c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, 80) ?: 80
            val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 320) ?: 320
            val tempC = tempTenths / 10f
            when {
                tempC >= 42.0f || level <= 15 -> (baseMs * 2L).coerceAtLeast(1400L)
                tempC >= 39.0f || level <= 25 -> (baseMs * 3L / 2L).coerceAtLeast(1000L)
                else -> baseMs
            }
        } catch (_: Exception) {
            baseMs
        }
    }

    fun computeHourlyHotspotSummary(records: List<OrderHistoryRecord>): List<Pair<String, String>> {
        val accepted = records.filter { it.accepted }
        if (accepted.isEmpty()) return emptyList()
        val bySlot = accepted.groupBy { rec ->
            val cal = Calendar.getInstance().apply { timeInMillis = rec.timestampMs }
            val h = cal.get(Calendar.HOUR_OF_DAY)
            when (h) {
                in 6..10 -> "Mañana (06:00 - 10:59)"
                in 11..14 -> "Almuerzo (11:00 - 14:59)"
                in 15..16 -> "Tarde (15:00 - 16:59)"
                in 17..21 -> "Cena Pico (17:00 - 21:59)"
                else -> "Nocturno (22:00 - 05:59)"
            }
        }
        return bySlot.entries
            .sortedByDescending { it.value.sumOf { r -> r.payout } }
            .map { (slot, list) ->
                val sum = list.sumOf { it.payout }
                slot to "${list.size} órd • $${"%.2f".format(sum)}"
            }
    }

    fun computeMerchantRejectRanking(records: List<OrderHistoryRecord>): List<Pair<String, Int>> {
        return records
            .filter { !it.accepted && it.merchant.isNotBlank() && it.merchant != "Sin tienda" }
            .groupBy { it.merchant.trim() }
            .map { it.key to it.value.size }
            .sortedByDescending { it.second }
            .take(6)
    }

    fun getSavedUpdateManifestUrl(c: Context): String =
        p(c).getString("apk_manifest_url", "https://raw.githubusercontent.com/dashpilotauto/DashPilotAuto/main/version.json")
            ?: "https://raw.githubusercontent.com/dashpilotauto/DashPilotAuto/main/version.json"

    fun setSavedUpdateManifestUrl(c: Context, url: String) =
        p(c).edit().putString("apk_manifest_url", url.trim()).apply()

    fun fetchLatestReleaseSync(manifestUrl: String): Result<ApkReleaseInfo> {
        return try {
            val conn = (URL(manifestUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 7000
                readTimeout = 7000
                requestMethod = "GET"
            }
            val code = conn.responseCode
            if (code !in 200..299) return Result.failure(IllegalStateException("HTTP $code"))
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            Result.success(
                ApkReleaseInfo(
                    latestVersionName = json.optString("versionName", "3.24.7"),
                    latestVersionCode = json.optInt("versionCode", 32470),
                    apkUrl = json.optString("apkUrl", ""),
                    changelog = json.optString("changelog", "Versión v3.24.7: estabilización de voz, acumulado, mensajes y verificación.")
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun enqueueApkDownload(context: Context, apkUrl: String, versionLabel: String): Long {
        if (apkUrl.isBlank()) return -1L
        val fileName = "DashPilotAuto-$versionLabel.apk"
        val req = DownloadManager.Request(Uri.parse(apkUrl))
            .setTitle("DashPilotAuto $versionLabel")
            .setDescription("Descargando actualización APK...")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(true)
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        return dm.enqueue(req)
    }

    fun installDownloadedApk(context: Context, fileName: String) {
        val file = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), fileName)
        if (!file.exists()) return
        val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } else {
            Uri.fromFile(file)
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
    }

    data class CustomGridTile(
        val id: String,
        val label: String,
        val tabKey: String,
        val iconKey: String
    )

    fun getCustomGridTiles(c: Context): List<CustomGridTile> {
        val raw = p(c).getString("custom_grid_3x3_json", "") ?: ""
        val defaults = listOf(
            CustomGridTile("t1", "Inicio", "INICIO", "home"),
            CustomGridTile("t2", "Filtros", "FILTROS", "filter"),
            CustomGridTile("t3", "Mensajes", "MENSAJES", "msg"),
            CustomGridTile("t4", "Historial", "HISTORIAL", "history"),
            CustomGridTile("t5", "Usuarios", "USUARIOS", "users"),
            CustomGridTile("t6", "Burbuja", "BURBUJA", "bubble"),
            CustomGridTile("t7", "Paquetes", "PAQUETES", "packages"),
            CustomGridTile("t8", "Temas", "TEMAS", "themes"),
            CustomGridTile("t9", "Voz", "VOZ", "speed"),
            CustomGridTile("t10", "Updates", "UPDATES", "update")
        )
        if (raw.isBlank()) return defaults
        return try {
            val arr = JSONArray(raw)
            if (arr.length() == 0) defaults
            else (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                CustomGridTile(
                    id = o.optString("id", "t$i"),
                    label = o.optString("label", "Pestaña"),
                    tabKey = o.optString("tabKey", "FILTROS"),
                    iconKey = o.optString("iconKey", "filter")
                )
            }
        } catch (_: Exception) {
            defaults
        }
    }

    fun saveCustomGridTiles(c: Context, tiles: List<CustomGridTile>) {
        val arr = JSONArray()
        tiles.forEach { t ->
            val o = JSONObject()
            o.put("id", t.id)
            o.put("label", t.label)
            o.put("tabKey", t.tabKey)
            o.put("iconKey", t.iconKey)
            arr.put(o)
        }
        p(c).edit().putString("custom_grid_3x3_json", arr.toString()).apply()
    }

    fun isBubbleInlineSettingsEnabled(c: Context) = p(c).getBoolean("bubble_inline_settings", true)
    fun setBubbleInlineSettingsEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("bubble_inline_settings", v).apply()

    fun isBubbleAutoDockEnabled(c: Context) = p(c).getBoolean("bubble_autodock_4s", true)
    fun setBubbleAutoDockEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("bubble_autodock_4s", v).apply()
}

object DashPilotAutoUpdaterHelper {
    fun installApkFile(context: Context, apkFile: File): Boolean {
        return try {
            if (!apkFile.exists() || apkFile.length() <= 0L) return false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (!context.packageManager.canRequestPackageInstalls()) {
                    val settingsIntent = Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}")
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(settingsIntent)
                    return false
                }
            }
            val authority = "${context.packageName}.fileprovider"
            val uri: Uri = FileProvider.getUriForFile(context, authority, apkFile)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun downloadAndInstallApk(
        context: Context,
        apkUrl: String,
        versionName: String,
        onStatus: (String) -> Unit
    ) {
        try {
            val fileName = "DashPilotAuto-v${versionName}.apk"
            val targetFile = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), fileName)
            if (targetFile.exists() && targetFile.length() > 100_000L) {
                onStatus("Descarga lista (100%). Abriendo instalador de v$versionName...")
                if (installApkFile(context, targetFile)) return
            }
            if (targetFile.exists()) {
                targetFile.delete()
            }
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val request = DownloadManager.Request(Uri.parse(apkUrl))
                .setTitle("DashPilotAuto v$versionName")
                .setDescription("Descargando actualización automática...")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                .setDestinationUri(Uri.fromFile(targetFile))
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(true)

            val downloadId = dm.enqueue(request)
            onStatus("Descargando v$versionName (0%)...")

            val handler = Handler(Looper.getMainLooper())
            val pollRunnable = object : Runnable {
                override fun run() {
                    val q = DownloadManager.Query().setFilterById(downloadId)
                    dm.query(q)?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val statusIdx = cursor.getColumnIndex("status")
                            val bytesIdx = cursor.getColumnIndex("bytes_so_far")
                            val totalIdx = cursor.getColumnIndex("total_size")
                            val status = if (statusIdx >= 0) cursor.getInt(statusIdx) else -1
                            val soFar = if (bytesIdx >= 0) cursor.getLong(bytesIdx) else 0L
                            val total = if (totalIdx >= 0) cursor.getLong(totalIdx) else -1L

                            when (status) {
                                DownloadManager.STATUS_RUNNING, DownloadManager.STATUS_PENDING -> {
                                    val pct = if (total > 0L) ((soFar * 100L) / total).toInt().coerceIn(0, 99) else 0
                                    onStatus("Descargando v$versionName ($pct%)...")
                                    handler.postDelayed(this, 450L)
                                }
                                DownloadManager.STATUS_SUCCESSFUL -> {
                                    onStatus("Descarga completada (100%). Lanzando instalador...")
                                    handler.postDelayed({
                                        installApkFile(context, targetFile)
                                    }, 250L)
                                }
                                DownloadManager.STATUS_FAILED -> {
                                    onStatus("Error al descargar el APK. Verifica la URL o conexión.")
                                }
                                else -> handler.postDelayed(this, 500L)
                            }
                        }
                    }
                }
            }
            handler.postDelayed(pollRunnable, 300L)
        } catch (e: Exception) {
            onStatus("Error en actualización: ${e.message ?: "fallo desconocido"}")
        }
    }
}
