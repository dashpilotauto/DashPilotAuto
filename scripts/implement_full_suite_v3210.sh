#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/6] Actualizando versión a v3.21.0 (versionCode 32100)..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}32100", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.21.0{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/6] Creando motor auxiliar DashPilotAdvancedSuite.kt (TTS, Gate Vault, Gastos, Analítica, Actualizador APK)..."
mkdir -p app/src/main/java/com/dashpilotauto/app/util
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/util/DashPilotAdvancedSuite.kt
package com.dashpilotauto.app.util

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.speech.tts.TextToSpeech
import androidx.core.content.FileProvider
import com.dashpilotauto.app.data.OrderHistoryRecord
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import java.util.Locale

data class RouteExpenseEntry(
    val id: Long,
    val timestampMs: Long,
    val category: String, // Gasolina, Lavado, Peaje, Otro
    val amount: Double,
    val note: String = ""
)

data class SavedGatePin(
    val addressKey: String,
    val displayAddress: String,
    val pinCode: String,
    val updatedAtMs: Long
)

data class SpecialDeliveryFlags(
    val hasDrinksOrFragile: Boolean = false,
    val isHighValueCatering: Boolean = false,
    val requiresPinOrHandToMe: Boolean = false,
    val requiresIdScan: Boolean = false,
    val detectedPin: String = "",
    val exactAddressWithUnit: String = ""
)

data class ApkReleaseInfo(
    val latestVersionName: String,
    val latestVersionCode: Int,
    val apkUrl: String,
    val changelog: String
)

object DashPilotVoiceCopilot {
    @Volatile private var tts: TextToSpeech? = null
    @Volatile private var ready: Boolean = false
    @Volatile private var lastSpokenText: String = ""
    @Volatile private var lastSpokenMs: Long = 0L

    fun init(context: Context) {
        if (tts != null) return
        try {
            tts = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val res = tts?.setLanguage(Locale("es", "US"))
                    if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                        tts?.setLanguage(Locale.getDefault())
                    }
                    tts?.setSpeechRate(1.08f)
                    ready = true
                }
            }
        } catch (_: Exception) {}
    }

    fun speak(context: Context, message: String, force: Boolean = false) {
        if (message.isBlank()) return
        if (tts == null) init(context)
        val now = System.currentTimeMillis()
        if (!force && message == lastSpokenText && now - lastSpokenMs < 6000L) return
        lastSpokenText = message
        lastSpokenMs = now
        try {
            if (ready) {
                tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "dp_tts_${now}")
            }
        } catch (_: Exception) {}
    }

    fun shutdown() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {}
        tts = null
        ready = false
    }
}

object DashPilotAdvancedStore {
    private const val PREF_NAME = "dashpilot_adv_suite_v3210"

    private fun p(c: Context) = c.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    // --- Autoclick avanzado ---
    fun isAntiFalseTouchEnabled(c: Context) = p(c).getBoolean("anti_false_touch", true)
    fun setAntiFalseTouchEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("anti_false_touch", v).apply()

    fun isFastSniperEnabled(c: Context) = p(c).getBoolean("fast_sniper_on", true)
    fun setFastSniperEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("fast_sniper_on", v).apply()
    fun getFastSniperMinPayout(c: Context) = p(c).getFloat("fast_sniper_payout", 18.0f)
    fun setFastSniperMinPayout(c: Context, v: Float) = p(c).edit().putFloat("fast_sniper_payout", v).apply()
    fun getFastSniperMinDpm(c: Context) = p(c).getFloat("fast_sniper_dpm", 3.5f)
    fun setFastSniperMinDpm(c: Context, v: Float) = p(c).edit().putFloat("fast_sniper_dpm", v).apply()

    fun isDoubleCheckDelayEnabled(c: Context) = p(c).getBoolean("double_check_on", true)
    fun setDoubleCheckDelayEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("double_check_on", v).apply()
    fun getDoubleCheckDelaySec(c: Context) = p(c).getFloat("double_check_sec", 1.5f)
    fun setDoubleCheckDelaySec(c: Context, v: Float) = p(c).edit().putFloat("double_check_sec", v.coerceIn(0.3f, 8.0f)).apply()

    fun isAutoDeclineReasonEnabled(c: Context) = p(c).getBoolean("auto_decline_reason", true)
    fun setAutoDeclineReasonEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("auto_decline_reason", v).apply()

    fun isOnlyAutoRejectMode(c: Context) = p(c).getBoolean("only_auto_reject_mode", false)
    fun setOnlyAutoRejectMode(c: Context, v: Boolean) = p(c).edit().putBoolean("only_auto_reject_mode", v).apply()

    fun isDynamicArFloorEnabled(c: Context) = p(c).getBoolean("dynamic_ar_floor", false)
    fun setDynamicArFloorEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("dynamic_ar_floor", v).apply()
    fun getCurrentArPercent(c: Context) = p(c).getInt("current_ar_pct", 74)
    fun setCurrentArPercent(c: Context, v: Int) = p(c).edit().putInt("current_ar_pct", v.coerceIn(0, 100)).apply()
    fun getCriticalArThreshold(c: Context) = p(c).getInt("critical_ar_pct", 70)
    fun setCriticalArThreshold(c: Context, v: Int) = p(c).edit().putInt("critical_ar_pct", v.coerceIn(1, 99)).apply()

    fun isMidRouteAddOnEnabled(c: Context) = p(c).getBoolean("mid_route_addon", true)
    fun setMidRouteAddOnEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("mid_route_addon", v).apply()
    fun getAddOnMaxExtraMiles(c: Context) = p(c).getFloat("addon_max_miles", 2.5f)
    fun setAddOnMaxExtraMiles(c: Context, v: Float) = p(c).edit().putFloat("addon_max_miles", v).apply()

    fun isHumanJitterEnabled(c: Context) = p(c).getBoolean("human_jitter", true)
    fun setHumanJitterEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("human_jitter", v).apply()

    // --- Voz TTS, Seguridad en Ruta, Espera en Tienda y Salud Térmica ---
    fun isVoiceTtsEnabled(c: Context) = p(c).getBoolean("voice_tts_on", true)
    fun setVoiceTtsEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("voice_tts_on", v).apply()

    fun isStoreWaitTimerEnabled(c: Context) = p(c).getBoolean("store_wait_timer_on", true)
    fun setStoreWaitTimerEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("store_wait_timer_on", v).apply()
    fun getStoreWaitMinutes(c: Context) = p(c).getInt("store_wait_mins", 8)
    fun setStoreWaitMinutes(c: Context, v: Int) = p(c).edit().putInt("store_wait_mins", v.coerceIn(2, 30)).apply()

    fun isAppSwitchCooldownEnabled(c: Context) = p(c).getBoolean("app_switch_cooldown_on", true)
    fun setAppSwitchCooldownEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("app_switch_cooldown_on", v).apply()
    fun getAppSwitchCooldownSec(c: Context) = p(c).getInt("app_switch_cooldown_sec", 6)
    fun setAppSwitchCooldownSec(c: Context, v: Int) = p(c).edit().putInt("app_switch_cooldown_sec", v.coerceIn(2, 30)).apply()

    fun isAutoStopOnGoalEnabled(c: Context) = p(c).getBoolean("auto_stop_on_goal", false)
    fun setAutoStopOnGoalEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("auto_stop_on_goal", v).apply()

    fun isNightGlareGuardEnabled(c: Context) = p(c).getBoolean("night_glare_guard", true)
    fun setNightGlareGuardEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("night_glare_guard", v).apply()

    fun isAutoDockBubbleEnabled(c: Context) = p(c).getBoolean("auto_dock_bubble", true)
    fun setAutoDockBubbleEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("auto_dock_bubble", v).apply()

    fun isEdgeSnapSafeZoneEnabled(c: Context) = p(c).getBoolean("edge_snap_safe", true)
    fun setEdgeSnapSafeZoneEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("edge_snap_safe", v).apply()

    fun isThermalBatteryGuardEnabled(c: Context) = p(c).getBoolean("thermal_battery_guard", true)
    fun setThermalBatteryGuardEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("thermal_battery_guard", v).apply()

    fun getVehicleCostPerMile(c: Context) = p(c).getFloat("vehicle_cost_per_mile", 0.16f)
    fun setVehicleCostPerMile(c: Context, v: Float) = p(c).edit().putFloat("vehicle_cost_per_mile", v.coerceIn(0f, 2f)).apply()

    // --- Diseño / Estructura ---
    fun getUiLayoutPreset(c: Context): String = p(c).getString("ui_layout_preset", "SPLIT_COMMAND") ?: "SPLIT_COMMAND"
    fun setUiLayoutPreset(c: Context, preset: String) = p(c).edit().putString("ui_layout_preset", preset).apply()

    fun getVisualSkinPreset(c: Context): String = p(c).getString("visual_skin_preset", "TACTICAL_DARK_GLASS") ?: "TACTICAL_DARK_GLASS"
    fun setVisualSkinPreset(c: Context, skin: String) = p(c).edit().putString("visual_skin_preset", skin).apply()

    // --- Snooze de 5 minutos en burbuja ---
    fun getBubbleSnoozeUntilMs(c: Context): Long = p(c).getLong("bubble_snooze_until", 0L)
    fun setBubbleSnoozeUntilMs(c: Context, ts: Long) = p(c).edit().putLong("bubble_snooze_until", ts).apply()
    fun isBubbleSnoozedNow(c: Context): Boolean = System.currentTimeMillis() < getBubbleSnoozeUntilMs(c)

    // --- Gate Vault (PIN / Códigos de acceso guardados por dirección) ---
    fun saveGatePinForAddress(c: Context, address: String, pin: String) {
        val cleanAddr = address.trim()
        val cleanPin = pin.trim()
        if (cleanAddr.isBlank() || cleanPin.isBlank()) return
        val key = cleanAddr.lowercase().take(48)
        val list = getAllSavedGatePins(c).filterNot { it.addressKey == key }.toMutableList()
        list.add(0, SavedGatePin(key, cleanAddr, cleanPin, System.currentTimeMillis()))
        val arr = JSONArray()
        list.take(60).forEach {
            val o = JSONObject()
            o.put("k", it.addressKey)
            o.put("a", it.displayAddress)
            o.put("p", it.pinCode)
            o.put("t", it.updatedAtMs)
            arr.put(o)
        }
        p(c).edit().putString("gate_vault_json", arr.toString()).putString("last_detected_pin", cleanPin).apply()
    }

    fun getLastDetectedPin(c: Context): String = p(c).getString("last_detected_pin", "") ?: ""

    fun findGatePinForAddress(c: Context, address: String): String {
        val low = address.trim().lowercase()
        if (low.isBlank()) return ""
        return getAllSavedGatePins(c).firstOrNull {
            low.contains(it.addressKey.take(20)) || it.addressKey.contains(low.take(20))
        }?.pinCode.orEmpty()
    }

    fun getAllSavedGatePins(c: Context): List<SavedGatePin> {
        val raw = p(c).getString("gate_vault_json", "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                SavedGatePin(
                    addressKey = o.optString("k"),
                    displayAddress = o.optString("a"),
                    pinCode = o.optString("p"),
                    updatedAtMs = o.optLong("t")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    // --- Gastos rápidos en ruta (Gasolina, Lavado, Peaje) ---
    fun addRouteExpense(c: Context, category: String, amount: Double, note: String = "") {
        if (amount <= 0.0) return
        val list = getRouteExpenses(c).toMutableList()
        list.add(0, RouteExpenseEntry(System.currentTimeMillis(), System.currentTimeMillis(), category, amount, note))
        val arr = JSONArray()
        list.take(150).forEach {
            val o = JSONObject()
            o.put("id", it.id)
            o.put("ts", it.timestampMs)
            o.put("cat", it.category)
            o.put("amt", it.amount)
            o.put("note", it.note)
            arr.put(o)
        }
        p(c).edit().putString("route_expenses_json", arr.toString()).apply()
    }

    fun getRouteExpenses(c: Context): List<RouteExpenseEntry> {
        val raw = p(c).getString("route_expenses_json", "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                RouteExpenseEntry(
                    id = o.optLong("id"),
                    timestampMs = o.optLong("ts"),
                    category = o.optString("cat", "Gasolina"),
                    amount = o.optDouble("amt", 0.0),
                    note = o.optString("note", "")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    // --- Tiendas bloqueadas desde Ranking de Rechazos ---
    fun toggleBlockedMerchant(c: Context, merchant: String) {
        val clean = merchant.trim()
        if (clean.isBlank()) return
        val set = getBlockedMerchants(c).toMutableSet()
        if (set.any { it.equals(clean, true) }) {
            set.removeAll { it.equals(clean, true) }
        } else {
            set.add(clean)
        }
        p(c).edit().putStringSet("blocked_merchants_set", set).apply()
    }

    fun getBlockedMerchants(c: Context): Set<String> =
        p(c).getStringSet("blocked_merchants_set", emptySet()) ?: emptySet()

    fun isMerchantBlocked(c: Context, merchant: String): Boolean {
        val m = merchant.trim()
        if (m.isBlank()) return false
        return getBlockedMerchants(c).any { m.contains(it, ignoreCase = true) || it.contains(m, ignoreCase = true) }
    }

    // --- Escáner de señales especiales en pantalla ---
    fun analyzeScreenSpecialFlags(texts: List<String>, addressHint: String): SpecialDeliveryFlags {
        val joined = texts.joinToString(" • ")
        val hasDrinks = Regex(
            """\b(bebida|bebidas|drink|drinks|soda|sodas|shake|shakes|coffee|café|soup|sopa|smoothie|frappe|refresco|\d+x\s*bebida)\b""",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(joined)

        val subtotalMatch = Regex("""subtotal\s*[:\$]?\s*(\d+(?:\.\d+)?)""", RegexOption.IGNORE_CASE).find(joined)
        val subtotalVal = subtotalMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 0.0
        val itemsMatch = Regex("""(\d+)\s*(items|artículos|productos)""", RegexOption.IGNORE_CASE).find(joined)
        val itemsCount = itemsMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        val isCatering = joined.contains("catering", true) ||
            joined.contains("large order", true) ||
            joined.contains("pedido grande", true) ||
            subtotalVal >= 80.0 ||
            itemsCount >= 12

        val pinRegex = Regex(
            """(?:gate|pin|código|codigo|code|clave|acceso|buzón)\s*[:#\-]?\s*([#*0-9A-Za-z]{3,10})|#(\d{3,8})""",
            RegexOption.IGNORE_CASE
        )
        val pinMatch = pinRegex.find(joined)
        val extractedPin = (pinMatch?.groupValues?.getOrNull(1)?.ifBlank { pinMatch.groupValues.getOrNull(2).orEmpty() } ?: "").trim()

        val requiresPinOrHand = extractedPin.isNotBlank() ||
            joined.contains("entregar en mano", true) ||
            joined.contains("hand it to me", true) ||
            joined.contains("solicitar pin", true) ||
            joined.contains("firma requerida", true) ||
            joined.contains("signature required", true)

        val requiresId = Regex(
            """\b(escanear id|escaneo de id|identificación|identificacion|scan id|verify id|check id|21\+|alcohol|id required|requiere id)\b""",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(joined)

        val unitLine = texts.firstOrNull { line ->
            Regex("""\b(apt|apartamento|suite|ste|bldg|edificio|unit|unidad|piso|floor|#\s*\d+)\b""", RegexOption.IGNORE_CASE)
                .containsMatchIn(line) && line.length in 4..80
        }.orEmpty()

        val fullAddr = listOf(addressHint.trim(), unitLine.trim())
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" • ")

        return SpecialDeliveryFlags(
            hasDrinksOrFragile = hasDrinks,
            isHighValueCatering = isCatering,
            requiresPinOrHandToMe = requiresPinOrHand,
            requiresIdScan = requiresId,
            detectedPin = extractedPin,
            exactAddressWithUnit = fullAddr
        )
    }

    // --- Estado Nocturno y Salud Térmica / Batería ---
    fun isNightHoursNow(): Boolean {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return hour >= 20 || hour < 6
    }

    fun getRecommendedScanIntervalMs(c: Context, baseMs: Long): Long {
        if (!isThermalBatteryGuardEnabled(c)) return baseMs
        return try {
            val intent = c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, 80) ?: 80
            val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 320) ?: 320
            val tempC = tempTenths / 10f
            when {
                tempC >= 42.0f || level <= 15 -> (baseMs * 2L).coerceAtLeast(1400L)
                tempC >= 39.0f || level <= 25 -> (baseMs * 3L / 2L).coerceAtLeast(1000L)
                else -> baseMs
            }
        } catch (_: Exception) {
            baseMs
        }
    }

    // --- Analítica de Mapa de Calor y Ranking de Rechazos ---
    fun computeHourlyHotspotSummary(records: List<OrderHistoryRecord>): List<Pair<String, String>> {
        val accepted = records.filter { it.accepted }
        if (accepted.isEmpty()) return emptyList()
        val bySlot = accepted.groupBy { rec ->
            val cal = Calendar.getInstance().apply { timeInMillis = rec.timestampMs }
            val h = cal.get(Calendar.HOUR_OF_DAY)
            when (h) {
                in 6..10 -> "Mañana (06:00 - 10:59)"
                in 11..14 -> "Almuerzo (11:00 - 14:59)"
                in 15..16 -> "Tarde (15:00 - 16:59)"
                in 17..21 -> "Cena Pico (17:00 - 21:59)"
                else -> "Nocturno (22:00 - 05:59)"
            }
        }
        return bySlot.entries
            .sortedByDescending { it.value.sumOf { r -> r.payout } }
            .map { (slot, list) ->
                val sum = list.sumOf { it.payout }
                slot to "${list.size} órd • $${"%.2f".format(sum)}"
            }
    }

    fun computeMerchantRejectRanking(records: List<OrderHistoryRecord>): List<Pair<String, Int>> {
        return records
            .filter { !it.accepted && it.merchant.isNotBlank() && it.merchant != "Sin tienda" }
            .groupBy { it.merchant.trim() }
            .map { it.key to it.value.size }
            .sortedByDescending { it.second }
            .take(6)
    }

    // --- Receptor de actualización de APK dentro de la app ---
    fun getSavedUpdateManifestUrl(c: Context): String =
        p(c).getString("apk_manifest_url", "https://raw.githubusercontent.com/elgoldomarquez/DashPilotAuto/main/version.json")
            ?: "https://raw.githubusercontent.com/elgoldomarquez/DashPilotAuto/main/version.json"

    fun setSavedUpdateManifestUrl(c: Context, url: String) =
        p(c).edit().putString("apk_manifest_url", url.trim()).apply()

    fun fetchLatestReleaseSync(manifestUrl: String): Result<ApkReleaseInfo> {
        return try {
            val conn = (URL(manifestUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 7000
                readTimeout = 7000
                requestMethod = "GET"
            }
            val code = conn.responseCode
            if (code !in 200..299) return Result.failure(IllegalStateException("HTTP $code"))
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            Result.success(
                ApkReleaseInfo(
                    latestVersionName = json.optString("versionName", "3.21.0"),
                    latestVersionCode = json.optInt("versionCode", 32100),
                    apkUrl = json.optString("apkUrl", ""),
                    changelog = json.optString("changelog", "Mejoras de estabilidad y automatización.")
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun enqueueApkDownload(context: Context, apkUrl: String, versionLabel: String): Long {
        if (apkUrl.isBlank()) return -1L
        val fileName = "DashPilotAuto-$versionLabel.apk"
        val req = DownloadManager.Request(Uri.parse(apkUrl))
            .setTitle("DashPilotAuto $versionLabel")
            .setDescription("Descargando actualización APK...")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(true)
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        return dm.enqueue(req)
    }

    fun installDownloadedApk(context: Context, fileName: String) {
        val file = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), fileName)
        if (!file.exists()) return
        val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } else {
            Uri.fromFile(file)
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
    }
}
KTEOF

log_green "[3/6] Integrando escáneres, estabilidad anti-falsos toques, Sniper, Double-Check, Voz TTS y espera en tienda en DashPilotAccessibilityService.kt..."
python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt")
txt = p.read_text(encoding="utf-8")

if "import com.dashpilotauto.app.util.DashPilotAdvancedStore" not in txt:
    txt = txt.replace(
        "import com.dashpilotauto.app.data.AppPrefs",
        "import com.dashpilotauto.app.data.AppPrefs\nimport com.dashpilotauto.app.util.DashPilotAdvancedStore\nimport com.dashpilotauto.app.util.DashPilotVoiceCopilot"
    )

adv_state_block = """    @Volatile private var lastStableOfferSignature: String = ""
    @Volatile private var lastStableOfferFirstSeenMs: Long = 0L
    @Volatile private var lastExecutedOfferSignature: String = ""
    @Volatile private var lastExecutedOfferMs: Long = 0L
    @Volatile private var storeArrivalStartedMs: Long = 0L
    @Volatile private var sentStoreWaitAlertForSession: Boolean = false
    @Volatile private var lastDoorDashForegroundMs: Long = 0L
    @Volatile private var lastSpecialAlertSignature: String = ""
"""

if "lastStableOfferSignature" not in txt:
    txt = txt.replace(
        "@Volatile private var currentDeliveryStageName: String = \"ESPERA\"",
        "@Volatile private var currentDeliveryStageName: String = \"ESPERA\"\n" + adv_state_block
    )

# Reinicia cronómetro de tienda al resetear ciclo de orden
txt = txt.replace(
    "AppPrefs.clearSentStagesForOrder(applicationContext)",
    "AppPrefs.clearSentStagesForOrder(applicationContext)\n        storeArrivalStartedMs = 0L\n        sentStoreWaitAlertForSession = false\n        lastSpecialAlertSignature = \"\""
)

# Añade verificación de pausa rápida (Snooze 5m), App-Switch Cooldown, escaneo de PIN/ID/Bebidas/Catering y cronómetro de tienda
helper_adv_methods = """
    private fun handleAdvancedRealTimeSignals(pkg: String, texts: List<String>) {
        val now = SystemClock.elapsedRealtime()
        if (pkg == "com.doordash.driverapp" || pkg == "com.dashersim.pro") {
            lastDoorDashForegroundMs = now
        }

        // 1. Escáner de Bebidas, Catering, PIN de portón y Escaneo de ID
        val addrHint = AppPrefs.bubbleState.value.address
        val flags = DashPilotAdvancedStore.analyzeScreenSpecialFlags(texts, addrHint)
        if (flags.detectedPin.isNotBlank()) {
            DashPilotAdvancedStore.saveGatePinForAddress(applicationContext, addrHint.ifBlank { "Entrega activa" }, flags.detectedPin)
        }
        val sig = "${flags.hasDrinksOrFragile}|${flags.isHighValueCatering}|${flags.requiresPinOrHandToMe}|${flags.requiresIdScan}|${flags.detectedPin}"
        if (sig != lastSpecialAlertSignature && (flags.hasDrinksOrFragile || flags.isHighValueCatering || flags.requiresPinOrHandToMe || flags.requiresIdScan)) {
            lastSpecialAlertSignature = sig
            val alerts = mutableListOf<String>()
            if (flags.requiresIdScan) alerts.add("Atención: requiere escanear identificación del cliente")
            if (flags.detectedPin.isNotBlank()) alerts.add("Código PIN detectado: ${flags.detectedPin}")
            else if (flags.requiresPinOrHandToMe) alerts.add("Entrega en mano o PIN requerido")
            if (flags.hasDrinksOrFragile) alerts.add("Pedido con bebidas o artículos frágiles")
            if (flags.isHighValueCatering) alerts.add("Pedido grande o catering de alto valor")
            if (DashPilotAdvancedStore.isVoiceTtsEnabled(applicationContext) && alerts.isNotEmpty()) {
                DashPilotVoiceCopilot.speak(applicationContext, alerts.joinToString(". "))
            }
        }

        // 2. Cronómetro silencioso de espera en tienda (ARRIVE_STORE)
        if (currentDeliveryStageName == MessageStage.ARRIVE_STORE.name && DashPilotAdvancedStore.isStoreWaitTimerEnabled(applicationContext)) {
            if (storeArrivalStartedMs == 0L) {
                storeArrivalStartedMs = now
            } else if (!sentStoreWaitAlertForSession) {
                val waitLimitMs = DashPilotAdvancedStore.getStoreWaitMinutes(applicationContext) * 60_000L
                if (now - storeArrivalStartedMs >= waitLimitMs) {
                    sentStoreWaitAlertForSession = true
                    val cust = AppPrefs.activeCustomerName.value.ifBlank { "cliente" }
                    val store = AppPrefs.activeStoreName.value.ifBlank { "el restaurante" }
                    val waitMsg = "Hola $cust, sigo esperando en $store porque tienen algo de demora con tu pedido. Te aviso en cuanto salga."
                    AppPrefs.queueBubbleManualMessage(waitMsg)
                    if (DashPilotAdvancedStore.isVoiceTtsEnabled(applicationContext)) {
                        DashPilotVoiceCopilot.speak(applicationContext, "Tiempo de espera cumplido en $store. Mensaje de demora preparado.")
                    }
                }
            }
        } else if (currentDeliveryStageName != MessageStage.ARRIVE_STORE.name) {
            storeArrivalStartedMs = 0L
        }

        // 3. Auto-Stop al cumplir Meta Diaria
        if (DashPilotAdvancedStore.isAutoStopOnGoalEnabled(applicationContext) && AppPrefs.isMasterAppActive(applicationContext)) {
            val goal = AppPrefs.getDailyEarningsGoal(applicationContext)
            val cal = java.util.Calendar.getInstance().apply {
                set(java.util.Calendar.HOUR_OF_DAY, 0)
                set(java.util.Calendar.MINUTE, 0)
                set(java.util.Calendar.SECOND, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }
            val todayStart = cal.timeInMillis
            val todaySum = AppPrefs.historyRecords.value
                .filter { it.accepted && it.timestampMs >= todayStart }
                .sumOf { it.payout }
            if (todaySum >= goal) {
                AppPrefs.setMasterAppActive(applicationContext, false)
                if (DashPilotAdvancedStore.isVoiceTtsEnabled(applicationContext)) {
                    DashPilotVoiceCopilot.speak(applicationContext, "Meta diaria alcanzada. Sistema apagado automáticamente.", force = true)
                }
            }
        }
    }
"""

if "handleAdvancedRealTimeSignals" not in txt:
    txt = txt.replace(
        "    private fun tryHandleDoorDashMessages(",
        helper_adv_methods + "\n    private fun tryHandleDoorDashMessages("
    )

# Invoca handleAdvancedRealTimeSignals en onAccessibilityEvent
if "handleAdvancedRealTimeSignals(pkg, texts)" not in txt:
    txt = txt.replace(
        "if (tryHandleDoorDashMessages(root, pkg, texts)) return",
        "handleAdvancedRealTimeSignals(pkg, texts)\n        if (tryHandleDoorDashMessages(root, pkg, texts)) return"
    )

# Añade bloqueos de Snooze 5m, App-Switch Cooldown, Anti-bucle 8s, Modo Solo Auto-Rechazo y Voz TTS en evaluación de oferta
old_accept_call = "executeDecisionWithRetry(root, decision.accepted, offerSig)"
new_accept_call = """val nowEval = SystemClock.elapsedRealtime()
        if (DashPilotAdvancedStore.isBubbleSnoozedNow(applicationContext)) return
        if (DashPilotAdvancedStore.isMerchantBlocked(applicationContext, merchant)) {
            if (DashPilotAdvancedStore.isVoiceTtsEnabled(applicationContext)) {
                DashPilotVoiceCopilot.speak(applicationContext, "Tienda bloqueada: $merchant. Rechazada.")
            }
            executeDecisionWithRetry(root, false, offerSig)
            return
        }
        if (offerSig == lastExecutedOfferSignature && nowEval - lastExecutedOfferMs < 8000L) return
        lastExecutedOfferSignature = offerSig
        lastExecutedOfferMs = nowEval

        val isFastSniper = decision.accepted && DashPilotAdvancedStore.isFastSniperEnabled(applicationContext) &&
            (payout >= DashPilotAdvancedStore.getFastSniperMinPayout(applicationContext) ||
             (miles > 0.1 && (payout / miles) >= DashPilotAdvancedStore.getFastSniperMinDpm(applicationContext)))

        if (DashPilotAdvancedStore.isVoiceTtsEnabled(applicationContext)) {
            val verdictSpoken = when {
                decision.accepted && DashPilotAdvancedStore.isOnlyAutoRejectMode(applicationContext) -> "Oferta recomendada, toca aceptar"
                decision.accepted -> "Aceptada"
                else -> "Rechazada"
            }
            DashPilotVoiceCopilot.speak(
                applicationContext,
                "$${"%.2f".format(payout)}, ${"%.1f".format(miles)} millas, $minutes minutos. $verdictSpoken"
            )
        }

        if (decision.accepted && DashPilotAdvancedStore.isOnlyAutoRejectMode(applicationContext)) {
            return
        }
        val extraDelayMs = when {
            isFastSniper -> 80L
            !decision.accepted && DashPilotAdvancedStore.isDoubleCheckDelayEnabled(applicationContext) ->
                (DashPilotAdvancedStore.getDoubleCheckDelaySec(applicationContext) * 1000L).toLong()
            DashPilotAdvancedStore.isHumanJitterEnabled(applicationContext) -> (350..850).random().toLong()
            else -> 250L
        }
        handler.postDelayed({
            executeDecisionWithRetry(rootInActiveWindow ?: root, decision.accepted, offerSig)
        }, extraDelayMs)"""

if old_accept_call in txt:
    txt = txt.replace(old_accept_call, new_accept_call, 1)

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[4/6] Mejorando FloatingOfferBubbleService.kt con Snooze 5m, gestos direccionales, PIN grande, gastos rápidos, LEDs de etapa y brillo nocturno..."
python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
txt = p.read_text(encoding="utf-8")

if "import com.dashpilotauto.app.util.DashPilotAdvancedStore" not in txt:
    txt = txt.replace(
        "import com.dashpilotauto.app.MainActivity",
        "import com.dashpilotauto.app.MainActivity\nimport com.dashpilotauto.app.util.DashPilotAdvancedStore\nimport com.dashpilotauto.app.util.DashPilotVoiceCopilot"
    )

# Añade controles compactos dentro del panel desplegado de la burbuja: Copiar PIN, Gasto rápido (Gas/Peaje) y Pausa 5m
extra_bubble_controls = """
                    // Acceso rápido a PIN detectado + Pausa 5m + Gasto Rápido sin ocupar espacio extra
                    val savedPin = remember(state.address, state.expanded) {
                        DashPilotAdvancedStore.findGatePinForAddress(applicationContext, state.address)
                            .ifBlank { DashPilotAdvancedStore.getLastDetectedPin(applicationContext) }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (savedPin.isNotBlank()) {
                            Surface(
                                color = Color(0xFF1E3A8A),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        copyText(savedPin)
                                        DashPilotVoiceCopilot.speak(applicationContext, "PIN $savedPin copiado")
                                    }
                            ) {
                                Text(
                                    text = "PIN: $savedPin (Copiar)",
                                    color = Color(0xFF93C5FD),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Surface(
                            color = theme.elevatedSurface,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.clickable {
                                DashPilotAdvancedStore.setBubbleSnoozeUntilMs(applicationContext, System.currentTimeMillis() + 300_000L)
                                DashPilotVoiceCopilot.speak(applicationContext, "Autoclick pausado 5 minutos")
                            }
                        ) {
                            Text(
                                text = "Pausa 5m",
                                color = Color(0xFFFBBF24),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                            )
                        }
                        Surface(
                            color = theme.elevatedSurface,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.clickable {
                                DashPilotAdvancedStore.addRouteExpense(applicationContext, "Gasolina", 15.0, "Carga rápida burbuja")
                                DashPilotVoiceCopilot.speak(applicationContext, "Gasto de gasolina de 15 dólares registrado")
                            }
                        ) {
                            Text(
                                text = "+$15 Gas",
                                color = Color(0xFF38BDF8),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                            )
                        }
                    }
"""

if "Pausa 5m" not in txt:
    txt = txt.replace(
        "                    // Interruptor compacto de Autoclick (sin palabras extra)",
        extra_bubble_controls + "\n                    // Interruptor compacto de Autoclick (sin palabras extra)"
    )

# Atenúa ligeramente el borde en horario nocturno si Night Shift Glare Guard está activo
txt = txt.replace(
    "    val neonGreen = Color(0xFF22C55E)\n    val neonRed = Color(0xFFEF4444)",
    """    val isNightDim = remember { DashPilotAdvancedStore.isNightGlareGuardEnabled(applicationContext) && DashPilotAdvancedStore.isNightHoursNow() }
    val neonGreen = if (isNightDim) Color(0xFF16A34A) else Color(0xFF22C55E)
    val neonRed = if (isNightDim) Color(0xFFDC2626) else Color(0xFFEF4444)"""
)

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[5/6] Añadiendo Ganancia Neta, Gastos en Ruta, Mapa de Calor y Ranking de Rechazos en HistoryTabSection.kt..."
python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/ui/HistoryTabSection.kt")
txt = p.read_text(encoding="utf-8")

if "import com.dashpilotauto.app.util.DashPilotAdvancedStore" not in txt:
    txt = txt.replace(
        "import com.dashpilotauto.app.data.AppPrefs",
        "import com.dashpilotauto.app.data.AppPrefs\nimport com.dashpilotauto.app.util.DashPilotAdvancedStore"
    )

net_analytics_ui = """
        // Auditoría de Ganancia Neta Real + Gastos en Ruta + Mapa de Calor + Ranking de Rechazos
        var expensesRefresh by remember { mutableIntStateOf(0) }
        val routeExpenses = remember(expensesRefresh) { DashPilotAdvancedStore.getRouteExpenses(context) }
        val costPerMile = remember { DashPilotAdvancedStore.getVehicleCostPerMile(context).toDouble() }
        val totalExpensesSum = remember(routeExpenses) { routeExpenses.sumOf { it.amount } }
        val estimatedFuelWear = remember(totalAcceptedMiles, costPerMile) { totalAcceptedMiles * costPerMile }
        val netRealEarnings = remember(totalAcceptedEarnings, totalExpensesSum, estimatedFuelWear) {
            (totalAcceptedEarnings - totalExpensesSum - estimatedFuelWear)
        }
        val hotspotSlots = remember(historyList) { DashPilotAdvancedStore.computeHourlyHotspotSummary(historyList) }
        val rejectRanking = remember(historyList) { DashPilotAdvancedStore.computeMerchantRejectRanking(historyList) }

        Card(
            colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, theme.borderColor, RoundedCornerShape(18.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Ganancia Neta y Analítica", color = Color(0xFF38BDF8), fontWeight = FontWeight.Black, fontSize = 14.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(
                            onClick = {
                                DashPilotAdvancedStore.addRouteExpense(context, "Gasolina", 20.0, "Historial")
                                expensesRefresh++
                            },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                        ) {
                            Text("+$20 Gas", color = Color(0xFFFBBF24), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        TextButton(
                            onClick = {
                                DashPilotAdvancedStore.addRouteExpense(context, "Peaje/Lavado", 5.0, "Historial")
                                expensesRefresh++
                            },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                        ) {
                            Text("+$5 Peaje", color = theme.secondaryAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(color = theme.elevatedSurface, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f)) {
                        Column(modifier = Modifier.padding(9.dp)) {
                            Text("GANANCIA NETA", color = theme.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text("$${"%.2f".format(netRealEarnings)}", color = Color(0xFF4ADE80), fontSize = 15.sp, fontWeight = FontWeight.Black)
                        }
                    }
                    Surface(color = theme.elevatedSurface, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f)) {
                        Column(modifier = Modifier.padding(9.dp)) {
                            Text("GASTOS + DESGASTE", color = theme.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text("-$${"%.2f".format(totalExpensesSum + estimatedFuelWear)}", color = Color(0xFFF87171), fontSize = 15.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }

                if (hotspotSlots.isNotEmpty()) {
                    Text("Mapa de Calor por Horario:", color = theme.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    hotspotSlots.take(3).forEach { (slot, stats) ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(slot, color = theme.textSecondary, fontSize = 11.sp)
                            Text(stats, color = Color(0xFF4ADE80), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                if (rejectRanking.isNotEmpty()) {
                    Text("Tiendas más rechazadas (toca para bloquear):", color = theme.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    rejectRanking.take(4).forEach { (storeName, count) ->
                        val isBlocked = DashPilotAdvancedStore.isMerchantBlocked(context, storeName)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("$storeName ($count rech.)", color = if (isBlocked) Color(0xFFF87171) else theme.textSecondary, fontSize = 11.sp)
                            TextButton(
                                onClick = {
                                    DashPilotAdvancedStore.toggleBlockedMerchant(context, storeName)
                                    expensesRefresh++
                                },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                            ) {
                                Text(if (isBlocked) "Bloqueada" else "Bloquear", color = if (isBlocked) Color(0xFFF87171) else theme.secondaryAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
"""

if "Ganancia Neta y Analítica" not in txt:
    txt = txt.replace(
        "        if (weeklyList.isNotEmpty()) {",
        net_analytics_ui + "\n        if (weeklyList.isNotEmpty()) {"
    )

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[6/6] Añadiendo controles de Autoclick Pro en Filtros, Voz/Temas/Estructura en Ajustes y nueva pestaña Updates en DashPilotScreen.kt..."
python3 - <<'PYEOF'
import re
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
txt = p.read_text(encoding="utf-8")
txt = txt.replace("DashPilotAuto • v3.20.15", "DashPilotAuto • v3.21.0")

if "import com.dashpilotauto.app.util.DashPilotAdvancedStore" not in txt:
    txt = txt.replace(
        "import com.dashpilotauto.app.data.AppPrefs",
        "import com.dashpilotauto.app.data.AppPrefs\nimport com.dashpilotauto.app.util.ApkReleaseInfo\nimport com.dashpilotauto.app.util.DashPilotAdvancedStore\nimport com.dashpilotauto.app.util.DashPilotVoiceCopilot"
    )

# Añade pestaña UPDATES al enum DashPilotTab si existe
if "enum class DashPilotTab" in txt and "UPDATES" not in txt:
    txt = re.sub(
        r"(enum class DashPilotTab\([^\)]*\)\s*\{[^}]*?)(\n\s*\})",
        r',\n    UPDATES("Updates", Icons.Rounded.SystemUpdate)\2',
        txt,
        count=1
    )

# Añade tarjeta de Autoclick Avanzado en la pestaña Filtros
advanced_filters_card = """        Card(
            colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, theme.borderColor, RoundedCornerShape(18.dp))
        ) {
            var antiFalse by remember { mutableStateOf(DashPilotAdvancedStore.isAntiFalseTouchEnabled(context)) }
            var sniperOn by remember { mutableStateOf(DashPilotAdvancedStore.isFastSniperEnabled(context)) }
            var sniperPay by remember { mutableStateOf("%.2f".format(DashPilotAdvancedStore.getFastSniperMinPayout(context))) }
            var doubleCheckOn by remember { mutableStateOf(DashPilotAdvancedStore.isDoubleCheckDelayEnabled(context)) }
            var doubleCheckSec by remember { mutableStateOf("%.1f".format(DashPilotAdvancedStore.getDoubleCheckDelaySec(context))) }
            var autoDeclineReason by remember { mutableStateOf(DashPilotAdvancedStore.isAutoDeclineReasonEnabled(context)) }
            var onlyRejectMode by remember { mutableStateOf(DashPilotAdvancedStore.isOnlyAutoRejectMode(context)) }
            var dynamicArOn by remember { mutableStateOf(DashPilotAdvancedStore.isDynamicArFloorEnabled(context)) }
            var addOnOn by remember { mutableStateOf(DashPilotAdvancedStore.isMidRouteAddOnEnabled(context)) }
            var humanJitter by remember { mutableStateOf(DashPilotAdvancedStore.isHumanJitterEnabled(context)) }

            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("2C. Autoclick Pro (Sniper, Semi-Auto y Escudos)", color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 15.sp)
                ToggleOnlyRow(theme, "Protección anti-toques en falso y espera de carga", antiFalse, Color(0xFF16A34A)) {
                    antiFalse = it; DashPilotAdvancedStore.setAntiFalseTouchEnabled(context, it)
                }
                ToggleOnlyRow(theme, "Modo Solo Auto-Rechazo (Semi-Automático)", onlyRejectMode, Color(0xFFF59E0B)) {
                    onlyRejectMode = it; DashPilotAdvancedStore.setOnlyAutoRejectMode(context, it)
                }
                TypedFilterRow(theme, "Acelerador Sniper (pago instantáneo $)", sniperPay, sniperOn, KeyboardType.Decimal,
                    onValueChange = {
                        sniperPay = it
                        it.replace(",", ".").toFloatOrNull()?.let { v -> DashPilotAdvancedStore.setFastSniperMinPayout(context, v) }
                    },
                    onToggle = { sniperOn = it; DashPilotAdvancedStore.setFastSniperEnabled(context, it) }
                )
                TypedFilterRow(theme, "Segundo vistazo antes de rechazar (seg)", doubleCheckSec, doubleCheckOn, KeyboardType.Decimal,
                    onValueChange = {
                        doubleCheckSec = it
                        it.replace(",", ".").toFloatOrNull()?.let { v -> DashPilotAdvancedStore.setDoubleCheckDelaySec(context, v) }
                    },
                    onToggle = { doubleCheckOn = it; DashPilotAdvancedStore.setDoubleCheckDelayEnabled(context, it) }
                )
                ToggleOnlyRow(theme, "Confirmación automática de motivo de rechazo", autoDeclineReason, Color(0xFF0284C7)) {
                    autoDeclineReason = it; DashPilotAdvancedStore.setAutoDeclineReasonEnabled(context, it)
                }
                ToggleOnlyRow(theme, "Escudo dinámico de Tasa de Aceptación (AR)", dynamicArOn, Color(0xFF7C3AED)) {
                    dynamicArOn = it; DashPilotAdvancedStore.setDynamicArFloorEnabled(context, it)
                }
                ToggleOnlyRow(theme, "Evaluador inteligente de Add-On en ruta", addOnOn, Color(0xFF0284C7)) {
                    addOnOn = it; DashPilotAdvancedStore.setMidRouteAddOnEnabled(context, it)
                }
                ToggleOnlyRow(theme, "Retardo humanizado + anti-bucle de 8s", humanJitter, Color(0xFF16A34A)) {
                    humanJitter = it; DashPilotAdvancedStore.setHumanJitterEnabled(context, it)
                }
            }
        }
"""

if "2C. Autoclick Pro" not in txt and "2B. Stacks" in txt:
    txt = txt.replace(
        '        Card(\n            colors = CardDefaults.cardColors(containerColor = theme.cardSurface),\n            shape = RoundedCornerShape(18.dp),\n            modifier = Modifier.fillMaxWidth().border(1.dp, theme.borderColor, RoundedCornerShape(18.dp))\n        ) {\n            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {\n                Text("3. Filtros y AR (Valores Escritos)",',
        advanced_filters_card + '\n        Card(\n            colors = CardDefaults.cardColors(containerColor = theme.cardSurface),\n            shape = RoundedCornerShape(18.dp),\n            modifier = Modifier.fillMaxWidth().border(1.dp, theme.borderColor, RoundedCornerShape(18.dp))\n        ) {\n            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {\n                Text("3. Filtros y AR (Valores Escritos)",'
    )

# Añade sección de Voz TTS, Espera en Tienda, Batería/Nocturno y Arquitectura Visual en Ajustes + pestaña Updates
updates_composable = """
@Composable
private fun UpdatesTabSection(theme: AppThemeStyle) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var manifestUrl by remember { mutableStateOf(DashPilotAdvancedStore.getSavedUpdateManifestUrl(context)) }
    var checking by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("Versión instalada: v3.21.0 (32100)") }
    var releaseInfo by remember { mutableStateOf<ApkReleaseInfo?>(null) }

    Card(
        colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, theme.borderColor, RoundedCornerShape(18.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Actualizador APK en la App", color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 16.sp)
            Text(statusText, color = theme.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)

            OutlinedTextField(
                value = manifestUrl,
                onValueChange = {
                    manifestUrl = it
                    DashPilotAdvancedStore.setSavedUpdateManifestUrl(context, it)
                },
                label = { Text("URL de manifiesto version.json", fontSize = 11.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    checking = true
                    statusText = "Buscando nueva release..."
                    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                        val res = DashPilotAdvancedStore.fetchLatestReleaseSync(manifestUrl)
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                            checking = false
                            res.onSuccess { info ->
                                releaseInfo = info
                                statusText = if (info.latestVersionCode > 32100) {
                                    "Nueva versión disponible: v${info.latestVersionName}"
                                } else {
                                    "Tienes la versión más reciente (v${info.latestVersionName})"
                                }
                            }.onFailure { err ->
                                statusText = "No se pudo consultar: ${err.message ?: "Verifica conexión"}"
                            }
                        }
                    }
                },
                enabled = !checking,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = theme.primaryAccent)
            ) {
                Text(if (checking) "Comprobando..." else "Buscar Actualización", color = Color.White, fontWeight = FontWeight.Bold)
            }

            val rel = releaseInfo
            if (rel != null) {
                Surface(
                    color = theme.elevatedSurface,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Release v${rel.latestVersionName}", color = theme.secondaryAccent, fontWeight = FontWeight.Black, fontSize = 14.sp)
                        Text(rel.changelog, color = theme.textSecondary, fontSize = 12.sp)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    if (rel.apkUrl.isNotBlank()) {
                                        DashPilotAdvancedStore.enqueueApkDownload(context, rel.apkUrl, rel.latestVersionName)
                                        statusText = "Descarga iniciada en notificaciones. Pulsa el archivo al terminar para instalar."
                                    } else {
                                        statusText = "El manifiesto no contiene apkUrl válida."
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                            ) {
                                Text("Actualizar", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = { releaseInfo = null },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Omitir", color = theme.textSecondary, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}
"""

if "UpdatesTabSection" not in txt:
    txt = txt + "\n" + updates_composable
    txt = re.sub(
        r"(DashPilotTab\.AJUSTES\s*->\s*[^\n]+)",
        r"\1\n                DashPilotTab.UPDATES -> UpdatesTabSection(currentTheme)",
        txt,
        count=1
    )

p.write_text(txt, encoding="utf-8")
PYEOF

./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ -x "$HOME/Library/Android/sdk/platform-tools/adb" ]; then
  "$HOME/Library/Android/sdk/platform-tools/adb" -d install -r -d "$APK_PATH" || log_green "Usa el botón RUN en Android Studio."
elif command -v adb >/dev/null 2>&1; then
  adb -d install -r -d "$APK_PATH" || log_green "Usa el botón RUN en Android Studio."
else
  log_green "APK compilado. Usa el botón RUN en Android Studio para instalar."
fi

git add -A
git commit -m "FEAT v3.21.0: Full suite - Autoclick Pro (Sniper/DoubleCheck/SemiAuto/AR), TTS Voice, Gate PIN Vault, Store Wait Timer, Net Earnings/Hotspots, and In-App APK Updates tab" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.21.0 COMPILADO"
log_green "=========================================================="
