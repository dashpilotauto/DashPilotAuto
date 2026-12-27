package com.dashpilotauto.app.billing

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray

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

object RemoteFeatureManager {
    private const val PREFS = "dashpilot_remote_features"
    private const val KEY_JSON = "features_json"

    private val _features = MutableStateFlow<List<RemoteFeature>>(emptyList())
    val features: StateFlow<List<RemoteFeature>> = _features

    fun loadCached(context: Context) {
        if (_features.value.isNotEmpty()) return
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_JSON, null) ?: return
        runCatching { _features.value = parseArray(JSONArray(raw)) }
    }

    fun updateFromJson(array: JSONArray?, context: Context) {
        if (array == null) return
        val parsed = parseArray(array)
        _features.value = parsed
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_JSON, array.toString()).apply()
    }

    fun activeForTab(tabKey: String): List<RemoteFeature> =
        _features.value.filter { it.tabKey.equals(tabKey, ignoreCase = true) && it.enabled }
            .sortedWith(compareBy<RemoteFeature> { it.sortOrder }.thenBy { it.id })

    fun isFeatureEnabled(featureKey: String, defaultValue: Boolean = true): Boolean {
        val f = _features.value.firstOrNull { it.featureKey.equals(featureKey, ignoreCase = true) }
        return f?.enabled ?: defaultValue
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
                    enabled = o.optInt("enabled", 1) == 1 || o.optBoolean("enabled", true),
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
