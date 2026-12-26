from pathlib import Path
import re

root = Path.cwd()
base = root / "app/src/main/java/com/dashpilotauto/app"
billing = base / "billing"

# 1. Agregar botón de ayuda por WhatsApp (+16826831558) en AuthScreen.kt
auth_path = billing / "AuthScreen.kt"
s_auth = auth_path.read_text(encoding="utf-8")

if "16826831558" not in s_auth:
    s_auth = s_auth.replace(
        "import androidx.compose.ui.unit.sp",
        "import android.content.Intent\nimport android.net.Uri\nimport androidx.compose.ui.unit.sp",
        1
    )
    wa_block = '''
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = {
                val msg = Uri.encode("Hola, necesito ayuda con mi cuenta en DashPilotAuto.")
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/16826831558?text=$msg"))
                context.startActivity(intent)
            },
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Text("¿Problemas? Ayuda por WhatsApp", color = Color(0xFF25D366), fontWeight = FontWeight.Bold)
        }
'''
    s_auth = s_auth.replace('        auth.error?.let {', wa_block + '\n        auth.error?.let {', 1)
    auth_path.write_text(s_auth, encoding="utf-8")
    print("✅ Botón de ayuda por WhatsApp (+16826831558) agregado a AuthScreen.kt.")

# 2. Agregar checkoutUrl en StateFlow + verificador de expiración en tiempo real en LicenseManager.kt
lm_path = billing / "LicenseManager.kt"
s_lm = lm_path.read_text(encoding="utf-8")

if "val inAppCheckoutUrl:" not in s_lm:
    s_lm = s_lm.replace(
        "val plans: StateFlow<List<BillingPlanOption>> = _plans.asStateFlow()",
        "val plans: StateFlow<List<BillingPlanOption>> = _plans.asStateFlow()\n"
        "    private val _inAppCheckoutUrl = MutableStateFlow<String?>(null)\n"
        "    val inAppCheckoutUrl: StateFlow<String?> = _inAppCheckoutUrl.asStateFlow()\n"
        "    fun clearInAppCheckoutUrl() { _inAppCheckoutUrl.value = null }",
        1
    )

# Redirigir la apertura del checkout al WebView interno en lugar del navegador externo
if "Intent(Intent.ACTION_VIEW, Uri.parse(checkoutUrl))" in s_lm:
    s_lm = s_lm.replace(
        "val intent = Intent(Intent.ACTION_VIEW, Uri.parse(checkoutUrl)).apply {\n"
        "                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)\n"
        "                    }\n"
        "                    context.startActivity(intent)",
        "_inAppCheckoutUrl.value = checkoutUrl"
    )
    # Respaldo por si tiene formato distinto
    s_lm = re.sub(
        r'context\.startActivity\(Intent\(Intent\.ACTION_VIEW,\s*Uri\.parse\(checkoutUrl\)\)[^)]*\)',
        '_inAppCheckoutUrl.value = checkoutUrl',
        s_lm
    )

# Agregar método checkExpirationTick() para bloquear al instante cuando termine el contador
if "fun checkExpirationTick()" not in s_lm:
    tick_fn = '''
    fun checkExpirationTick() {
        val cur = _state.value
        if (cur.isOwner) return
        if (cur.isUnlocked && cur.expiresAtMs > 0L && System.currentTimeMillis() >= cur.expiresAtMs) {
            _state.value = cur.copy(
                isUnlocked = false,
                tier = LicenseTier.NONE,
                isTrial = false,
                trialUsed = true,
                statusMessage = "Tu membresía o prueba gratuita ha expirado. Elige un plan para continuar."
            )
        }
    }
'''
    s_lm = s_lm.replace("    fun initAndSync(context: Context) {", tick_fn + "\n    fun initAndSync(context: Context) {", 1)

lm_path.write_text(s_lm, encoding="utf-8")
print("✅ LicenseManager.kt actualizado con WebView interno y bloqueo automático por expiración.")

# 3. Agregar WebView de Stripe dentro de la app + botón de WhatsApp en StripePaywallScreen.kt
pw_path = billing / "StripePaywallScreen.kt"
s_pw = pw_path.read_text(encoding="utf-8")

if "InAppStripeWebView" not in s_pw:
    imports_add = '''import android.content.Intent
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.layout.fillMaxSize
'''
    s_pw = s_pw.replace("package com.dashpilotauto.app.billing", "package com.dashpilotauto.app.billing\n\n" + imports_add, 1)

    # Interceptar si hay una URL de checkout activa y mostrar el WebView dentro de la app
    s_pw = s_pw.replace(
        "val allPlans by LicenseManager.plans.collectAsState()",
        "val allPlans by LicenseManager.plans.collectAsState()\n"
        "    val checkoutUrl by LicenseManager.inAppCheckoutUrl.collectAsState()\n"
        "    if (!checkoutUrl.isNullOrBlank()) {\n"
        "        InAppStripeWebView(\n"
        "            url = checkoutUrl!!,\n"
        "            onClose = {\n"
        "                LicenseManager.clearInAppCheckoutUrl()\n"
        "                LicenseManager.refreshFromServer(context)\n"
        "            }\n"
        "        )\n"
        "        return\n"
        "    }",
        1
    )

    # Agregar el composable InAppStripeWebView al final del archivo
    webview_comp = '''

@Composable
private fun InAppStripeWebView(url: String, onClose: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize().background(Color(0xFF0B1020))) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF111827))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Pago seguro Stripe", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            OutlinedButton(onClick = onClose) {
                Text("Cerrar / Verificar", color = Color(0xFF38BDF8), fontSize = 12.sp)
            }
        }
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                            val target = request?.url?.toString().orEmpty()
                            if (target.contains("pago-exitoso") || target.contains("pago-cancelado")) {
                                onClose()
                                return true
                            }
                            return false
                        }
                    }
                    loadUrl(url)
                }
            }
        )
    }
}
'''
    s_pw = s_pw + webview_comp
    pw_path.write_text(s_pw, encoding="utf-8")
    print("✅ StripePaywallScreen.kt actualizado con pasarela Stripe WebView dentro de la app.")

# 4. Activar flujo obligatorio en DashPilotScreen.kt:
#    1) Login/Registro obligatorio -> 2) Paywall obligatorio -> 3) App con contador de tiempo
sc_path = base / "ui/DashPilotScreen.kt"
s_sc = sc_path.read_text(encoding="utf-8")

old_gate = '''    val licenseCtx = androidx.compose.ui.platform.LocalContext.current
    val licenseUi by com.dashpilotauto.app.billing.LicenseManager.state.collectAsState()
    LaunchedEffect(Unit) {
        com.dashpilotauto.app.billing.LicenseManager.initAndSync(licenseCtx)
    }
    if (!licenseUi.isUnlocked) {
        com.dashpilotauto.app.billing.StripePaywallScreen()
        return
    }'''

new_gate = '''    val licenseCtx = androidx.compose.ui.platform.LocalContext.current
    val authUi by com.dashpilotauto.app.billing.AuthManager.state.collectAsState()
    val licenseUi by com.dashpilotauto.app.billing.LicenseManager.state.collectAsState()
    LaunchedEffect(Unit) {
        com.dashpilotauto.app.billing.AuthManager.init(licenseCtx)
        com.dashpilotauto.app.billing.LicenseManager.initAndSync(licenseCtx)
        while (true) {
            kotlinx.coroutines.delay(5000L)
            com.dashpilotauto.app.billing.LicenseManager.checkExpirationTick()
        }
    }
    if (!authUi.isLoggedIn) {
        com.dashpilotauto.app.billing.AuthScreen(scrollable = true)
        return
    }
    if (!licenseUi.isUnlocked) {
        com.dashpilotauto.app.billing.StripePaywallScreen(scrollable = true)
        return
    }'''

if old_gate in s_sc:
    s_sc = s_sc.replace(old_gate, new_gate, 1)
    sc_path.write_text(s_sc, encoding="utf-8")
    print("✅ Flujo obligatorio (Login -> Paywall -> Contador/Bloqueo) activado en DashPilotScreen.kt.")
else:
    print("⚠️ No se encontró el bloque exacto de LicenseGate en DashPilotScreen.kt; revísalo.")
