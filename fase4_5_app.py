from pathlib import Path

billing = Path("app/src/main/java/com/dashpilotauto/app/billing")

# 1. AuthManager.kt: agregar phone, isAmbassador y updateProfile()
am_path = billing / "AuthManager.kt"
s_am = am_path.read_text(encoding="utf-8")

if "val isAmbassador: Boolean" not in s_am:
    s_am = s_am.replace(
        'val name: String = "",',
        'val name: String = "",\n    val phone: String = "",',
        1
    )
    s_am = s_am.replace(
        'val displayId: String get() = username.ifBlank { "DP-USER" }',
        'val displayId: String get() = username.ifBlank { "DP-USER" }\n    val isAmbassador: Boolean get() = referralCount >= 10',
        1
    )

if "fun updateProfile(" not in s_am:
    upd_fn = '''
    fun updateProfile(
        context: Context,
        name: String,
        phone: String,
        currentPassword: String,
        newPassword: String,
        onResult: (Boolean, String) -> Unit
    ) {
        val cur = _state.value
        scope.launch {
            runCatching {
                val payload = JSONObject().apply {
                    put("username", cur.username)
                    put("email", cur.email)
                    put("name", name.trim())
                    put("phone", phone.trim())
                    put("currentPassword", currentPassword)
                    put("newPassword", newPassword)
                }
                postJson("$BACKEND_BASE_URL/update-profile", payload)
            }.onSuccess { (code, body) ->
                val json = runCatching { JSONObject(body) }.getOrNull()
                if (code in 200..299 && json?.optBoolean("ok") == true) {
                    val newName = json.optString("name", name.trim())
                    val newPhone = json.optString("phone", phone.trim())
                    _state.value = _state.value.copy(name = newName, phone = newPhone)
                    syncProfileInBackground(context)
                    onResult(true, json.optString("message", "Perfil actualizado."))
                } else {
                    onResult(false, json?.optString("error").orEmpty().ifBlank { "Error HTTP $code" })
                }
            }.onFailure { e ->
                onResult(false, "Sin conexión: ${e.message}")
            }
        }
    }
'''
    s_am = s_am.replace("    fun logout(context: Context) {", upd_fn + "\n    fun logout(context: Context) {", 1)

am_path.write_text(s_am, encoding="utf-8")
print("✅ AuthManager.kt actualizado con Fase 4 y Fase 5 (Embajador y Editar Perfil).")

# 2. AuthScreen.kt: Escalera de Referidos + Link inteligente + Botón y Diálogo Editar Perfil
as_path = billing / "AuthScreen.kt"
s_as = as_path.read_text(encoding="utf-8")

if "import androidx.compose.material3.LinearProgressIndicator" not in s_as:
    s_as = s_as.replace(
        "import androidx.compose.material3.CircularProgressIndicator",
        "import androidx.compose.material3.CircularProgressIndicator\nimport androidx.compose.material3.LinearProgressIndicator",
        1
    )
if "import androidx.compose.material.icons.rounded.Edit" not in s_as:
    s_as = s_as.replace(
        "import androidx.compose.material.icons.rounded.Email",
        "import androidx.compose.material.icons.rounded.Edit\nimport androidx.compose.material.icons.rounded.Email",
        1
    )

# Agregar estado showEditProfileDialog
if "showEditProfileDialog" not in s_as:
    s_as = s_as.replace(
        "var showResetDialog by remember { mutableStateOf(false) }",
        "var showResetDialog by remember { mutableStateOf(false) }\n    var showEditProfileDialog by remember { mutableStateOf(false) }",
        1
    )

# Mejorar el mensaje de WhatsApp con enlace directo de descarga del APK
s_as = s_as.replace(
    'val msg = Uri.encode("Usa mi código ${auth.referralCode} en DashPilotAuto PRO y gana +${cfg.referralRewardHours} horas gratis al registrarte.")',
    'val msg = Uri.encode("Descarga DashPilotAuto PRO aquí: https://github.com/dashpilotauto/DashPilotAuto/releases/latest\\n\\nUsa mi código ${auth.referralCode} al registrarte y gana +${cfg.referralRewardHours} horas gratis.")',
    1
)

# Agregar Escalera de Referidos + Botón Editar Perfil dentro de la tarjeta de Cuenta Activa
if "Escalera de Premios" not in s_as:
    ladder_and_edit = '''                        val nextGoal = if (auth.referralCount < 5) 5 else 10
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
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {'''
    s_as = s_as.replace(
        '                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {',
        ladder_and_edit,
        1
    )

    # Botón Editar Perfil antes de Sincronizar / Cerrar sesión
    s_as = s_as.replace(
        '                Spacer(Modifier.height(6.dp))\n                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {',
        '''                Spacer(Modifier.height(4.dp))
                OutlinedButton(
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
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {''',
        1
    )

    edit_dialog = '''

@Composable
private fun EditProfileDialog(auth: AuthUiState, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(auth.name) }
    var phone by remember { mutableStateOf(auth.phone) }
    var curPass by remember { mutableStateOf("") }
    var newPass by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var isErr by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF0F172A),
        titleContentColor = Color(0xFF38BDF8),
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
                    label = { Text("Contraseña actual (solo si cambias)") },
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
                onClick = {
                    AuthManager.updateProfile(context, name, phone, curPass, newPass) { ok, res ->
                        isErr = !ok
                        msg = res
                        if (ok) onDismiss()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22C55E))
            ) {
                Text("Guardar", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar", color = Color(0xFF94A3B8))
            }
        }
    )
}
'''
    s_as = s_as + edit_dialog
    as_path.write_text(s_as, encoding="utf-8")
    print("✅ AuthScreen.kt actualizado con Escalera de Referidos, Link inteligente y Editar Perfil.")
