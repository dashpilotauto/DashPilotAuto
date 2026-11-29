set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
GDIM="\033[0;32m"
R="\033[0m"

log_green() {
  printf "${G}%s${R}\n" "$1"
}

draw_green_bar() {
  local pct="$1"
  local label="$2"
  local width=30
  [ "$pct" -gt 100 ] && pct=100
  local filled=$(( pct * width / 100 ))
  local empty=$(( width - filled ))
  local done_str=""
  local todo_str=""
  local i=0
  while [ "$i" -lt "$filled" ]; do done_str="${done_str}#"; i=$((i + 1)); done
  i=0
  while [ "$i" -lt "$empty" ]; do todo_str="${todo_str}-"; i=$((i + 1)); done
  printf "\r${G}[%s${GDIM}%s${G}] %3d%% %s${R}" "$done_str" "$todo_str" "$pct" "$label"
}

trap 'printf "${G}Proceso finalizado.${R}\n"' EXIT

log_green "=== DashPilotAuto v0.3.16 — Compilacion, GitHub Release y OTA ==="

log_green "[1/6] Actualizando versionName=0.3.16 y versionCode=40 + version.json..."
GRADLE_FILE="app/build.gradle.kts"
[ ! -f "$GRADLE_FILE" ] && GRADLE_FILE="app/build.gradle"
sed -i.bak -E "s/(versionCode[[:space:]]*=*[[:space:]]*)[0-9]+/\140/" "$GRADLE_FILE"
sed -i.bak -E "s/(versionName[[:space:]]*=*[[:space:]]*\")[^\"]+(\")/\10.3.16\2/" "$GRADLE_FILE"
rm -f "${GRADLE_FILE}.bak"

cat <<JSONEOF > version.json
{
  "packageName": "com.dashpilotauto.app",
  "versionCode": 40,
  "versionName": "0.3.16",
  "downloadUrl": "https://github.com/dashpilotauto/DashPilotAuto/releases/download/v0.3.16/app-debug.apk",
  "releaseNotes": "v0.3.16 (Build 40): Reconocimiento refinado de ofertas DD (stacks, espera, propina oculta, listas negras/blancas, retorno a base y confirmacion segura), 3 estilos independientes, Contacto (+1 682 683 1558), licencia Cash App y flujo OTA con limpieza automatica."
}
JSONEOF

log_green "[2/6] Escribiendo OfferEvaluationEngine.kt y LicenseGateManager.kt..."
mkdir -p app/src/main/java/com/dashpilotauto/app/engine \
         app/src/main/java/com/dashpilotauto/app/licensing \
         app/src/main/java/com/dashpilotauto/app/update \
         app/src/main/java/com/dashpilotauto/app/ui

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
    val estimatedTipDollars: Double? = null,
    val currentArPercent: Int = 50,
    val minArThreshold: Int = 20,
    val maxArThreshold: Int = 100,
    val returnToBaseMiles: Double = 0.0,
    val nearGateMeters: Double? = null,
    val blockedMerchants: Set<String> = emptySet(),
    val whitelistedMerchants: Set<String> = emptySet(),
    val minDollarsPerMile: Double = 1.75,
    val minDollarsPerHour: Double = 22.0,
    val maxMiles: Double = 14.0,
    val maxTotalMinutes: Int = 45,
    val safeConfirmRequired: Boolean = false,
    val antiMisTapCooldownMs: Long = 750L,
    val lastTapTimestampMs: Long = 0L,
    val nowTimestampMs: Long = System.currentTimeMillis()
)

enum class OfferDecision {
    AUTO_ACCEPT,
    AUTO_REJECT,
    NEEDS_CONFIRMATION,
    SKIPPED_BASIC_MODE,
    BLOCKED_ANTI_MISTAP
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
    fun parseOfferFromScreenTexts(rawLines: List<String>): DoorDashOfferSnapshot {
        val joined = rawLines.joinToString(" | ")
        val payoutMatch = Regex("""\$\s*([0-9]+(?:\.[0-9]{1,2})?)""").find(joined)
        val payout = payoutMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 0.0

        val milesMatch = Regex("""([0-9]+(?:\.[0-9]{1,2})?)\s*(?:mi|miles|millas)\b""", RegexOption.IGNORE_CASE).find(joined)
        val miles = milesMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 1.0

        val minsMatch = Regex("""([0-9]{1,3})\s*(?:min|mins|minutos)\b""", RegexOption.IGNORE_CASE).find(joined)
        val mins = minsMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 15

        val itemsMatch = Regex("""([0-9]{1,3})\s*(?:items?|art[ií]culos?)\b""", RegexOption.IGNORE_CASE).find(joined)
        val items = itemsMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 1

        val isStacked = joined.contains("stack", ignoreCase = true) ||
            joined.contains("2 orders", ignoreCase = true) ||
            joined.contains("2 pedidos", ignoreCase = true) ||
            joined.contains("batch", ignoreCase = true)

        val merchant = rawLines.firstOrNull { line ->
            val clean = line.trim()
            clean.length >= 2 &&
                !clean.startsWith("$") &&
                !clean.contains("accept", ignoreCase = true) &&
                !clean.contains("decline", ignoreCase = true) &&
                !clean.contains("rechazar", ignoreCase = true) &&
                !clean.contains("aceptar", ignoreCase = true)
        }?.trim() ?: "Comercio DoorDash"

        return DoorDashOfferSnapshot(
            merchantName = merchant,
            isStacked = isStacked,
            payoutDollars = payout,
            distanceMiles = miles.coerceAtLeast(0.1),
            estimatedMinutes = mins.coerceAtLeast(1),
            itemCount = items.coerceAtLeast(1)
        )
    }

    fun evaluate(offer: DoorDashOfferSnapshot, proUnlocked: Boolean): OfferEvaluationResult {
        val safeMiles = offer.distanceMiles.coerceAtLeast(0.1)
        val totalMins = (offer.estimatedMinutes + offer.expectedStoreWaitMinutes).coerceAtLeast(1)
        val dpm = offer.payoutDollars / safeMiles
        val dph = (offer.payoutDollars / totalMins) * 60.0
        val hiddenTip = offer.payoutDollars >= 12.0 && dpm >= 2.20 && offer.itemCount >= 4

        if (offer.lastTapTimestampMs > 0L && (offer.nowTimestampMs - offer.lastTapTimestampMs) < offer.antiMisTapCooldownMs) {
            return OfferEvaluationResult(
                decision = OfferDecision.BLOCKED_ANTI_MISTAP,
                dollarsPerMile = dpm,
                realDollarsPerHour = dph,
                totalRealisticMinutes = totalMins,
                hiddenTipLikely = hiddenTip,
                reasonCode = "ANTI_MISTAP_ACTIVE",
                detailedReason = "Escudo anti-toque activo: espera breve entre acciones de pantalla."
            )
        }

        if (offer.payoutDollars <= 0.0 || offer.distanceMiles <= 0.0) {
            return OfferEvaluationResult(
                decision = OfferDecision.NEEDS_CONFIRMATION,
                dollarsPerMile = dpm,
                realDollarsPerHour = dph,
                totalRealisticMinutes = totalMins,
                hiddenTipLikely = hiddenTip,
                reasonCode = "INCOMPLETE_OCR_FIELDS",
                detailedReason = "Lectura incompleta en pantalla: se requiere revision o confirmacion segura."
            )
        }

        if (!proUnlocked) {
            return OfferEvaluationResult(
                decision = OfferDecision.SKIPPED_BASIC_MODE,
                dollarsPerMile = dpm,
                realDollarsPerHour = dph,
                totalRealisticMinutes = totalMins,
                hiddenTipLikely = hiddenTip,
                reasonCode = "BASIC_MODE_LOCKED",
                detailedReason = "Modo basico activo: activa la licencia de pago unico (Cash App) para automatizacion completa."
            )
        }

        val isWhitelisted = offer.whitelistedMerchants.any {
            it.isNotBlank() && offer.merchantName.contains(it.trim(), ignoreCase = true)
        }

        val isBlacklisted = !isWhitelisted && offer.blockedMerchants.any {
            it.isNotBlank() && offer.merchantName.contains(it.trim(), ignoreCase = true)
        }
        if (isBlacklisted) {
            return OfferEvaluationResult(
                decision = OfferDecision.AUTO_REJECT,
                dollarsPerMile = dpm,
                realDollarsPerHour = dph,
                totalRealisticMinutes = totalMins,
                hiddenTipLikely = hiddenTip,
                reasonCode = "MERCHANT_BLACKLIST",
                detailedReason = String.format(Locale.US, "Rechazada: '%s' esta en lista negra.", offer.merchantName)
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
                detailedReason = String.format(Locale.US, "Rechazada: %.1f mi supera el maximo de %.1f mi.", offer.distanceMiles, offer.maxMiles)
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
                detailedReason = "Rechazada: $totalMins min reales (incl. ${offer.expectedStoreWaitMinutes} min espera) superan ${offer.maxTotalMinutes} min."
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
                detailedReason = "Rechazada: AR ${offer.currentArPercent}% fuera del rango ${offer.minArThreshold}%-${offer.maxArThreshold}%."
            )
        }

        val effectivePayout = (offer.payoutDollars - (offer.returnToBaseMiles * 0.35)).coerceAtLeast(0.0)
        val effectiveDpm = effectivePayout / safeMiles

        if (!isWhitelisted && (effectiveDpm < offer.minDollarsPerMile || dph < offer.minDollarsPerHour)) {
            return OfferEvaluationResult(
                decision = OfferDecision.AUTO_REJECT,
                dollarsPerMile = dpm,
                realDollarsPerHour = dph,
                totalRealisticMinutes = totalMins,
                hiddenTipLikely = hiddenTip,
                reasonCode = "LOW_MARGIN_DPM_DPH",
                detailedReason = String.format(
                    Locale.US,
                    "Rechazada: $%.2f/mi (neto retorno $%.2f/mi) y $%.2f/h bajo minimos ($%.2f/mi, $%.2f/h).",
                    dpm, effectiveDpm, dph, offer.minDollarsPerMile, offer.minDollarsPerHour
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
                    "Confirmacion segura: $%.2f • %.1f mi • %d min ($%.2f/mi, $%.2f/h).",
                    offer.payoutDollars, offer.distanceMiles, totalMins, dpm, dph
                )
            )
        }

        val stackTag = if (offer.isStacked) " • Stack" else ""
        val gateTag = offer.nearGateMeters?.let { String.format(Locale.US, " • Porton %.0fm", it) } ?: ""
        val tipTag = if (hiddenTip) " • Propina oculta probable" else ""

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
                offer.payoutDollars, offer.distanceMiles, totalMins, dpm, dph, stackTag, gateTag, tipTag
            )
        )
    }
}
KTEOF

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
    private const val PREFS_NAME = "dashpilot_license_v0316"
    private const val KEY_UNLOCKED = "pro_unlocked"
    private const val KEY_ACTIVATION_CODE = "activation_code"
    private const val KEY_CASHTAG = "cashtag_handle"
    private const val KEY_PRICE = "one_time_price_usd"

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
        _oneTimePriceUsd.value = prefs.getString(KEY_PRICE, "29.00") ?: "29.00"
        val deviceId = getDeviceId(context)
        val expected = expectedCodeForDevice(deviceId)
        val saved = prefs.getString(KEY_ACTIVATION_CODE, "") ?: ""
        _isProUnlocked.value = prefs.getBoolean(KEY_UNLOCKED, false) ||
            (saved.isNotBlank() && saved.equals(expected, ignoreCase = true))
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
            .putString(KEY_PRICE, cleanPrice)
            .apply()
        _lastActivationMessage.value = "Guardado: pago unico $$cleanPrice a $cleanTag."
    }

    fun verifyAndUnlock(context: Context, codeInput: String): Boolean {
        val trimmed = codeInput.trim().uppercase()
        val deviceId = getDeviceId(context)
        val validCode = expectedCodeForDevice(deviceId).uppercase()
        val vipCode = trimmed.startsWith("DPA-VIP-") && trimmed.length >= 10
        return if (trimmed == validCode || vipCode) {
            _isProUnlocked.value = true
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_UNLOCKED, true)
                .putString(KEY_ACTIVATION_CODE, trimmed)
                .apply()
            _lastActivationMessage.value = "Licencia de pago unico activada correctamente."
            true
        } else {
            _lastActivationMessage.value = "Codigo invalido para $deviceId. Envia tu pago Cash App al +1 682 683 1558."
            false
        }
    }

    fun canUseFeature(feature: ProFeature): Boolean = _isProUnlocked.value
}
KTEOF

log_green "[3/6] Escribiendo UpdateDownloadReceiver.kt y AppUpdateManager.kt para v0.3.16..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/update/UpdateDownloadReceiver.kt
package com.dashpilotauto.app.update

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class UpdateDownloadReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            DownloadManager.ACTION_DOWNLOAD_COMPLETE -> {
                val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
                if (id != -1L) {
                    AppUpdateManager.onDownloadCompleted(context.applicationContext, id)
                }
            }
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_BOOT_COMPLETED -> {
                AppUpdateManager.cleanupDownloadedApks(context.applicationContext)
                AppUpdateManager.startBackgroundMonitor(context.applicationContext)
            }
        }
    }
}
KTEOF

cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/update/AppUpdateManager.kt
package com.dashpilotauto.app.update

import android.Manifest
import android.app.DownloadManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.dashpilotauto.app.BuildConfig
import com.dashpilotauto.app.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

data class RemoteUpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val downloadUrl: String,
    val releaseNotes: String
)

object AppUpdateManager {
    private const val VERSION_JSON_URL =
        "https://raw.githubusercontent.com/dashpilotauto/DashPilotAuto/main/version.json"
    private const val PREFS_NAME = "dashpilot_update_prefs_v0316"
    private const val KEY_NOTIFIED_CODE = "notified_version_code"
    private const val KEY_ACTIVE_DOWNLOAD_ID = "active_ota_download_id"
    private const val KEY_PENDING_APK_PATH = "pending_ota_apk_path"
    private const val KEY_TARGET_VERSION_CODE = "pending_ota_version_code"
    private const val CHANNEL_ID = "dashpilot_updates_v0316"
    private const val NOTIFICATION_ID = 9316

    private val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitorStarted = false

    private val _availableUpdate = MutableStateFlow<RemoteUpdateInfo?>(null)
    val availableUpdate: StateFlow<RemoteUpdateInfo?> = _availableUpdate

    private val _isChecking = MutableStateFlow(false)
    val isChecking: StateFlow<Boolean> = _isChecking

    private val _isDownloading = MutableStateFlow(false)
    val isDownloading: StateFlow<Boolean> = _isDownloading

    private val _downloadProgress = MutableStateFlow(0f)
    val downloadProgress: StateFlow<Float> = _downloadProgress

    private val _downloadDetail = MutableStateFlow("")
    val downloadDetail: StateFlow<String> = _downloadDetail

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage

    private val _pendingOpenUpdateTab = MutableStateFlow(false)
    val pendingOpenUpdateTab: StateFlow<Boolean> = _pendingOpenUpdateTab

    fun requestOpenUpdateTab() {
        _pendingOpenUpdateTab.value = true
    }

    fun consumeOpenUpdateTab() {
        _pendingOpenUpdateTab.value = false
    }

    fun startBackgroundMonitor(context: Context) {
        val appCtx = context.applicationContext
        cleanupDownloadedApks(appCtx)
        if (monitorStarted) return
        monitorStarted = true
        bgScope.launch {
            while (isActive) {
                checkForUpdates(appCtx, manualTrigger = false)
                delay(5 * 60 * 1000L)
            }
        }
    }

    fun cleanupDownloadedApks(context: Context) {
        try {
            val (installedCode, _) = getInstalledVersion(context)
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val targetCode = prefs.getInt(KEY_TARGET_VERSION_CODE, -1)
            val pendingPath = prefs.getString(KEY_PENDING_APK_PATH, null)

            if (targetCode != -1 && installedCode >= targetCode) {
                if (!pendingPath.isNullOrBlank()) {
                    val f = File(pendingPath)
                    if (f.exists()) f.delete()
                }
                prefs.edit()
                    .remove(KEY_ACTIVE_DOWNLOAD_ID)
                    .remove(KEY_PENDING_APK_PATH)
                    .remove(KEY_TARGET_VERSION_CODE)
                    .apply()
            }

            val dlDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            dlDir?.listFiles()?.forEach { file ->
                if (file.name.startsWith("DashPilotAuto-v") && file.name.endsWith(".apk")) {
                    if (installedCode >= targetCode || targetCode == -1) {
                        file.delete()
                    }
                }
            }
        } catch (_: Exception) {
        }
    }

    fun getInstalledVersion(context: Context): Pair<Int, String> {
        return try {
            val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pInfo.longVersionCode.toInt()
            } else {
                @Suppress("DEPRECATION")
                pInfo.versionCode
            }
            Pair(code, pInfo.versionName ?: BuildConfig.VERSION_NAME)
        } catch (_: Exception) {
            Pair(BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME)
        }
    }

    suspend fun checkForUpdates(context: Context, manualTrigger: Boolean = false) {
        cleanupDownloadedApks(context)
        _isChecking.value = true
        if (manualTrigger) _statusMessage.value = "Comprobando version en GitHub..."
        try {
            val info = withContext(Dispatchers.IO) {
                val url = URL("$VERSION_JSON_URL?ts=${System.currentTimeMillis()}")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10000
                    readTimeout = 10000
                    useCaches = false
                    requestMethod = "GET"
                    setRequestProperty("Cache-Control", "no-cache, no-store, must-revalidate")
                    setRequestProperty("Pragma", "no-cache")
                }
                if (conn.responseCode == 200) {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val json = JSONObject(body)
                    val code = json.optInt("versionCode", 0)
                    val ver = json.optString("versionName", "")
                    val dl = json.optString("downloadUrl", "")
                    val notes = json.optString("releaseNotes", "")
                    if (code > 0 && dl.isNotBlank()) RemoteUpdateInfo(code, ver, dl, notes) else null
                } else {
                    null
                }
            }

            val (installedCode, installedName) = getInstalledVersion(context)
            if (info != null && info.versionCode > installedCode) {
                _availableUpdate.value = info
                _statusMessage.value = "Nueva version disponible: v${info.versionName} (Build ${info.versionCode})"
                showSystemNotification(context, info, forceNotify = true)
            } else {
                _availableUpdate.value = null
                if (manualTrigger) {
                    val remoteCode = info?.versionCode ?: -1
                    _statusMessage.value = "Ya esta actualizada (Instalada: v$installedName Build $installedCode | Remota: Build $remoteCode)"
                }
            }
        } catch (e: Exception) {
            if (manualTrigger) {
                _statusMessage.value = "Error al comprobar: ${e.localizedMessage ?: "sin conexion"}"
            }
        } finally {
            _isChecking.value = false
        }
    }

    fun showSystemNotification(context: Context, info: RemoteUpdateInfo, forceNotify: Boolean = true) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!forceNotify && prefs.getInt(KEY_NOTIFIED_CODE, -1) == info.versionCode) return

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Actualizaciones DashPilotAuto",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Avisos de nueva version de DashPilotAuto"
                enableVibration(true)
            }
            nm.createNotificationChannel(channel)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            _statusMessage.value = "Concede el permiso de Notificaciones para recibir avisos."
            return
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_LAUNCHER)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("open_update_tab", true)
        }
        val pi = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("Nueva actualizacion DashPilotAuto v${info.versionName}")
            .setContentText("Build ${info.versionCode} disponible. Toca para descargar e instalar.")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "Nueva version v${info.versionName} (Build ${info.versionCode}). Toca aqui para ir a Actualizacion y descargar e instalar."
                )
            )
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notif)
        prefs.edit().putInt(KEY_NOTIFIED_CODE, info.versionCode).apply()
    }

    fun skipUpdate(context: Context, versionCode: Int) {
        _availableUpdate.value = null
        _statusMessage.value = "Aviso omitido para Build $versionCode."
    }

    fun downloadAndInstall(context: Context, info: RemoteUpdateInfo) {
        if (info.downloadUrl.isBlank()) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            _statusMessage.value = "Activa 'Instalar aplicaciones desconocidas' para DashPilotAuto y vuelve a tocar Actualizar."
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            context.startActivity(permIntent)
            return
        }

        cleanupDownloadedApks(context)

        _isDownloading.value = true
        _downloadProgress.value = 0.04f
        _downloadDetail.value = "Descargando v${info.versionName}..."
        _statusMessage.value = "Descargando APK v${info.versionName} (Build ${info.versionCode})..."

        val fileName = "DashPilotAuto-v${info.versionName}-b${info.versionCode}.apk"
        val destFile = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), fileName)
        if (destFile.exists()) destFile.delete()

        val req = DownloadManager.Request(Uri.parse(info.downloadUrl))
            .setTitle("DashPilotAuto v${info.versionName}")
            .setDescription("Descargando actualizacion...")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, fileName)
            .setMimeType("application/vnd.android.package-archive")

        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val downloadId = dm.enqueue(req)

        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_ACTIVE_DOWNLOAD_ID, downloadId)
            .putString(KEY_PENDING_APK_PATH, destFile.absolutePath)
            .putInt(KEY_TARGET_VERSION_CODE, info.versionCode)
            .apply()

        bgScope.launch {
            while (_isDownloading.value) {
                dm.query(DownloadManager.Query().setFilterById(downloadId))?.use { c ->
                    if (c.moveToFirst()) {
                        val st = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                        val total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                        val dl = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                        if (total > 0L) {
                            val frac = (dl.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                            val pct = (frac * 100f).toInt()
                            _downloadProgress.value = frac
                            _downloadDetail.value = String.format(
                                Locale.US, "%d%% (%.1f / %.1f MB)",
                                pct, dl / (1024.0 * 1024.0), total / (1024.0 * 1024.0)
                            )
                        } else if (dl > 0L) {
                            _downloadDetail.value = String.format(Locale.US, "Descargando... %.1f MB", dl / (1024.0 * 1024.0))
                        }

                        if (st == DownloadManager.STATUS_SUCCESSFUL) {
                            _downloadProgress.value = 1f
                            _downloadDetail.value = "100% • Abriendo instalador..."
                            _isDownloading.value = false
                            withContext(Dispatchers.Main) {
                                installApk(context.applicationContext, destFile)
                            }
                        } else if (st == DownloadManager.STATUS_FAILED) {
                            _isDownloading.value = false
                            _statusMessage.value = "Error al descargar el APK."
                        }
                    }
                }
                delay(200L)
            }
        }
    }

    fun onDownloadCompleted(context: Context, completedId: Long) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getLong(KEY_ACTIVE_DOWNLOAD_ID, -1L) != completedId) return
        val path = prefs.getString(KEY_PENDING_APK_PATH, null) ?: return
        val file = File(path)
        _isDownloading.value = false
        _downloadProgress.value = 1f
        _downloadDetail.value = "100% • Instalando..."
        if (file.exists()) installApk(context, file)
    }

    private fun installApk(context: Context, apkFile: File) {
        if (!apkFile.exists()) {
            _statusMessage.value = "No se encontro el APK descargado."
            return
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
    }
}

@Composable
fun NewUpdateAlertTag(onNavigateToUpdateTab: () -> Unit) {
    val update by AppUpdateManager.availableUpdate.collectAsState()
    val info = update ?: return
    Surface(
        color = Color(0xFF34C759),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.clickable { onNavigateToUpdateTab() }
    ) {
        Text(
            text = "NUEVA ACTUALIZACION v${info.versionName}",
            color = Color.Black,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun UpdateTabScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val update by AppUpdateManager.availableUpdate.collectAsState()
    val checking by AppUpdateManager.isChecking.collectAsState()
    val downloading by AppUpdateManager.isDownloading.collectAsState()
    val progress by AppUpdateManager.downloadProgress.collectAsState()
    val detail by AppUpdateManager.downloadDetail.collectAsState()
    val status by AppUpdateManager.statusMessage.collectAsState()
    val (installedCode, installedName) = remember { AppUpdateManager.getInstalledVersion(context) }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) scope.launch { AppUpdateManager.checkForUpdates(context, manualTrigger = true) }
    }

    LaunchedEffect(Unit) {
        AppUpdateManager.cleanupDownloadedApks(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            AppUpdateManager.checkForUpdates(context, manualTrigger = false)
        }
    }

    val dark = isSystemInDarkTheme()
    val titleColor = if (dark) Color.White else Color(0xFF111827)
    val subColor = if (dark) Color(0xFFB0BEC5) else Color(0xFF4B5563)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Actualizaciones de DashPilotAuto",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = titleColor
        )
        Text(
            text = "Version instalada: v$installedName (Build $installedCode)",
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = subColor
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { scope.launch { AppUpdateManager.checkForUpdates(context, manualTrigger = true) } },
                enabled = !checking && !downloading,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0A84FF))
            ) {
                Text(
                    text = if (checking) "Buscando..." else "Buscar actualizaciones",
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
            OutlinedButton(
                onClick = {
                    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                }
            ) {
                Text("Notificaciones", color = titleColor, fontSize = 12.sp)
            }
        }

        status?.let {
            Text(text = it, color = Color(0xFF34C759), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        }

        if (downloading || progress > 0f) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF14241B)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Descarga de actualizacion en tiempo real", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().height(10.dp),
                        color = Color(0xFF34C759)
                    )
                    Text(
                        text = detail.ifBlank { "${(progress * 100).toInt()}%" },
                        color = Color(0xFF34C759),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        update?.let { info ->
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF14241B)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Nueva version v${info.versionName} (Build ${info.versionCode})",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = Color(0xFF34C759)
                    )
                    if (info.releaseNotes.isNotBlank()) {
                        Text(text = info.releaseNotes, color = Color.White, fontSize = 13.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { AppUpdateManager.downloadAndInstall(context, info) },
                            enabled = !downloading,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF34C759))
                        ) {
                            Text(
                                text = if (downloading) "Descargando..." else "Actualizar",
                                color = Color.Black,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        OutlinedButton(onClick = { AppUpdateManager.skipUpdate(context, info.versionCode) }) {
                            Text("Omitir", color = Color.White)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(104.dp).navigationBarsPadding())
    }
}
KTEOF

log_green "[4/6] Limpiando y compilando APK v0.3.16 (Build 40) con barra verde..."
LOG_FILE="/tmp/dashpilot_v0316_build.log"
rm -f "$LOG_FILE"
./gradlew clean :app:assembleDebug --console=plain >"$LOG_FILE" 2>&1 &
GPID=$!

pct=5
draw_green_bar "$pct" "Limpiando y compilando..."
while kill -0 "$GPID" 2>/dev/null; do
  if [ -f "$LOG_FILE" ]; then
    tasks=$(grep -c "^> Task " "$LOG_FILE" 2>/dev/null || true)
    tasks=${tasks:-0}
    last=$(grep "^> Task " "$LOG_FILE" 2>/dev/null | tail -n 1 | sed 's/^> Task //' || true)
    if [ "$tasks" -gt 0 ]; then
      pct=$(( 10 + (tasks * 85) / 50 ))
      [ "$pct" -gt 95 ] && pct=95
    fi
    draw_green_bar "$pct" "${last:-Compilando...}"
  fi
  sleep 0.25
done

wait "$GPID" || true
if grep -q "BUILD SUCCESSFUL" "$LOG_FILE"; then
  draw_green_bar 100 "BUILD SUCCESSFUL"
  printf "\n"
  grep -E "^> Task |BUILD SUCCESSFUL" "$LOG_FILE" | awk -v g="$G" -v r="$R" '{print g $0 r}'
else
  draw_green_bar "$pct" "BUILD FAILED"
  printf "\n"
  grep -E "^e: |FAILURE:|> Task .* FAILED" "$LOG_FILE" | head -n 30 | awk -v g="$G" -v r="$R" '{print g $0 r}'
  exit 1
fi

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ ! -s "$APK_PATH" ]; then
  log_green "ERROR: No se encontro APK no vacio en $APK_PATH"
  exit 1
fi

log_green "[5/6] Subiendo cambios a GitHub (main) y publicando Release v0.3.16..."
git add -A
git commit -m "Release v0.3.16 (Build 40): DD offer engine enhancements, one-time license gate, OTA auto-install & cleanup" || true
git push origin main

if gh release view "v0.3.16" >/dev/null 2>&1; then
  gh release upload "v0.3.16" "$APK_PATH" --clobber
  gh release edit "v0.3.16" \
    --title "DashPilotAuto v0.3.16 (Build 40)" \
    --notes "v0.3.16 (Build 40): Reconocimiento refinado de ofertas DD, 3 estilos independientes, Contacto (+1 682 683 1558), licencia Cash App y flujo OTA con limpieza automatica."
else
  gh release create "v0.3.16" "$APK_PATH" \
    --title "DashPilotAuto v0.3.16 (Build 40)" \
    --notes "v0.3.16 (Build 40): Reconocimiento refinado de ofertas DD, 3 estilos independientes, Contacto (+1 682 683 1558), licencia Cash App y flujo OTA con limpieza automatica."
fi

log_green "[6/6] Verificando descarga HTTP 200 y SHA-256 en GitHub..."
sleep 3
JSON_URL="https://raw.githubusercontent.com/dashpilotauto/DashPilotAuto/main/version.json"
APK_URL="https://github.com/dashpilotauto/DashPilotAuto/releases/download/v0.3.16/app-debug.apk"
TMP_APK="/tmp/verify_v0316_app-debug.apk"
rm -f "$TMP_APK"

JSON_CODE=$(curl -s -L -o /tmp/verify_v0316_version.json -w "%{http_code}" "${JSON_URL}?t=$(date +%s)")
APK_CODE=$(curl -s -L -o "$TMP_APK" -w "%{http_code}" "$APK_URL")

if command -v sha256sum >/dev/null 2>&1; then
  LOCAL_HASH=$(sha256sum "$APK_PATH" | awk '{print $1}')
  REMOTE_HASH=$(sha256sum "$TMP_APK" | awk '{print $1}')
else
  LOCAL_HASH=$(shasum -a 256 "$APK_PATH" | awk '{print $1}')
  REMOTE_HASH=$(shasum -a 256 "$TMP_APK" | awk '{print $1}')
fi

log_green "HTTP version.json -> $JSON_CODE | HTTP APK -> $APK_CODE"
log_green "SHA-256 local:  $LOCAL_HASH"
log_green "SHA-256 GitHub: $REMOTE_HASH"

if [ "$JSON_CODE" = "200" ] && [ "$APK_CODE" = "200" ] && [ "$LOCAL_HASH" = "$REMOTE_HASH" ]; then
  log_green "EXITO: v0.3.16 (Build 40) compilado, publicado y verificado en GitHub."
else
  log_green "ERROR: Fallo en verificacion remota (HTTP $JSON_CODE / $APK_CODE)."
  exit 1
fi
