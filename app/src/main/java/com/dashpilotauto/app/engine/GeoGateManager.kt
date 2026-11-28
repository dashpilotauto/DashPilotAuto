package com.dashpilotauto.app.engine

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class NearbyGateMatch(
    val record: GateRecord,
    val distanceMeters: Double
)

object GeoGateManager {

    fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2.0).pow(2.0) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2.0).pow(2.0)
        val c = 2.0 * atan2(sqrt(a), sqrt(1.0 - a))
        return r * c
    }

    fun findNearestWithinRadius(
        currentLat: Double?,
        currentLng: Double?,
        records: List<GateRecord>,
        radiusMeters: Double = 150.0
    ): NearbyGateMatch? {
        if (currentLat == null || currentLng == null) return null
        return records
            .filter { it.latitude != null && it.longitude != null && it.gateCode.isNotBlank() && it.gateCode != "N/A" }
            .mapNotNull { rec ->
                val d = distanceMeters(currentLat, currentLng, rec.latitude!!, rec.longitude!!)
                if (d <= radiusMeters) NearbyGateMatch(rec, d) else null
            }
            .minByOrNull { it.distanceMeters }
    }
}
