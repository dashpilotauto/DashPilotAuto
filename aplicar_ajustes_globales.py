from pathlib import Path
import re

base = Path("app/src/main/java/com/dashpilotauto/app")
billing = base / "billing"

# 1. AuthManager.kt: agregar syncProfileInBackground() + validaciones cliente
am_path = billing / "AuthManager.kt"
s_am = am_path.read_text(encoding="utf-8")

if "fun syncProfileInBackground(" not in s_am:
    sync_fn = '''
    fun syncProfileInBackground(context: Context) {
        val cur = _state.value
        if (!cur.isLoggedIn) return
        scope.launch {
            runCatching {
                val q = "username=${java.net.URLEncoder.encode(cur.username, "UTF-8")}&email=${java.net.URLEncoder.encode(cur.email, "UTF-8")}&deviceId=${java.net.URLEncoder.encode(cur.deviceId, "UTF-8")}"
                val conn = (URL("$BACKEND_BASE_URL/sync-profile?$q").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8000
                    readTimeout = 10000
                }
                val code = conn.responseCode
                val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                conn.disconnect()
                if (code == 404) {
                    logout(context)
                    return@runCatching
                }
                if (code !in 200..299) return@runCatching
                val json = JSONObject(body)
                if (!json.optBoolean("ok", false)) return@runCatching

                val isBlocked = json.optBoolean("isBlocked", false)
                val blockedUntil = json.optLong("blockedUntilMs", 0L)
                if (isBlocked || blockedUntil > System.currentTimeMillis()) {
                    logout(context)
                    _state.value = _state.value.copy(
                        error = if (isBlocked) "Tu cuenta fue suspendida por el administrador." else "Tu cuenta fue bloqueada temporalmente."
                    )
                    return@runCatching
                }

                val assignedUser = json.optString("username", cur.username)
                val savedEmail = json.optString("email", cur.email)
                val savedName = json.optString("name", cur.name)
                val role = json.optString("role", cur.role)
                val myCode = json.optString("referralCode", cur.referralCode)
                val rank = json.optString("rankTier", cur.rankTier)
                val level = json.optInt("userLevel", cur.userLevel)
                val diamonds = json.optInt("diamonds", cur.diamonds)

                saveSession(context, assignedUser, savedEmail, savedName, role, myCode, rank, level, diamonds)
                _state.value = cur.copy(
                    username = assignedUser,
                    email = savedEmail,
                    name = savedName,
                    role = role,
                    referralCode = myCode,
                    referralCount = json.optInt("referralCount", cur.referralCount),
                    totalEarnings = json.optDouble("totalEarnings", cur.totalEarnings),
                    acceptedOrders = json.optInt("acceptedOrders", cur.acceptedOrders),
                    xpPoints = json.optInt("xpPoints", cur.xpPoints),
                    userLevel = level,
                    diamonds = diamonds,
                    rankTier = rank
                )
            }
        }
    }
'''
    s_am = s_am.replace("    fun dismissAnnouncement(", sync_fn + "\n    fun dismissAnnouncement(", 1)

# Reforzar validación local en register()
s_am = s_am.replace(
    'if (password.length < 6) {\n            _state.value = _state.value.copy(error = "La contraseña debe tener al menos 6 caracteres.", successMessage = null)\n            return\n        }',
    'val digits = phone.filter { it.isDigit() }\n        if (digits.length < 10) {\n            _state.value = _state.value.copy(error = "Ingresa un número de teléfono válido (mínimo 10 dígitos).", successMessage = null)\n            return\n        }\n        if (password.length < 8 || !password.any { it.isUpperCase() } || !password.any { it.isDigit() }) {\n            _state.value = _state.value.copy(error = "Contraseña: mínimo 8 caracteres, 1 mayúscula y 1 número.", successMessage = null)\n            return\n        }',
    1
)
am_path.write_text(s_am, encoding="utf-8")
print("✅ AuthManager.kt actualizado con sincronización en vivo y validaciones estrictas.")

# 2. AuthScreen.kt: agregar systemBarsPadding() y marcar teléfono obligatorio + reglas de contraseña
as_path = billing / "AuthScreen.kt"
s_as = as_path.read_text(encoding="utf-8")
if "import androidx.compose.foundation.layout.navigationBarsPadding" not in s_as:
    s_as = s_as.replace(
        "import androidx.compose.foundation.layout.statusBarsPadding",
        "import androidx.compose.foundation.layout.statusBarsPadding\nimport androidx.compose.foundation.layout.navigationBarsPadding",
        1
    )
s_as = s_as.replace(
    ".then(if (scrollable) Modifier.fillMaxSize().background(bgBrush).verticalScroll(rememberScrollState()) else Modifier)",
    ".then(if (scrollable) Modifier.fillMaxSize().background(bgBrush).statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()) else Modifier)",
    1
)
s_as = s_as.replace('label = { Text("Teléfono (opcional)") }', 'label = { Text("Teléfono válido (10+ dígitos)") }')
s_as = s_as.replace('label = { Text("Contraseña") }', 'label = { Text(if (isRegisterMode) "Contraseña (8+, 1 Mayús, 1 Núm)" else "Contraseña") }')
as_path.write_text(s_as, encoding="utf-8")
print("✅ AuthScreen.kt actualizado con márgenes seguros (statusBars + navigationBars) y etiquetas de validación.")

# 3. DashPilotScreen.kt: sincronización en segundo plano cada 15s (perfil + licencia + anuncios) + navigationBarsPadding()
sc_path = base / "ui/DashPilotScreen.kt"
s_sc = sc_path.read_text(encoding="utf-8")

s_sc = s_sc.replace(
    '''            if (tickCount % 6 == 0) {
                com.dashpilotauto.app.billing.AuthManager.fetchAppConfig(context)
            }''',
    '''            if (tickCount % 3 == 0) {
                com.dashpilotauto.app.billing.AuthManager.syncProfileInBackground(context)
                com.dashpilotauto.app.billing.LicenseManager.refreshFromServer(context)
                com.dashpilotauto.app.billing.AuthManager.fetchAppConfig(context)
            }''',
    1
)
sc_path.write_text(s_sc, encoding="utf-8")
print("✅ Sincronización en segundo plano cada 15s activada en DashPilotScreen.kt.")

# 4. Ocultar controles locales de Admin dentro de la pestaña Niveles/Diamantes (Gamification)
for kt in (base / "ui").glob("*Gamif*.kt"):
    txt = kt.read_text(encoding="utf-8")
    if "isAdminMode" in txt or "Modo Admin" in txt or "Panel Admin" in txt:
        txt = re.sub(r'var\s+isAdminMode\s+by\s+remember\s*\{\s*mutableStateOf\([^)]*\)\s*\}', 'val isAdminMode = false', txt)
        kt.write_text(txt, encoding="utf-8")
        print(f"✅ Modo Admin local desactivado en {kt.name} (ahora se controla 100% desde /admin).")
