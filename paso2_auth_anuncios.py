from pathlib import Path

root = Path.cwd()
base = root / "app/src/main/java/com/dashpilotauto/app"
billing = base / "billing"

# 1. Actualizar AuthManager.kt con AppConfig, Anuncios Globales, Referidos y Stats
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
    val email: String = "",
    val name: String = "",
    val deviceId: String = "",
    val referralCode: String = "",
    val referralCount: Int = 0,
    val totalEarnings: Double = 0.0,
    val acceptedOrders: Int = 0,
    val xpPoints: Int = 0,
    val rankTier: String = "Bronce",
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
        val name = prefs.getString("name", "") ?: ""
        val refCode = prefs.getString("referralCode", "") ?: ""
        val rank = prefs.getString("rankTier", "Bronce") ?: "Bronce"
        val devId = getDeviceId(context)
        _state.value = _state.value.copy(
            isLoggedIn = email.isNotBlank(),
            email = email,
            name = name,
            deviceId = devId,
            referralCode = refCode,
            rankTier = rank,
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
                    val myCode = json.optString("referralCode", "")
                    val refApplied = json.optBoolean("referredApplied", false)
                    saveSession(context, cleanEmail, name.trim(), myCode, "Bronce")
                    _state.value = AuthUiState(
                        isLoggedIn = true,
                        email = cleanEmail,
                        name = name.trim(),
                        deviceId = devId,
                        referralCode = myCode,
                        rankTier = "Bronce",
                        isLoading = false,
                        successMessage = if (refApplied) "¡Cuenta creada! Premio de referido acreditado." else "Cuenta creada y vinculada."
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
                    val myCode = json.optString("referralCode", "")
                    val rank = json.optString("rankTier", "Bronce")
                    saveSession(context, cleanEmail, savedName, myCode, rank)
                    _state.value = AuthUiState(
                        isLoggedIn = true,
                        email = cleanEmail,
                        name = savedName,
                        deviceId = devId,
                        referralCode = myCode,
                        referralCount = json.optInt("referralCount", 0),
                        totalEarnings = json.optDouble("totalEarnings", 0.0),
                        acceptedOrders = json.optInt("acceptedOrders", 0),
                        xpPoints = json.optInt("xpPoints", 0),
                        rankTier = rank,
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
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .remove("email")
            .remove("name")
            .remove("referralCode")
            .remove("rankTier")
            .apply()
        _state.value = AuthUiState(
            isLoggedIn = false,
            deviceId = getDeviceId(context),
            successMessage = "Sesión cerrada."
        )
    }

    private fun saveSession(context: Context, email: String, name: String, referralCode: String, rankTier: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString("email", email)
            .putString("name", name)
            .putString("referralCode", referralCode)
            .putString("rankTier", rankTier)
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
print("✅ AuthManager.kt actualizado con AppConfig, Anuncios Globales y Referidos.")

# 2. Rediseñar AuthScreen.kt con animaciones, logo, banner Admin, tips, referidos y GlobalAnnouncementDialog
(billing / "AuthScreen.kt").write_text('''package com.dashpilotauto.app.billing

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@Composable
fun GlobalAnnouncementDialog() {
    val context = LocalContext.current
    val cfg by AuthManager.remoteConfig.collectAsState()
    val ann = cfg.activeAnnouncement ?: return

    AlertDialog(
        onDismissRequest = { AuthManager.dismissAnnouncement(context, ann.id) },
        containerColor = Color(0xFF0F172A),
        titleContentColor = Color(0xFF38BDF8),
        textContentColor = Color(0xFFE2E8F0),
        icon = {
            Icon(
                imageVector = Icons.Rounded.Campaign,
                contentDescription = null,
                tint = Color(0xFF22C55E),
                modifier = Modifier.size(34.dp)
            )
        },
        title = {
            Text(ann.title, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        },
        text = {
            Text(ann.message, fontSize = 14.sp, lineHeight = 20.sp)
        },
        confirmButton = {
            if (ann.actionUrl.isNotBlank()) {
                Button(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ann.actionUrl)))
                        }
                        AuthManager.dismissAnnouncement(context, ann.id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22C55E))
                ) {
                    Text("Abrir enlace", color = Color.Black, fontWeight = FontWeight.Bold)
                }
            } else {
                Button(
                    onClick = { AuthManager.dismissAnnouncement(context, ann.id) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22C55E))
                ) {
                    Text("Entendido", color = Color.Black, fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            if (ann.actionUrl.isNotBlank()) {
                TextButton(onClick = { AuthManager.dismissAnnouncement(context, ann.id) }) {
                    Text("Cerrar", color = Color(0xFF94A3B8))
                }
            }
        }
    )
}

@Composable
fun AuthScreen(scrollable: Boolean = true) {
    val context = LocalContext.current
    val auth by AuthManager.state.collectAsState()
    val cfg by AuthManager.remoteConfig.collectAsState()

    var isRegisterMode by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var referralInput by remember { mutableStateOf("") }
    var copiedNotice by remember { mutableStateOf(false) }

    val tips = remember(cfg.referralRewardHours) {
        listOf(
            "Filtra automáticamente órdenes bajas y sube tu ganancia por milla.",
            "Invita amigos con tu código y ambos ganan +${cfg.referralRewardHours}h gratis.",
            "Sube de rango en el Ranked Global aceptando tus mejores ofertas.",
            "Tu licencia y estadísticas quedan respaldadas en la nube."
        )
    }
    var tipIndex by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        AuthManager.init(context)
        while (true) {
            delay(4200L)
            tipIndex = (tipIndex + 1) % tips.size
        }
    }

    val pulse = rememberInfiniteTransition(label = "logoPulse")
    val logoScale by pulse.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scale"
    )

    val bgBrush = Brush.verticalGradient(
        colors = listOf(Color(0xFF060B17), Color(0xFF0D172A), Color(0xFF070C18))
    )
    val accent = Color(0xFF22C55E)
    val cyan = Color(0xFF38BDF8)
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = accent,
        unfocusedBorderColor = Color(0xFF334155),
        focusedTextColor = Color.White,
        unfocusedTextColor = Color.White,
        focusedLabelColor = accent,
        unfocusedLabelColor = Color(0xFF94A3B8),
        cursorColor = accent
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (scrollable) Modifier.fillMaxSize().background(bgBrush).verticalScroll(rememberScrollState()) else Modifier)
            .padding(horizontal = 18.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Logo dinámico
        Box(
            modifier = Modifier
                .size(78.dp)
                .scale(logoScale)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(accent, cyan)))
                .border(2.dp, Color.White.copy(alpha = 0.25f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Bolt,
                contentDescription = "DashPilotAuto",
                tint = Color(0xFF04111F),
                modifier = Modifier.size(44.dp)
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "DashPilotAuto PRO",
                color = Color.White,
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = "Asistente inteligente para drivers",
                color = cyan,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
        }

        // Banner dinámico controlado desde el Admin
        if (cfg.loginBannerTitle.isNotBlank() || cfg.loginBannerText.isNotBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(listOf(Color(0xFF13223D), Color(0xFF0E293B))),
                        RoundedCornerShape(14.dp)
                    )
                    .border(1.dp, cyan.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Campaign, contentDescription = null, tint = cyan, modifier = Modifier.size(26.dp))
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    if (cfg.loginBannerTitle.isNotBlank()) {
                        Text(cfg.loginBannerTitle, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                    if (cfg.loginBannerText.isNotBlank()) {
                        Text(cfg.loginBannerText, color = Color(0xFFCBD5E1), fontSize = 12.sp, lineHeight = 16.sp)
                    }
                }
            }
        }

        // Sugerencia rotativa animada
        AnimatedContent(
            targetState = tips[tipIndex],
            transitionSpec = { fadeIn(tween(450)) togetherWith fadeOut(tween(350)) },
            label = "tipsAnim"
        ) { tip ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0F172A), RoundedCornerShape(12.dp))
                    .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(tip, color = Color(0xFF94A3B8), fontSize = 12.sp)
            }
        }

        if (auth.isLoggedIn) {
            // Tarjeta de perfil y referidos
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0F172A), RoundedCornerShape(18.dp))
                    .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Cuenta Activa", color = accent, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Box(
                        modifier = Modifier
                            .background(Color(0xFF1E3A8A), RoundedCornerShape(999.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("Rango: ${auth.rankTier}", color = Color(0xFF93C5FD), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                if (auth.name.isNotBlank()) {
                    Text("Driver: ${auth.name}", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                Text("Correo: ${auth.email}", color = Color(0xFFCBD5E1), fontSize = 14.sp)
                Text("ID Dispositivo: ${auth.deviceId}", color = Color(0xFF64748B), fontSize = 11.sp)

                if (auth.referralCode.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF111C33), RoundedCornerShape(14.dp))
                            .border(1.dp, cyan.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.CardGiftcard, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "Invita y gana +${cfg.referralRewardHours}h gratis",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                        Text(
                            "Tu código: ${auth.referralCode}  •  Invitados: ${auth.referralCount}",
                            color = cyan,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("Código Referido", auth.referralCode))
                                    copiedNotice = true
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (copiedNotice) "Copiado" else "Copiar", color = Color.White, fontSize = 12.sp)
                            }
                            Button(
                                onClick = {
                                    val msg = Uri.encode("Usa mi código ${auth.referralCode} en DashPilotAuto PRO y gana +${cfg.referralRewardHours} horas gratis al registrarte.")
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/?text=$msg")))
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = accent),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Invitar", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            LicenseManager.refreshFromServer(context)
                            AuthManager.fetchAppConfig(context)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Sincronizar", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { AuthManager.logout(context) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cerrar sesión", color = Color(0xFFF87171), fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            // Selector Iniciar Sesión / Crear Cuenta
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0F172A), RoundedCornerShape(14.dp))
                    .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(14.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Button(
                    onClick = { isRegisterMode = false },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (!isRegisterMode) accent else Color.Transparent
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        "Iniciar Sesión",
                        color = if (!isRegisterMode) Color.Black else Color(0xFF94A3B8),
                        fontWeight = FontWeight.Bold
                    )
                }
                Button(
                    onClick = { isRegisterMode = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isRegisterMode) accent else Color.Transparent
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        "Crear Cuenta",
                        color = if (isRegisterMode) Color.Black else Color(0xFF94A3B8),
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Formulario animado
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0F172A), RoundedCornerShape(18.dp))
                    .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AnimatedVisibility(visible = isRegisterMode) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text("Tu nombre o apodo") },
                            leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null, tint = cyan) },
                            colors = fieldColors,
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it },
                            label = { Text("Teléfono (opcional)") },
                            leadingIcon = { Icon(Icons.Rounded.Phone, contentDescription = null, tint = cyan) },
                            colors = fieldColors,
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Correo electrónico") },
                    leadingIcon = { Icon(Icons.Rounded.Email, contentDescription = null, tint = cyan) },
                    colors = fieldColors,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Contraseña") },
                    leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null, tint = cyan) },
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = null,
                                tint = Color(0xFF94A3B8)
                            )
                        }
                    },
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    colors = fieldColors,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                AnimatedVisibility(visible = isRegisterMode) {
                    OutlinedTextField(
                        value = referralInput,
                        onValueChange = { referralInput = it.uppercase() },
                        label = { Text("Código de referido (opcional • +${cfg.referralRewardHours}h gratis)") },
                        leadingIcon = { Icon(Icons.Rounded.CardGiftcard, contentDescription = null, tint = accent) },
                        colors = fieldColors,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(Modifier.height(4.dp))

                Button(
                    onClick = {
                        if (isRegisterMode) {
                            AuthManager.register(context, email, password, name, phone, referralInput)
                        } else {
                            AuthManager.login(context, email, password)
                        }
                    },
                    enabled = !auth.isLoading,
                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    if (auth.isLoading) {
                        CircularProgressIndicator(color = Color.Black, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                    } else {
                        Text(
                            text = if (isRegisterMode) "Crear cuenta y continuar" else "Entrar a DashPilotAuto",
                            color = Color.Black,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp
                        )
                    }
                }
            }
        }

        // Botón de soporte directo por WhatsApp (+16826831558)
        OutlinedButton(
            onClick = {
                val msg = Uri.encode("Hola, necesito ayuda con mi cuenta en DashPilotAuto PRO.")
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/16826831558?text=$msg")))
            },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Icon(Icons.Rounded.SupportAgent, contentDescription = null, tint = Color(0xFF25D366), modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("¿Problemas? Soporte directo WhatsApp", color = Color(0xFF25D366), fontWeight = FontWeight.Bold)
        }

        auth.error?.let {
            Text(text = it, color = Color(0xFFF87171), fontSize = 13.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
        }
        auth.successMessage?.let {
            Text(text = it, color = accent, fontSize = 13.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
        }
    }
}
''', encoding="utf-8")
print("✅ AuthScreen.kt rediseñado con animaciones, banner Admin, tips, referidos y diálogo de anuncios.")

# 3. Conectar GlobalAnnouncementDialog y refresco periódico de anuncios en DashPilotScreen.kt
sc_path = base / "ui/DashPilotScreen.kt"
s_sc = sc_path.read_text(encoding="utf-8")

if "GlobalAnnouncementDialog()" not in s_sc:
    s_sc = s_sc.replace(
        "    if (!authUi.isLoggedIn) {",
        "    com.dashpilotauto.app.billing.GlobalAnnouncementDialog()\n    if (!authUi.isLoggedIn) {",
        1
    )
    s_sc = s_sc.replace(
        "        while (true) {\n"
        "            kotlinx.coroutines.delay(5000L)\n"
        "            com.dashpilotauto.app.billing.LicenseManager.checkExpirationTick()\n"
        "        }",
        "        var tickCount = 0\n"
        "        while (true) {\n"
        "            kotlinx.coroutines.delay(5000L)\n"
        "            com.dashpilotauto.app.billing.LicenseManager.checkExpirationTick()\n"
        "            tickCount++\n"
        "            if (tickCount % 6 == 0) {\n"
        "                com.dashpilotauto.app.billing.AuthManager.fetchAppConfig(context)\n"
        "            }\n"
        "        }",
        1
    )
    sc_path.write_text(s_sc, encoding="utf-8")
    print("✅ GlobalAnnouncementDialog conectado en DashPilotScreen.kt (visible en cualquier pantalla).")
