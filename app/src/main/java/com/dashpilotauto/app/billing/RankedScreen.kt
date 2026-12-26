package com.dashpilotauto.app.billing

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.MilitaryTech
import androidx.compose.material.icons.rounded.Refresh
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
    score < 300 -> "Plata" to 300
    score < 1000 -> "Oro" to 1000
    score < 2500 -> "Platino" to 2500
    score < 5000 -> "Diamante" to 5000
    score < 10000 -> "Leyenda" to 10000
    else -> "Máximo" to 10000
}

@Composable
fun RankedScreen(scrollable: Boolean = true) {
    val auth by AuthManager.state.collectAsState()
    val ui by RankedManager.state.collectAsState()

    LaunchedEffect(Unit) {
        RankedManager.fetchLeaderboard()
    }

    val myScore = auth.xpPoints + auth.totalEarnings.toInt()
    val (nextTier, targetScore) = nextRankTarget(myScore)
    val progress = (myScore.toFloat() / targetScore.toFloat()).coerceIn(0f, 1f)
    val myColor = rankColor(auth.rankTier)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Encabezado
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = Color(0xFFFACC15), modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(8.dp))
                Column {
                    Text("Ranked Global PRO", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Los mejores drivers por ganancias y XP", color = Color(0xFF94A3B8), fontSize = 12.sp)
                }
            }
            Button(
                onClick = { RankedManager.fetchLeaderboard() },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(18.dp))
            }
        }

        // Tarjeta de tu rango actual
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(listOf(Color(0xFF0F172A), Color(0xFF172554))),
                    RoundedCornerShape(18.dp)
                )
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
                    Text(String.format(Locale.US, "$%.2f", auth.totalEarnings), color = Color(0xFF22C55E), fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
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

        // Leyenda de Jerarquías
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            listOf("Bronce", "Plata", "Oro", "Platino", "Diamante", "Leyenda").forEach { tier ->
                val c = rankColor(tier)
                Box(
                    modifier = Modifier
                        .background(c.copy(alpha = 0.14f), RoundedCornerShape(8.dp))
                        .border(1.dp, c.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                ) {
                    Text(tier, color = c, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (ui.isLoading) {
            Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Color(0xFF22C55E))
            }
        } else if (ui.error != null) {
            Text(ui.error!!, color = Color(0xFFF87171), fontSize = 13.sp)
        } else {
            // Podio Top 3
            val top3 = ui.drivers.take(3)
            if (top3.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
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
                            Text(String.format(Locale.US, "$%.0f", d.totalEarnings), color = Color(0xFF22C55E), fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                            Text(d.rankTier, color = rankColor(d.rankTier), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Lista completa Top Drivers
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
                        Text(
                            String.format(Locale.US, "$%.2f", d.totalEarnings),
                            color = Color(0xFF22C55E),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp
                        )
                    }
                }
            }
        }
    }
}
