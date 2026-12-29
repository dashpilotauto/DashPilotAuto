package com.dashpilotauto.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.dashpilotauto.app.billing.AuthManager
import com.dashpilotauto.app.billing.AuthUiState
import com.dashpilotauto.app.billing.Safety214Client
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
fun Safety214Card(surface: Color, textColor: Color) {
    val auth by AuthManager.state.collectAsState()
    if (!auth.isLoggedIn || auth.sessionToken.isBlank()) return
    key(auth.email, auth.sessionToken) { Safety214Content(auth, surface, textColor) }
}
@Composable
private fun Safety214Content(auth: AuthUiState, surface: Color, textColor: Color) {
    val scope = rememberCoroutineScope()
    var wallet by remember { mutableStateOf<JSONObject?>(null) }
    var privacy by remember { mutableStateOf<JSONObject?>(null) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf<String?>(null) }
    fun load(kind: String? = null, privacyOnly: Boolean = false) {
        if (busy) return
        busy = true; status = ""
        scope.launch {
            try {
                if (!privacyOnly && kind == null) wallet = Safety214Client.request(auth, false)
                privacy = Safety214Client.request(auth, true, kind)
                if (kind != null) status = "Solicitud registrada para revisión."
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { status = e.message ?: "No se pudo consultar." }
            finally { busy = false }
        }
    }
    Card(colors = CardDefaults.cardColors(containerColor = surface, contentColor = textColor)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("DashPilot Wallet", style = MaterialTheme.typography.titleLarge)
            Text("Activos separados · solo consulta", style = MaterialTheme.typography.labelMedium)
            if (wallet == null) Text("Consulta tus activos desde el servidor.")
            wallet?.let { data ->
                val balances = data.optJSONObject("balances") ?: JSONObject()
                Text("Diamantes: " + data.optLong("diamonds"))
                Text("XP: " + data.optLong("xp"))
                HorizontalDivider()
                for ((label, code) in listOf("Créditos comprados" to "purchased_credit", "Créditos promocionales" to "promo_credit", "Horas PRO (saldo separado)" to "pro_hours", "Pases" to "passes")) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(label); Text(balances.optLong(code).toString(), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
            Text("Recargas, compras, regalos, transferencias y retiros no habilitados.")
            Button(onClick = { load() }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Consultar Wallet y privacidad") }
            HorizontalDivider()
            Text("Privacidad de mi cuenta", style = MaterialTheme.typography.titleMedium)
            Text("Solicita una revisión de tus datos. Ninguna solicitud elimina o exporta información automáticamente.")
            privacy?.optJSONArray("requests")?.let { arr ->
                if (arr.length() == 0) Text("Sin solicitudes.")
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val name = if (item.optString("kind") == "export") "Exportación" else "Eliminación"
                    val state = when (item.optString("state")) { "pending" -> "Pendiente"; "reviewing" -> "En revisión"; "closed" -> "Cerrada"; else -> "Sin estado" }
                    Text("#" + item.optLong("id") + " · " + name + " · " + state)
                }
            }
            OutlinedButton(onClick = { confirm = "export" }, enabled = !busy) { Text("Solicitar exportación") }
            OutlinedButton(onClick = { confirm = "delete" }, enabled = !busy) { Text("Solicitar eliminación") }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (status.isNotBlank()) Text(status)
        }
    }
    confirm?.let { kind ->
        AlertDialog(onDismissRequest = { confirm = null },
            title = { Text(if (kind == "export") "Solicitar una copia" else "Solicitar revisión de eliminación") },
            text = { Text("Se registrará una solicitud privada vinculada a tu cuenta. No se aplicarán cambios automáticos a la membresía ni a tus datos.") },
            confirmButton = { TextButton(onClick = { confirm = null; load(kind, true) }) { Text("Confirmar solicitud") } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancelar") } })
    }
}
