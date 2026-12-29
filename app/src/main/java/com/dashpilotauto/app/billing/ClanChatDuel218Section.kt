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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

@Composable
fun ClanChatDuel218Section(
    myClan: MyClanInfo?,
    activeDuel: ClanDuelInfo?,
    onFeedback: (Boolean, String) -> Unit
) {
    val chat by RankedManager.clanChat.collectAsState()
    var msgInput by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }

    val cyan = Color(0xFF38BDF8)
    val accent = Color(0xFF22C55E)
    val amber = Color(0xFFF59E0B)
    val coral = Color(0xFFF87171)

    LaunchedEffect(myClan?.id) {
        if (myClan != null) RankedManager.fetchClanChat()
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1. Duelo Semanal 1v1 en vivo
        if (activeDuel != null) {
            val total = (activeDuel.clanA.score + activeDuel.clanB.score).coerceAtLeast(1.0)
            val pctA = (activeDuel.clanA.score / total).toFloat().coerceIn(0.08f, 0.92f)
            val remHrs = ((activeDuel.endsAtMs - System.currentTimeMillis()).coerceAtLeast(3_600_000L) / 3_600_000L)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF141126), RoundedCornerShape(18.dp))
                    .border(1.5.dp, amber.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("⚔️ Duelo Semanal 1v1 (${activeDuel.weekKey})", color = amber, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                    Text("Quedan ${remHrs}h", color = Color(0xFFFDE68A), fontSize = 11.sp)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("[${activeDuel.clanA.tag}] ${String.format(Locale.US, "$%.0f", activeDuel.clanA.score)}", color = accent, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                    Text("${String.format(Locale.US, "$%.0f", activeDuel.clanB.score)} [${activeDuel.clanB.tag}]", color = cyan, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                }
                Row(
                    modifier = Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(6.dp)).background(cyan)
                ) {
                    Box(modifier = Modifier.fillMaxHeight().fillMaxWidth(pctA).background(accent))
                }
                Text(
                    "Premio ganador: +${activeDuel.rewardDiamonds} 💎 y +${activeDuel.rewardHours}h PRO por miembro",
                    color = Color(0xFFCBD5E1),
                    fontSize = 11.sp
                )
            }
        }

        // 2. Muro / Chat interno del clan
        if (myClan != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0F172A), RoundedCornerShape(18.dp))
                    .border(1.dp, cyan.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("💬 Muro del Clan [${myClan.tag}]", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                    TextButton(
                        onClick = { RankedManager.fetchClanChat() },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        modifier = Modifier.height(26.dp)
                    ) {
                        Text("Actualizar", color = cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = msgInput,
                        onValueChange = { msgInput = it.take(240) },
                        label = { Text("Escribe un mensaje al clan...", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        enabled = !sending && msgInput.trim().length >= 2,
                        onClick = {
                            sending = true
                            RankedManager.sendClanChatMessage(msgInput) { ok, msg ->
                                sending = false
                                if (ok) msgInput = ""
                                onFeedback(ok, msg)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = cyan),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(if (sending) "..." else "Enviar", color = Color(0xFF04111F), fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                    }
                }

                if (chat.messages.isEmpty()) {
                    Text("Aún no hay mensajes en el muro. ¡Saluda a tu equipo!", color = Color(0xFF94A3B8), fontSize = 11.sp)
                } else {
                    chat.messages.take(15).forEach { m ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (m.isPinned) Color(0xFF1F1A0B) else Color(0xFF0B1220))
                                .border(1.dp, if (m.isPinned) amber.copy(alpha = 0.7f) else Color(0xFF1E293B), RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    (if (m.isPinned) "📌 " else "") + m.username + (if (m.role == "leader") " (Líder)" else ""),
                                    color = if (m.isPinned) amber else cyan,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (myClan.isLeader) {
                                        TextButton(
                                            onClick = {
                                                RankedManager.moderateClanMessage(m.id, if (m.isPinned) "unpin" else "pin") { ok, msg ->
                                                    onFeedback(ok, msg)
                                                }
                                            },
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                            modifier = Modifier.height(22.dp)
                                        ) {
                                            Text(if (m.isPinned) "Desfijar" else "Fijar", color = amber, fontSize = 10.sp)
                                        }
                                    }
                                    if (m.canDelete) {
                                        TextButton(
                                            onClick = {
                                                RankedManager.moderateClanMessage(m.id, "delete") { ok, msg ->
                                                    onFeedback(ok, msg)
                                                }
                                            },
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                            modifier = Modifier.height(22.dp)
                                        ) {
                                            Text("Borrar", color = coral, fontSize = 10.sp)
                                        }
                                    }
                                }
                            }
                            Text(m.message, color = Color(0xFFE2E8F0), fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}
