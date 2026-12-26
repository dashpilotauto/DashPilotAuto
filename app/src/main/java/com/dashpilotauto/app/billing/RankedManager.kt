package com.dashpilotauto.app.billing

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class RankedDriver(
    val position: Int,
    val displayName: String,
    val totalEarnings: Double,
    val acceptedOrders: Int,
    val xpPoints: Int,
    val userLevel: Int = 1,
    val diamonds: Int = 0,
    val rankTier: String
)

data class RankedUiState(
    val isLoading: Boolean = false,
    val drivers: List<RankedDriver> = emptyList(),
    val error: String? = null
)

object RankedManager {
    private const val BACKEND_BASE_URL = "https://dashpilot-billing.ofrankandrade.workers.dev"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(RankedUiState())
    val state: StateFlow<RankedUiState> = _state.asStateFlow()

    fun fetchLeaderboard() {
        _state.value = _state.value.copy(isLoading = true, error = null)
        scope.launch {
            runCatching {
                val conn = (URL("$BACKEND_BASE_URL/leaderboard").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 10000
                    readTimeout = 12000
                }
                val code = conn.responseCode
                val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                conn.disconnect()
                if (code !in 200..299) error("Error HTTP $code")

                val arr = JSONObject(body).optJSONArray("leaderboard")
                val list = mutableListOf<RankedDriver>()
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        list.add(
                            RankedDriver(
                                position = o.optInt("position", i + 1),
                                displayName = o.optString("displayName", "Driver"),
                                totalEarnings = o.optDouble("totalEarnings", 0.0),
                                acceptedOrders = o.optInt("acceptedOrders", 0),
                                xpPoints = o.optInt("xpPoints", 0),
                                userLevel = o.optInt("userLevel", 1),
                                diamonds = o.optInt("diamonds", 0),
                                rankTier = o.optString("rankTier", "Bronce I")
                            )
                        )
                    }
                }
                list
            }.onSuccess { list ->
                _state.value = RankedUiState(isLoading = false, drivers = list, error = null)
            }.onFailure { e ->
                _state.value = _state.value.copy(isLoading = false, error = "No se pudo cargar el Ranked: ${e.message}")
            }
        }
    }

    /**
     * Registra ganancias, órdenes aceptadas y XP en Cloudflare D1.
     * Estos datos son acumulativos en la nube y NO se borran al limpiar el historial local.
     */
    fun syncAcceptedOrder(
        context: Context,
        earningsDelta: Double,
        ordersDelta: Int = 1,
        xpDelta: Int = 25
    ) {
        if (earningsDelta <= 0.0 && ordersDelta <= 0 && xpDelta <= 0) return
        val auth = AuthManager.state.value
        val devId = AuthManager.getDeviceId(context)
        scope.launch {
            runCatching {
                val payload = JSONObject().apply {
                    put("username", auth.username)
                    put("email", auth.email)
                    put("deltaDiamonds", 5)
                    put("deviceId", devId)
                    put("deltaEarnings", earningsDelta)
                    put("deltaOrders", ordersDelta)
                    put("deltaXp", xpDelta)
                }
                val conn = (URL("$BACKEND_BASE_URL/sync-stats").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = 10000
                    readTimeout = 12000
                    setRequestProperty("Content-Type", "application/json")
                }
                conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                conn.responseCode
                conn.disconnect()
            }
        }
    }
}
