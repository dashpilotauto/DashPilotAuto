package com.dashpilotauto.app.engine

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Motor GPS para:
 * - Gate codes por ubicación (radio en metros).
 * - Geocerca "Llegué" (arrived).
 * - Filtro de regreso a casa (Return Home).
 * - Lista negra de direcciones.
 */
object GateCodeGeoEngine {

    data class SavedGateCode(
        val label: String,
        val code: String,
        val lat: Double,
        val lng: Double,
        val notes: String = ""
    )

    data class GeoPoint(val lat: Double, val lng: Double)

    private val gateCodes = mutableListOf<SavedGateCode>()
    private val blacklistedAddresses = mutableSetOf<String>()
    private var homePoint: GeoPoint? = null

    fun setHomeLocation(lat: Double, lng: Double) {
        homePoint = GeoPoint(lat, lng)
    }

    fun getHomeLocation(): GeoPoint? = homePoint

    fun saveGateCode(entry: SavedGateCode) {
        gateCodes.removeAll { it.label.equals(entry.label, ignoreCase = true) }
        gateCodes.add(entry)
    }

    fun getAllGateCodes(): List<SavedGateCode> = gateCodes.toList()

    fun findNearbyGateCode(lat: Double, lng: Double, radiusMeters: Double = 150.0): SavedGateCode? {
        return gateCodes
            .map { it to distanceMeters(lat, lng, it.lat, it.lng) }
            .filter { it.second <= radiusMeters }
            .minByOrNull { it.second }
            ?.first
    }

    fun isInsideArrivedGeofence(
        currentLat: Double,
        currentLng: Double,
        targetLat: Double,
        targetLng: Double,
        radiusMeters: Double = 85.0
    ): Boolean = distanceMeters(currentLat, currentLng, targetLat, targetLng) <= radiusMeters

    fun isHeadingTowardHome(
        currentLat: Double,
        currentLng: Double,
        dropoffLat: Double,
        dropoffLng: Double
    ): Boolean {
        val home = homePoint ?: return false
        val distNow = distanceMeters(currentLat, currentLng, home.lat, home.lng)
        val distAfter = distanceMeters(dropoffLat, dropoffLng, home.lat, home.lng)
        return distAfter < distNow
    }

    fun addBlacklistedAddress(address: String) {
        val clean = address.trim().lowercase()
        if (clean.isNotEmpty()) blacklistedAddresses.add(clean)
    }

    fun removeBlacklistedAddress(address: String) {
        blacklistedAddresses.remove(address.trim().lowercase())
    }

    fun getBlacklistedAddresses(): List<String> = blacklistedAddresses.sorted()

    fun isBlacklisted(address: String): Boolean {
        val clean = address.trim().lowercase()
        return blacklistedAddresses.any { clean.contains(it) || it.contains(clean) }
    }

    fun distanceMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val r = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2).pow(2.0) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2).pow(2.0)
        return 2 * r * atan2(sqrt(a), sqrt(1 - a))
    }
}
