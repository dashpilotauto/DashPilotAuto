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
