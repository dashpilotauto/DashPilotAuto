package com.dashpilotauto.app.billing

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import com.dashpilotauto.app.BuildConfig
import com.dashpilotauto.app.engine.FeatureAudience

data class RemoteFeature(
    val id: Int,
    val tabKey: String,
    val featureKey: String,
    val title: String,
    val description: String,
    val enabled: Boolean,
    val minTier: String,
    val badge: String,
    val configJson: String,
    val sortOrder: Int
)

data class ActiveSeasonInfo(
    val id: Int = 0,
    val name: String = "",
    val endDate: String = "",
    val prize1Hours: Int = 72,
    val prize2Hours: Int = 48,
    val prize3Hours: Int = 24,
    val prize1Diamonds: Int = 300,
    val prize2Diamonds: Int = 200,
    val prize3Diamonds: Int = 100
)

object RemoteFeatureManager {
    private val _activeSeason = MutableStateFlow<ActiveSeasonInfo?>(null)
    val activeSeason: StateFlow<ActiveSeasonInfo?> = _activeSeason

    fun updateActiveSeason(obj: org.json.JSONObject?) {
        if (obj == null) return
        _activeSeason.value = ActiveSeasonInfo(
            id = obj.optInt("id", 0),
            name = obj.optString("name", ""),
            endDate = obj.optString("end_date", ""),
            prize1Hours = obj.optInt("prize1_hours", 72),
            prize2Hours = obj.optInt("prize2_hours", 48),
            prize3Hours = obj.optInt("prize3_hours", 24),
            prize1Diamonds = obj.optInt("prize1_diamonds", 300),
            prize2Diamonds = obj.optInt("prize2_diamonds", 200),
            prize3Diamonds = obj.optInt("prize3_diamonds", 100)
        )
    }

    private const val PREFS = "dashpilot_remote_features"
    private const val KEY_JSON = "features_json"

    @Volatile private var cacheLoaded = false
    private val _features = MutableStateFlow<List<RemoteFeature>>(emptyList())
    val features: StateFlow<List<RemoteFeature>> = _features

    @Synchronized
    fun loadCached(context: Context) {
        if (cacheLoaded) return
        cacheLoaded = true
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_JSON, null) ?: return
        runCatching { _features.value = parseArray(JSONArray(raw)) }
    }

    @Synchronized
    fun updateFromJson(array: JSONArray?, context: Context) {
        if (array == null) return
        val parsed = parseArray(array)
        cacheLoaded = true
        _features.value = parsed
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_JSON, array.toString()).apply()
    }

    fun activeForTab(tabKey: String, tier: LicenseTier = LicenseManager.state.value.activeTier,
                     source: List<RemoteFeature> = _features.value): List<RemoteFeature> =
        source.filter { it.tabKey.equals(tabKey, ignoreCase = true) &&
            permits(it, tier) }.sortedWith(compareBy<RemoteFeature> { it.sortOrder }.thenBy { it.id })

    fun isFeatureEnabled(featureKey: String, defaultValue: Boolean = true,
                         city: String? = null, platform: String? = null): Boolean {
        val matches = _features.value.filter { it.featureKey.equals(featureKey, ignoreCase = true) }
        if (matches.isEmpty()) return defaultValue
        return matches.all { permits(it, LicenseManager.state.value.activeTier, city, platform) }
    }

    private fun permits(feature: RemoteFeature, tier: LicenseTier, city: String? = null,
                        platform: String? = null): Boolean {
        if (!feature.enabled) return false
        val allowedTier = when (feature.minTier.lowercase()) {
            "free", "none" -> true
            "basic" -> tier.includes(LicenseTier.BASIC)
            "pro" -> tier.includes(LicenseTier.PRO)
            "elite" -> tier.includes(LicenseTier.ELITE)
            else -> false
        }
        if (!allowedTier) return false
        return runCatching {
            val config = JSONObject(feature.configJson)
            if (!config.has("audience")) return@runCatching true
            val a = config.getJSONObject("audience")
            fun list(key: String): Set<String> {
                if (!a.has(key)) return emptySet()
                val arr = a.getJSONArray(key)
                require(arr.length() in 1..500)
                return (0 until arr.length()).map { arr.getString(it).trim().lowercase() }.toSet()
            }
            require(a.keys().asSequence().all { it in setOf("minVersionCode","maxVersionCode","rolloutPercent","users","cities","platforms") })
            val user = AuthManager.state.value.username
            FeatureAudience.permits(feature.featureKey, BuildConfig.VERSION_CODE, user, city, platform,
                a.optInt("minVersionCode", 0), a.optInt("maxVersionCode", Int.MAX_VALUE),
                a.optInt("rolloutPercent", 100), list("users"), list("cities"), list("platforms"))
        }.getOrDefault(false)
    }

    private fun parseArray(arr: JSONArray): List<RemoteFeature> {
        val out = mutableListOf<RemoteFeature>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            out.add(
                RemoteFeature(
                    id = o.optInt("id", 0),
                    tabKey = o.optString("tab_key", ""),
                    featureKey = o.optString("feature_key", ""),
                    title = o.optString("title", ""),
                    description = o.optString("description", ""),
                    enabled = FeatureAudience.enabledValue(o.opt("enabled")),
                    minTier = o.optString("min_tier", "free"),
                    badge = o.optString("badge", ""),
                    configJson = o.optString("config_json", "{}"),
                    sortOrder = o.optInt("sort_order", 0)
                )
            )
        }
        return out
    }
}
