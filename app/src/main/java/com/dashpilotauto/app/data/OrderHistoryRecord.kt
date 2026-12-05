package com.dashpilotauto.app.data

import org.json.JSONObject

data class OrderHistoryRecord(
    val id: Long,
    val timestampMs: Long,
    val merchant: String,
    val address: String,
    val payout: Double,
    val miles: Double,
    val minutes: Int,
    val accepted: Boolean,
    val reason: String,
    val customerName: String = "",
    val customerAddress: String = ""
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("timestampMs", timestampMs)
        put("merchant", merchant)
        put("address", address)
        put("payout", payout)
        put("miles", miles)
        put("minutes", minutes)
        put("accepted", accepted)
        put("reason", reason)
        put("customerName", customerName)
        put("customerAddress", customerAddress)
    }

    companion object {
        fun fromJson(obj: JSONObject): OrderHistoryRecord = OrderHistoryRecord(
            id = obj.optLong("id", System.currentTimeMillis()),
            timestampMs = obj.optLong("timestampMs", System.currentTimeMillis()),
            merchant = obj.optString("merchant", "Orden"),
            address = obj.optString("address", "Sin dirección"),
            payout = obj.optDouble("payout", 0.0),
            miles = obj.optDouble("miles", 0.0),
            minutes = obj.optInt("minutes", 0),
            accepted = obj.optBoolean("accepted", false),
            reason = obj.optString("reason", ""),
            customerName = obj.optString("customerName", ""),
            customerAddress = obj.optString("customerAddress", "")
        )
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

