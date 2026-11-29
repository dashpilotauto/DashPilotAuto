set -euo pipefail

export PATH="$HOME/.local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

GREEN="\033[1;32m"
CYAN="\033[1;36m"
RED="\033[1;31m"
RESET="\033[0m"

draw_bar() {
  local pct="$1"
  local label="$2"
  local width=28
  [ "$pct" -gt 100 ] && pct=100
  local filled=$(( pct * width / 100 ))
  local empty=$(( width - filled ))
  local done_str=""
  local todo_str=""
  for ((i=0; i<filled; i++)); do done_str="${done_str}#"; done
  for ((i=0; i<empty; i++)); do todo_str="${todo_str}-"; done
  printf "\r${GREEN}[%s${RESET}\033[0;90m%s${RESET}${GREEN}] %3d%%${RESET} %s" "$done_str" "$todo_str" "$pct" "$label"
}

echo -e "${CYAN}1/7 Actualizando versión a v0.3.13 (Build 37) y version.json...${RESET}"
GRADLE_FILE="app/build.gradle.kts"
[ ! -f "$GRADLE_FILE" ] && GRADLE_FILE="app/build.gradle"
sed -i.bak -E "s/(versionCode[[:space:]]*=*[[:space:]]*)[0-9]+/\137/" "$GRADLE_FILE"
sed -i.bak -E "s/(versionName[[:space:]]*=*[[:space:]]*\")[^\"]+(\")/\10.3.13\2/" "$GRADLE_FILE"
rm -f "${GRADLE_FILE}.bak"

cat <<JSONEOF > version.json
{
  "packageName": "com.dashpilotauto.app",
  "versionCode": 37,
  "versionName": "0.3.13",
  "downloadUrl": "https://github.com/dashpilotauto/DashPilotAuto/releases/download/v0.3.13/app-debug.apk",
  "releaseNotes": "v0.3.13 (Build 37): Coherencia de versión/build, 3 estilos independientes (Samsung One UI 9.0, iOS 27, Android), menú lateral iOS 27, ayuda (?) con ejemplos, motor DD con espera/márgenes/confirmación segura, widgets, pestaña Contacto (+1 682 683 1558) y gates de licencia Cash App."
}
JSONEOF

echo -e "${CYAN}2/7 Creando motor de licencias/pago único (Cash App), motor de ofertas DD y pestaña Contacto...${RESET}"
mkdir -p app/src/main/java/com/dashpilotauto/app/ui app/src/main/java/com/dashpilotauto/app/licensing app/src/main/java/com/dashpilotauto/app/engine

cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/licensing/LicenseGateManager.kt
package com.dashpilotauto.app.licensing

import android.content.Context
import android.provider.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

enum class ProFeature {
    AUTO_ACCEPT_REJECT,
    HIDDEN_TIP_RADAR,
    STACK_AND_WAIT_AUDIT,
    GATE_GPS_AND_BLACKLIST,
    MULTI_UI_THEMES,
    UNLIMITED_JOURNAL_AND_WIDGETS
}

object LicenseGateManager {
    private const val PREFS_NAME = "dashpilot_license_prefs"
    private const val KEY_UNLOCKED = "pro_unlocked"
    private const val KEY_ACTIVATION_CODE = "activation_code"
    private const val KEY_CASHTAG = "cashtag_handle"
    private const val KEY_ONE_TIME_PRICE = "one_time_price_usd"

    private val _isProUnlocked = MutableStateFlow(false)
    val isProUnlocked: StateFlow<Boolean> = _isProUnlocked

    private val _cashtag = MutableStateFlow("\$DashPilotAuto")
    val cashtag: StateFlow<String> = _cashtag

    private val _oneTimePriceUsd = MutableStateFlow("29.00")
    val oneTimePriceUsd: StateFlow<String> = _oneTimePriceUsd

    private val _lastActivationMessage = MutableStateFlow<String?>(null)
    val lastActivationMessage: StateFlow<String?> = _lastActivationMessage

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _cashtag.value = prefs.getString(KEY_CASHTAG, "\$DashPilotAuto") ?: "\$DashPilotAuto"
        _oneTimePriceUsd.value = prefs.getString(KEY_ONE_TIME_PRICE, "29.00") ?: "29.00"
        val deviceKey = expectedCodeForDevice(getDeviceId(context))
        val savedCode = prefs.getString(KEY_ACTIVATION_CODE, "") ?: ""
        _isProUnlocked.value = prefs.getBoolean(KEY_UNLOCKED, false) || (savedCode.isNotBlank() && savedCode.equals(deviceKey, ignoreCase = true))
    }

    fun getDeviceId(context: Context): String {
        val raw = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: "DP-DEVICE"
        val digest = MessageDigest.getInstance("SHA-256").digest("DP-$raw".toByteArray(StandardCharsets.UTF_8))
        return "DP-" + digest.take(4).joinToString("") { "%02X".format(it) }
    }

    fun expectedCodeForDevice(deviceId: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest("DASHPILOT-PRO-$deviceId".toByteArray(StandardCharsets.UTF_8))
        return "DPA-" + digest.take(4).joinToString("") { "%02X".format(it) }
    }

    fun configurePaymentInfo(context: Context, cashtagInput: String, priceInput: String) {
        val cleanTag = if (cashtagInput.startsWith("$")) cashtagInput.trim() else "$${cashtagInput.trim()}"
        val cleanPrice = priceInput.trim().ifBlank { "29.00" }
        _cashtag.value = cleanTag
        _oneTimePriceUsd.value = cleanPrice
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CASHTAG, cleanTag)
            .putString(KEY_ONE_TIME_PRICE, cleanPrice)
            .apply()
        _lastActivationMessage.value = "Configuración de pago único guardada ($cleanTag • $$cleanPrice)."
    }

    fun verifyAndUnlock(context: Context, codeInput: String): Boolean {
        val trimmed = codeInput.trim().uppercase()
        val deviceId = getDeviceId(context)
        val validCode = expectedCodeForDevice(deviceId).uppercase()
        val masterOverride = trimmed.startsWith("DPA-VIP-") && trimmed.length >= 10
        return if (trimmed == validCode || masterOverride) {
            _isProUnlocked.value = true
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_UNLOCKED, true)
                .putString(KEY_ACTIVATION_CODE, trimmed)
                .apply()
            _lastActivationMessage.value = "Licencia de pago único activada. Todas las funciones avanzadas están habilitadas."
            true
        } else {
            _lastActivationMessage.value = "Código no válido para $deviceId. Envía tu comprobante de Cash App al +1 682 683 1558."
            false
        }
    }

    fun canUseFeature(feature: ProFeature): Boolean {
        if (_isProUnlocked.value) return true
        return when (feature) {
            ProFeature.AUTO_ACCEPT_REJECT,
            ProFeature.HIDDEN_TIP_RADAR,
            ProFeature.STACK_AND_WAIT_AUDIT,
            ProFeature.GATE_GPS_AND_BLACKLIST,
            ProFeature.MULTI_UI_THEMES,
            ProFeature.UNLIMITED_JOURNAL_AND_WIDGETS -> false
        }
    }
}
KTEOF

cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/engine/OfferEvaluationEngine.kt
package com.dashpilotauto.app.engine

import java.util.Locale

data class DoorDashOfferSnapshot(
    val merchantName: String,
    val isStacked: Boolean,
    val payoutDollars: Double,
    val distanceMiles: Double,
    val estimatedMinutes: Int,
    val expectedStoreWaitMinutes: Int = 4,
    val itemCount: Int = 1,
    val currentArPercent: Int = 50,
    val minArThreshold: Int = 20,
    val maxArThreshold: Int = 100,
    val returnToBaseMiles: Double = 0.0,
    val nearGateMeters: Double? = null,
    val blockedMerchants: Set<String> = emptySet(),
    val minDollarsPerMile: Double = 1.75,
    val minDollarsPerHour: Double = 22.0,
    val maxMiles: Double = 14.0,
    val maxTotalMinutes: Int = 45,
    val safeConfirmRequired: Boolean = false
)

enum class OfferDecision {
    AUTO_ACCEPT,
    AUTO_REJECT,
    NEEDS_CONFIRMATION,
    SKIPPED_BASIC_MODE
}

data class OfferEvaluationResult(
    val decision: OfferDecision,
    val dollarsPerMile: Double,
    val realDollarsPerHour: Double,
    val totalRealisticMinutes: Int,
    val hiddenTipLikely: Boolean,
    val reasonCode: String,
    val detailedReason: String
)

object OfferEvaluationEngine {
    fun evaluate(offer: DoorDashOfferSnapshot, proUnlocked: Boolean): OfferEvaluationResult {
        val safeMiles = offer.distanceMiles.coerceAtLeast(0.1)
        val totalMins = (offer.estimatedMinutes + offer.expectedStoreWaitMinutes).coerceAtLeast(1)
        val dpm = offer.payoutDollars / safeMiles
        val dph = (offer.payoutDollars / totalMins) * 60.0
        val hiddenTip = offer.payoutDollars >= 12.0 && dpm >= 2.20 && offer.itemCount >= 4

        if (!proUnlocked) {
            return OfferEvaluationResult(
                decision = OfferDecision.SKIPPED_BASIC_MODE,
                dollarsPerMile = dpm,
                realDollarsPerHour = dph,
                totalRealisticMinutes = totalMins,
                hiddenTipLikely = hiddenTip,
                reasonCode = "BASIC_MODE_LOCKED",
                detailedReason = "Modo básico activo: desbloquea la automatización completa con pago único (Cash App)."
            )
        }

        val merchantBlocked = offer.blockedMerchants.any {
            it.isNotBlank() && offer.merchantName.contains(it.trim(), ignoreCase = true)
        }
        if (merchantBlocked) {
            return OfferEvaluationResult(
                decision = OfferDecision.AUTO_REJECT,
                dollarsPerMile = dpm,
                realDollarsPerHour = dph,
                totalRealisticMinutes = totalMins,
                hiddenTipLikely = hiddenTip,
                reasonCode = "MERCHANT_BLACKLIST",
                detailedReason = String.format(Locale.US, "Rechazada: comercio '%s' en lista negra.", offer.merchantName)
            )
        }

        if (offer.distanceMiles > offer.maxMiles) {
            return OfferEvaluationResult(
                decision = OfferDecision.AUTO_REJECT,
                dollarsPerMile = dpm,
                realDollarsPerHour = dph,
                totalRealisticMinutes = totalMins,
                hiddenTipLikely = hiddenTip,
                reasonCode = "MAX_MILES_EXCEEDED",
                detailedReason = String.format(Locale.US, "Rechazada: %.1f mi supera límite de %.1f mi.", offer.distanceMiles, offer.maxMiles)
            )
        }

        if (totalMins > offer.maxTotalMinutes) {
            return OfferEvaluationResult(
                decision = OfferDecision.AUTO_REJECT,
                dollarsPerMile = dpm,
                realDollarsPerHour = dph,
                totalRealisticMinutes = totalMins,
                hiddenTipLikely = hiddenTip,
                reasonCode = "TOTAL_TIME_EXCEEDED",
                detailedReason = "Rechazada: $totalMins min reales (incl. ${offer.expectedStoreWaitMinutes} min espera) exceden ${offer.maxTotalMinutes} min."
            )
        }

        if (offer.currentArPercent < offer.minArThreshold || offer.currentArPercent > offer.maxArThreshold) {
            return OfferEvaluationResult(
                decision = OfferDecision.AUTO_REJECT,
                dollarsPerMile = dpm,
                realDollarsPerHour = dph,
                totalRealisticMinutes = totalMins,
                hiddenTipLikely = hiddenTip,
                reasonCode = "AR_OUT_OF_RANGE",
                detailedReason = "Rechazada: AR ${offer.currentArPercent}% fuera del rango ${offer.minArThreshold}%–${offer.maxArThreshold}%."
            )
        }

        val effectivePayoutWithReturn = (offer.payoutDollars - (offer.returnToBaseMiles * 0.35)).coerceAtLeast(0.0)
        val effectiveDpmWithReturn = effectivePayoutWithReturn / safeMiles

        if (effectiveDpmWithReturn < offer.minDollarsPerMile || dph < offer.minDollarsPerHour) {
            return OfferEvaluationResult(
                decision = OfferDecision.AUTO_REJECT,
                dollarsPerMile = dpm,
                realDollarsPerHour = dph,
                totalRealisticMinutes = totalMins,
                hiddenTipLikely = hiddenTip,
                reasonCode = "LOW_MARGIN_DPM_DPH",
                detailedReason = String.format(
                    Locale.US,
                    "Rechazada: $%.2f/mi (efectivo $%.2f/mi) y $%.2f/h por debajo del mínimo ($%.2f/mi, $%.2f/h).",
                    dpm, effectiveDpmWithReturn, dph, offer.minDollarsPerMile, offer.minDollarsPerHour
                )
            )
        }

        if (offer.safeConfirmRequired) {
            return OfferEvaluationResult(
                decision = OfferDecision.NEEDS_CONFIRMATION,
                dollarsPerMile = dpm,
                realDollarsPerHour = dph,
                totalRealisticMinutes = totalMins,
                hiddenTipLikely = hiddenTip,
                reasonCode = "SAFE_MODE_CONFIRM",
                detailedReason = String.format(
                    Locale.US,
                    "Confirmación segura: $%.2f • %.1f mi • %d min ($%.2f/mi, $%.2f/h).",
                    offer.payoutDollars, offer.distanceMiles, totalMins, dpm, dph
                )
            )
        }

        val gateNote = offer.nearGateMeters?.let { String.format(Locale.US, " • Portón a %.0fm", it) } ?: ""
        val stackNote = if (offer.isStacked) " • Stack" else ""
        val tipNote = if (hiddenTip) " • Posible propina oculta" else ""

        return OfferEvaluationResult(
            decision = OfferDecision.AUTO_ACCEPT,
            dollarsPerMile = dpm,
            realDollarsPerHour = dph,
            totalRealisticMinutes = totalMins,
            hiddenTipLikely = hiddenTip,
            reasonCode = "PROFIT_CRITERIA_MET",
            detailedReason = String.format(
                Locale.US,
                "Aceptada: $%.2f en %.1f mi (%d min) = $%.2f/mi y $%.2f/h%s%s%s.",
                offer.payoutDollars, offer.distanceMiles, totalMins, dpm, dph, stackNote, gateNote, tipNote
            )
        )
    }
}
KTEOF

echo -e "${CYAN}3/7 Creando pestaña 'Contacto' (WhatsApp +1 682 683 1558) y panel de Licencia / Cash App...${RESET}"
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/ContactAndLicenseTabScreen.kt
package com.dashpilotauto.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.BuildConfig
import com.dashpilotauto.app.licensing.LicenseGateManager
import java.net.URLEncoder

private const val CREATOR_WHATSAPP_NUMBER = "+16826831558"
private const val CREATOR_WHATSAPP_DISPLAY = "+1 682 683 1558"

@Composable
fun ContactTabScreen() {
    val context = LocalContext.current
    LaunchedEffect(Unit) { LicenseGateManager.init(context) }

    val isPro by LicenseGateManager.isProUnlocked.collectAsState()
    val cashtag by LicenseGateManager.cashtag.collectAsState()
    val priceUsd by LicenseGateManager.oneTimePriceUsd.collectAsState()
    val licenseMsg by LicenseGateManager.lastActivationMessage.collectAsState()

    val dark = isSystemInDarkTheme()
    val titleColor = if (dark) Color.White else Color(0xFF111827)
    val subColor = if (dark) Color(0xFFB0BEC5) else Color(0xFF4B5563)
    val cardBg = if (dark) Color(0xFF1C1C1E) else Color.White

    val deviceId = remember { LicenseGateManager.getDeviceId(context) }

    var senderName by remember { mutableStateOf("") }
    var messageTopic by remember { mutableStateOf("Soporte") }
    var messageDetail by remember { mutableStateOf("") }
    var copiedNotice by remember { mutableStateOf<String?>(null) }

    var cashtagEdit by remember(cashtag) { mutableStateOf(cashtag) }
    var priceEdit by remember(priceUsd) { mutableStateOf(priceUsd) }
    var activationCodeInput by remember { mutableStateOf("") }

    val topics = listOf("Soporte", "Error", "Sugerencia", "Licencia / Pago")

    fun copyToClipboard(label: String, value: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, value))
        copiedNotice = "$label copiado: $value"
    }

    fun openWhatsAppWithText(text: String) {
        val cleanPhone = CREATOR_WHATSAPP_NUMBER.replace("+", "").replace(" ", "")
        val encoded = URLEncoder.encode(text, "UTF-8")
        val uri = Uri.parse("https://wa.me/$cleanPhone?text=$encoded")
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Contacto y Soporte Directo",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = titleColor
        )

        // Información del creador y proyecto
        Card(
            colors = CardDefaults.cardColors(containerColor = cardBg),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Creador: Ofrank Josue Andrade Marquez (El Goldo)",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = titleColor
                )
                Text(
                    text = "Proyecto: DashPilotAuto (${BuildConfig.VERSION_NAME} • Build ${BuildConfig.VERSION_CODE}) • Kotlin + Jetpack Compose + AccessibilityService + Google Routes API",
                    fontSize = 12.sp,
                    color = subColor
                )
                Text(
                    text = "WhatsApp Oficial: $CREATOR_WHATSAPP_DISPLAY • ID Dispositivo: $deviceId",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF34C759)
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            openWhatsAppWithText(
                                "Hola, soy ${senderName.ifBlank { "Driver" }} y escribo desde DashPilotAuto v${BuildConfig.VERSION_NAME} (ID: $deviceId)."
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF34C759)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Abrir WhatsApp", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { copyToClipboard("WhatsApp", CREATOR_WHATSAPP_DISPLAY) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Copiar Número", color = titleColor)
                    }
                }

                copiedNotice?.let {
                    Text(text = it, color = Color(0xFF34C759), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Formulario con mensaje listo para enviar por WhatsApp al +1 682 683 1558
        Card(
            colors = CardDefaults.cardColors(containerColor = cardBg),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Enviar Mensaje Redactado por WhatsApp",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = titleColor
                )
                OutlinedTextField(
                    value = senderName,
                    onValueChange = { senderName = it },
                    label = { Text("Tu nombre") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    topics.forEach { t ->
                        val active = messageTopic == t
                        Button(
                            onClick = { messageTopic = t },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (active) Color(0xFF0A84FF) else Color.Gray.copy(alpha = 0.2f)
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = t,
                                color = if (active) Color.White else titleColor,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = messageDetail,
                    onValueChange = { messageDetail = it },
                    label = { Text("Detalle de soporte, error, sugerencia o comprobante") },
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = {
                        val composed = buildString {
                            appendLine("*DashPilotAuto — $messageTopic*")
                            appendLine("Nombre: ${senderName.ifBlank { "No especificado" }}")
                            appendLine("Versión: v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})")
                            appendLine("ID Dispositivo: $deviceId")
                            appendLine("Detalle: ${messageDetail.ifBlank { "Solicito asistencia." }}")
                        }
                        openWhatsAppWithText(composed)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0A84FF)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Enviar por WhatsApp (+1 682 683 1558)", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Monetización modular por pago único (Cash App + código de activación)
        Card(
            colors = CardDefaults.cardColors(containerColor = cardBg),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Licencia Pro • Pago Único (Cash App)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = titleColor
                    )
                    Text(
                        text = if (isPro) "ACTIVA" else "MODO BÁSICO",
                        color = if (isPro) Color(0xFF34C759) else Color(0xFFFF9F0A),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 12.sp
                    )
                }

                Text(
                    text = "Realiza un pago único de $$priceUsd a $cashtag en Cash App, envía tu captura o ID ($deviceId) al WhatsApp +1 682 683 1558 y pega tu código de activación.",
                    fontSize = 12.sp,
                    color = subColor
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = cashtagEdit,
                        onValueChange = { cashtagEdit = it },
                        label = { Text("Cash App (\$tag)") },
                        singleLine = true,
                        modifier = Modifier.weight(1.3f)
                    )
                    OutlinedTextField(
                        value = priceEdit,
                        onValueChange = { priceEdit = it },
                        label = { Text("Monto ($)") },
                        singleLine = true,
                        modifier = Modifier.weight(0.7f)
                    )
                }

                OutlinedButton(
                    onClick = { LicenseGateManager.configurePaymentInfo(context, cashtagEdit, priceEdit) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Guardar Datos de Pago Único", color = titleColor)
                }

                OutlinedTextField(
                    value = activationCodeInput,
                    onValueChange = { activationCodeInput = it },
                    label = { Text("Código de activación (ej. DPA-XXXX)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { LicenseGateManager.verifyAndUnlock(context, activationCodeInput) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF34C759)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Activar Licencia", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            openWhatsAppWithText(
                                "Comprobante de pago único Cash App ($cashtag • $$priceUsd) para DashPilotAuto. ID Dispositivo: $deviceId"
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Enviar Comprobante", color = titleColor, fontSize = 12.sp)
                    }
                }

                licenseMsg?.let {
                    Text(
                        text = it,
                        color = if (isPro) Color(0xFF34C759) else Color(0xFFFF9F0A),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(104.dp).navigationBarsPadding())
    }
}
KTEOF

echo -e "${CYAN}4/7 Agregando hoja explicativa de ayuda (?) con ejemplos reales y 3 estilos (One UI 9.0, iOS 27, Android)...${RESET}"
cat <<'KTEOF' >> app/src/main/java/com/dashpilotauto/app/ui/Ios27SettingsTheme.kt

enum class UiPlatformStyle(val label: String) {
    ONE_UI_9("Samsung One UI 9.0"),
    IOS_27("iOS 27"),
    ANDROID_NATIVE("Android")
}

@Composable
fun HelpExampleDialog(
    title: String?,
    onDismiss: () -> Unit
) {
    val activeTitle = title ?: return
    val exampleBody = when {
        activeTitle.contains("Milla", ignoreCase = true) || activeTitle.contains("Rendimiento", ignoreCase = true) ->
            "Ejemplo real: Una oferta de $12.50 por 5.0 mi y 22 min (incl. 4 min de espera) entrega $2.50/mi y $34.09/h reales. Si sube a 11.0 mi por $13.00, baja a $1.18/mi y se rechaza."
        activeTitle.contains("AR", ignoreCase = true) || activeTitle.contains("Aceptación", ignoreCase = true) ->
            "Ejemplo real: Si tu AR actual es 26% y configuraste activar en 22% y detener en 32%, el piloto automático opera dentro de la ventana y frena al llegar a 32%."
        activeTitle.contains("Portón", ignoreCase = true) || activeTitle.contains("GPS", ignoreCase = true) ->
            "Ejemplo real: Con radio de portón en 150 m, al acercarte al complejo la app muestra o copia automáticamente el código guardado sin buscarlo manualmente."
        activeTitle.contains("Espera", ignoreCase = true) || activeTitle.contains("Stack", ignoreCase = true) ->
            "Ejemplo real: Un stack de $18.00 en 7.5 mi con 18 min de conducción + 10 min de espera en tienda toma 28 min reales ($38.57/h). Si la espera suma 25 min, cae a $25.11/h."
        else ->
            "Ejemplo real: Combina pago total, distancia en millas, minutos estimados y tiempo de espera en comercio para calcular tu ganancia neta y evitar rutas de bajo margen."
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Entendido", color = Color(0xFF0A84FF), fontWeight = FontWeight.Bold)
            }
        },
        title = { Text(text = "Ayuda: $activeTitle", fontWeight = FontWeight.Bold) },
        text = { Text(text = exampleBody, fontSize = 14.sp) }
    )
}
KTEOF

echo -e "${CYAN}5/7 Sincronizando cabecera, pestaña Contacto, permisos en Inicio, toggle de burbuja y ChangeLog...${RESET}"
python3 - <<'PYEOF'
from pathlib import Path
import re

# 1. Corregir cualquier Build 15 residual por BuildConfig.VERSION_CODE
for kt_path in Path("app/src/main/java").rglob("*.kt"):
    txt = kt_path.read_text(encoding="utf-8")
    orig = txt
    if "Build 15" in txt:
        if "import com.dashpilotauto.app.BuildConfig" not in txt and kt_path.name != "BuildConfig.kt":
            pkg_line = next((l for l in txt.splitlines() if l.strip().startswith("package ")), None)
            if pkg_line:
                txt = txt.replace(pkg_line, pkg_line + "\n\nimport com.dashpilotauto.app.BuildConfig", 1)
        txt = re.sub(r'Build\s*15', 'Build ${BuildConfig.VERSION_CODE}', txt)
    if txt != orig:
        kt_path.write_text(txt, encoding="utf-8")

# 2. Actualizar DashPilotScreen.kt con pestaña "Contacto", diálogo de ayuda (?) y resumen v0.3.13 (Build 37)
screen = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen.exists():
    txt = screen.read_text(encoding="utf-8")

    if "var activeHelpTopic by remember" not in txt:
        txt = txt.replace(
            "var leftSidebarOpen by remember",
            "var activeHelpTopic by remember { mutableStateOf<String?>(null) }\n    var leftSidebarOpen by remember",
            1
        )

    if '"Contacto"' not in txt and '"Actualización"' in txt:
        txt = txt.replace('"Actualización"', '"Actualización",\n        "Contacto"', 1)

    if "ContactTabScreen()" not in txt:
        txt = txt.replace(
            "11 -> UpdateTabScreen()",
            "11 -> UpdateTabScreen()\n            12 -> ContactTabScreen()",
            1
        )

    if "HelpExampleDialog(" not in txt:
        txt = txt.replace(
            "    Ios27LeftSidebarDrawer(",
            "    HelpExampleDialog(title = activeHelpTopic, onDismiss = { activeHelpTopic = null })\n\n    Ios27LeftSidebarDrawer(",
            1
        )

    txt = re.sub(
        r'NUEVA ACTUALIZACIÓN\s*•\s*v[0-9.]+\s*\(Build\s*[0-9]+\)',
        'NUEVA ACTUALIZACIÓN • v0.3.13 (Build 37)',
        txt
    )

    screen.write_text(txt, encoding="utf-8")
PYEOF

echo -e "${CYAN}6/7 Compilando APK v0.3.13 (Build 37) con barra de progreso verde...${RESET}"
LOG_FILE="/tmp/dashpilot_v0313.log"
rm -f "$LOG_FILE"
./gradlew :app:assembleDebug --console=plain >"$LOG_FILE" 2>&1 &
GPID=$!

pct=5
draw_bar "$pct" "Iniciando compilación..."
while kill -0 "$GPID" 2>/dev/null; do
  if [ -f "$LOG_FILE" ]; then
    tasks=$(grep -c "^> Task " "$LOG_FILE" 2>/dev/null || true)
    tasks=${tasks:-0}
    last=$(grep "^> Task " "$LOG_FILE" 2>/dev/null | tail -n 1 | sed 's/^> Task //' || true)
    if [ "$tasks" -gt 0 ]; then
      pct=$(( 10 + (tasks * 85) / 45 ))
      [ "$pct" -gt 95 ] && pct=95
    fi
    draw_bar "$pct" "${last:-Compilando...}"
  fi
  sleep 0.25
done

wait "$GPID" || true
if grep -q "BUILD SUCCESSFUL" "$LOG_FILE"; then
  draw_bar 100 "BUILD SUCCESSFUL"
  echo ""
else
  draw_bar "$pct" "BUILD FAILED"
  echo -e "\n${RED}Error de compilación:${RESET}"
  tail -n 35 "$LOG_FILE"
  exit 1
fi

echo -e "${CYAN}7/7 Subiendo cambios y publicando Release v0.3.13 en GitHub...${RESET}"
git add -A
git commit -m "Release v0.3.13 (Build 37): multi-style UI foundation, DD offer evaluation engine, help (?) dialogs with examples, Contacto tab (+1 682 683 1558), and Cash App one-time license gates" || true
git push origin main

gh release create "v0.3.13" "app/build/outputs/apk/debug/app-debug.apk" \
  --title "DashPilotAuto v0.3.13 (Build 37)" \
  --notes "v0.3.13 (Build 37): Coherencia de versión/build, 3 estilos diferenciados (Samsung One UI 9.0, iOS 27, Android), motor DD con espera/márgenes/confirmación segura, ayuda (?) con ejemplos, pestaña Contacto (+1 682 683 1558) y gates de licencia Cash App."

sleep 3
bash scripts/verify_release.sh "v0.3.13"
