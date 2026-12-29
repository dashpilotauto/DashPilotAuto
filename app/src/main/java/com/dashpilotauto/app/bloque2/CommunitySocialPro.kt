package com.dashpilotauto.app.bloque2

import java.util.Locale
import kotlin.math.floor

enum class CommunityAlertType(val label: String) {
    HEAVY_TRAFFIC("Tráfico pesado"),
    SLOW_RESTAURANT("Restaurante saturado"),
    HOT_ZONE("Zona caliente"),
    ROAD_HAZARD("Obra / Incidente vial")
}

enum class PlatformServiceStatus(val label: String) {
    OPERATIONAL("Operativa"),
    DEGRADED("Lenta / Reportes"),
    OUTAGE("Caída reportada")
}

data class CommunityMapReport(
    val id: String,
    val type: CommunityAlertType,
    val lat: Double,
    val lng: Double,
    val note: String,
    val createdAtMs: Long,
    val expiresAtMs: Long
)

data class ClanRadarZone(
    val zoneBucket: String,
    val approxLat: Double,
    val approxLng: Double,
    val activeMembers: Int
)

data class FeatureSuggestionItem(
    val id: String,
    val title: String,
    val votes: Int
)

object CommunitySocialProEngine {

    // 15. Reportes comunitarios activos con expiración automática
    fun activeCommunityReports(reports: List<CommunityMapReport>, nowMs: Long = System.currentTimeMillis()): List<CommunityMapReport> =
        reports.filter { it.expiresAtMs > nowMs }.sortedByDescending { it.createdAtMs }

    // 16. Radar de Clan con privacidad (agrupa por cuadrícula aproximada ~3 millas, sin dirección exacta)
    fun buildPrivateClanRadar(memberCoords: List<Pair<Double, Double>>): List<ClanRadarZone> {
        return memberCoords.groupBy { (lat, lng) ->
            val bLat = floor(lat * 20.0) / 20.0
            val bLng = floor(lng * 20.0) / 20.0
            "$bLat,$bLng"
        }.map { (bucket, list) ->
            val parts = bucket.split(",")
            ClanRadarZone(
                zoneBucket = bucket,
                approxLat = parts[0].toDouble() + 0.025,
                approxLng = parts[1].toDouble() + 0.025,
                activeMembers = list.size
            )
        }.sortedByDescending { it.activeMembers }
    }

    // 56. Tarjeta compartible de resumen del día (sin direcciones ni datos privados)
    fun buildShareableShiftSummaryText(
        grossEarnings: Double,
        bestOrderPayout: Double,
        ordersCount: Int,
        rankLabel: String
    ): String = String.format(
        Locale.US,
        "🏁 Turno DashPilotAuto | $%.2f en %d órdenes · Mejor orden: $%.2f · Rango: %s #DashPilotAuto",
        grossEarnings, ordersCount, bestOrderPayout, rankLabel
    )

    // 57. Buzón de sugerencias y votaciones
    fun upvoteSuggestion(list: List<FeatureSuggestionItem>, id: String): List<FeatureSuggestionItem> =
        list.map { if (it.id == id) it.copy(votes = it.votes + 1) else it }.sortedByDescending { it.votes }

    // 58. Estado de plataformas de reparto según reportes recientes
    fun classifyPlatformHealth(recentFailureReportsLast15Min: Int): PlatformServiceStatus = when {
        recentFailureReportsLast15Min >= 10 -> PlatformServiceStatus.OUTAGE
        recentFailureReportsLast15Min >= 3 -> PlatformServiceStatus.DEGRADED
        else -> PlatformServiceStatus.OPERATIONAL
    }
}
