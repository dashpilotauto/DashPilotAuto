from pathlib import Path

billing = Path("app/src/main/java/com/dashpilotauto/app/billing")

# 1. Actualizar AuthManager.kt (sessionToken, isVerified, requestPasswordReset, confirmPasswordReset)
am_path = billing / "AuthManager.kt"
s_am = am_path.read_text(encoding="utf-8")

if "val isVerified: Boolean = false" not in s_am:
    s_am = s_am.replace(
        'val role: String = "user",',
        'val role: String = "user",\n    val isVerified: Boolean = false,\n    val sessionToken: String = "",',
        1
    )
    s_am = s_am.replace(
        'val role = prefs.getString("role", "user") ?: "user"',
        'val role = prefs.getString("role", "user") ?: "user"\n        val isVerified = prefs.getBoolean("isVerified", false)\n        val sessionToken = prefs.getString("sessionToken", "") ?: ""',
        1
    )
    s_am = s_am.replace(
        'role = role,\n            deviceId = devId,',
        'role = role,\n            isVerified = isVerified,\n            sessionToken = sessionToken,\n            deviceId = devId,',
        1
    )

# Enviar sessionToken en syncProfileInBackground y detectar sessionReplaced
s_am = s_am.replace(
    'val q = "username=${java.net.URLEncoder.encode(cur.username, "UTF-8")}&email=${java.net.URLEncoder.encode(cur.email, "UTF-8")}&deviceId=${java.net.URLEncoder.encode(cur.deviceId, "UTF-8")}"',
    'val q = "username=${java.net.URLEncoder.encode(cur.username, "UTF-8")}&email=${java.net.URLEncoder.encode(cur.email, "UTF-8")}&deviceId=${java.net.URLEncoder.encode(cur.deviceId, "UTF-8")}&sessionToken=${java.net.URLEncoder.encode(cur.sessionToken, "UTF-8")}"',
    1
)
s_am = s_am.replace(
    'if (code == 404) {\n                    logout(context)\n                    return@runCatching\n                }',
    'if (code == 401 && body.contains("sessionReplaced")) {\n                    logout(context)\n                    _state.value = _state.value.copy(error = "Sesión cerrada: tu cuenta se abrió en otro dispositivo.")\n                    return@runCatching\n                }\n                if (code == 404) {\n                    logout(context)\n                    return@runCatching\n                }',
    1
)
s_am = s_am.replace(
    'val role = json.optString("role", cur.role)',
    'val role = json.optString("role", cur.role)\n                val isVer = json.optBoolean("isVerified", cur.isVerified)',
    1
)
s_am = s_am.replace(
    'saveSession(context, assignedUser, savedEmail, savedName, role, myCode, rank, level, diamonds)',
    'saveSession(context, assignedUser, savedEmail, savedName, role, myCode, rank, level, diamonds, isVer, cur.sessionToken)',
    1
)
s_am = s_am.replace(
    'role = role,\n                    referralCode = myCode,',
    'role = role,\n                    isVerified = isVer,\n                    referralCode = myCode,',
    1
)

# Guardar sessionToken e isVerified en register y login
s_am = s_am.replace(
    'val role = json.optString("role", "user")\n                    val refApplied = json.optBoolean("referredApplied", false)\n                    saveSession(context, assignedUser, cleanEmail, name.trim(), role, myCode, "Bronce I", 1, 0)',
    'val role = json.optString("role", "user")\n                    val token = json.optString("sessionToken", "")\n                    val refApplied = json.optBoolean("referredApplied", false)\n                    saveSession(context, assignedUser, cleanEmail, name.trim(), role, myCode, "Bronce I", 1, 0, false, token)',
    1
)
s_am = s_am.replace(
    'role = role,\n                        deviceId = devId,\n                        referralCode = myCode,\n                        rankTier = "Bronce I",',
    'role = role,\n                        isVerified = false,\n                        sessionToken = token,\n                        deviceId = devId,\n                        referralCode = myCode,\n                        rankTier = "Bronce I",',
    1
)

s_am = s_am.replace(
    'val role = json.optString("role", "user")\n                    val myCode = json.optString("referralCode", "")\n                    val rank = json.optString("rankTier", "Bronce I")\n                    val level = json.optInt("userLevel", 1)\n                    val diamonds = json.optInt("diamonds", 0)\n                    saveSession(context, assignedUser, savedEmail, savedName, role, myCode, rank, level, diamonds)',
    'val role = json.optString("role", "user")\n                    val isVer = json.optBoolean("isVerified", false)\n                    val token = json.optString("sessionToken", "")\n                    val myCode = json.optString("referralCode", "")\n                    val rank = json.optString("rankTier", "Bronce I")\n                    val level = json.optInt("userLevel", 1)\n                    val diamonds = json.optInt("diamonds", 0)\n                    saveSession(context, assignedUser, savedEmail, savedName, role, myCode, rank, level, diamonds, isVer, token)',
    1
)
s_am = s_am.replace(
    'role = role,\n                        deviceId = devId,\n                        referralCode = myCode,\n                        referralCount = json.optInt("referralCount", 0),',
    'role = role,\n                        isVerified = isVer,\n                        sessionToken = token,\n                        deviceId = devId,\n                        referralCode = myCode,\n                        referralCount = json.optInt("referralCount", 0),',
    1
)

# Actualizar firma de saveSession y logout
s_am = s_am.replace(
    '        userLevel: Int,\n        diamonds: Int\n    ) {',
    '        userLevel: Int,\n        diamonds: Int,\n        isVerified: Boolean = false,\n        sessionToken: String = ""\n    ) {',
    1
)
s_am = s_am.replace(
    '.putInt("diamonds", diamonds)\n            .apply()',
    '.putInt("diamonds", diamonds)\n            .putBoolean("isVerified", isVerified)\n            .putString("sessionToken", sessionToken)\n            .apply()',
    1
)
s_am = s_am.replace(
    '.remove("diamonds")\n            .apply()',
    '.remove("diamonds")\n            .remove("isVerified")\n            .remove("sessionToken")\n            .apply()',
    1
)

# Agregar métodos requestPasswordReset y confirmPasswordReset
if "fun requestPasswordReset(" not in s_am:
    reset_fns = '''
    fun requestPasswordReset(identifier: String, onResult: (Boolean, String) -> Unit) {
        scope.launch {
            runCatching {
                val payload = JSONObject().apply { put("identifier", identifier.trim()) }
                postJson("$BACKEND_BASE_URL/request-reset", payload)
            }.onSuccess { (code, body) ->
                val json = runCatching { JSONObject(body) }.getOrNull()
                if (code in 200..299 && json?.optBoolean("ok") == true) {
                    onResult(true, json.optString("message", "Código generado."))
                } else {
                    onResult(false, json?.optString("error").orEmpty().ifBlank { "Error HTTP $code" })
                }
            }.onFailure { e ->
                onResult(false, "Sin conexión: ${e.message}")
            }
        }
    }

    fun confirmPasswordReset(identifier: String, otp: String, newPassword: String, onResult: (Boolean, String) -> Unit) {
        scope.launch {
            runCatching {
                val payload = JSONObject().apply {
                    put("identifier", identifier.trim())
                    put("code", otp.trim())
                    put("newPassword", newPassword)
                }
                postJson("$BACKEND_BASE_URL/confirm-reset", payload)
            }.onSuccess { (code, body) ->
                val json = runCatching { JSONObject(body) }.getOrNull()
                if (code in 200..299 && json?.optBoolean("ok") == true) {
                    onResult(true, json.optString("message", "Contraseña actualizada."))
                } else {
                    onResult(false, json?.optString("error").orEmpty().ifBlank { "Error HTTP $code" })
                }
            }.onFailure { e ->
                onResult(false, "Sin conexión: ${e.message}")
            }
        }
    }
'''
    s_am = s_am.replace("    fun logout(context: Context) {", reset_fns + "\n    fun logout(context: Context) {", 1)

am_path.write_text(s_am, encoding="utf-8")
print("✅ AuthManager.kt actualizado con Fase 1 (Dispositivo único, Verificado y OTP).")

# 2. Actualizar AuthScreen.kt (Insignia Azul en Perfil + Cabecera + Diálogo ¿Olvidaste tu contraseña?)
as_path = billing / "AuthScreen.kt"
s_as = as_path.read_text(encoding="utf-8")

if "Icons.Rounded.Verified" not in s_as:
    s_as = s_as.replace(
        "import androidx.compose.material.icons.rounded.SupportAgent",
        "import androidx.compose.material.icons.rounded.SupportAgent\nimport androidx.compose.material.icons.rounded.Verified",
        1
    )

# Insignia azul en el perfil
s_as = s_as.replace(
    'Text("ID de Usuario: ${auth.displayId}", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)',
    'Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {\n'
    '                    Text("ID de Usuario: ${auth.displayId}", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)\n'
    '                    if (auth.isVerified) {\n'
    '                        Icon(Icons.Rounded.Verified, contentDescription = "Verificado", tint = Color(0xFF38BDF8), modifier = Modifier.size(20.dp))\n'
    '                    }\n'
    '                }',
    1
)

# Insignia azul en MembershipCountdownHeader
s_as = s_as.replace(
    '''            Text(
                text = auth.displayId,
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 13.sp
            )''',
    '''            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = auth.displayId,
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.sp
                )
                if (auth.isVerified) {
                    Icon(Icons.Rounded.Verified, contentDescription = "Verificado", tint = Color(0xFF38BDF8), modifier = Modifier.size(14.dp))
                }
            }''',
    1
)

# Botón "¿Olvidaste tu contraseña?" y diálogo OTP en AuthScreen
if "showResetDialog" not in s_as:
    s_as = s_as.replace(
        'var copiedNotice by remember { mutableStateOf(false) }',
        'var copiedNotice by remember { mutableStateOf(false) }\n    var showResetDialog by remember { mutableStateOf(false) }',
        1
    )
    s_as = s_as.replace(
        '        // Botón de soporte directo por WhatsApp (+16826831558)',
        '''        if (!auth.isLoggedIn && !isRegisterMode) {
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

        // Botón de soporte directo por WhatsApp (+16826831558)''',
        1
    )

    reset_dialog = '''

@Composable
private fun PasswordResetDialog(initialId: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var identifier by remember { mutableStateOf(initialId) }
    var otpCode by remember { mutableStateOf("") }
    var newPass by remember { mutableStateOf("") }
    var stepTwo by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    var isErr by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF0F172A),
        titleContentColor = Color(0xFF38BDF8),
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
                        Text("Pedir código por WhatsApp", color = Color(0xFF25D366), fontWeight = FontWeight.Bold)
                    }
                }
                if (msg.isNotBlank()) {
                    Text(msg, color = if (isErr) Color(0xFFF87171) else Color(0xFF22C55E), fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (!stepTwo) {
                        AuthManager.requestPasswordReset(identifier) { ok, res ->
                            isErr = !ok
                            msg = res
                            if (ok) stepTwo = true
                        }
                    } else {
                        AuthManager.confirmPasswordReset(identifier, otpCode, newPass) { ok, res ->
                            isErr = !ok
                            msg = res
                            if (ok) onDismiss()
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22C55E))
            ) {
                Text(if (!stepTwo) "Generar código" else "Cambiar contraseña", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar", color = Color(0xFF94A3B8))
            }
        }
    )
}
'''
    s_as = s_as + reset_dialog

as_path.write_text(s_as, encoding="utf-8")
print("✅ AuthScreen.kt actualizado con Insignia Azul y diálogo de recuperación OTP.")
