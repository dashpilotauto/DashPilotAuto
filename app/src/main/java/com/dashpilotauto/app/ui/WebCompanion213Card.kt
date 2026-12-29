package com.dashpilotauto.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PersistableBundle
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dashpilotauto.app.billing.AuthManager
import com.dashpilotauto.app.billing.AuthUiState
import com.dashpilotauto.app.billing.LicenseManager
import com.dashpilotauto.app.billing.WebCompanion213Client
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun WebCompanion213Card(surface: Color, textColor: Color) {
    val auth by AuthManager.state.collectAsState()
    if (!auth.isLoggedIn || auth.email.isBlank()) return
    key(auth.email, auth.sessionToken) { WebContent213(auth, surface, textColor) }
}
@Composable
private fun WebContent213(auth: AuthUiState, surface: Color, textColor: Color) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var remaining by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(code) {
        if (code.isNotBlank()) {
            val deadline = android.os.SystemClock.elapsedRealtime() + 300000L
            while (code.isNotBlank()) {
                remaining = ((deadline - android.os.SystemClock.elapsedRealtime()).coerceAtLeast(0L) / 1000L).toInt()
                if (remaining == 0) { code = ""; status = "Código vencido. Genera uno nuevo."; break }
                delay(1000)
            }
        } else remaining = 0
    }
    fun act(revoke: Boolean) {
        if (busy) return
        busy = true; status = ""; code = ""
        scope.launch {
            try {
                val result = WebCompanion213Client.call(auth, revoke)
                if (revoke) status = "Vinculación revocada."
                else { code = result.optString("code"); status = "Código de un solo uso generado." }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { status = e.message ?: "No se pudo conectar." }
            finally { busy = false }
        }
    }
    val url = LicenseManager.BACKEND_BASE_URL.trimEnd('/') + "/companion"
    Card(colors = CardDefaults.cardColors(containerColor = surface, contentColor = textColor)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("DashPilot Web Companion", style = MaterialTheme.typography.titleMedium)
            Text("Consulta tu membresía y últimos pagos en un navegador. Solo lectura, sin modificar filtros ni compras.")
            Button(enabled = !busy,onClick = { confirm = "pair" },modifier = Modifier.fillMaxWidth()) { Text("Generar código de vinculación") }
            if (code.isNotBlank()) {
                Text(code.chunked(10).joinToString(" "))
                Text("Código válido hasta 5 minutos · " + remaining + " s aprox.")
                OutlinedButton(onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    val clip = ClipData.newPlainText("Código web temporal",code)
                    clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE",true) }
                    clipboard.setPrimaryClip(clip)
                    status = "Código copiado. Pégalo únicamente en el Web Companion."
                }) { Text("Copiar código") }
            }
            Text(url)
            OutlinedButton(onClick = {
                runCatching {
                    require(url.startsWith("https://"))
                    context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url)))
                }.onFailure { status = "No se pudo abrir el navegador." }
            }) { Text("Abrir Web Companion") }
            TextButton(enabled = !busy,onClick = { confirm = "revoke" }) { Text("Revocar vinculación web") }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (status.isNotBlank()) Text(status)
        }
    }
    confirm?.let { action ->
        AlertDialog(onDismissRequest = { confirm = null },
            title = { Text(if (action == "pair") "¿Generar un nuevo código?" else "¿Revocar vinculación?") },
            text = { Text(if (action == "pair") "Se cerrará cualquier vinculación web anterior. La sesión Android no cambia." else "Se cerrará el acceso web vinculado, sin cerrar Android.") },
            confirmButton = { TextButton(onClick = { confirm = null; act(action == "revoke") }) { Text("Confirmar") } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancelar") } })
    }
}
