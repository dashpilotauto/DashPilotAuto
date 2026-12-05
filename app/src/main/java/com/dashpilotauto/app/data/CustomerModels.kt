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

private fun resolveCustomerName(rawName: String?, fallbackText: String? = null): String {
    val blocked = setOf(
        "sin detectar", "cliente no detectado", "cliente plano norte",
        "plano norte", "plano", "dallas", "la orden incluye", "bebida",
        "instrucciones de estacionamiento", "a la llegada",
        "instrucciones de recolección", "protección contra demoras",
        "comenzar retiro", "orden para", "order for", "verdadero", "falso"
    )

    fun isValidName(candidate: String): Boolean {
        val t = candidate.trim()
        if (t.length < 2 || t.length > 42) return false
        val low = t.lowercase()
        if (
            low in blocked ||
            low.startsWith("cliente plano") ||
            low.startsWith("cliente no detectado") ||
            low.endsWith(" artículos") ||
            low.endsWith(" artículo")
        ) return false
        if (t.contains("$") || t.any { it.isDigit() }) return false
        return t.any { it.isLetter() }
    }

    val combined = listOfNotNull(rawName, fallbackText).joinToString("\n")
    val patterns = listOf(
        Regex("""(?im)(?:orden\s+para|order\s+for)\s*[:\-]?\s*([A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\-]+(?:\s+[A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\-]+){0,2})"""),
        Regex("""(?im)(?:orden\s+para|order\s+for)\s*[\r\n]+\s*([A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\-]+(?:\s+[A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\-]+){0,2})"""),
        Regex("""(?im)(?:cliente|customer)\s*[:\-]?\s*([A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\-]+(?:\s+[A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\-]+){0,2})""")
    )

    for (rx in patterns) {
        val m = rx.find(combined)
        if (m != null) {
            val found = m.groupValues[1].trim()
            if (isValidName(found)) return found
        }
    }

    val direct = rawName?.trim().orEmpty()
    if (isValidName(direct)) return direct

    return "Sin detectar"
}

