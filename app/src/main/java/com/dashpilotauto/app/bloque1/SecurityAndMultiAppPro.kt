package com.dashpilotauto.app.bloque1

import android.content.Context
import android.content.Intent
import android.net.Uri
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

enum class RiskLevel(val label: String) { LOW("Riesgo bajo"), MODERATE("Riesgo moderado"), ELEVATED("Riesgo elevado") }

data class RiskAssessmentResult(
    val level: RiskLevel,
    val score: Int,
    val factualSignals: List<String>
)

data class PlatformPerformanceSummary(
    val platform: String,
    val orders: Int,
    val grossEarnings: Double,
    val estimatedNet: Double,
    val miles: Double,
    val activeHours: Double,
    val dollarsPerHour: Double,
    val dollarsPerMile: Double
)

data class ShiftSlotRecommendation(
    val dayOfWeek: Int,
    val hourBlock: Int,
    val avgDollarsPerHour: Double,
    val observations: Int,
    val reliability: DataReliability
)

data class SmartFilterProfileRule(
    val id: String,
    val name: String,
    val priority: Int,
    val platform: String? = null,
    val minDollarsPerMile: Double? = null,
    val minPayout: Double? = null,
    val maxMiles: Double? = null,
    val active: Boolean = true
)

data class ResolvedFilterDeltas(
    val appliedProfileIds: List<String>,
    val minDollarsPerMile: Double?,
    val minPayout: Double?,
    val maxMiles: Double?
)

object SecurityAndMultiAppProEngine {

    val SUPPORTED_PLATFORMS = listOf("DoorDash", "Uber Eats", "Instacart", "Spark Driver", "Amazon Flex", "Roadie")

    fun assessOrderRiskSignals(
        shownMiles: Double,
        calculatedMiles: Double,
        stopsCount: Int,
        payout: Double,
        hourOfDay: Int,
        priorTipReductionsForCustomer: Int = 0,
        unusualInstructions: Boolean = false
    ): RiskAssessmentResult {
        var score = 0
        val signals = mutableListOf<String>()
        if (calculatedMiles - shownMiles >= 1.5) {
            score += 30
            signals.add("Distancia calculada supera en ${String.format(Locale.US, "%.1f", calculatedMiles - shownMiles)} mi a la mostrada.")
        }
        if (stopsCount >= 2 && (payout / stopsCount) < 5.0) {
            score += 25
            signals.add("Múltiples paradas ($stopsCount) con pago promedio bajo por parada.")
        }
        if (hourOfDay >= 23 || hourOfDay <= 4) {
            score += 15
            signals.add("Horario nocturno: verificar si el comercio permanece abierto.")
        }
        if (priorTipReductionsForCustomer > 0) {
            score += 30
            signals.add("Registro previo de ajuste de propina en historial ($priorTipReductionsForCustomer).")
        }
        if (unusualInstructions) {
            score += 15
            signals.add("Instrucciones inusuales detectadas; confirmar dentro de la app oficial.")
        }
        val level = when {
            score >= 55 -> RiskLevel.ELEVATED
            score >= 25 -> RiskLevel.MODERATE
            else -> RiskLevel.LOW
        }
        return RiskAssessmentResult(level, score, signals)
    }

    fun launchSosMessage(context: Context, phone: String, lat: Double, lng: Double, useWhatsApp: Boolean = false): Boolean {
        val text = "SOS DashPilotAuto: comparto mi ubicación actual https://maps.google.com/?q=$lat,$lng"
        val cleanPhone = phone.filter { it.isDigit() || it == '+' }
        if (cleanPhone.isBlank()) return false
        return runCatching {
            val intent = if (useWhatsApp) {
                Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/${cleanPhone.removePrefix("+")}?text=${Uri.encode(text)}"))
            } else {
                Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$cleanPhone")).putExtra("sms_body", text)
            }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun openEmergencyDialer(context: Context, number: String = "911"): Boolean = runCatching {
        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }.getOrDefault(false)

    fun comparePlatforms(observations: List<GeoObservation>): List<PlatformPerformanceSummary> {
        return observations.groupBy { it.platform.ifBlank { "DoorDash" } }.map { (plat, list) ->
            val gross = list.sumOf { it.payout }
            val net = list.sumOf { it.netProfit }
            val miles = list.sumOf { it.miles }
            val hours = (list.sumOf { it.minutes }.coerceAtLeast(1) / 60.0)
            PlatformPerformanceSummary(
                platform = plat,
                orders = list.size,
                grossEarnings = gross,
                estimatedNet = net,
                miles = miles,
                activeHours = hours,
                dollarsPerHour = gross / hours,
                dollarsPerMile = if (miles > 0.0) gross / miles else 0.0
            )
        }.sortedByDescending { it.dollarsPerHour }
    }

    fun planTopShiftsLast30Days(observations: List<GeoObservation>, nowMs: Long = System.currentTimeMillis()): List<ShiftSlotRecommendation> {
        val cutoff = nowMs - 30L * 86_400_000L
        val recent = observations.filter { it.timestampMs >= cutoff }
        val cal = Calendar.getInstance()
        return recent.groupBy { obs ->
            cal.timeInMillis = obs.timestampMs
            cal.get(Calendar.DAY_OF_WEEK) to (cal.get(Calendar.HOUR_OF_DAY) / 3) * 3
        }.map { (key, list) ->
            val hours = (list.sumOf { it.minutes }.coerceAtLeast(1) / 60.0)
            val dph = list.sumOf { it.payout } / hours
            ShiftSlotRecommendation(
                dayOfWeek = key.first,
                hourBlock = key.second,
                avgDollarsPerHour = dph,
                observations = list.size,
                reliability = DataReliability.fromObservations(list.size)
            )
        }.sortedByDescending { it.avgDollarsPerHour }.take(6)
    }

    fun resolveSmartFilterProfiles(profiles: List<SmartFilterProfileRule>, activePlatform: String): ResolvedFilterDeltas {
        val matching = profiles
            .filter { it.active && (it.platform.isNullOrBlank() || it.platform.equals(activePlatform, ignoreCase = true)) }
            .sortedByDescending { it.priority }
        return ResolvedFilterDeltas(
            appliedProfileIds = matching.map { it.id },
            minDollarsPerMile = matching.firstNotNullOfOrNull { it.minDollarsPerMile },
            minPayout = matching.firstNotNullOfOrNull { it.minPayout },
            maxMiles = matching.firstNotNullOfOrNull { it.maxMiles }
        )
    }

    fun buildEncryptedBackupEnvelope(sections: Map<String, String>, secretSeed: String, schemaVersion: Int = 1): String {
        val root = JSONObject()
        root.put("schemaVersion", schemaVersion)
        root.put("createdAtMs", System.currentTimeMillis())
        val dataObj = JSONObject()
        sections.forEach { (k, v) -> dataObj.put(k, v) }
        root.put("sections", dataObj)
        return MapsGeoIntelligenceProEngine.encryptPayload(root.toString(), secretSeed)
    }

    fun restoreEncryptedBackupEnvelope(encryptedB64: String, secretSeed: String, selectedSections: Set<String>? = null): Map<String, String> {
        val raw = MapsGeoIntelligenceProEngine.decryptPayload(encryptedB64, secretSeed)
        val root = JSONObject(raw)
        val secObj = root.optJSONObject("sections") ?: return emptyMap()
        val out = mutableMapOf<String, String>()
        val keys = secObj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            if (selectedSections == null || k in selectedSections) {
                out[k] = secObj.optString(k, "")
            }
        }
        return out
    }
}
