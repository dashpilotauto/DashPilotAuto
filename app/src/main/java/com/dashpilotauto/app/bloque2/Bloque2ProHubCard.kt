package com.dashpilotauto.app.bloque2

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.bloque1.Bloque2BridgeRegistry
import com.dashpilotauto.app.data.AppThemeStyle

@Composable
fun Bloque2ProHubCard(theme: AppThemeStyle) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { Bloque2BridgeRegistry.current = LiveBloque2RewardsBridge }
    val rw by RewardsPerformanceEngine.state.collectAsState()
    var activeTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("XP & Misiones", "Comercio PRO", "Comunidad")

    Surface(
        color = theme.cardSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.2.dp, theme.borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Suite Recompensas, Comercio & Comunidad (Bloque 2)", color = theme.textPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                tabs.forEachIndexed { i, label ->
                    val sel = activeTab == i
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (sel) theme.primaryAccent else theme.elevatedSurface)
                            .clickable { activeTab = i }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(label, color = if (sel) Color.White else theme.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            when (activeTab) {
                0 -> {
                    Text("XP: ${rw.totalXp} · 💎 ${rw.totalDiamonds} · 🪙 +${rw.totalBonusTokens} · Racha: x${rw.goodOrderStreak}", color = theme.secondaryAccent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    if (rw.lastPillBanner.isNotBlank()) {
                        Text("Último premio: ${rw.lastPillBanner}", color = theme.textPrimary, fontSize = 11.sp)
                    }
                    rw.missions.forEach { m ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${m.title} (${m.currentCount}/${m.targetCount})", color = theme.textSecondary, fontSize = 11.sp, modifier = Modifier.weight(1f))
                            if (m.completed && !m.claimed) {
                                Text(
                                    "Reclamar",
                                    color = theme.primaryAccent,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 11.sp,
                                    modifier = Modifier.clickable { RewardsPerformanceEngine.claimMission(m.id) }
                                )
                            } else {
                                Text(if (m.claimed) "Reclamado ✓" else "+${m.rewardDiamonds}💎", color = theme.textSecondary, fontSize = 10.sp)
                            }
                        }
                    }
                }
                1 -> {
                    Text("• Upgrade proporcional de plan, pago híbrido Wallet + DP Tokens + Stripe y pausa de licencia.", color = theme.textSecondary, fontSize = 11.sp)
                    Text("• Auto-activación de pases en bóveda, Gift Cards, cupones condicionales y recibos PDF.", color = theme.textSecondary, fontSize = 11.sp)
                }
                else -> {
                    Text("• Reportes comunitarios con expiración, radar de clan privado y estado de apps de reparto.", color = theme.textSecondary, fontSize = 11.sp)
                    OutlinedButton(
                        onClick = {
                            val txt = CommunitySocialProEngine.buildShareableShiftSummaryText(142.50, 24.00, 11, "Oro")
                            val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, txt)
                            context.startActivity(Intent.createChooser(i, "Compartir resumen del turno"))
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Compartir Tarjeta de Resumen (Sin datos privados)", color = theme.textPrimary, fontSize = 12.sp) }
                }
            }
        }
    }
}
