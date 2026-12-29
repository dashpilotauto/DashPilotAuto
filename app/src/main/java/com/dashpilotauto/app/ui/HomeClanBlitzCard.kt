package com.dashpilotauto.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.MilitaryTech
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.billing.AuthManager
import com.dashpilotauto.app.billing.RankedManager
import com.dashpilotauto.app.data.AppThemeStyle
import java.util.Locale

@Composable
fun HomeClanBlitzCard(
    theme: AppThemeStyle,
    onOpenClans: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val auth by AuthManager.state.collectAsState()
    val ui by RankedManager.clansBlitz.collectAsState()

    var claiming by remember { mutableStateOf(false) }
    var feedbackMsg by remember { mutableStateOf("") }
    var feedbackErr by remember { mutableStateOf(false) }

    LaunchedEffect(auth.isLoggedIn) {
        RankedManager.fetchClansAndBlitz(context)
    }

    val nowMs = System.currentTimeMillis()
    val featuredChallenge = remember(ui.challenges, nowMs) {
        ui.challenges.firstOrNull { it.canClaim }
            ?: ui.challenges.firstOrNull { !it.claimed && nowMs in it.startsAtMs..it.endsAtMs }
            ?: ui.challenges.firstOrNull()
    }

    val myClan = ui.myClan
    val myRank = remember(ui.topClans, myClan) {
        if (myClan == null) null else ui.topClans.firstOrNull { it.isMine || it.id == myClan.id }
    }
    val top1 = ui.topClans.firstOrNull()
    val top2 = ui.topClans.getOrNull(1)

    val amber = Color(0xFFF59E0B)
    val accent = Color(0xFF22C55E)
    val cyan = Color(0xFF38BDF8)
    val coral = Color(0xFFF87171)

    Surface(
        color = theme.cardSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            1.dp,
            if (featuredChallenge?.canClaim == true) amber else cyan.copy(alpha = 0.45f)
        ),
        modifier = modifier.fillMaxWidth().clickable { onOpenClans() }
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.Flag,
                        contentDescription = null,
                        tint = amber,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "Weekend Blitz & Clanes",
                        color = theme.textPrimary,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp
                    )
                }
                TextButton(
                    onClick = onOpenClans,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    modifier = Modifier.height(26.dp)
                ) {
                    Text("Ver todo", color = cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            // Bloque Weekend Blitz destacado
            if (featuredChallenge != null) {
                val targetTxt = when (featuredChallenge.metric) {
                    "earnings" -> String.format(Locale.US, "$%.0f", featuredChallenge.targetValue)
                    "xp" -> "${featuredChallenge.targetValue.toInt()} XP"
                    else -> "${featuredChallenge.targetValue.toInt()} ord"
                }
                val progTxt = when (featuredChallenge.metric) {
                    "earnings" -> String.format(Locale.US, "$%.2f", featuredChallenge.progress)
                    "xp" -> "${featuredChallenge.progress.toInt()} XP"
                    else -> "${featuredChallenge.progress.toInt()} ord"
                }
                val timeTxt = when {
                    nowMs < featuredChallenge.startsAtMs -> "Inicia en ${((featuredChallenge.startsAtMs - nowMs) / 3_600_000L).coerceAtLeast(1L)}h"
                    nowMs <= featuredChallenge.endsAtMs -> "Quedan ${((featuredChallenge.endsAtMs - nowMs) / 3_600_000L).coerceAtLeast(1L)}h"
                    else -> "Reclamo abierto"
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF0B1220))
                        .border(1.dp, if (featuredChallenge.canClaim) amber else Color(0xFF1E293B), RoundedCornerShape(12.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            featuredChallenge.title,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 6.dp)
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (featuredChallenge.scope == "clan") Color(0xFF0C4A6E) else Color(0xFF312E81))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                if (featuredChallenge.scope == "clan") "CLAN" else "INDIV",
                                color = Color.White,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color(0xFF1E293B))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(featuredChallenge.progressPct.coerceIn(0f, 1f))
                                .background(if (featuredChallenge.completed || featuredChallenge.claimed) accent else amber)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "$progTxt / $targetTxt • $timeTxt",
                            color = Color(0xFFCBD5E1),
                            fontSize = 10.sp
                        )
                        if (featuredChallenge.canClaim) {
                            Button(
                                enabled = !claiming,
                                onClick = {
                                    claiming = true
                                    RankedManager.claimBlitzReward(context, featuredChallenge.id) { ok, msg ->
                                        claiming = false
                                        feedbackErr = !ok
                                        feedbackMsg = msg
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = amber),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                modifier = Modifier.height(26.dp)
                            ) {
                                Text(
                                    if (claiming) "..." else "Reclamar",
                                    color = Color(0xFF111827),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        } else if (featuredChallenge.claimed) {
                            Text("Reclamado", color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        } else {
                            Text("${(featuredChallenge.progressPct * 100).toInt()}%", color = amber, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else {
                Text(
                    "Sin retos Weekend Blitz activos. Toca para ver clanes.",
                    color = theme.textSecondary,
                    fontSize = 11.sp
                )
            }

            if (feedbackMsg.isNotBlank()) {
                Text(
                    feedbackMsg,
                    color = if (feedbackErr) coral else accent,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            ui.activeDuel?.let { du ->
                val tot = (du.clanA.score + du.clanB.score).coerceAtLeast(1.0)
                val pctA = (du.clanA.score / tot).toFloat().coerceIn(0.08f, 0.92f)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF141126))
                        .border(1.dp, amber.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("⚔️ Duelo 1v1: [${du.clanA.tag}] ${String.format(Locale.US, "$%.0f", du.clanA.score)}", color = accent, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                        Text("${String.format(Locale.US, "$%.0f", du.clanB.score)} [${du.clanB.tag}]", color = cyan, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    Row(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)).background(cyan)) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(pctA).background(accent))
                    }
                }
            }

            // Bloque Ranking de Mi Clan o Top 3
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.MilitaryTech,
                        contentDescription = null,
                        tint = cyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        if (myClan != null) "Tu Clan en el Ranking" else "Top Clanes Global",
                        color = theme.textPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (myClan != null) {
                    val gapText = when {
                        myRank == null -> "Fuera del Top 20"
                        myRank.position == 1 && top2 != null ->
                            "Líder #1 (+${String.format(Locale.US, "$%.0f", (myRank.totalEarnings - top2.totalEarnings).coerceAtLeast(0.0))} sobre #2)"
                        myRank.position == 1 -> "Líder #1 del ranking"
                        top1 != null ->
                            "Posición #${myRank.position} • a ${String.format(Locale.US, "$%.0f", (top1.totalEarnings - myRank.totalEarnings).coerceAtLeast(0.0))} del #1"
                        else -> "Posición #${myRank.position}"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF0B2938))
                            .border(1.dp, cyan.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                "[${myClan.tag}] ${myClan.name}",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${myClan.members.size}/${myClan.maxMembers} miemb. • $gapText",
                                color = Color(0xFFCBD5E1),
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            String.format(Locale.US, "$%.0f", myClan.totalEarnings),
                            color = accent,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                } else if (ui.topClans.isNotEmpty()) {
                    ui.topClans.take(3).forEach { c ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "#${c.position} [${c.tag}] ${c.name} (${c.memberCount}/${c.maxMembers})",
                                color = theme.textSecondary,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 8.dp)
                            )
                            Text(
                                String.format(Locale.US, "$%.0f", c.totalEarnings),
                                color = accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                } else {
                    Text(
                        "Aún no hay clanes. Crea el tuyo desde Ranked → Clanes.",
                        color = theme.textSecondary,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}
