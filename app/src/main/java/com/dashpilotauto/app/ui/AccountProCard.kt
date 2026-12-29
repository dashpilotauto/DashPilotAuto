package com.dashpilotauto.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.billing.AccountProClient
import com.dashpilotauto.app.billing.AuthManager
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.text.DateFormat
import java.util.Date
import java.util.Locale

private fun datePro(ms: Long): String = if (ms <= 0) "Sin registro" else
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(ms))
private fun rowsPro(data: JSONObject, key: String): List<JSONObject> {
    val a = data.optJSONArray(key) ?: return emptyList()
    return (0 until a.length()).mapNotNull { a.optJSONObject(it) }
}

@Composable
fun AccountProCard(cardSurface: Color, primaryAccent: Color, textPrimary: Color, textSecondary: Color) {
    val auth by AuthManager.state.collectAsState()
    if (!auth.isLoggedIn) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var data by remember(auth.sessionToken) { mutableStateOf<JSONObject?>(null) }
    var error by remember(auth.sessionToken) { mutableStateOf("") }
    var loading by remember(auth.sessionToken) { mutableStateOf(false) }
    var refresh by remember(auth.sessionToken) { mutableIntStateOf(0) }
    var section by remember(auth.sessionToken) { mutableStateOf("") }
    var revoke by remember(auth.sessionToken) { mutableStateOf(false) }
    var security by remember(auth.sessionToken) { mutableStateOf(false) }
    var seenAnnouncement by remember(auth.email) {
        mutableStateOf(context.getSharedPreferences("dp_account_notices_v1", android.content.Context.MODE_PRIVATE)
            .getLong("seen:" + auth.email.lowercase(), 0L))
    }
    val latestAnnouncement = data?.let { rowsPro(it, "announcements").maxOfOrNull { row -> row.optLong("id") } } ?: 0L
    val unread = data?.let { rowsPro(it, "announcements").count { row -> row.optLong("id") > seenAnnouncement } } ?: 0
    LaunchedEffect(auth.sessionToken, refresh) {
        val session = auth
        loading = true
        error = ""
        val result = runCatching { AccountProClient.read(session) }
        if (AuthManager.state.value.sessionToken == session.sessionToken) {
            data = result.getOrNull()
            error = result.exceptionOrNull()?.message.orEmpty()
            loading = false
        }
    }
    Surface(color = cardSurface, shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, primaryAccent.copy(alpha = .4f)), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val rwState by com.dashpilotauto.app.bloque2.RewardsPerformanceEngine.state.collectAsState()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text("👤 Mi Cuenta PRO", color = textPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                    Text(auth.email.ifBlank { "Cuenta activa" }, color = textSecondary, fontSize = 11.sp)
                }
                Surface(color = primaryAccent.copy(alpha = 0.18f), shape = RoundedCornerShape(10.dp)) {
                    Text(
                        "⚡ ${rwState.totalXp} XP · 💎 ${rwState.totalDiamonds}",
                        color = primaryAccent,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (error.isNotBlank()) Text(error, color = textSecondary, fontSize = 12.sp)
            val member = data?.optJSONObject("member")
            val expires = member?.optLong("expiresAtMs") ?: 0
            val days = (expires - System.currentTimeMillis()) / 86400000L
            member?.let {
                Text("Plan: " + it.optString("tier", "none").uppercase(), color = textPrimary, fontWeight = FontWeight.SemiBold)
            }
            if (unread > 0) Text("$unread anuncio(s) nuevo(s)", color = primaryAccent)
            if (expires > 0 && days <= 7) {
                Text(if (expires <= System.currentTimeMillis()) "Membresía vencida" else "Tu membresía vence pronto: ${datePro(expires)}",
                    color = primaryAccent, fontWeight = FontWeight.Bold)
            }
            if (data?.optBoolean("maintenance") == true) Text("Servidor en mantenimiento para nuevos inicios de sesión.", color = textSecondary)
            listOf("Membresía y pagos", "Dispositivo y sesión", "Actividad de cuenta", "Notificaciones y novedades", "Estado de soporte", "Respaldo personal").chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { name ->
                        OutlinedButton(onClick = {
                            section = name
                            if (name == "Notificaciones y novedades" && latestAnnouncement > seenAnnouncement) {
                                seenAnnouncement = latestAnnouncement
                                context.getSharedPreferences("dp_account_notices_v1", android.content.Context.MODE_PRIVATE)
                                    .edit().putLong("seen:" + auth.email.lowercase(), seenAnnouncement).apply()
                            }
                        }, enabled = data != null, modifier = Modifier.weight(1f)) {
                            Text(name, fontSize = 12.sp, color = textPrimary)
                        }
                    }
                }
            }
            OutlinedButton(onClick = { security = true }, enabled = dAvailable(data), modifier = Modifier.fillMaxWidth()) {
                Text(if (data?.optBoolean("totpActive") == true) "Segundo factor activo" else "Configurar segundo factor")
            }
            TextButton(onClick = { refresh++ }, enabled = !loading) { Text("Actualizar", color = primaryAccent) }
        }
    }
    val d = data
    if (section.isNotBlank() && d != null) {
        AlertDialog(onDismissRequest = { section = "" }, title = { Text(section) },
            text = {
                Column(Modifier.heightIn(max = 450.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when (section) {
                        "Membresía y pagos" -> {
                            val m = d.optJSONObject("member")
                            Text("Plan: ${m?.optString("tier") ?: "Sin plan"}")
                            Text("Vencimiento: ${datePro(m?.optLong("expiresAtMs") ?: 0)}")
                            if (m?.optBoolean("blocked") == true) Text("Cuenta suspendida")
                            rowsPro(d,"payments").forEach {
                                Text("${it.optString("tier")} · \$${String.format(Locale.US, "%.2f", it.optLong("amount_cents") / 100.0)} · ${datePro(it.optLong("created_at_ms"))}")
                            }
                            if (rowsPro(d,"payments").isEmpty()) Text("Sin pagos registrados.")
                            Text("Cambios de membresía", fontWeight = FontWeight.Bold)
                            rowsPro(d,"activity").filter { it.optString("event").startsWith("Membresía") }.forEach {
                                Text("${it.optString("event")} · ${datePro(it.optLong("created_at_ms"))}")
                            }
                        }
                        "Dispositivo y sesión" -> {
                            val dev = d.optJSONObject("device")
                            Text("Dispositivo vinculado (ID parcial): ${dev?.optString("id").orEmpty()}")
                            Text("Modelo: ${dev?.optString("model").orEmpty()}")
                            Text("Versión: ${dev?.optString("version").orEmpty()}")
                            Text("Última actividad: ${datePro(dev?.optLong("lastSeenMs") ?: 0)}")
                            Text("El sistema admite una sesión vinculada. Para cambiar de teléfono, inicia sesión en el nuevo.")
                            Text("Historial de dispositivos", fontWeight = FontWeight.Bold)
                            rowsPro(d, "devices").forEach {
                                Text("ID parcial: ${it.optString("suffix")} · ${datePro(it.optLong("last_seen_ms"))}")
                            }
                            if (rowsPro(d, "devices").isEmpty()) Text("Sin dispositivos históricos registrados.")
                            OutlinedButton(onClick = { revoke = true; section = "" }) { Text("Cerrar sesión vinculada") }
                        }
                        "Actividad de cuenta" -> {
                            rowsPro(d,"activity").forEach { Text("${it.optString("event")} · ${datePro(it.optLong("created_at_ms"))}") }
                            if (rowsPro(d,"activity").isEmpty()) Text("Aún no hay actividad registrada.")
                        }
                        "Notificaciones y novedades" -> {
                            if (d.optInt("minimumVersionCode") > com.dashpilotauto.app.BuildConfig.VERSION_CODE) Text("Actualización requerida para próximos inicios de sesión.")
                            Text(d.optString("releaseNotes").ifBlank { "Sin novedades publicadas." })
                            rowsPro(d,"announcements").forEach {
                                Text(it.optString("title"), fontWeight = FontWeight.Bold)
                                Text(it.optString("message"))
                            }
                        }
                        "Estado de soporte" -> {
                            rowsPro(d,"tickets").forEach { Text("#${it.optInt("id")} · ${it.optString("subject")} · ${it.optString("status")} · ${datePro(it.optLong("updated_at_ms"))}") }
                            if (rowsPro(d,"tickets").isEmpty()) Text("No tienes solicitudes abiertas o registradas.")
                            Text("Consulta las respuestas y crea solicitudes en Centro de Soporte.")
                        }
                        "Respaldo personal" -> {
                            Text("Último respaldo: ${datePro(d.optLong("backupAtMs"))}")
                            Text("Usa la tarjeta Respaldo en la Nube para guardar o restaurar tu configuración.")
                        }
                    }
                }
            }, confirmButton = { TextButton(onClick = { section = "" }) { Text("Cerrar") } })
    }
    if (security) AccountTotpDialog(data?.optBoolean("totpActive") == true, onDismiss = { security = false; refresh++ })
    if (revoke) AlertDialog(onDismissRequest = { revoke = false }, title = { Text("Cerrar sesión") },
        text = { Text("Se cerrará tu sesión vinculada y el modo operativo se detendrá. ¿Continuar?") },
        confirmButton = { TextButton(onClick = {
            revoke = false
            val session = auth
            scope.launch {
                val result = runCatching { AccountProClient.revoke(session) }
                if (AuthManager.state.value.sessionToken == session.sessionToken) {
                    if (result.isSuccess) AuthManager.logout(context) else error = result.exceptionOrNull()?.message.orEmpty()
                }
            }
        }) { Text("Cerrar sesión") } }, dismissButton = { TextButton(onClick = { revoke = false }) { Text("Cancelar") } })
}


private fun dAvailable(data: JSONObject?): Boolean = data?.optBoolean("totpAvailable") == true

@Composable
private fun AccountTotpDialog(active: Boolean, onDismiss: () -> Unit) {
    val auth by AuthManager.state.collectAsState()
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    var recovery by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    fun submit(action: String) {
        val session = auth
        pending = true
        scope.launch {
            val result = runCatching { AccountProClient.totp(session, action, password, code) }
            if (AuthManager.state.value.sessionToken == session.sessionToken) {
                result.onSuccess {
                    secret = it.optString("secret", secret)
                    recovery = it.optString("recoveryCode")
                    if (action != "start") { done = true; password = ""; code = ""; secret = "" }
                    status = if (action == "disable") "Segundo factor desactivado." else ""
                }.onFailure { status = it.message.orEmpty() }
            }
            pending = false
        }
    }
    AlertDialog(onDismissRequest = { if (!pending && recovery.isBlank()) onDismiss() },
        title = { Text("Seguridad · Segundo factor") },
        text = {
            Column(Modifier.heightIn(max=450.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (recovery.isNotBlank()) {
                    Text("Guarda este código de recuperación fuera del teléfono. Se muestra una sola vez. Al usarlo con tu contraseña, se desactiva el segundo factor.")
                    androidx.compose.foundation.text.selection.SelectionContainer { Text(recovery, fontWeight = FontWeight.Bold) }
                } else if (!done) {
                    Text(if (active) "Introduce tu contraseña y el código actual (o recuperación) para desactivar." else "Usa una aplicación autenticadora. No compartas la clave ni el código.")
                    OutlinedTextField(password, { password = it }, label = { Text("Contraseña") },
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(), singleLine = true)
                    if (secret.isNotBlank()) {
                        Text("Añade manualmente DashPilotAuto a tu autenticador: TOTP, 6 dígitos, 30 segundos.")
                        androidx.compose.foundation.text.selection.SelectionContainer { Text(secret, fontWeight = FontWeight.Bold) }
                    }
                    if (active || secret.isNotBlank()) OutlinedTextField(code, { code = it.take(40) }, label = { Text("Código") },
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(), singleLine = true)
                }
                if (status.isNotBlank()) Text(status)
                if (pending) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(onClick = {
            if (done) onDismiss() else submit(if (active) "disable" else if (secret.isBlank()) "start" else "confirm")
        }, enabled = !pending && (done || (password.isNotBlank() && (!active && secret.isBlank() || code.isNotBlank())))) {
            Text(if (done) "Guardé el código / cerrar" else if (active) "Desactivar" else if (secret.isBlank()) "Generar clave" else "Confirmar activación")
        } },
        dismissButton = { if (recovery.isBlank() && !done) TextButton(onClick = onDismiss, enabled = !pending) { Text("Cancelar") } })
}
