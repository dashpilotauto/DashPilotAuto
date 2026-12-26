#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/3] Actualizando versión a v3.13.2..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}3132", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.13.2{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/3] Escribiendo CustomerModels.kt limpio y sin llaves sobrantes..."
mkdir -p app/src/main/java/com/dashpilotauto/app/data
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/data/CustomerModels.kt
package com.dashpilotauto.app.data

import org.json.JSONArray
import org.json.JSONObject

enum class DwellingType(val label: String) {
    APARTAMENTO("Apartamento"),
    EDIFICIO("Edificio"),
    CASA("Casa");

    companion object {
        fun detect(rawText: String): DwellingType {
            val low = rawText.lowercase()
            return when {
                low.contains("apt") || low.contains("apartamento") ||
                    low.contains("unit") || Regex("""#\s*[a-z0-9-]{1,8}""", RegexOption.IGNORE_CASE).containsMatchIn(low) -> APARTAMENTO
                low.contains("edificio") || low.contains("building") ||
                    low.contains("bldg") || low.contains("suite") ||
                    low.contains("ste ") || low.contains("piso") || low.contains("floor") ||
                    low.contains("condo") || low.contains("tower") -> EDIFICIO
                else -> CASA
            }
        }

        fun fromName(name: String): DwellingType =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: CASA
    }
}

object AccessCodeDetector {
    private val labeledPatterns = listOf(
        Regex("""(?:c[oó]digo|code|pin|clave|gate|port[oó]n|acceso|access|keypad|entry|buzzer|box|callbox)[:\s#-]*([#*]?[A-Za-z0-9]{3,8}#?)""", RegexOption.IGNORE_CASE),
        Regex("""#([0-9]{3,8})"""),
        Regex("""\*([0-9]{3,8})#?""")
    )

    fun extractCode(texts: List<String>, address: String): String {
        val candidates = ArrayList<String>()
        candidates.add(address)
        texts.forEach { line ->
            val low = line.lowercase()
            if (low.contains("código") || low.contains("codigo") || low.contains("code") ||
                low.contains("pin") || low.contains("gate") || low.contains("portón") ||
                low.contains("porton") || low.contains("acceso") || low.contains("entry") ||
                low.contains("buzzer") || low.contains("apt") || low.contains("suite") ||
                line.contains("#") || line.contains("*")
            ) {
                candidates.add(line)
            }
        }

        for (src in candidates) {
            for (pat in labeledPatterns) {
                val match = pat.find(src)
                val raw = match?.groupValues?.lastOrNull()?.trim().orEmpty()
                if (isValidAccessCode(raw)) {
                    return raw
                }
            }
        }
        return ""
    }

    private fun isValidAccessCode(code: String): Boolean {
        val cleaned = code.trim('#', '*')
        if (cleaned.length !in 3..8) return false
        if (!cleaned.any { it.isDigit() }) return false
        if (cleaned.matches(Regex("""^\d{5}$""")) && cleaned.startsWith("75")) return false
        return true
    }
}

data class CustomerStoreOrder(
    val orderId: Long,
    val timestampMs: Long,
    val storeName: String,
    val storeAddress: String,
    val payout: Double,
    val miles: Double,
    val minutes: Int
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("orderId", orderId)
        put("timestampMs", timestampMs)
        put("storeName", storeName)
        put("storeAddress", storeAddress)
        put("payout", payout)
        put("miles", miles)
        put("minutes", minutes)
    }

    companion object {
        fun fromJson(obj: JSONObject): CustomerStoreOrder? {
            return try {
                CustomerStoreOrder(
                    orderId = obj.optLong("orderId", System.currentTimeMillis()),
                    timestampMs = obj.optLong("timestampMs", System.currentTimeMillis()),
                    storeName = obj.optString("storeName", "Tienda").ifBlank { "Tienda" },
                    storeAddress = obj.optString("storeAddress", "Sin dirección"),
                    payout = obj.optDouble("payout", 0.0),
                    miles = obj.optDouble("miles", 0.0),
                    minutes = obj.optInt("minutes", 0)
                )
            } catch (_: Exception) {
                null
            }
        }
    }
}

data class CustomerProfile(
    val customerKey: String,
    val customerName: String,
    val customerAddress: String,
    val dwellingType: DwellingType,
    val accessCode: String = "",
    val note: String = "",
    val blacklisted: Boolean = false,
    val lastUpdatedMs: Long = System.currentTimeMillis(),
    val orders: List<CustomerStoreOrder> = emptyList()
) {
    val totalSpent: Double get() = orders.sumOf { it.payout }

    fun toJson(): JSONObject = JSONObject().apply {
        put("customerKey", customerKey)
        put("customerName", customerName)
        put("customerAddress", customerAddress)
        put("dwellingType", dwellingType.name)
        put("accessCode", accessCode)
        put("note", note)
        put("blacklisted", blacklisted)
        put("lastUpdatedMs", lastUpdatedMs)
        val arr = JSONArray()
        orders.forEach { arr.put(it.toJson()) }
        put("orders", arr)
    }

    companion object {
        fun fromJson(obj: JSONObject): CustomerProfile? {
            return try {
                val ordersArr = obj.optJSONArray("orders") ?: JSONArray()
                val parsedOrders = ArrayList<CustomerStoreOrder>()
                for (i in 0 until ordersArr.length()) {
                    ordersArr.optJSONObject(i)?.let { o ->
                        CustomerStoreOrder.fromJson(o)?.let { parsedOrders.add(it) }
                    }
                }
                val name = obj.optString("customerName", "").trim()
                if (name.isBlank()) return null
                CustomerProfile(
                    customerKey = obj.optString("customerKey", name.lowercase()),
                    customerName = name,
                    customerAddress = obj.optString("customerAddress", "Dirección pendiente"),
                    dwellingType = DwellingType.fromName(obj.optString("dwellingType", "CASA")),
                    accessCode = obj.optString("accessCode", ""),
                    note = obj.optString("note", ""),
                    blacklisted = obj.optBoolean("blacklisted", false),
                    lastUpdatedMs = obj.optLong("lastUpdatedMs", System.currentTimeMillis()),
                    orders = parsedOrders
                )
            } catch (_: Exception) {
                null
            }
        }
    }
}
KTEOF

log_green "[3/3] Compilando APK v3.13.2 e instalando..."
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
git commit -m "FIX v3.13.2: Clean CustomerModels.kt syntax and block bodies" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.13.2 COMPILADO"
log_green "=========================================================="
