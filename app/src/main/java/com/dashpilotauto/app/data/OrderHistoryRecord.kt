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
    val customerAddress: String = "",
    // D02_LEDGER_FIELDS
    val basePay: Double? = null,
    val tipAmount: Double? = null,
    val stopsCount: Int = 1,
    val isShopAndDeliver: Boolean = false,
    val platformApp: String = "doordash"
) {
    val dollarsPerMile: Double
        get() = if (miles > 0.0) payout / miles else 0.0

    val minutesPerMile: Double
        get() = if (miles > 0.0 && minutes > 0) minutes.toDouble() / miles else 0.0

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
        basePay?.let { put("basePay", it) }
        tipAmount?.let { put("tipAmount", it) }
        put("stopsCount", stopsCount.coerceAtLeast(1))
        put("isShopAndDeliver", isShopAndDeliver)
        put("platformApp", platformApp.ifBlank { "doordash" })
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
            customerAddress = obj.optString("customerAddress", ""),
            basePay = if (obj.has("basePay") && !obj.isNull("basePay")) obj.optDouble("basePay") else null,
            tipAmount = if (obj.has("tipAmount") && !obj.isNull("tipAmount")) obj.optDouble("tipAmount") else null,
            stopsCount = obj.optInt("stopsCount", 1).coerceAtLeast(1),
            isShopAndDeliver = obj.optBoolean("isShopAndDeliver", false),
            platformApp = obj.optString("platformApp", "doordash").ifBlank { "doordash" }
        )
    }
}
