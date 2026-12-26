from pathlib import Path
import subprocess

root = Path.cwd()
billing_dir = root / "app/src/main/java/com/dashpilotauto/app/billing"
backend_dir = root / "stripe_backend"
billing_dir.mkdir(parents=True, exist_ok=True)
backend_dir.mkdir(parents=True, exist_ok=True)

# 1. Detectar ANDROID_ID del Samsung conectado por ADB para lista blanca permanente
owner_id = ""
try:
    out = subprocess.check_output(
        ["adb", "shell", "settings", "get", "secure", "android_id"],
        text=True,
        stderr=subprocess.DEVNULL
    ).strip()
    if out and out.lower() != "null":
        owner_id = out
        print(f"👑 Samsung detectado. ANDROID_ID agregado a lista blanca de dueño: {owner_id}")
except Exception:
    print("⚠️ No se detectó Samsung por ADB ahora. Podrás agregar tu ANDROID_ID luego en LicenseManager.kt.")

owner_set_literal = f'setOf("{owner_id}")' if owner_id else 'emptySet()'

# 2. Crear LicenseModels.kt (Niveles, Duraciones y Precios)
(billing_dir / "LicenseModels.kt").write_text('''package com.dashpilotauto.app.billing

enum class LicenseTier(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val features: List<String>
) {
    NONE(
        id = "none",
        displayName = "Sin licencia",
        subtitle = "Activa tu prueba de 3 días o elige un plan",
        features = emptyList()
    ),
    BASIC(
        id = "basic",
        displayName = "Básico HUD",
        subtitle = "Burbuja flotante + filtros + ganancia neta",
        features = listOf(
            "Burbuja flotante y métricas en vivo",
            "Filtros de pago/milla y lista negra",
            "Cálculo de ganancia neta y millas"
        )
    ),
    PRO(
        id = "pro",
        displayName = "PRO Autoclick",
        subtitle = "Automatización completa en ruta",
        features = listOf(
            "Todo lo del plan Básico",
            "Autoclick inteligente (Aceptar/Rechazar)",
            "Mensajes automáticos y cuenta regresiva",
            "Auto-pausa estratégica y modo stack"
        )
    ),
    ELITE(
        id = "elite",
        displayName = "Élite Total",
        subtitle = "Todas las funciones sin límites",
        features = listOf(
            "Todo lo del plan PRO",
            "Sincronización Multi-App y Auto-Scroll",
            "Radar de propinas ocultas y Regreso a casa",
            "Comandos de voz, Macros y Widgets PRO"
        )
    );

    fun includes(required: LicenseTier): Boolean = this.ordinal >= required.ordinal

    companion object {
        fun fromId(id: String?): LicenseTier =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: NONE
    }
}

enum class BillingDuration(
    val id: String,
    val label: String,
    val durationHours: Long
) {
    HOURLY("hourly", "Por Hora", 1L),
    DAILY("daily", "Por Día", 24L),
    WEEKLY("weekly", "Semanal", 24L * 7L),
    MONTHLY("monthly", "Mensual", 24L * 30L),
    ANNUAL("annual", "Anual", 24L * 365L)
}

data class BillingPlanOption(
    val planId: String,
    val tier: LicenseTier,
    val duration: BillingDuration,
    val priceUsd: String,
    val badge: String = ""
)

object BillingCatalog {
    val allPlans: List<BillingPlanOption> = listOf(
        // BÁSICO
        BillingPlanOption("basic_hourly", LicenseTier.BASIC, BillingDuration.HOURLY, "$1.49"),
        BillingPlanOption("basic_daily", LicenseTier.BASIC, BillingDuration.DAILY, "$3.99"),
        BillingPlanOption("basic_weekly", LicenseTier.BASIC, BillingDuration.WEEKLY, "$12.99"),
        BillingPlanOption("basic_monthly", LicenseTier.BASIC, BillingDuration.MONTHLY, "$29.99", "Popular"),
        BillingPlanOption("basic_annual", LicenseTier.BASIC, BillingDuration.ANNUAL, "$249.99", "Ahorra 30%"),

        // PRO AUTOCLICK
        BillingPlanOption("pro_hourly", LicenseTier.PRO, BillingDuration.HOURLY, "$2.49"),
        BillingPlanOption("pro_daily", LicenseTier.PRO, BillingDuration.DAILY, "$5.99"),
        BillingPlanOption("pro_weekly", LicenseTier.PRO, BillingDuration.WEEKLY, "$19.99"),
        BillingPlanOption("pro_monthly", LicenseTier.PRO, BillingDuration.MONTHLY, "$49.99", "Más vendido"),
        BillingPlanOption("pro_annual", LicenseTier.PRO, BillingDuration.ANNUAL, "$399.99", "Ahorra 33%"),

        // ÉLITE TOTAL
        BillingPlanOption("elite_hourly", LicenseTier.ELITE, BillingDuration.HOURLY, "$3.49"),
        BillingPlanOption("elite_daily", LicenseTier.ELITE, BillingDuration.DAILY, "$7.99"),
        BillingPlanOption("elite_weekly", LicenseTier.ELITE, BillingDuration.WEEKLY, "$24.99"),
        BillingPlanOption("elite_monthly", LicenseTier.ELITE, BillingDuration.MONTHLY, "$64.99", "Full"),
        BillingPlanOption("elite_annual", LicenseTier.ELITE, BillingDuration.ANNUAL, "$499.99", "Mejor valor")
    )

    fun plansFor(tier: LicenseTier): List<BillingPlanOption> = allPlans.filter { it.tier == tier }
}

data class LicenseUiState(
    val deviceId: String = "",
    val isOwner: Boolean = false,
    val activeTier: LicenseTier = LicenseTier.NONE,
    val isTrialActive: Boolean = false,
    val trialAlreadyUsed: Boolean = false,
    val expiresAtMs: Long = 0L,
    val isLoading: Boolean = false,
    val statusMessage: String = "",
    val errorMessage: String = ""
) {
    val isUnlocked: Boolean
        get() = isOwner || (activeTier != LicenseTier.NONE && (expiresAtMs == 0L || expiresAtMs > System.currentTimeMillis()))
}
''', encoding="utf-8")
print("✅ LicenseModels.kt creado.")

# 3. Crear LicenseManager.kt (Verificación por ANDROID_ID, 3 días gratis 1x, Stripe Checkout y caché offline 48h)
(billing_dir / "LicenseManager.kt").write_text(f'''package com.dashpilotauto.app.billing

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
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

object LicenseManager {{
    // Reemplaza esta URL cuando publiques tu Cloudflare Worker
    const val BACKEND_BASE_URL = "https://dashpilot-billing.TU-SUBDOMINIO.workers.dev"

    // Dispositivos de dueño/pruebas (nunca se bloquean)
    private val OWNER_DEVICE_IDS: Set<String> = {owner_set_literal}

    private const val PREFS_NAME = "dashpilot_license_secure_prefs"
    private const val KEY_TIER = "cached_tier"
    private const val KEY_EXPIRES = "cached_expires_ms"
    private const val KEY_TRIAL_USED = "cached_trial_used"
    private const val KEY_IS_TRIAL = "cached_is_trial"
    private const val KEY_LAST_SYNC = "cached_last_sync_ms"
    private const val OFFLINE_GRACE_MS = 48L * 60L * 60L * 1000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val _state = MutableStateFlow(LicenseUiState())
    val state: StateFlow<LicenseUiState> = _state.asStateFlow()

    @SuppressLint("HardwareIds")
    fun getDeviceId(context: Context): String {{
        return Settings.Secure.getString(
            context.applicationContext.contentResolver,
            Settings.Secure.ANDROID_ID
        ) ?: "unknown-device"
    }}

    fun isFeatureAllowed(requiredTier: LicenseTier = LicenseTier.BASIC): Boolean {{
        val s = _state.value
        if (s.isOwner) return true
        return s.isUnlocked && s.activeTier.includes(requiredTier)
    }}

    fun initAndSync(context: Context) {{
        val appCtx = context.applicationContext
        val devId = getDeviceId(appCtx)
        val isOwner = devId in OWNER_DEVICE_IDS

        if (isOwner) {{
            _state.value = LicenseUiState(
                deviceId = devId,
                isOwner = true,
                activeTier = LicenseTier.ELITE,
                isTrialActive = false,
                trialAlreadyUsed = true,
                expiresAtMs = Long.MAX_VALUE,
                statusMessage = "👑 Modo Dueño / Pruebas activo (sin bloqueo)"
            )
            return
        }}

        // Cargar caché local para tolerancia sin señal (48h)
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val cachedTier = LicenseTier.fromId(prefs.getString(KEY_TIER, "none"))
        val cachedExpires = prefs.getLong(KEY_EXPIRES, 0L)
        val cachedTrialUsed = prefs.getBoolean(KEY_TRIAL_USED, false)
        val cachedIsTrial = prefs.getBoolean(KEY_IS_TRIAL, false)
        val lastSync = prefs.getLong(KEY_LAST_SYNC, 0L)
        val withinGrace = (System.currentTimeMillis() - lastSync) <= OFFLINE_GRACE_MS

        _state.value = LicenseUiState(
            deviceId = devId,
            isOwner = false,
            activeTier = if (withinGrace && cachedExpires > System.currentTimeMillis()) cachedTier else LicenseTier.NONE,
            isTrialActive = cachedIsTrial && cachedExpires > System.currentTimeMillis(),
            trialAlreadyUsed = cachedTrialUsed,
            expiresAtMs = cachedExpires
        )

        refreshFromServer(appCtx)
    }}

    fun refreshFromServer(context: Context) {{
        val appCtx = context.applicationContext
        val devId = getDeviceId(appCtx)
        if (devId in OWNER_DEVICE_IDS) {{
            initAndSync(appCtx)
            return
        }}

        _state.value = _state.value.copy(isLoading = true, errorMessage = "", statusMessage = "Verificando licencia...")
        scope.launch {{
            runCatching {{
                val url = URL("$BACKEND_BASE_URL/license-status?deviceId=$devId")
                val conn = (url.openConnection() as HttpURLConnection).apply {{
                    requestMethod = "GET"
                    connectTimeout = 12000
                    readTimeout = 15000
                }}
                if (conn.responseCode != 200) error("Servidor respondió HTTP ${{conn.responseCode}}")
                val raw = conn.inputStream.bufferedReader().use {{ it.readText() }}
                conn.disconnect()

                val json = JSONObject(raw)
                val tier = LicenseTier.fromId(json.optString("tier", "none"))
                val expiresAt = json.optLong("expiresAtMs", 0L)
                val trialUsed = json.optBoolean("trialUsed", false)
                val isTrial = json.optBoolean("isTrial", false)
                val active = json.optBoolean("active", false) && expiresAt > System.currentTimeMillis()

                saveCache(appCtx, if (active) tier else LicenseTier.NONE, expiresAt, trialUsed, isTrial)

                _state.value = _state.value.copy(
                    deviceId = devId,
                    activeTier = if (active) tier else LicenseTier.NONE,
                    isTrialActive = active && isTrial,
                    trialAlreadyUsed = trialUsed,
                    expiresAtMs = expiresAt,
                    isLoading = false,
                    statusMessage = if (active) "✅ Licencia ${{tier.displayName}} activa" else "Sin licencia activa en este dispositivo",
                    errorMessage = ""
                )
            }}.onFailure {{ err ->
                _state.value = _state.value.copy(
                    isLoading = false,
                    statusMessage = "",
                    errorMessage = "No se pudo verificar con el servidor: ${{err.localizedMessage ?: "sin conexión"}}"
                )
            }}
        }}
    }}

    fun activateThreeDayTrial(context: Context) {{
        val appCtx = context.applicationContext
        val devId = getDeviceId(appCtx)
        if (_state.value.trialAlreadyUsed) {{
            _state.value = _state.value.copy(errorMessage = "Los 3 días gratis ya fueron usados en este dispositivo.")
            return
        }}

        _state.value = _state.value.copy(isLoading = true, errorMessage = "", statusMessage = "Activando 3 días gratis...")
        scope.launch {{
            runCatching {{
                val url = URL("$BACKEND_BASE_URL/start-trial")
                val conn = (url.openConnection() as HttpURLConnection).apply {{
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = 12000
                    readTimeout = 15000
                    setRequestProperty("Content-Type", "application/json")
                }}
                val body = JSONObject().put("deviceId", devId).toString()
                conn.outputStream.use {{ it.write(body.toByteArray()) }}

                val code = conn.responseCode
                val raw = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.use {{ it.readText() }} ?: "{{}}"
                conn.disconnect()

                val json = JSONObject(raw)
                if (code !in 200..299) {{
                    val msg = json.optString("error", "No se pudo activar la prueba gratuita.")
                    if (json.optBoolean("trialUsed", false)) {{
                        saveCache(appCtx, LicenseTier.NONE, 0L, true, false)
                        _state.value = _state.value.copy(trialAlreadyUsed = true)
                    }}
                    error(msg)
                }}

                val expiresAt = json.optLong("expiresAtMs", System.currentTimeMillis() + 72L * 3600L * 1000L)
                saveCache(appCtx, LicenseTier.PRO, expiresAt, true, true)
                _state.value = _state.value.copy(
                    activeTier = LicenseTier.PRO,
                    isTrialActive = true,
                    trialAlreadyUsed = true,
                    expiresAtMs = expiresAt,
                    isLoading = false,
                    statusMessage = "🎉 ¡3 días gratis activados!",
                    errorMessage = ""
                )
            }}.onFailure {{ err ->
                _state.value = _state.value.copy(
                    isLoading = false,
                    statusMessage = "",
                    errorMessage = err.localizedMessage ?: "Error al activar prueba gratuita"
                )
            }}
        }}
    }}

    fun startStripeCheckout(context: Context, plan: BillingPlanOption) {{
        val appCtx = context.applicationContext
        val devId = getDeviceId(appCtx)

        _state.value = _state.value.copy(isLoading = true, errorMessage = "", statusMessage = "Abriendo pago seguro con Stripe...")
        scope.launch {{
            runCatching {{
                val url = URL("$BACKEND_BASE_URL/create-checkout")
                val conn = (url.openConnection() as HttpURLConnection).apply {{
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = 12000
                    readTimeout = 15000
                    setRequestProperty("Content-Type", "application/json")
                }}
                val body = JSONObject()
                    .put("deviceId", devId)
                    .put("planId", plan.planId)
                    .put("tier", plan.tier.id)
                    .put("durationHours", plan.duration.durationHours)
                    .toString()
                conn.outputStream.use {{ it.write(body.toByteArray()) }}

                if (conn.responseCode !in 200..299) error("Error creando sesión Stripe (HTTP ${{conn.responseCode}})")
                val raw = conn.inputStream.bufferedReader().use {{ it.readText() }}
                conn.disconnect()

                val checkoutUrl = JSONObject(raw).optString("checkoutUrl", "")
                if (!checkoutUrl.startsWith("http")) error("URL de Stripe inválida")

                _state.value = _state.value.copy(
                    isLoading = false,
                    statusMessage = "Completa el pago en Stripe y luego pulsa 'Restaurar / Verificar licencia'."
                )
                mainHandler.post {{
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(checkoutUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    appCtx.startActivity(intent)
                }}
            }}.onFailure {{ err ->
                _state.value = _state.value.copy(
                    isLoading = false,
                    statusMessage = "",
                    errorMessage = "Error al iniciar Stripe: ${{err.localizedMessage ?: "sin conexión"}}"
                )
            }}
        }}
    }}

    private fun saveCache(context: Context, tier: LicenseTier, expiresAtMs: Long, trialUsed: Boolean, isTrial: Boolean) {{
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_TIER, tier.id)
            .putLong(KEY_EXPIRES, expiresAtMs)
            .putBoolean(KEY_TRIAL_USED, trialUsed)
            .putBoolean(KEY_IS_TRIAL, isTrial)
            .putLong(KEY_LAST_SYNC, System.currentTimeMillis())
            .apply()
    }}
}}
''', encoding="utf-8")
print("✅ LicenseManager.kt creado.")

# 4. Crear StripePaywallScreen.kt (Interfaz de planes, duraciones y 3 días gratis)
(billing_dir / "StripePaywallScreen.kt").write_text('''package com.dashpilotauto.app.billing

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun StripePaywallScreen() {
    val context = LocalContext.current
    val ui by LicenseManager.state.collectAsState()
    var selectedTier by remember { mutableStateOf(LicenseTier.PRO) }

    LaunchedEffect(Unit) {
        LicenseManager.initAndSync(context)
    }

    val plans = remember(selectedTier) { BillingCatalog.plansFor(selectedTier) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF060B16))
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Encabezado de estado de licencia
        Surface(
            color = Color(0xFF0D1528),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(
                1.2.dp,
                if (ui.isUnlocked) Color(0xFF22C55E) else Color(0xFF38BDF8)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (ui.isOwner) "👑 Licencia Dueño / Pruebas" else "💳 DashPilotAuto PRO",
                    color = Color.White,
                    fontWeight = FontWeight.Black,
                    fontSize = 18.sp
                )
                Text(
                    text = if (ui.isUnlocked) "Estado: ACTIVO (${ui.activeTier.displayName})" else "Estado: BLOQUEADO — Selecciona un plan",
                    color = if (ui.isUnlocked) Color(0xFF4ADE80) else Color(0xFFFBBF24),
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
                Text(
                    text = "ID Dispositivo: ${ui.deviceId}",
                    color = Color(0xFF94A3B8),
                    fontSize = 11.5.sp
                )
            }
        }

        // Tarjeta de 3 días gratis (1 sola vez por dispositivo)
        if (!ui.isOwner) {
            Surface(
                color = Color(0xFF0F2922),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Color(0xFF10B981)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "🎁 Prueba gratuita de 3 días (72 horas)",
                        color = Color(0xFF34D399),
                        fontWeight = FontWeight.Black,
                        fontSize = 14.5.sp
                    )
                    Text(
                        text = if (ui.trialAlreadyUsed)
                            "Esta prueba gratuita ya fue utilizada en este dispositivo."
                        else
                            "Prueba todas las funciones PRO gratis por 3 días. Solo 1 vez por dispositivo.",
                        color = Color(0xFFD1FAE5),
                        fontSize = 12.sp
                    )
                    if (!ui.trialAlreadyUsed && !ui.isUnlocked) {
                        Button(
                            enabled = !ui.isLoading,
                            onClick = { LicenseManager.activateThreeDayTrial(context) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().height(44.dp)
                        ) {
                            Text("Activar 3 días gratis ahora", color = Color.Black, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }
        }

        // Selector de nivel (Básico / PRO / Élite)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(LicenseTier.BASIC, LicenseTier.PRO, LicenseTier.ELITE).forEach { tier ->
                val isSelected = selectedTier == tier
                Surface(
                    color = if (isSelected) Color(0xFF0284C7) else Color(0xFF111B30),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, if (isSelected) Color(0xFF38BDF8) else Color(0xFF1E293B)),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { selectedTier = tier }
                ) {
                    Text(
                        text = tier.displayName,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp)
                    )
                }
            }
        }

        // Lista de beneficios del nivel seleccionado
        Surface(
            color = Color(0xFF0D1528),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(selectedTier.subtitle, color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                selectedTier.features.forEach { feat ->
                    Text("• $feat", color = Color(0xFFCBD5E1), fontSize = 12.sp)
                }
            }
        }

        // Opciones de duración: Hora, Día, Semanal, Mensual, Anual
        plans.forEach { plan ->
            Surface(
                color = Color(0xFF111B30),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Color(0xFF1E293B)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !ui.isLoading) {
                        LicenseManager.startStripeCheckout(context, plan)
                    }
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(plan.duration.label, color = Color.White, fontWeight = FontWeight.Black, fontSize = 15.sp)
                        if (plan.badge.isNotBlank()) {
                            Text(plan.badge, color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                        }
                    }
                    Surface(
                        color = Color(0xFF0284C7),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = "${plan.priceUsd}  →",
                            color = Color.White,
                            fontWeight = FontWeight.Black,
                            fontSize = 13.5.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }
            }
        }

        if (ui.statusMessage.isNotBlank()) {
            Text(ui.statusMessage, color = Color(0xFF7DD3FC), fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
        }
        if (ui.errorMessage.isNotBlank()) {
            Text(ui.errorMessage, color = Color(0xFFF87171), fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
        }

        // Botón para restaurar compra tras reinstalar o después de pagar
        Button(
            enabled = !ui.isLoading,
            onClick = { LicenseManager.refreshFromServer(context) },
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().height(46.dp)
        ) {
            Text("🔄 Ya pagué / Restaurar licencia", color = Color.White, fontWeight = FontWeight.Bold)
        }

        Text(
            text = "Pagos procesados de forma segura por Stripe (Tarjeta, Google Pay, Cash App Pay, Amazon Pay y Link). La licencia queda vinculada a este dispositivo.",
            color = Color(0xFF64748B),
            fontSize = 11.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
''', encoding="utf-8")
print("✅ StripePaywallScreen.kt creado.")

# 5. Crear el Backend listo para Cloudflare Workers (stripe_backend/worker.js)
(backend_dir / "worker.js").write_text('''/**
 * Cloudflare Worker para DashPilotAuto + Stripe + KV (LICENSES_KV)
 * Variables de entorno necesarias en Cloudflare:
 *  - STRIPE_SECRET_KEY (tu sk_live_... o sk_test_...)
 *  - STRIPE_WEBHOOK_SECRET (tu whsec_...)
 *  - KV Namespace binding: LICENSES_KV
 */
const PRICE_MAP = {
  // Reemplaza cada valor con el price_... creado en tu panel de Stripe
  basic_hourly:  { amountCents: 149,  name: "DashPilotAuto Básico - 1 Hora" },
  basic_daily:   { amountCents: 399,  name: "DashPilotAuto Básico - 1 Día" },
  basic_weekly:  { amountCents: 1299, name: "DashPilotAuto Básico - Semanal" },
  basic_monthly: { amountCents: 2999, name: "DashPilotAuto Básico - Mensual" },
  basic_annual:  { amountCents: 24999, name: "DashPilotAuto Básico - Anual" },
  pro_hourly:    { amountCents: 249,  name: "DashPilotAuto PRO - 1 Hora" },
  pro_daily:     { amountCents: 599,  name: "DashPilotAuto PRO - 1 Día" },
  pro_weekly:    { amountCents: 1999, name: "DashPilotAuto PRO - Semanal" },
  pro_monthly:   { amountCents: 4999, name: "DashPilotAuto PRO - Mensual" },
  pro_annual:    { amountCents: 39999, name: "DashPilotAuto PRO - Anual" },
  elite_hourly:  { amountCents: 349,  name: "DashPilotAuto Élite - 1 Hora" },
  elite_daily:   { amountCents: 799,  name: "DashPilotAuto Élite - 1 Día" },
  elite_weekly:  { amountCents: 2499, name: "DashPilotAuto Élite - Semanal" },
  elite_monthly: { amountCents: 6499, name: "DashPilotAuto Élite - Mensual" },
  elite_annual:  { amountCents: 49999, name: "DashPilotAuto Élite - Anual" }
};

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const json = (data, status = 200) =>
      new Response(JSON.stringify(data), { status, headers: { "Content-Type": "application/json" } });

    // 1. Consultar estado de licencia por deviceId (sirve también para restaurar al reinstalar)
    if (request.method === "GET" && url.pathname === "/license-status") {
      const deviceId = url.searchParams.get("deviceId");
      if (!deviceId) return json({ error: "Falta deviceId" }, 400);
      const record = await env.LICENSES_KV.get(`dev:${deviceId}`, { type: "json" });
      if (!record) {
        return json({ active: false, tier: "none", expiresAtMs: 0, trialUsed: false, isTrial: false });
      }
      const active = record.expiresAtMs > Date.now();
      return json({
        active,
        tier: active ? record.tier : "none",
        expiresAtMs: record.expiresAtMs,
        trialUsed: !!record.trialUsed,
        isTrial: !!record.isTrial
      });
    }

    // 2. Activar 3 días gratis (estrictamente 1 sola vez por deviceId)
    if (request.method === "POST" && url.pathname === "/start-trial") {
      const { deviceId } = await request.json();
      if (!deviceId) return json({ error: "Falta deviceId" }, 400);
      const existing = await env.LICENSES_KV.get(`dev:${deviceId}`, { type: "json" });
      if (existing && existing.trialUsed) {
        return json({ error: "Los 3 días gratis ya fueron usados en este dispositivo.", trialUsed: true }, 403);
      }
      const expiresAtMs = Date.now() + 72 * 60 * 60 * 1000;
      const updated = { tier: "pro", expiresAtMs, trialUsed: true, isTrial: true };
      await env.LICENSES_KV.put(`dev:${deviceId}`, JSON.stringify(updated));
      return json({ active: true, ...updated });
    }

    // 3. Crear sesión de pago en Stripe Checkout
    if (request.method === "POST" && url.pathname === "/create-checkout") {
      const { deviceId, planId, tier, durationHours } = await request.json();
      const item = PRICE_MAP[planId];
      if (!deviceId || !item) return json({ error: "Plan o deviceId inválido" }, 400);

      const form = new URLSearchParams();
      form.append("mode", "payment");
      form.append("success_url", "https://dashpilotauto.com/pago-exitoso");
      form.append("cancel_url", "https://dashpilotauto.com/pago-cancelado");
      form.append("line_items[0][price_data][currency]", "usd");
      form.append("line_items[0][price_data][unit_amount]", String(item.amountCents));
      form.append("line_items[0][price_data][product_data][name]", item.name);
      form.append("line_items[0][quantity]", "1");
      form.append("metadata[deviceId]", deviceId);
      form.append("metadata[tier]", tier || "pro");
      form.append("metadata[durationHours]", String(durationHours || 24));

      const resp = await fetch("https://api.stripe.com/v1/checkout/sessions", {
        method: "POST",
        headers: {
          "Authorization": `Bearer ${env.STRIPE_SECRET_KEY}`,
          "Content-Type": "application/x-www-form-urlencoded"
        },
        body: form.toString()
      });
      const session = await resp.json();
      if (!resp.ok) return json({ error: session.error?.message || "Error Stripe" }, 500);
      return json({ checkoutUrl: session.url });
    }

    // 4. Webhook oficial de Stripe (activa la licencia al instante cuando se confirma el pago)
    if (request.method === "POST" && url.pathname === "/stripe-webhook") {
      const event = await request.json();
      if (event.type === "checkout.session.completed") {
        const s = event.data.object;
        const deviceId = s.metadata?.deviceId;
        const tier = s.metadata?.tier || "pro";
        const hours = Number(s.metadata?.durationHours || 24);
        if (deviceId) {
          const prev = (await env.LICENSES_KV.get(`dev:${deviceId}`, { type: "json" })) || {};
          const baseTime = Math.max(Date.now(), prev.expiresAtMs || 0);
          const expiresAtMs = baseTime + hours * 60 * 60 * 1000;
          await env.LICENSES_KV.put(`dev:${deviceId}`, JSON.stringify({
            tier,
            expiresAtMs,
            trialUsed: true,
            isTrial: false,
            lastPaymentId: s.id
          }));
        }
      }
      return json({ received: true });
    }

    return json({ ok: true, service: "DashPilotAuto Billing API" });
  }
};
''', encoding="utf-8")
print("✅ stripe_backend/worker.js creado.")
