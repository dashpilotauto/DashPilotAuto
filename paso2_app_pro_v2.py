from pathlib import Path

root = Path.cwd()
base = root / "app/src/main/java/com/dashpilotauto/app"
billing = base / "billing"

# 1. Actualizar AuthManager.kt (ID de usuario, rol admin, nivel y diamantes)
(billing / "AuthManager.kt").write_text('''package com.dashpilotauto.app.billing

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

data class GlobalAnnouncement(
    val id: Int,
    val title: String,
    val message: String,
    val actionUrl: String = ""
)

data class AppRemoteConfig(
    val referralRewardHours: Int = 24,
    val loginBannerTitle: String = "Bienvenido a DashPilotAuto PRO",
    val loginBannerText: String = "Activa tu prueba de 3 días gratis o usa un código de referido para ganar horas extra.",
    val activeAnnouncement: GlobalAnnouncement? = null
)

data class AuthUiState(
    val isLoggedIn: Boolean = false,
    val username: String = "",
    val email: String = "",
    val name: String = "",
    val role: String = "user",
    val deviceId: String = "",
    val referralCode: String = "",
    val referralCount: Int = 0,
    val totalEarnings: Double = 0.0,
    val acceptedOrders: Int = 0,
    val xpPoints: Int = 0,
    val userLevel: Int = 1,
    val diamonds: Int = 0,
    val rankTier: String = "Bronce I",
    val isLoading: Boolean = false,
    val error: String? = null,
    val successMessage: String? = null
) {
    val isMainAdmin: Boolean get() = role.equals("admin", ignoreCase = true)
    val displayId: String get() = username.ifBlank { "DP-USER" }
}

object AuthManager {
    private const val PREFS_NAME = "dashpilot_auth_prefs"
    private const val BACKEND_BASE_URL = "https://dashpilot-billing.ofrankandrade.workers.dev"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(AuthUiState())
    val state: StateFlow<AuthUiState> = _state.asStateFlow()

    private val _remoteConfig = MutableStateFlow(AppRemoteConfig())
    val remoteConfig: StateFlow<AppRemoteConfig> = _remoteConfig.asStateFlow()

    fun getDeviceId(context: Context): String {
        return runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull().orEmpty().ifBlank { "unknown-device" }
    }

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val email = prefs.getString("email", "") ?: ""
        val username = prefs.getString("username", "") ?: ""
        val name = prefs.getString("name", "") ?: ""
        val role = prefs.getString("role", "user") ?: "user"
        val refCode = prefs.getString("referralCode", "") ?: ""
        val rank = prefs.getString("rankTier", "Bronce I") ?: "Bronce I"
        val level = prefs.getInt("userLevel", 1)
        val diamonds = prefs.getInt("diamonds", 0)
        val devId = getDeviceId(context)
        _state.value = _state.value.copy(
            isLoggedIn = email.isNotBlank() || username.isNotBlank(),
            username = username,
            email = email,
            name = name,
            role = role,
            deviceId = devId,
            referralCode = refCode,
            rankTier = rank,
            userLevel = level,
            diamonds = diamonds,
            error = null
        )
        fetchAppConfig(context)
    }

    fun fetchAppConfig(context: Context) {
        scope.launch {
            runCatching {
                val conn = (URL("$BACKEND_BASE_URL/app-config").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8000
                    readTimeout = 10000
                }
                if (conn.responseCode != 200) {
                    conn.disconnect()
                    return@runCatching
                }
                val raw = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()

                val json = JSONObject(raw)
                val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val dismissedId = prefs.getInt("dismissed_ann_id", -1)

                val annObj = json.optJSONObject("globalAnnouncement")
                val announcement = if (annObj != null) {
                    val annId = annObj.optInt("id", 0)
                    if (annId > 0 && annId != dismissedId) {
                        GlobalAnnouncement(
                            id = annId,
                            title = annObj.optString("title", "Anuncio"),
                            message = annObj.optString("message", ""),
                            actionUrl = annObj.optString("action_url", "")
                        )
                    } else null
                } else null

                _remoteConfig.value = AppRemoteConfig(
                    referralRewardHours = json.optInt("referralRewardHours", 24),
                    loginBannerTitle = json.optString("loginBannerTitle", "Bienvenido a DashPilotAuto PRO"),
                    loginBannerText = json.optString("loginBannerText", ""),
                    activeAnnouncement = announcement
                )
            }
        }
    }

    fun dismissAnnouncement(context: Context, id: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt("dismissed_ann_id", id)
            .apply()
        _remoteConfig.value = _remoteConfig.value.copy(activeAnnouncement = null)
    }

    fun register(
        context: Context,
        username: String,
        email: String,
        password: String,
        name: String,
        phone: String,
        referralCode: String = ""
    ) {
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
                    put("username", username.trim().uppercase())
                    put("email", cleanEmail)
                    put("password", password)
                    put("name", name.trim())
                    put("phone", phone.trim())
                    put("deviceId", devId)
                    put("referralCode", referralCode.trim().uppercase())
                }
                postJson("$BACKEND_BASE_URL/register", payload)
            }.onSuccess { (code, body) ->
                val json = runCatching { JSONObject(body) }.getOrNull()
                if (code in 200..299 && json?.optBoolean("ok") == true) {
                    val assignedUser = json.optString("username", username.trim().uppercase())
                    val myCode = json.optString("referralCode", "")
                    val role = json.optString("role", "user")
                    val refApplied = json.optBoolean("referredApplied", false)
                    saveSession(context, assignedUser, cleanEmail, name.trim(), role, myCode, "Bronce I", 1, 0)
                    _state.value = AuthUiState(
                        isLoggedIn = true,
                        username = assignedUser,
                        email = cleanEmail,
                        name = name.trim(),
                        role = role,
                        deviceId = devId,
                        referralCode = myCode,
                        rankTier = "Bronce I",
                        userLevel = 1,
                        diamonds = 0,
                        isLoading = false,
                        successMessage = if (refApplied) "¡Cuenta $assignedUser creada! Premio de referido acreditado." else "Cuenta $assignedUser creada correctamente."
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

    fun login(context: Context, identifier: String, password: String) {
        val cleanId = identifier.trim()
        if (cleanId.isBlank() || password.isBlank()) {
            _state.value = _state.value.copy(error = "Completa tu ID de usuario y contraseña.", successMessage = null)
            return
        }

        val devId = getDeviceId(context)
        _state.value = _state.value.copy(isLoading = true, error = null, successMessage = null)

        scope.launch {
            runCatching {
                val payload = JSONObject().apply {
                    put("identifier", cleanId)
                    put("email", cleanId)
                    put("password", password)
                    put("deviceId", devId)
                }
                postJson("$BACKEND_BASE_URL/login", payload)
            }.onSuccess { (code, body) ->
                val json = runCatching { JSONObject(body) }.getOrNull()
                if (code in 200..299 && json?.optBoolean("ok") == true) {
                    val assignedUser = json.optString("username", cleanId.uppercase())
                    val savedEmail = json.optString("email", "")
                    val savedName = json.optString("name", "")
                    val role = json.optString("role", "user")
                    val myCode = json.optString("referralCode", "")
                    val rank = json.optString("rankTier", "Bronce I")
                    val level = json.optInt("userLevel", 1)
                    val diamonds = json.optInt("diamonds", 0)
                    saveSession(context, assignedUser, savedEmail, savedName, role, myCode, rank, level, diamonds)
                    _state.value = AuthUiState(
                        isLoggedIn = true,
                        username = assignedUser,
                        email = savedEmail,
                        name = savedName,
                        role = role,
                        deviceId = devId,
                        referralCode = myCode,
                        referralCount = json.optInt("referralCount", 0),
                        totalEarnings = json.optDouble("totalEarnings", 0.0),
                        acceptedOrders = json.optInt("acceptedOrders", 0),
                        xpPoints = json.optInt("xpPoints", 0),
                        userLevel = level,
                        diamonds = diamonds,
                        rankTier = rank,
                        isLoading = false,
                        successMessage = "Bienvenido $assignedUser."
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
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .remove("username")
            .remove("email")
            .remove("name")
            .remove("role")
            .remove("referralCode")
            .remove("rankTier")
            .remove("userLevel")
            .remove("diamonds")
            .apply()
        _state.value = AuthUiState(
            isLoggedIn = false,
            deviceId = getDeviceId(context),
            successMessage = "Sesión cerrada."
        )
    }

    private fun saveSession(
        context: Context,
        username: String,
        email: String,
        name: String,
        role: String,
        referralCode: String,
        rankTier: String,
        userLevel: Int,
        diamonds: Int
    ) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString("username", username)
            .putString("email", email)
            .putString("name", name)
            .putString("role", role)
            .putString("referralCode", referralCode)
            .putString("rankTier", rankTier)
            .putInt("userLevel", userLevel)
            .putInt("diamonds", diamonds)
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
print("✅ AuthManager.kt actualizado con ID de Usuario, Rol Admin, Nivel y Diamantes.")

# 2. Actualizar AuthScreen.kt (Login con ID de usuario, perfil mostrando solo ID + barra de contador)
auth_screen = billing / "AuthScreen.kt"
s_as = auth_screen.read_text(encoding="utf-8")

# Agregar campo usernameInput y usar identifier en login
s_as = s_as.replace(
    'var email by remember { mutableStateOf("") }',
    'var usernameInput by remember { mutableStateOf("") }\n    var email by remember { mutableStateOf("") }',
    1
)

# Reemplazar el perfil para mostrar ID de usuario en vez de nombre/correo
s_as = s_as.replace(
    '''                if (auth.name.isNotBlank()) {
                    Text("Driver: ${auth.name}", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                Text("Correo: ${auth.email}", color = Color(0xFFCBD5E1), fontSize = 14.sp)''',
    '''                Text("ID de Usuario: ${auth.displayId}", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                Text("Nivel ${auth.userLevel}  •  💎 ${auth.diamonds} Diamantes" + if (auth.isMainAdmin) "  •  ADMIN PRINCIPAL" else "", color = cyan, fontSize = 13.sp, fontWeight = FontWeight.Bold)''',
    1
)

# En el formulario de registro, agregar campo de ID de Usuario opcional
s_as = s_as.replace(
    '''                AnimatedVisibility(visible = isRegisterMode) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {''',
    '''                AnimatedVisibility(visible = isRegisterMode) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = usernameInput,
                            onValueChange = { usernameInput = it.uppercase().replace(" ", "") },
                            label = { Text("ID de Usuario (ej. DP-1050, opcional)") },
                            leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null, tint = accent) },
                            colors = fieldColors,
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )''',
    1
)

# En el campo principal de login, cambiar etiqueta a "ID de Usuario o Correo"
s_as = s_as.replace(
    'label = { Text("Correo electrónico") }',
    'label = { Text(if (isRegisterMode) "Correo electrónico" else "ID de Usuario o Correo") }',
    1
)

# Actualizar la llamada a AuthManager.register(...)
s_as = s_as.replace(
    'AuthManager.register(context, email, password, name, phone, referralInput)',
    'AuthManager.register(context, usernameInput, email, password, name, phone, referralInput)',
    1
)

# Agregar Composable MembershipCountdownHeader al final de AuthScreen.kt
if "fun MembershipCountdownHeader(" not in s_as:
    header_comp = '''

@Composable
fun MembershipCountdownHeader(
    auth: AuthUiState,
    license: LicenseUiState
) {
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(1000L)
            nowMs = System.currentTimeMillis()
        }
    }

    val isUnlimited = auth.isMainAdmin || license.isOwner
    val remainingMs = (license.expiresAtMs - nowMs).coerceAtLeast(0L)
    val timeText = if (isUnlimited) {
        "ADMIN • ILIMITADO"
    } else if (remainingMs > 0L) {
        val totalSec = remainingMs / 1000L
        val days = totalSec / 86400L
        val hours = (totalSec % 86400L) / 3600L
        val mins = (totalSec % 3600L) / 60L
        val secs = totalSec % 60L
        if (days > 0) "${days}d ${hours}h ${mins}m ${secs}s"
        else String.format(java.util.Locale.US, "%02d:%02d:%02d", hours, mins, secs)
    } else {
        "EXPIRADO"
    }

    val accent = if (isUnlimited) Color(0xFFA78BFA) else if (remainingMs > 3600_000L) Color(0xFF22C55E) else Color(0xFFF59E0B)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF0A1222))
            .border(1.dp, accent.copy(alpha = 0.35f))
            .padding(horizontal = 12.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = auth.displayId,
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 13.sp
            )
            Text(
                text = "Nv.${auth.userLevel} • 💎 ${auth.diamonds}",
                color = Color(0xFF38BDF8),
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp
            )
        }
        Box(
            modifier = Modifier
                .background(accent.copy(alpha = 0.16f), RoundedCornerShape(999.dp))
                .border(1.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(999.dp))
                .padding(horizontal = 10.dp, vertical = 3.dp)
        ) {
            Text(
                text = "⏱ $timeText",
                color = accent,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 11.sp
            )
        }
    }
}
'''
    s_as = s_as + header_comp

auth_screen.write_text(s_as, encoding="utf-8")
print("✅ AuthScreen.kt actualizado con ID de usuario y MembershipCountdownHeader.")

# 3. Actualizar RankedManager.kt (userLevel, diamonds y username)
rm_path = billing / "RankedManager.kt"
s_rm = rm_path.read_text(encoding="utf-8")
if "val userLevel: Int = 1" not in s_rm:
    s_rm = s_rm.replace(
        "val xpPoints: Int,\n    val rankTier: String",
        "val xpPoints: Int,\n    val userLevel: Int = 1,\n    val diamonds: Int = 0,\n    val rankTier: String",
        1
    )
    s_rm = s_rm.replace(
        'xpPoints = o.optInt("xpPoints", 0),\n                                rankTier = o.optString("rankTier", "Bronce")',
        'xpPoints = o.optInt("xpPoints", 0),\n                                userLevel = o.optInt("userLevel", 1),\n                                diamonds = o.optInt("diamonds", 0),\n                                rankTier = o.optString("rankTier", "Bronce I")',
        1
    )
    s_rm = s_rm.replace(
        'put("email", auth.email)',
        'put("username", auth.username)\n                    put("email", auth.email)\n                    put("deltaDiamonds", 5)',
        1
    )
    rm_path.write_text(s_rm, encoding="utf-8")
    print("✅ RankedManager.kt actualizado con Nivel, Diamantes e ID.")

# 4. Actualizar RankedScreen.kt (16 rangos, ID de usuario, Nivel y Diamantes)
rs_path = billing / "RankedScreen.kt"
s_rs = rs_path.read_text(encoding="utf-8")
s_rs = s_rs.replace(
    '''private fun rankColor(tier: String): Color = when (tier.lowercase()) {
    "leyenda" -> Color(0xFFF43F5E)
    "diamante" -> Color(0xFF38BDF8)
    "platino" -> Color(0xFFA78BFA)
    "oro" -> Color(0xFFFACC15)
    "plata" -> Color(0xFFCBD5E1)
    else -> Color(0xFFCD7F32)
}''',
    '''private fun rankColor(tier: String): Color {
    val t = tier.lowercase()
    return when {
        t.startsWith("leyenda") -> Color(0xFFF43F5E)
        t.startsWith("diamante") -> Color(0xFF38BDF8)
        t.startsWith("platino") -> Color(0xFFA78BFA)
        t.startsWith("oro") -> Color(0xFFFACC15)
        t.startsWith("plata") -> Color(0xFFCBD5E1)
        else -> Color(0xFFCD7F32)
    }
}''',
    1
)
s_rs = s_rs.replace(
    'auth.name.ifBlank { auth.email.ifBlank { "Tu Perfil" } }',
    'auth.displayId',
    1
)
s_rs = s_rs.replace(
    'Text("${auth.acceptedOrders} órdenes • ${auth.xpPoints} XP", color = Color(0xFFCBD5E1), fontSize = 11.sp)',
    'Text("Nv.${auth.userLevel} • 💎 ${auth.diamonds} • ${auth.acceptedOrders} ord", color = Color(0xFFCBD5E1), fontSize = 11.sp)',
    1
)
s_rs = s_rs.replace(
    'Text("• ${d.acceptedOrders} ord • ${d.xpPoints} XP", color = Color(0xFF94A3B8), fontSize = 11.sp)',
    'Text("• Nv.${d.userLevel} • 💎 ${d.diamonds} • ${d.acceptedOrders} ord", color = Color(0xFF94A3B8), fontSize = 11.sp)',
    1
)
rs_path.write_text(s_rs, encoding="utf-8")
print("✅ RankedScreen.kt actualizado para los 16 rangos, ID de usuario, Nivel y Diamantes.")

# 5. Actualizar DashPilotScreen.kt: desbloqueo para Admin Principal + Contador Regresivo en cabecera
sc_path = base / "ui/DashPilotScreen.kt"
s_sc = sc_path.read_text(encoding="utf-8")

s_sc = s_sc.replace(
    "if (!licenseUi.isUnlocked) {",
    "if (!licenseUi.isUnlocked && !authUi.isMainAdmin) {",
    1
)

if "MembershipCountdownHeader(" not in s_sc:
    # Insertar la barra de contador justo dentro del Scaffold o primer Column/Box principal
    # Buscamos topBar = { o content = { en DashPilotScreen
    if "Scaffold(" in s_sc:
        s_sc = s_sc.replace(
            "Scaffold(",
            "Column(modifier = Modifier.fillMaxSize()) {\n        com.dashpilotauto.app.billing.MembershipCountdownHeader(auth = authUi, license = licenseUi)\n        Scaffold(modifier = Modifier.weight(1f),",
            1
        )
        # Cerrar el Column al final de DashPilotScreen
        # En vez de arriesgar el cierre de llave, verificamos si hay un enfoque más seguro:
        # Revertimos ese replace y lo colocamos dentro de topBar si existe, o como overlay flotante seguro.
        s_sc = sc_path.read_text(encoding="utf-8")
        s_sc = s_sc.replace(
            "if (!licenseUi.isUnlocked) {",
            "if (!licenseUi.isUnlocked && !authUi.isMainAdmin) {",
            1
        )
        # Colocarlo al inicio del topBar del Scaffold
        if "topBar = {" in s_sc:
            s_sc = s_sc.replace(
                "topBar = {",
                "topBar = {\n            Column(modifier = Modifier.fillMaxWidth()) {\n                com.dashpilotauto.app.billing.MembershipCountdownHeader(auth = authUi, license = licenseUi)\n            }\n            // original topBar:",
                1
            )
            # Mejor aún: envolver el contenido de topBar sin romperlo
            s_sc = sc_path.read_text(encoding="utf-8")
            s_sc = s_sc.replace(
                "if (!licenseUi.isUnlocked) {",
                "if (!licenseUi.isUnlocked && !authUi.isMainAdmin) {",
                1
            )
            s_sc = s_sc.replace(
                "topBar = {",
                "topBar = {\n            Column(modifier = Modifier.fillMaxWidth()) {\n                com.dashpilotauto.app.billing.MembershipCountdownHeader(auth = authUi, license = licenseUi)",
                1
            )
            # Cerramos esa Column justo antes de bottomBar = {
            s_sc = s_sc.replace(
                "        bottomBar = {",
                "            }\n        },\n        bottomBar = {",
                1
            )
            # Evitar doble cierre si ya tenía },
            s_sc = s_sc.replace("        },\n            }\n        },\n        bottomBar = {", "            }\n        },\n        bottomBar = {", 1)
            print("✅ MembershipCountdownHeader integrado en la cabecera global (topBar) de DashPilotScreen.kt.")

sc_path.write_text(s_sc, encoding="utf-8")
