package com.dashpilotauto.app.engine

import java.util.Locale

enum class DeliveryPlatform(val title: String, val androidPackage: String, val cues: Set<String>) {
    DOORDASH("DoorDash", "com.doordash.driverapp", setOf("accept", "aceptar", "decline", "rechazar")),
    UBER("Uber Eats", "com.ubercab.driver", setOf("accept", "aceptar", "delivery request", "solicitud de entrega", "match")),
    INSTACART("Instacart", "com.instacart.shopper", setOf("accept batch", "view batch", "aceptar lote", "aceptar pedido")),
    SPARK("Spark", "com.walmart.sparkdriver", setOf("accept offer", "aceptar oferta", "accept", "aceptar", "round robin")),
    FLEX("Amazon Flex", "com.amazon.rabbit", setOf("accept", "aceptar", "reserve", "reservar", "schedule block"));

    companion object {
        fun fromPackage(pkg: String): DeliveryPlatform? = entries.firstOrNull { it.androidPackage == pkg }
    }
}

data class PlatformObservation(
    val platform: DeliveryPlatform,
    val metrics: OfferMetrics,
    val items: Int?,
    val delicate: Set<String>,
    val difficulty: String?,
    val offerCue: Boolean,
    val durationHours: Boolean,
    val payoutPerItem: Double?
) {
    val complete: Boolean get() = offerCue && metrics.hasCompleteMetrics
}

object MultiPlatformOfferReview {
    private val itemRegex = Regex("""(?<![\d.,-])(\d{1,3})\s*(?:items?|art[ií]culos?|products?|productos?)\b""", RegexOption.IGNORE_CASE)
    private val hoursRegex = Regex("""(?<![\d.,-])(\d{1,2}(?:[.,]\d{1,2})?)\s*(?:hours?|hrs?|horas?|h)\b""", RegexOption.IGNORE_CASE)
    private val delicateWords = mapOf(
        "drinks" to Regex("""\b(?:drinks?|bebidas?|sodas?|refrescos?|coffee|caf[eé])\b"""),
        "soup" to Regex("""\b(?:soups?|sopas?)\b"""),
        "ice cream" to Regex("""\b(?:ice cream|helados?)\b"""),
        "pizza" to Regex("""\b(?:pizzas?)\b"""),
        "fragile" to Regex("""\b(?:fragile|fr[aá]gil|eggs|huevos)\b"""),
        "heavy" to Regex("""\b(?:heavy|pesad[oa]s?|case of water|caja de agua)\b""")
    )
    fun inspect(platform: DeliveryPlatform, raw: List<String>, cues: Set<String> = platform.cues): PlatformObservation {
        val lines = raw.take(180).map { it.take(200).trim() }.filter { it.isNotBlank() }
        val lower = lines.map { it.lowercase(Locale.ROOT) }
        // Only exact labels; a balance screen or chat containing a substring is not an offer.
        val cue = lower.any { it in cues }
        val metrics = OfferMetricsParser.parse(lines)
        val hours = if (platform == DeliveryPlatform.FLEX && metrics.estimatedMinutes == null)
            lines.flatMap { hoursRegex.findAll(it).map { m -> m.groupValues[1].replace(',', '.').toDoubleOrNull() }.toList() }
                .filterNotNull().distinct().singleOrNull()?.takeIf { it in 0.5..12.0 } else null
        val reviewed = if (hours != null) metrics.copy(estimatedMinutes = kotlin.math.round(hours * 60).toInt()) else metrics
        val items = lines.flatMap { itemRegex.findAll(it).mapNotNull { m -> m.groupValues[1].toIntOrNull() }.toList() }
            .filter { it > 0 }.distinct().singleOrNull()
        val categories = delicateWords.filterValues { r -> lower.any { r.containsMatchIn(it) } }.keys
        val shopping = platform == DeliveryPlatform.INSTACART || lower.any { it == "shop & deliver" || it == "shop and deliver" || it == "compra y entrega" }
        val difficulty = if (!shopping || items == null) null else when {
            "heavy" in categories -> "heavy"
            items >= 45 -> "high"
            items >= 20 -> "medium"
            else -> "light"
        }
        return PlatformObservation(platform, reviewed, items, categories, difficulty, cue, hours != null,
            if (shopping && items != null) reviewed.payout?.div(items) else null)
    }
}

data class JourneyAdjustment(val grossPerMile: Double?, val grossPerHour: Double?, val netAfterTolls: Double?,
    val adjustedPerMile: Double?, val adjustedPerHour: Double?)

object JourneyReviewEngine {
    fun assess(pay: Double?, miles: Double?, minutes: Int?, returnMiles: Double?, returnMinutes: Int?, tolls: Double?): JourneyAdjustment? {
        if (pay == null || !pay.isFinite() || pay < 0 || miles == null || !miles.isFinite() || miles <= 0 ||
            minutes == null || minutes <= 0 || returnMiles == null || !returnMiles.isFinite() || returnMiles < 0 ||
            returnMinutes == null || returnMinutes < 0 || tolls == null || !tolls.isFinite() || tolls < 0) return null
        val original = OfferEconomicsEngine.calculate(pay, miles, minutes)
        val adjusted = OfferEconomicsEngine.calculate((pay - tolls).coerceAtLeast(0.0), miles, minutes, returnMiles, returnMinutes)
        val net = pay - tolls
        val totalMiles = adjusted.projectedMiles ?: return null
        val totalMinutes = adjusted.projectedMinutes ?: return null
        return JourneyAdjustment(original.grossDollarsPerMile, original.grossDollarsPerHour, net,
            net / totalMiles, net * 60 / totalMinutes)
    }
}


data class MarginalReview(val originalPerHour: Double, val combinedPerHour: Double,
    val incrementalPerHour: Double, val combinedPerMile: Double)

object MarginalOfferReview {
    fun assess(originalPay: Double?, originalMiles: Double?, originalMinutes: Int?,
               addPay: Double?, addMiles: Double?, addMinutes: Int?): MarginalReview? {
        if (originalPay == null || !originalPay.isFinite() || originalPay < 0 ||
            originalMiles == null || !originalMiles.isFinite() || originalMiles <= 0 ||
            originalMinutes == null || originalMinutes <= 0 ||
            addPay == null || !addPay.isFinite() || addPay < 0 ||
            addMiles == null || !addMiles.isFinite() || addMiles < 0 ||
            addMinutes == null || addMinutes <= 0) return null
        val sumPay = originalPay + addPay
        val sumMiles = originalMiles + addMiles
        val sumMinutes = originalMinutes.toLong() + addMinutes
        if (!sumPay.isFinite() || !sumMiles.isFinite()) return null
        return MarginalReview(originalPay * 60 / originalMinutes, sumPay * 60 / sumMinutes,
            addPay * 60 / addMinutes, sumPay / sumMiles)
            .takeIf { it.originalPerHour.isFinite() && it.combinedPerHour.isFinite() &&
                it.incrementalPerHour.isFinite() && it.combinedPerMile.isFinite() }
    }
}
