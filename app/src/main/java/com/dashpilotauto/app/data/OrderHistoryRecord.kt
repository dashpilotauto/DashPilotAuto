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
    val reason: String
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
    }

    companion object {
        fun fromJson(obj: JSONObject): OrderHistoryRecord? {
            return try {
                OrderHistoryRecord(
                    id = obj.optLong("id", System.currentTimeMillis()),
                    timestampMs = obj.optLong("timestampMs", System.currentTimeMillis()),
                    merchant = obj.optString("merchant", "Tienda").ifBlank { "Tienda" },
                    address = obj.optString("address", "Sin dirección").ifBlank { "Sin dirección" },
                    payout = obj.optDouble("payout", 0.0),
                    miles = obj.optDouble("miles", 0.0),
                    minutes = obj.optInt("minutes", 0),
                    accepted = obj.optBoolean("accepted", false),
                    reason = obj.optString("reason", "")
                )
            } catch (_: Exception) {
                null
            }
        }
    }
}

data class BubbleLiveOfferState(
    val hasOffer: Boolean = false,
    val phase: String = "ESPERA",
    val merchant: String = "Sin oferta activa",
    val address: String = "Esperando próxima orden",
    val payout: Double = 0.0,
    val miles: Double = 0.0,
    val minutes: Int = 0,
    val verdict: String = "LISTO",
    val statusSummary: String = "Sin oferta en pantalla",
    val expanded: Boolean = false
)
