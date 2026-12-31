package com.dashpilotauto.app.engine

data class RealOfferReadOnly(val payout: Double, val miles: Double, val minutes: Int)

// Counts are safe to log: never include the amounts, addresses or raw screen text.
data class RealOfferMetricProbe(val metrics: RealOfferReadOnly?, val payCount: Int,
    val milesCount: Int, val minutesCount: Int) {
    val contradictory: Boolean get() = payCount > 1 || milesCount > 1 || minutesCount > 1
    val summary: String get() = "pay=$payCount miles=$milesCount minutes=$minutesCount"
}

object RealOfferReadOnlyEngine {
    private val pay = Regex("""(?<![-\d])\$\s*(\d+(?:[.,]\d{1,2})?)(?![\d.,])""")
    private val distance = Regex("""(?<![-\d.,:])(\d+(?:[.,]\d+)?)\s*(?:millas?|miles?|mi)\b""", RegexOption.IGNORE_CASE)
    private val duration = Regex("""(?<![-\d.,:])(\d+)\s*(?:minutos?|minutes?|mins?|min)\b""", RegexOption.IGNORE_CASE)
    private val component = Regex("""^(?:propinas?|tips?|pago base|base pay|bonos?|bonus|peak pay)\b""")

    fun offerLines(texts: List<String>): List<String> =
        texts.flatMap { it.lines() }.map { it.replace('\u00A0', ' ').replace('\u202F', ' ').trim() }
            .filterNot {
                val n = RouteLaunchProEngine.normalize(it)
                n.contains("este dash") || n.contains("this dash") ||
                    n.contains("ganancias de hoy") || n.contains("today's earnings") ||
                    n.contains("por milla") || n.contains("/mi") || n.contains("per mile") ||
                    // Explicit promotion lines, not total payout with trailing "+".
                    ((n.startsWith("con mucha demanda") || n.startsWith("high demand") ||
                        n.startsWith("peak pay") || n.startsWith("pago extra")) &&
                        Regex("""\+\s*\$""").containsMatchIn(n)) ||
                    Regex("""^\+\s*\$\s*\d+(?:[.,]\d{1,2})?$""").matches(n)
            }

    fun inspect(texts: List<String>): RealOfferMetricProbe {
        val lines = offerLines(texts)
        // Exclude explicit component-only rows, never pick an arbitrary amount
        // when multiple plausible totals are exposed.
        val paymentLines = lines.filterNot { component.containsMatchIn(RouteLaunchProEngine.normalize(it)) }
        fun decimal(s: String) = s.replace(',', '.').toDoubleOrNull()
        val payouts = paymentLines.flatMap { pay.findAll(it).mapNotNull { m -> decimal(m.groupValues[1]) }.toList() }.distinct()
        val miles = lines.flatMap { distance.findAll(it).mapNotNull { m -> decimal(m.groupValues[1]) }.toList() }.distinct()
        val minutes = lines.flatMap { duration.findAll(it).mapNotNull { m -> m.groupValues[1].toIntOrNull() }.toList() }.distinct()
        val p = payouts.singleOrNull()
        val d = miles.singleOrNull()
        val t = minutes.singleOrNull()
        val metrics = if (p != null && d != null && t != null &&
            p.isFinite() && d.isFinite() && p > 0 && d > 0 && t > 0)
            RealOfferReadOnly(p, d, t) else null
        return RealOfferMetricProbe(metrics, payouts.size, miles.size, minutes.size)
    }

    fun read(texts: List<String>): RealOfferReadOnly? = inspect(texts).metrics
}

/** A display grace period only, never a source of metrics for auto-actions. */
object RealOfferDisplayPolicy {
    fun mayHold(probe: RealOfferMetricProbe?, sameWindow: Boolean,
                lastCompleteAt: Long, now: Long): Boolean =
        probe != null && probe.metrics == null && !probe.contradictory && sameWindow &&
            lastCompleteAt >= 0L && now >= lastCompleteAt && now - lastCompleteAt <= 4000L
}
