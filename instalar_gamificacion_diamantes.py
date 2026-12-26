from pathlib import Path
import shutil

root = Path.cwd()
base = root / "app/src/main/java/com/dashpilotauto/app"

def backup_and_read(rel_path: str):
    p = base / rel_path
    if not p.is_file():
        raise FileNotFoundError(f"No se encontró: {p}")
    shutil.copy2(p, p.with_suffix(p.suffix + ".bak_gamif"))
    return p, p.read_text(encoding="utf-8")

def replace_exact(src: str, old: str, new: str, label: str) -> str:
    if old not in src:
        raise RuntimeError(f"No se encontró el bloque esperado en {label}")
    return src.replace(old, new, 1)

# 1. Crear engine/DriverGamificationEngine.kt
engine_code = '''package com.dashpilotauto.app.engine

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

enum class DriverDiamondTier(
    val title: String,
    val minLevel: Int,
    val primaryHex: Long,
    val secondaryHex: Long,
    val symbol: String
) {
    BRONZE("Bronce", 1, 0xFFCD7F32L, 0xFFF59E0BL, "◇"),
    SILVER("Plata", 4, 0xFFCBD5E1L, 0xFFF8FAFCL, "◇"),
    GOLD("Oro", 8, 0xFFFACC15L, 0xFFF59E0BL, "◆"),
    PLATINUM("Platino", 12, 0xFF94A3B8L, 0xFF38BDF8L, "◆"),
    EMERALD("Diamante Esmeralda", 18, 0xFF10B981L, 0xFF6EE7B7L, "◆"),
    SAPPHIRE("Diamante Zafiro", 25, 0xFF2563EBL, 0xFF60A5FAL, "◆"),
    RUBY("Diamante Rubí", 35, 0xFFEF4444L, 0xFFFDA4AFL, "◆"),
    AMETHYST("Diamante Amatista", 45, 0xFFA855F7L, 0xFFE879F9L, "◆"),
    CYAN_DIAMOND("Diamante Cian", 60, 0xFF00E5FFL, 0xFF7DD3FCL, "❖"),
    PINK_DIAMOND("Diamante Rosa", 75, 0xFFEC4899L, 0xFFF9A8D4L, "❖"),
    GOLD_DIAMOND("Diamante Dorado", 95, 0xFFFBBF24L, 0xFFFEF08AL, "❖"),
    COSMIC_DIAMOND("Diamante Cósmico", 120, 0xFF8B5CF6L, 0xFF00E5FFL, "✦");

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
    val isDaily: Boolean,
    val claimed: Boolean = false
) {
    val progress: Float get() = if (target <= 0) 0f else (current.toFloat() / target.toFloat()).coerceIn(0f, 1f)
    val completed: Boolean get() = current >= target
}

data class GamificationState(
    val totalXp: Long = 0L,
    val level: Int = 1,
    val xpInLevel: Long = 0L,
    val xpForNextLevel: Long = 200L,
    val tier: DriverDiamondTier = DriverDiamondTier.BRONZE,
    val currentStreak: Int = 0,
    val bestStreak: Int = 0,
    val totalAcceptedOrders: Int = 0,
    val totalHighDpmOrders: Int = 0,
    val totalTasksCompleted: Int = 0,
    val dailyOrders: Int = 0,
    val dailyEarnings: Double = 0.0,
    val dailyHighDpmOrders: Int = 0,
    val quests: List<DriverQuest> = emptyList(),
    val lastEventBanner: String = "Acepta órdenes para ganar XP y subir de diamante"
) {
    val levelProgress: Float
        get() = if (xpForNextLevel <= 0L) 0f else (xpInLevel.toFloat() / xpForNextLevel.toFloat()).coerceIn(0f, 1f)

    val streakMultiplier: Double
        get() = (1.0 + (currentStreak.coerceAtMost(15) * 0.10)).coerceAtMost(2.5)
}

object DriverGamificationEngine {
    private const val PREFS_NAME = "dashpilot_gamification_v1"
    private val _state = MutableStateFlow(GamificationState())
    val state: StateFlow<GamificationState> = _state.asStateFlow()

    @Volatile private var initialized = false

    private fun dayStamp(): String {
        val cal = Calendar.getInstance()
        return "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.DAY_OF_YEAR)}"
    }

    private fun xpNeededForLevel(level: Int): Long =
        (200L + (level - 1).coerceAtLeast(0) * 65L)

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

    private fun buildQuests(
        dailyOrders: Int,
        dailyEarnings: Double,
        dailyHighDpm: Int,
        streak: Int,
        totalOrders: Int,
        totalTasks: Int,
        claimedIds: Set<String>
    ): List<DriverQuest> {
        val dailyOrderTier = when {
            "d_ord_3" !in claimedIds -> Triple("d_ord_3", 3, 120)
            "d_ord_8" !in claimedIds -> Triple("d_ord_8", 8, 250)
            "d_ord_15" !in claimedIds -> Triple("d_ord_15", 15, 450)
            else -> Triple("d_ord_25", 25, 700)
        }
        val dailyEarnTier = when {
            "d_earn_40" !in claimedIds -> Triple("d_earn_40", 40, 140)
            "d_earn_100" !in claimedIds -> Triple("d_earn_100", 100, 320)
            "d_earn_180" !in claimedIds -> Triple("d_earn_180", 180, 550)
            else -> Triple("d_earn_260", 260, 850)
        }
        val dailyDpmTier = when {
            "d_dpm_2" !in claimedIds -> Triple("d_dpm_2", 2, 160)
            "d_dpm_5" !in claimedIds -> Triple("d_dpm_5", 5, 360)
            else -> Triple("d_dpm_10", 10, 650)
        }
        val streakTarget = if ("d_str_3" !in claimedIds) 3 else if ("d_str_7" !in claimedIds) 7 else 12
        val streakId = "d_str_$streakTarget"

        // Hitos infinitos que escalan hasta miles de órdenes y tareas
        val careerOrderStep = ((totalOrders / 10) + 1) * 10
        val careerTaskStep = ((totalTasks / 5) + 1) * 5

        return listOf(
            DriverQuest(
                id = dailyOrderTier.first,
                title = "Ritmo Diario (${dailyOrderTier.second} órdenes)",
                description = "Acepta ${dailyOrderTier.second} órdenes hoy",
                current = dailyOrders,
                target = dailyOrderTier.second,
                rewardXp = dailyOrderTier.third,
                isDaily = true,
                claimed = dailyOrderTier.first in claimedIds
            ),
            DriverQuest(
                id = dailyEarnTier.first,
                title = "Cosecha del Día ($${dailyEarnTier.second})",
                description = "Acumula $${dailyEarnTier.second} en órdenes hoy",
                current = dailyEarnings.toInt(),
                target = dailyEarnTier.second,
                rewardXp = dailyEarnTier.third,
                isDaily = true,
                claimed = dailyEarnTier.first in claimedIds
            ),
            DriverQuest(
                id = dailyDpmTier.first,
                title = "Francotirador $/Milla",
                description = "Acepta ${dailyDpmTier.second} órdenes de $2.00+/mi hoy",
                current = dailyHighDpm,
                target = dailyDpmTier.second,
                rewardXp = dailyDpmTier.third,
                isDaily = true,
                claimed = dailyDpmTier.first in claimedIds
            ),
            DriverQuest(
                id = streakId,
                title = "Racha Imparable (x$streakTarget)",
                description = "Alcanza una racha de $streakTarget órdenes seguidas",
                current = streak,
                target = streakTarget,
                rewardXp = streakTarget * 45,
                isDaily = true,
                claimed = streakId in claimedIds
            ),
            DriverQuest(
                id = "c_ord_$careerOrderStep",
                title = "Hito de Carrera: $careerOrderStep Órdenes",
                description = "Completa $careerOrderStep órdenes acumuladas",
                current = totalOrders,
                target = careerOrderStep,
                rewardXp = 300 + (careerOrderStep * 2).coerceAtMost(2000),
                isDaily = false,
                claimed = "c_ord_$careerOrderStep" in claimedIds
            ),
            DriverQuest(
                id = "c_tsk_$careerTaskStep",
                title = "Maestro de Tareas ($careerTaskStep)",
                description = "Completa $careerTaskStep misiones en tu carrera",
                current = totalTasks,
                target = careerTaskStep,
                rewardXp = 250 + (careerTaskStep * 5).coerceAtMost(1500),
                isDaily = false,
                claimed = "c_tsk_$careerTaskStep" in claimedIds
            )
        )
    }

    @Synchronized
    fun init(context: Context) {
        if (initialized) return
        val p = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val today = dayStamp()
        val savedDay = p.getString("day_stamp", today) ?: today
        val isNewDay = savedDay != today

        val totalXp = p.getLong("total_xp", 0L)
        val totalOrders = p.getInt("total_orders", 0)
        val totalHighDpm = p.getInt("total_high_dpm", 0)
        val totalTasks = p.getInt("total_tasks", 0)
        val bestStreak = p.getInt("best_streak", 0)
        val currentStreak = if (isNewDay) 0 else p.getInt("current_streak", 0)
        val dailyOrders = if (isNewDay) 0 else p.getInt("daily_orders", 0)
        val dailyEarnings = if (isNewDay) 0.0 else p.getFloat("daily_earnings", 0f).toDouble()
        val dailyHighDpm = if (isNewDay) 0 else p.getInt("daily_high_dpm", 0)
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
                .putString("claimed_ids", claimedSet.joinToString(","))
                .apply()
        }

        val (lvl, inLvl, nextLvl) = computeLevelProgress(totalXp)
        _state.value = GamificationState(
            totalXp = totalXp,
            level = lvl,
            xpInLevel = inLvl,
            xpForNextLevel = nextLvl,
            tier = DriverDiamondTier.forLevel(lvl),
            currentStreak = currentStreak,
            bestStreak = bestStreak,
            totalAcceptedOrders = totalOrders,
            totalHighDpmOrders = totalHighDpm,
            totalTasksCompleted = totalTasks,
            dailyOrders = dailyOrders,
            dailyEarnings = dailyEarnings,
            dailyHighDpmOrders = dailyHighDpm,
            quests = buildQuests(dailyOrders, dailyEarnings, dailyHighDpm, currentStreak, totalOrders, totalTasks, claimedSet)
        )
        initialized = true
    }

    @Synchronized
    fun recordAcceptedOrder(context: Context, payout: Double, miles: Double, minutes: Int) {
        init(context)
        val p = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val cur = _state.value
        val dpm = if (miles > 0.05) payout / miles else 0.0
        val isHighDpm = dpm >= 2.0
        val nextStreak = cur.currentStreak + 1
        val nextBest = maxOf(cur.bestStreak, nextStreak)
        val mult = (1.0 + (nextStreak.coerceAtMost(15) * 0.10)).coerceAtMost(2.5)

        val baseXp = 50L
        val payXp = (payout.coerceAtLeast(0.0) * 4.0).toLong()
        val dpmXp = when {
            dpm >= 3.0 -> 80L
            dpm >= 2.0 -> 40L
            else -> 0L
        }
        val earnedXp = ((baseXp + payXp + dpmXp) * mult).toLong().coerceAtLeast(50L)

        var newTotalXp = cur.totalXp + earnedXp
        val newTotalOrders = cur.totalAcceptedOrders + 1
        val newTotalHighDpm = cur.totalHighDpmOrders + if (isHighDpm) 1 else 0
        val newDailyOrders = cur.dailyOrders + 1
        val newDailyEarnings = cur.dailyEarnings + payout.coerceAtLeast(0.0)
        val newDailyHighDpm = cur.dailyHighDpmOrders + if (isHighDpm) 1 else 0

        val claimedRaw = p.getString("claimed_ids", "") ?: ""
        val claimedSet = claimedRaw.split(",").filter { it.isNotBlank() }.toMutableSet()
        var newTotalTasks = cur.totalTasksCompleted

        // Auto-reclamar tareas completadas para emoción instantánea
        val evaluated = buildQuests(newDailyOrders, newDailyEarnings, newDailyHighDpm, nextStreak, newTotalOrders, newTotalTasks, claimedSet)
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

        val (newLvl, inLvl, nextLvl) = computeLevelProgress(newTotalXp)
        val newTier = DriverDiamondTier.forLevel(newLvl)
        val leveledUp = newLvl > cur.level
        val banner = when {
            leveledUp && newTier != cur.tier -> "¡NUEVO RANGO! ${newTier.symbol} ${newTier.title} (Nivel $newLvl)"
            leveledUp -> "¡SUBISTE A NIVEL $newLvl! (+${earnedXp + bonusTaskXp} XP)"
            completedNow > 0 -> "¡$completedNow tarea(s) completada(s)! +${earnedXp + bonusTaskXp} XP"
            else -> "+$earnedXp XP (Racha x${String.format(Locale.US, "%.1f", mult)})"
        }

        val finalQuests = buildQuests(newDailyOrders, newDailyEarnings, newDailyHighDpm, nextStreak, newTotalOrders, newTotalTasks, claimedSet)

        p.edit()
            .putString("day_stamp", dayStamp())
            .putLong("total_xp", newTotalXp)
            .putInt("total_orders", newTotalOrders)
            .putInt("total_high_dpm", newTotalHighDpm)
            .putInt("total_tasks", newTotalTasks)
            .putInt("current_streak", nextStreak)
            .putInt("best_streak", nextBest)
            .putInt("daily_orders", newDailyOrders)
            .putFloat("daily_earnings", newDailyEarnings.toFloat())
            .putInt("daily_high_dpm", newDailyHighDpm)
            .putString("claimed_ids", claimedSet.joinToString(","))
            .apply()

        _state.value = GamificationState(
            totalXp = newTotalXp,
            level = newLvl,
            xpInLevel = inLvl,
            xpForNextLevel = nextLvl,
            tier = newTier,
            currentStreak = nextStreak,
            bestStreak = nextBest,
            totalAcceptedOrders = newTotalOrders,
            totalHighDpmOrders = newTotalHighDpm,
            totalTasksCompleted = newTotalTasks,
            dailyOrders = newDailyOrders,
            dailyEarnings = newDailyEarnings,
            dailyHighDpmOrders = newDailyHighDpm,
            quests = finalQuests,
            lastEventBanner = banner
        )
    }
}
'''
(base / "engine/DriverGamificationEngine.kt").write_text(engine_code, encoding="utf-8")

# 2. Crear ui/GamificationTabScreen.kt
ui_code = '''package com.dashpilotauto.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.data.AppThemeStyle
import com.dashpilotauto.app.engine.DriverDiamondTier
import com.dashpilotauto.app.engine.DriverGamificationEngine
import java.util.Locale

@Composable
fun GamificationTabScreen(theme: AppThemeStyle) {
    val context = LocalContext.current
    LaunchedEffect(context) { DriverGamificationEngine.init(context) }
    val state by DriverGamificationEngine.state.collectAsState()
    val primaryColor = Color(state.tier.primaryHex)
    val secondaryColor = Color(state.tier.secondaryHex)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        // Tarjeta Principal de Rango y Diamante
        Card(
            colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(2.dp, primaryColor),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(primaryColor.copy(alpha = 0.22f), Color.Transparent)
                        )
                    )
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(74.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(primaryColor, secondaryColor)))
                        .border(2.dp, Color.White.copy(alpha = 0.8f), CircleShape)
                ) {
                    Text(state.tier.symbol, fontSize = 34.sp, color = Color.White, fontWeight = FontWeight.Black)
                }

                Text(
                    text = "${state.tier.title.uppercase()} · NIVEL ${state.level}",
                    color = primaryColor,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black
                )

                Text(
                    text = state.lastEventBanner,
                    color = theme.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )

                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${state.xpInLevel} / ${state.xpForNextLevel} XP", color = theme.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text("Total: ${state.totalXp} XP", color = secondaryColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    LinearProgressIndicator(
                        progress = { state.levelProgress },
                        modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(999.dp)),
                        color = primaryColor,
                        trackColor = theme.elevatedSurface
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GamifStatPill("🔥 Racha", "${state.currentStreak} (x${String.format(Locale.US, "%.1f", state.streakMultiplier)})", Color(0xFFF59E0B), theme, Modifier.weight(1f))
                    GamifStatPill("✓ Tareas", "${state.totalTasksCompleted}", Color(0xFF22C55E), theme, Modifier.weight(1f))
                    GamifStatPill("📦 Órdenes", "${state.totalAcceptedOrders}", Color(0xFF38BDF8), theme, Modifier.weight(1f))
                }

                Button(
                    onClick = { DriverGamificationEngine.recordAcceptedOrder(context, 12.50, 4.2, 18) },
                    colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Probar +1 Orden (Demo XP y Diamante)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }

        // Misiones Activas
        Text("Objetivos y Misiones Activas", color = theme.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Black)
        state.quests.forEach { quest ->
            val accent = if (quest.isDaily) Color(0xFF38BDF8) else Color(0xFFA855F7)
            Card(
                colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(quest.title, color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Surface(color = accent.copy(alpha = 0.18f), shape = RoundedCornerShape(999.dp)) {
                            Text("+${quest.rewardXp} XP", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                        }
                    }
                    Text(quest.description, color = theme.textSecondary, fontSize = 12.sp)
                    LinearProgressIndicator(
                        progress = { quest.progress },
                        modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(999.dp)),
                        color = accent,
                        trackColor = theme.elevatedSurface
                    )
                    Text("${quest.current} / ${quest.target} (${(quest.progress * 100).toInt()}%)", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Mapa de Colores de Diamantes
        Text("Rangos y Colores de Diamante", color = theme.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Black)
        Card(
            colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, theme.borderColor),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DriverDiamondTier.entries.chunked(3).forEach { rowTiers ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        rowTiers.forEach { t ->
                            val unlocked = state.level >= t.minLevel
                            val c = Color(t.primaryHex)
                            Surface(
                                color = if (unlocked) c.copy(alpha = 0.18f) else theme.elevatedSurface.copy(alpha = 0.5f),
                                border = BorderStroke(1.dp, if (unlocked) c else theme.borderColor.copy(alpha = 0.4f)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(
                                    modifier = Modifier.padding(8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(t.symbol, color = if (unlocked) c else theme.textSecondary, fontSize = 18.sp, fontWeight = FontWeight.Black)
                                    Text(t.title.replace("Diamante ", ""), color = if (unlocked) theme.textPrimary else theme.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                    Text("Nv.${t.minLevel}+", color = if (unlocked) c else theme.textSecondary, fontSize = 9.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GamifStatPill(label: String, value: String, accent: Color, theme: AppThemeStyle, modifier: Modifier = Modifier) {
    Surface(
        color = theme.elevatedSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, color = theme.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text(value, color = accent, fontSize = 13.sp, fontWeight = FontWeight.Black, maxLines = 1)
        }
    }
}
'''
(base / "ui/GamificationTabScreen.kt").write_text(ui_code, encoding="utf-8")

# 3. Conectar AppPrefs.kt
p_prefs, s_prefs = backup_and_read("data/AppPrefs.kt")
s_prefs = replace_exact(
    s_prefs,
    '''        _autoAcceptCancelOnTouchFlow.value = prefs.getBoolean("auto_accept_cancel_on_touch", true)''',
    '''        _autoAcceptCancelOnTouchFlow.value = prefs.getBoolean("auto_accept_cancel_on_touch", true)
        com.dashpilotauto.app.engine.DriverGamificationEngine.init(context)''',
    "AppPrefs.kt (init)"
)
s_prefs = replace_exact(
    s_prefs,
    '''    @Synchronized
    fun addHistoryRecord(context: Context, record: OrderHistoryRecord) { init(context); persistHistory((listOf(record) + _historyRecords.value.filterNot { it.id == record.id }).take(120)) }''',
    '''    @Synchronized
    fun addHistoryRecord(context: Context, record: OrderHistoryRecord) {
        init(context)
        persistHistory((listOf(record) + _historyRecords.value.filterNot { it.id == record.id }).take(120))
        if (record.accepted) {
            com.dashpilotauto.app.engine.DriverGamificationEngine.recordAcceptedOrder(context, record.payout, record.miles, record.minutes)
        }
    }''',
    "AppPrefs.kt (addHistoryRecord)"
)
s_prefs = replace_exact(
    s_prefs,
    '''        if (!prefs.edit().putString(key, encodeOrderHistory(updated)).commit()) return false
        flow.value = updated
        return true''',
    '''        if (!prefs.edit().putString(key, encodeOrderHistory(updated)).commit()) return false
        flow.value = updated
        if (!simulator && record.accepted) {
            com.dashpilotauto.app.engine.DriverGamificationEngine.recordAcceptedOrder(context, record.payout, record.miles, record.minutes)
        }
        return true''',
    "AppPrefs.kt (addObservedDecision)"
)
p_prefs.write_text(s_prefs, encoding="utf-8")

# 4. Conectar DashPilotScreen.kt
p_ui, s_ui = backup_and_read("ui/DashPilotScreen.kt")
s_ui = replace_exact(
    s_ui,
    '''    HISTORY(ProArea.ACTIVITY, "Historial", "Pedidos y gastos registrados", Icons.Rounded.History),''',
    '''    GAMIFICATION(ProArea.ACTIVITY, "Niveles y Diamantes", "Puntos XP, misiones diarias y rangos", Icons.Rounded.EmojiEvents),
    HISTORY(ProArea.ACTIVITY, "Historial", "Pedidos y gastos registrados", Icons.Rounded.History),''',
    "DashPilotScreen.kt (ProPage)"
)
s_ui = replace_exact(
    s_ui,
    '''    val defaults = remember { setOf("FILTERS", "MESSAGES", "ROUTES", "BUBBLE", "PERMISSIONS") }''',
    '''    val defaults = remember { setOf("FILTERS", "GAMIFICATION", "MESSAGES", "ROUTES", "BUBBLE", "PERMISSIONS") }''',
    "DashPilotScreen.kt (defaults)"
)
s_ui = replace_exact(
    s_ui,
    '''                            ProPage.HISTORY -> {''',
    '''                            ProPage.GAMIFICATION -> item { GamificationTabScreen(theme) }
                            ProPage.HISTORY -> {''',
    "DashPilotScreen.kt (when page)"
)
p_ui.write_text(s_ui, encoding="utf-8")

# 5. Mostrar Diamante y Nivel en FloatingOfferBubbleService.kt
p_bub, s_bub = backup_and_read("service/FloatingOfferBubbleService.kt")
s_bub = replace_exact(
    s_bub,
    '''    val bubbleCtx = LocalContext.current''',
    '''    val bubbleCtx = LocalContext.current
    val gamifState by com.dashpilotauto.app.engine.DriverGamificationEngine.state.collectAsState()
    val diamondColor = Color(gamifState.tier.primaryHex)''',
    "FloatingOfferBubbleService.kt (gamifState)"
)
s_bub = replace_exact(
    s_bub,
    '''                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {''',
    '''                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = diamondColor.copy(alpha = 0.20f),
                            border = BorderStroke(1.2.dp, diamondColor),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = "${gamifState.tier.symbol} Nv.${gamifState.level} · ${gamifState.tier.title.replace("Diamante ", "")}",
                                color = diamondColor,
                                fontSize = scaledSp(10f, fontScale),
                                fontWeight = FontWeight.Black,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }''',
    "FloatingOfferBubbleService.kt (expanded header diamond)"
)
s_bub = replace_exact(
    s_bub,
    '''            if (showCloseBadge) {''',
    '''            val compactGamif by com.dashpilotauto.app.engine.DriverGamificationEngine.state.collectAsState()
            val compactDiamondColor = Color(compactGamif.tier.primaryHex)
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color(0xE60B172A),
                border = BorderStroke(1.2.dp, compactDiamondColor),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                Text(
                    text = "${compactGamif.tier.symbol}${compactGamif.level}",
                    color = compactDiamondColor,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                )
            }

            if (showCloseBadge) {''',
    "FloatingOfferBubbleService.kt (compact bubble diamond)"
)
p_bub.write_text(s_bub, encoding="utf-8")

print("✅ Sistema de Niveles, XP, Misiones y Diamantes instalado correctamente.")
