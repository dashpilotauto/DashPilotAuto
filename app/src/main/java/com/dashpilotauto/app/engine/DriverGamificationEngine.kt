package com.dashpilotauto.app.engine

import android.content.Context
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

enum class QuestDifficulty(val label: String, val colorHex: Long) {
    FACIL("Fácil", 0xFF22C55EL),
    NORMAL("Normal", 0xFF38BDF8L),
    DIFICIL("Difícil", 0xFFF59E0BL),
    LEYENDA("Leyenda", 0xFFA855F7L)
}

enum class DriverDiamondTier(
    val title: String,
    val minLevel: Int,
    val primaryHex: Long,
    val secondaryHex: Long,
    val symbol: String
) {
    BRONZE("Bronce", 1, 0xFFCD7F32L, 0xFFF59E0BL, "◇"),
    SILVER("Plata", 3, 0xFFCBD5E1L, 0xFFF8FAFCL, "◇"),
    GOLD("Oro", 6, 0xFFFACC15L, 0xFFF59E0BL, "◆"),
    PLATINUM("Platino", 10, 0xFF94A3B8L, 0xFF38BDF8L, "◆"),
    JADE("Diamante Jade", 15, 0xFF2DD4BFL, 0xFF5EEAD4L, "◆"),
    EMERALD("Diamante Esmeralda", 20, 0xFF10B981L, 0xFF6EE7B7L, "◆"),
    SAPPHIRE("Diamante Zafiro", 28, 0xFF2563EBL, 0xFF60A5FAL, "◆"),
    RUBY("Diamante Rubí", 36, 0xFFEF4444L, 0xFFFDA4AFL, "◆"),
    AMETHYST("Diamante Amatista", 45, 0xFFA855F7L, 0xFFE879F9L, "◆"),
    TOPAZ("Diamante Topacio", 55, 0xFFF97316L, 0xFFFDBA74L, "❖"),
    CYAN_DIAMOND("Diamante Cian", 68, 0xFF00E5FFL, 0xFF7DD3FCL, "❖"),
    PINK_DIAMOND("Diamante Rosa", 82, 0xFFEC4899L, 0xFFF9A8D4L, "❖"),
    GOLD_DIAMOND("Diamante Dorado", 100, 0xFFFBBF24L, 0xFFFEF08AL, "❖"),
    OBSIDIAN_DIAMOND("Diamante Obsidiana", 125, 0xFF6366F1L, 0xFFC084FCL, "✦"),
    SOLAR_DIAMOND("Diamante Solar", 155, 0xFFF43F5EL, 0xFFFACC15L, "✦"),
    COSMIC_DIAMOND("Diamante Cósmico", 190, 0xFF8B5CF6L, 0xFF00E5FFL, "✦");

    companion object {
        fun forLevel(level: Int): DriverDiamondTier =
            entries.lastOrNull { level >= it.minLevel } ?: BRONZE
    }
}

data class DriverQuest(
    val id: String,
    val title: String,
    val description: String,
    val current: Int,
    val target: Int,
    val rewardXp: Int,
    val difficulty: QuestDifficulty,
    val isDaily: Boolean,
    val isBorderlineQuest: Boolean = false,
    val claimed: Boolean = false
) {
    val progress: Float get() = if (target <= 0) 0f else (current.toFloat() / target.toFloat()).coerceIn(0f, 1f)
    val completed: Boolean get() = current >= target
}

data class DriverReward(
    val id: String,
    val title: String,
    val description: String,
    val requiredLevel: Int,
    val xpCost: Int,
    val icon: String = "🎁",
    val isLevelReward: Boolean = true,
    val claimed: Boolean = false
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("description", description)
        put("requiredLevel", requiredLevel)
        put("xpCost", xpCost)
        put("icon", icon)
        put("isLevelReward", isLevelReward)
        put("claimed", claimed)
    }

    companion object {
        fun fromJson(o: JSONObject): DriverReward? {
            val id = o.optString("id", "").trim()
            val title = o.optString("title", "").trim()
            if (id.isBlank() || title.isBlank()) return null
            return DriverReward(
                id = id,
                title = title,
                description = o.optString("description", ""),
                requiredLevel = o.optInt("requiredLevel", 1).coerceAtLeast(1),
                xpCost = o.optInt("xpCost", 0).coerceAtLeast(0),
                icon = o.optString("icon", "🎁").ifBlank { "🎁" },
                isLevelReward = o.optBoolean("isLevelReward", true),
                claimed = o.optBoolean("claimed", false)
            )
        }
    }
}

data class GamificationState(
    val totalXp: Long = 0L,
    val spendableXp: Long = 0L,
    val level: Int = 1,
    val xpInLevel: Long = 0L,
    val xpForNextLevel: Long = 200L,
    val tier: DriverDiamondTier = DriverDiamondTier.BRONZE,
    val currentStreak: Int = 0,
    val bestStreak: Int = 0,
    val totalAcceptedOrders: Int = 0,
    val totalHighDpmOrders: Int = 0,
    val totalBorderlineOrders: Int = 0,
    val totalAutoClicks: Int = 0,
    val totalAutoMessages: Int = 0,
    val totalAutoRoutes: Int = 0,
    val totalTasksCompleted: Int = 0,
    val dailyOrders: Int = 0,
    val dailyEarnings: Double = 0.0,
    val dailyHighDpmOrders: Int = 0,
    val dailyBorderlineOrders: Int = 0,
    val quests: List<DriverQuest> = emptyList(),
    val rewards: List<DriverReward> = emptyList(),
    val isDemoPreview: Boolean = false,
    val lastEventBanner: String = "Acepta órdenes y usa tus automatizaciones para subir de diamante"
) {
    val levelProgress: Float
        get() = if (xpForNextLevel <= 0L) 0f else (xpInLevel.toFloat() / xpForNextLevel.toFloat()).coerceIn(0f, 1f)

    val streakMultiplier: Double
        get() = (1.0 + (currentStreak.coerceAtMost(20) * 0.10)).coerceAtMost(3.0)
}

object DriverGamificationEngine {
    private const val PREFS_NAME = "dashpilot_gamification_v2"
    private val _state = MutableStateFlow(GamificationState())
    val state: StateFlow<GamificationState> = _state.asStateFlow()

    private val mainHandler = Handler(Looper.getMainLooper())
    private var savedRealStateBeforeDemo: GamificationState? = null
    private var demoResetRunnable: Runnable? = null

    @Volatile private var initialized = false


    fun syncFromCloud(
        xpPoints: Int,
        userLevel: Int,
        rankTier: String,
        acceptedOrders: Int = -1
    ) {
        val xpLong = xpPoints.coerceAtLeast(0).toLong()
        val (calcLvl, rem, need) = computeLevelProgress(xpLong)
        val finalLevel = maxOf(userLevel.coerceAtLeast(1), calcLvl)
        val cur = _state.value
        val finalOrders = if (acceptedOrders >= 0) acceptedOrders else cur.totalAcceptedOrders
        _state.value = cur.copy(
            level = finalLevel,
            tier = DriverDiamondTier.forLevel(finalLevel),
            totalXp = xpLong,
            spendableXp = xpLong,
            xpInLevel = rem,
            xpForNextLevel = need,
            totalAcceptedOrders = finalOrders,
            totalTasksCompleted = maxOf(cur.totalTasksCompleted, finalOrders)
        )
    }

    private fun dayStamp(): String {
        val cal = Calendar.getInstance()
        return "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.DAY_OF_YEAR)}"
    }

    private fun xpNeededForLevel(level: Int): Long =
        (200L + (level - 1).coerceAtLeast(0) * 50L)

    private fun computeLevelProgress(totalXp: Long): Triple<Int, Long, Long> {
        var lvl = 1
        var remaining = totalXp.coerceAtLeast(0L)
        while (true) {
            val need = xpNeededForLevel(lvl)
            if (remaining < need) return Triple(lvl, remaining, need)
            remaining -= need
            lvl++
        }
    }

    fun isBorderlineDoableOrder(payout: Double, miles: Double): Boolean {
        if (payout <= 0.0 || miles <= 0.05) return false
        val dpm = payout / miles
        return (payout in 4.50..7.50 && miles <= 5.5) || (dpm in 1.15..1.85 && miles <= 5.0)
    }

    fun defaultRewards(): List<DriverReward> = listOf(
        DriverReward("rw_lvl_3", "Café de Victoria", "Desbloqueado al llegar a Plata (Nv.3): date un café bien ganado.", 3, 0, "☕", true),
        DriverReward("rw_lvl_6", "Snack de Oro", "Desbloqueado en Oro (Nv.6): un gusto rápido en tu turno.", 6, 0, "🍔", true),
        DriverReward("rw_lvl_15", "Bono Gasolina VIP", "Desbloqueado en Diamante Jade (Nv.15): aparta $10 para tu fondo.", 15, 0, "⛽", true),
        DriverReward("rw_lvl_28", "Comida Favorita", "Desbloqueado en Diamante Zafiro (Nv.28): cena especial sin culpa.", 28, 0, "🍕", true),
        DriverReward("rw_lvl_68", "Día Libre / Premio Mayor", "Desbloqueado en Diamante Cian (Nv.68): logro élite de conductor.", 68, 0, "🏆", true),
        DriverReward("rw_xp_1", "Pausa VIP 15 min", "Canjea 400 XP por un descanso merecido con música.", 1, 400, "🎧", false),
        DriverReward("rw_xp_2", "Lavado de Auto", "Canjea 1200 XP y consiente tu Corolla.", 1, 1200, "🚗", false)
    )

    private fun buildQuests(
        dailyOrders: Int,
        dailyEarnings: Double,
        dailyHighDpm: Int,
        dailyBorderline: Int,
        streak: Int,
        totalOrders: Int,
        totalAutoClicks: Int,
        totalAutoMsgs: Int,
        totalAutoRoutes: Int,
        totalTasks: Int,
        claimedIds: Set<String>
    ): List<DriverQuest> {
        val dOrd = when {
            "d_ord_3" !in claimedIds -> Triple("d_ord_3", 3, 120)
            "d_ord_8" !in claimedIds -> Triple("d_ord_8", 8, 260)
            "d_ord_15" !in claimedIds -> Triple("d_ord_15", 15, 480)
            else -> Triple("d_ord_25", 25, 800)
        }
        val dEarn = when {
            "d_earn_40" !in claimedIds -> Triple("d_earn_40", 40, 140)
            "d_earn_100" !in claimedIds -> Triple("d_earn_100", 100, 340)
            "d_earn_180" !in claimedIds -> Triple("d_earn_180", 180, 600)
            else -> Triple("d_earn_280", 280, 950)
        }
        val dBorder = when {
            "d_brd_2" !in claimedIds -> Triple("d_brd_2", 2, 180)
            "d_brd_5" !in claimedIds -> Triple("d_brd_5", 5, 400)
            else -> Triple("d_brd_10", 10, 750)
        }
        val dDpm = when {
            "d_dpm_2" !in claimedIds -> Triple("d_dpm_2", 2, 180)
            "d_dpm_6" !in claimedIds -> Triple("d_dpm_6", 6, 420)
            else -> Triple("d_dpm_12", 12, 800)
        }
        val streakTarget = when {
            "d_str_3" !in claimedIds -> 3
            "d_str_7" !in claimedIds -> 7
            "d_str_12" !in claimedIds -> 12
            else -> 20
        }
        val careerOrderStep = ((totalOrders / 10) + 1) * 10
        val careerAutoStep = ((totalAutoClicks / 15) + 1) * 15
        val careerMsgStep = ((totalAutoMsgs / 5) + 1) * 5
        val careerRouteStep = ((totalAutoRoutes / 5) + 1) * 5
        val careerTaskStep = ((totalTasks / 5) + 1) * 5

        return listOf(
            DriverQuest(dOrd.first, "Ritmo Diario (${dOrd.second} órdenes)", "Acepta ${dOrd.second} órdenes hoy", dailyOrders, dOrd.second, dOrd.third, QuestDifficulty.FACIL, true, false, dOrd.first in claimedIds),
            DriverQuest(dBorder.first, "Rescatador de Turno (${dBorder.second})", "Acepta ${dBorder.second} órdenes medio malas manejables ($4.50-$7.50 o $1.15-$1.85/mi cortas)", dailyBorderline, dBorder.second, dBorder.third, QuestDifficulty.NORMAL, true, true, dBorder.first in claimedIds),
            DriverQuest(dEarn.first, "Cosecha del Día ($${dEarn.second})", "Acumula $${dEarn.second} hoy", dailyEarnings.toInt(), dEarn.second, dEarn.third, QuestDifficulty.NORMAL, true, false, dEarn.first in claimedIds),
            DriverQuest(dDpm.first, "Francotirador $/Milla", "Acepta ${dDpm.second} órdenes de $2.00+/mi hoy", dailyHighDpm, dDpm.second, dDpm.third, QuestDifficulty.DIFICIL, true, false, dDpm.first in claimedIds),
            DriverQuest("d_str_$streakTarget", "Racha Imparable (x$streakTarget)", "Encadena $streakTarget órdenes seguidas", streak, streakTarget, streakTarget * 50, QuestDifficulty.DIFICIL, true, false, "d_str_$streakTarget" in claimedIds),
            DriverQuest("c_auto_$careerAutoStep", "Piloto Automático ($careerAutoStep)", "Usa Autoclick Aceptar/Rechazar $careerAutoStep veces", totalAutoClicks, careerAutoStep, 220, QuestDifficulty.FACIL, false, false, "c_auto_$careerAutoStep" in claimedIds),
            DriverQuest("c_msg_$careerMsgStep", "Comunicador Pro ($careerMsgStep)", "Envía $careerMsgStep mensajes automáticos", totalAutoMsgs, careerMsgStep, 200, QuestDifficulty.NORMAL, false, false, "c_msg_$careerMsgStep" in claimedIds),
            DriverQuest("c_rte_$careerRouteStep", "Navegante Veloz ($careerRouteStep)", "Usa Auto-Indicaciones $careerRouteStep veces", totalAutoRoutes, careerRouteStep, 200, QuestDifficulty.NORMAL, false, false, "c_rte_$careerRouteStep" in claimedIds),
            DriverQuest("c_ord_$careerOrderStep", "Hito: $careerOrderStep Órdenes", "Completa $careerOrderStep órdenes acumuladas", totalOrders, careerOrderStep, 350 + (careerOrderStep * 2).coerceAtMost(2500), QuestDifficulty.LEYENDA, false, false, "c_ord_$careerOrderStep" in claimedIds),
            DriverQuest("c_tsk_$careerTaskStep", "Maestro de Tareas ($careerTaskStep)", "Completa $careerTaskStep objetivos en tu carrera", totalTasks, careerTaskStep, 300 + (careerTaskStep * 5).coerceAtMost(2000), QuestDifficulty.LEYENDA, false, false, "c_tsk_$careerTaskStep" in claimedIds)
        )
    }

    fun evaluateOfferMotivation(payout: Double, miles: Double, minutes: Int): String? {
        if (payout <= 0.0 || miles <= 0.05) return null
        val cur = _state.value
        val dpm = payout / miles
        val isBorderline = isBorderlineDoableOrder(payout, miles)
        val isHighDpm = dpm >= 2.0

        val hints = mutableListOf<String>()
        cur.quests.filter { !it.claimed }.forEach { q ->
            val rem = (q.target - q.current).coerceAtLeast(1)
            when {
                q.isBorderlineQuest && isBorderline ->
                    hints.add("${q.title} (${q.current + 1}/${q.target}) +${q.rewardXp} XP")
                q.id.startsWith("d_dpm_") && isHighDpm ->
                    hints.add("${q.title} (${q.current + 1}/${q.target}) +${q.rewardXp} XP")
                q.id.startsWith("d_ord_") && rem <= 2 ->
                    hints.add("${q.title} (${q.current + 1}/${q.target}) +${q.rewardXp} XP")
                q.id.startsWith("d_str_") && rem <= 2 ->
                    hints.add("Racha x${cur.currentStreak + 1}/${q.target} +${q.rewardXp} XP")
                q.id.startsWith("c_ord_") && rem <= 2 ->
                    hints.add("${q.title} (${q.current + 1}/${q.target})")
            }
        }
        return when {
            hints.isNotEmpty() -> "🎯 Si aceptas avanzas en: ${hints.first()}"
            isBorderline -> "⚡ Orden manejable: suma a Rescatador de Turno y protege tu racha"
            else -> null
        }
    }

    private fun loadRewards(p: android.content.SharedPreferences): List<DriverReward> {
        val raw = p.getString("rewards_json", null) ?: return defaultRewards()
        return runCatching {
            val arr = JSONArray(raw)
            val parsed = (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let(DriverReward::fromJson) }
            if (parsed.isEmpty()) defaultRewards() else parsed
        }.getOrDefault(defaultRewards())
    }

    private fun saveRewards(context: Context, list: List<DriverReward>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString("rewards_json", arr.toString()).apply()
        _state.value = _state.value.copy(rewards = list)
    }

    @Synchronized
    fun init(context: Context) {
        if (initialized) return
        val p = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val today = dayStamp()
        val savedDay = p.getString("day_stamp", today) ?: today
        val isNewDay = savedDay != today

        val totalXp = p.getLong("total_xp", 0L)
        val spendableXp = p.getLong("spendable_xp", totalXp)
        val totalOrders = p.getInt("total_orders", 0)
        val totalHighDpm = p.getInt("total_high_dpm", 0)
        val totalBorderline = p.getInt("total_borderline", 0)
        val totalAutoClicks = p.getInt("total_auto_clicks", 0)
        val totalAutoMsgs = p.getInt("total_auto_msgs", 0)
        val totalAutoRoutes = p.getInt("total_auto_routes", 0)
        val totalTasks = p.getInt("total_tasks", 0)
        val bestStreak = p.getInt("best_streak", 0)
        val currentStreak = if (isNewDay) 0 else p.getInt("current_streak", 0)
        val dailyOrders = if (isNewDay) 0 else p.getInt("daily_orders", 0)
        val dailyEarnings = if (isNewDay) 0.0 else p.getFloat("daily_earnings", 0f).toDouble()
        val dailyHighDpm = if (isNewDay) 0 else p.getInt("daily_high_dpm", 0)
        val dailyBorderline = if (isNewDay) 0 else p.getInt("daily_borderline", 0)
        val claimedRaw = p.getString("claimed_ids", "") ?: ""
        val claimedSet = claimedRaw.split(",").filter { it.isNotBlank() }.filter {
            if (isNewDay) !it.startsWith("d_") else true
        }.toSet()

        if (isNewDay) {
            p.edit()
                .putString("day_stamp", today)
                .putInt("current_streak", 0)
                .putInt("daily_orders", 0)
                .putFloat("daily_earnings", 0f)
                .putInt("daily_high_dpm", 0)
                .putInt("daily_borderline", 0)
                .putString("claimed_ids", claimedSet.joinToString(","))
                .apply()
        }

        val (lvl, inLvl, nextLvl) = computeLevelProgress(totalXp)
        _state.value = GamificationState(
            totalXp = totalXp,
            spendableXp = spendableXp,
            level = lvl,
            xpInLevel = inLvl,
            xpForNextLevel = nextLvl,
            tier = DriverDiamondTier.forLevel(lvl),
            currentStreak = currentStreak,
            bestStreak = bestStreak,
            totalAcceptedOrders = totalOrders,
            totalHighDpmOrders = totalHighDpm,
            totalBorderlineOrders = totalBorderline,
            totalAutoClicks = totalAutoClicks,
            totalAutoMessages = totalAutoMsgs,
            totalAutoRoutes = totalAutoRoutes,
            totalTasksCompleted = totalTasks,
            dailyOrders = dailyOrders,
            dailyEarnings = dailyEarnings,
            dailyHighDpmOrders = dailyHighDpm,
            dailyBorderlineOrders = dailyBorderline,
            quests = buildQuests(dailyOrders, dailyEarnings, dailyHighDpm, dailyBorderline, currentStreak, totalOrders, totalAutoClicks, totalAutoMsgs, totalAutoRoutes, totalTasks, claimedSet),
            rewards = loadRewards(p)
        )
        initialized = true
    }

    @Synchronized
    fun triggerDemoPreview(context: Context) {
        init(context)
        demoResetRunnable?.let { mainHandler.removeCallbacks(it) }
        if (savedRealStateBeforeDemo == null) {
            savedRealStateBeforeDemo = _state.value
        }
        val cur = _state.value
        val demoXp = cur.totalXp + 650L
        val (newLvl, inLvl, nextLvl) = computeLevelProgress(demoXp)
        val newTier = DriverDiamondTier.forLevel(newLvl)
        _state.value = cur.copy(
            totalXp = demoXp,
            level = newLvl,
            xpInLevel = inLvl,
            xpForNextLevel = nextLvl,
            tier = newTier,
            currentStreak = cur.currentStreak + 1,
            isDemoPreview = true,
            lastEventBanner = "✨ DEMO ACTIVA (vuelve a tu progreso real en 5s): ${newTier.symbol} ${newTier.title} Nv.$newLvl"
        )
        val r = Runnable {
            synchronized(this) {
                savedRealStateBeforeDemo?.let { _state.value = it.copy(isDemoPreview = false) }
                savedRealStateBeforeDemo = null
                demoResetRunnable = null
            }
        }
        demoResetRunnable = r
        mainHandler.postDelayed(r, 5000L)
    }

    @Synchronized
    private fun applyProgressUpdate(
        context: Context,
        earnedXp: Long,
        addOrder: Boolean = false,
        payout: Double = 0.0,
        isHighDpm: Boolean = false,
        isBorderline: Boolean = false,
        addAutoClick: Boolean = false,
        addAutoMsg: Boolean = false,
        addAutoRoute: Boolean = false,
        eventPrefix: String = ""
    ) {
        init(context)
        if (savedRealStateBeforeDemo != null) {
            demoResetRunnable?.let { mainHandler.removeCallbacks(it) }
            _state.value = savedRealStateBeforeDemo!!.copy(isDemoPreview = false)
            savedRealStateBeforeDemo = null
        }
        val p = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val cur = _state.value

        val nextStreak = if (addOrder) cur.currentStreak + 1 else cur.currentStreak
        val nextBest = maxOf(cur.bestStreak, nextStreak)
        var newTotalXp = cur.totalXp + earnedXp
        var newSpendableXp = cur.spendableXp + earnedXp
        val newTotalOrders = cur.totalAcceptedOrders + if (addOrder) 1 else 0
        val newTotalHighDpm = cur.totalHighDpmOrders + if (isHighDpm) 1 else 0
        val newTotalBorderline = cur.totalBorderlineOrders + if (isBorderline) 1 else 0
        val newAutoClicks = cur.totalAutoClicks + if (addAutoClick) 1 else 0
        val newAutoMsgs = cur.totalAutoMessages + if (addAutoMsg) 1 else 0
        val newAutoRoutes = cur.totalAutoRoutes + if (addAutoRoute) 1 else 0
        val newDailyOrders = cur.dailyOrders + if (addOrder) 1 else 0
        val newDailyEarnings = cur.dailyEarnings + if (addOrder) payout.coerceAtLeast(0.0) else 0.0
        val newDailyHighDpm = cur.dailyHighDpmOrders + if (isHighDpm) 1 else 0
        val newDailyBorderline = cur.dailyBorderlineOrders + if (isBorderline) 1 else 0

        val claimedRaw = p.getString("claimed_ids", "") ?: ""
        val claimedSet = claimedRaw.split(",").filter { it.isNotBlank() }.toMutableSet()
        var newTotalTasks = cur.totalTasksCompleted

        val evaluated = buildQuests(newDailyOrders, newDailyEarnings, newDailyHighDpm, newDailyBorderline, nextStreak, newTotalOrders, newAutoClicks, newAutoMsgs, newAutoRoutes, newTotalTasks, claimedSet)
        var bonusTaskXp = 0L
        var completedNow = 0
        evaluated.forEach { q ->
            if (q.completed && !q.claimed) {
                claimedSet.add(q.id)
                bonusTaskXp += q.rewardXp
                newTotalTasks++
                completedNow++
            }
        }
        newTotalXp += bonusTaskXp
        newSpendableXp += bonusTaskXp

        val (newLvl, inLvl, nextLvl) = computeLevelProgress(newTotalXp)
        val newTier = DriverDiamondTier.forLevel(newLvl)
        val banner = when {
            newLvl > cur.level && newTier != cur.tier -> "¡NUEVO RANGO! ${newTier.symbol} ${newTier.title} (Nivel $newLvl)"
            newLvl > cur.level -> "¡SUBISTE A NIVEL $newLvl! (+${earnedXp + bonusTaskXp} XP)"
            completedNow > 0 -> "¡$completedNow misión(es) completada(s)! +${earnedXp + bonusTaskXp} XP"
            else -> "$eventPrefix+$earnedXp XP"
        }

        val finalQuests = buildQuests(newDailyOrders, newDailyEarnings, newDailyHighDpm, newDailyBorderline, nextStreak, newTotalOrders, newAutoClicks, newAutoMsgs, newAutoRoutes, newTotalTasks, claimedSet)

        p.edit()
            .putString("day_stamp", dayStamp())
            .putLong("total_xp", newTotalXp)
            .putLong("spendable_xp", newSpendableXp)
            .putInt("total_orders", newTotalOrders)
            .putInt("total_high_dpm", newTotalHighDpm)
            .putInt("total_borderline", newTotalBorderline)
            .putInt("total_auto_clicks", newAutoClicks)
            .putInt("total_auto_msgs", newAutoMsgs)
            .putInt("total_auto_routes", newAutoRoutes)
            .putInt("total_tasks", newTotalTasks)
            .putInt("current_streak", nextStreak)
            .putInt("best_streak", nextBest)
            .putInt("daily_orders", newDailyOrders)
            .putFloat("daily_earnings", newDailyEarnings.toFloat())
            .putInt("daily_high_dpm", newDailyHighDpm)
            .putInt("daily_borderline", newDailyBorderline)
            .putString("claimed_ids", claimedSet.joinToString(","))
            .apply()

        _state.value = cur.copy(
            totalXp = newTotalXp,
            spendableXp = newSpendableXp,
            level = newLvl,
            xpInLevel = inLvl,
            xpForNextLevel = nextLvl,
            tier = newTier,
            currentStreak = nextStreak,
            bestStreak = nextBest,
            totalAcceptedOrders = newTotalOrders,
            totalHighDpmOrders = newTotalHighDpm,
            totalBorderlineOrders = newTotalBorderline,
            totalAutoClicks = newAutoClicks,
            totalAutoMessages = newAutoMsgs,
            totalAutoRoutes = newAutoRoutes,
            totalTasksCompleted = newTotalTasks,
            dailyOrders = newDailyOrders,
            dailyEarnings = newDailyEarnings,
            dailyHighDpmOrders = newDailyHighDpm,
            dailyBorderlineOrders = newDailyBorderline,
            quests = finalQuests,
            isDemoPreview = false,
            lastEventBanner = banner
        )
    }

    fun grantBonusXp(context: Context, bonusXp: Long, sourceLabel: String) {
        if (bonusXp <= 0L) return
        applyProgressUpdate(context, bonusXp, eventPrefix = "$sourceLabel ")
    }

    fun recordAcceptedOrder(context: Context, payout: Double, miles: Double, minutes: Int) {
        init(context)
        val dpm = if (miles > 0.05) payout / miles else 0.0
        val isHigh = dpm >= 2.0
        val isBorder = isBorderlineDoableOrder(payout, miles)
        val boostMult = if (ShiftMotivationEngine.state.value.isXpBoostActive()) 2.0 else 1.0
        val mult = _state.value.streakMultiplier * boostMult
        val xp = (((50L + (payout * 4.0).toLong() + if (dpm >= 3.0) 80L else if (isHigh) 40L else if (isBorder) 35L else 0L)) * mult).toLong().coerceAtLeast(50L)
        val prefix = if (boostMult > 1.5) "⚡XP x2 · Orden aceptada " else "Orden aceptada "
        applyProgressUpdate(context, xp, addOrder = true, payout = payout, isHighDpm = isHigh, isBorderline = isBorder, eventPrefix = prefix)
    }

    fun recordAutoClickAction(context: Context, isAccept: Boolean) {
        applyProgressUpdate(context, if (isAccept) 20L else 12L, addAutoClick = true, eventPrefix = if (isAccept) "Auto-Aceptar " else "Auto-Rechazar ")
    }

    fun recordAutoMessageSent(context: Context) {
        applyProgressUpdate(context, 25L, addAutoMsg = true, eventPrefix = "Auto-Mensaje ")
    }

    fun recordAutoRouteClicked(context: Context) {
        applyProgressUpdate(context, 20L, addAutoRoute = true, eventPrefix = "Auto-Indicaciones ")
    }

    @Synchronized
    fun claimReward(context: Context, rewardId: String): Boolean {
        init(context)
        val cur = _state.value
        val target = cur.rewards.firstOrNull { it.id == rewardId } ?: return false
        if (target.claimed) return false
        if (cur.level < target.requiredLevel) return false
        if (!target.isLevelReward && cur.spendableXp < target.xpCost) return false

        val nextSpendable = if (!target.isLevelReward) (cur.spendableXp - target.xpCost).coerceAtLeast(0L) else cur.spendableXp
        val updated = cur.rewards.map { if (it.id == rewardId) it.copy(claimed = true) else it }
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putLong("spendable_xp", nextSpendable).apply()
        saveRewards(context, updated)
        _state.value = _state.value.copy(spendableXp = nextSpendable, lastEventBanner = "🎁 ¡Premio reclamado: ${target.title}!")
        return true
    }

    @Synchronized
    fun upsertAdminReward(context: Context, reward: DriverReward) {
        init(context)
        val cur = _state.value.rewards
        val exists = cur.any { it.id == reward.id }
        val updated = if (exists) cur.map { if (it.id == reward.id) reward else it } else listOf(reward) + cur
        saveRewards(context, updated)
    }

    @Synchronized
    fun deleteAdminReward(context: Context, rewardId: String) {
        init(context)
        saveRewards(context, _state.value.rewards.filterNot { it.id == rewardId })
    }
}
