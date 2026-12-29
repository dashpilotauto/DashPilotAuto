package com.dashpilotauto.app.billing

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.MilitaryTech
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

@Composable
fun ClansBlitzSection(
    onFeedback: (Boolean, String) -> Unit
) {
    val context = LocalContext.current
    val auth by AuthManager.state.collectAsState()
    val ui by RankedManager.clansBlitz.collectAsState()

    var joinCode by remember { mutableStateOf("") }
    var showCreateForm by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var newTag by remember { mutableStateOf("") }
    var newDesc by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }

    val cyan = Color(0xFF38BDF8)
    val accent = Color(0xFF22C55E)
    val amber = Color(0xFFF59E0B)
    val coral = Color(0xFFF87171)

    LaunchedEffect(auth.isLoggedIn) {
        RankedManager.fetchClansAndBlitz()
    }

    val nowMs = System.currentTimeMillis()
    val cooldownActive = ui.cooldownUntilMs > nowMs
    val cooldownLabel = if (cooldownActive) {
        val remMin = ((ui.cooldownUntilMs - nowMs).coerceAtLeast(60_000L) / 60_000L)
        "${remMin / 60}h ${remMin % 60}m"
    } else ""

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (ui.isLoading && ui.topClans.isEmpty() && ui.challenges.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = cyan, modifier = Modifier.size(28.dp))
            }
        }

        if (!ui.error.isNullOrBlank()) {
            Text(ui.error.orEmpty(), color = coral, fontSize = 11.sp)
        }

        // 1. Retos Weekend Blitz
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(listOf(Color(0xFF1E1B4B), Color(0xFF0F172A))),
                    RoundedCornerShape(18.dp)
                )
                .border(1.5.dp, amber.copy(alpha = 0.65f), RoundedCornerShape(18.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Flag, contentDescription = null, tint = amber, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Weekend Blitz", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                }
                TextButton(
                    onClick = { RankedManager.fetchClansAndBlitz() },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    modifier = Modifier.height(26.dp)
                ) {
                    Text("Actualizar", color = cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            if (ui.challenges.isEmpty()) {
                Text(
                    "No hay retos Weekend Blitz activos por ahora. ¡Mantente atento!",
                    color = Color(0xFFCBD5E1),
                    fontSize = 12.sp
                )
            } else {
                ui.challenges.forEach { ch ->
                    val metricLabel = when (ch.metric) {
                        "earnings" -> "USD"
                        "xp" -> "XP"
                        else -> "ord"
                    }
                    val targetTxt = if (ch.metric == "earnings") {
                        String.format(Locale.US, "$%.0f", ch.targetValue)
                    } else "${ch.targetValue.toInt()} $metricLabel"
                    val progTxt = if (ch.metric == "earnings") {
                        String.format(Locale.US, "$%.2f", ch.progress)
                    } else "${ch.progress.toInt()} $metricLabel"
                    val remTxt = when {
                        nowMs < ch.startsAtMs -> "Inicia en ${((ch.startsAtMs - nowMs) / 3_600_000L).coerceAtLeast(1L)}h"
                        nowMs <= ch.endsAtMs -> "Quedan ${((ch.endsAtMs - nowMs) / 3_600_000L).coerceAtLeast(1L)}h"
                        else -> "Reclamo abierto"
                    }
                    val rewards = buildList {
                        if (ch.rewardXp > 0) add("+${ch.rewardXp} XP")
                        if (ch.rewardDiamonds > 0) add("💎 ${ch.rewardDiamonds}")
                        if (ch.rewardHours > 0) add("+${ch.rewardHours}h PRO")
                    }.joinToString(" • ")

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF0B1220))
                            .border(
                                1.dp,
                                when {
                                    ch.claimed -> accent.copy(alpha = 0.6f)
                                    ch.canClaim -> amber
                                    else -> Color(0xFF1E293B)
                                },
                                RoundedCornerShape(14.dp)
                            )
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                ch.title,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 6.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (ch.scope == "clan") Color(0xFF0C4A6E) else Color(0xFF312E81))
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    if (ch.scope == "clan") "CLAN" else "INDIV",
                                    color = Color.White,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }

                        if (ch.description.isNotBlank()) {
                            Text(ch.description, color = Color(0xFF94A3B8), fontSize = 11.sp)
                        }

                        // Barra de progreso
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xFF1E293B))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(ch.progressPct.coerceIn(0f, 1f))
                                    .background(if (ch.completed || ch.claimed) accent else amber)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("$progTxt / $targetTxt", color = Color(0xFFE2E8F0), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            Text(remTxt, color = Color(0xFFFDE68A), fontSize = 10.sp)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                rewards.ifBlank { "Premio especial" },
                                color = accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            when {
                                ch.claimed -> Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Reclamado", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                ch.requiresClan -> Text("Únete a un clan", color = cyan, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                ch.canClaim -> Button(
                                    enabled = !busy,
                                    onClick = {
                                        busy = true
                                        RankedManager.claimBlitzReward(context, ch.id) { ok, msg ->
                                            busy = false
                                            onFeedback(ok, msg)
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = amber),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    modifier = Modifier.height(30.dp)
                                ) {
                                    Text("Reclamar", color = Color(0xFF111827), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                                }
                                else -> Text(
                                    if (auth.isLoggedIn) "${(ch.progressPct * 100).toInt()}%" else "Inicia sesión",
                                    color = Color(0xFF94A3B8),
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Mi Clan o Crear / Unirse
        val myClan = ui.myClan
        if (myClan != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0F172A), RoundedCornerShape(18.dp))
                    .border(1.5.dp, cyan.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "[${myClan.tag}] ${myClan.name}",
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp
                        )
                        Text(
                            "${myClan.members.size}/${myClan.maxMembers} miembros • ${String.format(Locale.US, "$%.2f", myClan.totalEarnings)} • ${myClan.totalOrders} ord",
                            color = Color(0xFFCBD5E1),
                            fontSize = 11.sp
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("Código de clan", myClan.inviteCode))
                            Toast.makeText(context, "Código copiado: ${myClan.inviteCode}", Toast.LENGTH_SHORT).show()
                        },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, cyan),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text(myClan.inviteCode, color = cyan, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }

                if (myClan.description.isNotBlank()) {
                    Text(myClan.description, color = Color(0xFF94A3B8), fontSize = 11.sp)
                }

                myClan.members.forEach { m ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF0B1220))
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Text(
                                m.username,
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (m.role == "leader") {
                                Spacer(Modifier.width(6.dp))
                                Text("Líder", color = amber, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                        Text(
                            "${String.format(Locale.US, "$%.0f", m.totalEarnings)} • ${m.acceptedOrders} ord",
                            color = accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (confirmLeave) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Al salir tendrás enfriamiento de 24h.",
                            color = amber,
                            fontSize = 11.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextButton(onClick = { confirmLeave = false }) {
                                Text("Cancelar", color = Color(0xFF94A3B8), fontSize = 11.sp)
                            }
                            Button(
                                enabled = !busy,
                                onClick = {
                                    busy = true
                                    RankedManager.leaveClan { ok, msg ->
                                        busy = false
                                        confirmLeave = false
                                        onFeedback(ok, msg)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.height(30.dp)
                            ) {
                                Text("Salir", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else {
                    TextButton(
                        onClick = { confirmLeave = true },
                        modifier = Modifier.align(Alignment.End).height(28.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) {
                        Text("Salir del clan", color = coral, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0F172A), RoundedCornerShape(18.dp))
                    .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Únete o Crea tu Clan (Máx. 15)", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                if (!auth.isLoggedIn) {
                    Text("Inicia sesión en tu cuenta para crear o unirte a un clan.", color = Color(0xFF94A3B8), fontSize = 11.sp)
                } else if (cooldownActive) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF451A03))
                            .border(1.dp, amber, RoundedCornerShape(10.dp))
                            .padding(10.dp)
                    ) {
                        Text(
                            "Enfriamiento de cambio activo: podrás crear o unirte a un clan en $cooldownLabel.",
                            color = Color(0xFFFDE68A),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = joinCode,
                        onValueChange = { joinCode = it.uppercase().filter { ch -> ch.isLetterOrDigit() }.take(8) },
                        label = { Text("Código de invitación", fontSize = 11.sp) },
                        singleLine = true,
                        enabled = auth.isLoggedIn && !cooldownActive,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        enabled = auth.isLoggedIn && !cooldownActive && !busy && joinCode.length >= 4,
                        onClick = {
                            busy = true
                            RankedManager.joinClan(joinCode, isInviteCode = true) { ok, msg ->
                                busy = false
                                if (ok) joinCode = ""
                                onFeedback(ok, msg)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = cyan),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Unirme", color = Color(0xFF04111F), fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                    }
                }

                TextButton(
                    onClick = { showCreateForm = !showCreateForm },
                    enabled = auth.isLoggedIn && !cooldownActive,
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text(
                        if (showCreateForm) "Ocultar formulario" else "+ Crear clan nuevo",
                        color = accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (showCreateForm && auth.isLoggedIn && !cooldownActive) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = newName,
                            onValueChange = { newName = it.take(32) },
                            label = { Text("Nombre del clan", fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1.6f)
                        )
                        OutlinedTextField(
                            value = newTag,
                            onValueChange = { newTag = it.uppercase().filter { ch -> ch.isLetterOrDigit() }.take(5) },
                            label = { Text("TAG", fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = newDesc,
                        onValueChange = { newDesc = it.take(120) },
                        label = { Text("Descripción corta (opcional)", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        enabled = !busy && newName.trim().length >= 3 && newTag.length >= 3,
                        onClick = {
                            busy = true
                            RankedManager.createClan(newName, newTag, newDesc) { ok, msg ->
                                busy = false
                                if (ok) {
                                    newName = ""; newTag = ""; newDesc = ""; showCreateForm = false
                                }
                                onFeedback(ok, msg)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (busy) "Creando..." else "Crear Clan", color = Color(0xFF04111F), fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }

        ClanChatDuel218Section(
            myClan = myClan,
            activeDuel = ui.activeDuel,
            onFeedback = onFeedback
        )

        // 3. Top Clanes Global
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0F172A), RoundedCornerShape(18.dp))
                .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(18.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.MilitaryTech, contentDescription = null, tint = amber, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Top Clanes Global", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
            }
            if (ui.topClans.isEmpty()) {
                Text("Aún no hay clanes creados. ¡Crea el primero!", color = Color(0xFF94A3B8), fontSize = 12.sp)
            } else {
                ui.topClans.take(15).forEach { c ->
                    val isFull = c.memberCount >= c.maxMembers
                    val canQuickJoin = auth.isLoggedIn && myClan == null && !cooldownActive && !isFull && !busy
                    val posColor = when (c.position) {
                        1 -> Color(0xFFFACC15)
                        2 -> Color(0xFFE2E8F0)
                        3 -> Color(0xFFF59E0B)
                        else -> Color(0xFF94A3B8)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (c.isMine) Color(0xFF0B2938) else Color(0xFF0B1220))
                            .border(1.dp, if (c.isMine) cyan else Color(0xFF1E293B), RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier.size(26.dp).clip(CircleShape).background(posColor.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("${c.position}", color = posColor, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
                            }
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "[${c.tag}] ${c.name}",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "${c.memberCount}/${c.maxMembers} miemb. • ${c.totalOrders} ord • ${c.totalXp} XP",
                                    color = Color(0xFF94A3B8),
                                    fontSize = 10.sp
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                String.format(Locale.US, "$%.0f", c.totalEarnings),
                                color = accent,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 12.sp
                            )
                            if (canQuickJoin) {
                                TextButton(
                                    onClick = {
                                        busy = true
                                        RankedManager.joinClan(c.id.toString(), isInviteCode = false) { ok, msg ->
                                            busy = false
                                            onFeedback(ok, msg)
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                    modifier = Modifier.height(22.dp)
                                ) {
                                    Text("Unirme", color = cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            } else if (c.isMine) {
                                Text("Tu clan", color = cyan, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            } else if (isFull) {
                                Text("Lleno", color = coral, fontSize = 9.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}
