package com.dashpilotauto.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.data.AppThemeStyle
import com.dashpilotauto.app.engine.MotivationPrize
import com.dashpilotauto.app.engine.ShiftMotivationEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.random.Random

@Composable
fun ShiftMotivationTabScreen(theme: AppThemeStyle) {
    val context = LocalContext.current
    LaunchedEffect(context) { ShiftMotivationEngine.init(context) }
    val state by ShiftMotivationEngine.state.collectAsState()
    var subTab by remember { mutableIntStateOf(0) } // 0=Cofres/Ruleta, 1=Retos Relámpago, 2=Planificador
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val boostActive = state.isXpBoostActive(nowMs)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        if (boostActive) {
            Surface(
                color = Color(0xFF422006),
                border = BorderStroke(1.5.dp, Color(0xFFFACC15)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "⚡ BONO ACTIVO: XP x2 en tus órdenes (${state.remainingBoostMinutes(nowMs)} min restantes)",
                    color = Color(0xFFFDE047),
                    fontWeight = FontWeight.Black,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        // Navegación 3 bloques
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("🎰 Ruleta", "⚡ Relámpago", "🎯 Planificador").forEachIndexed { idx, label ->
                val active = subTab == idx
                Button(
                    onClick = { subTab = idx },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = if (active) theme.primaryAccent else theme.elevatedSurface)
                ) {
                    Text(label, color = if (active) Color.White else theme.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }

        when (subTab) {
            0 -> ChestAndRouletteSection(theme, state)
            1 -> TurboChallengesSection(theme, state, nowMs)
            2 -> DailyGoalPlannerSection(theme, state, nowMs)
        }
    }
}

@Composable
private fun ChestAndRouletteSection(theme: AppThemeStyle, state: com.dashpilotauto.app.engine.ShiftMotivationState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val wheelRotation = remember { Animatable(0f) }
    var spinning by remember { mutableStateOf(false) }
    var lastWonText by remember { mutableStateOf(state.lastBanner) }
    var newPrizeTitle by remember { mutableStateOf("") }
    var newPrizeEmoji by remember { mutableStateOf("🎉") }
    var newPrizeXp by remember { mutableStateOf("150") }
    var newPrizeBoost by remember { mutableStateOf("0") }

    val sliceColors = listOf(
        Color(0xFF2563EB), Color(0xFF10B981), Color(0xFFF59E0B),
        Color(0xFFEC4899), Color(0xFF8B5CF6), Color(0xFF06B6D4),
        Color(0xFFEF4444), Color(0xFF84CC16)
    )

    fun spinWheel(isDemo: Boolean) {
        if (spinning || state.prizes.isEmpty()) return
        if (!isDemo && state.availableSpins <= 0) return
        spinning = true
        val chosenIdx = Random.nextInt(state.prizes.size)
        val chosen = state.prizes[chosenIdx]
        val sliceAngle = 360f / state.prizes.size.toFloat()
        val targetSliceCenter = chosenIdx * sliceAngle + sliceAngle / 2f
        val targetAngle = wheelRotation.value + 1440f + (360f - (targetSliceCenter % 360f))

        scope.launch {
            wheelRotation.animateTo(
                targetValue = targetAngle,
                animationSpec = tween(durationMillis = 2600, easing = FastOutSlowInEasing)
            )
            lastWonText = if (isDemo) {
                "✨ DEMO: ${chosen.emoji} ${chosen.title} (+${chosen.bonusXp} XP)"
            } else {
                "🎉 ¡Ganaste: ${ShiftMotivationEngine.claimPrizeResult(context, chosen, consumeSpin = true, consumeChest = false)}!"
            }
            spinning = false
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.5.dp, Color(0xFFF59E0B)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Cofres y Ruleta de Turno", color = Color(0xFFFBBF24), fontWeight = FontWeight.Black, fontSize = 16.sp)
                Text(
                    "Progreso próximo cofre: ${state.ordersTowardNextChest}/${ShiftMotivationEngine.ORDERS_PER_CHEST} órdenes",
                    color = theme.textSecondary,
                    fontSize = 12.sp
                )
                LinearProgressIndicator(
                    progress = { state.ordersTowardNextChest.toFloat() / ShiftMotivationEngine.ORDERS_PER_CHEST.toFloat() },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(999.dp)),
                    color = Color(0xFFF59E0B),
                    trackColor = theme.elevatedSurface
                )

                // Ruleta visual en Canvas
                Box(contentAlignment = Alignment.TopCenter, modifier = Modifier.size(185.dp)) {
                    Canvas(
                        modifier = Modifier
                            .padding(top = 14.dp)
                            .size(164.dp)
                            .graphicsLayer { rotationZ = wheelRotation.value }
                    ) {
                        val count = state.prizes.size.coerceAtLeast(1)
                        val sweep = 360f / count
                        for (i in 0 until count) {
                            drawArc(
                                color = sliceColors[i % sliceColors.size],
                                startAngle = i * sweep - 90f,
                                sweepAngle = sweep,
                                useCenter = true,
                                size = Size(size.width, size.height)
                            )
                        }
                        drawCircle(Color(0xFF0F172A), radius = size.minDimension * 0.18f)
                        drawCircle(Color.White, radius = size.minDimension * 0.08f)
                    }
                    Text("▼", color = Color(0xFFFACC15), fontSize = 20.sp, fontWeight = FontWeight.Black)
                }

                Text(lastWonText, color = Color(0xFF4ADE80), fontWeight = FontWeight.Bold, fontSize = 12.sp)

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { spinWheel(isDemo = false) },
                        enabled = !spinning && state.availableSpins > 0,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Girar (${state.availableSpins})", color = Color.Black, fontWeight = FontWeight.Black, fontSize = 12.sp)
                    }
                    Button(
                        onClick = {
                            val won = ShiftMotivationEngine.openChest(context)
                            if (won != null) lastWonText = "🎁 Cofre abierto: ${won.emoji} ${won.title} (+${won.bonusXp} XP)"
                        },
                        enabled = !spinning && state.availableChests > 0,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cofre (${state.availableChests})", color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp)
                    }
                }

                OutlinedButton(
                    onClick = { spinWheel(isDemo = true) },
                    enabled = !spinning,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Probar Giro de Ruleta (Demo sin gastar)", color = Color(0xFF38BDF8), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (state.recentWins.isNotEmpty()) {
            Card(colors = CardDefaults.cardColors(containerColor = theme.cardSurface), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Últimos Premios Ganados", color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    state.recentWins.take(4).forEach { w ->
                        Text("• $w", color = theme.textSecondary, fontSize = 11.5.sp)
                    }
                }
            }
        }

        // Configurar premios propios
        Card(colors = CardDefaults.cardColors(containerColor = theme.cardSurface), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Personalizar Premios de Ruleta/Cofre", color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                state.prizes.forEach { prize ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("${prize.emoji} ${prize.title} (+${prize.bonusXp} XP)", color = theme.textSecondary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        if (state.prizes.size > 2) {
                            TextButton(onClick = { ShiftMotivationEngine.deletePrize(context, prize.id) }) {
                                Text("Quitar", color = Color(0xFFF87171), fontSize = 11.sp)
                            }
                        }
                    }
                }
                OutlinedTextField(value = newPrizeTitle, onValueChange = { newPrizeTitle = it }, label = { Text("Nuevo premio (ej. Helado gratis)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = newPrizeEmoji, onValueChange = { newPrizeEmoji = it }, label = { Text("Emoji") }, singleLine = true, modifier = Modifier.weight(0.7f))
                    OutlinedTextField(value = newPrizeXp, onValueChange = { newPrizeXp = it }, label = { Text("Bono XP") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = newPrizeBoost, onValueChange = { newPrizeBoost = it }, label = { Text("x2 (min)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                }
                Button(
                    onClick = {
                        if (newPrizeTitle.isNotBlank()) {
                            ShiftMotivationEngine.addCustomPrize(
                                context,
                                newPrizeTitle,
                                newPrizeEmoji,
                                newPrizeXp.toIntOrNull() ?: 100,
                                newPrizeBoost.toIntOrNull() ?: 0
                            )
                            newPrizeTitle = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Agregar Premio a la Ruleta", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
            }
        }
    }
}

@Composable
private fun TurboChallengesSection(theme: AppThemeStyle, state: com.dashpilotauto.app.engine.ShiftMotivationState, nowMs: Long) {
    val context = LocalContext.current
    val active = state.activeTurbo

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (active != null) {
            val remSec = ((active.deadlineMs - nowMs).coerceAtLeast(0L) / 1000L)
            val mm = remSec / 60L
            val ss = remSec % 60L
            val expired = !active.completed && remSec <= 0L
            val accent = if (active.completed) Color(0xFF22C55E) else if (expired) Color(0xFFEF4444) else Color(0xFF38BDF8)

            Card(
                colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(2.dp, accent),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("⚡ ${active.title}", color = accent, fontWeight = FontWeight.Black, fontSize = 15.sp, modifier = Modifier.weight(1f))
                        Text(
                            text = if (active.completed) "✓ COMPLETADO" else if (expired) "EXPIRADO" else String.format(Locale.US, "%02d:%02d", mm, ss),
                            color = accent,
                            fontWeight = FontWeight.Black,
                            fontSize = 15.sp
                        )
                    }
                    Text(active.description, color = theme.textSecondary, fontSize = 12.sp)
                    LinearProgressIndicator(
                        progress = { active.progress },
                        modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(999.dp)),
                        color = accent,
                        trackColor = theme.elevatedSurface
                    )
                    val progressLabel = if (active.targetDollars > 0.0) {
                        String.format(Locale.US, "$%.2f / $%.2f (+%d XP + 1 Cofre)", active.currentDollars, active.targetDollars, active.rewardXp)
                    } else {
                        "${active.currentOrders} / ${active.targetOrders} órdenes (+${active.rewardXp} XP + 1 Cofre)"
                    }
                    Text(progressLabel, color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    OutlinedButton(
                        onClick = { ShiftMotivationEngine.cancelTurboChallenge(context) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (active.completed || expired) "Cerrar Reto" else "Cancelar Reto", color = Color(0xFFF87171)) }
                }
            }
        }

        Text("Elige un Reto Relámpago (${state.completedTurbosCount} completados)", color = theme.textPrimary, fontWeight = FontWeight.Black, fontSize = 15.sp)
        ShiftMotivationEngine.turboPresets.forEach { preset ->
            Card(
                colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(preset.title, color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Text("+${preset.rewardXp} XP", color = Color(0xFF38BDF8), fontWeight = FontWeight.Black, fontSize = 12.sp)
                    }
                    Text(preset.description, color = theme.textSecondary, fontSize = 12.sp)
                    Button(
                        onClick = { ShiftMotivationEngine.startTurboChallenge(context, preset) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Activar Reto (${preset.durationMinutes} min)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                }
            }
        }
    }
}

@Composable
private fun DailyGoalPlannerSection(theme: AppThemeStyle, state: com.dashpilotauto.app.engine.ShiftMotivationState, nowMs: Long) {
    val context = LocalContext.current
    var goalText by remember(state.plannerGoalDollars) { mutableStateOf(String.format(Locale.US, "%.0f", state.plannerGoalDollars)) }
    var hoursText by remember(state.plannerShiftHours) { mutableStateOf(String.format(Locale.US, "%.1f", state.plannerShiftHours)) }

    val remDollars = state.remainingGoalDollars()
    val reqPerHour = state.requiredPerHour(nowMs)
    val ordersLeft = state.estimatedOrdersLeft()
    val progress = (state.earnedToday / state.plannerGoalDollars.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)
    val paceHint = when {
        remDollars <= 0.0 -> "🏆 ¡Meta lograda! Todo lo extra hoy es ganancia pura."
        reqPerHour <= 20.0 -> "🟢 Ritmo excelente: vas muy cómodo para cumplir tu meta."
        reqPerHour <= 28.0 -> "🟡 Buen ritmo: mantén filtros de $1.80+/mi."
        else -> "🔥 Hora de acelerar: activa un Reto Relámpago para empujar el cierre."
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.5.dp, Color(0xFF22C55E)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Planificador de Meta del Día", color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 16.sp)
            Text(
                text = String.format(Locale.US, "$%.2f / $%.0f (%d%%)", state.earnedToday, state.plannerGoalDollars, (progress * 100).toInt()),
                color = theme.textPrimary,
                fontSize = 26.sp,
                fontWeight = FontWeight.Black
            )
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(999.dp)),
                color = Color(0xFF22C55E),
                trackColor = theme.elevatedSurface
            )
            Text(paceHint, color = Color(0xFFFDE047), fontSize = 12.sp, fontWeight = FontWeight.Bold)

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PlannerStatBox("Falta", String.format(Locale.US, "$%.2f", remDollars), Color(0xFF38BDF8), theme, Modifier.weight(1f))
                PlannerStatBox("Necesitas/h", String.format(Locale.US, "$%.1f/h", reqPerHour), Color(0xFFF59E0B), theme, Modifier.weight(1f))
                PlannerStatBox("Órdenes est.", "~$ordersLeft", Color(0xFF4ADE80), theme, Modifier.weight(1f))
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = goalText, onValueChange = { goalText = it }, label = { Text("Meta hoy ($)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(value = hoursText, onValueChange = { hoursText = it }, label = { Text("Horas turno") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        val g = goalText.replace(",", ".").toDoubleOrNull() ?: state.plannerGoalDollars
                        val h = hoursText.replace(",", ".").toDoubleOrNull() ?: state.plannerShiftHours
                        ShiftMotivationEngine.updatePlanner(context, g, h, restartClock = false)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                    modifier = Modifier.weight(1f)
                ) { Text("Guardar Meta", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp) }

                OutlinedButton(
                    onClick = {
                        val g = goalText.replace(",", ".").toDoubleOrNull() ?: state.plannerGoalDollars
                        val h = hoursText.replace(",", ".").toDoubleOrNull() ?: state.plannerShiftHours
                        ShiftMotivationEngine.updatePlanner(context, g, h, restartClock = true)
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("Iniciar Turno", color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold, fontSize = 12.sp) }
            }
        }
    }
}

@Composable
private fun PlannerStatBox(label: String, value: String, accent: Color, theme: AppThemeStyle, modifier: Modifier = Modifier) {
    Surface(
        color = theme.elevatedSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, color = theme.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text(value, color = accent, fontSize = 14.sp, fontWeight = FontWeight.Black, maxLines = 1)
        }
    }
}
