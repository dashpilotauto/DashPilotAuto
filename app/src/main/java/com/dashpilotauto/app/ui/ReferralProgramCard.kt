package com.dashpilotauto.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.billing.AuthManager
import com.dashpilotauto.app.billing.LicenseManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class InvitedDriver(
    val username: String,
    val createdAtMs: Long
)

@Composable
fun ReferralProgramCard(
    cardSurface: Color,
    primaryAccent: Color,
    textPrimary: Color,
    textSecondary: Color
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val auth by AuthManager.state.collectAsState()
    val code = auth.referralCode.ifBlank { "SIN-CODIGO" }
    var invitedList by remember { mutableStateOf<List<InvitedDriver>>(emptyList()) }

    LaunchedEffect(auth.referralCode) {
        if (auth.referralCode.isNotBlank()) {
            invitedList = fetchMyReferrals(auth.referralCode, auth.sessionToken)
        }
    }

    val count = maxOf(auth.referralCount, invitedList.size)
    val prog5 = (count / 5f).coerceIn(0f, 1f)
    val prog10 = (count / 10f).coerceIn(0f, 1f)

    Surface(
        color = cardSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, Color(0xFF22C55E).copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Programa de Referidos v2", color = textPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text("$count invitados", color = Color(0xFF22C55E), fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
            }

            Surface(
                color = Color(0xFF0B1222),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, primaryAccent.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Tu código de invitación", color = textSecondary, fontSize = 11.sp)
                        Text(code, color = primaryAccent, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("ReferralCode", code))
                                Toast.makeText(context, "Código copiado: $code", Toast.LENGTH_SHORT).show()
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) { Text("Copiar", fontSize = 12.sp) }

                        Button(
                            onClick = {
                                val shareText = "Usa mi código $code al registrarte en DashPilotAuto y recibe horas PRO gratis + filtros inteligentes para tus entregas."
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                }
                                context.startActivity(Intent.createChooser(intent, "Compartir código de referido"))
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22C55E)),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) { Text("Compartir", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Meta 1: 5 invitados (+1 Semana PRO)", color = textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text("${count.coerceAtMost(5)}/5", color = Color(0xFF38BDF8), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                LinearProgressIndicator(
                    progress = { prog5 },
                    modifier = Modifier.fillMaxWidth().height(7.dp),
                    color = Color(0xFF38BDF8),
                    trackColor = textSecondary.copy(alpha = 0.2f)
                )

                Spacer(Modifier.height(2.dp))

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Meta 2: 10 invitados (+1 Mes PRO)", color = textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text("${count.coerceAtMost(10)}/10", color = Color(0xFFF59E0B), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                LinearProgressIndicator(
                    progress = { prog10 },
                    modifier = Modifier.fillMaxWidth().height(7.dp),
                    color = Color(0xFFF59E0B),
                    trackColor = textSecondary.copy(alpha = 0.2f)
                )
            }

            if (invitedList.isNotEmpty()) {
                HorizontalDivider(color = textSecondary.copy(alpha = 0.18f))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Conductores invitados (${invitedList.size})", color = textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = {
                        scope.launch { invitedList = fetchMyReferrals(auth.referralCode, auth.sessionToken) }
                    }) { Text("↻", color = primaryAccent, fontWeight = FontWeight.Bold) }
                }
                invitedList.take(6).forEach { inv ->
                    val dt = remember(inv.createdAtMs) {
                        if (inv.createdAtMs > 0L) SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date(inv.createdAtMs)) else "-"
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("• ${inv.username}", color = Color(0xFF86EFAC), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        Text(dt, color = textSecondary, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

private suspend fun fetchMyReferrals(code: String, token: String): List<InvitedDriver> = withContext(Dispatchers.IO) {
    runCatching {
        val q = URLEncoder.encode(code.trim().uppercase(), "UTF-8")
        val conn = (URL("${LicenseManager.BACKEND_BASE_URL}/my-referrals?code=$q").openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            setRequestProperty("Authorization", "Bearer $token")
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 10000
        }
        val respCode = conn.responseCode
        val raw = if (respCode in 200..299) conn.inputStream.bufferedReader().use { it.readText() } else ""
        conn.disconnect()
        if (respCode !in 200..299 || raw.isBlank()) return@withContext emptyList()
        val arr = JSONObject(raw).optJSONArray("referrals") ?: return@withContext emptyList()
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(InvitedDriver(o.optString("username", "Driver"), o.optLong("createdAtMs", 0L)))
            }
        }
    }.getOrDefault(emptyList())
}
