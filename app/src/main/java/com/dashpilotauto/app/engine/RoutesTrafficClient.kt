package com.dashpilotauto.app.engine

import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

data class LiveRouteTrafficResult(
    val trafficMinutes: Int?,
    val trafficDelaySeconds: Int?,
    val hasSevereBottleneck: Boolean,
    val summary: String
)

object RoutesTrafficClient {

    fun estimateTrafficDelay(
        apiKey: String,
        originLat: Double?,
        originLng: Double?,
        destLat: Double?,
        destLng: Double?,
        fallbackMinutes: Int?,
        fallbackMiles: Double?,
        maxMinutesPerMile: Double,
        corridorsCsv: String,
        contextText: String
    ): LiveRouteTrafficResult {
        if (apiKey.isNotBlank() && originLat != null && originLng != null && destLat != null && destLng != null) {
            val live = queryGoogleRoutesApi(apiKey, originLat, originLng, destLat, destLng)
            if (live != null) return live
        }

        val mins = fallbackMinutes ?: return LiveRouteTrafficResult(
            trafficMinutes = null,
            trafficDelaySeconds = null,
            hasSevereBottleneck = false,
            summary = "Sin datos de tiempo para calcular tráfico"
        )
        val miles = fallbackMiles ?: 0.0
        val minPerMile = if (miles > 0.0) mins.toDouble() / miles else 0.0
        val lowerCtx = contextText.lowercase(Locale.US)
        val hitsCorridor = corridorsCsv.split(",")
            .map { it.trim().lowercase(Locale.US) }
            .filter { it.isNotEmpty() }
            .any { lowerCtx.contains(it) }

        val threshold = if (hitsCorridor) maxMinutesPerMile * 0.85 else maxMinutesPerMile
        val bottleneck = miles > 0.0 && minPerMile > threshold
        return LiveRouteTrafficResult(
            trafficMinutes = mins,
            trafficDelaySeconds = if (bottleneck) 240 else 0,
            hasSevereBottleneck = bottleneck,
            summary = if (bottleneck) {
                "Tráfico lento (${"%.1f".format(minPerMile)} min/mi > ${"%.1f".format(threshold)})"
            } else {
                "Fluidez normal (${"%.1f".format(minPerMile)} min/mi)"
            }
        )
    }

    private fun queryGoogleRoutesApi(
        apiKey: String,
        originLat: Double,
        originLng: Double,
        destLat: Double,
        destLng: Double
    ): LiveRouteTrafficResult? {
        return runCatching {
            val url = URL("https://routes.googleapis.com/directions/v2:computeRoutes")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 3500
                readTimeout = 3500
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("X-Goog-Api-Key", apiKey.trim())
                setRequestProperty("X-Goog-FieldMask", "routes.duration,routes.staticDuration")
            }

            val body = JSONObject().apply {
                put("origin", JSONObject().put("location", JSONObject().put("latLng", JSONObject().put("latitude", originLat).put("longitude", originLng))))
                put("destination", JSONObject().put("location", JSONObject().put("latLng", JSONObject().put("latitude", destLat).put("longitude", destLng))))
                put("travelMode", "DRIVE")
                put("routingPreference", "TRAFFIC_AWARE_OPTIMAL")
            }

            OutputStreamWriter(conn.outputStream).use { it.write(body.toString()) }
            if (conn.responseCode !in 200..299) return@runCatching null

            val responseText = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(responseText)
            val routes = json.optJSONArray("routes") ?: return@runCatching null
            if (routes.length() == 0) return@runCatching null
            val route0 = routes.getJSONObject(0)
            val durSec = parseSeconds(route0.optString("duration", "0s"))
            val staticSec = parseSeconds(route0.optString("staticDuration", route0.optString("duration", "0s")))
            val delaySec = (durSec - staticSec).coerceAtLeast(0)
            val mins = (durSec / 60).coerceAtLeast(1)
            val severe = delaySec >= 300
            LiveRouteTrafficResult(
                trafficMinutes = mins,
                trafficDelaySeconds = delaySec,
                hasSevereBottleneck = severe,
                summary = "Routes API: $mins min (retraso tráfico ${delaySec / 60}m ${delaySec % 60}s)"
            )
        }.getOrNull()
    }

    private fun parseSeconds(raw: String): Int {
        val digits = raw.removeSuffix("s").trim()
        return digits.toDoubleOrNull()?.toInt() ?: 0
    }
}
