package com.dashpilotauto.app.bloque1

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

enum class HeatmapLayerMetric { DOLLARS_PER_HOUR, DOLLARS_PER_MILE, NET_PROFIT }
enum class ZoneHeatTier { HOT, MODERATE, COLD }
enum class WaitSemaphore { FAST_GREEN, MODERATE_YELLOW, SLOW_RED }
enum class DistanceSource { CONFIRMED_API, ESTIMATED_FALLBACK }

data class GeoObservation(
    val lat: Double,
    val lng: Double,
    val platform: String,
    val payout: Double,
    val miles: Double,
    val minutes: Int,
    val waitMinutes: Int = 0,
    val netProfit: Double = payout,
    val timestampMs: Long = System.currentTimeMillis()
)

data class HeatZoneSummary(
    val zoneId: String,
    val centerLat: Double,
    val centerLng: Double,
    val observations: Int,
    val avgDollarsPerHour: Double,
    val avgDollarsPerMile: Double,
    val avgNetProfit: Double,
    val avgWaitMinutes: Double,
    val tier: ZoneHeatTier,
    val reliability: DataReliability,
    val isEstimatedOnly: Boolean = true
)

data class BackToHomeConfig(
    val enabled: Boolean = false,
    val homeLat: Double = 0.0,
    val homeLng: Double = 0.0,
    val radiusMiles: Double = 5.0
)

data class BackToHomeEvaluation(
    val movesCloserToHome: Boolean,
    val currentDistanceMiles: Double,
    val postDeliveryDistanceMiles: Double,
    val deltaMiles: Double,
    val withinTargetRadius: Boolean
)

data class SmartRestaurantMetric(
    val name: String,
    val avgWaitMinutes: Double,
    val observations: Int,
    val hardParking: Boolean = false,
    val isFavorite: Boolean = false,
    val isBlacklisted: Boolean = false
) {
    val semaphore: WaitSemaphore
        get() = when {
            isBlacklisted || avgWaitMinutes >= 12.0 -> WaitSemaphore.SLOW_RED
            avgWaitMinutes >= 6.0 -> WaitSemaphore.MODERATE_YELLOW
            else -> WaitSemaphore.FAST_GREEN
        }
}

data class EncryptedGateRecord(
    val id: String,
    val complexName: String,
    val gateCode: String,
    val accessNotes: String,
    val lat: Double,
    val lng: Double,
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class RoutePreviewResult(
    val shownMiles: Double,
    val calculatedMiles: Double,
    val distanceSource: DistanceSource,
    val estimatedMinutes: Int,
    val fuelCost: Double,
    val tollCost: Double,
    val projectedNetProfit: Double,
    val milesDiscrepancy: Double
)

object MapsGeoIntelligenceProEngine {

    fun haversineMiles(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val r = 3958.8
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLng / 2) * sin(dLng / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return r * c
    }

    fun buildHeatmapZones(
        observations: List<GeoObservation>,
        metric: HeatmapLayerMetric = HeatmapLayerMetric.DOLLARS_PER_HOUR,
        platformFilter: String? = null
    ): List<HeatZoneSummary> {
        val filtered = observations.filter { obs ->
            platformFilter.isNullOrBlank() || obs.platform.equals(platformFilter, ignoreCase = true)
        }
        val grouped = filtered.groupBy { obs ->
            val latBucket = floor(obs.lat * 25.0) / 25.0
            val lngBucket = floor(obs.lng * 25.0) / 25.0
            "$latBucket,$lngBucket"
        }
        return grouped.map { (id, list) ->
            val avgLat = list.map { it.lat }.average()
            val avgLng = list.map { it.lng }.average()
            val totalPay = list.sumOf { it.payout }
            val totalMiles = list.sumOf { it.miles }.coerceAtLeast(0.1)
            val totalHours = (list.sumOf { it.minutes }.coerceAtLeast(1) / 60.0)
            val dph = totalPay / totalHours
            val dpm = totalPay / totalMiles
            val avgNet = list.map { it.netProfit }.average()
            val avgWait = list.map { it.waitMinutes }.average()
            val score = when (metric) {
                HeatmapLayerMetric.DOLLARS_PER_HOUR -> dph
                HeatmapLayerMetric.DOLLARS_PER_MILE -> dpm * 10.0
                HeatmapLayerMetric.NET_PROFIT -> avgNet * 2.0
            }
            val tier = when {
                score >= 24.0 && avgWait < 12.0 -> ZoneHeatTier.HOT
                score >= 16.0 -> ZoneHeatTier.MODERATE
                else -> ZoneHeatTier.COLD
            }
            HeatZoneSummary(
                zoneId = id,
                centerLat = avgLat,
                centerLng = avgLng,
                observations = list.size,
                avgDollarsPerHour = dph,
                avgDollarsPerMile = dpm,
                avgNetProfit = avgNet,
                avgWaitMinutes = avgWait,
                tier = tier,
                reliability = DataReliability.fromObservations(list.size),
                isEstimatedOnly = true
            )
        }.sortedByDescending { it.avgDollarsPerHour }
    }

    fun evaluateBackToHome(
        config: BackToHomeConfig,
        driverLat: Double,
        driverLng: Double,
        dropoffLat: Double,
        dropoffLng: Double
    ): BackToHomeEvaluation {
        val currentDist = haversineMiles(driverLat, driverLng, config.homeLat, config.homeLng)
        val postDist = haversineMiles(dropoffLat, dropoffLng, config.homeLat, config.homeLng)
        val delta = currentDist - postDist
        return BackToHomeEvaluation(
            movesCloserToHome = delta > 0.25,
            currentDistanceMiles = currentDist,
            postDeliveryDistanceMiles = postDist,
            deltaMiles = delta,
            withinTargetRadius = postDist <= config.radiusMiles.coerceAtLeast(0.5)
        )
    }

    fun evaluateRoutePreview(
        payout: Double,
        shownMiles: Double,
        apiMiles: Double?,
        apiMinutes: Int?,
        mpg: Double = 28.0,
        gasPricePerGallon: Double = 3.25,
        tollCost: Double = 0.0
    ): RoutePreviewResult {
        val confirmed = apiMiles != null && apiMiles > 0.0
        val calcMiles = if (confirmed) apiMiles!! else shownMiles.coerceAtLeast(0.1)
        val estMin = apiMinutes?.takeIf { it > 0 } ?: (calcMiles * 2.8).roundToInt().coerceAtLeast(4)
        val fuel = (calcMiles / mpg.coerceAtLeast(5.0)) * gasPricePerGallon.coerceAtLeast(0.5)
        val net = payout - fuel - tollCost.coerceAtLeast(0.0)
        return RoutePreviewResult(
            shownMiles = shownMiles,
            calculatedMiles = calcMiles,
            distanceSource = if (confirmed) DistanceSource.CONFIRMED_API else DistanceSource.ESTIMATED_FALLBACK,
            estimatedMinutes = estMin,
            fuelCost = fuel,
            tollCost = tollCost,
            projectedNetProfit = net,
            milesDiscrepancy = calcMiles - shownMiles
        )
    }

    fun findNearbyGateCodes(
        records: List<EncryptedGateRecord>,
        lat: Double,
        lng: Double,
        radiusMeters: Double = 180.0
    ): List<EncryptedGateRecord> {
        val radiusMiles = radiusMeters / 1609.34
        return records.filter { haversineMiles(lat, lng, it.lat, it.lng) <= radiusMiles }
    }

    fun launchExternalNavigation(context: Context, lat: Double, lng: Double, preferWaze: Boolean = false): Boolean {
        val uri = if (preferWaze) {
            Uri.parse("https://waze.com/ul?ll=$lat,$lng&navigate=yes")
        } else {
            Uri.parse("google.navigation:q=$lat,$lng")
        }
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    // Cifrado AES-GCM local para códigos de portón y notas de acceso
    fun encryptPayload(plain: String, secretSeed: String): String {
        val keyBytes = MessageDigest.getInstance("SHA-256").digest(secretSeed.toByteArray(Charsets.UTF_8))
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"))
        val iv = cipher.iv
        val enc = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + enc.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(enc, 0, combined, iv.size, enc.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    fun decryptPayload(cipherTextB64: String, secretSeed: String): String {
        val combined = Base64.decode(cipherTextB64, Base64.NO_WRAP)
        val iv = combined.copyOfRange(0, 12)
        val enc = combined.copyOfRange(12, combined.size)
        val keyBytes = MessageDigest.getInstance("SHA-256").digest(secretSeed.toByteArray(Charsets.UTF_8))
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(enc), Charsets.UTF_8)
    }
}
