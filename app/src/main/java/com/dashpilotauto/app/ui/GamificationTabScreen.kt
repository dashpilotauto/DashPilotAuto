package com.dashpilotauto.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.data.AppThemeStyle
import com.dashpilotauto.app.engine.DriverDiamondTier
import com.dashpilotauto.app.engine.DriverGamificationEngine
import com.dashpilotauto.app.engine.DriverReward
import java.util.Locale

@Composable
private fun ConfettiBurstOverlay(
    triggerKey: Any,
    primaryColor: Color,
    secondaryColor: Color,
    modifier: Modifier = Modifier
) {
    val progress = remember { Animatable(1f) }
    var initialized by remember { mutableStateOf(false) }

    LaunchedEffect(triggerKey) {
        if (!initialized) {
            initialized = true
            return@LaunchedEffect
        }
        progress.snapTo(0f)
        progress.animateTo(1f, animationSpec = tween(1400, easing = LinearEasing))
    }

    if (progress.value < 0.99f) {
        val colors = listOf(primaryColor, secondaryColor, Color(0xFFFACC15), Color(0xFF00E5FF), Color.White)
        Canvas(modifier = modifier) {
            val t = progress.value
            val alpha = (1f - t).coerceIn(0f, 1f)
            val originX = size.width * 0.5f
            val originY = size.height * 0.28f
            for (i in 0 until 28) {
                val angle = (i * 137.5 * Math.PI / 180.0)
                val speed = (0.35f + (i % 5) * 0.16f) * size.minDimension
                val px = originX + kotlin.math.cos(angle).toFloat() * speed * t
                val py = originY + kotlin.math.sin(angle).toFloat() * speed * t + (t * t * 140f)
                val radius = (3.5f + (i % 4) * 1.4f).dp.toPx() * (1f - t * 0.4f)
                drawCircle(
                    color = colors[i % colors.size].copy(alpha = alpha),
                    radius = radius,
                    center = Offset(px, py)
                )
            }
        }
    }
}

@Composable
private fun AnimatedXpProgressBar(progress: Float, primary: Color, secondary: Color, trackColor: Color) {
    val inf = rememberInfiniteTransition(label = "xpBarShimmer")
    val shift by inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Reverse),
        label = "xpShift"
    )
    val safeProgress = progress.coerceIn(0.03f, 1f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(12.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(trackColor)
            .border(1.dp, primary.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(safeProgress)
                .fillMaxHeight()
                .clip(RoundedCornerShape(999.dp))
                .background(
                    Brush.horizontalGradient(
                        colorStops = arrayOf(
                            0f to primary,
                            shift.coerceIn(0.15f, 0.85f) to secondary,
                            1f to primary
                        )
                    )
                )
        )
    }
}

@Composable
fun GamificationTabScreen(theme: AppThemeStyle) {
    val context = LocalContext.current
    LaunchedEffect(context) { DriverGamificationEngine.init(context) }
    val state by DriverGamificationEngine.state.collectAsState()
    val authSync by com.dashpilotauto.app.billing.AuthManager.state.collectAsState()
        val tierLower = authSync.rankTier.lowercase()
    val primaryColor = when {
        tierLower.contains("cósmic") || tierLower.contains("cosmic") -> Color(0xFFA855F7)
        tierLower.contains("solar") -> Color(0xFFF97316)
        tierLower.contains("obsidiana") -> Color(0xFF94A3B8)
        tierLower.contains("dorado") || tierLower.contains("oro") -> Color(0xFFFACC15)
        tierLower.contains("rosa") -> Color(0xFFF472B6)
        tierLower.contains("cian") -> Color(0xFF22D3EE)
        tierLower.contains("topacio") -> Color(0xFFF59E0B)
        tierLower.contains("amatista") -> Color(0xFFC084FC)
        tierLower.contains("rub") -> Color(0xFFEF4444)
        tierLower.contains("zafiro") -> Color(0xFF3B82F6)
        tierLower.contains("esmeralda") -> Color(0xFF10B981)
        tierLower.contains("jade") -> Color(0xFF34D399)
        tierLower.contains("platino") -> Color(0xFF38BDF8)
        tierLower.contains("plata") -> Color(0xFFCBD5E1)
        else -> Color(0xFFCD7F32)
    }
    val secondaryColor = primaryColor.copy(alpha = 0.85f)

    val inf = rememberInfiniteTransition(label = "diamondSpin")
    val spinAngle by inf.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart),
        label = "spinAngle"
    )

    var subTab by remember { mutableIntStateOf(0) } // 0=Misiones, 1=Rewards, 2=Rangos, 3=Admin

    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        Card(
            colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(2.dp, primaryColor),
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(primaryColor.copy(alpha = 0.22f), Color.Transparent)))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(82.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(primaryColor, secondaryColor)))
                        .border(2.5.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                ) {
                    Text(
                        text = state.tier.symbol,
                        fontSize = 40.sp,
                        color = Color.White,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.rotate(spinAngle)
                    )
                }

                val titleShimmerShift by inf.animateFloat(
                    initialValue = -0.3f,
                    targetValue = 1.3f,
                    animationSpec = infiniteRepeatable(tween(2100, easing = LinearEasing), RepeatMode.Restart),
                    label = "titleShimmer"
                )
                val titleBrush = Brush.linearGradient(
                    colors = listOf(primaryColor, secondaryColor, Color.White, secondaryColor, primaryColor),
                    start = Offset(titleShimmerShift * 520f - 140f, 0f),
                    end = Offset(titleShimmerShift * 520f + 140f, 90f)
                )
                Text(
                    text = "${authSync.rankTier.uppercase()} · NIVEL ${authSync.userLevel}",
                    style = TextStyle(
                        brush = titleBrush,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.6.sp
                    )
                )

                Text(
                    text = state.lastEventBanner,
                    color = if (state.isDemoPreview) Color(0xFFFACC15) else theme.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )

                val rollUpXp by animateIntAsState(
                    targetValue = state.xpInLevel.toInt(),
                    animationSpec = tween(durationMillis = 650),
                    label = "rollUpXp"
                )
                val rollUpSpendable by animateIntAsState(
                    targetValue = state.spendableXp.toInt(),
                    animationSpec = tween(durationMillis = 650),
                    label = "rollUpSpendable"
                )
                val smoothProgress by animateFloatAsState(
                    targetValue = state.levelProgress,
                    animationSpec = tween(durationMillis = 650),
                    label = "smoothXpProg"
                )
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    var remXp = authSync.xpPoints.coerceAtLeast(0)
                    var calcLevel = 1
                    var xpNeeded = 200
                    while (remXp >= xpNeeded) {
                        remXp -= xpNeeded
                        calcLevel += 1
                        xpNeeded = 200 + (calcLevel - 1) * 50
                    }
                    val syncedProgress = (remXp.toFloat() / xpNeeded.toFloat()).coerceIn(0f, 1f)
                    val pct = (syncedProgress * 100).toInt()
                    val faltanXp = (xpNeeded - remXp).coerceAtLeast(0)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Nv.$calcLevel: $remXp / $xpNeeded XP ($pct%)", color = theme.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text("Faltan $faltanXp XP → Nv.${calcLevel + 1}", color = secondaryColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    AnimatedXpProgressBar(syncedProgress, primaryColor, secondaryColor, theme.elevatedSurface)
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GamifStatPill("🔥 Racha", "${state.currentStreak} (x${String.format(Locale.US, "%.1f", state.streakMultiplier)})", Color(0xFFF59E0B), theme, Modifier.weight(1f))
                    GamifStatPill("✓ Tareas", "${state.totalTasksCompleted}", Color(0xFF22C55E), theme, Modifier.weight(1f))
                    GamifStatPill("⚡ Auto", "${state.totalAutoClicks + state.totalAutoMessages + state.totalAutoRoutes}", Color(0xFF38BDF8), theme, Modifier.weight(1f))
                }

                Button(
                    onClick = { DriverGamificationEngine.triggerDemoPreview(context) },
                    colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (state.isDemoPreview) "Demo activa (vuelve al progreso real en 5s)..." else "Probar +1 Orden (Demo 5s)",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }
            }
            ConfettiBurstOverlay(
                triggerKey = "${state.level}_${state.totalXp}_${state.isDemoPreview}",
                primaryColor = primaryColor,
                secondaryColor = secondaryColor,
                modifier = Modifier.matchParentSize()
            )
            }
        }

        // Navegación interna
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Misiones", "Rewards", "Rangos").forEachIndexed { idx, label ->
                val active = subTab == idx
                Button(
                    onClick = { subTab = idx },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = if (active) primaryColor else theme.elevatedSurface)
                ) {
                    Text(label, color = if (active) Color.White else theme.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }

        when (subTab) {
            0 -> {
                state.quests.forEach { quest ->
                    val diffColor = Color(quest.difficulty.colorHex)
                    Card(
                        colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, diffColor.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(quest.title, color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.weight(1f))
                                Surface(color = diffColor.copy(alpha = 0.18f), shape = RoundedCornerShape(999.dp)) {
                                    Text("${quest.difficulty.label} · +${quest.rewardXp} XP", color = diffColor, fontSize = 10.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                                }
                            }
                            Text(quest.description, color = theme.textSecondary, fontSize = 12.sp)
                            AnimatedXpProgressBar(quest.progress, diffColor, secondaryColor, theme.elevatedSurface)
                            Text("${quest.current} / ${quest.target} (${(quest.progress * 100).toInt()}%)", color = diffColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            1 -> {
                Text("Premios por Nivel y Canje XP", color = theme.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Black)
                state.rewards.forEach { rw ->
                    val unlocked = maxOf(state.level.toInt(), authSync.userLevel) >= rw.requiredLevel && (rw.isLevelReward || maxOf(state.spendableXp.toLong(), authSync.xpPoints.toLong()) >= rw.xpCost.toLong())
                    val accent = if (rw.claimed) Color(0xFF22C55E) else if (unlocked) primaryColor else theme.borderColor
                    Card(
                        colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.2.dp, accent),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("${rw.icon} ${rw.title}", color = theme.textPrimary, fontWeight = FontWeight.Black, fontSize = 14.sp, modifier = Modifier.weight(1f))
                                Text(
                                    text = if (rw.isLevelReward) "Nivel ${rw.requiredLevel}+" else "${rw.xpCost} XP",
                                    color = accent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                            Text(rw.description, color = theme.textSecondary, fontSize = 12.sp)
                            Button(
                                onClick = { DriverGamificationEngine.claimReward(context, rw.id) },
                                enabled = !rw.claimed && unlocked,
                                colors = ButtonDefaults.buttonColors(containerColor = if (rw.claimed) Color(0xFF14532D) else primaryColor),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = when {
                                        rw.claimed -> "✓ Premio Reclamado"
                                        unlocked -> "Reclamar Premio"
                                        else -> "Bloqueado (Nivel ${rw.requiredLevel} / ${rw.xpCost} XP)"
                                    },
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
            2 -> {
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
                                    val unlocked = maxOf(state.level, authSync.userLevel) >= t.minLevel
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
                                            Text(t.symbol, color = if (unlocked) c else theme.textSecondary, fontSize = 20.sp, fontWeight = FontWeight.Black)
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
            3 -> {
                AdminRewardsPanel(theme, state.rewards, primaryColor)
            }
        }
    }
}

@Composable
private fun AdminRewardsPanel(theme: AppThemeStyle, rewards: List<DriverReward>, accent: Color) {
    val context = LocalContext.current
    var title by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var icon by remember { mutableStateOf("🏆") }
    var reqLevelText by remember { mutableStateOf("5") }
    var xpCostText by remember { mutableStateOf("0") }
    var isLevelReward by remember { mutableStateOf(true) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card(
            colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.2.dp, accent),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Panel Admin · Crear Premio", color = accent, fontWeight = FontWeight.Black, fontSize = 15.sp)
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Nombre del premio") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Descripción motivacional") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = icon, onValueChange = { icon = it }, label = { Text("Emoji") }, singleLine = true, modifier = Modifier.weight(0.7f))
                    OutlinedTextField(value = reqLevelText, onValueChange = { reqLevelText = it }, label = { Text("Nivel mín.") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = xpCostText, onValueChange = { xpCostText = it }, label = { Text("Costo XP") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Premio por nivel (gratis al alcanzar nivel)", color = theme.textPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Switch(checked = isLevelReward, onCheckedChange = { isLevelReward = it })
                }
                Button(
                    onClick = {
                        if (title.isNotBlank()) {
                            DriverGamificationEngine.upsertAdminReward(
                                context,
                                DriverReward(
                                    id = "rw_adm_${System.currentTimeMillis()}",
                                    title = title.trim(),
                                    description = desc.trim().ifBlank { "Premio personalizado del conductor" },
                                    requiredLevel = reqLevelText.toIntOrNull()?.coerceAtLeast(1) ?: 1,
                                    xpCost = if (isLevelReward) 0 else (xpCostText.toIntOrNull()?.coerceAtLeast(0) ?: 100),
                                    icon = icon.trim().ifBlank { "🎁" },
                                    isLevelReward = isLevelReward
                                )
                            )
                            title = ""; desc = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Guardar Premio", color = Color.White, fontWeight = FontWeight.Bold) }
            }
        }

        rewards.forEach { rw ->
            Surface(
                color = theme.elevatedSurface,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${rw.icon} ${rw.title}", color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text("Nv.${rw.requiredLevel} · ${if (rw.isLevelReward) "Por nivel" else "${rw.xpCost} XP"}", color = theme.textSecondary, fontSize = 11.sp)
                    }
                    TextButton(onClick = { DriverGamificationEngine.deleteAdminReward(context, rw.id) }) {
                        Text("Eliminar", color = Color(0xFFF87171), fontWeight = FontWeight.Bold, fontSize = 11.sp)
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
