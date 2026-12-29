package com.dashpilotauto.app.billing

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
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.res.painterResource
import com.dashpilotauto.app.R
import com.dashpilotauto.app.BuildConfig
import android.widget.Toast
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
    val auth by AuthManager.state.collectAsState()
    val lic by LicenseManager.state.collectAsState()
    val ann = cfg.activeAnnouncement ?: return

    val shouldShow = when (ann.target.lowercase()) {
        "admins" -> auth.isMainAdmin
        "pro" -> lic.isUnlocked || auth.isMainAdmin
        "free" -> !lic.isUnlocked && !auth.isMainAdmin
        else -> true
    }
    if (!shouldShow) return

    val accentColor = when (ann.style.lowercase()) {
        "urgent" -> Color(0xFFEF4444)
        "promo" -> Color(0xFFF59E0B)
        else -> Color(0xFF22C55E)
    }

    AlertDialog(
        onDismissRequest = { AuthManager.dismissAnnouncement(context, ann.id) },
        containerColor = Color(0xFF0F172A),
        titleContentColor = accentColor,
        textContentColor = Color(0xFFE2E8F0),
        icon = {
            Icon(
                imageVector = Icons.Rounded.Campaign,
                contentDescription = null,
                tint = accentColor,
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
    val license by LicenseManager.state.collectAsState()
    val brandRed = Color(0xFFB91C1C)
    var showDeviceId by remember(auth.email) { mutableStateOf(false) }

    var isRegisterMode by remember { mutableStateOf(false) }
    var usernameInput by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var secondFactor by remember { mutableStateOf("") }
    LaunchedEffect(auth.isLoggedIn) { if (auth.isLoggedIn) { password = ""; secondFactor = "" } }
    var showPassword by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var referralInput by remember { mutableStateOf("") }
    var copiedNotice by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }
    var showEditProfileDialog by remember { mutableStateOf(false) }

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
        // The app root owns initialization; entering Mi Cuenta must not reset the session.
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
        colors = listOf(Color(0xFF230B10), Color(0xFF111827), Color(0xFF070C18))
    )
    val accent = Color(0xFFF87171)
    val cyan = Color(0xFFFCA5A5)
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
            .then(if (scrollable) Modifier.fillMaxSize().background(bgBrush).statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()) else Modifier)
            .padding(horizontal = 18.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        com.dashpilotauto.app.ui.ProScreenTopBanner(
            badge = "ACCESO SEGURO DASHPILOTAUTO",
            title = "Inicia Sesión o Crea tu Cuenta",
            subtitle = "Sincroniza tu membresía, Wallet, XP, Diamantes y respaldos en la nube",
            accent = Color(0xFF38BDF8)
        )
        Spacer(Modifier.height(10.dp))

        // Same official mark as the adaptive launcher.
        Image(
            painter = painterResource(R.drawable.ic_dashpilot_logo),
            contentDescription = "DashPilotAuto",
            modifier = Modifier.size(84.dp).scale(logoScale)
                .clip(RoundedCornerShape(22.dp))
                .border(1.dp, Color(0x66FFFFFF), RoundedCornerShape(22.dp))
        )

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
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("ID de Usuario: ${auth.displayId}", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                    if (auth.isVerified) {
                        Icon(Icons.Rounded.Verified, contentDescription = "Verificado", tint = Color(0xFF38BDF8), modifier = Modifier.size(20.dp))
                    }
                }
                Text("Nivel ${auth.userLevel}  •  💎 ${auth.diamonds} Diamantes" + if (auth.isMainAdmin) "  •  ADMIN PRINCIPAL" else "", color = cyan, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text(auth.name.ifBlank { auth.displayId }, color = Color.White, fontWeight = FontWeight.Medium)
                Text(auth.email, color = Color(0xFFCBD5E1), fontSize = 12.sp)
                val planLabel = if (auth.isMainAdmin) "Administrador" else license.activeTier.displayName
                val planStatus = if (auth.isMainAdmin || license.isUnlocked) "Activo" else "Sin acceso vigente"
                Column(
                    Modifier.fillMaxWidth().background(Color(0xFF192033), RoundedCornerShape(12.dp)).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Text("Mi membresía", color = Color(0xFFCBD5E1), fontSize = 12.sp)
                    Text("$planLabel · $planStatus", color = Color.White, fontWeight = FontWeight.Bold)
                    if (!auth.isMainAdmin && license.expiresAtMs > 0L && license.expiresAtMs < Long.MAX_VALUE) {
                        val expiry = java.text.DateFormat.getDateTimeInstance().format(java.util.Date(license.expiresAtMs))
                        Text("Vence: $expiry", color = Color(0xFFCBD5E1), fontSize = 12.sp)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("Órdenes registradas", color = Color(0xFFCBD5E1), fontSize = 11.sp)
                            Text(auth.acceptedOrders.toString(), color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                        }
                        Column(Modifier.weight(1f)) {
                            Text("XP acumulada", color = Color(0xFFCBD5E1), fontSize = 11.sp)
                            Text(auth.xpPoints.toString(), color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Text("Versión ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", color = Color(0xFFCBD5E1), fontSize = 11.sp)
                TextButton(onClick = { showDeviceId = !showDeviceId }) {
                    Text(if (showDeviceId) "Ocultar ID de dispositivo" else "Mostrar ID de dispositivo", color = accent)
                }
                if (showDeviceId) {
                    Text(auth.deviceId, color = Color(0xFFCBD5E1), fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("Información de soporte",
                            "DashPilotAuto ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · ID: ${auth.displayId}"))
                        Toast.makeText(context, "Información de soporte copiada", Toast.LENGTH_SHORT).show()
                    },
                    border = BorderStroke(1.dp, accent),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = accent),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Copiar información de soporte") }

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
                        val nextGoal = if (auth.referralCount < 5) 5 else 10
                        val refProg = (auth.referralCount.toFloat() / nextGoal.toFloat()).coerceIn(0f, 1f)
                        Text(
                            text = if (auth.isAmbassador) "🏆 Insignia EMBAJADOR desbloqueada (+1 mes ganado)"
                            else "Escalera de Premios: 5 inv = +1 semana • 10 inv = +1 mes + Embajador",
                            color = if (auth.isAmbassador) Color(0xFFFACC15) else Color(0xFF94A3B8),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        LinearProgressIndicator(
                            progress = { refProg },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)),
                            color = if (auth.isAmbassador) Color(0xFFFACC15) else accent,
                            trackColor = Color(0xFF1E293B)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.8f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = accent),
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
                                    val msg = Uri.encode("Descarga DashPilotAuto PRO aquí: https://github.com/dashpilotauto/DashPilotAuto/releases/latest\n\nUsa mi código ${auth.referralCode} al registrarte y gana +${cfg.referralRewardHours} horas gratis.")
                                    val share = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, Uri.decode(msg))
                                    }
                                    runCatching { context.startActivity(Intent.createChooser(share, "Compartir invitación")) }
                                        .onFailure { Toast.makeText(context, "No se pudo abrir el menú Compartir.", Toast.LENGTH_SHORT).show() }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = brandRed, contentColor = Color.White),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Invitar", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
                OutlinedButton(
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.8f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = accent),
                    onClick = { showEditProfileDialog = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, tint = cyan, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Editar Perfil y Contraseña", color = cyan, fontWeight = FontWeight.Bold)
                }
                if (showEditProfileDialog) {
                    EditProfileDialog(
                        auth = auth,
                        onDismiss = { showEditProfileDialog = false }
                    )
                }
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            AuthManager.syncProfileInBackground(context)
                            LicenseManager.refreshFromServer(context)
                            AuthManager.fetchAppConfig(context)
                        },
                        enabled = !license.isLoading,
                        colors = ButtonDefaults.buttonColors(containerColor = brandRed, contentColor = Color.White),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (license.isLoading) "Verificando..." else "Sincronizar", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    var showLogoutConfirm by remember { mutableStateOf(false) }
                    if (showLogoutConfirm) {
                        AlertDialog(
                            onDismissRequest = { showLogoutConfirm = false },
                            title = { Text("¿Cerrar sesión?") },
                            text = { Text("Tendrás que iniciar sesión nuevamente para usar DashPilotAuto.") },
                            confirmButton = {
                                TextButton(onClick = {
                                    showLogoutConfirm = false
                                    AuthManager.logout(context)
                                }) { Text("Cerrar sesión", color = Color(0xFFF87171)) }
                            },
                            dismissButton = {
                                TextButton(onClick = { showLogoutConfirm = false }) { Text("Cancelar") }
                            }
                        )
                    }
                    OutlinedButton(
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.8f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = accent),
                        onClick = { showLogoutConfirm = true },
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
                        containerColor = if (!isRegisterMode) brandRed else Color(0xFF25151D)
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        "Iniciar Sesión",
                        color = if (!isRegisterMode) Color.White else Color(0xFF94A3B8),
                        fontWeight = FontWeight.Bold
                    )
                }
                Button(
                    onClick = { isRegisterMode = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isRegisterMode) brandRed else Color(0xFF25151D)
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        "Crear Cuenta",
                        color = if (isRegisterMode) Color.White else Color(0xFF94A3B8),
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
                            value = usernameInput,
                            onValueChange = { usernameInput = it.uppercase().replace(" ", "") },
                            label = { Text("ID de Usuario (ej. DP-1050, opcional)") },
                            leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null, tint = accent) },
                            colors = fieldColors,
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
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
                            label = { Text("Teléfono válido (10+ dígitos)") },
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
                    label = { Text(if (isRegisterMode) "Correo electrónico" else "ID de Usuario o Correo") },
                    leadingIcon = { Icon(Icons.Rounded.Email, contentDescription = null, tint = cyan) },
                    colors = fieldColors,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(if (isRegisterMode) "Contraseña (8+, 1 Mayús, 1 Núm)" else "Contraseña") },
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

                AnimatedVisibility(visible = !isRegisterMode) {
                    OutlinedTextField(value = secondFactor, onValueChange = { secondFactor = it.take(40) },
                        label = { Text("Código de segundo factor (si está activo)") },
                        colors = fieldColors, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        visualTransformation = PasswordVisualTransformation())
                }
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
                            AuthManager.register(context, usernameInput, email, password, name, phone, referralInput)
                        } else {
                            AuthManager.login(context, email, password, secondFactor)
                        }
                    },
                    enabled = !auth.isLoading && email.isNotBlank() && password.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = brandRed, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    if (auth.isLoading) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                    } else {
                        Text(
                            text = if (isRegisterMode) "Crear cuenta y continuar" else "Entrar a DashPilotAuto",
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp
                        )
                    }
                }
            }
        }

        if (!auth.isLoggedIn && !isRegisterMode) {
            TextButton(onClick = { showResetDialog = true }) {
                Text("¿Olvidaste tu contraseña? Recupérala aquí", color = cyan, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }

        if (showResetDialog) {
            PasswordResetDialog(
                initialId = email,
                onDismiss = { showResetDialog = false }
            )
        }

        // Botón de soporte directo por WhatsApp (+16826831558)
        OutlinedButton(
            border = BorderStroke(1.dp, accent.copy(alpha = 0.8f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = accent),
            onClick = {
                val msg = Uri.encode("Hola, necesito ayuda con mi cuenta en DashPilotAuto PRO.")
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/16826831558?text=$msg"))) }
                    .onFailure { Toast.makeText(context, "No se pudo abrir el enlace de soporte.", Toast.LENGTH_SHORT).show() }
            },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Icon(Icons.Rounded.SupportAgent, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("¿Problemas? Soporte directo WhatsApp", color = accent, fontWeight = FontWeight.Bold)
        }

        auth.error?.let {
            Text(text = it, color = Color(0xFFF87171), fontSize = 13.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
        }
        auth.successMessage?.let {
            Text(text = it, color = accent, fontSize = 13.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
        }
    }
}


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

    Column(modifier = Modifier.fillMaxWidth()) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF0A1222))
            .statusBarsPadding()
            .border(1.dp, accent.copy(alpha = 0.35f))
            .padding(horizontal = 12.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = auth.displayId,
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.sp
                )
                if (auth.isVerified) {
                    Icon(Icons.Rounded.Verified, contentDescription = "Verificado", tint = Color(0xFF38BDF8), modifier = Modifier.size(14.dp))
                }
            }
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
    if (!isUnlimited && remainingMs in 1L..7_200_000L) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF451A03))
                .padding(horizontal = 12.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "⚠️ Tu membresía vence pronto ($timeText). Renueva en Ajustes → Pagos PRO.",
                color = Color(0xFFFCD34D),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
}


@Composable
private fun PasswordResetDialog(initialId: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var identifier by remember { mutableStateOf(initialId) }
    var otpCode by remember { mutableStateOf("") }
    var newPass by remember { mutableStateOf("") }
    var stepTwo by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    var isErr by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = Color(0xFF0F172A),
        titleContentColor = Color(0xFFFCA5A5),
        textContentColor = Color.White,
        title = { Text("Recuperar contraseña", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (!stepTwo) "Ingresa tu ID de usuario o correo para generar un código de 6 dígitos."
                    else "Pide tu código por WhatsApp al soporte e ingrésalo junto a tu nueva contraseña.",
                    color = Color(0xFFCBD5E1),
                    fontSize = 13.sp
                )
                OutlinedTextField(
                    value = identifier,
                    onValueChange = { identifier = it },
                    label = { Text("ID de Usuario o Correo") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (stepTwo) {
                    OutlinedTextField(
                        value = otpCode,
                        onValueChange = { if (it.length <= 6) otpCode = it.filter { c -> c.isDigit() } },
                        label = { Text("Código de 6 dígitos (OTP)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newPass,
                        onValueChange = { newPass = it },
                        label = { Text("Nueva contraseña (8+, 1 Mayús, 1 Núm)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = {
                            val txt = Uri.encode("Hola, solicité un código de recuperación de contraseña para mi cuenta: $identifier")
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/16826831558?text=$txt")))
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Pedir código por WhatsApp", color = Color(0xFFF87171), fontWeight = FontWeight.Bold)
                    }
                }
                if (msg.isNotBlank()) {
                    Text(msg, color = if (isErr) Color(0xFFF87171) else Color(0xFF22C55E), fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !busy && identifier.isNotBlank() && (!stepTwo || (otpCode.length == 6 && newPass.isNotBlank())),
                onClick = {
                    busy = true
                    if (!stepTwo) {
                        AuthManager.requestPasswordReset(identifier) { ok, res ->
                            busy = false
                            isErr = !ok
                            msg = res
                            if (ok) stepTwo = true
                        }
                    } else {
                        AuthManager.confirmPasswordReset(identifier, otpCode, newPass) { ok, res ->
                            busy = false
                            isErr = !ok
                            msg = res
                            if (ok) onDismiss()
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB91C1C), contentColor = Color.White)
            ) {
                Text(if (!stepTwo) "Generar código" else "Cambiar contraseña", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text("Cerrar", color = Color(0xFF94A3B8))
            }
        }
    )
}


@Composable
private fun EditProfileDialog(auth: AuthUiState, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(auth.name) }
    var phone by remember { mutableStateOf(auth.phone) }
    var curPass by remember { mutableStateOf("") }
    var newPass by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var isErr by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = Color(0xFF0F172A),
        titleContentColor = Color(0xFFFCA5A5),
        textContentColor = Color.White,
        title = { Text("Editar Perfil (${auth.displayId})", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nombre o apodo") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Teléfono (10+ dígitos)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = curPass,
                    onValueChange = { curPass = it },
                    label = { Text("Contraseña actual (requerida)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = newPass,
                    onValueChange = { newPass = it },
                    label = { Text("Nueva contraseña (opcional)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (msg.isNotBlank()) {
                    Text(msg, color = if (isErr) Color(0xFFF87171) else Color(0xFF22C55E), fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !busy && curPass.isNotBlank(),
                onClick = {
                    busy = true
                    AuthManager.updateProfile(context, name, phone, curPass, newPass) { ok, res ->
                        busy = false
                        isErr = !ok
                        msg = res
                        if (ok) onDismiss()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB91C1C), contentColor = Color.White)
            ) {
                Text("Guardar", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text("Cancelar", color = Color(0xFF94A3B8))
            }
        }
    )
}
