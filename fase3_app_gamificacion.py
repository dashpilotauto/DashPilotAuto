from pathlib import Path

billing = Path("app/src/main/java/com/dashpilotauto/app/billing")

# 1. Actualizar RankedManager.kt con Tienda de Diamantes, Misiones Diarias y Temporadas
(billing / "RankedManager.kt").write_text('''package com.dashpilotauto.app.billing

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
    val rankTier: String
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

    fun fetchShopAndMissions() {
        val auth = AuthManager.state.value
        _shopMissions.value = _shopMissions.value.copy(isLoading = true, error = null)
        scope.launch {
            runCatching {
                val q = "username=${URLEncoder.encode(auth.username, "UTF-8")}&email=${URLEncoder.encode(auth.email, "UTF-8")}"
                val conn = (URL("$BACKEND_BASE_URL/shop-and-missions?$q").openConnection() as HttpURLConnection).apply {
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
                postJson("$BACKEND_BASE_URL/redeem-diamonds", payload)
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
                postJson("$BACKEND_BASE_URL/claim-mission", payload)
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
                postJson("$BACKEND_BASE_URL/sync-stats", payload)
            }
        }
    }

    private fun postJson(urlStr: String, payload: JSONObject): Pair<Int, String> {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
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
''', encoding="utf-8")
print("✅ RankedManager.kt actualizado con Tienda de Diamantes, Misiones y Temporadas.")

# 2. Actualizar RankedScreen.kt con 3 pestañas: Ranked, Misiones Diarias y Tienda 💎
(billing / "RankedScreen.kt").write_text('''package com.dashpilotauto.app.billing

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.MilitaryTech
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

private fun rankColor(tier: String): Color {
    val t = tier.lowercase()
    return when {
        t.startsWith("leyenda") -> Color(0xFFF43F5E)
        t.startsWith("diamante") -> Color(0xFF38BDF8)
        t.startsWith("platino") -> Color(0xFFA78BFA)
        t.startsWith("oro") -> Color(0xFFFACC15)
        t.startsWith("plata") -> Color(0xFFCBD5E1)
        else -> Color(0xFFCD7F32)
    }
}

private fun nextRankTarget(score: Int): Pair<String, Int> = when {
    score < 350 -> "Bronce III" to 350
    score < 900 -> "Plata II" to 900
    score < 1800 -> "Oro I" to 1800
    score < 4000 -> "Platino I" to 4000
    score < 7600 -> "Diamante I" to 7600
    score < 13500 -> "Leyenda" to 13500
    else -> "Máximo" to 13500
}

@Composable
fun RankedScreen(scrollable: Boolean = true) {
    val context = LocalContext.current
    val auth by AuthManager.state.collectAsState()
    val ui by RankedManager.state.collectAsState()
    val sm by RankedManager.shopMissions.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) } // 0=Ranked, 1=Misiones, 2=Tienda
    var actionMsg by remember { mutableStateOf("") }
    var actionErr by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        RankedManager.fetchLeaderboard()
        RankedManager.fetchShopAndMissions()
    }

    val myScore = auth.xpPoints + auth.totalEarnings.toInt()
    val (nextTier, targetScore) = nextRankTarget(myScore)
    val progress = (myScore.toFloat() / targetScore.toFloat()).coerceIn(0f, 1f)
    val myColor = rankColor(auth.rankTier)
    val accent = Color(0xFF22C55E)
    val cyan = Color(0xFF38BDF8)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Encabezado + Temporada
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = Color(0xFFFACC15), modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(8.dp))
                Column {
                    Text("Ranked • Temporada ${sm.seasonNumber}", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                    Text(
                        if (sm.seasonWins > 0) "🏆 ${sm.seasonWins}x Campeón • 💎 ${sm.userDiamonds} disponibles"
                        else "💎 ${sm.userDiamonds} diamantes disponibles",
                        color = cyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Button(
                onClick = {
                    RankedManager.fetchLeaderboard()
                    RankedManager.fetchShopAndMissions()
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = cyan, modifier = Modifier.size(18.dp))
            }
        }

        // Selector de Sub-pestañas: Ranked / Misiones / Tienda 💎
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0F172A), RoundedCornerShape(14.dp))
                .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(14.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("Ranked", "Misiones", "Tienda 💎").forEachIndexed { idx, label ->
                val sel = selectedTab == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (sel) cyan else Color.Transparent)
                        .clickable { selectedTab = idx; actionMsg = "" }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (sel) Color(0xFF04111F) else Color(0xFF94A3B8),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 12.sp
                    )
                }
            }
        }

        if (actionMsg.isNotBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (actionErr) Color(0xFF451A2B) else Color(0xFF0B291E), RoundedCornerShape(12.dp))
                    .border(1.dp, if (actionErr) Color(0xFFF87171) else accent, RoundedCornerShape(12.dp))
                    .padding(10.dp)
            ) {
                Text(actionMsg, color = if (actionErr) Color(0xFFFDA4AF) else accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        if (selectedTab == 0) {
            // Tarjeta de rango actual
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.horizontalGradient(listOf(Color(0xFF0F172A), Color(0xFF172554))), RoundedCornerShape(18.dp))
                    .border(1.5.dp, myColor.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(myColor.copy(alpha = 0.2f))
                                .border(2.dp, myColor, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.WorkspacePremium, contentDescription = null, tint = myColor, modifier = Modifier.size(26.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(auth.displayId, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text("Jerarquía: ${auth.rankTier.uppercase()}", color = myColor, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(String.format(Locale.US, "$%.2f", auth.totalEarnings), color = accent, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                        Text("Nv.${auth.userLevel} • 💎 ${auth.diamonds} • ${auth.acceptedOrders} ord", color = Color(0xFFCBD5E1), fontSize = 11.sp)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Progreso a $nextTier", color = Color(0xFF94A3B8), fontSize = 11.sp)
                        Text("$myScore / $targetScore pts", color = myColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(999.dp)),
                        color = myColor,
                        trackColor = Color(0xFF1E293B)
                    )
                }
            }

            if (ui.isLoading) {
                Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = accent)
                }
            } else if (ui.error != null) {
                Text(ui.error!!, color = Color(0xFFF87171), fontSize = 13.sp)
            } else {
                val top3 = ui.drivers.take(3)
                if (top3.isNotEmpty()) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        top3.forEach { d ->
                            val medalColor = when (d.position) {
                                1 -> Color(0xFFFACC15)
                                2 -> Color(0xFFCBD5E1)
                                else -> Color(0xFFCD7F32)
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .background(Color(0xFF0F172A), RoundedCornerShape(14.dp))
                                    .border(1.5.dp, medalColor.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                                    .padding(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Rounded.MilitaryTech, contentDescription = null, tint = medalColor, modifier = Modifier.size(26.dp))
                                Text("#${d.position}", color = medalColor, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                                Text(d.displayName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(String.format(Locale.US, "$%.0f", d.totalEarnings), color = accent, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                                Text(d.rankTier, color = rankColor(d.rankTier), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ui.drivers.forEach { d ->
                        val tierCol = rankColor(d.rankTier)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF0F172A), RoundedCornerShape(12.dp))
                                .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Text(
                                    "#${d.position}",
                                    color = if (d.position <= 3) Color(0xFFFACC15) else Color(0xFF94A3B8),
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 14.sp,
                                    modifier = Modifier.width(34.dp)
                                )
                                Column {
                                    Text(d.displayName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(d.rankTier, color = tierCol, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        Text("• Nv.${d.userLevel} • 💎 ${d.diamonds} • ${d.acceptedOrders} ord", color = Color(0xFF94A3B8), fontSize = 11.sp)
                                    }
                                }
                            }
                            Text(String.format(Locale.US, "$%.2f", d.totalEarnings), color = accent, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                        }
                    }
                }
            }
        } else if (selectedTab == 1) {
            // MISIONES DIARIAS
            if (sm.missions.isEmpty()) {
                Text("No hay misiones activas hoy.", color = Color(0xFF94A3B8), fontSize = 13.sp)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    sm.missions.forEach { m ->
                        val curOrd = sm.userOrders.coerceAtMost(m.targetOrders)
                        val mProg = (curOrd.toFloat() / m.targetOrders.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                        val canClaim = !m.claimed && sm.userOrders >= m.targetOrders

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF0F172A), RoundedCornerShape(16.dp))
                                .border(1.dp, if (canClaim) accent else Color(0xFF1E293B), RoundedCornerShape(16.dp))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(
                                        if (m.claimed) Icons.Rounded.CheckCircle else Icons.Rounded.Flag,
                                        contentDescription = null,
                                        tint = if (m.claimed) accent else cyan,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column {
                                        Text(m.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        if (m.description.isNotBlank()) {
                                            Text(m.description, color = Color(0xFF94A3B8), fontSize = 12.sp)
                                        }
                                    }
                                }
                                Text("+${m.rewardXp} XP • +${m.rewardDiamonds} 💎", color = Color(0xFFFACC15), fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                            }
                            LinearProgressIndicator(
                                progress = { mProg },
                                modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(999.dp)),
                                color = if (canClaim || m.claimed) accent else cyan,
                                trackColor = Color(0xFF1E293B)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Progreso: $curOrd / ${m.targetOrders} órdenes", color = Color(0xFFCBD5E1), fontSize = 11.sp)
                                Button(
                                    onClick = {
                                        RankedManager.claimMission(context, m.id) { ok, msg ->
                                            actionErr = !ok
                                            actionMsg = msg
                                        }
                                    },
                                    enabled = canClaim,
                                    colors = ButtonDefaults.buttonColors(containerColor = if (m.claimed) Color(0xFF1E293B) else accent),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(
                                        text = if (m.claimed) "Reclamada" else "Reclamar",
                                        color = if (m.claimed) Color(0xFF94A3B8) else Color.Black,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // TIENDA DE DIAMANTES
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                sm.shopItems.forEach { item ->
                    val canBuy = sm.userDiamonds >= item.costDiamonds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF0F172A), RoundedCornerShape(16.dp))
                            .border(1.dp, if (canBuy) cyan else Color(0xFF1E293B), RoundedCornerShape(16.dp))
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Storefront, contentDescription = null, tint = cyan, modifier = Modifier.size(26.dp))
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(item.title, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                                Text("Se suma directo a tu membresía PRO", color = Color(0xFF94A3B8), fontSize = 11.sp)
                            }
                        }
                        Button(
                            onClick = {
                                RankedManager.redeemDiamonds(context, item.id) { ok, msg ->
                                    actionErr = !ok
                                    actionMsg = msg
                                }
                            },
                            enabled = canBuy,
                            colors = ButtonDefaults.buttonColors(containerColor = if (canBuy) accent else Color(0xFF1E293B)),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = "💎 ${item.costDiamonds}",
                                color = if (canBuy) Color.Black else Color(0xFF94A3B8),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
        }
    }
}
''', encoding="utf-8")
print("✅ RankedScreen.kt actualizado con Ranked, Misiones Diarias y Tienda de Diamantes.")
