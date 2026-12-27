package com.dashpilotauto.app.engine

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale
import kotlin.math.ceil
import kotlin.random.Random

data class MotivationPrize(
    val id: String,
    val title: String,
    val emoji: String,
    val bonusXp: Int = 100,
    val boostMinutes: Int = 0
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("emoji", emoji)
        put("bonusXp", bonusXp)
        put("boostMinutes", boostMinutes)
    }

    companion object {
        fun fromJson(o: JSONObject): MotivationPrize? {
            val id = o.optString("id", "").trim()
            val title = o.optString("title", "").trim()
            if (id.isBlank() || title.isBlank()) return null
            return MotivationPrize(
                id = id,
                title = title,
                emoji = o.optString("emoji", "🎁").ifBlank { "🎁" },
                bonusXp = o.optInt("bonusXp", 100).coerceAtLeast(0),
                boostMinutes = o.optInt("boostMinutes", 0).coerceAtLeast(0)
            )
        }
    }
}

data class TurboChallengePreset(
    val id: String,
    val title: String,
    val description: String,
    val durationMinutes: Int,
    val targetDollars: Double = 0.0,
    val targetOrders: Int = 0,
    val minDpm: Double = 0.0,
    val rewardXp: Int = 300
)

data class ActiveTurboChallenge(
    val presetId: String,
    val title: String,
    val description: String,
    val startedAtMs: Long,
    val deadlineMs: Long,
    val targetDollars: Double,
    val currentDollars: Double,
    val targetOrders: Int,
    val currentOrders: Int,
    val minDpm: Double,
    val rewardXp: Int,
    val completed: Boolean = false
) {
    val progress: Float
        get() = when {
            targetDollars > 0.0 -> (currentDollars / targetDollars).toFloat().coerceIn(0f, 1f)
            targetOrders > 0 -> (currentOrders.toFloat() / targetOrders.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }

    fun toJson(): JSONObject = JSONObject().apply {
        put("presetId", presetId)
        put("title", title)
        put("description", description)
        put("startedAtMs", startedAtMs)
        put("deadlineMs", deadlineMs)
        put("targetDollars", targetDollars)
        put("currentDollars", currentDollars)
        put("targetOrders", targetOrders)
        put("currentOrders", currentOrders)
        put("minDpm", minDpm)
        put("rewardXp", rewardXp)
        put("completed", completed)
    }

    companion object {
        fun fromJson(o: JSONObject): ActiveTurboChallenge? {
            val title = o.optString("title", "").trim()
            if (title.isBlank()) return null
            return ActiveTurboChallenge(
                presetId = o.optString("presetId", "turbo"),
                title = title,
                description = o.optString("description", ""),
                startedAtMs = o.optLong("startedAtMs", 0L),
                deadlineMs = o.optLong("deadlineMs", 0L),
                targetDollars = o.optDouble("targetDollars", 0.0),
                currentDollars = o.optDouble("currentDollars", 0.0),
                targetOrders = o.optInt("targetOrders", 0),
                currentOrders = o.optInt("currentOrders", 0),
                minDpm = o.optDouble("minDpm", 0.0),
                rewardXp = o.optInt("rewardXp", 300),
                completed = o.optBoolean("completed", false)
            )
        }
    }
}

data class ShiftMotivationState(
    val ordersTowardNextChest: Int = 0,
    val availableChests: Int = 1,
    val availableSpins: Int = 1,
    val xpBoostUntilMs: Long = 0L,
    val prizes: List<MotivationPrize> = emptyList(),
    val recentWins: List<String> = emptyList(),
    val activeTurbo: ActiveTurboChallenge? = null,
    val completedTurbosCount: Int = 0,
    val plannerGoalDollars: Double = 150.0,
    val plannerShiftHours: Double = 6.0,
    val shiftStartedAtMs: Long = 0L,
    val earnedToday: Double = 0.0,
    val ordersToday: Int = 0,
    val halfGoalBonusGiven: Boolean = false,
    val fullGoalBonusGiven: Boolean = false,
    val lastBanner: String = "Completa 5 órdenes o alcanza tu meta para desbloquear cofres y giros"
) {
    fun isXpBoostActive(nowMs: Long = System.currentTimeMillis()): Boolean =
        xpBoostUntilMs > nowMs

    fun remainingBoostMinutes(nowMs: Long = System.currentTimeMillis()): Int =
        if (xpBoostUntilMs > nowMs) ((xpBoostUntilMs - nowMs + 59_999L) / 60_000L).toInt() else 0

    fun remainingGoalDollars(): Double = (plannerGoalDollars - earnedToday).coerceAtLeast(0.0)

    fun remainingShiftHours(nowMs: Long = System.currentTimeMillis()): Double {
        if (shiftStartedAtMs <= 0L) return plannerShiftHours.coerceAtLeast(0.5)
        val elapsedHrs = ((nowMs - shiftStartedAtMs).coerceAtLeast(0L) / 3_600_000.0)
        return (plannerShiftHours - elapsedHrs).coerceAtLeast(0.25)
    }

    fun requiredPerHour(nowMs: Long = System.currentTimeMillis()): Double {
        val rem = remainingGoalDollars()
        if (rem <= 0.0) return 0.0
        return rem / remainingShiftHours(nowMs)
    }

    fun estimatedOrdersLeft(): Int {
        val rem = remainingGoalDollars()
        if (rem <= 0.0) return 0
        val avg = if (ordersToday >= 2 && earnedToday > 0.0) (earnedToday / ordersToday).coerceIn(5.0, 25.0) else 8.50
        return ceil(rem / avg).toInt().coerceAtLeast(1)
    }
}

object ShiftMotivationEngine {
    private const val PREFS_NAME = "dashpilot_shift_motivation_v1"
    const val ORDERS_PER_CHEST = 5

    val turboPresets = listOf(
        TurboChallengePreset("t_40_2h", "Sprint $40 en 2 Horas", "Acumula $40.00 en órdenes antes de que acabe el reloj", 120, targetDollars = 40.0, rewardXp = 380),
        TurboChallengePreset("t_25_1h", "Turbo $25 en 1 Hora", "Logra $25.00 en los próximos 60 minutos", 60, targetDollars = 25.0, rewardXp = 260),
        TurboChallengePreset("t_3_dpm", "Francotirador (3 de $1.80+/mi)", "Acepta 3 órdenes de $1.80/mi o más en 90 minutos", 90, targetOrders = 3, minDpm = 1.80, rewardXp = 340),
        TurboChallengePreset("t_5_2h", "Maratón 5 Órdenes", "Acepta 5 órdenes en las próximas 2 horas", 120, targetOrders = 5, rewardXp = 420)
    )

    private val _state = MutableStateFlow(ShiftMotivationState())
    val state: StateFlow<ShiftMotivationState> = _state.asStateFlow()
    @Volatile private var initialized = false

    private fun dayStamp(): String {
        val cal = Calendar.getInstance()
        return "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.DAY_OF_YEAR)}"
    }

    fun defaultPrizes(): List<MotivationPrize> = listOf(
        MotivationPrize("p_x2", "XP x2 durante 1 hora", "⚡", bonusXp = 80, boostMinutes = 60),
        MotivationPrize("p_cafe", "Café Pagado", "☕", bonusXp = 150, boostMinutes = 0),
        MotivationPrize("p_pausa", "Pausa VIP de 15 min", "🎧", bonusXp = 120, boostMinutes = 0),
        MotivationPrize("p_mega", "Cofre Mega XP", "💎", bonusXp = 300, boostMinutes = 0),
        MotivationPrize("p_snack", "Snack de Turno", "🍔", bonusXp = 100, boostMinutes = 0),
        MotivationPrize("p_turbo", "Impulso de Racha", "🔥", bonusXp = 220, boostMinutes = 30)
    )

    private fun loadPrizes(p: android.content.SharedPreferences): List<MotivationPrize> {
        val raw = p.getString("prizes_json", null) ?: return defaultPrizes()
        return runCatching {
            val arr = JSONArray(raw)
            val parsed = (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let(MotivationPrize::fromJson) }
            if (parsed.isEmpty()) defaultPrizes() else parsed
        }.getOrDefault(defaultPrizes())
    }

    private fun persist(context: Context, st: ShiftMotivationState) {
        val p = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val prizesArr = JSONArray().apply { st.prizes.forEach { put(it.toJson()) } }
        val winsArr = JSONArray().apply { st.recentWins.take(10).forEach { put(it) } }
        val edit = p.edit()
            .putString("day_stamp", dayStamp())
            .putInt("orders_toward_chest", st.ordersTowardNextChest)
            .putInt("available_chests", st.availableChests)
            .putInt("available_spins", st.availableSpins)
            .putLong("xp_boost_until", st.xpBoostUntilMs)
            .putString("prizes_json", prizesArr.toString())
            .putString("recent_wins_json", winsArr.toString())
            .putInt("completed_turbos", st.completedTurbosCount)
            .putFloat("planner_goal", st.plannerGoalDollars.toFloat())
            .putFloat("planner_hours", st.plannerShiftHours.toFloat())
            .putLong("shift_started_ms", st.shiftStartedAtMs)
            .putFloat("earned_today", st.earnedToday.toFloat())
            .putInt("orders_today", st.ordersToday)
            .putBoolean("half_goal_bonus", st.halfGoalBonusGiven)
            .putBoolean("full_goal_bonus", st.fullGoalBonusGiven)
        if (st.activeTurbo != null) {
            edit.putString("active_turbo_json", st.activeTurbo.toJson().toString())
        } else {
            edit.remove("active_turbo_json")
        }
        edit.apply()
        _state.value = st
    }

    @Synchronized
    fun init(context: Context) {
        if (initialized) return
        val p = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val today = dayStamp()
        val savedDay = p.getString("day_stamp", today) ?: today
        val isNewDay = savedDay != today

        val winsRaw = p.getString("recent_wins_json", "[]") ?: "[]"
        val wins = runCatching {
            val arr = JSONArray(winsRaw)
            (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }
        }.getOrDefault(emptyList())

        val turbo = p.getString("active_turbo_json", null)?.let {
            runCatching { ActiveTurboChallenge.fromJson(JSONObject(it)) }.getOrNull()
        }

        val loaded = ShiftMotivationState(
            ordersTowardNextChest = p.getInt("orders_toward_chest", 0).coerceIn(0, ORDERS_PER_CHEST - 1),
            availableChests = p.getInt("available_chests", 1).coerceAtLeast(0),
            availableSpins = p.getInt("available_spins", 1).coerceAtLeast(0),
            xpBoostUntilMs = p.getLong("xp_boost_until", 0L),
            prizes = loadPrizes(p),
            recentWins = wins,
            activeTurbo = turbo,
            completedTurbosCount = p.getInt("completed_turbos", 0),
            plannerGoalDollars = p.getFloat("planner_goal", 150f).toDouble().coerceIn(20.0, 2000.0),
            plannerShiftHours = p.getFloat("planner_hours", 6f).toDouble().coerceIn(1.0, 16.0),
            shiftStartedAtMs = if (isNewDay) 0L else p.getLong("shift_started_ms", 0L),
            earnedToday = if (isNewDay) 0.0 else p.getFloat("earned_today", 0f).toDouble(),
            ordersToday = if (isNewDay) 0 else p.getInt("orders_today", 0),
            halfGoalBonusGiven = if (isNewDay) false else p.getBoolean("half_goal_bonus", false),
            fullGoalBonusGiven = if (isNewDay) false else p.getBoolean("full_goal_bonus", false)
        )
        _state.value = loaded
        if (isNewDay) persist(context, loaded)
        initialized = true
    }

    @Synchronized
    fun recordAcceptedOrder(context: Context, payout: Double, miles: Double) {
        init(context)
        val cur = _state.value
        val now = System.currentTimeMillis()
        val safePay = payout.coerceAtLeast(0.0)
        val dpm = if (miles > 0.05) safePay / miles else 0.0

        var nextOrdersForChest = cur.ordersTowardNextChest + 1
        var nextChests = cur.availableChests
        var nextSpins = cur.availableSpins
        var banner = cur.lastBanner

        if (nextOrdersForChest >= ORDERS_PER_CHEST) {
            nextOrdersForChest = 0
            nextChests += 1
            nextSpins += 1
            banner = "🎁 ¡5 órdenes completadas! +1 Cofre y +1 Giro de Ruleta desbloqueados"
        }

        val nextEarned = cur.earnedToday + safePay
        val nextOrdersToday = cur.ordersToday + 1
        val nextShiftStart = if (cur.shiftStartedAtMs == 0L) now else cur.shiftStartedAtMs
        var halfGiven = cur.halfGoalBonusGiven
        var fullGiven = cur.fullGoalBonusGiven

        if (!halfGiven && cur.plannerGoalDollars > 0.0 && nextEarned >= cur.plannerGoalDollars * 0.5) {
            halfGiven = true
            nextSpins += 1
            banner = "🔥 ¡50% de tu meta diaria alcanzado! +1 Giro de Ruleta"
        }
        if (!fullGiven && cur.plannerGoalDollars > 0.0 && nextEarned >= cur.plannerGoalDollars) {
            fullGiven = true
            nextChests += 1
            nextSpins += 1
            banner = "🏆 ¡META DIARIA CUMPLIDA! +1 Cofre y +1 Giro de Ruleta"
        }

        var nextTurbo = cur.activeTurbo
        var nextCompletedTurbos = cur.completedTurbosCount
        if (nextTurbo != null && !nextTurbo.completed && now <= nextTurbo.deadlineMs) {
            val qualifiesOrder = nextTurbo.minDpm <= 0.0 || dpm >= nextTurbo.minDpm
            val updatedTurbo = nextTurbo.copy(
                currentDollars = nextTurbo.currentDollars + safePay,
                currentOrders = nextTurbo.currentOrders + if (qualifiesOrder) 1 else 0
            )
            val reached = (updatedTurbo.targetDollars > 0.0 && updatedTurbo.currentDollars >= updatedTurbo.targetDollars) ||
                (updatedTurbo.targetOrders > 0 && updatedTurbo.currentOrders >= updatedTurbo.targetOrders)
            if (reached) {
                nextTurbo = updatedTurbo.copy(completed = true)
                nextCompletedTurbos += 1
                nextChests += 1
                DriverGamificationEngine.grantBonusXp(context, updatedTurbo.rewardXp.toLong(), "Reto Relámpago: ${updatedTurbo.title}")
                banner = "⚡ ¡RETO COMPLETADO! +${updatedTurbo.rewardXp} XP y +1 Cofre"
            } else {
                nextTurbo = updatedTurbo
            }
        }

        persist(
            context,
            cur.copy(
                ordersTowardNextChest = nextOrdersForChest,
                availableChests = nextChests,
                availableSpins = nextSpins,
                activeTurbo = nextTurbo,
                completedTurbosCount = nextCompletedTurbos,
                shiftStartedAtMs = nextShiftStart,
                earnedToday = nextEarned,
                ordersToday = nextOrdersToday,
                halfGoalBonusGiven = halfGiven,
                fullGoalBonusGiven = fullGiven,
                lastBanner = banner
            )
        )
    }

    @Synchronized
    fun claimPrizeResult(context: Context, prize: MotivationPrize, consumeSpin: Boolean, consumeChest: Boolean): String {
        init(context)
        val cur = _state.value
        val nextSpins = if (consumeSpin) (cur.availableSpins - 1).coerceAtLeast(0) else cur.availableSpins
        val nextChests = if (consumeChest) (cur.availableChests - 1).coerceAtLeast(0) else cur.availableChests
        val now = System.currentTimeMillis()
        val nextBoost = if (prize.boostMinutes > 0) {
            maxOf(cur.xpBoostUntilMs, now) + (prize.boostMinutes * 60_000L)
        } else cur.xpBoostUntilMs

        if (prize.bonusXp > 0) {
            DriverGamificationEngine.grantBonusXp(context, prize.bonusXp.toLong(), "Premio: ${prize.title}")
        }
        val winLabel = "${prize.emoji} ${prize.title}" +
            (if (prize.bonusXp > 0) " (+${prize.bonusXp} XP)" else "") +
            (if (prize.boostMinutes > 0) " · XP x2 (${prize.boostMinutes}m)" else "")

        persist(
            context,
            cur.copy(
                availableSpins = nextSpins,
                availableChests = nextChests,
                xpBoostUntilMs = nextBoost,
                recentWins = (listOf(winLabel) + cur.recentWins).take(10),
                lastBanner = "🎉 ¡Ganaste: $winLabel!"
            )
        )
        return winLabel
    }

    @Synchronized
    fun openChest(context: Context): MotivationPrize? {
        init(context)
        val cur = _state.value
        if (cur.availableChests <= 0 || cur.prizes.isEmpty()) return null
        val won = cur.prizes[Random.nextInt(cur.prizes.size)]
        claimPrizeResult(context, won, consumeSpin = false, consumeChest = true)
        return won
    }

    @Synchronized
    fun addCustomPrize(context: Context, title: String, emoji: String, bonusXp: Int, boostMinutes: Int) {
        init(context)
        val cur = _state.value
        val next = cur.prizes + MotivationPrize(
            id = "p_${System.currentTimeMillis()}",
            title = title.trim(),
            emoji = emoji.trim().ifBlank { "🎁" },
            bonusXp = bonusXp.coerceIn(0, 2000),
            boostMinutes = boostMinutes.coerceIn(0, 180)
        )
        persist(context, cur.copy(prizes = next))
    }

    @Synchronized
    fun syncRemotePrizes(context: Context, array: JSONArray?) {
        if (array == null || array.length() == 0) return
        init(context)
        val parsed = mutableListOf<MotivationPrize>()
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            val title = o.optString("title", "").trim()
            if (title.isBlank()) continue
            parsed.add(
                MotivationPrize(
                    id = "remote_${o.optInt("id", i)}",
                    title = title,
                    emoji = o.optString("emoji", "🎁").ifBlank { "🎁" },
                    bonusXp = o.optInt("bonus_xp", 100).coerceIn(0, 5000),
                    boostMinutes = o.optInt("boost_minutes", 0).coerceIn(0, 180)
                )
            )
        }
        if (parsed.size >= 2) {
            persist(context, _state.value.copy(prizes = parsed))
        }
    }

    @Synchronized
    fun deletePrize(context: Context, prizeId: String) {
        init(context)
        val cur = _state.value
        if (cur.prizes.size <= 2) return
        persist(context, cur.copy(prizes = cur.prizes.filterNot { it.id == prizeId }))
    }

    @Synchronized
    fun startTurboChallenge(context: Context, preset: TurboChallengePreset) {
        init(context)
        val now = System.currentTimeMillis()
        val challenge = ActiveTurboChallenge(
            presetId = preset.id,
            title = preset.title,
            description = preset.description,
            startedAtMs = now,
            deadlineMs = now + (preset.durationMinutes * 60_000L),
            targetDollars = preset.targetDollars,
            currentDollars = 0.0,
            targetOrders = preset.targetOrders,
            currentOrders = 0,
            minDpm = preset.minDpm,
            rewardXp = preset.rewardXp,
            completed = false
        )
        persist(context, _state.value.copy(activeTurbo = challenge, lastBanner = "⚡ Reto Relámpago activado: ${preset.title}"))
    }

    @Synchronized
    fun cancelTurboChallenge(context: Context) {
        init(context)
        persist(context, _state.value.copy(activeTurbo = null, lastBanner = "Reto Relámpago finalizado"))
    }

    @Synchronized
    fun updatePlanner(context: Context, goalDollars: Double, shiftHours: Double, restartClock: Boolean = false) {
        init(context)
        val cur = _state.value
        persist(
            context,
            cur.copy(
                plannerGoalDollars = goalDollars.coerceIn(20.0, 2000.0),
                plannerShiftHours = shiftHours.coerceIn(1.0, 16.0),
                shiftStartedAtMs = if (restartClock) System.currentTimeMillis() else cur.shiftStartedAtMs
            )
        )
    }
}
