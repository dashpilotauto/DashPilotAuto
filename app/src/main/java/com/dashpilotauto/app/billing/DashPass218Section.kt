package com.dashpilotauto.app.billing

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun DashPass218Section(
    onFeedback: (Boolean, String) -> Unit
) {
    val context = LocalContext.current
    val auth by AuthManager.state.collectAsState()
    val pass by RankedManager.dashPass.collectAsState()
    var claimingKey by remember { mutableStateOf("") }

    val cyan = Color(0xFF38BDF8)
    val accent = Color(0xFF22C55E)
    val amber = Color(0xFFF59E0B)

    LaunchedEffect(auth.isLoggedIn) {
        if (auth.isLoggedIn) RankedManager.fetchDashPass()
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.horizontalGradient(listOf(Color(0xFF172554), Color(0xFF2B1C06))), RoundedCornerShape(18.dp))
                .border(1.5.dp, amber.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("🎟️ DashPass Temporada ${pass.seasonNumber} (25 Niveles)", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                TextButton(
                    onClick = { RankedManager.fetchDashPass() },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    modifier = Modifier.height(26.dp)
                ) {
                    Text("↻", color = cyan, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
            Text(
                "Nivel actual: ${pass.currentLevel}/25 • ${pass.points} pts • Ruta PRO: ${if (pass.proUnlocked) "DESBLOQUEADA ✓" else "Requiere PRO/Élite"}",
                color = Color(0xFFFDE68A),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
            val pct = (pass.currentLevel / 25f).coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFF1E293B))) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(pct).background(Brush.horizontalGradient(listOf(cyan, amber))))
            }
        }

        if (!auth.isLoggedIn) {
            Text("Inicia sesión para acumular puntos y reclamar recompensas de DashPass.", color = Color(0xFF94A3B8), fontSize = 12.sp)
        } else if (pass.isLoading && pass.levels.isEmpty()) {
            Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = cyan, modifier = Modifier.size(26.dp))
            }
        } else {
            pass.levels.forEach { lv ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF0F172A))
                        .border(1.dp, if (lv.unlocked) cyan.copy(alpha = 0.55f) else Color(0xFF1E293B), RoundedCornerShape(14.dp))
                        .padding(11.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Nivel ${lv.level}", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                        Text("${lv.requiredPoints} pts", color = if (lv.unlocked) accent else Color(0xFF94A3B8), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        // Ruta Gratis
                        val freeKey = "${lv.level}:free"
                        Button(
                            enabled = lv.unlocked && !lv.freeClaimed && claimingKey.isBlank(),
                            onClick = {
                                claimingKey = freeKey
                                RankedManager.claimDashPassLevel(context, lv.level, "free") { ok, msg ->
                                    claimingKey = ""
                                    onFeedback(ok, msg)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (lv.freeClaimed) Color(0xFF0B291E) else if (lv.unlocked) cyan else Color(0xFF1E293B)
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                if (lv.freeClaimed) "Gratis ✓" else "Gratis: ${lv.freeRewardLabel}",
                                color = if (lv.freeClaimed) accent else if (lv.unlocked) Color(0xFF04111F) else Color(0xFF94A3B8),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        // Ruta PRO
                        val proKey = "${lv.level}:pro"
                        val canPro = lv.unlocked && pass.proUnlocked && !lv.proClaimed && claimingKey.isBlank()
                        Button(
                            enabled = canPro,
                            onClick = {
                                claimingKey = proKey
                                RankedManager.claimDashPassLevel(context, lv.level, "pro") { ok, msg ->
                                    claimingKey = ""
                                    onFeedback(ok, msg)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (lv.proClaimed) Color(0xFF0B291E) else if (canPro) amber else Color(0xFF1E293B)
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                if (lv.proClaimed) "PRO ✓" else "PRO: ${lv.proRewardLabel}",
                                color = if (lv.proClaimed) accent else if (canPro) Color(0xFF111827) else Color(0xFF94A3B8),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}
