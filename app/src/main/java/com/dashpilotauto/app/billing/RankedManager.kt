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
import java.net.URLEncoder

data class RankedDriver(
    val position: Int,
    val displayName: String,
    val totalEarnings: Double,
    val acceptedOrders: Int,
    val xpPoints: Int,
    val userLevel: Int = 1,
    val diamonds: Int = 0,
    val rankTier: String,
    val isVerified: Boolean = false
)

data class RankedUiState(
    val isLoading: Boolean = false,
    val drivers: List<RankedDriver> = emptyList(),
    val error: String? = null
)

data class DiamondShopItem(
    val id: String,
    val title: String,
    val hours: Int,
    val costDiamonds: Int
)

data class DailyMissionItem(
    val id: Int,
    val title: String,
    val description: String,
    val targetOrders: Int,
    val rewardXp: Int,
    val rewardDiamonds: Int,
    val claimed: Boolean
)

data class ShopMissionsUiState(
    val isLoading: Boolean = false,
    val seasonNumber: Int = 1,
    val userDiamonds: Int = 0,
    val userOrders: Int = 0,
    val seasonWins: Int = 0,
    val shopItems: List<DiamondShopItem> = emptyList(),
    val missions: List<DailyMissionItem> = emptyList(),
    val error: String? = null
)

object RankedManager {
    private const val BACKEND_BASE_URL = "https://dashpilot-billing.ofrankandrade.workers.dev"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(RankedUiState())
    val state: StateFlow<RankedUiState> = _state.asStateFlow()

    private val _shopMissions = MutableStateFlow(ShopMissionsUiState())
    val shopMissions: StateFlow<ShopMissionsUiState> = _shopMissions.asStateFlow()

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
                                rankTier = o.optString("rankTier", "Bronce I"),
                                isVerified = o.optBoolean("isVerified", false)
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

    fun fetchShopAndMissions() {
        val auth = AuthManager.state.value
        _shopMissions.value = _shopMissions.value.copy(isLoading = true, error = null)
        scope.launch {
            runCatching {
                val q = "username=${URLEncoder.encode(auth.username, "UTF-8")}&email=${URLEncoder.encode(auth.email, "UTF-8")}"
                val conn = (URL("$BACKEND_BASE_URL/shop-and-missions?$q").openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    setRequestProperty("Authorization", "Bearer ${auth.sessionToken}")
                    requestMethod = "GET"
                    connectTimeout = 10000
                    readTimeout = 12000
                }
                val code = conn.responseCode
                val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                conn.disconnect()
                if (code !in 200..299) error("Error HTTP $code")

                val json = JSONObject(body)
                val shopArr = json.optJSONArray("shopItems")
                val shopList = mutableListOf<DiamondShopItem>()
                if (shopArr != null) {
                    for (i in 0 until shopArr.length()) {
                        val o = shopArr.getJSONObject(i)
                        shopList.add(
                            DiamondShopItem(
                                id = o.optString("id", ""),
                                title = o.optString("title", ""),
                                hours = o.optInt("hours", 0),
                                costDiamonds = o.optInt("costDiamonds", 0)
                            )
                        )
                    }
                }

                val mArr = json.optJSONArray("missions")
                val mList = mutableListOf<DailyMissionItem>()
                if (mArr != null) {
                    for (i in 0 until mArr.length()) {
                        val o = mArr.getJSONObject(i)
                        mList.add(
                            DailyMissionItem(
                                id = o.optInt("id", 0),
                                title = o.optString("title", ""),
                                description = o.optString("description", ""),
                                targetOrders = o.optInt("targetOrders", 1),
                                rewardXp = o.optInt("rewardXp", 0),
                                rewardDiamonds = o.optInt("rewardDiamonds", 0),
                                claimed = o.optBoolean("claimed", false)
                            )
                        )
                    }
                }

                ShopMissionsUiState(
                    isLoading = false,
                    seasonNumber = json.optInt("seasonNumber", 1),
                    userDiamonds = json.optInt("userDiamonds", auth.diamonds),
                    userOrders = json.optInt("userOrders", auth.acceptedOrders),
                    seasonWins = json.optInt("seasonWins", 0),
                    shopItems = shopList,
                    missions = mList,
                    error = null
                )
            }.onSuccess { st ->
                _shopMissions.value = st
            }.onFailure { e ->
                _shopMissions.value = _shopMissions.value.copy(isLoading = false, error = "Error: ${e.message}")
            }
        }
    }

    fun redeemDiamonds(context: Context, itemId: String, onResult: (Boolean, String) -> Unit) {
        val auth = AuthManager.state.value
        scope.launch {
            runCatching {
                val payload = JSONObject().apply {
                    put("username", auth.username)
                    put("email", auth.email)
                    put("itemId", itemId)
                }
                postJson("$BACKEND_BASE_URL/redeem-diamonds", payload, auth.sessionToken)
            }.onSuccess { (code, body) ->
                val json = runCatching { JSONObject(body) }.getOrNull()
                if (code in 200..299 && json?.optBoolean("ok") == true) {
                    AuthManager.syncProfileInBackground(context)
                    LicenseManager.refreshFromServer(context)
                    fetchShopAndMissions()
                    onResult(true, json.optString("message", "¡Canje exitoso!"))
                } else {
                    onResult(false, json?.optString("error").orEmpty().ifBlank { "Error HTTP $code" })
                }
            }.onFailure { e ->
                onResult(false, "Sin conexión: ${e.message}")
            }
        }
    }

    fun claimMission(context: Context, missionId: Int, onResult: (Boolean, String) -> Unit) {
        val auth = AuthManager.state.value
        scope.launch {
            runCatching {
                val payload = JSONObject().apply {
                    put("username", auth.username)
                    put("email", auth.email)
                    put("missionId", missionId)
                }
                postJson("$BACKEND_BASE_URL/claim-mission", payload, auth.sessionToken)
            }.onSuccess { (code, body) ->
                val json = runCatching { JSONObject(body) }.getOrNull()
                if (code in 200..299 && json?.optBoolean("ok") == true) {
                    AuthManager.syncProfileInBackground(context)
                    fetchShopAndMissions()
                    onResult(true, json.optString("message", "¡Misión reclamada!"))
                } else {
                    onResult(false, json?.optString("error").orEmpty().ifBlank { "Error HTTP $code" })
                }
            }.onFailure { e ->
                onResult(false, "Sin conexión: ${e.message}")
            }
        }
    }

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
                    put("deviceId", devId)
                    put("deltaEarnings", earningsDelta)
                    put("deltaOrders", ordersDelta)
                    put("deltaXp", xpDelta)
                    put("deltaDiamonds", 5)
                }
                postJson("$BACKEND_BASE_URL/sync-stats", payload, auth.sessionToken)
            }
        }
    }

    private fun postJson(urlStr: String, payload: JSONObject, token: String): Pair<Int, String> {
        require(token.isNotBlank()) { "Inicia sesión" }
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            instanceFollowRedirects = false
            setRequestProperty("Authorization", "Bearer $token")
            doOutput = true
            connectTimeout = 10000
            readTimeout = 12000
            setRequestProperty("Content-Type", "application/json")
        }
        conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        conn.disconnect()
        return code to body
    }
}
