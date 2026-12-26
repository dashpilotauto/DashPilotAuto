from pathlib import Path

billing = Path("app/src/main/java/com/dashpilotauto/app/billing")

# 1. LicenseManager.kt: agregar soporte de cupón activo, validación y fetchMyPayments
lm_path = billing / "LicenseManager.kt"
s_lm = lm_path.read_text(encoding="utf-8")

if "data class PaymentHistoryItem(" not in s_lm:
    extra_models = '''
data class PaymentHistoryItem(
    val planId: String,
    val tier: String,
    val amountCents: Int,
    val durationHours: Int,
    val createdAtMs: Long
)
'''
    s_lm = s_lm.replace("object LicenseManager {", extra_models + "\nobject LicenseManager {", 1)

if "val appliedCouponCode:" not in s_lm:
    s_lm = s_lm.replace(
        "fun clearInAppCheckoutUrl() { _inAppCheckoutUrl.value = null }",
        '''fun clearInAppCheckoutUrl() { _inAppCheckoutUrl.value = null }

    private val _appliedCouponCode = MutableStateFlow("")
    val appliedCouponCode: StateFlow<String> = _appliedCouponCode.asStateFlow()

    private val _appliedDiscountPercent = MutableStateFlow(0)
    val appliedDiscountPercent: StateFlow<Int> = _appliedDiscountPercent.asStateFlow()

    private val _paymentHistory = MutableStateFlow<List<PaymentHistoryItem>>(emptyList())
    val paymentHistory: StateFlow<List<PaymentHistoryItem>> = _paymentHistory.asStateFlow()

    fun clearCoupon() {
        _appliedCouponCode.value = ""
        _appliedDiscountPercent.value = 0
    }

    fun validateCoupon(code: String, onResult: (Boolean, String) -> Unit) {
        val clean = code.trim().uppercase()
        if (clean.isBlank()) {
            onResult(false, "Escribe un código de cupón.")
            return
        }
        scope.launch {
            runCatching {
                val url = URL("$BACKEND_BASE_URL/validate-coupon?code=${java.net.URLEncoder.encode(clean, "UTF-8")}")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8000
                    readTimeout = 10000
                }
                val codeResp = conn.responseCode
                val body = (if (codeResp in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                conn.disconnect()
                val json = JSONObject(body)
                if (codeResp in 200..299 && json.optBoolean("valid", false)) {
                    val pct = json.optInt("discountPercent", 0)
                    _appliedCouponCode.value = clean
                    _appliedDiscountPercent.value = pct
                    onResult(true, "¡Cupón $clean aplicado! $pct% de descuento.")
                } else {
                    clearCoupon()
                    onResult(false, json.optString("error", "Cupón inválido."))
                }
            }.onFailure { e ->
                onResult(false, "Error de conexión: ${e.message}")
            }
        }
    }

    fun fetchMyPayments(context: Context) {
        val email = AuthManager.state.value.email
        val devId = getDeviceId(context)
        scope.launch {
            runCatching {
                val q = "email=${java.net.URLEncoder.encode(email, "UTF-8")}&deviceId=${java.net.URLEncoder.encode(devId, "UTF-8")}"
                val conn = (URL("$BACKEND_BASE_URL/my-payments?$q").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8000
                    readTimeout = 10000
                }
                if (conn.responseCode != 200) { conn.disconnect(); return@runCatching }
                val raw = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()
                val arr = JSONObject(raw).optJSONArray("payments")
                val list = mutableListOf<PaymentHistoryItem>()
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        list.add(
                            PaymentHistoryItem(
                                planId = o.optString("plan_id", ""),
                                tier = o.optString("tier", "pro"),
                                amountCents = o.optInt("amount_cents", 0),
                                durationHours = o.optInt("duration_hours", 0),
                                createdAtMs = o.optLong("created_at_ms", 0L)
                            )
                        )
                    }
                }
                _paymentHistory.value = list
            }
        }
    }''',
        1
    )

# Enviar couponCode y email en startStripeCheckout
if 'put("couponCode"' not in s_lm:
    s_lm = s_lm.replace(
        'put("planId", plan.planId)',
        'put("planId", plan.planId)\n                    put("email", AuthManager.state.value.email)\n                    put("couponCode", _appliedCouponCode.value)',
        1
    )

lm_path.write_text(s_lm, encoding="utf-8")
print("✅ LicenseManager.kt actualizado con Cupones e Historial de Pagos.")

# 2. StripePaywallScreen.kt: agregar caja de Cupón + Historial "Mis Pagos"
pw_path = billing / "StripePaywallScreen.kt"
s_pw = pw_path.read_text(encoding="utf-8")

if "appliedCoupon" not in s_pw:
    s_pw = s_pw.replace(
        "import androidx.compose.material3.OutlinedButton",
        "import androidx.compose.material3.OutlinedButton\nimport androidx.compose.material3.OutlinedTextField",
        1
    )
    s_pw = s_pw.replace(
        "val checkoutUrl by LicenseManager.inAppCheckoutUrl.collectAsState()",
        "val checkoutUrl by LicenseManager.inAppCheckoutUrl.collectAsState()\n"
        "    val appliedCoupon by LicenseManager.appliedCouponCode.collectAsState()\n"
        "    val discountPct by LicenseManager.appliedDiscountPercent.collectAsState()\n"
        "    val myPayments by LicenseManager.paymentHistory.collectAsState()\n"
        "    var couponInput by remember { mutableStateOf(\"\") }\n"
        "    var couponMsg by remember { mutableStateOf(\"\") }\n"
        "    var couponErr by remember { mutableStateOf(false) }",
        1
    )
    s_pw = s_pw.replace(
        "LicenseManager.initAndSync(context)",
        "LicenseManager.initAndSync(context)\n        LicenseManager.fetchMyPayments(context)",
        1
    )

    coupon_ui = '''
        // Caja de Cupón de Descuento
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0F172A), RoundedCornerShape(16.dp))
                .border(1.dp, if (discountPct > 0) accent else Color(0xFF1E293B), RoundedCornerShape(16.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = couponInput,
                    onValueChange = { couponInput = it.uppercase().replace(" ", "") },
                    label = { Text("Cupón de descuento", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        LicenseManager.validateCoupon(couponInput) { ok, msg ->
                            couponErr = !ok
                            couponMsg = msg
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = cyan),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Aplicar", color = Color(0xFF04111F), fontWeight = FontWeight.Bold)
                }
            }
            if (discountPct > 0) {
                Text("Cupón $appliedCoupon activo: -$discountPct% aplicado al pagar.", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            } else if (couponMsg.isNotBlank()) {
                Text(couponMsg, color = if (couponErr) Color(0xFFF87171) else accent, fontSize = 12.sp)
            }
        }
'''
    s_pw = s_pw.replace("        // Lista de Planes y Precios Dinámicos", coupon_ui + "\n        // Lista de Planes y Precios Dinámicos", 1)

    # Historial "Mis Pagos" antes de las acciones inferiores
    payments_ui = '''
        if (myPayments.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0F172A), RoundedCornerShape(16.dp))
                    .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Mis Pagos Recientes", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                myPayments.take(5).forEach { pay ->
                    val dateStr = java.text.SimpleDateFormat("dd/MM/yy HH:mm", java.util.Locale.getDefault())
                        .format(java.util.Date(pay.createdAtMs))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("${pay.tier.uppercase()} • ${pay.durationHours}h", color = Color(0xFFE2E8F0), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text(dateStr, color = Color(0xFF94A3B8), fontSize = 11.sp)
                        }
                        Text(
                            String.format(java.util.Locale.US, "$%.2f", pay.amountCents / 100.0),
                            color = accent,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }
'''
    s_pw = s_pw.replace("        // Acciones inferiores:", payments_ui + "\n        // Acciones inferiores:", 1)

    pw_path.write_text(s_pw, encoding="utf-8")
    print("✅ StripePaywallScreen.kt actualizado con Cupones e Historial Mis Pagos.")

# 3. AuthScreen.kt: agregar banner de alerta en MembershipCountdownHeader cuando falten < 2 horas
as_path = billing / "AuthScreen.kt"
s_as = as_path.read_text(encoding="utf-8")

if "Tu membresía vence pronto" not in s_as:
    old_hdr_end = '''            Text(
                text = "⏱ $timeText",
                color = accent,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 11.sp
            )
        }
    }
}'''
    new_hdr_end = '''            Text(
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
}'''
    if old_hdr_end in s_as:
        s_as = s_as.replace(
            '''    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF0A1222))''',
            '''    Column(modifier = Modifier.fillMaxWidth()) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF0A1222))''',
            1
        )
        s_as = s_as.replace(old_hdr_end, new_hdr_end + "\n}", 1)
        as_path.write_text(s_as, encoding="utf-8")
        print("✅ Alerta de vencimiento (< 2 horas) agregada en MembershipCountdownHeader.")
