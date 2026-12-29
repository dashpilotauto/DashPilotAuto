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

data class ClanSummary(
    val position: Int = 1,
    val id: Int = 0,
    val name: String = "",
    val tag: String = "",
    val description: String = "",
    val inviteCode: String = "",
    val maxMembers: Int = 15,
    val memberCount: Int = 0,
    val totalEarnings: Double = 0.0,
    val totalOrders: Int = 0,
    val totalXp: Int = 0,
    val isMine: Boolean = false
)

data class ClanMemberItem(
    val userId: Int = 0,
    val username: String = "",
    val role: String = "member",
    val totalEarnings: Double = 0.0,
    val acceptedOrders: Int = 0,
    val xpPoints: Int = 0,
    val userLevel: Int = 1,
    val rankTier: String = "Bronce I"
)

data class MyClanInfo(
    val id: Int = 0,
    val name: String = "",
    val tag: String = "",
    val description: String = "",
    val inviteCode: String = "",
    val maxMembers: Int = 15,
    val isLeader: Boolean = false,
    val totalEarnings: Double = 0.0,
    val totalOrders: Int = 0,
    val totalXp: Int = 0,
    val members: List<ClanMemberItem> = emptyList()
)

data class BlitzChallengeItem(
    val id: Int = 0,
    val title: String = "",
    val description: String = "",
    val scope: String = "individual",
    val metric: String = "orders",
    val targetValue: Double = 1.0,
    val progress: Double = 0.0,
    val progressPct: Float = 0f,
    val completed: Boolean = false,
    val claimed: Boolean = false,
    val canClaim: Boolean = false,
    val requiresClan: Boolean = false,
    val rewardXp: Int = 0,
    val rewardDiamonds: Int = 0,
    val rewardHours: Int = 0,
    val startsAtMs: Long = 0L,
    val endsAtMs: Long = 0L
)

data class ClanChatMessage(
    val id: Int = 0,
    val userId: Int = 0,
    val username: String = "",
    val role: String = "member",
    val message: String = "",
    val isPinned: Boolean = false,
    val createdAtMs: Long = 0L,
    val canDelete: Boolean = false
)

data class ClanChatUiState(
    val isLoading: Boolean = false,
    val messages: List<ClanChatMessage> = emptyList()
)

data class ClanDuelSide(
    val id: Int = 0,
    val name: String = "",
    val tag: String = "",
    val score: Double = 0.0,
    val orders: Int = 0
)

data class ClanDuelInfo(
    val id: Int = 0,
    val weekKey: String = "",
    val endsAtMs: Long = 0L,
    val status: String = "active",
    val rewardDiamonds: Int = 75,
    val rewardHours: Int = 6,
    val clanA: ClanDuelSide = ClanDuelSide(),
    val clanB: ClanDuelSide = ClanDuelSide()
)

data class DashPassLevel(
    val level: Int = 1,
    val requiredPoints: Int = 200,
    val unlocked: Boolean = false,
    val freeRewardLabel: String = "",
    val proRewardLabel: String = "",
    val freeClaimed: Boolean = false,
    val proClaimed: Boolean = false
)

data class DashPassUiState(
    val isLoading: Boolean = false,
    val seasonNumber: Int = 1,
    val points: Int = 0,
    val currentLevel: Int = 0,
    val proUnlocked: Boolean = false,
    val levels: List<DashPassLevel> = emptyList()
)

data class ClansBlitzUiState(
    val isLoading: Boolean = false,
    val topClans: List<ClanSummary> = emptyList(),
    val myClan: MyClanInfo? = null,
    val activeDuel: ClanDuelInfo? = null,
    val challenges: List<BlitzChallengeItem> = emptyList(),
    val cooldownUntilMs: Long = 0L,
    val error: String? = null
)

object RankedManager {
    private const val BACKEND_BASE_URL = "https://dashpilot-billing.ofrankandrade.workers.dev"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(RankedUiState())
    val state: StateFlow<RankedUiState> = _state.asStateFlow()

    private val _shopMissions = MutableStateFlow(ShopMissionsUiState())
    val shopMissions: StateFlow<ShopMissionsUiState> = _shopMissions.asStateFlow()

    private val _clansBlitz = MutableStateFlow(ClansBlitzUiState())
    val clansBlitz: StateFlow<ClansBlitzUiState> = _clansBlitz.asStateFlow()

    private val _clanChat = MutableStateFlow(ClanChatUiState())
    val clanChat: StateFlow<ClanChatUiState> = _clanChat.asStateFlow()

    private val _dashPass = MutableStateFlow(DashPassUiState())
    val dashPass: StateFlow<DashPassUiState> = _dashPass.asStateFlow()

    private val _openClansTabSignal = MutableStateFlow(0)
    val openClansTabSignal: StateFlow<Int> = _openClansTabSignal.asStateFlow()
    private val clansFetchInFlight = java.util.concurrent.atomic.AtomicBoolean(false)

    fun requestOpenClansTab() {
        _openClansTabSignal.value += 1
    }

    fun acknowledgeOpenClansTab() {
        _openClansTabSignal.value = 0
    }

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

    fun fetchClansAndBlitz(context: Context? = null) {
        if (!clansFetchInFlight.compareAndSet(false, true)) return
        val appCtx = context?.applicationContext
        val auth = AuthManager.state.value
        _clansBlitz.value = _clansBlitz.value.copy(isLoading = true, error = null)
        scope.launch {
            try {
            runCatching {
                val conn = (URL("$BACKEND_BASE_URL/clans/overview").openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    requestMethod = "GET"
                    connectTimeout = 10000
                    readTimeout = 12000
                    if (auth.isLoggedIn && auth.sessionToken.isNotBlank()) {
                        setRequestProperty("Authorization", "Bearer ${auth.sessionToken}")
                    }
                }
                val code = conn.responseCode
                val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                conn.disconnect()
                if (code !in 200..299) error("Error HTTP $code")
                val json = JSONObject(body)

                val topList = mutableListOf<ClanSummary>()
                val topArr = json.optJSONArray("topClans")
                if (topArr != null) {
                    for (i in 0 until topArr.length()) {
                        val o = topArr.getJSONObject(i)
                        topList.add(
                            ClanSummary(
                                position = o.optInt("position", i + 1),
                                id = o.optInt("id", 0),
                                name = o.optString("name", ""),
                                tag = o.optString("tag", ""),
                                description = o.optString("description", ""),
                                inviteCode = o.optString("inviteCode", ""),
                                maxMembers = o.optInt("maxMembers", 15),
                                memberCount = o.optInt("memberCount", 0),
                                totalEarnings = o.optDouble("totalEarnings", 0.0),
                                totalOrders = o.optInt("totalOrders", 0),
                                totalXp = o.optInt("totalXp", 0),
                                isMine = o.optBoolean("isMine", false)
                            )
                        )
                    }
                }

                val myObj = json.optJSONObject("myClan")
                val myClan = if (myObj != null) {
                    val mList = mutableListOf<ClanMemberItem>()
                    val mArr = myObj.optJSONArray("members")
                    if (mArr != null) {
                        for (i in 0 until mArr.length()) {
                            val mo = mArr.getJSONObject(i)
                            mList.add(
                                ClanMemberItem(
                                    userId = mo.optInt("userId", 0),
                                    username = mo.optString("username", "Driver"),
                                    role = mo.optString("role", "member"),
                                    totalEarnings = mo.optDouble("totalEarnings", 0.0),
                                    acceptedOrders = mo.optInt("acceptedOrders", 0),
                                    xpPoints = mo.optInt("xpPoints", 0),
                                    userLevel = mo.optInt("userLevel", 1),
                                    rankTier = mo.optString("rankTier", "Bronce I")
                                )
                            )
                        }
                    }
                    MyClanInfo(
                        id = myObj.optInt("id", 0),
                        name = myObj.optString("name", ""),
                        tag = myObj.optString("tag", ""),
                        description = myObj.optString("description", ""),
                        inviteCode = myObj.optString("inviteCode", ""),
                        maxMembers = myObj.optInt("maxMembers", 15),
                        isLeader = myObj.optBoolean("isLeader", false),
                        totalEarnings = myObj.optDouble("totalEarnings", 0.0),
                        totalOrders = myObj.optInt("totalOrders", 0),
                        totalXp = myObj.optInt("totalXp", 0),
                        members = mList
                    )
                } else null

                val chList = mutableListOf<BlitzChallengeItem>()
                val chArr = json.optJSONArray("challenges")
                if (chArr != null) {
                    for (i in 0 until chArr.length()) {
                        val co = chArr.getJSONObject(i)
                        chList.add(
                            BlitzChallengeItem(
                                id = co.optInt("id", 0),
                                title = co.optString("title", ""),
                                description = co.optString("description", ""),
                                scope = co.optString("scope", "individual"),
                                metric = co.optString("metric", "orders"),
                                targetValue = co.optDouble("targetValue", 1.0),
                                progress = co.optDouble("progress", 0.0),
                                progressPct = co.optDouble("progressPct", 0.0).toFloat().coerceIn(0f, 1f),
                                completed = co.optBoolean("completed", false),
                                claimed = co.optBoolean("claimed", false),
                                canClaim = co.optBoolean("canClaim", false),
                                requiresClan = co.optBoolean("requiresClan", false),
                                rewardXp = co.optInt("rewardXp", 0),
                                rewardDiamonds = co.optInt("rewardDiamonds", 0),
                                rewardHours = co.optInt("rewardHours", 0),
                                startsAtMs = co.optLong("startsAtMs", 0L),
                                endsAtMs = co.optLong("endsAtMs", 0L)
                            )
                        )
                    }
                }

                val duelObj = json.optJSONObject("activeDuel")
                val activeDuel = if (duelObj != null) {
                    val ca = duelObj.optJSONObject("clanA")
                    val cb = duelObj.optJSONObject("clanB")
                    if (ca != null && cb != null) {
                        ClanDuelInfo(
                            id = duelObj.optInt("id", 0),
                            weekKey = duelObj.optString("weekKey", ""),
                            endsAtMs = duelObj.optLong("endsAtMs", 0L),
                            status = duelObj.optString("status", "active"),
                            rewardDiamonds = duelObj.optInt("rewardDiamonds", 75),
                            rewardHours = duelObj.optInt("rewardHours", 6),
                            clanA = ClanDuelSide(ca.optInt("id", 0), ca.optString("name", ""), ca.optString("tag", ""), ca.optDouble("score", 0.0), ca.optInt("orders", 0)),
                            clanB = ClanDuelSide(cb.optInt("id", 0), cb.optString("name", ""), cb.optString("tag", ""), cb.optDouble("score", 0.0), cb.optInt("orders", 0))
                        )
                    } else null
                } else null

                ClansBlitzUiState(
                    isLoading = false,
                    topClans = topList,
                    myClan = myClan,
                    activeDuel = activeDuel,
                    challenges = chList,
                    cooldownUntilMs = json.optLong("cooldownUntilMs", 0L),
                    error = null
                )
            }.onSuccess {
                _clansBlitz.value = it
                if (appCtx != null) {
                    runCatching { BlitzNotificationHelper.evaluateAndNotify(appCtx, it) }
                }
            }.onFailure { e ->
                _clansBlitz.value = _clansBlitz.value.copy(
                    isLoading = false,
                    error = "No se pudieron cargar clanes/retos: ${e.message}"
                )
            }
            } finally {
                clansFetchInFlight.set(false)
            }
        }
    }

    private fun postAuthedClanAction(
        path: String,
        payload: JSONObject,
        onSuccessExtra: (() -> Unit)? = null,
        onResult: (Boolean, String) -> Unit
    ) {
        val auth = AuthManager.state.value
        if (!auth.isLoggedIn || auth.sessionToken.isBlank()) {
            onResult(false, "Inicia sesión para realizar esta acción.")
            return
        }
        scope.launch {
            val result = runCatching {
                val conn = (URL("$BACKEND_BASE_URL$path").openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    requestMethod = "POST"
                    connectTimeout = 10000
                    readTimeout = 12000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("Authorization", "Bearer ${auth.sessionToken}")
                }
                conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                conn.disconnect()
                val json = JSONObject(body.ifBlank { "{}" })
                if (code in 200..299 && json.optBoolean("ok", true) && !json.has("error")) {
                    onSuccessExtra?.invoke()
                    fetchClansAndBlitz()
                    true to json.optString("message", "Operación completada.")
                } else {
                    if (json.has("cooldownUntilMs")) {
                        _clansBlitz.value = _clansBlitz.value.copy(cooldownUntilMs = json.optLong("cooldownUntilMs", 0L))
                    }
                    false to json.optString("error", "Error HTTP $code")
                }
            }.getOrElse { e ->
                false to "Error de conexión: ${e.message}"
            }
            kotlinx.coroutines.withContext(Dispatchers.Main) {
                onResult(result.first, result.second)
            }
        }
    }

    fun createClan(name: String, tag: String, description: String, onResult: (Boolean, String) -> Unit) {
        postAuthedClanAction(
            "/clans/create",
            JSONObject().put("name", name.trim()).put("tag", tag.trim().uppercase()).put("description", description.trim()),
            onResult = onResult
        )
    }

    fun joinClan(codeOrId: String, isInviteCode: Boolean, onResult: (Boolean, String) -> Unit) {
        val payload = if (isInviteCode) {
            JSONObject().put("inviteCode", codeOrId.trim().uppercase())
        } else {
            JSONObject().put("clanId", codeOrId.toIntOrNull() ?: 0)
        }
        postAuthedClanAction("/clans/join", payload, onResult = onResult)
    }

    fun fetchClanChat() {
        val auth = AuthManager.state.value
        if (!auth.isLoggedIn || auth.sessionToken.isBlank()) return
        _clanChat.value = _clanChat.value.copy(isLoading = true)
        scope.launch {
            runCatching {
                val conn = (URL("$BACKEND_BASE_URL/clans/messages").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"; connectTimeout = 10000; readTimeout = 12000
                    setRequestProperty("Authorization", "Bearer ${auth.sessionToken}")
                }
                val code = conn.responseCode
                val body = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
                conn.disconnect()
                if (code !in 200..299) error("HTTP $code")
                val arr = JSONObject(body).optJSONArray("messages")
                val list = mutableListOf<ClanChatMessage>()
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        list.add(
                            ClanChatMessage(
                                id = o.optInt("id", 0),
                                userId = o.optInt("userId", 0),
                                username = o.optString("username", "Driver"),
                                role = o.optString("role", "member"),
                                message = o.optString("message", ""),
                                isPinned = o.optBoolean("isPinned", false),
                                createdAtMs = o.optLong("createdAtMs", 0L),
                                canDelete = o.optBoolean("canDelete", false)
                            )
                        )
                    }
                }
                list
            }.onSuccess {
                _clanChat.value = ClanChatUiState(isLoading = false, messages = it)
            }.onFailure {
                _clanChat.value = _clanChat.value.copy(isLoading = false)
            }
        }
    }

    fun sendClanChatMessage(message: String, onResult: (Boolean, String) -> Unit) {
        postAuthedClanAction(
            "/clans/messages",
            JSONObject().put("message", message.trim()),
            onSuccessExtra = { fetchClanChat() },
            onResult = onResult
        )
    }

    fun moderateClanMessage(messageId: Int, action: String, onResult: (Boolean, String) -> Unit) {
        postAuthedClanAction(
            "/clans/messages/moderate",
            JSONObject().put("messageId", messageId).put("action", action),
            onSuccessExtra = { fetchClanChat() },
            onResult = onResult
        )
    }

    fun fetchDashPass() {
        val auth = AuthManager.state.value
        if (!auth.isLoggedIn || auth.sessionToken.isBlank()) return
        _dashPass.value = _dashPass.value.copy(isLoading = true)
        scope.launch {
            runCatching {
                val conn = (URL("$BACKEND_BASE_URL/dashpass/overview").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"; connectTimeout = 10000; readTimeout = 12000
                    setRequestProperty("Authorization", "Bearer ${auth.sessionToken}")
                }
                val code = conn.responseCode
                val body = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
                conn.disconnect()
                if (code !in 200..299) error("HTTP $code")
                val j = JSONObject(body)
                val arr = j.optJSONArray("levels")
                val lvs = mutableListOf<DashPassLevel>()
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        lvs.add(
                            DashPassLevel(
                                level = o.optInt("level", i + 1),
                                requiredPoints = o.optInt("requiredPoints", 200),
                                unlocked = o.optBoolean("unlocked", false),
                                freeRewardLabel = o.optString("freeRewardLabel", ""),
                                proRewardLabel = o.optString("proRewardLabel", ""),
                                freeClaimed = o.optBoolean("freeClaimed", false),
                                proClaimed = o.optBoolean("proClaimed", false)
                            )
                        )
                    }
                }
                DashPassUiState(
                    isLoading = false,
                    seasonNumber = j.optInt("seasonNumber", 1),
                    points = j.optInt("points", 0),
                    currentLevel = j.optInt("currentLevel", 0),
                    proUnlocked = j.optBoolean("proUnlocked", false),
                    levels = lvs
                )
            }.onSuccess {
                _dashPass.value = it
            }.onFailure {
                _dashPass.value = _dashPass.value.copy(isLoading = false)
            }
        }
    }

    fun claimDashPassLevel(context: Context, level: Int, track: String, onResult: (Boolean, String) -> Unit) {
        postAuthedClanAction(
            "/dashpass/claim",
            JSONObject().put("level", level).put("track", track),
            onSuccessExtra = {
                fetchDashPass()
                AuthManager.syncProfileInBackground(context)
            },
            onResult = onResult
        )
    }

    fun leaveClan(onResult: (Boolean, String) -> Unit) {
        postAuthedClanAction("/clans/leave", JSONObject(), onResult = onResult)
    }

    fun claimBlitzReward(context: Context, challengeId: Int, onResult: (Boolean, String) -> Unit) {
        postAuthedClanAction(
            "/blitz/claim",
            JSONObject().put("challengeId", challengeId),
            onSuccessExtra = {
                AuthManager.syncProfileInBackground(context)
                fetchLeaderboard()
            },
            onResult = onResult
        )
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
