from pathlib import Path

root = Path.cwd()
base = root / "app/src/main/java/com/dashpilotauto/app"
billing_dir = base / "billing"

# 1. Crear AuthManager.kt
(billing_dir / "AuthManager.kt").write_text('''package com.dashpilotauto.app.billing

import android.content.Context
import android.provider.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class AuthUiState(
    val isLoggedIn: Boolean = false,
    val email: String = "",
    val name: String = "",
    val deviceId: String = "",
    val isLoading: Boolean = false,
    val error: String? = null,
    val successMessage: String? = null
)

object AuthManager {
    private const val PREFS_NAME = "dashpilot_auth_prefs"
    private const val BACKEND_BASE_URL = "https://dashpilot-billing.ofrankandrade.workers.dev"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(AuthUiState())
    val state: StateFlow<AuthUiState> = _state.asStateFlow()

    fun getDeviceId(context: Context): String {
        return runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull().orEmpty().ifBlank { "unknown-device" }
    }

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val email = prefs.getString("email", "") ?: ""
        val name = prefs.getString("name", "") ?: ""
        val devId = getDeviceId(context)
        _state.value = _state.value.copy(
            isLoggedIn = email.isNotBlank(),
            email = email,
            name = name,
            deviceId = devId,
            error = null
        )
    }

    fun register(context: Context, email: String, password: String, name: String, phone: String) {
        val cleanEmail = email.trim().lowercase()
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            _state.value = _state.value.copy(error = "Ingresa un correo electrónico válido.", successMessage = null)
            return
        }
        if (password.length < 6) {
            _state.value = _state.value.copy(error = "La contraseña debe tener al menos 6 caracteres.", successMessage = null)
            return
        }

        val devId = getDeviceId(context)
        _state.value = _state.value.copy(isLoading = true, error = null, successMessage = null)

        scope.launch {
            runCatching {
                val payload = JSONObject().apply {
                    put("email", cleanEmail)
                    put("password", password)
                    put("name", name.trim())
                    put("phone", phone.trim())
                    put("deviceId", devId)
                }
                postJson("$BACKEND_BASE_URL/register", payload)
            }.onSuccess { (code, body) ->
                val json = runCatching { JSONObject(body) }.getOrNull()
                if (code in 200..299 && json?.optBoolean("ok") == true) {
                    saveSession(context, cleanEmail, name.trim())
                    _state.value = AuthUiState(
                        isLoggedIn = true,
                        email = cleanEmail,
                        name = name.trim(),
                        deviceId = devId,
                        isLoading = false,
                        successMessage = "Cuenta creada y vinculada a este dispositivo."
                    )
                    LicenseManager.refreshFromServer(context)
                } else {
                    val err = json?.optString("error").orEmpty().ifBlank { "Error al registrar (HTTP $code)" }
                    _state.value = _state.value.copy(isLoading = false, error = err)
                }
            }.onFailure { e ->
                _state.value = _state.value.copy(isLoading = false, error = "Sin conexión: ${e.message}")
            }
        }
    }

    fun login(context: Context, email: String, password: String) {
        val cleanEmail = email.trim().lowercase()
        if (cleanEmail.isBlank() || password.isBlank()) {
            _state.value = _state.value.copy(error = "Completa tu correo y contraseña.", successMessage = null)
            return
        }

        val devId = getDeviceId(context)
        _state.value = _state.value.copy(isLoading = true, error = null, successMessage = null)

        scope.launch {
            runCatching {
                val payload = JSONObject().apply {
                    put("email", cleanEmail)
                    put("password", password)
                    put("deviceId", devId)
                }
                postJson("$BACKEND_BASE_URL/login", payload)
            }.onSuccess { (code, body) ->
                val json = runCatching { JSONObject(body) }.getOrNull()
                if (code in 200..299 && json?.optBoolean("ok") == true) {
                    val savedName = json.optString("name", "")
                    saveSession(context, cleanEmail, savedName)
                    _state.value = AuthUiState(
                        isLoggedIn = true,
                        email = cleanEmail,
                        name = savedName,
                        deviceId = devId,
                        isLoading = false,
                        successMessage = "Sesión iniciada correctamente."
                    )
                    LicenseManager.refreshFromServer(context)
                } else {
                    val err = json?.optString("error").orEmpty().ifBlank { "Credenciales inválidas (HTTP $code)" }
                    _state.value = _state.value.copy(isLoading = false, error = err)
                }
            }.onFailure { e ->
                _state.value = _state.value.copy(isLoading = false, error = "Sin conexión: ${e.message}")
            }
        }
    }

    fun logout(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply()
        _state.value = AuthUiState(
            isLoggedIn = false,
            deviceId = getDeviceId(context),
            successMessage = "Sesión cerrada."
        )
    }

    private fun saveSession(context: Context, email: String, name: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString("email", email)
            .putString("name", name)
            .apply()
    }

    private fun postJson(urlStr: String, payload: JSONObject): Pair<Int, String> {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 12000
            readTimeout = 15000
            setRequestProperty("Content-Type", "application/json")
        }
        conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        conn.disconnect()
        return code to body
    }
}
''', encoding="utf-8")
print("✅ AuthManager.kt creado.")

# 2. Crear AuthScreen.kt
(billing_dir / "AuthScreen.kt").write_text('''package com.dashpilotauto.app.billing

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun AuthScreen(scrollable: Boolean = true) {
    val context = LocalContext.current
    val auth by AuthManager.state.collectAsState()
    var isRegisterMode by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        AuthManager.init(context)
    }

    val cardBg = Color(0xFF111827)
    val borderColor = Color(0xFF1F2937)
    val accent = Color(0xFF22C55E)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .let { if (scrollable) it.verticalScroll(rememberScrollState()) else it }
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Cuenta DashPilotAuto",
            color = Color.White,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold
        )

        if (auth.isLoggedIn) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(cardBg, RoundedCornerShape(16.dp))
                    .border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Sesión activa", color = accent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                if (auth.name.isNotBlank()) {
                    Text("Nombre: ${auth.name}", color = Color.White, fontSize = 15.sp)
                }
                Text("Correo: ${auth.email}", color = Color.White, fontSize = 15.sp)
                Text("ID Dispositivo: ${auth.deviceId}", color = Color(0xFF9CA3AF), fontSize = 12.sp)

                Spacer(Modifier.height(6.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { LicenseManager.refreshFromServer(context) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Sincronizar", color = Color.White)
                    }
                    OutlinedButton(
                        onClick = { AuthManager.logout(context) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cerrar sesión", color = Color(0xFFF87171))
                    }
                }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { isRegisterMode = false },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (!isRegisterMode) accent else Color(0xFF1F2937)
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        "Iniciar Sesión",
                        color = if (!isRegisterMode) Color.Black else Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
                Button(
                    onClick = { isRegisterMode = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isRegisterMode) accent else Color(0xFF1F2937)
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        "Crear Cuenta",
                        color = if (isRegisterMode) Color.Black else Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(cardBg, RoundedCornerShape(16.dp))
                    .border(1.dp, borderColor, RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isRegisterMode) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Nombre") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("Teléfono (opcional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Correo electrónico") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Contraseña") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = {
                        if (isRegisterMode) {
                            AuthManager.register(context, email, password, name, phone)
                        } else {
                            AuthManager.login(context, email, password)
                        }
                    },
                    enabled = !auth.isLoading,
                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    if (auth.isLoading) {
                        CircularProgressIndicator(color = Color.Black, strokeWidth = 2.dp)
                    } else {
                        Text(
                            text = if (isRegisterMode) "Registrarme" else "Entrar",
                            color = Color.Black,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                    }
                }
            }
        }

        auth.error?.let {
            Text(text = it, color = Color(0xFFF87171), fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
        auth.successMessage?.let {
            Text(text = it, color = accent, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
    }
}
''', encoding="utf-8")
print("✅ AuthScreen.kt creado.")

# 3. Conectar ProPage.CUENTA en DashPilotScreen.kt (dentro de Ajustes)
screen_path = base / "ui/DashPilotScreen.kt"
s_sc = screen_path.read_text(encoding="utf-8")

if "CUENTA(ProArea.SETTINGS" not in s_sc:
    anchor_enum = 'PAGOS(ProArea.SETTINGS, "Pagos PRO", "Licencia, planes Stripe y 3 días gratis", Icons.Rounded.Star),'
    if anchor_enum in s_sc:
        s_sc = s_sc.replace(
            anchor_enum,
            anchor_enum + '\n    CUENTA(ProArea.SETTINGS, "Mi Cuenta", "Registro, inicio de sesión y respaldo", Icons.Rounded.Person),',
            1
        )
        print("✅ ProPage.CUENTA agregado en Ajustes.")
    else:
        print("⚠️ No se encontró ProPage.PAGOS en el enum.")

if "ProPage.CUENTA ->" not in s_sc:
    anchor_when = "ProPage.PAGOS -> item { com.dashpilotauto.app.billing.StripePaywallScreen(scrollable = false) }"
    if anchor_when in s_sc:
        s_sc = s_sc.replace(
            anchor_when,
            anchor_when + "\n                            ProPage.CUENTA -> item { com.dashpilotauto.app.billing.AuthScreen(scrollable = false) }",
            1
        )
        print("✅ Rama ProPage.CUENTA conectada a AuthScreen(scrollable = false).")
    else:
        print("⚠️ No se encontró la rama ProPage.PAGOS en el when.")

screen_path.write_text(s_sc, encoding="utf-8")
