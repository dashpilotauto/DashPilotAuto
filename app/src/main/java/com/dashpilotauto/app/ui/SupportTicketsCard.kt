package com.dashpilotauto.app.ui

import android.content.Context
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

private data class SupportTicketItem(
    val id: Int,
    val subject: String,
    val message: String,
    val status: String,
    val adminReply: String,
    val createdAtMs: Long
)

@Composable
fun SupportTicketsCard(
    cardSurface: Color,
    primaryAccent: Color,
    textPrimary: Color,
    textSecondary: Color
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val auth by AuthManager.state.collectAsState()
    var subject by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var tickets by remember(auth.sessionToken) { mutableStateOf<List<SupportTicketItem>>(emptyList()) }

    fun refreshTickets() {
        if (auth.email.isBlank()) return
        scope.launch {
            tickets = fetchMyTickets(auth.email, auth.sessionToken)
        }
    }

    LaunchedEffect(auth.email, auth.sessionToken) {
        if (auth.email.isNotBlank()) {
            tickets = fetchMyTickets(auth.email, auth.sessionToken)
        }
    }

    Surface(
        color = cardSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, primaryAccent.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Centro de Soporte y Tickets", color = textPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                TextButton(onClick = { refreshTickets() }) {
                    Text("↻ Actualizar", color = primaryAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            OutlinedTextField(
                value = subject,
                onValueChange = { subject = it },
                label = { Text("Asunto (ej. Pago, Burbuja, Filtro)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = message,
                onValueChange = { message = it },
                label = { Text("Describe tu duda o problema...") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                enabled = !busy && auth.email.isNotBlank() && subject.isNotBlank() && message.isNotBlank(),
                onClick = {
                    busy = true
                    scope.launch {
                        val appVer = runCatching {
                            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
                        }.getOrDefault("")
                        val res = sendSupportTicket(
                            username = auth.username,
                            email = auth.email,
                            deviceId = auth.deviceId,
                            appVersion = appVer,
                            subject = subject.trim(),
                            message = message.trim()
                        )
                        busy = false
                        Toast.makeText(context, res.second, Toast.LENGTH_SHORT).show()
                        if (res.first) {
                            subject = ""
                            message = ""
                            tickets = fetchMyTickets(auth.email, auth.sessionToken)
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (busy) "Enviando..." else "Enviar Ticket a Soporte", color = Color.White, fontWeight = FontWeight.Bold)
            }

            if (tickets.isNotEmpty()) {
                HorizontalDivider(color = textSecondary.copy(alpha = 0.2f))
                Text("Mis Tickets (${tickets.size})", color = textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                tickets.take(8).forEach { tk ->
                    val (stLabel, stColor) = when (tk.status.lowercase()) {
                        "answered" -> "RESPONDIDO" to Color(0xFF22C55E)
                        "closed" -> "CERRADO" to Color(0xFF94A3B8)
                        else -> "ABIERTO" to Color(0xFFF59E0B)
                    }
                    val dt = remember(tk.createdAtMs) {
                        SimpleDateFormat("dd/MM HH:mm", Locale.US).format(Date(tk.createdAtMs))
                    }
                    Surface(
                        color = Color(0xFF0B1222),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, stColor.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("#${tk.id} ${tk.subject}", color = textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text(stLabel, color = stColor, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
                            }
                            Text(tk.message, color = textSecondary, fontSize = 12.sp)
                            Text(dt, color = textSecondary.copy(alpha = 0.7f), fontSize = 10.sp)
                            if (tk.adminReply.isNotBlank()) {
                                Surface(
                                    color = Color(0xFF14532D).copy(alpha = 0.35f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        "Respuesta Soporte: ${tk.adminReply}",
                                        color = Color(0xFF86EFAC),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(8.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private suspend fun sendSupportTicket(
    username: String,
    email: String,
    deviceId: String,
    appVersion: String,
    subject: String,
    message: String
): Pair<Boolean, String> = withContext(Dispatchers.IO) {
    runCatching {
        val auth = AuthManager.state.value
        if (!auth.isLoggedIn || !auth.email.equals(email, true) || auth.sessionToken.isBlank()) return@withContext false to "Inicia sesión."
        val body = JSONObject()
            .put("username", username)
            .put("email", email)
            .put("deviceId", deviceId)
            .put("appVersion", appVersion)
            .put("subject", subject)
            .put("message", message)
            .toString()
        val conn = (URL("${LicenseManager.BACKEND_BASE_URL}/support/ticket").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 8000
            readTimeout = 10000
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer ${auth.sessionToken}")
        }
        conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        conn.disconnect()
        if (code in 200..299) true to "Ticket enviado. Te responderemos pronto."
        else false to "Error del servidor ($code)."
    }.getOrElse { false to "Error de red: ${it.message}" }
}

private suspend fun fetchMyTickets(email: String, token: String): List<SupportTicketItem> = withContext(Dispatchers.IO) {
    runCatching {
        val q = URLEncoder.encode(email.trim().lowercase(), "UTF-8")
        val conn = (URL("${LicenseManager.BACKEND_BASE_URL}/support/my-tickets?email=$q").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("Authorization", "Bearer $token")
            connectTimeout = 8000
            readTimeout = 10000
        }
        val code = conn.responseCode
        val raw = if (code in 200..299) conn.inputStream.bufferedReader().use { it.readText() } else ""
        conn.disconnect()
        if (code !in 200..299 || raw.isBlank()) return@withContext emptyList()
        val arr = JSONObject(raw).optJSONArray("tickets") ?: return@withContext emptyList()
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    SupportTicketItem(
                        id = o.optInt("id"),
                        subject = o.optString("subject"),
                        message = o.optString("message"),
                        status = o.optString("status", "open"),
                        adminReply = o.optString("admin_reply", ""),
                        createdAtMs = o.optLong("created_at_ms", 0L)
                    )
                )
            }
        }
    }.getOrDefault(emptyList())
}
