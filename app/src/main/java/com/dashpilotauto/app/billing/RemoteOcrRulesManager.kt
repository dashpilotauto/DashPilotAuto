package com.dashpilotauto.app.billing

import android.content.Context
import android.os.Build
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

object RemoteOcrRulesManager {

    private const val PREFS_NAME = "dp_remote_ocr_rules"
    private const val KEY_RULES_JSON = "ocr_rules_json"
    private const val TELEMETRY_URL = "https://dashpilot-billing.ofrankandrade.workers.dev/telemetry/ocr-miss"
    private const val MISS_COOLDOWN_MS = 60_000L

    private const val DEFAULT_PAYOUT_PATTERN = "\\$\\s*(\\d+(?:\\.\\d{1,2})?)"
    private const val DEFAULT_MILES_PATTERN = "(\\d+(?:\\.\\d+)?)\\s*(?:mi|miles|millas)"
    private const val DEFAULT_MINUTES_PATTERN = "(\\d+)\\s*(?:min|mins|minutos|minutes)"
    private const val DEFAULT_STOPS_PATTERN = "(\\d+)\\s*(?:paradas|stops|pedidos|orders|entregas|pickups)"

    private val DEFAULT_ACCEPT = listOf("aceptar", "accept")
    private val DEFAULT_DECLINE = listOf("rechazar", "decline", "rechazar oferta", "decline offer")
    private val DEFAULT_CONFIRM_DECLINE = listOf("confirmar rechazo", "confirm decline")
    private val DEFAULT_AR = listOf("aceptación", "aceptacion", "acceptance", "tasa de aceptación")

    data class CompiledRules(
        val version: Int = 1,
        val payoutRegex: Regex = Regex(DEFAULT_PAYOUT_PATTERN, RegexOption.IGNORE_CASE),
        val milesRegex: Regex = Regex(DEFAULT_MILES_PATTERN, RegexOption.IGNORE_CASE),
        val minutesRegex: Regex = Regex(DEFAULT_MINUTES_PATTERN, RegexOption.IGNORE_CASE),
        val stopsRegex: Regex = Regex(DEFAULT_STOPS_PATTERN, RegexOption.IGNORE_CASE),
        val acceptKeywords: List<String> = DEFAULT_ACCEPT,
        val declineKeywords: List<String> = DEFAULT_DECLINE,
        val confirmDeclineKeywords: List<String> = DEFAULT_CONFIRM_DECLINE,
        val arKeywords: List<String> = DEFAULT_AR,
        val platformCues: Map<String, Set<String>> = emptyMap()
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val missCooldowns = ConcurrentHashMap<String, Long>()

    @Volatile
    private var loadedFromPrefs = false

    @Volatile
    private var current: CompiledRules = CompiledRules()

    private fun ensureLoaded(context: Context): CompiledRules {
        if (!loadedFromPrefs) {
            synchronized(this) {
                if (!loadedFromPrefs) {
                    val saved = runCatching {
                        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                            .getString(KEY_RULES_JSON, null)
                    }.getOrNull()
                    if (!saved.isNullOrBlank()) {
                        runCatching { current = parseRules(JSONObject(saved)) }
                    }
                    loadedFromPrefs = true
                }
            }
        }
        return current
    }

    fun updateFromJson(obj: JSONObject?, context: Context) {
        if (obj == null) return
        val compiled = runCatching { parseRules(obj) }.getOrNull() ?: return
        current = compiled
        loadedFromPrefs = true
        runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_RULES_JSON, obj.toString())
                .apply()
        }
    }

    fun reviewCues(context: Context, platform: com.dashpilotauto.app.engine.DeliveryPlatform): Set<String> =
        ensureLoaded(context).platformCues[platform.androidPackage] ?: platform.cues

    fun payoutRegex(context: Context): Regex = ensureLoaded(context).payoutRegex
    fun milesRegex(context: Context): Regex = ensureLoaded(context).milesRegex
    fun minutesRegex(context: Context): Regex = ensureLoaded(context).minutesRegex
    fun stopsRegex(context: Context): Regex = ensureLoaded(context).stopsRegex
    fun acceptKeywords(context: Context): List<String> = ensureLoaded(context).acceptKeywords
    fun declineKeywords(context: Context): List<String> = ensureLoaded(context).declineKeywords
    fun confirmDeclineKeywords(context: Context): List<String> = ensureLoaded(context).confirmDeclineKeywords
    fun arKeywords(context: Context): List<String> = ensureLoaded(context).arKeywords

    fun reportOcrMiss(
        context: Context,
        appPkg: String,
        screenType: String,
        reason: String,
        tokenCount: Int
    ) {
        val cleanPkg = appPkg.trim().ifBlank { "unknown" }.take(64)
        val cleanScreen = screenType.trim().ifBlank { "OFFER" }.take(40)
        val cleanReason = reason.trim().ifBlank { "parse_miss" }.take(80)
        val key = "$cleanPkg|$cleanScreen|$cleanReason"
        val now = SystemClock.elapsedRealtime()
        val prev = missCooldowns[key] ?: 0L
        if (now - prev < MISS_COOLDOWN_MS) return
        if (missCooldowns.size > 64) missCooldowns.clear()
        missCooldowns[key] = now

        val appVer = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
        }.getOrDefault("0").ifBlank { "0" }.take(32)

        scope.launch {
            runCatching {
                val payload = JSONObject()
                    .put("appPkg", cleanPkg)
                    .put("appVersion", appVer)
                    .put("androidSdk", Build.VERSION.SDK_INT)
                    .put("screenType", cleanScreen)
                    .put("reason", cleanReason)
                    .put("tokenCount", tokenCount.coerceIn(0, 500))
                    .toString()

                val conn = (URL(TELEMETRY_URL).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 5000
                    readTimeout = 5000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                }
                conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                conn.responseCode
                conn.disconnect()
            }
        }
    }

    private fun compileSafeRegex(pattern: String?, fallback: String): Regex {
        val candidate = pattern?.trim().orEmpty()
        if (candidate.isNotBlank() && candidate.length <= 240) {
            runCatching { return Regex(candidate, RegexOption.IGNORE_CASE) }
        }
        return Regex(fallback, RegexOption.IGNORE_CASE)
    }

    private fun parseKeywords(arr: JSONArray?, fallback: List<String>): List<String> {
        if (arr == null || arr.length() == 0) return fallback
        val list = ArrayList<String>(arr.length())
        for (i in 0 until minOf(arr.length(), 20)) {
            val v = arr.optString(i, "").trim().lowercase(Locale.ROOT).take(48)
            if (v.isNotBlank()) list.add(v)
        }
        return if (list.isEmpty()) fallback else list
    }

    private fun parseRules(obj: JSONObject): CompiledRules {
        return CompiledRules(
            version = obj.optInt("version", 1).coerceIn(1, 9999),
            payoutRegex = compileSafeRegex(obj.optString("payoutRegex", ""), DEFAULT_PAYOUT_PATTERN),
            milesRegex = compileSafeRegex(obj.optString("milesRegex", ""), DEFAULT_MILES_PATTERN),
            minutesRegex = compileSafeRegex(obj.optString("minutesRegex", ""), DEFAULT_MINUTES_PATTERN),
            stopsRegex = compileSafeRegex(obj.optString("stopsRegex", ""), DEFAULT_STOPS_PATTERN),
            acceptKeywords = parseKeywords(obj.optJSONArray("acceptKeywords"), DEFAULT_ACCEPT),
            declineKeywords = parseKeywords(obj.optJSONArray("declineKeywords"), DEFAULT_DECLINE),
            confirmDeclineKeywords = parseKeywords(obj.optJSONArray("confirmDeclineKeywords"), DEFAULT_CONFIRM_DECLINE),
            arKeywords = parseKeywords(obj.optJSONArray("arKeywords"), DEFAULT_AR),
            platformCues = com.dashpilotauto.app.engine.DeliveryPlatform.entries.associate { platform ->
                val profile = obj.optJSONObject("platformProfiles")?.optJSONObject(platform.androidPackage)
                platform.androidPackage to parseKeywords(profile?.optJSONArray("offerLabels"), platform.cues.toList()).toSet()
            }
        )
    }
}
