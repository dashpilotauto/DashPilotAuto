package com.dashpilotauto.app.engine

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class QuickGateCode(
    val complexKeyword: String,
    val code: String
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("kw", complexKeyword)
        put("code", code)
    }

    companion object {
        fun fromJson(o: JSONObject): QuickGateCode? {
            val kw = o.optString("kw", "").trim()
            val code = o.optString("code", "").trim()
            if (kw.isBlank() || code.isBlank()) return null
            return QuickGateCode(kw, code)
        }
    }
}

data class RouteHudConfig(
    val netProfitEnabled: Boolean = true,
    val costPerMileUsd: Double = 0.28,
    val aptDetectorEnabled: Boolean = true,
    val hiddenTipRadarEnabled: Boolean = true,
    val gateCodes: List<QuickGateCode> = emptyList()
)

data class RouteHudEvaluation(
    val netPayout: Double?,
    val isApartment: Boolean,
    val matchedGateCode: QuickGateCode?,
    val likelyHiddenTip: Boolean
)

object RouteIntelligenceHudEngine {
    private const val PREFS_NAME = "dashpilot_route_hud_v1"
    private val _config = MutableStateFlow(RouteHudConfig())
    val config: StateFlow<RouteHudConfig> = _config.asStateFlow()
    @Volatile private var initialized = false

    private val aptRegex = Regex(
        """\b(?:apt|apartment|unit|bldg|building|suite|ste|floor|fl|depto)\b|#\s*\d+""",
        RegexOption.IGNORE_CASE
    )

    @Synchronized
    fun init(context: Context) {
        if (initialized) return
        val p = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val rawCodes = p.getString("gate_codes_json", "[]") ?: "[]"
        val codes = runCatching {
            val arr = JSONArray(rawCodes)
            (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let(QuickGateCode::fromJson) }
        }.getOrDefault(emptyList())

        _config.value = RouteHudConfig(
            netProfitEnabled = p.getBoolean("net_profit_on", true),
            costPerMileUsd = p.getFloat("cost_per_mile", 0.28f).toDouble().coerceIn(0.05, 1.50),
            aptDetectorEnabled = p.getBoolean("apt_detector_on", true),
            hiddenTipRadarEnabled = p.getBoolean("hidden_tip_on", true),
            gateCodes = codes
        )
        initialized = true
    }

    private fun persist(context: Context, next: RouteHudConfig) {
        val arr = JSONArray().apply { next.gateCodes.forEach { put(it.toJson()) } }
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean("net_profit_on", next.netProfitEnabled)
            .putFloat("cost_per_mile", next.costPerMileUsd.toFloat())
            .putBoolean("apt_detector_on", next.aptDetectorEnabled)
            .putBoolean("hidden_tip_on", next.hiddenTipRadarEnabled)
            .putString("gate_codes_json", arr.toString())
            .apply()
        _config.value = next
    }

    @Synchronized
    fun update(context: Context, transform: (RouteHudConfig) -> RouteHudConfig) {
        init(context)
        persist(context, transform(_config.value))
    }

    @Synchronized
    fun saveGateCode(context: Context, complexKeyword: String, code: String) {
        init(context)
        val kw = complexKeyword.trim()
        val cleanCode = code.trim()
        if (kw.isBlank() || cleanCode.isBlank()) return
        val cur = _config.value
        val filtered = cur.gateCodes.filterNot { it.complexKeyword.equals(kw, ignoreCase = true) }
        persist(context, cur.copy(gateCodes = listOf(QuickGateCode(kw, cleanCode)) + filtered))
    }

    @Synchronized
    fun deleteGateCode(context: Context, complexKeyword: String) {
        init(context)
        val cur = _config.value
        persist(context, cur.copy(gateCodes = cur.gateCodes.filterNot { it.complexKeyword.equals(complexKeyword, ignoreCase = true) }))
    }

    fun copyGateCodeToClipboard(context: Context, item: QuickGateCode) {
        runCatching {
            val cm = context.applicationContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("Gate Code", item.code))
            Toast.makeText(context.applicationContext, "🔑 Código copiado: ${item.code} (${item.complexKeyword})", Toast.LENGTH_SHORT).show()
        }
    }

    fun evaluate(payout: Double, miles: Double, merchant: String, address: String): RouteHudEvaluation {
        val cfg = _config.value
        val net = if (cfg.netProfitEnabled && payout > 0.0) {
            (payout - (miles.coerceAtLeast(0.0) * cfg.costPerMileUsd)).coerceAtLeast(0.0)
        } else null

        val hay = "$address $merchant".trim()
        val matchedGate = if (cfg.aptDetectorEnabled && hay.isNotBlank()) {
            val hayLow = hay.lowercase(Locale.US)
            cfg.gateCodes.firstOrNull { g -> hayLow.contains(g.complexKeyword.lowercase(Locale.US)) }
        } else null

        val isApt = cfg.aptDetectorEnabled && (matchedGate != null || (address.isNotBlank() && aptRegex.containsMatchIn(address)))

        val dpm = if (miles > 0.05) payout / miles else 0.0
        val hiddenTip = cfg.hiddenTipRadarEnabled &&
            payout >= 6.25 &&
            miles in 0.1..7.5 &&
            dpm >= 1.75 &&
            (payout >= 8.50 || (payout % 0.25 == 0.0))

        return RouteHudEvaluation(
            netPayout = net,
            isApartment = isApt,
            matchedGateCode = matchedGate,
            likelyHiddenTip = hiddenTip
        )
    }
}
