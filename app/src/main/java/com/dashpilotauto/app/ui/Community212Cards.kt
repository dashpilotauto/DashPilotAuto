package com.dashpilotauto.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import android.content.Context
import com.dashpilotauto.app.engine.Training212
import androidx.compose.ui.unit.dp
import com.dashpilotauto.app.billing.AuthManager
import com.dashpilotauto.app.billing.AuthUiState
import com.dashpilotauto.app.billing.Community212Client
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

private fun JSONArray?.strings212(): List<String> = if (this == null) emptyList() else (0 until length()).map { optString(it) }.filter { it.isNotBlank() }
private fun JSONArray?.objects212(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

@Composable
private fun Picker212(label: String, selected: String, options: List<String>, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, enabled = options.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
            Text(label + ": " + selected)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { option -> DropdownMenuItem(text = { Text(option) }, onClick = { onSelect(option); open = false }) }
        }
    }
}

@Composable
fun Community212Card(surface: Color, textColor: Color, clan: Boolean = false) {
    val auth by AuthManager.state.collectAsState()
    if (!auth.isLoggedIn) return
    key(auth.email, auth.sessionToken, clan) { CommunityContent212(auth, surface, textColor, clan) }
}

@Composable
private fun CommunityContent212(auth: AuthUiState, surface: Color, textColor: Color, clan: Boolean) {
    val scope = rememberCoroutineScope()
    var expanded by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf("") }
    var data by remember { mutableStateOf<JSONObject?>(null) }
    var platform by remember { mutableStateOf("DoorDash") }
    var area by remember { mutableStateOf("") }
    var confirmReport by remember { mutableStateOf(false) }
    var reportNoticeAt by remember { mutableStateOf<Long?>(null) }
    var moderationReason by remember { mutableStateOf("inappropriate") }
    val endpoint = if (clan) "/community/clan-notice" else "/community/overview"
    fun refresh(path: String = endpoint, body: JSONObject? = null) {
        if (busy) return
        busy = true
        error = ""
        notice = ""
        scope.launch {
            try {
                if (body != null) {
                    val response = Community212Client.call(auth, path, body)
                    notice = if (path == "/user/moderation-215") {
                        if (response.optBoolean("duplicate")) "Este aviso ya tiene un reporte tuyo." else "Reporte enviado para revisión, sin sanción automática."
                    } else if (response.optBoolean("duplicate")) "Ya reportaste esta plataforma en esta hora." else "Cambio guardado."
                }
                data = Community212Client.call(auth, endpoint)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = e.message ?: "No se pudo conectar." }
            finally { busy = false }
        }
    }
    Card(colors = CardDefaults.cardColors(containerColor = surface, contentColor = textColor)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (clan) "Tablón privado del clan" else "Comunidad PRO", style = MaterialTheme.typography.titleMedium)
            Text(if (clan) "Avisos predefinidos visibles únicamente para los miembros actuales. Caducan después de siete días." else "Elige las próximas funciones y consulta incidencias de plataformas.")
            OutlinedButton(onClick = { expanded = !expanded; if (expanded) refresh() }, modifier = Modifier.fillMaxWidth()) {
                Text(if (expanded) "Cerrar" else "Abrir")
            }
            if (expanded) {
                OutlinedButton(onClick = { refresh() }, enabled = !busy) { Text("Actualizar") }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (error.isNotBlank()) Text(error)
                if (notice.isNotBlank()) Text(notice)
                data?.let { d ->
                    if (clan) {
                        if (!d.optBoolean("member")) Text("Debes pertenecer a un clan.")
                        else {
                            Text(d.optString("notice").ifBlank { "Sin aviso activo." })
                            if (d.optLong("updatedAtMs") > 0L && d.optString("notice").isNotBlank()) {
                                OutlinedButton(enabled = !busy, onClick = { reportNoticeAt = d.optLong("updatedAtMs") }) { Text("Reportar aviso") }
                            }

                            if (d.optBoolean("canEdit")) {
                                val templates = d.optJSONObject("templates") ?: JSONObject()
                                val keys = templates.keys().asSequence().toList().sorted()
                                keys.forEach { id ->
                                    OutlinedButton(enabled = !busy, onClick = { refresh(endpoint, JSONObject().put("notice", id)) }, modifier = Modifier.fillMaxWidth()) { Text(templates.optString(id)) }
                                }
                                TextButton(enabled = !busy, onClick = { refresh(endpoint, JSONObject().put("notice", "")) }) { Text("Quitar aviso") }
                            }
                        }
                    } else {
                        Text("Próximas funciones", style = MaterialTheme.typography.titleMedium)
                        d.optJSONArray("ideas").objects212().forEach { item ->
                            val id = item.optString("id")
                            val voted = item.optBoolean("mine")
                            Text(item.optString("title") + " · " + item.optString("state") + " · " + item.optInt("votes") + " votos")
                            OutlinedButton(enabled = !busy, onClick = {
                                refresh("/community/vote", JSONObject().put("idea", id).put("enabled", !voted))
                            }) { Text(if (voted) "Retirar voto" else "Votar") }
                        }
                        HorizontalDivider()
                        Text("Incidencias reportadas", style = MaterialTheme.typography.titleMedium)
                        Text("Reportes no confirmados oficialmente. Solo se muestran grupos de tres cuentas o más, en hasta dos horas.")
                        val incidents = d.optJSONArray("incidents").objects212()
                        if (incidents.isEmpty()) Text("Sin grupos visibles; no implica que todos los servicios funcionen.")
                        incidents.forEach { i -> Text(i.optString("platform") + " · " + i.optString("area") + " · " + i.optInt("reports") + " reportes") }
                        Picker212("Plataforma", platform, d.optJSONArray("platforms").strings212()) { platform = it }
                        Picker212("Región general", area.ifBlank { "Seleccionar" }, d.optJSONArray("areas").strings212()) { area = it }
                        val reported = platform in d.optJSONArray("reported").strings212()
                        Button(enabled = !busy && area.isNotBlank() && !reported, onClick = { confirmReport = true }) {
                            Text(if (reported) "Ya reportaste esta hora" else "Reportar incidencia")
                        }
                        HorizontalDivider()
                        Text("Estado comunicado por administración", style = MaterialTheme.typography.titleMedium)
                        Text("No es un monitor automático ni una garantía de disponibilidad.")
                        val services = d.optJSONArray("services").objects212()
                        if (services.isEmpty()) Text("Sin comunicados publicados.")
                        services.forEach { s ->
                            val date = java.text.DateFormat.getDateTimeInstance().format(java.util.Date(s.optLong("updated_at_ms")))
                            Text(s.optString("service") + " · " + s.optString("state") + " · " + date)
                        }
                    }
                }
            }
        }
    }
    reportNoticeAt?.let { observed ->
        AlertDialog(onDismissRequest = { reportNoticeAt = null },
            title = { Text("Reportar aviso del clan") },
            text = {
                Column {
                    Text("El equipo revisará el aviso. No se aplicará ninguna sanción automática.")
                    listOf("inappropriate" to "Inapropiado", "spam" to "Spam", "other" to "Otro").forEach { (code, name) ->
                        Row {
                            RadioButton(selected = moderationReason == code, onClick = { moderationReason = code })
                            Text(name, modifier = Modifier.padding(top = 12.dp))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = {
                reportNoticeAt = null
                refresh("/user/moderation-215", JSONObject().put("noticeAtMs", observed).put("reason", moderationReason).put("confirm", true))
            }) { Text("Enviar reporte") } },
            dismissButton = { TextButton(onClick = { reportNoticeAt = null }) { Text("Cancelar") } })
    }
    if (confirmReport) AlertDialog(onDismissRequest = { confirmReport = false },
        title = { Text("¿Reportar una incidencia?") },
        text = { Text("Confirma que observaste un problema real en " + platform + " · " + area + ". No se enviará GPS ni datos de pedidos.") },
        confirmButton = { TextButton(onClick = {
            confirmReport = false
            refresh("/community/report", JSONObject().put("platform", platform).put("area", area))
        }) { Text("Confirmar") } },
        dismissButton = { TextButton(onClick = { confirmReport = false }) { Text("Cancelar") } })
}

@Composable
fun Training212Card(surface: Color, textColor: Color) {
    val auth by AuthManager.state.collectAsState()
    if (!auth.isLoggedIn || auth.email.isBlank()) return
    key(auth.email) { TrainingContent212(auth, surface, textColor) }
}
@Composable
private fun TrainingContent212(auth: AuthUiState, surface: Color, textColor: Color) {
    val context = LocalContext.current
    val accountKey = remember(auth.email) { java.security.MessageDigest.getInstance("SHA-256")
        .digest(auth.email.trim().lowercase(java.util.Locale.ROOT).toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it.toInt() and 255) } }
    val prefs = remember(context) { context.getSharedPreferences("dp_training_212", Context.MODE_PRIVATE) }
    var badge by remember(accountKey) { mutableStateOf(prefs.getBoolean(accountKey, false)) }
    var step by remember { mutableIntStateOf(-1) }
    var response by remember { mutableStateOf<Boolean?>(null) }
    var answers by remember { mutableStateOf<List<Boolean>>(emptyList()) }
    val offers = Training212.offers
    Card(colors = CardDefaults.cardColors(containerColor = surface, contentColor = textColor)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Entrenamiento guiado", style = MaterialTheme.typography.titleMedium)
            Text("Tres ofertas ficticias. No ejecuta clics, no cambia filtros y no suma XP o ganancias.")
            if (badge) Text("Insignia local: lector de rentabilidad · práctica aprobada")
            if (step < 0 || step >= offers.size) {
                if (step >= offers.size) Text(if (Training212.earnedBadge(answers)) "Tutorial aprobado." else "Tutorial completado. Repite para obtener la insignia.")
                Button(onClick = { step = 0; response = null; answers = emptyList() }) { Text(if (step < 0) "Comenzar" else "Repetir") }
            } else {
                val (pay, miles, minutes) = offers[step]
                val pass = offers[step].passes()
                Text("Oferta " + (step + 1) + " de " + offers.size)
                Text("Pago $" + pay + " · " + miles + " mi · " + minutes + " min")
                Text("Ejemplo de filtro: mínimo $1.50/mi y $20/h de tiempo anunciado.")
                Row {
                    Button(enabled = response == null, onClick = { response = true }) { Text("Aceptaría") }
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(enabled = response == null, onClick = { response = false }) { Text("Rechazaría") }
                }
                response?.let { answer ->
                    val fmt = java.util.Locale.US
                    Text(if (answer == pass) "Correcto según este ejemplo." else "Revisa los dos criterios.")
                    Text(String.format(fmt, "$%.2f/mi · $%.2f/h", pay / miles, pay * 60 / minutes))
                    Text("El cálculo usa tiempo anunciado, no tiempo real de trabajo.")
                    Button(onClick = {
                        answers = answers + answer
                        step++
                        response = null
                        val current = AuthManager.state.value
                        if (Training212.earnedBadge(answers) && current.isLoggedIn && current.email == auth.email) {
                            prefs.edit().putBoolean(accountKey, true).apply()
                            badge = true
                        }
                    }) { Text("Continuar") }
                }
            }
        }
    }
}
